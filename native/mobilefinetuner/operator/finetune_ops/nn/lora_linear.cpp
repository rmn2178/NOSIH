/**
 * @file lora_linear.cpp
 * @brief LoRA-augmented linear layer implementation with fused Q8_0 quantized
 *        base matmul (forward + backward), zero-transpose A/B adapter dispatch,
 *        ARM64 NEON subcolumn updates, and reversible base-weight merging.
 */

#include "../core/quant_ops.h"//Quantize
#include "lora_linear.h"
#include "../core/ops.h"
#include "../core/autograd_engine.h"
#include "../core/backward_functions.h"
#include <atomic>
#include <cmath>
#include <chrono>
#include <mutex>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <iostream>
#include <algorithm>
#include <limits>
#include <stdexcept>

#if defined(__aarch64__)
#include <arm_neon.h>
#endif

#if defined(__GNUC__) || defined(__clang__)
#define LORA_RESTRICT __restrict__
#elif defined(_MSC_VER)
#define LORA_RESTRICT __restrict
#else
#define LORA_RESTRICT
#endif

namespace ops {

namespace {
float read_tensor_float(const TensorPtr& t, int64_t idx) {
    switch (t->dtype()) {
        case kFloat32:
            return t->data<float>()[idx];
        case kFloat16:
            return fp16_bits_to_float32(t->data<uint16_t>()[idx]);
        case kBFloat16:
            return bf16_bits_to_float32(t->data<uint16_t>()[idx]);
        default:
            throw std::runtime_error("LoRALinear: expected floating-point tensor storage");
    }
}

void write_tensor_float(const TensorPtr& t, int64_t idx, float value) {
    switch (t->dtype()) {
        case kFloat32:
            t->data<float>()[idx] = value;
            return;
        case kFloat16:
            t->data<uint16_t>()[idx] = float32_to_fp16_bits(value);
            return;
        case kBFloat16:
            t->data<uint16_t>()[idx] = float32_to_bf16_bits(value);
            return;
        default:
            throw std::runtime_error("LoRALinear: expected floating-point tensor storage");
    }
}

// Functional column addition keeps split Q/K/V adapters connected to autograd.
struct AddColumnsBackward : BackwardFunction {
    int64_t offset, width;
    AddColumnsBackward(int64_t o, int64_t w) : offset(o), width(w) {}
    std::vector<TensorPtr> apply(const TensorPtr& gradient) override {
        auto shape = gradient->shape();
        const int64_t columns = shape.back(), rows = gradient->numel() / columns;
        shape.back() = width;
        auto delta_gradient = zeros(shape, kFloat32, gradient->device());
        for (int64_t row = 0; row < rows; ++row)
            std::memcpy(delta_gradient->data<float>() + row * width,
                        gradient->data<float>() + row * columns + offset, width * sizeof(float));
        return {gradient, delta_gradient};
    }
};

TensorPtr add_lora_columns(const TensorPtr& base, const TensorPtr& delta, int64_t offset) {
    if (!base || !delta || base->ndim() < 2 || delta->ndim() != base->ndim() ||
        base->dtype() != kFloat32 || delta->dtype() != kFloat32) {
        throw std::invalid_argument("Invalid LoRA subcolumn update");
    }
    const auto& bshape = base->shape();
    const auto& dshape = delta->shape();
    for (size_t i = 0; i + 1 < bshape.size(); ++i) {
        if (bshape[i] != dshape[i]) {
            throw std::invalid_argument("Invalid LoRA subcolumn update");
        }
    }
    const int64_t columns = bshape.back();
    const int64_t width = dshape.back();
    if (offset < 0 || offset + width > columns) {
        throw std::invalid_argument("Invalid LoRA subcolumn update");
    }
    auto output = zeros(bshape, kFloat32, base->device());
    if (base->numel() > 0) {
        std::memcpy(output->data<float>(), base->data<float>(), static_cast<size_t>(base->numel()) * sizeof(float));
    }
    const int64_t rows = (columns > 0) ? (base->numel() / columns) : 0;
    float* LORA_RESTRICT out_base = output->data<float>();
    const float* LORA_RESTRICT delta_base = delta->data<float>();
    for (int64_t row = 0; row < rows; ++row) {
        float* LORA_RESTRICT dst = out_base + row * columns + offset;
        const float* LORA_RESTRICT src_d = delta_base + row * width;
        int64_t col = 0;
#if defined(__aarch64__)
        for (; col + 4 <= width; col += 4) {
            vst1q_f32(dst + col, vaddq_f32(vld1q_f32(dst + col), vld1q_f32(src_d + col)));
        }
#endif
        for (; col < width; ++col) {
            dst[col] += src_d[col];
        }
    }
    if (autograd::Engine::instance().is_enabled() &&
        (base->requires_grad() || delta->requires_grad())) {
        output->set_requires_grad(true);
        auto backward = std::make_shared<AddColumnsBackward>(offset, width);
#ifdef USE_NEW_AUTOGRAD_ENGINE
        autograd::Engine::instance().register_node(output, {base, delta}, backward);
#else
        output->set_grad_fn([base, delta, backward](const TensorPtr& go) {
            auto gradients = backward->apply(go);
            if (base->requires_grad())
                accumulate_gradient(base, gradients[0]);
            if (delta->requires_grad())
                accumulate_gradient(delta, gradients[1]);
            return gradients;
        });
#endif
    }
    return output;
}

struct EffectiveLoraShape {
    int64_t in_dim = 0;
    int64_t rank = 0;
    int64_t out_dim = 0;
    bool a_transposed = false;
    bool b_transposed = false;
};

EffectiveLoraShape infer_effective_lora_shape(const TensorPtr& A,
                                              const TensorPtr& B,
                                              int64_t in_dim) {
    if (!A || !B || A->ndim() != 2 || B->ndim() != 2) {
        throw std::runtime_error("LoRALinear: LoRA A/B must be 2D tensors");
    }

    EffectiveLoraShape shape;
    shape.in_dim = in_dim;
    if (A->shape()[0] == in_dim) {
        shape.rank = A->shape()[1];
        shape.a_transposed = false;
    } else if (A->shape()[1] == in_dim) {
        shape.rank = A->shape()[0];
        shape.a_transposed = true;
    } else {
        throw std::runtime_error("LoRALinear: LoRA A shape is incompatible with input dimension");
    }

    if (B->shape()[0] == shape.rank) {
        shape.out_dim = B->shape()[1];
        shape.b_transposed = false;
    } else if (B->shape()[1] == shape.rank) {
        shape.out_dim = B->shape()[0];
        shape.b_transposed = true;
    } else {
        throw std::runtime_error("LoRALinear: LoRA B shape is incompatible with rank");
    }

    return shape;
}

float lora_a_at(const TensorPtr& A, const EffectiveLoraShape& shape, int64_t in_idx, int64_t r_idx) {
    int64_t idx = shape.a_transposed
        ? r_idx * shape.in_dim + in_idx
        : in_idx * shape.rank + r_idx;
    return read_tensor_float(A, idx);
}

float lora_b_at(const TensorPtr& B, const EffectiveLoraShape& shape, int64_t r_idx, int64_t out_idx) {
    int64_t idx = shape.b_transposed
        ? out_idx * shape.rank + r_idx
        : r_idx * shape.out_dim + out_idx;
    return read_tensor_float(B, idx);
}

size_t tensor_nbytes(const TensorPtr& t) {
    return static_cast<size_t>(t->numel()) * DTypeUtils::size_of(t->dtype());
}

void apply_lora_delta_to_base(const TensorPtr& W, const LoRASlice& slice, float sign) {
    if (!DTypeUtils::is_floating_point(W->dtype())) {
        throw std::runtime_error("LoRALinear: merge requires floating-point base weights");
    }
    if (W->ndim() != 2) {
        throw std::runtime_error("LoRALinear: merge requires a 2D base weight");
    }

    const int64_t in_dim = W->shape()[0];
    const int64_t out_dim = W->shape()[1];
    const auto view = infer_effective_lora_shape(slice.A, slice.B, in_dim);
    const int64_t expected_cols = slice.cols > 0 ? slice.cols : view.out_dim;
    if (expected_cols != view.out_dim) {
        throw std::runtime_error("LoRALinear: LoRA slice cols do not match B output dimension");
    }
    if (slice.col0 < 0 || slice.col0 + view.out_dim > out_dim) {
        throw std::runtime_error("LoRALinear: LoRA slice range exceeds base weight width");
    }

    const float coeff = sign * slice.scale;
    if (slice.A->dtype() == kFloat32 && slice.B->dtype() == kFloat32) {
        const float* a_ptr = slice.A->data<float>();
        const float* b_ptr = slice.B->data<float>();
        std::vector<double> delta_row(static_cast<size_t>(view.out_dim));
        const bool w_f32 = (W->dtype() == kFloat32);
        float* w_f32_ptr = w_f32 ? W->data<float>() : nullptr;

        for (int64_t i = 0; i < in_dim; ++i) {
            std::fill(delta_row.begin(), delta_row.end(), 0.0);
            if (!view.b_transposed) {
                for (int64_t r = 0; r < view.rank; ++r) {
                    const double a_val = static_cast<double>(
                        view.a_transposed ? a_ptr[r * in_dim + i] : a_ptr[i * view.rank + r]);
                    const float* b_row = b_ptr + r * view.out_dim;
                    for (int64_t o = 0; o < view.out_dim; ++o) {
                        delta_row[static_cast<size_t>(o)] += a_val * static_cast<double>(b_row[o]);
                    }
                }
            } else {
                for (int64_t o = 0; o < view.out_dim; ++o) {
                    const float* b_row = b_ptr + o * view.rank;
                    double acc = 0.0;
                    for (int64_t r = 0; r < view.rank; ++r) {
                        const double a_val = static_cast<double>(
                            view.a_transposed ? a_ptr[r * in_dim + i] : a_ptr[i * view.rank + r]);
                        acc += a_val * static_cast<double>(b_row[r]);
                    }
                    delta_row[static_cast<size_t>(o)] = acc;
                }
            }

            if (w_f32) {
                float* w_row = w_f32_ptr + i * out_dim + slice.col0;
                for (int64_t o = 0; o < view.out_dim; ++o) {
                    w_row[o] += coeff * static_cast<float>(delta_row[static_cast<size_t>(o)]);
                }
            } else {
                const int64_t row_off = i * out_dim + slice.col0;
                for (int64_t o = 0; o < view.out_dim; ++o) {
                    const int64_t w_idx = row_off + o;
                    const float updated = read_tensor_float(W, w_idx) +
                                          coeff * static_cast<float>(delta_row[static_cast<size_t>(o)]);
                    write_tensor_float(W, w_idx, updated);
                }
            }
        }
    } else {
        for (int64_t i = 0; i < in_dim; ++i) {
            for (int64_t o = 0; o < view.out_dim; ++o) {
                double delta = 0.0;
                for (int64_t r = 0; r < view.rank; ++r) {
                    delta += static_cast<double>(lora_a_at(slice.A, view, i, r)) *
                             static_cast<double>(lora_b_at(slice.B, view, r, o));
                }
                const int64_t w_idx = i * out_dim + (slice.col0 + o);
                const float updated = read_tensor_float(W, w_idx) +
                                      coeff * static_cast<float>(delta);
                write_tensor_float(W, w_idx, updated);
            }
        }
    }
}

// Hand-written LoRA branch backward: only handles x/A/B
struct LoRADeltaBackward : public BackwardFunction {
    TensorPtr x_;
    TensorPtr A_eff_;  // [in, r]
    TensorPtr B_eff_;  // [r, out]
    TensorPtr A_orig_;
    TensorPtr B_orig_;
    float scale_;
    bool a_transposed_;  // Whether original A was [r,in]
    bool b_transposed_;  // Whether original B was [out,r]
    int64_t batch_, seq_, in_dim_, out_dim_, rank_;
    std::string debug_name_;

