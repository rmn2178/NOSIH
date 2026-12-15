/**
 * @file adam.cpp
 * @brief SIMD-accelerated Adam / AMSGrad optimizer implementation for
 *        MobileFineTuner / NOSIH :mft-sdk (ARM64 NEON FMA + portable C++17).
 *
 * Precomputes bias-correction scalars once per tensor, dispatches compile-time
 * specialized kernels for (weight_decay x amsgrad), and guards against null
 * tensors, zero-length memset UB, and invalid bias-correction divisors.
 */

#include "adam.h"
#include "../memory/arena_allocator.h"
#include "../core/logger.h"
#include <cmath>
#include <cstring>
#include <fstream>
#include <algorithm>
#include <iostream>

#if defined(__aarch64__)
#include <arm_neon.h>
#endif

#if defined(__GNUC__) || defined(__clang__)
#define ADAM_RESTRICT __restrict__
#elif defined(_MSC_VER)
#define ADAM_RESTRICT __restrict
#else
#define ADAM_RESTRICT
#endif

namespace ops {

namespace {

template <bool HasWeightDecay, bool HasAMSGrad>
void adam_update_kernel(
    float* ADAM_RESTRICT param_data,
    const float* ADAM_RESTRICT grad_data,
    float* ADAM_RESTRICT m_data,
    float* ADAM_RESTRICT v_data,
    float* ADAM_RESTRICT v_hat_data,
    int64_t n,
    float beta1,
    float one_minus_beta1,
    float beta2,
    float one_minus_beta2,
    float lr_weight_decay,
    float step_size,
    float inv_bc2,
    float step_size_eff,
    float eps_eff,
    float eps) {
    (void)v_hat_data;
    (void)lr_weight_decay;
    (void)step_size;
    (void)inv_bc2;
    (void)step_size_eff;
    (void)eps_eff;
    (void)eps;

    int64_t j = 0;
#if defined(__aarch64__)
    const float32x4_t vb1 = vdupq_n_f32(beta1);
    const float32x4_t v1mb1 = vdupq_n_f32(one_minus_beta1);
    const float32x4_t vb2 = vdupq_n_f32(beta2);
    const float32x4_t v1mb2 = vdupq_n_f32(one_minus_beta2);
    [[maybe_unused]] const float32x4_t vlr_wd = vdupq_n_f32(lr_weight_decay);
    const float32x4_t vstep = vdupq_n_f32(HasAMSGrad ? step_size : step_size_eff);
    [[maybe_unused]] const float32x4_t vinv_bc2 = vdupq_n_f32(inv_bc2);
    const float32x4_t veps = vdupq_n_f32(HasAMSGrad ? eps : eps_eff);

    for (; j + 4 <= n; j += 4) {
        float32x4_t vp = vld1q_f32(param_data + j);
        const float32x4_t vg = vld1q_f32(grad_data + j);
        if constexpr (HasWeightDecay) {
            vp = vfmsq_f32(vp, vlr_wd, vp);
        }
        const float32x4_t vm = vfmaq_f32(vmulq_f32(vb1, vld1q_f32(m_data + j)), v1mb1, vg);
        const float32x4_t vv = vfmaq_f32(vmulq_f32(vb2, vld1q_f32(v_data + j)), v1mb2, vmulq_f32(vg, vg));
        vst1q_f32(m_data + j, vm);
        vst1q_f32(v_data + j, vv);

        float32x4_t denom;
        if constexpr (HasAMSGrad) {
            const float32x4_t v_corr = vmulq_f32(vv, vinv_bc2);
            const float32x4_t v_hat = vmaxq_f32(vld1q_f32(v_hat_data + j), v_corr);
            vst1q_f32(v_hat_data + j, v_hat);
            denom = vaddq_f32(vsqrtq_f32(v_hat), veps);
        } else {
            denom = vaddq_f32(vsqrtq_f32(vv), veps);
        }
        const float32x4_t upd = vdivq_f32(vmulq_f32(vstep, vm), denom);
        vst1q_f32(param_data + j, vsubq_f32(vp, upd));
    }
#endif
    for (; j < n; ++j) {
        float p = param_data[j];
        const float g = grad_data[j];
        if constexpr (HasWeightDecay) {
            p -= lr_weight_decay * p;
        }
        const float m_val = beta1 * m_data[j] + one_minus_beta1 * g;
        const float v_val = beta2 * v_data[j] + one_minus_beta2 * g * g;
        m_data[j] = m_val;
        v_data[j] = v_val;

        if constexpr (HasAMSGrad) {
            const float v_corr = v_val * inv_bc2;
            const float vh = std::max(v_hat_data[j], v_corr);
            v_hat_data[j] = vh;
            param_data[j] = p - (step_size * m_val) / (std::sqrt(vh) + eps);
        } else {
            param_data[j] = p - (step_size_eff * m_val) / (std::sqrt(v_val) + eps_eff);
        }
    }
}

} // namespace

Adam::Adam(const AdamConfig& config) 
    : Optimizer(config), adam_config_(config) {
}

// [Translated comment removed - see documentation]

void Adam::step(const std::vector<TensorPtr>& parameters,
               const std::vector<TensorPtr>& gradients) {
    if (parameters.size() != gradients.size()) {
        throw std::runtime_error("Parameters and gradients size mismatch");
    }
    
    for (size_t i = 0; i < parameters.size(); ++i) {
        auto& param = parameters[i];
        auto& grad = gradients[i];
        
        if (!param || !grad) continue;  // Skip if no parameter or gradient
        if (param->dtype() != kFloat32 || grad->dtype() != kFloat32 ||
            param->numel() != grad->numel()) {
            throw std::runtime_error("Adam::step requires matching FP32 parameter and gradient tensors");
        }
        
        // Single hash lookup (initialize state on first visit)
        auto it = states_.find(param);
        if (it == states_.end()) {
            init_state(param);
            it = states_.find(param);
        }
        auto& state = it->second;
        state.step++;
        
        // Get current parameter and gradient data
        const int64_t numel = param->numel();
        const float* grad_data = grad->data<float>();
        float* param_data = param->data<float>();
        float* m_data = state.m[0]->data<float>();
        float* v_data = state.v[0]->data<float>();
        float* v_hat_data = nullptr;
        
        if (adam_config_.amsgrad && !state.v_hat.empty()) {
            v_hat_data = state.v_hat[0]->data<float>();
        }
        
        // Precompute bias-correction reciprocals and folded step/epsilon scalars once per tensor
        const float beta1 = adam_config_.beta1;
        const float one_minus_beta1 = 1.0f - beta1;
        const float beta2 = adam_config_.beta2;
        const float one_minus_beta2 = 1.0f - beta2;
        const float wd = adam_config_.weight_decay;
        const float lr_wd = adam_config_.learning_rate * wd;
        const float eps = adam_config_.epsilon;
        const float bias_correction1 = std::max(compute_bias_correction1(state.step), 1e-12f);
        const float bias_correction2 = std::max(compute_bias_correction2(state.step), 1e-12f);
        const float inv_bc1 = 1.0f / bias_correction1;
        const float inv_bc2 = 1.0f / bias_correction2;
        const float step_size = adam_config_.learning_rate * inv_bc1;
        const float sqrt_bc2 = std::sqrt(bias_correction2);
        const float step_size_eff = step_size * sqrt_bc2;
        const float eps_eff = eps * sqrt_bc2;

        const bool has_wd = (wd > 0.0f);
        const bool has_amsgrad = (adam_config_.amsgrad && v_hat_data != nullptr);
        if (has_wd) {
            if (has_amsgrad) {
                adam_update_kernel<true, true>(param_data, grad_data, m_data, v_data, v_hat_data,
                    numel, beta1, one_minus_beta1, beta2, one_minus_beta2, lr_wd,
                    step_size, inv_bc2, step_size_eff, eps_eff, eps);
            } else {
                adam_update_kernel<true, false>(param_data, grad_data, m_data, v_data, v_hat_data,
                    numel, beta1, one_minus_beta1, beta2, one_minus_beta2, lr_wd,
                    step_size, inv_bc2, step_size_eff, eps_eff, eps);
            }
        } else {
            if (has_amsgrad) {
                adam_update_kernel<false, true>(param_data, grad_data, m_data, v_data, v_hat_data,
                    numel, beta1, one_minus_beta1, beta2, one_minus_beta2, lr_wd,
                    step_size, inv_bc2, step_size_eff, eps_eff, eps);
            } else {
                adam_update_kernel<false, false>(param_data, grad_data, m_data, v_data, v_hat_data,
                    numel, beta1, one_minus_beta1, beta2, one_minus_beta2, lr_wd,
                    step_size, inv_bc2, step_size_eff, eps_eff, eps);
            }
        }
    }
}

void Adam::save_state(const std::string& path) const {
    std::ofstream file(path, std::ios::binary);
    if (!file.is_open()) {
        throw std::runtime_error("Failed to open file for saving Adam state: " + path);
    }
    
    // Save configuration
    file.write(reinterpret_cast<const char*>(&adam_config_.learning_rate), sizeof(float));
    file.write(reinterpret_cast<const char*>(&adam_config_.beta1), sizeof(float));
    file.write(reinterpret_cast<const char*>(&adam_config_.beta2), sizeof(float));
    file.write(reinterpret_cast<const char*>(&adam_config_.epsilon), sizeof(float));
    file.write(reinterpret_cast<const char*>(&adam_config_.weight_decay), sizeof(float));
    file.write(reinterpret_cast<const char*>(&adam_config_.amsgrad), sizeof(bool));
    
    // Save number of parameters
    size_t num_params = states_.size();
    file.write(reinterpret_cast<const char*>(&num_params), sizeof(size_t));
    
    // Save states for each parameter
    for (const auto& [param, state] : states_) {
        file.write(reinterpret_cast<const char*>(&state.step), sizeof(size_t));
        
        // Save first moment
        if (!state.m.empty()) {
            auto& m_tensor = state.m[0];
            int64_t m_size = m_tensor->numel();
            file.write(reinterpret_cast<const char*>(&m_size), sizeof(int64_t));
            file.write(reinterpret_cast<const char*>(m_tensor->data<float>()), m_size * sizeof(float));
        }
        
        // Save second moment
        if (!state.v.empty()) {
            auto& v_tensor = state.v[0];
            int64_t v_size = v_tensor->numel();
            file.write(reinterpret_cast<const char*>(&v_size), sizeof(int64_t));
            file.write(reinterpret_cast<const char*>(v_tensor->data<float>()), v_size * sizeof(float));
        }
        
        // Save v_hat for AMSGrad
        if (adam_config_.amsgrad && !state.v_hat.empty()) {
            auto& v_hat_tensor = state.v_hat[0];
            int64_t v_hat_size = v_hat_tensor->numel();
            file.write(reinterpret_cast<const char*>(&v_hat_size), sizeof(int64_t));
            file.write(reinterpret_cast<const char*>(v_hat_tensor->data<float>()), v_hat_size * sizeof(float));
        }
    }
    
    file.close();
}

void Adam::load_state(const std::string& path) {
    std::ifstream file(path, std::ios::binary);
    if (!file.is_open()) {
        throw std::runtime_error("Failed to open file for loading Adam state: " + path);
    }
    
    // Load configuration
    file.read(reinterpret_cast<char*>(&adam_config_.learning_rate), sizeof(float));
    file.read(reinterpret_cast<char*>(&adam_config_.beta1), sizeof(float));
    file.read(reinterpret_cast<char*>(&adam_config_.beta2), sizeof(float));
    file.read(reinterpret_cast<char*>(&adam_config_.epsilon), sizeof(float));
    file.read(reinterpret_cast<char*>(&adam_config_.weight_decay), sizeof(float));
    file.read(reinterpret_cast<char*>(&adam_config_.amsgrad), sizeof(bool));
    
    // Load number of parameters
    size_t num_params = 0;
    file.read(reinterpret_cast<char*>(&num_params), sizeof(size_t));
    if (!file.good()) {
        throw std::runtime_error("Failed to read Adam state header from: " + path);
    }
    
    // Note: Simplified metadata-only reload; full tensor matching requires named state keys.
    
    file.close();
}

void Adam::update_param(TensorPtr /* param */, const TensorPtr& /* grad */, OptimizerState& /* state */) {
    // This method is called by the base class
    // The main logic is in the step() method above
}

void Adam::init_state(const TensorPtr& param) {
    AdamState state;
    state.step = 0;
    
    // 🔧 Key fix: use StaticWeightArena for optimizer state (long-lived, not step-level arena)
    const size_t state_bytes = static_cast<size_t>(std::max<int64_t>(0, param->numel())) * sizeof(float);
    #ifdef USE_ARENA_ALLOCATOR
    auto& static_arena = memory::ArenaManager::instance().static_weights();
    
    // Allocate m buffer (momentum)
    float* m_buffer = static_cast<float*>(static_arena.allocate_static(state_bytes, "adam_m"));
    if (state_bytes > 0 && m_buffer != nullptr) std::memset(m_buffer, 0, state_bytes);
    auto m = std::make_shared<Tensor>(param->shape(), m_buffer, kFloat32, param->device(), true);
    state.m.push_back(m);
    
    // Allocate v buffer (variance)
    float* v_buffer = static_cast<float*>(static_arena.allocate_static(state_bytes, "adam_v"));
    if (state_bytes > 0 && v_buffer != nullptr) std::memset(v_buffer, 0, state_bytes);
    auto v = std::make_shared<Tensor>(param->shape(), v_buffer, kFloat32, param->device(), true);
    state.v.push_back(v);
    
    // Allocate v_hat for AMSGrad if needed
    if (adam_config_.amsgrad) {
        float* v_hat_buffer = static_cast<float*>(static_arena.allocate_static(state_bytes, "adam_v_hat"));
        if (state_bytes > 0 && v_hat_buffer != nullptr) std::memset(v_hat_buffer, 0, state_bytes);
        auto v_hat = std::make_shared<Tensor>(param->shape(), v_hat_buffer, kFloat32, param->device(), true);
        state.v_hat.push_back(v_hat);
    }
    #else
    // Fallback: traditional allocation (may enter step-level arena; riskier)
    auto m = std::make_shared<Tensor>(param->shape(), kFloat32, param->device());
    if (state_bytes > 0 && m->data<float>() != nullptr) std::memset(m->data<float>(), 0, state_bytes);
    state.m.push_back(m);
    
    auto v = std::make_shared<Tensor>(param->shape(), kFloat32, param->device());
    if (state_bytes > 0 && v->data<float>() != nullptr) std::memset(v->data<float>(), 0, state_bytes);
    state.v.push_back(v);
    
    if (adam_config_.amsgrad) {
        auto v_hat = std::make_shared<Tensor>(param->shape(), kFloat32, param->device());
        if (state_bytes > 0 && v_hat->data<float>() != nullptr) std::memset(v_hat->data<float>(), 0, state_bytes);
        state.v_hat.push_back(v_hat);
    }
    #endif
    
    states_[param] = std::move(state);
    
    // Silent init (avoid log noise)
    // OPS_LOG_DEBUG_F("Adam state initialized: %zu bytes (m+v)", state_bytes * 2);
}

float Adam::compute_bias_correction1(size_t step) const {
    return 1.0f - std::pow(adam_config_.beta1, static_cast<float>(step));
}

float Adam::compute_bias_correction2(size_t step) const {
    return 1.0f - std::pow(adam_config_.beta2, static_cast<float>(step));
}

void AdamState::to_file(const std::string& path) const {
        // [Translated]
    std::ofstream file(path, std::ios::binary);
    if (file.is_open()) {
        file.write(reinterpret_cast<const char*>(&step), sizeof(step));
        file.close();
    }
}

void AdamState::from_file(const std::string& path) {
        // [Translated]
    std::ifstream file(path, std::ios::binary);
    if (file.is_open()) {
        file.read(reinterpret_cast<char*>(&step), sizeof(step));
        file.close();
    }
}

} // namespace ops
