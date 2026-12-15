/**
 * @file ops.cpp
 * @brief High-performance C++17 CPU operator and SIMD GEMM implementation for
 *        MobileFineTuner / NOSIH :mft-sdk (ARM64 NEON FMA, x86 AVX2/SSE2, portable).
 *
 * Implements cache-blocked 4x8 packed-panel GEMM microkernels (NN/NT and
 * FP16/BF16 mixed-precision weight paths), LayerNorm/RMSNorm, activations,
 * RoPE, SwiGLU, reductions, and autograd node registration with strict
 * IEEE-754 safety (zero -ffast-math reliance).
 */

#include "ops.h"
#include "backward_functions.h"
#include "autograd_engine.h"
#include "tensor_copy.h"
#include <atomic>
#include <cmath>
#include <algorithm>
#include <numeric>
#include <cstring>
#include <cstdint>
#include <cstdlib>
#include <iostream>

#if defined(__aarch64__)
#include <arm_neon.h>
#elif defined(__AVX2__)
#include <immintrin.h>
#elif defined(__SSE2__)
#include <emmintrin.h>
#endif

#if defined(__GNUC__) || defined(__clang__)
#define OPS_RESTRICT __restrict__
#elif defined(_MSC_VER)
#define OPS_RESTRICT __restrict
#else
#define OPS_RESTRICT
#endif

#ifdef USE_BLAS
  #if defined(__APPLE__)
    #include <Accelerate/Accelerate.h>
  #else
    #include <cblas.h>
  #endif
#endif

// 默认使用纯 C++，当启用 USE_BLAS 时走 BLAS 实现

namespace ops {

// Helper: register node with new engine (if enabled) or fallback to legacy
namespace {
    inline bool autograd_active() {
        const auto& engine = autograd::Engine::instance();
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        return engine.is_enabled() || engine.is_capturing();
        #else
        return engine.is_enabled();
        #endif
    }

    [[maybe_unused]] void register_backward(const TensorPtr& output,
                                            const std::vector<TensorPtr>& inputs,
                                            BackwardFunctionPtr backward_fn) {
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        try {
            autograd::Engine::instance().register_node(output, inputs, backward_fn);
        } catch (const std::exception& e) {
            std::cerr << "[register_backward] Exception: " << e.what() << std::endl;
            throw;
        } catch (...) {
            std::cerr << "[register_backward] Unknown exception" << std::endl;
            throw;
        }
        #else
        (void)output;
        (void)inputs;
        (void)backward_fn;
        // Legacy: set grad_fn that calls accumulate_gradient
        // (kept for backward compatibility)
        #endif
    }
}

namespace {

// ============================================================================
// High-performance CPU GEMM microkernels (ARM64 NEON, x86 AVX2/SSE2, portable)
// ============================================================================

inline void gemm_microkernel_4x8_full(
    const float* OPS_RESTRICT a0, const float* OPS_RESTRICT a1,
    const float* OPS_RESTRICT a2, const float* OPS_RESTRICT a3,
    const float* OPS_RESTRICT bp,
    float* OPS_RESTRICT c0, float* OPS_RESTRICT c1,
    float* OPS_RESTRICT c2, float* OPS_RESTRICT c3,
    int64_t tile_k, bool first_k) {
#if defined(__aarch64__)
    float32x4_t c00, c01, c10, c11, c20, c21, c30, c31;
    if (first_k) {
        c00 = c01 = c10 = c11 = c20 = c21 = c30 = c31 = vdupq_n_f32(0.0f);
    } else {
        c00 = vld1q_f32(c0);     c01 = vld1q_f32(c0 + 4);
        c10 = vld1q_f32(c1);     c11 = vld1q_f32(c1 + 4);
        c20 = vld1q_f32(c2);     c21 = vld1q_f32(c2 + 4);
        c30 = vld1q_f32(c3);     c31 = vld1q_f32(c3 + 4);
    }
    for (int64_t k = 0; k < tile_k; ++k) {
        const float32x4_t b0 = vld1q_f32(bp);
        const float32x4_t b1 = vld1q_f32(bp + 4);
        bp += 8;
        const float32x4_t va0 = vdupq_n_f32(a0[k]);
        const float32x4_t va1 = vdupq_n_f32(a1[k]);
        const float32x4_t va2 = vdupq_n_f32(a2[k]);
        const float32x4_t va3 = vdupq_n_f32(a3[k]);
        c00 = vfmaq_f32(c00, b0, va0);
        c01 = vfmaq_f32(c01, b1, va0);
        c10 = vfmaq_f32(c10, b0, va1);
        c11 = vfmaq_f32(c11, b1, va1);
        c20 = vfmaq_f32(c20, b0, va2);
        c21 = vfmaq_f32(c21, b1, va2);
        c30 = vfmaq_f32(c30, b0, va3);
        c31 = vfmaq_f32(c31, b1, va3);
    }
    vst1q_f32(c0, c00);     vst1q_f32(c0 + 4, c01);
    vst1q_f32(c1, c10);     vst1q_f32(c1 + 4, c11);
    vst1q_f32(c2, c20);     vst1q_f32(c2 + 4, c21);
    vst1q_f32(c3, c30);     vst1q_f32(c3 + 4, c31);
#elif defined(__AVX2__)
    __m256 cv0, cv1, cv2, cv3;
    if (first_k) {
        cv0 = cv1 = cv2 = cv3 = _mm256_setzero_ps();
    } else {
        cv0 = _mm256_loadu_ps(c0);
        cv1 = _mm256_loadu_ps(c1);
        cv2 = _mm256_loadu_ps(c2);
        cv3 = _mm256_loadu_ps(c3);
    }
    for (int64_t k = 0; k < tile_k; ++k) {
        const __m256 bv = _mm256_load_ps(bp);
        bp += 8;
        const __m256 va0 = _mm256_set1_ps(a0[k]);
        const __m256 va1 = _mm256_set1_ps(a1[k]);
        const __m256 va2 = _mm256_set1_ps(a2[k]);
        const __m256 va3 = _mm256_set1_ps(a3[k]);
#if defined(__FMA__)
        cv0 = _mm256_fmadd_ps(va0, bv, cv0);
        cv1 = _mm256_fmadd_ps(va1, bv, cv1);
        cv2 = _mm256_fmadd_ps(va2, bv, cv2);
        cv3 = _mm256_fmadd_ps(va3, bv, cv3);
#else
        cv0 = _mm256_add_ps(cv0, _mm256_mul_ps(va0, bv));
        cv1 = _mm256_add_ps(cv1, _mm256_mul_ps(va1, bv));
        cv2 = _mm256_add_ps(cv2, _mm256_mul_ps(va2, bv));
        cv3 = _mm256_add_ps(cv3, _mm256_mul_ps(va3, bv));
#endif
    }
    _mm256_storeu_ps(c0, cv0);
    _mm256_storeu_ps(c1, cv1);
    _mm256_storeu_ps(c2, cv2);
    _mm256_storeu_ps(c3, cv3);
#elif defined(__SSE2__)
    __m128 c00, c01, c10, c11, c20, c21, c30, c31;
    if (first_k) {
        c00 = c01 = c10 = c11 = c20 = c21 = c30 = c31 = _mm_setzero_ps();
    } else {
        c00 = _mm_loadu_ps(c0);     c01 = _mm_loadu_ps(c0 + 4);
        c10 = _mm_loadu_ps(c1);     c11 = _mm_loadu_ps(c1 + 4);
        c20 = _mm_loadu_ps(c2);     c21 = _mm_loadu_ps(c2 + 4);
        c30 = _mm_loadu_ps(c3);     c31 = _mm_loadu_ps(c3 + 4);
    }
    for (int64_t k = 0; k < tile_k; ++k) {
        const __m128 b0 = _mm_load_ps(bp);
        const __m128 b1 = _mm_load_ps(bp + 4);
        bp += 8;
        const __m128 va0 = _mm_set1_ps(a0[k]);
        c00 = _mm_add_ps(c00, _mm_mul_ps(va0, b0));
        c01 = _mm_add_ps(c01, _mm_mul_ps(va0, b1));
        const __m128 va1 = _mm_set1_ps(a1[k]);
        c10 = _mm_add_ps(c10, _mm_mul_ps(va1, b0));
        c11 = _mm_add_ps(c11, _mm_mul_ps(va1, b1));
        const __m128 va2 = _mm_set1_ps(a2[k]);
        c20 = _mm_add_ps(c20, _mm_mul_ps(va2, b0));
        c21 = _mm_add_ps(c21, _mm_mul_ps(va2, b1));
        const __m128 va3 = _mm_set1_ps(a3[k]);
        c30 = _mm_add_ps(c30, _mm_mul_ps(va3, b0));
        c31 = _mm_add_ps(c31, _mm_mul_ps(va3, b1));
    }
    _mm_storeu_ps(c0, c00);     _mm_storeu_ps(c0 + 4, c01);
    _mm_storeu_ps(c1, c10);     _mm_storeu_ps(c1 + 4, c11);
    _mm_storeu_ps(c2, c20);     _mm_storeu_ps(c2 + 4, c21);
    _mm_storeu_ps(c3, c30);     _mm_storeu_ps(c3 + 4, c31);
#else
    float t0[8], t1[8], t2[8], t3[8];
    if (first_k) {
        for (int c = 0; c < 8; ++c) { t0[c] = 0.0f; t1[c] = 0.0f; t2[c] = 0.0f; t3[c] = 0.0f; }
    } else {
        for (int c = 0; c < 8; ++c) { t0[c] = c0[c]; t1[c] = c1[c]; t2[c] = c2[c]; t3[c] = c3[c]; }
    }
    for (int64_t k = 0; k < tile_k; ++k) {
        const float va0 = a0[k], va1 = a1[k], va2 = a2[k], va3 = a3[k];
        for (int c = 0; c < 8; ++c) {
            const float bv = bp[c];
            t0[c] += va0 * bv;
            t1[c] += va1 * bv;
            t2[c] += va2 * bv;
            t3[c] += va3 * bv;
        }
        bp += 8;
    }
    for (int c = 0; c < 8; ++c) { c0[c] = t0[c]; c1[c] = t1[c]; c2[c] = t2[c]; c3[c] = t3[c]; }
#endif
}

inline void gemm_microkernel_4x8_tail(
    const float* OPS_RESTRICT a0, const float* OPS_RESTRICT a1,
    const float* OPS_RESTRICT a2, const float* OPS_RESTRICT a3,
    const float* OPS_RESTRICT bp,
    float* OPS_RESTRICT c0, float* OPS_RESTRICT c1,
    float* OPS_RESTRICT c2, float* OPS_RESTRICT c3,
    int64_t tile_k, int64_t cols, bool first_k) {
    alignas(32) float t0[8] = {0}, t1[8] = {0}, t2[8] = {0}, t3[8] = {0};
    if (!first_k) {
        for (int64_t c = 0; c < cols; ++c) {
            t0[c] = c0[c]; t1[c] = c1[c]; t2[c] = c2[c]; t3[c] = c3[c];
        }
    }
    gemm_microkernel_4x8_full(a0, a1, a2, a3, bp, t0, t1, t2, t3, tile_k, first_k);
    for (int64_t c = 0; c < cols; ++c) {
        c0[c] = t0[c]; c1[c] = t1[c]; c2[c] = t2[c]; c3[c] = t3[c];
    }
}

inline void gemm_microkernel_1x8_full(
    const float* OPS_RESTRICT a0,
    const float* OPS_RESTRICT bp,
    float* OPS_RESTRICT c0,
    int64_t tile_k, bool first_k) {
#if defined(__aarch64__)
    float32x4_t c00 = first_k ? vdupq_n_f32(0.0f) : vld1q_f32(c0);
    float32x4_t c01 = first_k ? vdupq_n_f32(0.0f) : vld1q_f32(c0 + 4);
    for (int64_t k = 0; k < tile_k; ++k) {
        const float32x4_t va = vdupq_n_f32(a0[k]);
        c00 = vfmaq_f32(c00, vld1q_f32(bp), va);
        c01 = vfmaq_f32(c01, vld1q_f32(bp + 4), va);
        bp += 8;
    }
    vst1q_f32(c0, c00);
    vst1q_f32(c0 + 4, c01);
#elif defined(__AVX2__)
    __m256 cv = first_k ? _mm256_setzero_ps() : _mm256_loadu_ps(c0);
    for (int64_t k = 0; k < tile_k; ++k) {
        const __m256 va = _mm256_set1_ps(a0[k]);
        const __m256 bv = _mm256_load_ps(bp);
        bp += 8;
#if defined(__FMA__)
        cv = _mm256_fmadd_ps(va, bv, cv);
#else
        cv = _mm256_add_ps(cv, _mm256_mul_ps(va, bv));
#endif
    }
    _mm256_storeu_ps(c0, cv);
#elif defined(__SSE2__)
    __m128 c00 = first_k ? _mm_setzero_ps() : _mm_loadu_ps(c0);
    __m128 c01 = first_k ? _mm_setzero_ps() : _mm_loadu_ps(c0 + 4);
    for (int64_t k = 0; k < tile_k; ++k) {
        const __m128 va = _mm_set1_ps(a0[k]);
        c00 = _mm_add_ps(c00, _mm_mul_ps(va, _mm_load_ps(bp)));
        c01 = _mm_add_ps(c01, _mm_mul_ps(va, _mm_load_ps(bp + 4)));
        bp += 8;
    }
    _mm_storeu_ps(c0, c00);
    _mm_storeu_ps(c0 + 4, c01);
#else
    float t0[8];
    if (first_k) {
        for (int c = 0; c < 8; ++c) t0[c] = 0.0f;
    } else {
        for (int c = 0; c < 8; ++c) t0[c] = c0[c];
    }
    for (int64_t k = 0; k < tile_k; ++k) {
        const float va = a0[k];
        for (int c = 0; c < 8; ++c) t0[c] += va * bp[c];
        bp += 8;
    }
    for (int c = 0; c < 8; ++c) c0[c] = t0[c];
#endif
}

inline void gemm_microkernel_1x8_tail(
    const float* OPS_RESTRICT a0,
    const float* OPS_RESTRICT bp,
    float* OPS_RESTRICT c0,
    int64_t tile_k, int64_t cols, bool first_k) {
    alignas(32) float t0[8] = {0};
    if (!first_k) {
        for (int64_t c = 0; c < cols; ++c) t0[c] = c0[c];
    }
    gemm_microkernel_1x8_full(a0, bp, t0, tile_k, first_k);
    for (int64_t c = 0; c < cols; ++c) c0[c] = t0[c];
}

constexpr int64_t GEMM_M_BLOCK = 64;
constexpr int64_t GEMM_N_BLOCK = 64;
constexpr int64_t GEMM_K_BLOCK = 64;

inline void gemm_run_packed_panel(
    const float* OPS_RESTRICT A,
    const float* OPS_RESTRICT b_pack,
    float* OPS_RESTRICT C,
    int64_t M, int64_t N, int64_t K,
    int64_t kk, int64_t tile_k,
    int64_t jj, int64_t tile_n,
    bool first_k) {
    const int64_t num_strips = (tile_n + 7) >> 3;
    for (int64_t ii = 0; ii < M; ii += GEMM_M_BLOCK) {
        const int64_t iend = std::min(ii + GEMM_M_BLOCK, M);
        for (int64_t s = 0; s < num_strips; ++s) {
            const int64_t j = jj + (s << 3);
            const int64_t cols = std::min<int64_t>(8, jj + tile_n - j);
            const float* bp = b_pack + s * tile_k * 8;
            int64_t i = ii;
            if (cols == 8) {
                for (; i + 4 <= iend; i += 4) {
                    gemm_microkernel_4x8_full(
                        A + (i + 0) * K + kk,
                        A + (i + 1) * K + kk,
                        A + (i + 2) * K + kk,
                        A + (i + 3) * K + kk,
                        bp,
                        C + (i + 0) * N + j,
                        C + (i + 1) * N + j,
                        C + (i + 2) * N + j,
                        C + (i + 3) * N + j,
                        tile_k, first_k);
                }
                for (; i < iend; ++i) {
                    gemm_microkernel_1x8_full(A + i * K + kk, bp, C + i * N + j, tile_k, first_k);
                }
            } else {
                for (; i + 4 <= iend; i += 4) {
                    gemm_microkernel_4x8_tail(
                        A + (i + 0) * K + kk,
                        A + (i + 1) * K + kk,
                        A + (i + 2) * K + kk,
                        A + (i + 3) * K + kk,
                        bp,
                        C + (i + 0) * N + j,
                        C + (i + 1) * N + j,
                        C + (i + 2) * N + j,
                        C + (i + 3) * N + j,
                        tile_k, cols, first_k);
                }
                for (; i < iend; ++i) {
                    gemm_microkernel_1x8_tail(A + i * K + kk, bp, C + i * N + j, tile_k, cols, first_k);
                }
            }
        }
    }
}

[[maybe_unused]] inline void matmul_nn_small_m(
    const float* OPS_RESTRICT A, const float* OPS_RESTRICT B, float* OPS_RESTRICT C,
    int64_t M, int64_t N, int64_t K) {
    std::fill(C, C + M * N, 0.0f);
    constexpr int64_t N_TILE = 256;
    for (int64_t i = 0; i < M; ++i) {
        const float* OPS_RESTRICT a_row = A + i * K;
        float* OPS_RESTRICT c_row = C + i * N;
        for (int64_t jj = 0; jj < N; jj += N_TILE) {
            const int64_t jend = std::min(jj + N_TILE, N);
            for (int64_t k = 0; k < K; ++k) {
                const float a = a_row[k];
                if (a == 0.0f) continue;
                const float* OPS_RESTRICT b_row = B + k * N;
                int64_t j = jj;
#if defined(__aarch64__)
                const float32x4_t va = vdupq_n_f32(a);
                for (; j + 8 <= jend; j += 8) {
                    float32x4_t c0 = vld1q_f32(c_row + j);
                    float32x4_t c1 = vld1q_f32(c_row + j + 4);
                    c0 = vfmaq_f32(c0, vld1q_f32(b_row + j), va);
                    c1 = vfmaq_f32(c1, vld1q_f32(b_row + j + 4), va);
                    vst1q_f32(c_row + j, c0);
                    vst1q_f32(c_row + j + 4, c1);
                }
                for (; j + 4 <= jend; j += 4) {
                    vst1q_f32(c_row + j, vfmaq_f32(vld1q_f32(c_row + j), vld1q_f32(b_row + j), va));
                }
#elif defined(__AVX2__)
                const __m256 va = _mm256_set1_ps(a);
                for (; j + 8 <= jend; j += 8) {
                    __m256 cv = _mm256_loadu_ps(c_row + j);
                    const __m256 bv = _mm256_loadu_ps(b_row + j);
#if defined(__FMA__)
                    cv = _mm256_fmadd_ps(va, bv, cv);
#else
                    cv = _mm256_add_ps(cv, _mm256_mul_ps(va, bv));
#endif
                    _mm256_storeu_ps(c_row + j, cv);
                }
#elif defined(__SSE2__)
                const __m128 va = _mm_set1_ps(a);
                for (; j + 8 <= jend; j += 8) {
                    __m128 c0 = _mm_loadu_ps(c_row + j);
                    __m128 c1 = _mm_loadu_ps(c_row + j + 4);
                    c0 = _mm_add_ps(c0, _mm_mul_ps(va, _mm_loadu_ps(b_row + j)));
                    c1 = _mm_add_ps(c1, _mm_mul_ps(va, _mm_loadu_ps(b_row + j + 4)));
                    _mm_storeu_ps(c_row + j, c0);
                    _mm_storeu_ps(c_row + j + 4, c1);
                }
                for (; j + 4 <= jend; j += 4) {
                    __m128 c0 = _mm_loadu_ps(c_row + j);
                    c0 = _mm_add_ps(c0, _mm_mul_ps(va, _mm_loadu_ps(b_row + j)));
                    _mm_storeu_ps(c_row + j, c0);
                }
#endif
                for (; j < jend; ++j) {
                    c_row[j] += a * b_row[j];
                }
            }
        }
    }
}

[[maybe_unused]] inline float hsum_f32_4(
#if defined(__aarch64__)
    float32x4_t v
#elif defined(__SSE2__)
    __m128 v
#else
    float v
#endif
) {
#if defined(__aarch64__)
    return vaddvq_f32(v);
#elif defined(__SSE2__)
    __m128 shuf = _mm_shuffle_ps(v, v, _MM_SHUFFLE(2, 3, 0, 1));
    __m128 sums = _mm_add_ps(v, shuf);
    shuf = _mm_movehl_ps(shuf, sums);
    sums = _mm_add_ss(sums, shuf);
    return _mm_cvtss_f32(sums);
#else
    return v;
#endif
}

[[maybe_unused]] inline void matmul_nt_small_m(
    const float* OPS_RESTRICT A, const float* OPS_RESTRICT B, float* OPS_RESTRICT C,
    int64_t M, int64_t N, int64_t K) {
    for (int64_t i = 0; i < M; ++i) {
        const float* OPS_RESTRICT a_row = A + i * K;
        float* OPS_RESTRICT c_row = C + i * N;
        int64_t j = 0;
        for (; j + 4 <= N; j += 4) {
            const float* OPS_RESTRICT b0 = B + (j + 0) * K;
            const float* OPS_RESTRICT b1 = B + (j + 1) * K;
            const float* OPS_RESTRICT b2 = B + (j + 2) * K;
            const float* OPS_RESTRICT b3 = B + (j + 3) * K;
            int64_t k = 0;
#if defined(__aarch64__)
            float32x4_t s0 = vdupq_n_f32(0.0f), s1 = vdupq_n_f32(0.0f);
            float32x4_t s2 = vdupq_n_f32(0.0f), s3 = vdupq_n_f32(0.0f);
            for (; k + 4 <= K; k += 4) {
                const float32x4_t va = vld1q_f32(a_row + k);
                s0 = vfmaq_f32(s0, va, vld1q_f32(b0 + k));
                s1 = vfmaq_f32(s1, va, vld1q_f32(b1 + k));
                s2 = vfmaq_f32(s2, va, vld1q_f32(b2 + k));
                s3 = vfmaq_f32(s3, va, vld1q_f32(b3 + k));
            }
            float r0 = hsum_f32_4(s0), r1 = hsum_f32_4(s1);
            float r2 = hsum_f32_4(s2), r3 = hsum_f32_4(s3);
#elif defined(__SSE2__)
            __m128 s0 = _mm_setzero_ps(), s1 = _mm_setzero_ps();
            __m128 s2 = _mm_setzero_ps(), s3 = _mm_setzero_ps();
            for (; k + 4 <= K; k += 4) {
                const __m128 va = _mm_loadu_ps(a_row + k);
                s0 = _mm_add_ps(s0, _mm_mul_ps(va, _mm_loadu_ps(b0 + k)));
                s1 = _mm_add_ps(s1, _mm_mul_ps(va, _mm_loadu_ps(b1 + k)));
                s2 = _mm_add_ps(s2, _mm_mul_ps(va, _mm_loadu_ps(b2 + k)));
                s3 = _mm_add_ps(s3, _mm_mul_ps(va, _mm_loadu_ps(b3 + k)));
            }
            float r0 = hsum_f32_4(s0), r1 = hsum_f32_4(s1);
            float r2 = hsum_f32_4(s2), r3 = hsum_f32_4(s3);
#else
            float r0 = 0.0f, r1 = 0.0f, r2 = 0.0f, r3 = 0.0f;
#endif
            for (; k < K; ++k) {
                const float va = a_row[k];
                r0 += va * b0[k];
                r1 += va * b1[k];
                r2 += va * b2[k];
                r3 += va * b3[k];
            }
            c_row[j + 0] = r0;
            c_row[j + 1] = r1;
            c_row[j + 2] = r2;
            c_row[j + 3] = r3;
        }
        for (; j < N; ++j) {
            const float* OPS_RESTRICT bj = B + j * K;
            int64_t k = 0;
#if defined(__aarch64__)
            float32x4_t s0 = vdupq_n_f32(0.0f);
            for (; k + 4 <= K; k += 4) {
                s0 = vfmaq_f32(s0, vld1q_f32(a_row + k), vld1q_f32(bj + k));
            }
            float sum = hsum_f32_4(s0);
#elif defined(__SSE2__)
            __m128 s0 = _mm_setzero_ps();
            for (; k + 4 <= K; k += 4) {
                s0 = _mm_add_ps(s0, _mm_mul_ps(_mm_loadu_ps(a_row + k), _mm_loadu_ps(bj + k)));
            }
            float sum = hsum_f32_4(s0);
#else
            float sum = 0.0f;
#endif
            for (; k < K; ++k) sum += a_row[k] * bj[k];
            c_row[j] = sum;
        }
    }
}

[[maybe_unused]] void matmul_fallback_nn(const float* A, const float* B, float* C, int64_t M,
                                         int64_t N, int64_t K) {
    if (M <= 0 || N <= 0) return;
    if (K <= 0) {
        std::fill(C, C + M * N, 0.0f);
        return;
    }
    if (M < 4) {
        matmul_nn_small_m(A, B, C, M, N, K);
        return;
    }

    alignas(64) float b_pack[GEMM_K_BLOCK * GEMM_N_BLOCK];
    for (int64_t kk = 0; kk < K; kk += GEMM_K_BLOCK) {
        const int64_t kend = std::min(kk + GEMM_K_BLOCK, K);
        const int64_t tile_k = kend - kk;
        const bool first_k = (kk == 0);

        for (int64_t jj = 0; jj < N; jj += GEMM_N_BLOCK) {
            const int64_t jend = std::min(jj + GEMM_N_BLOCK, N);
            const int64_t tile_n = jend - jj;
            const int64_t num_strips = (tile_n + 7) >> 3;

            // Pack B[kk:kend, jj:jend] into contiguous 8-col strips [strip][tk][8]
            for (int64_t tk = 0; tk < tile_k; ++tk) {
                const float* src = B + (kk + tk) * N + jj;
                for (int64_t s = 0; s < num_strips; ++s) {
                    const int64_t col_off = s << 3;
                    const int64_t cols = std::min<int64_t>(8, tile_n - col_off);
                    float* dst = b_pack + (s * tile_k + tk) * 8;
                    if (cols == 8) {
                        std::memcpy(dst, src + col_off, 8 * sizeof(float));
                    } else {
                        std::memcpy(dst, src + col_off, static_cast<size_t>(cols) * sizeof(float));
                        for (int64_t c = cols; c < 8; ++c) dst[c] = 0.0f;
                    }
                }
            }

            gemm_run_packed_panel(A, b_pack, C, M, N, K, kk, tile_k, jj, tile_n, first_k);
        }
    }
}

[[maybe_unused]] void matmul_fallback_nt(const float* A, const float* B, float* C, int64_t M,
                                         int64_t N, int64_t K) {
    if (M <= 0 || N <= 0) return;
    if (K <= 0) {
        std::fill(C, C + M * N, 0.0f);
        return;
    }
    if (M < 4) {
        matmul_nt_small_m(A, B, C, M, N, K);
        return;
    }

    alignas(64) float b_pack[GEMM_K_BLOCK * GEMM_N_BLOCK];
    for (int64_t kk = 0; kk < K; kk += GEMM_K_BLOCK) {
        const int64_t kend = std::min(kk + GEMM_K_BLOCK, K);
        const int64_t tile_k = kend - kk;
        const bool first_k = (kk == 0);

        for (int64_t jj = 0; jj < N; jj += GEMM_N_BLOCK) {
            const int64_t jend = std::min(jj + GEMM_N_BLOCK, N);
            const int64_t tile_n = jend - jj;
            const int64_t num_strips = (tile_n + 7) >> 3;

            // Pack and transpose B[jj:jend, kk:kend] into 8-col strips [strip][tk][8]
            for (int64_t s = 0; s < num_strips; ++s) {
                const int64_t j0 = jj + (s << 3);
                const int64_t cols = std::min<int64_t>(8, jend - j0);
                float* strip_dst = b_pack + s * tile_k * 8;
                if (cols == 8) {
                    const float* r0 = B + (j0 + 0) * K + kk;
                    const float* r1 = B + (j0 + 1) * K + kk;
                    const float* r2 = B + (j0 + 2) * K + kk;
                    const float* r3 = B + (j0 + 3) * K + kk;
                    const float* r4 = B + (j0 + 4) * K + kk;
                    const float* r5 = B + (j0 + 5) * K + kk;
                    const float* r6 = B + (j0 + 6) * K + kk;
                    const float* r7 = B + (j0 + 7) * K + kk;
                    for (int64_t tk = 0; tk < tile_k; ++tk) {
                        float* dst = strip_dst + tk * 8;
                        dst[0] = r0[tk]; dst[1] = r1[tk]; dst[2] = r2[tk]; dst[3] = r3[tk];
                        dst[4] = r4[tk]; dst[5] = r5[tk]; dst[6] = r6[tk]; dst[7] = r7[tk];
                    }
                } else {
                    for (int64_t tk = 0; tk < tile_k; ++tk) {
                        float* dst = strip_dst + tk * 8;
                        for (int64_t c = 0; c < cols; ++c) {
                            dst[c] = B[(j0 + c) * K + kk + tk];
                        }
                        for (int64_t c = cols; c < 8; ++c) dst[c] = 0.0f;
                    }
                }
            }

            gemm_run_packed_panel(A, b_pack, C, M, N, K, kk, tile_k, jj, tile_n, first_k);
        }
    }
}

