/**
 * @file optimizer.cpp
 * @brief Base Optimizer global gradient-norm calculation (4-way unrolled FP64
 *        accumulation with non-finite rejection) and ARM64 NEON gradient scaling.
 */

#include "optimizer.h"
#include <cmath>
#include <limits>
#include <stdexcept>

#if defined(__aarch64__)
#include <arm_neon.h>
#endif

#if defined(__GNUC__) || defined(__clang__)
#define OPT_RESTRICT __restrict__
#elif defined(_MSC_VER)
#define OPT_RESTRICT __restrict
#else
#define OPT_RESTRICT
#endif

namespace ops {

void Optimizer::clip_grad_norm(const std::vector<TensorPtr>& parameters, float max_norm) {
    if (!std::isfinite(max_norm) || max_norm < 0)
        throw std::invalid_argument("max_norm must be finite and nonnegative");
    float total_norm = compute_grad_norm(parameters);
    if (total_norm > max_norm) {
        float scale = max_norm / total_norm;
        scale_gradients(parameters, scale);
    }
}

float Optimizer::compute_grad_norm(const std::vector<TensorPtr>& parameters) {
    double total_norm = 0.0;
    for (auto& param : parameters) {
        if (!param)
            throw std::invalid_argument("Null parameter in gradient norm");
        if (param->grad()) {
            auto grad = param->grad();
            if (grad->dtype() != kFloat32 || grad->shape() != param->shape())
                throw std::invalid_argument("Gradient norm requires matching FP32 gradients");
            const float* OPT_RESTRICT grad_data = grad->data<float>();
            const int64_t n = grad->numel();
            // 4-way unrolled FP64 accumulation: finite float^2 <= 1.16e77 << DBL_MAX, so
            // any NaN/Inf in grad_data guarantees !std::isfinite(tensor_sum) without per-element checks.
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
            double tensor_sum = (s0 + s1) + (s2 + s3);
            for (; i < n; ++i) {
                const double v = static_cast<double>(grad_data[i]);
                tensor_sum += v * v;
            }
            if (!std::isfinite(tensor_sum))
                throw std::runtime_error("Non-finite gradient norm");
            total_norm += tensor_sum;
        }
    }
    const double norm = std::sqrt(total_norm);
    if (!std::isfinite(norm) || norm > std::numeric_limits<float>::max())
        throw std::runtime_error("Gradient norm exceeds FP32 range");
    return static_cast<float>(norm);
}

void Optimizer::scale_gradients(const std::vector<TensorPtr>& parameters, float scale) {
    for (auto& param : parameters) {
        if (param && param->grad()) {
            auto grad = param->grad();
            float* OPT_RESTRICT grad_data = grad->data<float>();
            const int64_t n = grad->numel();
            int64_t i = 0;
#if defined(__aarch64__)
            const float32x4_t vscale = vdupq_n_f32(scale);
            for (; i + 4 <= n; i += 4) {
                vst1q_f32(grad_data + i, vmulq_f32(vld1q_f32(grad_data + i), vscale));
            }
#endif
            for (; i < n; ++i) {
                grad_data[i] *= scale;
            }
        }
    }
}

} // namespace ops
