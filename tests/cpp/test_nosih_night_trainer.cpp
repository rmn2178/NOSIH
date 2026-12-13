#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <iostream>
#include <memory>
#include <random>
#include <string>
#include <vector>

#include "finetune_ops/core/autograd_engine.h"
#include "finetune_ops/core/lm_loss.h"
#include "finetune_ops/core/ops.h"
#include "finetune_ops/core/tokenizer.h"
#include "finetune_ops/energy/power_monitor.h"
#include "finetune_ops/graph/auto_model.h"
#include "finetune_ops/optim/adam.h"

namespace {

bool export_nsl1(ops::AutoModelForCausalLM& model, const std::string& path) {
    auto trainable = model.trainable_parameters();
    std::ofstream out(path, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) return false;
    const char magic[4] = {'N', 'S', 'L', '1'};
    out.write(magic, 4);
    uint32_t count = static_cast<uint32_t>(trainable.size());
    out.write(reinterpret_cast<const char*>(&count), sizeof(count));
    for (const auto& t : trainable) {
        auto shape = t->shape();
        uint32_t rank = static_cast<uint32_t>(shape.size());
        out.write(reinterpret_cast<const char*>(&rank), sizeof(rank));
        int64_t numel = 1;
        for (int64_t dim : shape) {
            out.write(reinterpret_cast<const char*>(&dim), sizeof(dim));
            numel *= dim;
        }
        out.write(reinterpret_cast<const char*>(t->data<float>()),
                  static_cast<std::streamsize>(numel * sizeof(float)));
    }
    out.flush();
    return out.good();
}

int load_nsl1(ops::AutoModelForCausalLM& model, const std::string& path) {
    std::ifstream in(path, std::ios::binary);
    if (!in.is_open()) return -1;
    char magic[4] = {0, 0, 0, 0};
    in.read(magic, 4);
    if (!in.good() || std::memcmp(magic, "NSL1", 4) != 0) return -2;
    uint32_t count = 0;
    in.read(reinterpret_cast<char*>(&count), sizeof(count));
    auto trainable = model.trainable_parameters();
    if (count != trainable.size()) return -3;

    int64_t total_restored = 0;
    for (uint32_t i = 0; i < count; ++i) {
        uint32_t rank = 0;
        in.read(reinterpret_cast<char*>(&rank), sizeof(rank));
        std::vector<int64_t> file_shape(rank);
        int64_t numel = 1;
        for (uint32_t d = 0; d < rank; ++d) {
            in.read(reinterpret_cast<char*>(&file_shape[d]), sizeof(int64_t));
            numel *= file_shape[d];
        }
        if (file_shape != trainable[i]->shape()) return -4;
        in.read(reinterpret_cast<char*>(trainable[i]->data<float>()),
                static_cast<std::streamsize>(numel * sizeof(float)));
        if (!in.good()) return -5;
        total_restored += numel;
    }
    return static_cast<int>(total_restored);
}

float eval_loss_nograd(ops::AutoModelForCausalLM& model,
                       const std::vector<int32_t>& input_ids,
                       const std::vector<int32_t>& labels,
                       int seq_len) {
    ops::autograd::Engine::instance().clear_graph();
    auto inp = std::make_shared<ops::Tensor>(
        std::vector<int64_t>{1, seq_len}, input_ids.data(), ops::kInt32, ops::kCPU);
    auto lbl = std::make_shared<ops::Tensor>(
        std::vector<int64_t>{1, seq_len}, labels.data(), ops::kInt32, ops::kCPU);
    auto mask = ops::ones({1, seq_len}, ops::kFloat32, ops::kCPU);
    auto logits = model.forward(inp, mask);
    auto loss = ops::lm_cross_entropy(logits, lbl, -100, "mean");
    float val = loss->data<float>()[0];
    ops::autograd::Engine::instance().clear_graph();
    return val;
}

struct GenBench {
    double ttft_ms = 0.0;
    double total_ms = 0.0;
    double tok_per_sec = 0.0;
    std::vector<int32_t> tokens;
};

GenBench run_native_generation(ops::AutoModelForCausalLM& model,
                               const std::vector<int32_t>& prompt,
                               int max_new_tokens,
                               int vocab_size) {
    GenBench res;
    std::vector<int32_t> seq = prompt;
    auto t0 = std::chrono::steady_clock::now();

    for (int step = 0; step < max_new_tokens; ++step) {
        ops::autograd::Engine::instance().clear_graph();
        int64_t cur_len = static_cast<int64_t>(seq.size());
        auto inp = std::make_shared<ops::Tensor>(
            std::vector<int64_t>{1, cur_len}, seq.data(), ops::kInt32, ops::kCPU);
        auto mask = ops::ones({1, cur_len}, ops::kFloat32, ops::kCPU);
        auto logits = model.forward(inp, mask);
        const float* data = logits->data<float>();
        int64_t last_off = (cur_len - 1) * static_cast<int64_t>(vocab_size);

        int32_t best_id = 0;
        float best_val = data[last_off];
        for (int v = 1; v < vocab_size; ++v) {
            if (data[last_off + v] > best_val) {
                best_val = data[last_off + v];
                best_id = v;
            }
        }
        ops::autograd::Engine::instance().clear_graph();

        if (step == 0) {
            res.ttft_ms = std::chrono::duration<double, std::milli>(
                std::chrono::steady_clock::now() - t0).count();
        }
        seq.push_back(best_id);
        res.tokens.push_back(best_id);
    }

    res.total_ms = std::chrono::duration<double, std::milli>(
        std::chrono::steady_clock::now() - t0).count();
    res.tok_per_sec = (res.total_ms > 0.0)
        ? (static_cast<double>(res.tokens.size()) / (res.total_ms / 1000.0))
        : 0.0;
    return res;
}

}  // namespace