    inline uint16_t float32_to_fp16(float value) {
        return float32_to_fp16_bits(value);
    }

    inline float fp16_to_float32(uint16_t value) {
        return fp16_bits_to_float32(value);
    }

    bool is_lowp_float(DType dtype) {
        return dtype == kFloat16 || dtype == kBFloat16;
    }

    template <typename LoadFn>
    void matmul_nn_mixed_impl(const float* A, LoadFn load_b, float* C,
                              int64_t M, int64_t N, int64_t K) {
        if (M <= 0 || N <= 0) return;
        if (K <= 0) {
            std::fill(C, C + M * N, 0.0f);
            return;
        }
        alignas(64) float b_pack[GEMM_K_BLOCK * GEMM_N_BLOCK];
        for (int64_t kk = 0; kk < K; kk += GEMM_K_BLOCK) {
            const int64_t kend = std::min(kk + GEMM_K_BLOCK, K);
            const int64_t tile_k = kend - kk;
            const bool first_k = (kk == 0);
            for (int64_t jj = 0; jj < N; jj += GEMM_N_BLOCK) {
                const int64_t jend = std::min(jj + GEMM_N_BLOCK, N);
                const int64_t tile_n = jend - jj;
                const int64_t num_strips = (tile_n + 7) >> 3;
                for (int64_t tk = 0; tk < tile_k; ++tk) {
                    const int64_t row_base = (kk + tk) * N + jj;
                    for (int64_t s = 0; s < num_strips; ++s) {
                        const int64_t col_off = s << 3;
                        const int64_t cols = std::min<int64_t>(8, tile_n - col_off);
                        float* dst = b_pack + (s * tile_k + tk) * 8;
                        for (int64_t c = 0; c < cols; ++c) {
                            dst[c] = load_b(row_base + col_off + c);
                        }
                        for (int64_t c = cols; c < 8; ++c) dst[c] = 0.0f;
                    }
                }
                gemm_run_packed_panel(A, b_pack, C, M, N, K, kk, tile_k, jj, tile_n, first_k);
            }
        }
    }

    template <typename LoadFn>
    void matmul_nt_mixed_impl(const float* A, LoadFn load_b, float* C,
                              int64_t M, int64_t N, int64_t K) {
        if (M <= 0 || N <= 0) return;
        if (K <= 0) {
            std::fill(C, C + M * N, 0.0f);
            return;
        }
        alignas(64) float b_pack[GEMM_K_BLOCK * GEMM_N_BLOCK];
        for (int64_t kk = 0; kk < K; kk += GEMM_K_BLOCK) {
            const int64_t kend = std::min(kk + GEMM_K_BLOCK, K);
            const int64_t tile_k = kend - kk;
            const bool first_k = (kk == 0);
            for (int64_t jj = 0; jj < N; jj += GEMM_N_BLOCK) {
                const int64_t jend = std::min(jj + GEMM_N_BLOCK, N);
                const int64_t tile_n = jend - jj;
                const int64_t num_strips = (tile_n + 7) >> 3;
                for (int64_t s = 0; s < num_strips; ++s) {
                    const int64_t j0 = jj + (s << 3);
                    const int64_t cols = std::min<int64_t>(8, jend - j0);
                    float* strip_dst = b_pack + s * tile_k * 8;
                    for (int64_t tk = 0; tk < tile_k; ++tk) {
                        float* dst = strip_dst + tk * 8;
                        for (int64_t c = 0; c < cols; ++c) {
                            dst[c] = load_b((j0 + c) * K + kk + tk);
                        }
                        for (int64_t c = cols; c < 8; ++c) dst[c] = 0.0f;
                    }
                }
                gemm_run_packed_panel(A, b_pack, C, M, N, K, kk, tile_k, jj, tile_n, first_k);
            }
        }
    }