    LoRADeltaBackward(const TensorPtr& x,
                      const TensorPtr& A_eff,
                      const TensorPtr& B_eff,
                      const TensorPtr& A_orig,
                      const TensorPtr& B_orig,
                      float scale,
                      bool a_t,
                      bool b_t,
                      const std::string& dbg_name)
        : x_(x), A_eff_(A_eff), B_eff_(B_eff), A_orig_(A_orig), B_orig_(B_orig),
          scale_(scale), a_transposed_(a_t), b_transposed_(b_t), debug_name_(dbg_name) {
        const auto& xs = x_->shape();
        if (xs.size() < 2) {
            throw std::runtime_error("LoRADeltaBackward: input rank must be >= 2");
        }
        in_dim_ = xs.back();
        batch_ = (in_dim_ > 0) ? (x_->numel() / in_dim_) : 0;
        seq_ = 1;
        rank_ = A_eff_->shape()[1];
        out_dim_ = B_eff_->shape()[1];
    }

    std::vector<TensorPtr> apply(const TensorPtr& grad_output) override {
        const bool debug = std::getenv("LORA_LINEAR_TEST_DEBUG") != nullptr;
        const auto& gos = grad_output->shape();
        if (gos.size() < 2 || gos.back() != out_dim_) {
            throw std::runtime_error("LoRADeltaBackward: incompatible grad_output shape");
        }
        int64_t N = batch_ * seq_;

        const float* x_data = x_->data<float>();
        const float* A_data = A_eff_->data<float>(); // [in,r]
        const float* B_data = B_eff_->data<float>(); // [r,out]
        const float* go_data = grad_output->data<float>();

        const double dscale = static_cast<double>(scale_);

        // H = X @ A  [N, r] (cache-friendly row accumulation)
        std::vector<double> H(static_cast<size_t>(N * rank_), 0.0);
        for (int64_t n = 0; n < N; ++n) {
            const float* x_row = x_data + n * in_dim_;
            double* h_row = H.data() + n * rank_;
            for (int64_t d = 0; d < in_dim_; ++d) {
                const double xv = static_cast<double>(x_row[d]);
                const float* a_row = A_data + d * rank_;
                for (int64_t j = 0; j < rank_; ++j) {
                    h_row[j] += xv * static_cast<double>(a_row[j]);
                }
            }
        }

        // grad_B = scale * (H^T @ G) => [r, out] directly (or [out, r] if b_transposed_)
        std::vector<double> gB_acc(static_cast<size_t>(rank_ * out_dim_), 0.0);
        for (int64_t n = 0; n < N; ++n) {
            const double* h_row = H.data() + n * rank_;
            const float* go_row = go_data + n * out_dim_;
            for (int64_t j = 0; j < rank_; ++j) {
                const double hv = h_row[j] * dscale;
                double* acc_row = gB_acc.data() + j * out_dim_;
                for (int64_t o = 0; o < out_dim_; ++o) {
                    acc_row[o] += hv * static_cast<double>(go_row[o]);
                }
            }
        }
        TensorPtr grad_B;
        if (b_transposed_) {
            grad_B = zeros({out_dim_, rank_}, DType::kFloat32, grad_output->device());
            float* gB = grad_B->data<float>();
            for (int64_t o = 0; o < out_dim_; ++o) {
                for (int64_t j = 0; j < rank_; ++j) {
                    gB[o * rank_ + j] = static_cast<float>(gB_acc[static_cast<size_t>(j * out_dim_ + o)]);
                }
            }
        } else {
            grad_B = zeros({rank_, out_dim_}, DType::kFloat32, grad_output->device());
            float* gB = grad_B->data<float>();
            for (int64_t idx = 0; idx < rank_ * out_dim_; ++idx) {
                gB[idx] = static_cast<float>(gB_acc[static_cast<size_t>(idx)]);
            }
        }

        // Precompute U = scale * (G @ B^T)  [N, r] ONCE in O(N * out * r)
        std::vector<double> U(static_cast<size_t>(N * rank_), 0.0);
        for (int64_t n = 0; n < N; ++n) {
            const float* go_row = go_data + n * out_dim_;
            double* u_row = U.data() + n * rank_;
            for (int64_t j = 0; j < rank_; ++j) {
                const float* b_row = B_data + j * out_dim_;
                double sum = 0.0;
                for (int64_t o = 0; o < out_dim_; ++o) {
                    sum += static_cast<double>(go_row[o]) * static_cast<double>(b_row[o]);
                }
                u_row[j] = sum * dscale;
            }
        }

        // grad_A = X^T @ U => [in, r]
        std::vector<double> gA_acc(static_cast<size_t>(in_dim_ * rank_), 0.0);
        for (int64_t n = 0; n < N; ++n) {
            const float* x_row = x_data + n * in_dim_;
            const double* u_row = U.data() + n * rank_;
            for (int64_t d = 0; d < in_dim_; ++d) {
                const double xv = static_cast<double>(x_row[d]);
                double* acc_row = gA_acc.data() + d * rank_;
                for (int64_t j = 0; j < rank_; ++j) {
                    acc_row[j] += xv * u_row[j];
                }
            }
        }
        TensorPtr grad_A_final;
        if (a_transposed_) {
            grad_A_final = zeros({rank_, in_dim_}, DType::kFloat32, grad_output->device());
            float* gA = grad_A_final->data<float>();
            for (int64_t j = 0; j < rank_; ++j) {
                for (int64_t d = 0; d < in_dim_; ++d) {
                    gA[j * in_dim_ + d] = static_cast<float>(gA_acc[static_cast<size_t>(d * rank_ + j)]);
                }
            }
        } else {
            grad_A_final = zeros({in_dim_, rank_}, DType::kFloat32, grad_output->device());
            float* gA = grad_A_final->data<float>();
            for (int64_t idx = 0; idx < in_dim_ * rank_; ++idx) {
                gA[idx] = static_cast<float>(gA_acc[static_cast<size_t>(idx)]);
            }
        }

        // grad_input = U @ A^T => reshape [B, S, in]
        TensorPtr grad_input = nullptr;
        if (x_->requires_grad()) {
            auto grad_in = zeros({N, in_dim_}, DType::kFloat32, grad_output->device());
            float* gI = grad_in->data<float>();
            for (int64_t n = 0; n < N; ++n) {
                const double* u_row = U.data() + n * rank_;
                float* gi_row = gI + n * in_dim_;
                for (int64_t d = 0; d < in_dim_; ++d) {
                    const float* a_row = A_data + d * rank_;
                    double sum = 0.0;
                    for (int64_t j = 0; j < rank_; ++j) {
                        sum += u_row[j] * static_cast<double>(a_row[j]);
                    }
                    gi_row[d] = static_cast<float>(sum);
                }
            }
            grad_input = reshape(grad_in, x_->shape());
        }

        if (debug) {
            double max_gB = 0.0, max_gA = 0.0;
            const float* gB_data = grad_B->data<float>();
            const float* gA_data = grad_A_final->data<float>();
            for (int64_t i = 0; i < grad_B->numel(); ++i) {
                double v = std::abs(static_cast<double>(gB_data[i]));
                if (v > max_gB) max_gB = v;
            }
            for (int64_t i = 0; i < grad_A_final->numel(); ++i) {
                double v = std::abs(static_cast<double>(gA_data[i]));
                if (v > max_gA) max_gA = v;
            }
            std::cerr << "[LoRADeltaBackward] grad_A_max=" << max_gA
                      << " grad_B_max=" << max_gB;
            if (!debug_name_.empty()) std::cerr << " name=" << debug_name_;
            if (debug_name_.find("q_proj") != std::string::npos ||
                debug_name_.find("k_proj") != std::string::npos ||
                debug_name_.find("v_proj") != std::string::npos) {
                double max_go = 0.0;
                for (int64_t i = 0; i < grad_output->numel(); ++i) {
                    double v = std::abs(static_cast<double>(go_data[i]));
                    if (v > max_go) max_go = v;
                }
                std::cerr << " go_max=" << max_go;
            }
            std::cerr << std::endl;
        }

        return {grad_input, grad_A_final, grad_B};
    }
};

// ---------------------------------------------------------------------------
// Backward for the FUSED quantized base matmul (y = x @ Wq^T).
//
// The base weight is frozen, so dL/dWq is not needed. The only gradient that
// must propagate is dL/dx = grad_output @ Wq   (shape [N, M] @ [M, K] -> [N, K]),
// computed by matmul_q8_0_rhs_T directly from the int8 blocks -- no fp32 copy
// of the weight is ever materialised.
// ---------------------------------------------------------------------------
struct QuantBaseMatmulBackward : public BackwardFunction {
    TensorPtr x_;
    std::shared_ptr<const std::vector<block_q8_0>> wq_;
    int64_t m_, k_;