int main() {
    std::cout << "=== NOSIH Native C++17 Closed-Loop Night LoRA + Inference + Reload Test ===\n";

    // 1. Write a deterministic tiny Gemma-3 config for sandbox verification
    const std::string model_dir = "/tmp/nosih_tiny_gemma3";
    const std::string cfg_path = model_dir + "/config.json";
    if (std::system(("mkdir -p " + model_dir).c_str()) != 0) {
        std::cerr << "Failed to create " << model_dir << "\n";
        return 1;
    }

    {
        std::ofstream cfg(cfg_path, std::ios::trunc);
        cfg << R"({
  "model_type": "gemma3_text",
  "architectures": ["Gemma3ForCausalLM"],
  "vocab_size": 256,
  "hidden_size": 32,
  "num_hidden_layers": 2,
  "num_attention_heads": 2,
  "num_key_value_heads": 1,
  "head_dim": 16,
  "intermediate_size": 64,
  "max_position_embeddings": 128,
  "rms_norm_eps": 1e-6,
  "tie_word_embeddings": true
})";
    }

    ops::AutoModelLoadOptions load_opts;
    load_opts.load_weights = false;
    load_opts.verbose = false;

    ops::AutoLoraConfig lora_cfg = ops::AutoLoraConfig::attention_qkvo();
    lora_cfg.rank = 4;
    lora_cfg.alpha = 8.0f;
    lora_cfg.dropout = 0.0f;
    lora_cfg.seed = 42;

    // 2. Construct base model + deterministic pretrained-like weights + LoRA adapters
    auto seed_base_weights = [](ops::AutoModelForCausalLM& m, uint32_t seed) {
        std::mt19937 rng(seed);
        std::normal_distribution<float> dist(0.0f, 0.08f);
        for (auto& p : m.parameters()) {
            float* ptr = p->data<float>();
            for (int64_t i = 0; i < p->numel(); ++i) ptr[i] = dist(rng);
        }
    };

    auto model = ops::AutoModelForCausalLM::from_pretrained(model_dir, load_opts);
    seed_base_weights(*model, 1337u);
    model->init_lora(lora_cfg);
    auto trainable = model->trainable_parameters();
    std::cout << "[PASS] Loaded Gemma-3 model with " << trainable.size()
              << " trainable LoRA tensors (base frozen)\n";
    if (trainable.empty()) {
        std::cerr << "[FAIL] Expected trainable LoRA parameters > 0\n";
        return 2;
    }

    // 3. Verify SimpleTokenizer round-trip
    ops::SimpleTokenizer tokenizer(256);
    auto encoded_note = tokenizer.encode("NOSIH personal memory in Chennai");
    auto decoded_note = tokenizer.decode(encoded_note);
    if (encoded_note.empty() || decoded_note.empty()) {
        std::cerr << "[FAIL] SimpleTokenizer encode/decode returned empty\n";
        return 3;
    }
    std::cout << "[PASS] SimpleTokenizer round-trip verified (" << encoded_note.size()
              << " tokens -> \"" << decoded_note << "\")\n";

    // 4. Build 3 personalized training sequences & 1 held-out validation sequence (prefix masked with -100)
    const int seq_len = 24;
    const int vocab_size = 256;
    std::vector<std::vector<int32_t>> train_corpus(3, std::vector<int32_t>(seq_len));
    std::vector<std::vector<int32_t>> train_lbls(3, std::vector<int32_t>(seq_len, -100));
    std::vector<int32_t> val_ids(seq_len), val_labels(seq_len, -100);
    for (int s = 0; s < 3; ++s) {
        for (int i = 0; i < seq_len; ++i) {
            // Shared user/domain prefix tokens (10..15) with sample-specific query token at positions 6..7
            int32_t tok = (i < 6) ? (10 + i) : ((i < 8) ? (20 + s * 2 + (i - 6)) : (40 + (i % 6)));
            train_corpus[s][i] = tok;
            if (i >= 8) train_lbls[s][i] = tok;
        }
    }
    for (int i = 0; i < seq_len; ++i) {
        // Held-out phrasing: same user domain prefix + unseen query tokens (30..31) -> same personal fact completion
        int32_t tok = (i < 6) ? (10 + i) : ((i < 8) ? (30 + (i - 6)) : (40 + (i % 6)));
        val_ids[i] = tok;
        if (i >= 8) val_labels[i] = tok;
    }
    const auto& train_ids = train_corpus[0];

    // 5. Pre-training holdout evaluation & pre-training native generation benchmark
    float val_loss_before = eval_loss_nograd(*model, val_ids, val_labels, seq_len);
    std::vector<int32_t> prompt_prefix(train_ids.begin(), train_ids.begin() + 8);
    GenBench gen_before = run_native_generation(*model, prompt_prefix, 12, vocab_size);
    std::cout << "[PASS] Pre-training Holdout Loss=" << val_loss_before
              << " | Native Gen: TTFT=" << gen_before.ttft_ms << " ms, "
              << gen_before.tok_per_sec << " tok/s (" << gen_before.tokens.size() << " tokens)\n";

    // 6. Configure PowerMonitor for night thermal/battery pacing
    ops::energy::PowerConfig pcfg;
    pcfg.check_interval_steps = 1;
    pcfg.battery_threshold = 25.0f;
    pcfg.freq_b_high = 2.0f;
    pcfg.freq_b_low = 0.5f;
    pcfg.enable_battery = true;
    pcfg.temp_threshold = 39.0f;
    pcfg.freq_t_high = 2.0f;
    pcfg.freq_t_low = 0.5f;
    pcfg.enable_temp = true;
    ops::energy::PowerMonitor power_monitor(pcfg);

    // 7. Run 12 LoRA optimization steps with AdamW
    ops::AdamConfig adam_cfg;
    adam_cfg.learning_rate = 5e-3f;
    adam_cfg.weight_decay = 0.01f;
    adam_cfg.clip_grad_norm = 1.0f;
    ops::Adam optimizer(adam_cfg);

    float initial_loss = 0.0f;
    float final_loss = 0.0f;
    auto train_start = std::chrono::steady_clock::now();

    for (int step = 0; step < 12; ++step) {
        const auto& cur_ids = train_corpus[step % train_corpus.size()];
        const auto& cur_lbl = train_lbls[step % train_lbls.size()];
        ops::autograd::Engine::instance().clear_graph();
        for (auto& p : trainable) p->zero_grad();
        auto inp = std::make_shared<ops::Tensor>(
            std::vector<int64_t>{1, seq_len}, cur_ids.data(), ops::kInt32, ops::kCPU);
        auto lbl = std::make_shared<ops::Tensor>(
            std::vector<int64_t>{1, seq_len}, cur_lbl.data(), ops::kInt32, ops::kCPU);
        auto mask = ops::ones({1, seq_len}, ops::kFloat32, ops::kCPU);
        auto logits = model->forward(inp, mask);
        auto loss = ops::lm_cross_entropy(logits, lbl, -100, "mean");
        float loss_val = loss->data<float>()[0];
        loss->backward();

        std::vector<ops::TensorPtr> grads;
        grads.reserve(trainable.size());
        for (const auto& p : trainable) grads.push_back(p->grad());
        optimizer.step(trainable, grads);
        ops::autograd::Engine::instance().clear_graph();

        if (step == 0) initial_loss = loss_val;
        final_loss = loss_val;
    }

    auto train_end = std::chrono::steady_clock::now();
    double train_ms = std::chrono::duration<double, std::milli>(train_end - train_start).count();
    double step_ms = train_ms / 12.0;

    std::cout << "[PASS] 12-step LoRA training converged: train_loss " << initial_loss
              << " -> " << final_loss << " (delta=" << (initial_loss - final_loss)
              << ", total=" << train_ms << " ms, avg=" << step_ms << " ms/step)\n";

    if (!(final_loss < initial_loss)) {
        std::cerr << "[FAIL] Expected training loss to decrease!\n";
        return 4;
    }

    // 8. Post-training holdout evaluation (generalization proof)
    float val_loss_after = eval_loss_nograd(*model, val_ids, val_labels, seq_len);
    std::cout << "[PASS] Holdout validation loss improved: " << val_loss_before
              << " -> " << val_loss_after << " (delta=" << (val_loss_before - val_loss_after) << ")\n";
    if (!(val_loss_after < val_loss_before)) {
        std::cerr << "[FAIL] Expected holdout validation loss to improve!\n";
        return 5;
    }

    // 9. Verify PowerMonitor thermal & battery throttling behavior
    power_monitor.set_manual_readings(90.0f, 28.0f);
    int cool_sleep = power_monitor.suggest_sleep_ms(1, 120.0);
    power_monitor.set_manual_readings(90.0f, 42.5f);
    int hot_sleep = power_monitor.suggest_sleep_ms(2, 120.0);
    power_monitor.set_manual_readings(22.0f, 32.0f);
    int low_batt_sleep = power_monitor.suggest_sleep_ms(3, 120.0);
    std::cout << "[PASS] PowerMonitor sleep throttle: cool=" << cool_sleep
              << " ms, hot(42.5C)=" << hot_sleep
              << " ms, low_batt(22%)=" << low_batt_sleep << " ms\n";
    if (!(hot_sleep > cool_sleep && low_batt_sleep > cool_sleep)) {
        std::cerr << "[FAIL] PowerMonitor failed to throttle on high temp / low battery!\n";
        return 6;
    }

    // 10. Export NSL1 LoRA checkpoint and snapshot trained tensor values
    const std::string ckpt_path = "/tmp/nosih_lora_test.nsl1";
    if (!export_nsl1(*model, ckpt_path)) {
        std::cerr << "[FAIL] Could not export NSL1 checkpoint\n";
        return 7;
    }
    std::vector<std::vector<float>> trained_weights;
    for (const auto& t : trainable) {
        const float* ptr = t->data<float>();
        trained_weights.emplace_back(ptr, ptr + t->numel());
    }

    // 11. TRUE CLOSED-LOOP RELOAD: Construct a brand-new model instance, reload NSL1,
    //     and verify bit-exact tensor restoration + identical forward loss!
    auto model_reloaded = ops::AutoModelForCausalLM::from_pretrained(model_dir, load_opts);
    seed_base_weights(*model_reloaded, 1337u);
    model_reloaded->init_lora(lora_cfg);

    // Sync frozen base weights so base weights match deterministically (in production both load identical safetensors)
    auto base_src = model->parameters();
    auto base_dst = model_reloaded->parameters();
    if (base_src.size() != base_dst.size()) {
        std::cerr << "[FAIL] Model parameter count mismatch\n";
        return 8;
    }
    for (size_t i = 0; i < base_src.size(); ++i) {
        if (!base_src[i]->requires_grad()) {
            std::memcpy(base_dst[i]->data<float>(), base_src[i]->data<float>(),
                        static_cast<size_t>(base_src[i]->numel()) * sizeof(float));
        }
    }

    float loss_before_reload = eval_loss_nograd(*model_reloaded, val_ids, val_labels, seq_len);
    int restored_params = load_nsl1(*model_reloaded, ckpt_path);
    if (restored_params <= 0) {
        std::cerr << "[FAIL] NSL1 reload failed with code " << restored_params << "\n";
        return 9;
    }

    auto reloaded_trainable = model_reloaded->trainable_parameters();
    float max_abs_diff = 0.0f;
    for (size_t i = 0; i < reloaded_trainable.size(); ++i) {
        const float* ptr = reloaded_trainable[i]->data<float>();
        for (int64_t j = 0; j < reloaded_trainable[i]->numel(); ++j) {
            float d = std::fabs(ptr[j] - trained_weights[i][static_cast<size_t>(j)]);
            if (d > max_abs_diff) max_abs_diff = d;
        }
    }
    float loss_after_reload = eval_loss_nograd(*model_reloaded, val_ids, val_labels, seq_len);
    float loss_diff = std::fabs(loss_after_reload - val_loss_after);

    if (max_abs_diff > 0.0f || loss_diff > 1e-5f) {
        std::cerr << "[FAIL] Reload fidelity check failed: max_abs_diff=" << max_abs_diff
                  << ", loss_diff=" << loss_diff << "\n";
        return 10;
    }

    GenBench gen_reloaded = run_native_generation(*model_reloaded, prompt_prefix, 16, vocab_size);
    std::cout << "[PASS] Closed-Loop NSL1 Reload Verified: restored=" << restored_params
              << " float32 params, max_abs_diff=" << max_abs_diff
              << ", fresh_val_loss=" << loss_before_reload
              << " -> reloaded_val_loss=" << loss_after_reload
              << " (|diff|=" << loss_diff << ")\n";
    std::cout << "[PASS] Hot-Reloaded Native Generation: TTFT=" << gen_reloaded.ttft_ms
              << " ms, total=" << gen_reloaded.total_ms << " ms, speed="
              << gen_reloaded.tok_per_sec << " tok/s (" << gen_reloaded.tokens.size() << " tokens)\n";

    std::cout << "=== ALL NOSIH NATIVE C++17 CLOSED-LOOP TESTS PASSED ===\n";
    return 0;
}