    void matmul_fallback_nn_mixed_b(const float* A, const void* B, DType b_dtype, float* C,
                                    int64_t M, int64_t N, int64_t K) {
        if (b_dtype == kBFloat16) {
            const uint16_t* bp = static_cast<const uint16_t*>(B);
            matmul_nn_mixed_impl(A, [bp](int64_t idx) { return bf16_bits_to_float32(bp[idx]); }, C, M, N, K);
        } else if (b_dtype == kFloat16) {
            const uint16_t* bp = static_cast<const uint16_t*>(B);
            matmul_nn_mixed_impl(A, [bp](int64_t idx) { return fp16_to_float32(bp[idx]); }, C, M, N, K);
        } else if (b_dtype == kFloat32) {
            matmul_fallback_nn(A, static_cast<const float*>(B), C, M, N, K);
        } else {
            throw TensorError("matmul_fallback_nn_mixed_b: unsupported dtype " + DTypeUtils::to_string(b_dtype));
        }
    }

    void matmul_fallback_nt_mixed_b(const float* A, const void* B, DType b_dtype, float* C,
                                    int64_t M, int64_t N, int64_t K) {
        if (b_dtype == kBFloat16) {
            const uint16_t* bp = static_cast<const uint16_t*>(B);
            matmul_nt_mixed_impl(A, [bp](int64_t idx) { return bf16_bits_to_float32(bp[idx]); }, C, M, N, K);
        } else if (b_dtype == kFloat16) {
            const uint16_t* bp = static_cast<const uint16_t*>(B);
            matmul_nt_mixed_impl(A, [bp](int64_t idx) { return fp16_to_float32(bp[idx]); }, C, M, N, K);
        } else if (b_dtype == kFloat32) {
            matmul_fallback_nt(A, static_cast<const float*>(B), C, M, N, K);
        } else {
            throw TensorError("matmul_fallback_nt_mixed_b: unsupported dtype " + DTypeUtils::to_string(b_dtype));
        }
    }

    /**
     * @brief Check if two tensors have the same shape
     * @param a First tensor
     * @param b Second tensor
     * @return True if shapes are equal
     */
    bool shapes_equal(const TensorPtr& a, const TensorPtr& b) {
        return a->shape() == b->shape();
    }

    /**
     * @brief Check if two tensors can be broadcast together
     * @param a First tensor
     * @param b Second tensor
     * @return True if tensors can be broadcast
     */
    bool can_broadcast(const TensorPtr& a, const TensorPtr& b) {
        const auto& shape_a = a->shape();
        const auto& shape_b = b->shape();

        int max_ndim = std::max(shape_a.size(), shape_b.size());

        for (int i = 0; i < max_ndim; ++i) {
            int dim_a = (static_cast<size_t>(i) < shape_a.size()) ? shape_a[shape_a.size() - 1 - i] : 1;
            int dim_b = (static_cast<size_t>(i) < shape_b.size()) ? shape_b[shape_b.size() - 1 - i] : 1;

            if (dim_a != dim_b && dim_a != 1 && dim_b != 1) {
                return false;
            }
        }

        return true;
    }

    std::vector<int64_t> broadcast_shapes(const TensorPtr& a, const TensorPtr& b) {
        const auto& shape_a = a->shape();
        const auto& shape_b = b->shape();

        int max_ndim = std::max(shape_a.size(), shape_b.size());
        std::vector<int64_t> result_shape(max_ndim);

        for (int i = 0; i < max_ndim; ++i) {
            int64_t dim_a = (static_cast<size_t>(i) < shape_a.size()) ? shape_a[shape_a.size() - 1 - i] : 1;
            int64_t dim_b = (static_cast<size_t>(i) < shape_b.size()) ? shape_b[shape_b.size() - 1 - i] : 1;

            // Broadcasting a singleton to an empty axis must stay empty.
            result_shape[max_ndim - 1 - i] = dim_a == 1 ? dim_b : dim_a;
        }

        return result_shape;
    }

    template<typename Op>
    TensorPtr elementwise_binary_op(const TensorPtr& a, const TensorPtr& b, Op op) {
        if (!can_broadcast(a, b)) {
            // 🔧 添加详细错误信息
            std::string msg = "Tensors cannot be broadcasted: shape_a=[";
            for (size_t i = 0; i < a->shape().size(); ++i) {
                msg += std::to_string(a->shape()[i]);
                if (i < a->shape().size() - 1) msg += ",";
            }
            msg += "], shape_b=[";
            for (size_t i = 0; i < b->shape().size(); ++i) {
                msg += std::to_string(b->shape()[i]);
                if (i < b->shape().size() - 1) msg += ",";
            }
            msg += "]";
            throw TensorError(msg);
        }

        auto result_shape = broadcast_shapes(a, b);
        auto result = zeros(result_shape, a->dtype(), a->device());
        const int64_t count = result->numel();

        if (shapes_equal(a, b)) {
            const float* data_a = a->data<float>();
            const float* data_b = b->data<float>();
            float* result_data = result->data<float>();

            for (int64_t i = 0; i < count; ++i) {
                result_data[i] = op(data_a[i], data_b[i]);
            }
        } else if (count != 0) {
            const float* data_a = a->data<float>();
            const float* data_b = b->data<float>();
            float* result_data = result->data<float>();

            const size_t rank = result_shape.size();
            auto aligned_strides = [rank](const std::vector<int64_t>& shape) {
                std::vector<int64_t> strides(rank, 0);
                int64_t stride = 1;
                for (size_t d = shape.size(); d-- > 0;) {
                    strides[rank - shape.size() + d] = shape[d] == 1 ? 0 : stride;
                    stride *= shape[d];
                }
                return strides;
            };
            const auto strides_a = aligned_strides(a->shape());
            const auto strides_b = aligned_strides(b->shape());
            const int64_t width = result_shape.back();
            const bool row_a = strides_a.back() != 0;
            const bool row_b = strides_b.back() != 0;
            std::vector<int64_t> coordinate(rank - 1, 0);
            int64_t offset_a = 0, offset_b = 0;
            // Advance an odometer once per row, not a coordinate vector per element.
            for (int64_t out = 0; out < count; out += width) {
                const float* pa = data_a + offset_a;
                const float* pb = data_b + offset_b;
                float* dst = result_data + out;
                if (row_a && row_b) {
                    for (int64_t j = 0; j < width; ++j) dst[j] = op(pa[j], pb[j]);
                } else if (row_a) {
                    for (int64_t j = 0; j < width; ++j) dst[j] = op(pa[j], pb[0]);
                } else if (row_b) {
                    for (int64_t j = 0; j < width; ++j) dst[j] = op(pa[0], pb[j]);
                } else {
                    for (int64_t j = 0; j < width; ++j) dst[j] = op(pa[0], pb[0]);
                }
                for (size_t d = rank - 1; d-- > 0;) {
                    if (++coordinate[d] < result_shape[d]) {
                        offset_a += strides_a[d];
                        offset_b += strides_b[d];
                        break;
                    }
                    coordinate[d] = 0;
                    offset_a -= (result_shape[d] - 1) * strides_a[d];
                    offset_b -= (result_shape[d] - 1) * strides_b[d];
                }
            }
        }

        if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
            result->set_requires_grad(true);
        }

        return result;
    }

    template<typename Op>
    TensorPtr elementwise_unary_op(const TensorPtr& x, Op op) {
        auto result = zeros(x->shape(), x->dtype(), x->device());

        const float* x_data = x->data<float>();
        float* result_data = result->data<float>();

        const int64_t count = x->numel();
        for (int64_t i = 0; i < count; ++i) {
            result_data[i] = op(x_data[i]);
        }

        if (autograd_active() && x->requires_grad()) {
            result->set_requires_grad(true);
            #ifndef USE_NEW_AUTOGRAD_ENGINE
            if (autograd::Engine::instance().is_enabled()) {
                result->set_grad_fn([x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
                    auto grad_input = zeros(x->shape(), x->dtype(), x->device());
                    const float* grad_out_data = grad_output->data<float>();
                    float* grad_in_data = grad_input->data<float>();

                    for (int64_t i = 0; i < x->numel(); ++i) {
                        grad_in_data[i] = grad_out_data[i];
                    }

                    if (x->requires_grad()) {
                        accumulate_gradient(x, grad_input);
                    }

                    return {grad_input};
                });
            }
            #endif
        }

        return result;
    }
}

TensorPtr add(const TensorPtr& a, const TensorPtr& b) {
    auto result = elementwise_binary_op(a, b, [](float x, float y) { return x + y; });

    if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<AddBackward>(a->shape(), b->shape());
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {a, b}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);

            if (a->requires_grad()) {
                accumulate_gradient(a, grads[0]);
            }
            if (b->requires_grad()) {
                accumulate_gradient(b, grads[1]);
            }

            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr sub(const TensorPtr& a, const TensorPtr& b) {
    auto result = elementwise_binary_op(a, b, [](float x, float y) { return x - y; });

    if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<SubBackward>(a->shape(), b->shape());
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {a, b}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);

            if (a->requires_grad()) {
                accumulate_gradient(a, grads[0]);
            }
            if (b->requires_grad()) {
                accumulate_gradient(b, grads[1]);
            }

            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr mul(const TensorPtr& a, const TensorPtr& b) {
    auto result = elementwise_binary_op(a, b, [](float x, float y) { return x * y; });

    if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<MulBackward>(a, b);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {a, b}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);

            if (a->requires_grad()) {
                accumulate_gradient(a, grads[0]);
            }
            if (b->requires_grad()) {
                accumulate_gradient(b, grads[1]);
            }

            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr div(const TensorPtr& a, const TensorPtr& b) {
    auto result = elementwise_binary_op(a, b, [](float x, float y) {
        if (y == 0.0f) throw TensorError("Division by zero");
        return x / y;
    });
    
    if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<DivBackward>(a, b);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {a, b}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (a->requires_grad()) accumulate_gradient(a, grads[0]);
            if (b->requires_grad()) accumulate_gradient(b, grads[1]);
            return grads;
        });
        #endif
    }
    
    return result;
}

TensorPtr add(const TensorPtr& tensor, float scalar) {
    auto result = elementwise_unary_op(tensor, [scalar](float x) { return x + scalar; });
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<PassThroughBackward>();
        register_backward(result, {tensor}, backward_fn);
        #endif
    }
    return result;
}

TensorPtr sub(const TensorPtr& tensor, float scalar) {
    auto result = elementwise_unary_op(tensor, [scalar](float x) { return x - scalar; });
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<PassThroughBackward>();
        register_backward(result, {tensor}, backward_fn);
        #endif
    }
    return result;
}

TensorPtr mul(const TensorPtr& tensor, float scalar) {
    auto result = elementwise_unary_op(tensor, [scalar](float x) { return x * scalar; });
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<ScaleBackward>(scalar);
        register_backward(result, {tensor}, backward_fn);
        #endif
    }
    return result;
}

TensorPtr div(const TensorPtr& tensor, float scalar) {
    if (scalar == 0.0f) throw TensorError("Division by zero");
    const float inv_scalar = 1.0f / scalar;
    auto result = (std::isfinite(inv_scalar) && inv_scalar != 0.0f)
        ? elementwise_unary_op(tensor, [inv_scalar](float x) { return x * inv_scalar; })
        : elementwise_unary_op(tensor, [scalar](float x) { return x / scalar; });
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<ScaleBackward>(1.0f / scalar);
        register_backward(result, {tensor}, backward_fn);
        #endif
    }
    return result;
}

TensorPtr add(float scalar, const TensorPtr& tensor) {
    return add(tensor, scalar);
}

TensorPtr sub(float scalar, const TensorPtr& tensor) {
    auto result = elementwise_unary_op(tensor, [scalar](float x) { return scalar - x; });
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        // d(scalar - x)/dx = -1
        auto backward_fn = std::make_shared<ScaleBackward>(-1.0f);
        register_backward(result, {tensor}, backward_fn);
        #endif
    }
    return result;
}

TensorPtr mul(float scalar, const TensorPtr& tensor) {
    auto result = mul(tensor, scalar);
    // mul(tensor, scalar) already handles registration
    return result;
}

TensorPtr div(float scalar, const TensorPtr& tensor) {
    auto result = elementwise_unary_op(tensor, [scalar](float x) {
        if (x == 0.0f) throw TensorError("Division by zero");
        return scalar / x;
    });
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<ScalarOverTensorBackward>(tensor, scalar);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    return result;
}

