/**
 * @file trainer.cpp
 * @brief LoRA fine-tuning trainer implementation with guarded gradient
 *        accumulation, 4-way unrolled FP64 gradient-norm clipping, LR warmup
 *        and decay scheduling, and per-step memory manager cleanup.
 */

#include "trainer.h"
#include "../core/autograd_engine.h"
#include "../core/lm_loss.h"
#include "../core/logger.h"
#include "../core/memory_manager.h"
#include "../core/ops.h"
#include "../core/performance_monitor.h"
#include "../data/wikitext2_dataset.h"
#include <algorithm>
#include <cmath>
#include <iostream>

namespace ops {

LoRATrainer::LoRATrainer(GPT2Model& model,
                         LoraInjector& lora,
                         WikiText2Dataset& train_data,
                         WikiText2Dataset& eval_data,
                         const TrainerConfig& config)
    : model_(model), lora_(lora), train_data_(train_data), eval_data_(eval_data),
      config_(config), global_step_(0) {
    
    // Initialize optimizer (optimize LoRA parameters only)
    AdamConfig adam_cfg;
    adam_cfg.learning_rate = config_.learning_rate;
    adam_cfg.beta1 = config_.adam_beta1;
    adam_cfg.beta2 = config_.adam_beta2;
    adam_cfg.epsilon = config_.adam_eps;
    adam_cfg.weight_decay = config_.weight_decay;
    adam_cfg.clip_grad_norm = config_.max_grad_norm;
    
    optimizer_ = std::make_unique<Adam>(adam_cfg);
    
    std::cout << "[Trainer] Initialized with:" << std::endl;
    std::cout << "  LR: " << config_.learning_rate << std::endl;
    std::cout << "  Epochs: " << config_.num_epochs << std::endl;
    std::cout << "  Micro batch size: " << config_.micro_batch_size << std::endl;
    std::cout << "  Grad accum steps: " << config_.gradient_accumulation_steps << std::endl;
    std::cout << "  Max grad norm: " << config_.max_grad_norm << std::endl;
}

float LoRATrainer::get_lr(int step) {
    const int64_t micro_bs = std::max<int64_t>(1, config_.micro_batch_size);
    const int64_t grad_accum = std::max<int64_t>(1, config_.gradient_accumulation_steps);
    const int64_t micro_batches_per_epoch =
        (train_data_.num_sequences() + micro_bs - 1) / micro_bs;
    const int64_t steps_per_epoch =
        (micro_batches_per_epoch + grad_accum - 1) / grad_accum;
    int64_t total_steps =
        std::max<int64_t>(1, config_.num_epochs) * steps_per_epoch;
    total_steps = std::max<int64_t>(1, total_steps);
    int warmup_steps = static_cast<int>(total_steps * config_.warmup_ratio);
    
    if (warmup_steps > 0 && step <= warmup_steps) {
        // Linear warmup
        return config_.learning_rate * (static_cast<float>(step) / warmup_steps);
    }

    float progress =
        static_cast<float>(step - warmup_steps) / std::max<int64_t>(1, total_steps - warmup_steps);
    progress = std::clamp(progress, 0.0f, 1.0f);

    // Linear decay or cosine
    if (config_.lr_scheduler == "linear") {
        return config_.learning_rate * (1.0f - progress);
    } else if (config_.lr_scheduler == "cosine") {
        return config_.learning_rate * 0.5f * (1.0f + std::cos(3.14159265f * progress));
    }

    return config_.learning_rate;
}

void LoRATrainer::clip_gradients() {
    // Collect all LoRA parameter gradients
    auto lora_params = lora_.get_trainable_params();
    
    // Compute global gradient norm (4-way unrolled FP64 accumulation)
    double total_sq = 0.0;
    for (const auto& param : lora_params) {
        if (!param || !param->grad()) continue;
        const float* grad_data = param->grad()->data<float>();
        const int64_t n = param->grad()->numel();
        double s0 = 0.0, s1 = 0.0, s2 = 0.0, s3 = 0.0;
        int64_t i = 0;
        for (; i + 4 <= n; i += 4) {
            const double v0 = static_cast<double>(grad_data[i + 0]);
            const double v1 = static_cast<double>(grad_data[i + 1]);
            const double v2 = static_cast<double>(grad_data[i + 2]);
            const double v3 = static_cast<double>(grad_data[i + 3]);
            s0 += v0 * v0;
            s1 += v1 * v1;
            s2 += v2 * v2;
            s3 += v3 * v3;
        }
        total_sq += (s0 + s1) + (s2 + s3);
        for (; i < n; ++i) {
            const double v = static_cast<double>(grad_data[i]);
            total_sq += v * v;
        }
    }
    const float total_norm = static_cast<float>(std::sqrt(total_sq));
    if (!std::isfinite(total_norm)) {
        throw std::runtime_error("LoRATrainer::clip_gradients encountered non-finite gradient norm");
    }
    if (config_.max_grad_norm <= 0.0f) {
        return;
    }

    // Scale all gradients if above threshold
    if (total_norm > config_.max_grad_norm) {
        const float scale = config_.max_grad_norm / (total_norm + 1e-6f);
        for (const auto& param : lora_params) {
            if (!param || !param->grad()) continue;
            float* grad_data = param->grad()->data<float>();
            const int64_t n = param->grad()->numel();
            for (int64_t i = 0; i < n; ++i) {
                grad_data[i] *= scale;
            }
        }
    }
}

float LoRATrainer::train_step(const Batch& batch) {
    auto reset_stale_state = [&]() {
        accum_counter_ = 0;
        accum_loss_ = 0.0f;
        autograd::Engine::instance().clear_graph();
        auto params = lora_.get_trainable_params();
        for (const auto& param : params) {
            if (param) {
                param->zero_grad();
            }
        }
        MemoryManager::instance().force_cleanup();
    };

    try {
        // 1. Forward
        auto logits = model_.forward(batch.input_ids, batch.attention_mask);

        // 2. Loss
        auto loss = lm_cross_entropy(logits, batch.labels, -100, "mean");
        float loss_val = loss->data<float>()[0];
        if (!std::isfinite(loss_val)) {
            std::cerr << "[Trainer] Warning: non-finite loss (" << loss_val
                      << "); skipping corrupt micro-batch" << std::endl;
            autograd::Engine::instance().clear_graph();
            if (accum_counter_ == 0) {
                auto params = lora_.get_trainable_params();
                for (const auto& param : params) {
                    if (param) {
                        param->zero_grad();
                    }
                }
            }
            MemoryManager::instance().force_cleanup();
            return -1.0f;
        }

        const int accum_steps = std::max(1, config_.gradient_accumulation_steps);
        // 3. Backward
        auto scaled_loss = mul(loss, 1.0f / static_cast<float>(accum_steps));
        scaled_loss->backward();
        accum_counter_++;
        accum_loss_ += loss_val;

        if (accum_counter_ < accum_steps) {
            return -1.0f;
        }

        // 4. Clip gradients
        clip_gradients();

        // 5. Optimizer step
        auto lora_params = lora_.get_trainable_params();
        std::vector<TensorPtr> grads;
        grads.reserve(lora_params.size());
        for (const auto& param : lora_params) {
            grads.push_back(param ? param->grad() : nullptr);
        }
        optimizer_->set_learning_rate(get_lr(global_step_ + 1));
        optimizer_->step(lora_params, grads);

        // 6. Zero grad
        for (const auto& param : lora_params) {
            if (param) {
                param->zero_grad();
            }
        }

        global_step_++;
        accum_counter_ = 0;
        float avg_loss = accum_loss_ / static_cast<float>(accum_steps);
        accum_loss_ = 0.0f;

        // 7. Force memory cleanup each step to avoid long-term RSS growth
        MemoryManager::instance().force_cleanup();

        return avg_loss;
    } catch (...) {
        reset_stale_state();
        throw;
    }
}

float LoRATrainer::evaluate() {
    autograd::GradModeGuard no_grad(false);
    std::cout << "\n[Eval] Running evaluation..." << std::endl;
    
    eval_data_.reset_cursor();
    float total_loss = 0.0f;
    int num_batches = 0;
    
    while (true) {
        auto batch = eval_data_.next_batch(config_.micro_batch_size, false);
        if (!batch.input_ids) break;  // no more data
        
        // Forward only
        auto logits = model_.forward(batch.input_ids, batch.attention_mask);
        auto loss = lm_cross_entropy(logits, batch.labels, -100, "mean");
        
        total_loss += loss->data<float>()[0];
        num_batches++;
        
        // 🔧 During eval, clean memory after each batch to avoid buildup
        if (num_batches % 5 == 0) {
            MemoryManager::instance().cleanup_dead_references();
            MemoryManager::instance().clear_unused_memory();
        }
    }
    
    // Force cleanup after evaluation
    MemoryManager::instance().force_cleanup();
    
    float mean_loss = (num_batches > 0) ? (total_loss / num_batches) : 0.0f;
    float ppl = perplexity_from_loss(mean_loss);
    
    std::cout << "  Eval Loss: " << mean_loss << std::endl;
    std::cout << "  Perplexity: " << ppl << std::endl;
    
    return mean_loss;
}

void LoRATrainer::train() {
    std::cout << "\n========== Training Start ==========" << std::endl;
    
    // Print initial memory state
    auto initial_memory = get_current_memory_snapshot();
    std::cout << "\n📊 Initial Memory State:" << std::endl;
    initial_memory.print();
    
    for (int epoch = 0; epoch < config_.num_epochs; ++epoch) {
        std::cout << "\n--- Epoch " << (epoch + 1) << "/" << config_.num_epochs << " ---" << std::endl;
        
        train_data_.reset_cursor();
        float epoch_loss = 0.0f;
        int num_batches = 0;
        
        while (true) {
            auto batch = train_data_.next_batch(config_.micro_batch_size, false);
            if (!batch.input_ids) break;  // end of epoch
            
            float loss = train_step(batch);
            if (loss < 0.0f) {
                continue;
            }
            epoch_loss += loss;
            num_batches++;
            
            // Logging
            if (config_.logging_steps > 0 && global_step_ % config_.logging_steps == 0) {
                float current_lr = get_lr(global_step_);
                float ppl = perplexity_from_loss(loss);
                std::cout << "[Step " << global_step_ << "] "
                          << "Loss: " << loss << ", "
                          << "PPL: " << ppl << ", "
                          << "LR: " << current_lr << std::endl;
            }
            
            // Evaluation
            if (config_.eval_steps > 0 && global_step_ % config_.eval_steps == 0) {
                evaluate();  // Run evaluation without resetting training cursor
            }
            
        }

        // Flush any trailing partial gradient accumulation at epoch end.
        if (accum_counter_ > 0) {
            const int accum_steps = std::max(1, config_.gradient_accumulation_steps);
            const float rescale = static_cast<float>(accum_steps) / static_cast<float>(accum_counter_);
            auto lora_params = lora_.get_trainable_params();
            try {
                for (const auto& param : lora_params) {
                    if (!param || !param->grad()) continue;
                    float* grad_data = param->grad()->data<float>();
                    const int64_t n = param->grad()->numel();
                    for (int64_t i = 0; i < n; ++i) {
                        grad_data[i] *= rescale;
                    }
                }
                clip_gradients();
                std::vector<TensorPtr> grads;
                grads.reserve(lora_params.size());
                for (const auto& param : lora_params) {
                    grads.push_back(param ? param->grad() : nullptr);
                }
                optimizer_->set_learning_rate(get_lr(global_step_ + 1));
                optimizer_->step(lora_params, grads);
                for (const auto& param : lora_params) {
                    if (param) {
                        param->zero_grad();
                    }
                }
                global_step_++;
                const float avg_loss = accum_loss_ / static_cast<float>(accum_counter_);
                epoch_loss += avg_loss;
                num_batches++;
                accum_counter_ = 0;
                accum_loss_ = 0.0f;
            } catch (...) {
                accum_counter_ = 0;
                accum_loss_ = 0.0f;
                autograd::Engine::instance().clear_graph();
                for (const auto& param : lora_params) {
                    if (param) {
                        param->zero_grad();
                    }
                }
                MemoryManager::instance().force_cleanup();
                throw;
            }
        }
        
        float mean_loss = (num_batches > 0) ? (epoch_loss / num_batches) : 0.0f;
        std::cout << "Epoch " << (epoch + 1) << " finished, Mean Loss: " << mean_loss << std::endl;
        
        // Force cleanup at end of epoch
        MemoryManager::instance().force_cleanup();
        
        // Print current memory state
        auto current_memory = get_current_memory_snapshot();
        std::cout << "\n📊 Memory after Epoch " << (epoch + 1) << ":" << std::endl;
        current_memory.print();
    }
    
    std::cout << "\n========== Training Finished ==========" << std::endl;
    
    // Print final memory stats and optimization tips
    auto final_memory = get_current_memory_snapshot();
    final_memory.print();
    print_memory_optimization_tips(final_memory);
}

void LoRATrainer::save_lora(const std::string& path) {
    std::cout << "[Trainer] Saving LoRA weights to: " << path << std::endl;
    lora_.save_lora_safetensors(path);
}

}  // namespace ops