    QuantBaseMatmulBackward(const TensorPtr& x,
                            std::shared_ptr<const std::vector<block_q8_0>> wq,
                            int64_t m, int64_t k)
        : x_(x), wq_(std::move(wq)), m_(m), k_(k) {}

    std::vector<TensorPtr> apply(const TensorPtr& grad_output) override {
        if (!x_ || !grad_output || !wq_) {
            throw std::runtime_error("QuantBaseMatmulBackward: null tensor or quantized weight");
        }
        if (m_ <= 0 || k_ <= 0 || k_ % Q8_0_BLOCK_SIZE != 0) {
            throw std::runtime_error(
                "QuantBaseMatmulBackward: invalid dimensions (M > 0 and K must be a positive multiple of 32)");
        }
        if (grad_output->dtype() != DType::kFloat32) {
            throw std::runtime_error(
                "QuantBaseMatmulBackward: grad_output must be kFloat32");
        }
        if (grad_output->numel() % m_ != 0) {
            throw std::runtime_error(
                "QuantBaseMatmulBackward: grad_output numel is not divisible by M");
        }
        const int64_t n = grad_output->numel() / m_;
        if (n * k_ != x_->numel()) {
            throw std::runtime_error(
                "QuantBaseMatmulBackward: grad_output rows do not match input x shape");
        }
        const size_t expected_blocks =
            static_cast<size_t>(m_) * static_cast<size_t>(k_ / Q8_0_BLOCK_SIZE);
        if (wq_->size() < expected_blocks) {
            throw std::runtime_error(
                "QuantBaseMatmulBackward: quantized weight buffer is smaller than expected");
        }

        const float* g = grad_output->data<float>();
        auto grad_x = zeros(x_->shape(), DType::kFloat32, grad_output->device());
        float* gx = grad_x->data<float>();

        matmul_q8_0_rhs_T(g, wq_->data(), gx, n, m_, k_);

        return {grad_x};
    }
};
}  // namespace


bool LoRALinear::quantize_base_weight_q8_0(bool allow_skip) {
    if (!W_) {
        throw std::runtime_error("LoRALinear::quantize_base_weight_q8_0: W_ is null");
    }
    if (W_->ndim() != 2) {
        throw std::runtime_error("quantize_base_weight_q8_0: W_ must be 2D");
    }
    if (W_->dtype() != DType::kFloat32) {
        throw std::runtime_error("quantize_base_weight_q8_0: W_ must be kFloat32");
    }

    const int64_t K = W_->shape()[0];   // in_features
    const int64_t M = W_->shape()[1];   // out_features
    if (K <= 0 || M <= 0 || K > std::numeric_limits<int>::max() / M) {
        throw std::runtime_error(
            "quantize_base_weight_q8_0: weight shape invalid or element count exceeds INT_MAX");
    }
    const int64_t n = K * M;

    // The fused kernel keeps the quantized buffer row-major [M, K] so that, for
    // a fixed out-feature j, the whole K row is contiguous. Caching the
    // transposed copy therefore requires K to be a whole number of blocks.
    //
    // KNOWN LIMITATION: Q8_0 is a block format (32 elements per block) and this
    // implementation does no padding, so a layer whose in_features is not a
    // multiple of 32 cannot be represented. Real checkpoints do contain such
    // layers. Rather than aborting a demo, allow_skip leaves the layer in fp32.
    if (n % Q8_0_BLOCK_SIZE != 0 || K % Q8_0_BLOCK_SIZE != 0) {
        const std::string msg =
            "LoRALinear: skipping Q8_0 quantization for weight [" +
            std::to_string(K) + ", " + std::to_string(M) +
            "] -- in_features is not a multiple of 32 (Q8_0 block size). "
            "Layer stays fp32.";
        if (!allow_skip) {
            throw std::runtime_error(msg);
        }
        std::cerr << "[WARN] " << msg << std::endl;
        is_quantized_ = false;
        quantized_weight_ = std::make_shared<std::vector<block_q8_0>>();
        quantized_numel_ = 0;
        return false;
    }

    auto new_blocks = std::make_shared<std::vector<block_q8_0>>(
        static_cast<size_t>(n / Q8_0_BLOCK_SIZE));

    // W_ is stored [K, M]; the Q8_0 buffer we build is [M, K] (transposed).
    // Transposing here is a one-off O(K*M) layout change and lets every
    // subsequent forward read a contiguous K row per output feature.
    const float* w_data = W_->data<float>();
    std::vector<float> w_t(static_cast<size_t>(n));
    constexpr int64_t TB = 32;
    for (int64_t k0 = 0; k0 < K; k0 += TB) {
        const int64_t kend = std::min(k0 + TB, K);
        for (int64_t j0 = 0; j0 < M; j0 += TB) {
            const int64_t jend = std::min(j0 + TB, M);
            for (int64_t kk = k0; kk < kend; ++kk) {
                const float* src_row = w_data + kk * M;
                for (int64_t j = j0; j < jend; ++j) {
                    w_t[static_cast<size_t>(j) * K + kk] = src_row[j];
                }
            }
        }
    }

    quantize_row_q8_0_ref(w_t.data(), new_blocks->data(), static_cast<int>(n));

    quantized_weight_ = std::move(new_blocks);
    quantized_numel_ = n;
    is_quantized_ = true;
    q8_k_ = K;
    q8_m_ = M;
    return true;
}

void LoRALinear::adopt_quantized_weight(int64_t K, int64_t M,
                                        std::vector<block_q8_0> blocks) {
    if (K <= 0 || M <= 0 || K % Q8_0_BLOCK_SIZE != 0) {
        throw std::runtime_error(
            "adopt_quantized_weight: bad shape (K must be a positive multiple of 32)");
    }
    if (static_cast<int64_t>(blocks.size()) != (K / Q8_0_BLOCK_SIZE) * M) {
        throw std::runtime_error("adopt_quantized_weight: block count does not match K*M/32");
    }
    quantized_weight_ = std::make_shared<std::vector<block_q8_0>>(std::move(blocks));
    quantized_numel_ = K * M;
    q8_k_ = K;
    q8_m_ = M;
    is_quantized_ = true;
}

void LoRALinear::attach_lora(const TensorPtr& A, const TensorPtr& B,
                             float scale, int col0, int cols) {
    if (!A || !B) {
        throw std::runtime_error("LoRALinear::attach_lora: A and B must not be null");
    }
    
    // Shape checks
    if (A->ndim() != 2 || B->ndim() != 2) {
        throw std::runtime_error("LoRALinear::attach_lora: A and B must be 2D");
    }
    
    int64_t out_cols = cols;
    if (out_cols <= 0) {
        int64_t base_in_dim = W_ ? (W_->shape().empty() ? A->shape()[0] : W_->shape()[0])
                                 : (q8_k_ > 0 ? q8_k_ : A->shape()[0]);
        out_cols = infer_effective_lora_shape(A, B, base_in_dim).out_dim;
    }
    
    // LoRA parameters require gradients
    A->set_requires_grad(true);
    B->set_requires_grad(true);
    
    slices_.emplace_back(A, B, scale, col0, out_cols);
}

void LoRALinear::set_dropout(float probability, uint64_t seed) {
    if (!std::isfinite(probability) || probability < 0 || probability >= 1)
        throw std::invalid_argument("LoRA dropout must be finite and in [0,1)");
    dropout_ = probability;
    dropout_rng_.seed(static_cast<uint32_t>(seed));
}

void LoRALinear::clear_lora() {
    if (merged_) {
        unmerge_from_base();
    }
    slices_.clear();
    merged_ = false;
    merge_backup_.clear();
    merge_backup_q8_.reset();
}

std::vector<std::pair<std::string, TensorPtr>> LoRALinear::debug_params() const {
    std::vector<std::pair<std::string, TensorPtr>> result;
    for (size_t i = 0; i < slices_.size(); ++i) {
        std::string prefix = debug_name_.empty() ? ("lora_" + std::to_string(i)) : debug_name_;
        result.emplace_back(prefix + "_lora_A_default_weight", slices_[i].A);
        result.emplace_back(prefix + "_lora_B_default_weight", slices_[i].B);
    }
    return result;
}

TensorPtr LoRALinear::forward(const TensorPtr& x) const {
    // A layer has no fp32 base in two situations: the frozen-weight offload
    // feature released it, or this layer was loaded from a Q8_0 checkpoint and
    // carries int8 blocks instead. Only the former is an error.
    if (!x || x->ndim() < 2) {
        throw std::invalid_argument("LoRALinear::forward: input x must be non-null with ndim >= 2");
    }
    if (!W_ && !is_quantized_) {
        throw std::logic_error("LoRALinear base is offloaded; reload before forward");
    }
    // Base weight tensor for the generic path (unquantized layers only).
    TensorPtr W_eff = W_;
    const bool debug = std::getenv("LORA_LINEAR_TEST_DEBUG") != nullptr;
    auto log_shape = [&](const std::string& tag, const TensorPtr& a, const TensorPtr& b) {
        if (!debug) return;
        std::cerr << "[LoRALinear] " << tag
                  << " A_shape=";
        if (a) {
            const auto& s = a->shape();
            std::cerr << "[";
            for (size_t i = 0; i < s.size(); ++i) {
                std::cerr << s[i] << (i + 1 == s.size() ? "" : ",");
            }
            std::cerr << "]";
        } else {
            std::cerr << "null";
        }
        std::cerr << " B_shape=";
        if (b) {
            const auto& s = b->shape();
            std::cerr << "[";
            for (size_t i = 0; i < s.size(); ++i) {
                std::cerr << s[i] << (i + 1 == s.size() ? "" : ",");
            }
            std::cerr << "]";
        } else {
            std::cerr << "null";
        }
        std::cerr << " A_ptr=" << a.get() << " B_ptr=" << b.get() << std::endl;
    };

    // Base branch: y = x @ W + b
    //
    // Paths:
    //   * fused (default for quantized layers) -- reads the int8 Q8_0 blocks
    //     directly, no fp32 copy of the weight is ever materialised.
    //   * dequantise-then-matmul -- used only as a fallback when the layer is
    //     quantized but the fused kernel cannot run (K not a multiple of 32).
    //
    // NOTE: an unquantized layer with in_features not a multiple of 32 simply
    // stays on the fp32 path -- quantize_base_weight_q8_0() refuses to mark such
    // a layer as quantized (see its allow_skip handling).
    const bool can_use_fused =
        is_quantized_ && quantized_weight_ && !quantized_weight_->empty() &&
        q8_k_ > 0 && q8_m_ > 0 && (q8_k_ % Q8_0_BLOCK_SIZE == 0) &&
        x->dtype() == DType::kFloat32 && x->shape().back() == q8_k_;

    TensorPtr y;
    if (can_use_fused) {
        // W_ is stored [K, M]; the Q8_0 buffer is the transposed [M, K] layout,
        // so y2d[i][j] = dot(x_row_i, q8_row_j).
        const int64_t k = q8_k_;   // in_features
        const int64_t m = q8_m_;   // out_features

        const auto& x_shape = x->shape();
        const int64_t n = x->numel() / k;
        const int64_t kb = k / Q8_0_BLOCK_SIZE;

        // Optional instrumentation: attributes time to the activation
        // quantization, the kernel, and the output-buffer allocation.
        static const bool prof = std::getenv("QLORA_PROFILE_FUSED") != nullptr;
        static std::mutex prof_mutex;
        static double p_quant_ms = 0.0, p_kernel_ms = 0.0, p_alloc_ms = 0.0;
        static double p_deq_ms = 0.0, p_fp32mm_ms = 0.0;
        static int64_t p_calls = 0;
        static std::atomic<bool> announced{false};
        if (!announced.exchange(true, std::memory_order_relaxed)) {
            std::fprintf(stderr, "[QLoRA-fused] FIRST CALL: prof=%d n=%lld k=%lld m=%lld\n",
                         (int)prof, (long long)n, (long long)k, (long long)m);
        }

        auto pg_now = [] {
            using clk = std::chrono::steady_clock;
            return std::chrono::duration<double, std::milli>(
                       clk::now().time_since_epoch()).count();
        };
        const double pg_t0 = prof ? pg_now() : 0.0;

        // Quantize the ACTIVATIONS as well. This buffer is scratch: it is
        // rebuilt on every forward call and never stored. Its only purpose is
        // to make both dot-product operands int8, so the inner loop is integer
        // arithmetic instead of float.
        thread_local std::vector<block_q8_0> x_q8;
        const size_t x_q8_needed = static_cast<size_t>(n * kb);
        if (x_q8.size() < x_q8_needed) {
            x_q8.resize(x_q8_needed);
        }
        const double pg_t1 = prof ? pg_now() : 0.0;
        quantize_activations_q8_0(x->data<float>(), x_q8.data(), n, k);

        const double pg_t2 = prof ? pg_now() : 0.0;
        auto y2d = zeros({n, m}, DType::kFloat32, x->device());

        const double pg_t3 = prof ? pg_now() : 0.0;
        static const char* tile_env = std::getenv("QLORA_TILE_ROWS");
        const int64_t tile_rows = tile_env ? std::atoll(tile_env) : 128;
        matmul_q8_0_q8_0_tiled(x_q8.data(), quantized_weight_->data(),
                               y2d->data<float>(), n, m, k, tile_rows);
        const double pg_t4 = prof ? pg_now() : 0.0;

        if (prof) {
            // A/B on the SAME data and shapes: the fused int8 kernel versus a
            // dequantize-then-fp32 matmul.
            const double ta0 = pg_now();
            std::vector<float> w_deq(static_cast<size_t>(m) * k);
            dequantize_row_q8_0(quantized_weight_->data(), w_deq.data(),
                                static_cast<int>(m * k));
            auto w_eff = std::make_shared<Tensor>(
                std::vector<int64_t>{m, k}, w_deq.data(), kFloat32, kCPU, true);
            const double ta1 = pg_now();
            auto y_ref = matmul_rhs_T(x, w_eff);
            const double ta2 = pg_now();

            std::lock_guard<std::mutex> prof_lock(prof_mutex);
            p_calls++;
            p_alloc_ms += (pg_t1 - pg_t0) + (pg_t3 - pg_t2);
            p_quant_ms += (pg_t2 - pg_t1);
            p_kernel_ms += (pg_t4 - pg_t3);
            p_deq_ms += (ta1 - ta0);
            p_fp32mm_ms += (ta2 - ta1);

            if (p_calls <= 3 || (p_calls % 500) == 0) {
                std::fprintf(stderr,
                    "[QLoRA-profile] call=%lld n=%lld k=%lld m=%lld | "
                    "int8_kernel=%.2fms  dequant=%.2fms  fp32_matmul=%.2fms | "
                    "cum kernel=%.1f quant=%.1f deq=%.1f fp32mm=%.1f alloc=%.1f ms\n",
                    (long long)p_calls, (long long)n, (long long)k, (long long)m,
                    pg_t4 - pg_t3, ta1 - ta0, ta2 - ta1,
                    p_kernel_ms, p_quant_ms, p_deq_ms, p_fp32mm_ms, p_alloc_ms);
            }
        } else if (std::getenv("QLORA_PROFILE_FUSED") != nullptr) {
            // env var set but this static was initialised earlier without it
            std::fprintf(stderr, "[QLoRA-profile] WARNING: profiling flag not latched\n");
        }

        // Propagate to x only when x actually needs a gradient.
        // set_grad_fn is honoured by both the new autograd engine and the
        // legacy path (see autograd_engine.cpp), and needs no access to the
        // engine-internal register_backward().
        if (autograd::Engine::instance().is_enabled() && x->requires_grad()) {
            y2d->set_requires_grad(true);
            std::shared_ptr<const std::vector<block_q8_0>> wq_ref = quantized_weight_;
            auto backward_fn =
                std::make_shared<QuantBaseMatmulBackward>(x, std::move(wq_ref), m, k);
            // Register the node with the engine so the dL/dx it returns is
            // actually routed to x.
            ops::autograd::Engine::instance().register_node(y2d, {x}, backward_fn);
        }

        // Restore the leading batch dims, replacing the last (in-feature) axis
        // with the out-feature count -- NOT with x's last dim.
        std::vector<int64_t> out_shape = x_shape;
        out_shape.back() = m;
        y = reshape(y2d, out_shape);
    } else {
        // Unquantized base weight: the generic matmul path.
        if (!W_eff) {
            throw std::runtime_error(
                "LoRALinear::forward: fp32 base weight absent (loaded from an int8 "
                "checkpoint); only the quantized path is available for this layer");
        }
        log_shape("base matmul", x, W_eff);
        try {
            y = matmul(x, W_eff);
        } catch (const std::exception& e) {
            if (debug) {
                std::cerr << "[LoRALinear] base matmul threw: " << e.what() << std::endl;
            }
            throw;
        }
    }
    if (b_) {
        y = add(y, b_);
    }
    
    // LoRA delta: Σ scale * (x @ A @ B)
    if (!slices_.empty() && !merged_) {
        auto lora_input = x;
        if (dropout_ > 0 && training_ && autograd::Engine::instance().is_enabled()) {
            auto mask = zeros(x->shape(), kFloat32, x->device());
            float* mask_data = mask->data<float>();
            const int64_t mask_numel = mask->numel();
            const float inv_keep = 1.0f / (1.0f - dropout_);
            std::bernoulli_distribution keep(1.0 - dropout_);
            for (int64_t i = 0; i < mask_numel; ++i)
                mask_data[i] = keep(dropout_rng_) ? inv_keep : 0.0f;
            lora_input = mul(x, mask);
        }
        const int64_t w0 = is_quantized_ ? q8_k_ : W_->shape()[0];
        const int64_t w1 = is_quantized_ ? q8_m_ : W_->shape()[1];
        const auto& x_shape = x->shape();
        const int64_t in_dim = x_shape.back();
        const int64_t leading_rows = (in_dim > 0) ? (x->numel() / in_dim) : 0;
        // Handle W_ shaped as either [out,in] or [in,out]
        const int64_t out_dim = (w1 == in_dim) ? w0 : (w0 == in_dim ? w1 : w0);
        // Hoist 2D reshape outside slice loop (avoids redundant nodes on multi-slice QKV layers)
        auto X2d = (x_shape.size() == 2) ? lora_input : reshape(lora_input, {leading_rows, in_dim}); // [N, in]

        for (const auto& slice : slices_) {
            if (!slice.A->requires_grad()) {
                const_cast<Tensor*>(slice.A.get())->set_requires_grad(true);
            }
            if (!slice.B->requires_grad()) {
                const_cast<Tensor*>(slice.B.get())->set_requires_grad(true);
            }

            // Detect A/B layout without materializing transpose copies (use matmul_rhs_T when transposed)
            const auto& sa = slice.A->shape();
            const bool a_transposed = (sa[0] != in_dim && sa[1] == in_dim);
            const int64_t r = a_transposed ? sa[0] : sa[1];

            const auto& sb = slice.B->shape();
            const bool b_transposed = (sb[0] != r && sb[1] == r);
            if (!b_transposed && sb[0] != r) {
                if (debug) {
                    std::cerr << "[LoRALinear] B shape mismatch: B=[" << sb[0] << "," << sb[1]
                              << "], r=" << r
                              << " a_transposed=" << a_transposed
                              << " b_transposed=" << b_transposed << std::endl;
                }
                throw std::runtime_error("LoRA B shape mismatch");
            }
            const int64_t slice_out_dim = b_transposed ? sb[0] : sb[1];

            if (slice.col0 < 0 || slice.cols <= 0 || int64_t(slice.col0) + slice.cols > out_dim ||
                slice_out_dim != slice.cols)
                throw std::invalid_argument(
                    "LoRA slice range/width does not match the output matrix");

            // delta = ((x @ A) * scale) @ B: scale the tiny [N, r] bottleneck instead of [N, out_slice]
            log_shape("xA matmul", X2d, slice.A);
            auto xA2d = a_transposed ? matmul_rhs_T(X2d, slice.A) : matmul(X2d, slice.A); // [N, r]
            if (slice.scale != 1.0f) {
                xA2d = mul(xA2d, slice.scale);
            }
            log_shape("delta matmul", xA2d, slice.B);
            auto delta2d = b_transposed ? matmul_rhs_T(xA2d, slice.B) : matmul(xA2d, slice.B); // [N, out_slice]
            std::vector<int64_t> delta_shape = x_shape;
            delta_shape.back() = slice_out_dim;
            auto delta = (delta_shape.size() == 2) ? delta2d : reshape(delta2d, delta_shape);

            if (slice.cols == out_dim && slice.col0 == 0) {
                y = add(y, delta);
            } else {
                y = add_lora_columns(y, delta, slice.col0);
            }
        }
    }
    
    return y;
}

// Rebuild the Q8_0 blocks from an fp32 [K, M] buffer (transposed to [M, K]
// first, which is the layout the quantized buffer uses).
void LoRALinear::requantize_from_fp32(const float* w, int64_t K, int64_t M) {
    if (!w || K <= 0 || M <= 0 || K % Q8_0_BLOCK_SIZE != 0) {
        throw std::runtime_error("LoRALinear::requantize_from_fp32: invalid buffer or shape");
    }
    if (K > std::numeric_limits<int>::max() / M) {
        throw std::runtime_error(
            "LoRALinear::requantize_from_fp32: weight element count exceeds INT_MAX");
    }
    const int64_t n = K * M;
    std::vector<float> w_t(static_cast<size_t>(n));
    constexpr int64_t TB = 32;
    for (int64_t k0 = 0; k0 < K; k0 += TB) {
        const int64_t kend = std::min(k0 + TB, K);
        for (int64_t j0 = 0; j0 < M; j0 += TB) {
            const int64_t jend = std::min(j0 + TB, M);
            for (int64_t kk = k0; kk < kend; ++kk) {
                const float* src_row = w + kk * M;
                for (int64_t j = j0; j < jend; ++j) {
                    w_t[static_cast<size_t>(j) * K + kk] = src_row[j];
                }
            }
        }
    }
    auto new_blocks = std::make_shared<std::vector<block_q8_0>>(
        static_cast<size_t>(n / Q8_0_BLOCK_SIZE));
    quantize_row_q8_0_ref(w_t.data(), new_blocks->data(), static_cast<int>(n));
    quantized_weight_ = std::move(new_blocks);
    quantized_numel_ = n;
    q8_k_ = K;
    q8_m_ = M;
}

// Materialise the quantized blocks as an fp32 [K, M] tensor.
TensorPtr LoRALinear::dequantize_to_fp32() const {
    if (!quantized_weight_ || quantized_weight_->empty()) {
        throw std::runtime_error("LoRALinear::dequantize_to_fp32: quantized_weight_ is empty");
    }
    const int64_t K = q8_k_;
    const int64_t M = q8_m_;
    const int64_t kb = K / Q8_0_BLOCK_SIZE;
    auto out = zeros({K, M}, DType::kFloat32, kCPU);
    std::vector<float> tmp(static_cast<size_t>(M) * K);
    for (int64_t o = 0; o < M; ++o) {
        dequantize_row_q8_0(quantized_weight_->data() + o * kb,
                            tmp.data() + o * K, static_cast<int>(K));
    }
    float* dst = out->data<float>();
    constexpr int64_t TB = 32;
    for (int64_t o0 = 0; o0 < M; o0 += TB) {
        const int64_t oend = std::min(o0 + TB, M);
        for (int64_t k0 = 0; k0 < K; k0 += TB) {
            const int64_t kend = std::min(k0 + TB, K);
            for (int64_t o = o0; o < oend; ++o) {
                const float* src_row = tmp.data() + static_cast<size_t>(o) * K;
                for (int64_t kk = k0; kk < kend; ++kk) {
                    dst[kk * M + o] = src_row[kk];
                }
            }
        }
    }
    return out;
}

void LoRALinear::merge_to_base() {
    if (merged_ || slices_.empty()) return;

    // Quantized base: fold the delta into an fp32 view and re-quantize. The
    // previous behaviour (merge into W_ only) was worse than doing nothing --
    // forward() reads the blocks, so the adapter's contribution vanished while
    // `merged_` suppressed the LoRA branch, silently discarding the delta.
    if (is_quantized_) {
        auto prev_q8 = quantized_weight_;
        if (W_) {
            if (W_->dtype() != DType::kFloat32) {
                throw std::runtime_error("LoRALinear::merge_to_base: quantized layer base W_ must be kFloat32");
            }
            auto merged_w = W_->clone();
            for (const auto& slice : slices_) {
                apply_lora_delta_to_base(merged_w, slice, +1.0f);
            }
            const size_t nbytes = tensor_nbytes(W_);
            std::vector<uint8_t> backup(nbytes);
            if (nbytes != 0) {
                std::memcpy(backup.data(), W_->data_ptr(), nbytes);
            }
            requantize_from_fp32(merged_w->data<float>(), q8_k_, q8_m_);
            merge_backup_ = std::move(backup);
            if (nbytes != 0) {
                std::memcpy(W_->data_ptr(), merged_w->data_ptr(), nbytes);
            }
        } else {
            auto base = dequantize_to_fp32();
            for (const auto& slice : slices_) {
                apply_lora_delta_to_base(base, slice, +1.0f);
            }
            requantize_from_fp32(base->data<float>(), q8_k_, q8_m_);
        }
        merge_backup_q8_ = std::move(prev_q8);
        merged_ = true;
        return;
    }

    if (!W_) {
        throw std::runtime_error("LoRALinear::merge_to_base: no base weight");
    }

    const size_t nbytes = tensor_nbytes(W_);
    merge_backup_.resize(nbytes);
    if (nbytes != 0) {
        std::memcpy(merge_backup_.data(), W_->data_ptr(), nbytes);
    }

    for (const auto& slice : slices_) {
        apply_lora_delta_to_base(W_, slice, +1.0f);
    }
    
    merged_ = true;
}

void LoRALinear::unmerge_from_base() {
    if (!merged_ || slices_.empty()) return;

    // Restore the pre-merge Q8_0 blocks (and the fp32 base if it was touched).
    if (is_quantized_ && merge_backup_q8_) {
        quantized_weight_ = std::move(merge_backup_q8_);
        merge_backup_q8_.reset();
        if (W_ && !merge_backup_.empty()) {
            const size_t nb = tensor_nbytes(W_);
            if (nb == merge_backup_.size()) {
                std::memcpy(W_->data_ptr(), merge_backup_.data(), nb);
            }
            merge_backup_.clear();
        }
        merged_ = false;
        return;
    }

    if (W_) {
        const size_t nbytes = tensor_nbytes(W_);
        if (!merge_backup_.empty()) {
            if (merge_backup_.size() != nbytes) {
                throw std::runtime_error("LoRALinear::unmerge_from_base: merge backup size mismatch");
            }
            if (nbytes != 0) {
                std::memcpy(W_->data_ptr(), merge_backup_.data(), nbytes);
            }
            merge_backup_.clear();
            merged_ = false;
            return;
        }

        for (const auto& slice : slices_) {
            apply_lora_delta_to_base(W_, slice, -1.0f);
        }
    }
    
    merged_ = false;
}

std::vector<TensorPtr> LoRALinear::trainable_parameters() const {
    std::vector<TensorPtr> params;
    params.reserve(slices_.size() * 2);
    for (const auto& slice : slices_) {
        params.push_back(slice.A);
        params.push_back(slice.B);
    }
    return params;
}

}  // namespace ops