TensorPtr matmul(const TensorPtr& a, const TensorPtr& b) {
    if (!a || !b) {
        throw TensorError("matmul: input tensors must not be null");
    }
    
    const auto& shape_a = a->shape();
    const auto& shape_b = b->shape();

    #ifdef AUTOGRAD_DEBUG
    // [Translated comment removed - see documentation]
    #endif
    
    if (shape_a.size() < 2 || shape_b.size() < 2) {
        throw TensorError("matmul requires tensors with at least 2 dimensions");
    }
    if (a->dtype() != kFloat32) {
        throw TensorError("matmul: left operand must be float32 for mixed-precision CPU kernels");
    }
    if (b->dtype() != kFloat32 && !is_lowp_float(b->dtype())) {
        throw TensorError("matmul: unsupported right operand dtype " + DTypeUtils::to_string(b->dtype()));
    }
    if (is_lowp_float(b->dtype()) && b->requires_grad()) {
        throw TensorError("matmul: low-precision trainable right operand is not supported; keep trainable weights FP32");
    }

    int64_t m = shape_a[shape_a.size() - 2];
    int64_t k = shape_a[shape_a.size() - 1];
    int64_t n = shape_b[shape_b.size() - 1];

    if (k != shape_b[shape_b.size() - 2]) {
        // 🔧 Auto-correct: common case is B shaped [Out, In]; if A's K matches B's last dim, transpose B dynamically
        if (shape_b.size() == 2 && k == shape_b[1]) {
            return matmul_rhs_T(a, b);
        }
        if (shape_b.size() > 2 && k == shape_b[shape_b.size() - 1]) {
            // Dynamically transpose the last two dims of B
            auto b_t = transpose(b, (int)shape_b.size() - 2, (int)shape_b.size() - 1);
            return matmul(a, b_t);
        }

        if (std::getenv("OPS_DEBUG_MATMUL_MISMATCH")) {
            std::cerr << "[matmul debug] mismatch A_ptr=" << a.get()
                      << " B_ptr=" << b.get() << std::endl;
        }

        // Detailed error message
        std::string error_msg = "matmul dimension mismatch:\n";
        error_msg += "  A shape: [";
        for (size_t i = 0; i < shape_a.size(); ++i) {
            error_msg += std::to_string(shape_a[i]);
            if (i < shape_a.size() - 1) error_msg += ", ";
        }
        error_msg += "]\n  B shape: [";
        for (size_t i = 0; i < shape_b.size(); ++i) {
            error_msg += std::to_string(shape_b[i]);
            if (i < shape_b.size() - 1) error_msg += ", ";
        }
        error_msg += "]\n  A K dimension=" + std::to_string(k);
        error_msg += ", B K dimension=" + std::to_string(shape_b[shape_b.size() - 2]);
        error_msg += "\n  💡 Hint: if B is a weight matrix, transpose(B) may be needed";
        error_msg += "\n  💡 If A=[1,63,640] and B=[256,640], a grad propagation path is likely incorrect";
        throw TensorError(error_msg);
    }

    auto result_shape = shape_a;
    result_shape[result_shape.size() - 2] = m;
    result_shape[result_shape.size() - 1] = n;

    auto result = zeros(result_shape, kFloat32, a->device());

    if (shape_a.size() == 2 && shape_b.size() == 2) {
        const float* data_a = a->data<float>();
        const void* data_b = b->data_ptr();
        float* result_data = result->data<float>();
        #ifdef USE_BLAS
        // Row-major GEMM: C[m,n] = A[m,k] * B[k,n]
        if (b->dtype() == kFloat32) {
            cblas_sgemm(CblasRowMajor,
                        CblasNoTrans, CblasNoTrans,
                        (int)m, (int)n, (int)k,
                        1.0f,
                        data_a, (int)k,
                        static_cast<const float*>(data_b), (int)n,
                        0.0f,
                        result_data, (int)n);
        } else {
            matmul_fallback_nn_mixed_b(data_a, data_b, b->dtype(), result_data, m, n, k);
        }
        #else
        if (b->dtype() == kFloat32) {
            matmul_fallback_nn(data_a, static_cast<const float*>(data_b), result_data, m, n, k);
        } else {
            matmul_fallback_nn_mixed_b(data_a, data_b, b->dtype(), result_data, m, n, k);
        }
        #endif
    } else {
        // 🔧 Fix: handle all leading batch dimensions, not just the first
        // Compute total batches: shape[0] * shape[1] * ... * shape[ndim-2]
        int64_t total_batches = 1;
        for (size_t i = 0; i < shape_a.size() - 2; ++i) {
            total_batches *= shape_a[i];
        }
        
        int64_t a_rows = shape_a[shape_a.size() - 2];
        int64_t a_cols = shape_a[shape_a.size() - 1];
        int64_t b_cols = shape_b[shape_b.size() - 1];
        
        // Matrix sizes per batch
        int64_t matrix_size_a = a_rows * a_cols;
        int64_t matrix_size_b = a_cols * b_cols;
        int64_t matrix_size_result = a_rows * b_cols;

        const float* data_a = a->data<float>();
        const char* data_b = static_cast<const char*>(b->data_ptr());
        float* result_data = result->data<float>();

        // Check whether B carries the same batch dimensions
        bool b_has_batch = (shape_b.size() == shape_a.size());
        if (b_has_batch) {
            for (size_t i = 0; i < shape_a.size() - 2; ++i) {
                if (shape_b[i] != shape_a[i]) {
                    b_has_batch = false;
                    break;
                }
            }
        }

        if (!b_has_batch) {
            const int64_t flat_rows = total_batches * a_rows;
            #ifdef USE_BLAS
            if (b->dtype() == kFloat32) {
                cblas_sgemm(CblasRowMajor,
                            CblasNoTrans, CblasNoTrans,
                            (int)flat_rows, (int)b_cols, (int)a_cols,
                            1.0f,
                            data_a, (int)a_cols,
                            static_cast<const float*>(b->data_ptr()), (int)b_cols,
                            0.0f,
                            result_data, (int)b_cols);
            } else {
                matmul_fallback_nn_mixed_b(data_a, b->data_ptr(), b->dtype(),
                                           result_data, flat_rows, b_cols, a_cols);
            }
            #else
            if (b->dtype() == kFloat32) {
                matmul_fallback_nn(data_a, static_cast<const float*>(b->data_ptr()),
                                   result_data, flat_rows, b_cols, a_cols);
            } else {
                matmul_fallback_nn_mixed_b(data_a, b->data_ptr(), b->dtype(),
                                           result_data, flat_rows, b_cols, a_cols);
            }
            #endif
        } else {
            for (int64_t batch = 0; batch < total_batches; ++batch) {
                const float* batch_a = data_a + batch * matrix_size_a;
                const void* batch_b =
                    data_b + static_cast<size_t>(batch * matrix_size_b) * DTypeUtils::size_of(b->dtype());
                float* batch_result = result_data + batch * matrix_size_result;
                #ifdef USE_BLAS
                if (b->dtype() == kFloat32) {
                    cblas_sgemm(CblasRowMajor,
                                CblasNoTrans, CblasNoTrans,
                                (int)a_rows, (int)b_cols, (int)a_cols,
                                1.0f,
                                batch_a, (int)a_cols,
                                static_cast<const float*>(batch_b), (int)b_cols,
                                0.0f,
                                batch_result, (int)b_cols);
                } else {
                    matmul_fallback_nn_mixed_b(batch_a, batch_b, b->dtype(), batch_result, a_rows, b_cols, a_cols);
                }
                #else
                if (b->dtype() == kFloat32) {
                    matmul_fallback_nn(batch_a, static_cast<const float*>(batch_b), batch_result, a_rows, b_cols, a_cols);
                } else {
                    matmul_fallback_nn_mixed_b(batch_a, batch_b, b->dtype(), batch_result, a_rows, b_cols, a_cols);
                }
                #endif
            }
        }
    }

    if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<MatmulBackward>(a, b);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {a, b}, backward_fn);
        #else
        // Legacy recursive path
        result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);

            if (a->requires_grad()) {
                accumulate_gradient(a, grads[0]);
            }
            if (b->requires_grad()) {
                accumulate_gradient(b, grads[1]);
            }

            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr matmul_rhs_T(const TensorPtr& a, const TensorPtr& b) {
    if (!a || !b) {
        throw TensorError("matmul_rhs_T: input tensors must not be null");
    }
    
    const auto& shape_a = a->shape();
    const auto& shape_b = b->shape();
    
    // b mustis 2D: [N, K]
    if (shape_b.size() != 2) {
        throw TensorError("matmul_rhs_T: b must be 2D [N, K]");
    }
    
    // a canis 2D or 3D
    if (shape_a.size() < 2) {
        throw TensorError("matmul_rhs_T: a must be at least 2D");
    }
    if (a->dtype() != kFloat32) {
        throw TensorError("matmul_rhs_T: left operand must be float32 for mixed-precision CPU kernels");
    }
    if (b->dtype() != kFloat32 && !is_lowp_float(b->dtype())) {
        throw TensorError("matmul_rhs_T: unsupported right operand dtype " + DTypeUtils::to_string(b->dtype()));
    }
    if (is_lowp_float(b->dtype()) && b->requires_grad()) {
        throw TensorError("matmul_rhs_T: low-precision trainable right operand is not supported; keep trainable weights FP32");
    }
    
    int64_t n = shape_b[0];
    int64_t k_b = shape_b[1];
    
    const float* data_a = a->data<float>();
    const void* data_b = b->data_ptr();
    
    if (shape_a.size() == 2) {
        // 2D: a[M,K] @ b[N,K]^T = result[M,N]
        int64_t m = shape_a[0];
        int64_t k_a = shape_a[1];
        
        if (k_a != k_b) {
            throw TensorError("matmul_rhs_T dimension mismatch: A has K=" + std::to_string(k_a) +
                             " but B has K=" + std::to_string(k_b));
        }
        
        auto result = zeros({m, n}, kFloat32, a->device());
        float* result_data = result->data<float>();
        
        #ifdef USE_BLAS
        // Row-major: C[m,n] = A[m,k] * B[n,k]^T  => NoTrans x Trans
        if (b->dtype() == kFloat32) {
            cblas_sgemm(CblasRowMajor,
                        CblasNoTrans, CblasTrans,
                        (int)m, (int)n, (int)k_a,
                        1.0f,
                        data_a, (int)k_a,
                        static_cast<const float*>(data_b), (int)k_b,
                        0.0f,
                        result_data, (int)n);
        } else {
            matmul_fallback_nt_mixed_b(data_a, data_b, b->dtype(), result_data, m, n, k_a);
        }
        #else
        if (b->dtype() == kFloat32) {
            matmul_fallback_nt(data_a, static_cast<const float*>(data_b), result_data, m, n, k_a);
        } else {
            matmul_fallback_nt_mixed_b(data_a, data_b, b->dtype(), result_data, m, n, k_a);
        }
        #endif
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
            result->set_requires_grad(true);
            auto backward_fn = std::make_shared<MatmulRhsTBackward>(a, b);
            register_backward(result, {a, b}, backward_fn);
        }
        #else
        if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
            result->set_requires_grad(true);
            auto backward_fn = std::make_shared<MatmulRhsTBackward>(a, b);
            result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
                auto grads = backward_fn->apply(grad_output);
                if (a->requires_grad() && grads.size() > 0 && grads[0]) {
                    accumulate_gradient(a, grads[0]);
                }
                if (b->requires_grad() && grads.size() > 1 && grads[1]) {
                    accumulate_gradient(b, grads[1]);
                }
                return grads;
            });
        }
        #endif
        
        return result;
    } else {
        // 3D+: a[..., M, K] @ b[N, K]^T = result[..., M, N]
        // bybatchprocess
        auto result_shape = shape_a;
        result_shape[result_shape.size() - 1] = n;
        auto result = zeros(result_shape, kFloat32, a->device());
        float* result_data = result->data<float>();
        
        int64_t m = shape_a[shape_a.size() - 2];
        int64_t k_a = shape_a[shape_a.size() - 1];
        
        if (k_a != k_b) {
            throw TensorError("matmul_rhs_T dimension mismatch");
        }
        
        // Flatten leading batch dims into M so B is packed once and the 4x8 kernel stays saturated
        int64_t batch_size = 1;
        for (size_t i = 0; i < shape_a.size() - 2; ++i) {
            batch_size *= shape_a[i];
        }
        const int64_t flat_m = batch_size * m;
        #ifdef USE_BLAS
        if (b->dtype() == kFloat32) {
            cblas_sgemm(CblasRowMajor,
                        CblasNoTrans, CblasTrans,
                        (int)flat_m, (int)n, (int)k_a,
                        1.0f,
                        data_a, (int)k_a,
                        static_cast<const float*>(data_b), (int)k_b,
                        0.0f,
                        result_data, (int)n);
        } else {
            matmul_fallback_nt_mixed_b(data_a, data_b, b->dtype(), result_data, flat_m, n, k_a);
        }
        #else
        if (b->dtype() == kFloat32) {
            matmul_fallback_nt(data_a, static_cast<const float*>(data_b), result_data, flat_m, n, k_a);
        } else {
            matmul_fallback_nt_mixed_b(data_a, data_b, b->dtype(), result_data, flat_m, n, k_a);
        }
        #endif
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
            result->set_requires_grad(true);
            auto backward_fn = std::make_shared<MatmulRhsTBackward>(a, b);
            register_backward(result, {a, b}, backward_fn);
        }
        #else
        if (autograd_active() && (a->requires_grad() || b->requires_grad())) {
            result->set_requires_grad(true);
            auto backward_fn = std::make_shared<MatmulRhsTBackward>(a, b);
            result->set_grad_fn([backward_fn, a, b](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
                auto grads = backward_fn->apply(grad_output);
                if (a->requires_grad() && grads.size() > 0 && grads[0]) {
                    accumulate_gradient(a, grads[0]);
                }
                if (b->requires_grad() && grads.size() > 1 && grads[1]) {
                    accumulate_gradient(b, grads[1]);
                }
                return grads;
            });
        }
        #endif
        
        return result;
    }
}

TensorPtr transpose(const TensorPtr& tensor, int dim0, int dim1) {
    const auto& shape = tensor->shape();
    int ndim = shape.size();
    
        // [Translated]
    if (dim0 < 0) dim0 += ndim;
    if (dim1 < 0) dim1 += ndim;
    
    // checkdimensionvalidity
    if (dim0 < 0 || dim0 >= ndim || dim1 < 0 || dim1 >= ndim) {
        throw TensorError("transpose: invalid dimensions");
    }
    
    // createnewshape
    std::vector<int64_t> new_shape = shape;
    std::swap(new_shape[dim0], new_shape[dim1]);
    
    // createresulttensor
    auto result = zeros(new_shape, tensor->dtype(), tensor->device());
    
    auto source_strides = detail::dense_strides(shape);
    std::swap(source_strides[dim0], source_strides[dim1]);
    detail::copy_permuted(tensor->data_ptr(), result->data_ptr(), new_shape,
                          source_strides, result->numel(), DTypeUtils::size_of(tensor->dtype()));
    
    // settingsgradientpropagate
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<TransposeBackward>(dim0, dim1);
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([tensor, dim0, dim1](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
                        // [Translated]
            auto grad_input = transpose(grad_output, dim0, dim1);
            accumulate_gradient(tensor, grad_input);
            return {};
        });
        #endif
    }
    
    return result;
}

TensorPtr permute(const TensorPtr& tensor, const std::vector<int>& dims) {
    const auto& shape = tensor->shape();
    int ndim = static_cast<int>(shape.size());
    if (static_cast<int>(dims.size()) != ndim) {
        throw TensorError("permute: dims size must match tensor ndim");
    }
    // Validate dims as a permutation of [0..ndim-1]
    std::vector<int> seen(ndim, 0);
    for (int d : dims) {
        int dd = d < 0 ? d + ndim : d;
        if (dd < 0 || dd >= ndim) throw TensorError("permute: invalid dim index");
        if (seen[dd]) throw TensorError("permute: duplicate dim index");
        seen[dd] = 1;
    }

    // Build new shape
    std::vector<int64_t> new_shape(ndim);
    for (int i = 0; i < ndim; ++i) {
        int dd = dims[i] < 0 ? dims[i] + ndim : dims[i];
        new_shape[i] = shape[dd];
    }

    auto result = zeros(new_shape, tensor->dtype(), tensor->device());

    const auto dense_strides = detail::dense_strides(shape);
    std::vector<int64_t> source_strides(ndim);
    for (int i = 0; i < ndim; ++i) {
        const int d = dims[i] < 0 ? dims[i] + ndim : dims[i];
        source_strides[i] = dense_strides[d];
    }
    detail::copy_permuted(tensor->data_ptr(), result->data_ptr(), new_shape,
                          source_strides, result->numel(), DTypeUtils::size_of(tensor->dtype()));

    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        std::vector<int> inv(ndim);
        for (int i = 0; i < ndim; ++i) {
            int dd = dims[i] < 0 ? dims[i] + ndim : dims[i];
            inv[dd] = i;
        }
        auto backward_fn = std::make_shared<PermuteBackward>(inv);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr linear(const TensorPtr& input, const TensorPtr& weight, const TensorPtr& bias) {
    TensorPtr result;
    {
        // Suppress inner transpose/matmul/add graph registration so LinearBackward
        // is registered cleanly once without duplicate edges on `result`.
        autograd::GradModeGuard no_grad(false);
        result = matmul(input, transpose(weight, 0, 1));

        if (bias) {
            const auto& result_shape = result->shape();
            const auto& bias_shape = bias->shape();

            if (bias_shape.size() == 1 && result_shape.size() >= 1 &&
                bias_shape[0] == result_shape.back()) {
                auto broadcast_result = zeros(result_shape, result->dtype(), result->device());
                const float* OPS_RESTRICT result_data = result->data<float>();
                const float* OPS_RESTRICT bias_data = bias->data<float>();
                float* OPS_RESTRICT output_data = broadcast_result->data<float>();

                const int64_t last_dim = result_shape.back();
                const int64_t num_rows = (last_dim > 0) ? (result->numel() / last_dim) : 0;

                for (int64_t r = 0; r < num_rows; ++r) {
                    const float* OPS_RESTRICT r_row = result_data + r * last_dim;
                    float* OPS_RESTRICT o_row = output_data + r * last_dim;
                    int64_t c = 0;
#if defined(__aarch64__)
                    for (; c + 4 <= last_dim; c += 4) {
                        vst1q_f32(o_row + c, vaddq_f32(vld1q_f32(r_row + c), vld1q_f32(bias_data + c)));
                    }
#endif
                    for (; c < last_dim; ++c) {
                        o_row[c] = r_row[c] + bias_data[c];
                    }
                }
                result = broadcast_result;
            } else {
                result = add(result, bias);
            }
        }
        result->set_requires_grad(false);
    }

    if (autograd_active() &&
        (input->requires_grad() || weight->requires_grad() || (bias && bias->requires_grad()))) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<LinearBackward>(input, weight, bias);

        #ifdef USE_NEW_AUTOGRAD_ENGINE
        if (bias) {
            register_backward(result, {input, weight, bias}, backward_fn);
        } else {
            register_backward(result, {input, weight}, backward_fn);
        }
        #else
        result->set_grad_fn([backward_fn, input, weight, bias](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);

            if (input->requires_grad()) {
                accumulate_gradient(input, grads[0]);
            }
            if (weight->requires_grad()) {
                accumulate_gradient(weight, grads[1]);
            }
            if (bias && bias->requires_grad() && grads.size() > 2) {
                accumulate_gradient(bias, grads[2]);
            }

            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr relu(const TensorPtr& x) {
    auto result = elementwise_unary_op(x, [](float val) { return std::max(0.0f, val); });

    if (autograd_active() && x->requires_grad()) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<ReluBackward>(x);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {x}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            accumulate_gradient(x, grads[0]);
            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr gelu(const TensorPtr& x) {
    auto result = elementwise_unary_op(x, [](float val) {
        float tanh_input = 0.7978845608f * (val + 0.044715f * val * val * val);
        return 0.5f * val * (1.0f + std::tanh(tanh_input));
    });

    if (autograd_active() && x->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<GeluBackward>(x);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {x}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (x->requires_grad()) {
                accumulate_gradient(x, grads[0]);
            }
            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr sigmoid(const TensorPtr& x) {
    auto y = elementwise_unary_op(x, [](float val) {
        return 1.0f / (1.0f + std::exp(-val));
    });
    if (autograd_active() && x->requires_grad()) {
        y->set_requires_grad(true);
        auto backward_fn = std::make_shared<SigmoidBackward>(y);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(y, {x}, backward_fn);
        #else
        y->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (x->requires_grad()) accumulate_gradient(x, grads[0]);
            return grads;
        });
        #endif
    }
    return y;
}

TensorPtr tanh_op(const TensorPtr& x) {
    auto y = elementwise_unary_op(x, [](float val) { return std::tanh(val); });
    if (autograd_active() && x->requires_grad()) {
        y->set_requires_grad(true);
        auto backward_fn = std::make_shared<TanhBackward>(y);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(y, {x}, backward_fn);
        #else
        y->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (x->requires_grad()) accumulate_gradient(x, grads[0]);
            return grads;
        });
        #endif
    }
    return y;
}

TensorPtr softmax(const TensorPtr& x, int dim) {
    if (!x) {
        throw TensorError("softmax: input tensor must not be null");
    }
    const auto& shape = x->shape();
    if (shape.empty()) {
        throw TensorError("softmax requires at least 1D tensor");
    }
    if (dim != -1 && dim != x->ndim() - 1) {
        throw TensorError("softmax only supports last dimension currently");
    }

    auto result = zeros(shape, x->dtype(), x->device());

    const float* x_data = x->data<float>();
    float* result_data = result->data<float>();

    int64_t batch_size = 1;
    for (size_t i = 0; i < shape.size() - 1; ++i) {
        batch_size *= shape[i];
    }
    int64_t feature_size = shape.back();

    if (feature_size > 0) {
        for (int64_t b = 0; b < batch_size; ++b) {
            const float* OPS_RESTRICT batch_data = x_data + b * feature_size;
            float* OPS_RESTRICT batch_result = result_data + b * feature_size;

            float max_val = batch_data[0];
            for (int64_t i = 1; i < feature_size; ++i) {
                if (batch_data[i] > max_val) max_val = batch_data[i];
            }

            float sum = 0.0f;
            for (int64_t i = 0; i < feature_size; ++i) {
                const float e = std::exp(batch_data[i] - max_val);
                batch_result[i] = e;
                sum += e;
            }

            const float inv_sum = (sum > 0.0f) ? (1.0f / sum) : 0.0f;
            int64_t i = 0;
#if defined(__aarch64__)
            const float32x4_t vinv = vdupq_n_f32(inv_sum);
            for (; i + 4 <= feature_size; i += 4) {
                vst1q_f32(batch_result + i, vmulq_f32(vld1q_f32(batch_result + i), vinv));
            }
#endif
            for (; i < feature_size; ++i) {
                batch_result[i] *= inv_sum;
            }
        }
    }

    if (autograd_active() && x->requires_grad()) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<SoftmaxBackward>(result, dim);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {x}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);

            if (x->requires_grad()) {
                accumulate_gradient(x, grads[0]);
            }

            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr log_softmax(const TensorPtr& x, int dim) {
    if (!x) {
        throw TensorError("log_softmax: input tensor must not be null");
    }
    const auto& shape = x->shape();
    if (shape.empty()) {
        throw TensorError("log_softmax requires at least 1D tensor");
    }
    if (dim != -1 && dim != x->ndim() - 1) {
        throw TensorError("log_softmax only supports last dimension currently");
    }
    auto result = zeros(shape, x->dtype(), x->device());

    const float* x_data = x->data<float>();
    float* result_data = result->data<float>();

    int64_t batch_size = 1;
    for (size_t i = 0; i < shape.size() - 1; ++i) {
        batch_size *= shape[i];
    }
    int64_t feature_size = shape.back();

    if (feature_size > 0) {
        for (int64_t b = 0; b < batch_size; ++b) {
            const float* OPS_RESTRICT batch_data = x_data + b * feature_size;
            float* OPS_RESTRICT batch_result = result_data + b * feature_size;

            float max_val = batch_data[0];
            for (int64_t i = 1; i < feature_size; ++i) {
                if (batch_data[i] > max_val) max_val = batch_data[i];
            }

            float sum_exp = 0.0f;
            for (int64_t i = 0; i < feature_size; ++i) {
                sum_exp += std::exp(batch_data[i] - max_val);
            }
            const float log_sum_exp = max_val + std::log(sum_exp);

            int64_t i = 0;
#if defined(__aarch64__)
            const float32x4_t vlse = vdupq_n_f32(log_sum_exp);
            for (; i + 4 <= feature_size; i += 4) {
                vst1q_f32(batch_result + i, vsubq_f32(vld1q_f32(batch_data + i), vlse));
            }
#endif
            for (; i < feature_size; ++i) {
                batch_result[i] = batch_data[i] - log_sum_exp;
            }
        }
    }

    if (autograd_active() && x->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<LogSoftmaxBackward>(x, result, dim);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {x}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (x->requires_grad()) {
                accumulate_gradient(x, grads[0]);
            }
            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr mse_loss(const TensorPtr& input, const TensorPtr& target, const std::string& reduction) {
    if (!shapes_equal(input, target)) {
        throw TensorError("mse_loss: input and target must have the same shape");
    }

    auto diff = sub(input, target);
    auto squared = mul(diff, diff);

    if (reduction == "none") {
        return squared;
    } else if (reduction == "mean") {
        return mean(squared);
    } else if (reduction == "sum") {
        return sum(squared);
    } else {
        throw TensorError("mse_loss: invalid reduction '" + reduction + "'");
    }
}

TensorPtr nll_loss(const TensorPtr& input, const TensorPtr& target, const std::string& reduction) {
    // input: [N, C] is log-probabilities; target: [N] class indices
    const auto& ishape = input->shape();
    const auto& tshape = target->shape();
    if (ishape.size() != 2) throw TensorError("nll_loss: input must be 2D [N,C]");
    if (tshape.size() != 1) throw TensorError("nll_loss: target must be 1D [N]");
    if (ishape[0] != tshape[0]) throw TensorError("nll_loss: batch size mismatch");
    int64_t N = ishape[0];
    int64_t C = ishape[1];
    std::vector<float> losses(N, 0.0f);
    const float* x = input->data<float>();
    if (target->dtype() == DType::kInt32) {
        const int32_t* t = target->data<int32_t>();
        for (int64_t n = 0; n < N; ++n) {
            int64_t cls = static_cast<int64_t>(t[n]);
            if (cls < 0 || cls >= C) throw TensorError("nll_loss: class index out of range");
            losses[n] = -x[n * C + cls];
        }
    } else if (target->dtype() == DType::kInt64) {
        const int64_t* t = target->data<int64_t>();
        for (int64_t n = 0; n < N; ++n) {
            int64_t cls = t[n];
            if (cls < 0 || cls >= C) throw TensorError("nll_loss: class index out of range");
            losses[n] = -x[n * C + cls];
        }
    } else if (target->dtype() == DType::kFloat32) {
        const float* t = target->data<float>();
        for (int64_t n = 0; n < N; ++n) {
            int64_t cls = static_cast<int64_t>(t[n]);
            if (cls < 0 || cls >= C) throw TensorError("nll_loss: class index out of range");
            losses[n] = -x[n * C + cls];
        }
    } else {
        throw TensorError("nll_loss: target must be int32, int64, or float32");
    }
    TensorPtr result;
    if (reduction == "none") {
        result = tensor(losses);
    } else if (reduction == "mean") {
        float s = std::accumulate(losses.begin(), losses.end(), 0.0f);
        result = full({1}, s / static_cast<float>(N));
    } else if (reduction == "sum") {
        float s = std::accumulate(losses.begin(), losses.end(), 0.0f);
        result = full({1}, s);
    } else {
        throw TensorError("nll_loss: invalid reduction");
    }
    if (autograd_active() && input->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<NLLLossBackward>(input, target, reduction);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {input}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, input](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (input->requires_grad() && !grads.empty() && grads[0]) {
                accumulate_gradient(input, grads[0]);
            }
            return grads;
        });
        #endif
    }
    return result;
}

TensorPtr batch_norm(const TensorPtr& input, const TensorPtr& weight, const TensorPtr& bias,
                     const TensorPtr& running_mean, const TensorPtr& running_var,
                     bool training, float momentum, float eps) {
    // Shape: [N, C, *]
    const auto& ishape = input->shape();
    if (ishape.size() < 2) throw TensorError("batch_norm: input must be at least 2D [N,C,…]");
    int64_t N = ishape[0];
    int64_t C = ishape[1];
    int64_t S = 1;
    for (size_t i = 2; i < ishape.size(); ++i) S *= ishape[i];
    int64_t inner = S;

    auto output = zeros(ishape, input->dtype(), input->device());
    auto mean = zeros({C}, input->dtype(), input->device());
    auto var = zeros({C}, input->dtype(), input->device());
    float* mean_d = mean->data<float>();
    float* var_d = var->data<float>();
    const float* x = input->data<float>();
    float* y = output->data<float>();

    // Compute mean/var (training) or use running stats
    const bool use_batch_stats = training || !running_mean || !running_var;
    if (use_batch_stats) {
        for (int64_t c = 0; c < C; ++c) {
            double m = 0.0;
            double v = 0.0;
            int64_t count = N * inner;
            for (int64_t n = 0; n < N; ++n) {
                const float* x_ptr = x + (n * C + c) * inner;
                for (int64_t s = 0; s < inner; ++s) m += x_ptr[s];
            }
            m /= static_cast<double>(count);
            for (int64_t n = 0; n < N; ++n) {
                const float* x_ptr = x + (n * C + c) * inner;
                for (int64_t s = 0; s < inner; ++s) {
                    double d = static_cast<double>(x_ptr[s]) - m;
                    v += d * d;
                }
            }
            v /= static_cast<double>(count);
            mean_d[c] = static_cast<float>(m);
            var_d[c] = static_cast<float>(v);
        }
        if (running_mean && running_var) {
            float* rm = const_cast<Tensor*>(running_mean.get())->data<float>();
            float* rv = const_cast<Tensor*>(running_var.get())->data<float>();
            for (int64_t c = 0; c < C; ++c) {
                rm[c] = (1.0f - momentum) * rm[c] + momentum * mean_d[c];
                rv[c] = (1.0f - momentum) * rv[c] + momentum * var_d[c];
            }
        }
    } else {
        std::memcpy(mean_d, running_mean->data<float>(), sizeof(float) * C);
        std::memcpy(var_d, running_var->data<float>(), sizeof(float) * C);
    }

    const float* w = weight ? weight->data<float>() : nullptr;
    const float* b = bias ? bias->data<float>() : nullptr;
    for (int64_t c = 0; c < C; ++c) {
        float inv_std = 1.0f / std::sqrt(var_d[c] + eps);
        for (int64_t n = 0; n < N; ++n) {
            const float* x_ptr = x + (n * C + c) * inner;
            float* y_ptr = y + (n * C + c) * inner;
            for (int64_t s = 0; s < inner; ++s) {
                float xhat = (x_ptr[s] - mean_d[c]) * inv_std;
                float val = xhat;
                if (w) val *= w[c];
                if (b) val += b[c];
                y_ptr[s] = val;
            }
        }
    }

    if (autograd_active() && (input->requires_grad() || (weight && weight->requires_grad()) || (bias && bias->requires_grad()))) {
        output->set_requires_grad(true);
        auto backward_fn = std::make_shared<BatchNormBackward>(input, weight ? weight : nullptr, mean, var, eps, use_batch_stats);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(output, {input, weight, bias}, backward_fn);
        #else
        output->set_grad_fn([backward_fn, input, weight, bias](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (input->requires_grad()) accumulate_gradient(input, grads[0]);
            if (weight && weight->requires_grad()) accumulate_gradient(weight, grads[1]);
            if (bias && bias->requires_grad()) accumulate_gradient(bias, grads[2]);
            return grads;
        });
        #endif
    }

    return output;
}
TensorPtr layer_norm(const TensorPtr& input, const TensorPtr& weight, const TensorPtr& bias, float eps) {
    if (!input || !weight || !bias) {
        throw TensorError("layer_norm: input, weight, and bias must not be null");
    }
    const auto& input_shape = input->shape();
    if (input_shape.empty()) {
        throw TensorError("layer_norm requires at least 1D input tensor");
    }
    int64_t normalized_dim = input_shape.back();
    if (normalized_dim <= 0) {
        throw TensorError("layer_norm: normalized_dim must be positive");
    }
    if (weight->numel() != normalized_dim || bias->numel() != normalized_dim) {
        throw TensorError("layer_norm: weight and bias size must match normalized_dim");
    }

    auto result = zeros(input_shape, input->dtype(), input->device());
    const float* input_data = input->data<float>();
    const float* weight_data = weight->data<float>();
    const float* bias_data = bias->data<float>();
    float* result_data = result->data<float>();

    int64_t batch_size = input->numel() / normalized_dim;

    const float inv_dim = 1.0f / static_cast<float>(normalized_dim);
    const float* OPS_RESTRICT w_ptr = weight_data;
    const float* OPS_RESTRICT b_ptr = bias_data;
    for (int64_t b = 0; b < batch_size; ++b) {
        const float* OPS_RESTRICT batch_input = input_data + b * normalized_dim;
        float* OPS_RESTRICT batch_result = result_data + b * normalized_dim;

        int64_t i = 0;
#if defined(__aarch64__)
        float32x4_t vsum = vdupq_n_f32(0.0f);
        for (; i + 4 <= normalized_dim; i += 4) {
            vsum = vaddq_f32(vsum, vld1q_f32(batch_input + i));
        }
        float mean_acc = vaddvq_f32(vsum);
        for (; i < normalized_dim; ++i) mean_acc += batch_input[i];
#else
        float s0 = 0.0f, s1 = 0.0f, s2 = 0.0f, s3 = 0.0f;
        for (; i + 4 <= normalized_dim; i += 4) {
            s0 += batch_input[i + 0];
            s1 += batch_input[i + 1];
            s2 += batch_input[i + 2];
            s3 += batch_input[i + 3];
        }
        float mean_acc = (s0 + s1) + (s2 + s3);
        for (; i < normalized_dim; ++i) mean_acc += batch_input[i];
#endif
        const float mean = mean_acc * inv_dim;

        i = 0;
#if defined(__aarch64__)
        const float32x4_t vmean = vdupq_n_f32(mean);
        float32x4_t vvar = vdupq_n_f32(0.0f);
        for (; i + 4 <= normalized_dim; i += 4) {
            const float32x4_t diff = vsubq_f32(vld1q_f32(batch_input + i), vmean);
            vvar = vfmaq_f32(vvar, diff, diff);
        }
        float var_acc = vaddvq_f32(vvar);
        for (; i < normalized_dim; ++i) {
            const float diff = batch_input[i] - mean;
            var_acc += diff * diff;
        }
#else
        float v0 = 0.0f, v1 = 0.0f, v2 = 0.0f, v3 = 0.0f;
        for (; i + 4 <= normalized_dim; i += 4) {
            const float d0 = batch_input[i + 0] - mean;
            const float d1 = batch_input[i + 1] - mean;
            const float d2 = batch_input[i + 2] - mean;
            const float d3 = batch_input[i + 3] - mean;
            v0 += d0 * d0;
            v1 += d1 * d1;
            v2 += d2 * d2;
            v3 += d3 * d3;
        }
        float var_acc = (v0 + v1) + (v2 + v3);
        for (; i < normalized_dim; ++i) {
            const float diff = batch_input[i] - mean;
            var_acc += diff * diff;
        }
#endif
        const float variance = var_acc * inv_dim;
        const float inv_std = 1.0f / std::sqrt(variance + eps);

        i = 0;
#if defined(__aarch64__)
        const float32x4_t vinv_std = vdupq_n_f32(inv_std);
        for (; i + 4 <= normalized_dim; i += 4) {
            const float32x4_t norm = vmulq_f32(vsubq_f32(vld1q_f32(batch_input + i), vmean), vinv_std);
            const float32x4_t out = vfmaq_f32(vld1q_f32(b_ptr + i), norm, vld1q_f32(w_ptr + i));
            vst1q_f32(batch_result + i, out);
        }
#endif
        for (; i < normalized_dim; ++i) {
            const float normalized = (batch_input[i] - mean) * inv_std;
            batch_result[i] = normalized * w_ptr[i] + b_ptr[i];
        }
    }

    if (autograd_active() && (input->requires_grad() || weight->requires_grad() || bias->requires_grad())) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<LayerNormBackward>(input, weight, bias, nullptr, nullptr, eps);
        register_backward(result, {input, weight, bias}, backward_fn);
        #else
        result->set_grad_fn([input, weight, bias, eps](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            LayerNormBackward impl(input, weight, bias, nullptr, nullptr, eps);
            auto grads = impl.apply(grad_output);
            if (input->requires_grad()) accumulate_gradient(input, grads[0]);
            if (weight->requires_grad()) accumulate_gradient(weight, grads[1]);
            if (bias->requires_grad()) accumulate_gradient(bias, grads[2]);
            return grads;
        });
        #endif
    }

      return result;
  }
  
  TensorPtr silu(const TensorPtr& x) {
      // SiLU(x) = x * sigmoid(x) = x / (1 + exp(-x))
      auto result = zeros(x->shape(), x->dtype(), x->device());
      const float* x_data = x->data<float>();
      float* result_data = result->data<float>();
      
      for (int64_t i = 0; i < x->numel(); ++i) {
          float val = x_data[i];
          float sigmoid_val = 1.0f / (1.0f + std::exp(-val));
          result_data[i] = val * sigmoid_val;
      }
      
      if (autograd_active() && x->requires_grad()) {
          result->set_requires_grad(true);
          auto backward_fn = std::make_shared<SiLUBackward>(x);
          #ifdef USE_NEW_AUTOGRAD_ENGINE
          register_backward(result, {x}, backward_fn);
          #else
          result->set_grad_fn([backward_fn, x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
              auto grads = backward_fn->apply(grad_output);
              if (x->requires_grad()) accumulate_gradient(x, grads[0]);
              return grads;
          });
          #endif
      }
      
      return result;
  }
  
  TensorPtr rms_norm(const TensorPtr& input, const TensorPtr& weight, float eps) {
      // RMSNorm: x / sqrt(mean(x^2) + eps) * weight
      const auto& input_shape = input->shape();
      int64_t normalized_dim = input_shape.back();

      auto result = zeros(input_shape, input->dtype(), input->device());
      const float* input_data = input->data<float>();
      const float* weight_data = weight->data<float>();
      float* result_data = result->data<float>();

      int64_t batch_size = input->numel() / normalized_dim;

      const double inv_dim = 1.0 / static_cast<double>(normalized_dim);
      const float* OPS_RESTRICT w_ptr = weight_data;
      for (int64_t b = 0; b < batch_size; ++b) {
          const float* OPS_RESTRICT batch_input = input_data + b * normalized_dim;
          float* OPS_RESTRICT batch_result = result_data + b * normalized_dim;

          // High-precision 4-way unrolled accumulation to break FP add dependency latency
          double s0 = 0.0, s1 = 0.0, s2 = 0.0, s3 = 0.0;
          int64_t i = 0;
          for (; i + 4 <= normalized_dim; i += 4) {
              const double x0 = static_cast<double>(batch_input[i + 0]);
              const double x1 = static_cast<double>(batch_input[i + 1]);
              const double x2 = static_cast<double>(batch_input[i + 2]);
              const double x3 = static_cast<double>(batch_input[i + 3]);
              s0 += x0 * x0;
              s1 += x1 * x1;
              s2 += x2 * x2;
              s3 += x3 * x3;
          }
          double square_sum = (s0 + s1) + (s2 + s3);
          for (; i < normalized_dim; ++i) {
              const double xv = static_cast<double>(batch_input[i]);
              square_sum += xv * xv;
          }
          const float inv_rms = static_cast<float>(1.0 / std::sqrt(square_sum * inv_dim + static_cast<double>(eps)));

          i = 0;
#if defined(__aarch64__)
          const float32x4_t vinv = vdupq_n_f32(inv_rms);
          const float32x4_t vone = vdupq_n_f32(1.0f);
          for (; i + 4 <= normalized_dim; i += 4) {
              const float32x4_t x_norm = vmulq_f32(vld1q_f32(batch_input + i), vinv);
              const float32x4_t scale = vaddq_f32(vone, vld1q_f32(w_ptr + i));
              vst1q_f32(batch_result + i, vmulq_f32(x_norm, scale));
          }
#endif
          for (; i < normalized_dim; ++i) {
              // Gemma3: weights are stored as delta; forward multiplies by (1 + weight)
              batch_result[i] = (batch_input[i] * inv_rms) * (1.0f + w_ptr[i]);
          }
      }

  if (autograd_active() &&
      (input->requires_grad() || weight->requires_grad())) {
      result->set_requires_grad(true);
      #ifdef USE_NEW_AUTOGRAD_ENGINE
      auto backward_fn = std::make_shared<RMSNormBackward>(input, weight, eps);
      register_backward(result, {input, weight}, backward_fn);
      #else
      result->set_grad_fn([input, weight, eps](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
          RMSNormBackward impl(input, weight, eps);
          auto grads = impl.apply(grad_output);
          if (input->requires_grad()) accumulate_gradient(input, grads[0]);
          if (weight->requires_grad() && grads.size() > 1) accumulate_gradient(weight, grads[1]);
          return grads;
      });
      #endif
  }

      return result;
  }

  // Variant: RMSNorm with affine scale only (no +1). y = x / rms * weight
  TensorPtr rms_norm_affine(const TensorPtr& input, const TensorPtr& weight, float eps) {
      const auto& input_shape = input->shape();
      int64_t D = input_shape.back();
      auto result = zeros(input_shape, input->dtype(), input->device());
      const float* x = input->data<float>();
      const float* w = weight->data<float>();
      float* y = result->data<float>();
      int64_t batch = input->numel() / D;
      const double inv_D = 1.0 / static_cast<double>(D);
      const float* OPS_RESTRICT w_ptr = w;
      for (int64_t b = 0; b < batch; ++b) {
          const float* OPS_RESTRICT xb = x + b * D;
          float* OPS_RESTRICT yb = y + b * D;
          double s0 = 0.0, s1 = 0.0, s2 = 0.0, s3 = 0.0;
          int64_t i = 0;
          for (; i + 4 <= D; i += 4) {
              const double x0 = static_cast<double>(xb[i + 0]);
              const double x1 = static_cast<double>(xb[i + 1]);
              const double x2 = static_cast<double>(xb[i + 2]);
              const double x3 = static_cast<double>(xb[i + 3]);
              s0 += x0 * x0;
              s1 += x1 * x1;
              s2 += x2 * x2;
              s3 += x3 * x3;
          }
          double sqsum = (s0 + s1) + (s2 + s3);
          for (; i < D; ++i) {
              const double xv = static_cast<double>(xb[i]);
              sqsum += xv * xv;
          }
          const float inv_rms = static_cast<float>(1.0 / std::sqrt(sqsum * inv_D + static_cast<double>(eps)));
          i = 0;
#if defined(__aarch64__)
          const float32x4_t vinv = vdupq_n_f32(inv_rms);
          for (; i + 4 <= D; i += 4) {
              const float32x4_t x_norm = vmulq_f32(vld1q_f32(xb + i), vinv);
              vst1q_f32(yb + i, vmulq_f32(x_norm, vld1q_f32(w_ptr + i)));
          }
#endif
          for (; i < D; ++i) {
              yb[i] = (xb[i] * inv_rms) * w_ptr[i];
          }
      }
      if (autograd_active() && (input->requires_grad() || weight->requires_grad())) {
          result->set_requires_grad(true);
          #ifdef USE_NEW_AUTOGRAD_ENGINE
          auto backward_fn = std::make_shared<RMSNormAffineBackward>(input, weight, eps);
          register_backward(result, {input, weight}, backward_fn);
          #else
          result->set_grad_fn([input, weight, eps](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
              RMSNormAffineBackward impl(input, weight, eps);
              auto grads = impl.apply(grad_output);
              if (input->requires_grad()) accumulate_gradient(input, grads[0]);
              if (weight->requires_grad() && grads.size() > 1) accumulate_gradient(weight, grads[1]);
              return grads;
          });
          #endif
      }
      return result;
  }
  
  TensorPtr cross_entropy_loss(const TensorPtr& input, const TensorPtr& target, const std::string& reduction) {

    const auto& input_shape = input->shape();
    const auto& target_shape = target->shape();

    if (input_shape.size() != 2) {
        throw TensorError("cross_entropy_loss: input must be 2D [batch_size, num_classes]");
    }
    if (target_shape.size() != 1) {
        throw TensorError("cross_entropy_loss: target must be 1D [batch_size]");
    }
    if (input_shape[0] != target_shape[0]) {
        throw TensorError("cross_entropy_loss: batch size mismatch");
    }

    int64_t batch_size = input_shape[0];
    int64_t num_classes = input_shape[1];

    auto log_probs = log_softmax(input, -1);
    const float* log_probs_data = log_probs->data<float>();
    
        // [Translated]
    std::vector<float> losses(batch_size);
    
    // 🔧 Support ignore_index=-100 (to ignore pad tokens)
    const int ignore_index = -100;
    int valid_count = 0;
    
    if (target->dtype() == DType::kInt32) {
        const int32_t* target_data = target->data<int32_t>();
        for (int64_t b = 0; b < batch_size; ++b) {
            int target_class = target_data[b];
            
            // Skip ignore_index (pad token)
            if (target_class == ignore_index) {
                losses[b] = 0.0f;
                continue;
            }
            
            if (target_class < 0 || target_class >= num_classes) {
                throw TensorError("cross_entropy_loss: target class index out of range");
            }
            losses[b] = -log_probs_data[b * num_classes + target_class];
            valid_count++;
        }
    } else if (target->dtype() == DType::kInt64) {
        const int64_t* target_data = target->data<int64_t>();
        for (int64_t b = 0; b < batch_size; ++b) {
            int64_t target_class = target_data[b];
            if (target_class == ignore_index) {
                losses[b] = 0.0f;
                continue;
            }
            if (target_class < 0 || target_class >= num_classes) {
                throw TensorError("cross_entropy_loss: target class index out of range");
            }
            losses[b] = -log_probs_data[b * num_classes + target_class];
            valid_count++;
        }
    } else if (target->dtype() == DType::kFloat32) {
        const float* target_data = target->data<float>();
        for (int64_t b = 0; b < batch_size; ++b) {
            int target_class = static_cast<int>(target_data[b]);
            
            // Skip ignore_index (pad token)
            if (target_class == ignore_index) {
                losses[b] = 0.0f;
                continue;
            }
            
            if (target_class < 0 || target_class >= num_classes) {
                throw TensorError("cross_entropy_loss: target class index out of range");
            }
            losses[b] = -log_probs_data[b * num_classes + target_class];
            valid_count++;
        }
    } else {
        throw TensorError("cross_entropy_loss: target must be int32, int64, or float32");
    }

    TensorPtr result;
    if (reduction == "none") {
        result = tensor(losses);
    } else if (reduction == "mean") {
        float sum = std::accumulate(losses.begin(), losses.end(), 0.0f);
        // 🔧 Key: for mean reduce only divide by valid samples, excluding ignored pads
        float divisor = (valid_count > 0) ? static_cast<float>(valid_count) : 1.0f;
        result = full({1}, sum / divisor);
    } else if (reduction == "sum") {
        float sum = std::accumulate(losses.begin(), losses.end(), 0.0f);
        result = full({1}, sum);
    } else {
        throw TensorError("cross_entropy_loss: invalid reduction '" + reduction + "'");
    }

    if (autograd_active() && input->requires_grad()) {
        result->set_requires_grad(true);
        
        auto backward_fn = std::make_shared<CrossEntropyLossBackward>(input, target, reduction);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {input}, backward_fn);
        #else
        // Legacy recursive backward
        result->set_grad_fn([input, target, reduction, batch_size, num_classes](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grad_input = zeros(input->shape(), input->dtype(), input->device());
            
                        // [Translated]
            auto probs = softmax(input, -1);
            const float* probs_data = probs->data<float>();
            float* grad_data = grad_input->data<float>();
            const float grad_scale = grad_output->data<float>()[0];
            
            // gradientCompute：grad = (softmax - one_hot) * grad_output
            if (target->dtype() == DType::kInt32) {
                const int32_t* target_data = target->data<int32_t>();
                for (int64_t b = 0; b < batch_size; ++b) {
                    int target_class = target_data[b];
                    for (int64_t c = 0; c < num_classes; ++c) {
                        int64_t idx = b * num_classes + c;
                        float prob = probs_data[idx];
                        float one_hot = (c == target_class) ? 1.0f : 0.0f;
                        grad_data[idx] = (prob - one_hot) * grad_scale;
                        if (reduction == "mean") {
                            grad_data[idx] /= batch_size;
                        }
                    }
                }
            } else {
                const float* target_data = target->data<float>();
                for (int64_t b = 0; b < batch_size; ++b) {
                    int target_class = static_cast<int>(target_data[b]);
                    for (int64_t c = 0; c < num_classes; ++c) {
                        int64_t idx = b * num_classes + c;
                        float prob = probs_data[idx];
                        float one_hot = (c == target_class) ? 1.0f : 0.0f;
                        grad_data[idx] = (prob - one_hot) * grad_scale;
                        if (reduction == "mean") {
                            grad_data[idx] /= batch_size;
                        }
                    }
                }
            }
            
            // accumulategradienttoinput
            accumulate_gradient(input, grad_input);
            return {};
        });
        #endif
    }

    return result;
}

TensorPtr reshape(const TensorPtr& tensor, const std::vector<int64_t>& shape) {
    auto result = tensor->reshape(shape);

    // Tensor::reshape already registers the backward edge in the new engine.
    // Re-registering it here would accumulate the same gradient twice.
    #ifndef USE_NEW_AUTOGRAD_ENGINE
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        result->set_grad_fn([tensor, original_shape = tensor->shape()](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            // [Translated comment removed - see documentation]
            auto grad_input = grad_output->reshape(original_shape);
            accumulate_gradient(tensor, grad_input);
            return {};
        });
    }
    #endif
    
    return result;
}

TensorPtr view(const TensorPtr& tensor, const std::vector<int64_t>& shape) {
    return tensor->view(shape);
}

TensorPtr flatten(const TensorPtr& tensor, int start_dim, int end_dim) {
    const auto& shape = tensor->shape();
    int ndim = shape.size();

    if (start_dim < 0) start_dim += ndim;
    if (end_dim < 0) end_dim += ndim;

    if (start_dim < 0 || start_dim >= ndim || end_dim < 0 || end_dim >= ndim || start_dim > end_dim) {
        throw TensorError("flatten: invalid start_dim or end_dim");
    }

    std::vector<int64_t> new_shape;

    for (int i = 0; i < start_dim; ++i) {
        new_shape.push_back(shape[i]);
    }

    int64_t flattened_size = 1;
    for (int i = start_dim; i <= end_dim; ++i) {
        flattened_size *= shape[i];
    }
    new_shape.push_back(flattened_size);

    for (size_t i = end_dim + 1; i < shape.size(); ++i) {
        new_shape.push_back(shape[i]);
    }

    return reshape(tensor, new_shape);
}

TensorPtr squeeze(const TensorPtr& tensor, int dim) {
    return tensor->squeeze(dim);
}

TensorPtr unsqueeze(const TensorPtr& tensor, int dim) {
    return tensor->unsqueeze(dim);
}

TensorPtr sum(const TensorPtr& tensor, int dim, bool keepdim) {

    const auto& shape = tensor->shape();
    int ndim = shape.size();
    
    if (dim != -1) {
                // [Translated]
        if (dim < 0) dim += ndim;
        if (dim < 0 || dim >= ndim) {
            throw TensorError("sum: dimension out of range");
        }
        
        // Computeresultshape
        std::vector<int64_t> result_shape;
        for (int i = 0; i < ndim; ++i) {
            if (i != dim) {
                result_shape.push_back(shape[i]);
            } else if (keepdim) {
                result_shape.push_back(1);
            }
        }
        
        if (result_shape.empty()) {
            result_shape.push_back(1);
        }
        
        auto result = zeros(result_shape, tensor->dtype(), tensor->device());
        const float* src_data = tensor->data<float>();
        float* dst_data = result->data<float>();
        
                // [Translated]
        int64_t outer_size = 1;
        for (int i = 0; i < dim; ++i) {
            outer_size *= shape[i];
        }
        
        int64_t inner_size = 1;
        for (int i = dim + 1; i < ndim; ++i) {
            inner_size *= shape[i];
        }
        
        int64_t sum_size = shape[dim];
        
        if (inner_size == 1) {
            for (int64_t outer = 0; outer < outer_size; ++outer) {
                const float* OPS_RESTRICT row = src_data + outer * sum_size;
                float s0 = 0.0f, s1 = 0.0f, s2 = 0.0f, s3 = 0.0f;
                int64_t s = 0;
                for (; s + 4 <= sum_size; s += 4) {
                    s0 += row[s + 0]; s1 += row[s + 1];
                    s2 += row[s + 2]; s3 += row[s + 3];
                }
                float sum_val = (s0 + s1) + (s2 + s3);
                for (; s < sum_size; ++s) sum_val += row[s];
                dst_data[outer] = sum_val;
            }
        } else {
            for (int64_t outer = 0; outer < outer_size; ++outer) {
                float* OPS_RESTRICT dst_row = dst_data + outer * inner_size;
                const float* base_src = src_data + outer * sum_size * inner_size;
                if (sum_size > 0) {
                    std::memcpy(dst_row, base_src, static_cast<size_t>(inner_size) * sizeof(float));
                    for (int64_t s = 1; s < sum_size; ++s) {
                        const float* OPS_RESTRICT src_row = base_src + s * inner_size;
                        for (int64_t inner = 0; inner < inner_size; ++inner) {
                            dst_row[inner] += src_row[inner];
                        }
                    }
                }
            }
        }
        
        if (autograd_active() && tensor->requires_grad()) {
            result->set_requires_grad(true);
            
            auto backward_fn = std::make_shared<SumBackward>(tensor->shape(), dim, keepdim);
            
            #ifdef USE_NEW_AUTOGRAD_ENGINE
            register_backward(result, {tensor}, backward_fn);
            #else
            result->set_grad_fn([tensor, dim, keepdim, original_shape = shape](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
                // sumgradientpropagate：duplicategrad_outputtooriginalshape
                auto grad_expanded = grad_output;
                
                // ifnonekeepdim，requireadddimension
                if (!keepdim) {
                    auto new_shape = grad_output->shape();
                    new_shape.insert(new_shape.begin() + dim, 1);
                    grad_expanded = grad_expanded->reshape(new_shape);
                }
                
                // createwithoriginaltensorsameshapegradient
                auto grad_input = zeros(original_shape, tensor->dtype(), tensor->device());
                const float* grad_data = grad_expanded->data<float>();
                float* input_grad_data = grad_input->data<float>();
                
                // willgradientcopytoallsummedposition
                int64_t total = tensor->numel();
                int64_t repeat_count = original_shape[dim];
                int64_t block_size = grad_expanded->numel();
                
                for (int64_t i = 0; i < total; ++i) {
                    int64_t grad_idx = i / repeat_count % block_size;
                    input_grad_data[i] = grad_data[grad_idx];
                }
                
                accumulate_gradient(tensor, grad_input);
                return {};
            });
            #endif
        }
        
        return result;
    }

    // dim == -1: sum all elements
    const float* data = tensor->data<float>();
    float sum_val = 0.0f;

    for (int64_t i = 0; i < tensor->numel(); ++i) {
        sum_val += data[i];
    }

    std::vector<int64_t> result_shape = keepdim ? tensor->shape() : std::vector<int64_t>{};
    if (keepdim) {
        std::fill(result_shape.begin(), result_shape.end(), 1);
    }

    auto result = full(result_shape.empty() ? std::vector<int64_t>{1} : result_shape, sum_val);

    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);

        auto backward_fn = std::make_shared<SumBackward>(tensor->shape(), dim, keepdim);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {

            auto grad_input = zeros(tensor->shape(), tensor->dtype(), tensor->device());
            float grad_val = grad_output->data<float>()[0];

            float* grad_data = grad_input->data<float>();
            for (int64_t i = 0; i < tensor->numel(); ++i) {
                grad_data[i] = grad_val;
            }

            if (tensor->requires_grad()) {
                accumulate_gradient(tensor, grad_input);
            }

            return {grad_input};
        });
        #endif
    }

    return result;
}

TensorPtr mean(const TensorPtr& tensor, int dim, bool keepdim) {
    auto sum_result = sum(tensor, dim, keepdim);
    float count = 0.0f;
    if (dim == -1) {
        count = static_cast<float>(tensor->numel());
    } else {
        int ndim = tensor->ndim();
        int d = dim < 0 ? dim + ndim : dim;
        if (d < 0 || d >= ndim) {
            throw TensorError("mean: dimension out of range");
        }
        count = static_cast<float>(tensor->shape()[d]);
    }
    return div(sum_result, count);
}

bool same_shape(const TensorPtr& a, const TensorPtr& b) {
    return a->shape() == b->shape();
}

bool broadcastable(const TensorPtr& a, const TensorPtr& b) {
    return can_broadcast(a, b);
}

std::vector<int64_t> broadcast_shape(const TensorPtr& a, const TensorPtr& b) {
    return broadcast_shapes(a, b);
}

std::vector<int64_t> infer_broadcast_shape(const TensorPtr& a, const TensorPtr& b) {

    const auto& shape_a = a->shape();
    const auto& shape_b = b->shape();

    size_t max_dims = std::max(shape_a.size(), shape_b.size());
    std::vector<int64_t> result_shape(max_dims);

    for (size_t i = 0; i < max_dims; ++i) {
        int64_t dim_a = (i < shape_a.size()) ? shape_a[shape_a.size() - 1 - i] : 1;
        int64_t dim_b = (i < shape_b.size()) ? shape_b[shape_b.size() - 1 - i] : 1;

        if (dim_a == 1) {
            result_shape[max_dims - 1 - i] = dim_b;
        } else if (dim_b == 1) {
            result_shape[max_dims - 1 - i] = dim_a;
        } else if (dim_a == dim_b) {
            result_shape[max_dims - 1 - i] = dim_a;
        } else {
            throw TensorError("Cannot broadcast tensors");
        }
    }

    return result_shape;
}

TensorPtr create_causal_mask(int seq_len, DType dtype, Device device) {
    auto mask = full({seq_len, seq_len}, 0.0f, dtype, device);
    float* mask_data = mask->data<float>();

    for (int i = 0; i < seq_len; ++i) {
        for (int j = 0; j < seq_len; ++j) {
            if (j > i) {
                mask_data[i * seq_len + j] = -1e10f;  // Changed from -1e9f to -1e10f for better masking
            }
        }
    }

    return mask;
}

TensorPtr apply_mask(const TensorPtr& input, const TensorPtr& mask, float mask_value) {
    if (!input || !mask) {
        throw TensorError("apply_mask: null input or mask");
    }
    if (input->dtype() != kFloat32 || mask->dtype() != kFloat32) {
        throw TensorError("apply_mask: expected kFloat32 input and mask");
    }

    auto result = zeros(input->shape(), input->dtype(), input->device());
    const float* input_data = input->data<float>();
    const float* mask_data = mask->data<float>();
    float* result_data = result->data<float>();

    if (input->shape() == mask->shape()) {
        const int64_t n = input->numel();
        for (int64_t i = 0; i < n; ++i) {
            const bool keep = mask_data[i] > 0.5f;
            result_data[i] = keep ? input_data[i] : mask_value;
        }
    } else if (input->ndim() == 3 && mask->ndim() == 2) {
        const auto& input_shape = input->shape();
        const auto& mask_shape = mask->shape();
        if (mask_shape[0] != input_shape[1] || mask_shape[1] != input_shape[2]) {
            throw TensorError("apply_mask: 2D mask shape must match last two dims of 3D input");
        }
        const int64_t batch = input_shape[0];
        const int64_t rows = input_shape[1];
        const int64_t cols = input_shape[2];
        const int64_t plane = rows * cols;
        for (int64_t b = 0; b < batch; ++b) {
            const float* in_b = input_data + b * plane;
            float* out_b = result_data + b * plane;
            for (int64_t idx = 0; idx < plane; ++idx) {
                const bool keep = mask_data[idx] > 0.5f;
                out_b[idx] = keep ? in_b[idx] : mask_value;
            }
        }
    } else if (input->ndim() == 4 && mask->ndim() == 2) {
        const auto& input_shape = input->shape();
        const auto& mask_shape = mask->shape();
        if (mask_shape[0] != input_shape[2] || mask_shape[1] != input_shape[3]) {
            throw TensorError("apply_mask: 2D mask shape must match last two dims of 4D input");
        }
        const int64_t outer = input_shape[0] * input_shape[1];
        const int64_t rows = input_shape[2];
        const int64_t cols = input_shape[3];
        const int64_t plane = rows * cols;
        for (int64_t bh = 0; bh < outer; ++bh) {
            const float* in_bh = input_data + bh * plane;
            float* out_bh = result_data + bh * plane;
            for (int64_t idx = 0; idx < plane; ++idx) {
                const bool keep = mask_data[idx] > 0.5f;
                out_bh[idx] = keep ? in_bh[idx] : mask_value;
            }
        }
    } else {
        throw TensorError("apply_mask: unsupported shape combination");
    }

    if (autograd_active() && input->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<ApplyMaskBackward>(input, mask);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {input}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, input](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (input->requires_grad()) {
                accumulate_gradient(input, grads[0]);
            }
            return grads;
        });
        #endif
    }

    return result;
}

TensorPtr repeat_kv_heads(const TensorPtr& kv, int repeat_factor) {
    // kv shape: [batch, kv_heads, seq_len, head_dim]
    // output shape: [batch, kv_heads * repeat_factor, seq_len, head_dim]
    
    auto shape = kv->shape();
    if (shape.size() != 4) {
        throw std::runtime_error("repeat_kv_heads expects 4D tensor");
    }
    
    int64_t batch = shape[0];
    int64_t kv_heads = shape[1];
    int64_t seq_len = shape[2];
    int64_t head_dim = shape[3];
    
    auto result = zeros({batch, kv_heads * repeat_factor, seq_len, head_dim}, 
                       kv->dtype(), kv->device());
    
    const float* kv_data = kv->data<float>();
    float* result_data = result->data<float>();
    
        // [Translated]
    const int64_t head_elems = seq_len * head_dim;
    const size_t head_bytes = static_cast<size_t>(head_elems) * sizeof(float);
    const int64_t out_heads = kv_heads * repeat_factor;
    for (int64_t b = 0; b < batch; ++b) {
        const float* b_src = kv_data + b * kv_heads * head_elems;
        float* b_dst = result_data + b * out_heads * head_elems;
        for (int64_t kv_h = 0; kv_h < kv_heads; ++kv_h) {
            const float* head_src = b_src + kv_h * head_elems;
            for (int64_t rep = 0; rep < repeat_factor; ++rep) {
                float* head_dst = b_dst + (kv_h * repeat_factor + rep) * head_elems;
                std::memcpy(head_dst, head_src, head_bytes);
            }
        }
    }
    
    if (autograd_active() && kv->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<RepeatKVHeadsBackward>(repeat_factor);
        register_backward(result, {kv}, backward_fn);
        #else
        result->set_grad_fn([kv, repeat_factor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            // Legacy: sum repeats back
            const auto& gshape = grad_output->shape();
            int64_t g_batch = gshape[0], heads_rep = gshape[1], g_seq = gshape[2], g_dim = gshape[3];
            int64_t g_kv_heads = heads_rep / repeat_factor;
            auto grad_kv = zeros({g_batch, g_kv_heads, g_seq, g_dim}, grad_output->dtype(), grad_output->device());
            const float* src = grad_output->data<float>();
            float* dst = grad_kv->data<float>();
            for (int64_t b = 0; b < g_batch; ++b) {
                for (int64_t kvh = 0; kvh < g_kv_heads; ++kvh) {
                    for (int64_t rep = 0; rep < repeat_factor; ++rep) {
                        int64_t out_h = kvh * repeat_factor + rep;
                        for (int64_t seq_i = 0; seq_i < g_seq; ++seq_i) {
                            for (int64_t d = 0; d < g_dim; ++d) {
                                int64_t si = (((b * heads_rep + out_h) * g_seq + seq_i) * g_dim + d);
                                int64_t di = (((b * g_kv_heads + kvh) * g_seq + seq_i) * g_dim + d);
                                dst[di] += src[si];
                            }
                        }
                    }
                }
            }
            accumulate_gradient(kv, grad_kv);
            return {grad_kv};
        });
        #endif
    }
    
    return result;
}

TensorPtr apply_rope(const TensorPtr& x, int seq_len, int head_dim, float rope_theta) {
    // x shape: [batch, heads, seq_len, head_dim]
    // RoPE (Rotary Position Embedding) implementsation
    
    auto shape = x->shape();
    if (shape.size() != 4) {
        throw std::runtime_error("apply_rope expects 4D tensor: [batch, heads, seq_len, head_dim]");
    }
    
    int64_t batch = shape[0];
    int64_t heads = shape[1];
    int64_t actual_seq_len = shape[2];
    int64_t actual_head_dim = shape[3];
    
    if (actual_head_dim != head_dim || actual_seq_len != seq_len) {
        throw std::runtime_error("RoPE dimension mismatch");
    }
    
    auto result = zeros(shape, x->dtype(), x->device());
    
    const float* x_data = x->data<float>();
    float* result_data = result->data<float>();
    
        // [Translated]
    const int64_t half_dim = head_dim / 2;
    const bool odd_dim = (head_dim & 1) != 0;

    // Precompute frequencies [half_dim] and sin/cos tables [seq_len, half_dim] once across all batches & heads
    std::vector<float> inv_freq(static_cast<size_t>(half_dim));
    const float inv_head_dim = 1.0f / static_cast<float>(head_dim);
    for (int64_t d = 0; d < half_dim; ++d) {
        inv_freq[static_cast<size_t>(d)] = 1.0f / std::pow(rope_theta, (2.0f * static_cast<float>(d)) * inv_head_dim);
    }

    std::vector<float> cos_tab(static_cast<size_t>(seq_len * half_dim));
    std::vector<float> sin_tab(static_cast<size_t>(seq_len * half_dim));
    for (int64_t pos = 0; pos < seq_len; ++pos) {
        const float fpos = static_cast<float>(pos);
        float* c_row = cos_tab.data() + pos * half_dim;
        float* s_row = sin_tab.data() + pos * half_dim;
        for (int64_t d = 0; d < half_dim; ++d) {
            const float angle = fpos * inv_freq[static_cast<size_t>(d)];
            c_row[d] = std::cos(angle);
            s_row[d] = std::sin(angle);
        }
    }

    const int64_t total_bh = batch * heads;
    const int64_t head_stride = seq_len * head_dim;
    for (int64_t bh = 0; bh < total_bh; ++bh) {
        const float* bh_in = x_data + bh * head_stride;
        float* bh_out = result_data + bh * head_stride;
        for (int64_t pos = 0; pos < seq_len; ++pos) {
            const float* OPS_RESTRICT x1_ptr = bh_in + pos * head_dim;
            const float* OPS_RESTRICT x2_ptr = x1_ptr + half_dim;
            float* OPS_RESTRICT y1_ptr = bh_out + pos * head_dim;
            float* OPS_RESTRICT y2_ptr = y1_ptr + half_dim;
            const float* OPS_RESTRICT c_row = cos_tab.data() + pos * half_dim;
            const float* OPS_RESTRICT s_row = sin_tab.data() + pos * half_dim;

            int64_t d = 0;
#if defined(__aarch64__)
            for (; d + 4 <= half_dim; d += 4) {
                const float32x4_t x1 = vld1q_f32(x1_ptr + d);
                const float32x4_t x2 = vld1q_f32(x2_ptr + d);
                const float32x4_t cv = vld1q_f32(c_row + d);
                const float32x4_t sv = vld1q_f32(s_row + d);
                vst1q_f32(y1_ptr + d, vfmsq_f32(vmulq_f32(x1, cv), x2, sv));
                vst1q_f32(y2_ptr + d, vfmaq_f32(vmulq_f32(x1, sv), x2, cv));
            }
#endif
            for (; d < half_dim; ++d) {
                const float x1 = x1_ptr[d];
                const float x2 = x2_ptr[d];
                const float cv = c_row[d];
                const float sv = s_row[d];
                y1_ptr[d] = x1 * cv - x2 * sv;
                y2_ptr[d] = x1 * sv + x2 * cv;
            }
            if (odd_dim) {
                bh_out[pos * head_dim + head_dim - 1] = bh_in[pos * head_dim + head_dim - 1];
            }
        }
    }
    
    if (autograd_active() && x->requires_grad()) {
        result->set_requires_grad(true);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        auto backward_fn = std::make_shared<ApplyRoPEBackward>(seq_len, head_dim, rope_theta);
        register_backward(result, {x}, backward_fn);
        #else
        result->set_grad_fn([x](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            // Legacy: pass-through
            accumulate_gradient(x, grad_output);
            return {grad_output};
        });
        #endif
    }
    
    return result;
}

TensorPtr swiglu(const TensorPtr& gate, const TensorPtr& up) {
    // SwiGLU = SiLU(gate) * up
    if (!same_shape(gate, up)) {
        throw std::runtime_error("gate and up tensors must have the same shape for SwiGLU");
    }
    
    auto result = zeros(gate->shape(), gate->dtype(), gate->device());
    const float* gate_data = gate->data<float>();
    const float* up_data = up->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < gate->numel(); ++i) {
        float gate_val = gate_data[i];
        float up_val = up_data[i];
        
        // SiLU(gate) = gate / (1 + exp(-gate))
        float silu_gate = gate_val / (1.0f + std::exp(-gate_val));
        result_data[i] = silu_gate * up_val;
    }
    
    if (autograd_active() && (gate->requires_grad() || up->requires_grad())) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<SwiGLUBackward>(gate, up);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {gate, up}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, gate, up](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (gate->requires_grad()) accumulate_gradient(gate, grads[0]);
            if (up->requires_grad()) accumulate_gradient(up, grads[1]);
            return grads;
        });
        #endif
    }
    
    return result;
}

// LoRA Linearimplements
TensorPtr lora_linear(const TensorPtr& input, const TensorPtr& weight,
                     const TensorPtr& lora_A, const TensorPtr& lora_B,
                     float alpha, const TensorPtr& bias) {
    // Safety checks
    if (!input || !weight || !lora_A || !lora_B) {
        throw TensorError("lora_linear: input, weight, lora_A, lora_B must not be null");
    }
    
    // 🔧 Critical fix: weight is frozen; temporarily stash requires_grad state
    bool weight_requires_grad = weight->requires_grad();
    const_cast<Tensor*>(weight.get())->set_requires_grad(false);
    
    // Main branch: input @ weight (weight frozen, no MatmulBackward registered)
    // 🔧 Auto-correct shape: if weight is [Out, In], transpose to [In, Out]
    TensorPtr main_output;
    {
        const auto& in_shape = input->shape();
        const auto& w_shape = weight->shape();
        int64_t input_in_dim = in_shape.back();
        bool aligned = (w_shape.size() >= 2) && (w_shape[0] == input_in_dim);
        if (!aligned && w_shape.size() >= 2 && w_shape[1] == input_in_dim) {
            // Weight is [Out, In] → transpose to [In, Out]
            auto weight_t = transpose(weight, 0, 1);
            main_output = matmul(input, weight_t);
        } else {
            main_output = matmul(input, weight);
        }
    }
    
    // 🔧 Restore weight requires_grad state
    const_cast<Tensor*>(weight.get())->set_requires_grad(weight_requires_grad);
    
    if (bias) {
        main_output = add(main_output, bias);
    }
    
    // LoRA branch: input @ lora_A @ lora_B * alpha
    // 🔧 Normalize LoRA A/B shapes: A expects [In, Rank], B expects [Rank, Out]
    TensorPtr lora_A_eff = lora_A;
    TensorPtr lora_B_eff = lora_B;
    {
        const auto& in_shape = input->shape();
        int64_t input_in_dim = in_shape.back();
        const auto& a_shape = lora_A->shape();
        const auto& b_shape = lora_B->shape();
        // A: if [Rank, In], transpose to [In, Rank]
        if (a_shape.size() == 2 && a_shape[0] != input_in_dim && a_shape[1] == input_in_dim) {
            lora_A_eff = transpose(lora_A, 0, 1);
        }
        // B: if [Out, Rank], transpose to [Rank, Out]
        if (b_shape.size() == 2) {
            int64_t rank_dim = lora_A_eff->shape()[1];
            if (b_shape[0] != rank_dim && b_shape[1] == rank_dim) {
                lora_B_eff = transpose(lora_B, 0, 1);
            }
        }
    }
    auto lora_hidden = matmul(input, lora_A_eff);
    auto lora_output = matmul(lora_hidden, lora_B_eff);
    auto scaled_lora = mul(lora_output, alpha);
    
    // Merge main and LoRA branches
    auto result = add(main_output, scaled_lora);
    
        // [Translated]
    if (autograd_active() && (input->requires_grad() || lora_A->requires_grad() || lora_B->requires_grad())) {
        result->set_requires_grad(true);
        
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        // New engine: rely on matmul/add autograd; matmul already fixes batch-dim gradients
        #else
        // Old engine: Use grad_fn (recursive backward)
        result->set_grad_fn([input, weight, lora_A, lora_B, alpha, bias](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            
            // Compute lora_A gradient and accumulate
            if (lora_A->requires_grad()) {
                // 🔧 FIX: use 2D reshape to compute gradients and avoid 3D transpose issues
                auto grad_shape = grad_output->shape();
                auto input_shape = input->shape();
                
                // DEBUG: print shape info
                static int debug_grad_A_count = 0;
                if (false && debug_grad_A_count++ < 5) {  // 🔧 DEBUG output disabled
                    std::cout << "    🔍 DEBUG grad_A compute:" << std::endl;
                    std::cout << "      grad_output shape: [";
                    for (size_t i = 0; i < grad_shape.size(); ++i) {
                        std::cout << grad_shape[i];
                        if (i < grad_shape.size() - 1) std::cout << ", ";
                    }
                    std::cout << "]" << std::endl;
                    std::cout << "      input shape: [";
                    for (size_t i = 0; i < input_shape.size(); ++i) {
                        std::cout << input_shape[i];
                        if (i < input_shape.size() - 1) std::cout << ", ";
                    }
                    std::cout << "]" << std::endl;
                    std::cout << "      lora_A: [" << lora_A->shape()[0] << ", " << lora_A->shape()[1] << "]" << std::endl;
                    std::cout << "      lora_B: [" << lora_B->shape()[0] << ", " << lora_B->shape()[1] << "]" << std::endl;
                }
                
                // Flatten batch dimensions: [B, S, D] → [B*S, D]
                int64_t batch_seq = 1;
                for (size_t i = 0; i < grad_shape.size() - 1; ++i) {
                    batch_seq *= grad_shape[i];
                }
                int64_t out_dim = grad_shape[grad_shape.size() - 1];
                int64_t in_dim = input_shape[input_shape.size() - 1];
                
                auto grad_output_2d = reshape(grad_output, {batch_seq, out_dim});
                auto input_2d = reshape(input, {batch_seq, in_dim});
                
                // 🔧 DEBUG输出已禁用
                
                // grad_lora_hidden = grad_output @ lora_B^T: [B*S, out] @ [out, rank] = [B*S, rank]
                auto lora_B_t = transpose(lora_B, 0, 1);
                
                // 🔧 DEBUG输出已禁用
                
                auto grad_lora_hidden = matmul(grad_output_2d, lora_B_t);
                
                // grad_lora_A = input^T @ grad_lora_hidden: [in, B*S] @ [B*S, rank] = [in, rank]
                auto input_2d_t = transpose(input_2d, 0, 1);
                
                // 🔧 DEBUG输出已禁用
                
                auto grad_lora_A_raw = matmul(input_2d_t, grad_lora_hidden);
                auto grad_lora_A = mul(grad_lora_A_raw, alpha);
                accumulate_gradient(lora_A, grad_lora_A);
            }
            
            // Compute lora_B gradient and accumulate
            if (lora_B->requires_grad()) {
                // 🔧 FIX: likewise use 2D reshape
                auto grad_shape = grad_output->shape();
                auto input_shape = input->shape();
                
                int64_t batch_seq = 1;
                for (size_t i = 0; i < grad_shape.size() - 1; ++i) {
                    batch_seq *= grad_shape[i];
                }
                int64_t out_dim = grad_shape[grad_shape.size() - 1];
                int64_t in_dim = input_shape[input_shape.size() - 1];
                
                auto input_2d = reshape(input, {batch_seq, in_dim});
                auto grad_output_2d = reshape(grad_output, {batch_seq, out_dim});
                
                // grad_lora_B_hidden = input @ lora_A: [B*S, in] @ [in, rank] = [B*S, rank]
                auto grad_lora_B_hidden = matmul(input_2d, lora_A);
                
                // grad_lora_B = grad_lora_B_hidden^T @ grad_output: [rank, B*S] @ [B*S, out] = [rank, out]
                auto lora_hidden_t = transpose(grad_lora_B_hidden, 0, 1);
                auto grad_lora_B_raw = matmul(lora_hidden_t, grad_output_2d);
                auto grad_lora_B = mul(grad_lora_B_raw, alpha);
                accumulate_gradient(lora_B, grad_lora_B);
            }
            
            // Propagate gradient to input
            if (input->requires_grad()) {
                auto grad_input_main = matmul(grad_output, transpose(weight, 0, 1));
                auto lora_B_t = transpose(lora_B, 0, 1);
                auto lora_A_t = transpose(lora_A, 0, 1);
                auto grad_input_lora = matmul(matmul(grad_output, lora_B_t), lora_A_t);
                auto grad_input_lora_scaled = mul(grad_input_lora, alpha);
                auto grad_input_total = add(grad_input_main, grad_input_lora_scaled);
                accumulate_gradient(input, grad_input_total);
            }
            
            return {};
        });
        #endif
    }
    
    return result;
}

// compareoperatorimplements
TensorPtr eq(const TensorPtr& a, const TensorPtr& b) {
    auto result = zeros(a->shape(), a->dtype(), a->device());
    const float* data_a = a->data<float>();
    const float* data_b = b->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < a->numel(); ++i) {
        result_data[i] = (data_a[i] == data_b[i]) ? 1.0f : 0.0f;
    }
    
    return result;
}

TensorPtr ne(const TensorPtr& a, const TensorPtr& b) {
    auto result = zeros(a->shape(), a->dtype(), a->device());
    const float* data_a = a->data<float>();
    const float* data_b = b->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < a->numel(); ++i) {
        result_data[i] = (data_a[i] != data_b[i]) ? 1.0f : 0.0f;
    }
    
    return result;
}

TensorPtr gt(const TensorPtr& a, const TensorPtr& b) {
    auto result = zeros(a->shape(), a->dtype(), a->device());
    const float* data_a = a->data<float>();
    const float* data_b = b->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < a->numel(); ++i) {
        result_data[i] = (data_a[i] > data_b[i]) ? 1.0f : 0.0f;
    }
    
    return result;
}

TensorPtr lt(const TensorPtr& a, const TensorPtr& b) {
    auto result = zeros(a->shape(), a->dtype(), a->device());
    const float* data_a = a->data<float>();
    const float* data_b = b->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < a->numel(); ++i) {
        result_data[i] = (data_a[i] < data_b[i]) ? 1.0f : 0.0f;
    }
    
    return result;
}

TensorPtr ge(const TensorPtr& a, const TensorPtr& b) {
    auto result = zeros(a->shape(), a->dtype(), a->device());
    const float* data_a = a->data<float>();
    const float* data_b = b->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < a->numel(); ++i) {
        result_data[i] = (data_a[i] >= data_b[i]) ? 1.0f : 0.0f;
    }
    
    return result;
}

TensorPtr le(const TensorPtr& a, const TensorPtr& b) {
    auto result = zeros(a->shape(), a->dtype(), a->device());
    const float* data_a = a->data<float>();
    const float* data_b = b->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < a->numel(); ++i) {
        result_data[i] = (data_a[i] <= data_b[i]) ? 1.0f : 0.0f;
    }
    
    return result;
}

// [Translated]
TensorPtr abs(const TensorPtr& tensor) {
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* data = tensor->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        result_data[i] = std::abs(data[i]);
    }
    
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<AbsBackward>(tensor);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    
    return result;
}

TensorPtr sqrt(const TensorPtr& tensor) {
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* data = tensor->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        result_data[i] = std::sqrt(data[i]);
    }
    
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<SqrtBackward>(tensor);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    
    return result;
}

TensorPtr exp(const TensorPtr& tensor) {
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* data = tensor->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        result_data[i] = std::exp(data[i]);
    }
    
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<ExpBackward>(result);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    
    return result;
}

TensorPtr log(const TensorPtr& tensor) {
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* data = tensor->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        result_data[i] = std::log(data[i]);
    }
    
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<LogBackward>(tensor);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    
    return result;
}

TensorPtr pow(const TensorPtr& tensor, float exponent) {
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* data = tensor->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        result_data[i] = std::pow(data[i], exponent);
    }
    
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<PowBackward>(tensor, exponent);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    
    return result;
}

TensorPtr clamp(const TensorPtr& tensor, float min_val, float max_val) {
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* data = tensor->data<float>();
    float* result_data = result->data<float>();
    
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        result_data[i] = std::min(std::max(data[i], min_val), max_val);
    }
    
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<ClampBackward>(tensor, min_val, max_val);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) {
                accumulate_gradient(tensor, grads[0]);
            }
            return grads;
        });
        #endif
    }
    
    return result;
}

// =========================================================================
// Data Type Operations (FP32 <-> FP16)
// =========================================================================
TensorPtr dropout(const TensorPtr& tensor, float p, bool training) {
    if (p < 0.0f || p >= 1.0f) {
        throw TensorError("dropout: p must be in [0,1)");
    }
    if (!training || p == 0.0f) {
        auto result = tensor->clone();
        if (autograd_active() && tensor->requires_grad()) {
            result->set_requires_grad(true);
            auto backward_fn = std::make_shared<PassThroughBackward>();
            #ifdef USE_NEW_AUTOGRAD_ENGINE
            register_backward(result, {tensor}, backward_fn);
            #else
            result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
                auto grads = backward_fn->apply(grad_output);
                if (tensor->requires_grad()) {
                    accumulate_gradient(tensor, grads[0]);
                }
                return grads;
            });
            #endif
        } else {
            result->set_requires_grad(false);
        }
        return result;
    }
    auto result = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    auto mask = zeros(tensor->shape(), tensor->dtype(), tensor->device());
    const float* x = tensor->data<float>();
    float* y = result->data<float>();
    float* m = mask->data<float>();
    float scale = 1.0f / (1.0f - p);
    static std::atomic<uint64_t> dropout_step_counter{0};
    const uint64_t call_id = dropout_step_counter.fetch_add(1, std::memory_order_relaxed);
    const uint32_t base_seed = static_cast<uint32_t>(call_id * 2654435761ull + 1013904223ull);
    for (int64_t i = 0; i < tensor->numel(); ++i) {
        uint32_t h = base_seed ^ static_cast<uint32_t>(i * 1664525u + 1013904223u);
        h ^= h >> 16;
        h *= 0x7feb352du;
        h ^= h >> 15;
        h *= 0x846ca68bu;
        h ^= h >> 16;
        float r = (h & 0xFFFFFFu) / static_cast<float>(0x1000000u);
        m[i] = (r >= p) ? 1.0f : 0.0f;
        y[i] = x[i] * m[i] * scale;
    }
    if (autograd_active() && tensor->requires_grad()) {
        result->set_requires_grad(true);
        auto backward_fn = std::make_shared<DropoutBackward>(mask, scale);
        #ifdef USE_NEW_AUTOGRAD_ENGINE
        register_backward(result, {tensor}, backward_fn);
        #else
        result->set_grad_fn([backward_fn, tensor](const TensorPtr& grad_output) -> std::vector<TensorPtr> {
            auto grads = backward_fn->apply(grad_output);
            if (tensor->requires_grad()) accumulate_gradient(tensor, grads[0]);
            return grads;
        });
        #endif
    }
    return result;
}
TensorPtr cast(const TensorPtr& tensor, DType target_dtype) {
    if (!tensor) {
        throw TensorError("cast: input tensor is null");
    }

    const DType src_dtype = tensor->dtype();
    if (src_dtype == target_dtype) {
        // [Translated comment removed - see documentation]
        return tensor->clone();
    }

    auto result = std::make_shared<Tensor>(tensor->shape(), target_dtype, tensor->device());

    if (src_dtype == kFloat32 && target_dtype == kFloat16) {
        const float* src = tensor->data<float>();
        uint16_t* dst = result->data<uint16_t>();
        for (int64_t i = 0; i < tensor->numel(); ++i) {
            dst[i] = float32_to_fp16(src[i]);
        }
        return result;
    }

    if (src_dtype == kFloat32 && target_dtype == kBFloat16) {
        const float* src = tensor->data<float>();
        uint16_t* dst = result->data<uint16_t>();
        for (int64_t i = 0; i < tensor->numel(); ++i) {
            dst[i] = float32_to_bf16_bits(src[i]);
        }
        return result;
    }

    if (src_dtype == kFloat16 && target_dtype == kFloat32) {
        const uint16_t* src = tensor->data<uint16_t>();
        float* dst = result->data<float>();
        for (int64_t i = 0; i < tensor->numel(); ++i) {
            dst[i] = fp16_to_float32(src[i]);
        }
        return result;
    }

    if (src_dtype == kBFloat16 && target_dtype == kFloat32) {
        const uint16_t* src = tensor->data<uint16_t>();
        float* dst = result->data<float>();
        for (int64_t i = 0; i < tensor->numel(); ++i) {
            dst[i] = bf16_bits_to_float32(src[i]);
        }
        return result;
    }

    // [Translated comment removed - see documentation]
    if (DTypeUtils::is_floating_point(src_dtype) && DTypeUtils::is_floating_point(target_dtype)) {
        // [Translated comment removed - see documentation]
        TensorPtr as_fp32 = (src_dtype == kFloat32) ? tensor : cast(tensor, kFloat32);
        if (target_dtype == kFloat32) return as_fp32;
        return cast(as_fp32, target_dtype);
    }

    throw TensorError("cast: unsupported dtype conversion");
}

}
