#include "memory_efficient_attention.h"
#include "ops.h"
#include "backward_functions.h"
#ifdef USE_NEW_AUTOGRAD_ENGINE
#include "autograd_engine.h"
#endif
#include <algorithm>
#include <cmath>
#include <limits>

namespace ops {
namespace {
[[maybe_unused]] int64_t offset(const TensorPtr& t, int64_t b, int64_t h, int64_t s, int64_t d) {
    const auto& shape = t->shape();
    return ((b * shape[1] + h) * shape[2] + s) * shape[3] + d;
}
void check_tensor(const TensorPtr& t) {
    if (!t || t->dtype() != kFloat32 || !t->device().is_cpu())
        throw std::invalid_argument("streaming attention requires CPU FP32 tensors");
}

// Forward and backward share masking and normalization; only O(S) scratch is used.
void probabilities(const TensorPtr& q, const TensorPtr& k, const TensorPtr& mask,
                   const TensorPtr& pad, float scale, bool causal,
                   int64_t b, int64_t h, int64_t i, std::vector<float>& p) {
    const int64_t H = q->shape()[1], S = q->shape()[2], D = q->shape()[3];
    const float* q_row = q->data<float>() + ((b * H + h) * S + i) * D;
    const float* k_head = k->data<float>() + (b * H + h) * S * D;
    const float* mask_row = mask ? (mask->data<float>() + i * S) : nullptr;
    const float* pad_row = pad ? (pad->data<float>() + b * S) : nullptr;
    float maximum = -std::numeric_limits<float>::infinity();
    for (int64_t j = 0; j < S; ++j) {
        const float* k_row = k_head + j * D;
        float score = 0;
        for (int64_t d = 0; d < D; ++d)
            score += q_row[d] * k_row[d];
        score *= scale;
        if (causal && j > i) score = -std::numeric_limits<float>::infinity();
        if (mask_row) score += mask_row[j];
        if (pad_row) score += pad_row[j];
        if (std::isnan(score) || score == std::numeric_limits<float>::infinity())
            throw std::runtime_error("streaming attention received non-finite logits");
        p[j] = score;
        maximum = std::max(maximum, score);
    }
    // An all -infinity row has no valid keys: output and gradient are zero.
    if (maximum == -std::numeric_limits<float>::infinity()) {
        std::fill(p.begin(), p.end(), 0.0f);
        return;
    }
    float sum = 0;
    for (auto& value : p) { value = std::exp(value - maximum); sum += value; }
    for (auto& value : p) value /= sum;
}

class StreamingBackward : public BackwardFunction {
public:
    StreamingBackward(TensorPtr q, TensorPtr k, TensorPtr v, TensorPtr mask,
                      TensorPtr pad, float scale, bool causal)
        : q_(q), k_(k), v_(v), mask_(mask), pad_(pad), scale_(scale), causal_(causal) {}
    std::vector<TensorPtr> apply(const TensorPtr& go) override {
        check_tensor(go);
        if (go->shape() != q_->shape()) throw std::invalid_argument("streaming attention gradient shape mismatch");
        auto dq = zeros(q_->shape()), dk = zeros(k_->shape()), dv = zeros(v_->shape());
        const auto shape = q_->shape();
        const int64_t B = shape[0], H = shape[1], S = shape[2], D = shape[3];
        const float* q_ptr = q_->data<float>();
        const float* k_ptr = k_->data<float>();
        const float* v_ptr = v_->data<float>();
        const float* go_ptr = go->data<float>();
        float* dq_ptr = dq->data<float>();
        float* dk_ptr = dk->data<float>();
        float* dv_ptr = dv->data<float>();
        std::vector<float> p(S), dp(S);
        for (int64_t b = 0; b < B; ++b) {
            for (int64_t h = 0; h < H; ++h) {
                const int64_t head_off = (b * H + h) * S * D;
                for (int64_t i = 0; i < S; ++i) {
                    probabilities(q_, k_, mask_, pad_, scale_, causal_, b, h, i, p);
                    const float* go_row = go_ptr + head_off + i * D;
                    const float* q_row = q_ptr + head_off + i * D;
                    float* dq_row = dq_ptr + head_off + i * D;
                    double dot = 0;
                    for (int64_t j = 0; j < S; ++j) {
                        const float* v_row = v_ptr + head_off + j * D;
                        float* dv_row = dv_ptr + head_off + j * D;
                        const float pj = p[j];
                        float acc = 0;
                        for (int64_t d = 0; d < D; ++d) {
                            const float g = go_row[d];
                            acc += g * v_row[d];
                            dv_row[d] += pj * g;
                        }
                        dp[j] = acc;
                        dot += static_cast<double>(pj) * static_cast<double>(acc);
                    }
                    for (int64_t j = 0; j < S; ++j) {
                        const float ds = (p[j] * (dp[j] - static_cast<float>(dot))) * scale_;
                        const float* k_row = k_ptr + head_off + j * D;
                        float* dk_row = dk_ptr + head_off + j * D;
                        for (int64_t d = 0; d < D; ++d) {
                            dq_row[d] += ds * k_row[d];
                            dk_row[d] += ds * q_row[d];
                        }
                    }
                }
            }
        }
        return {dq,dk,dv};
    }
private:
    TensorPtr q_,k_,v_,mask_,pad_;
    float scale_;
    bool causal_;
};
} // namespace

void online_softmax_weighted_sum(const float* logits, const float* values,
        int64_t S, int64_t D, float* output, float maximum) {
    double sum = 0;
    for (int64_t j=0; j<S; ++j) sum += std::exp(logits[j]-maximum);
    if (sum <= 0.0) return;
    const float inv_sum = 1.0f / static_cast<float>(sum);
    for (int64_t j=0; j<S; ++j) {
        const float w = std::exp(logits[j]-maximum) * inv_sum;
        const float* v_row = values + j * D;
        for (int64_t d=0; d<D; ++d)
            output[d] += w * v_row[d];
    }
}

TensorPtr memory_efficient_attention(const TensorPtr& q, const TensorPtr& k,
        const TensorPtr& v, const TensorPtr& mask, const MemoryEfficientAttentionConfig& config) {
    return memory_efficient_attention(q,k,v,mask,nullptr,config);
}

TensorPtr memory_efficient_attention(const TensorPtr& q, const TensorPtr& k,
        const TensorPtr& v, const TensorPtr& mask, const TensorPtr& pad,
        const MemoryEfficientAttentionConfig& config) {
    check_tensor(q); check_tensor(k); check_tensor(v);
    const auto shape = q->shape();
    if (shape.size()!=4 || k->shape()!=shape || v->shape()!=shape ||
        std::any_of(shape.begin(),shape.end(),[](int64_t d){return d<=0;}))
        throw std::invalid_argument("streaming attention expects matching positive [B,H,S,D] shapes");
    const int64_t B=shape[0], H=shape[1], S=shape[2], D=shape[3];
    if (mask) {
        check_tensor(mask);
        if (mask->shape()!=std::vector<int64_t>{S,S} || mask->requires_grad())
            throw std::invalid_argument("streaming attention mask must be a constant additive [S,S] tensor");
    }
    if (pad) {
        check_tensor(pad);
        if ((pad->shape()!=std::vector<int64_t>{B,S} && pad->shape()!=std::vector<int64_t>{B,1,1,S}) || pad->requires_grad())
            throw std::invalid_argument("streaming attention padding must be constant additive [B,S] or [B,1,1,S]");
    }
    if (!std::isfinite(config.scale)) throw std::invalid_argument("streaming attention scale must be finite");
    const float scale = config.scale>0 ? config.scale : 1/std::sqrt(static_cast<float>(D));
    // As in the previous training path, an explicit mask replaces automatic causality.
    const bool causal = !mask && config.use_causal_mask;
#ifndef USE_NEW_AUTOGRAD_ENGINE
    if (q->requires_grad() || k->requires_grad() || v->requires_grad()) {
        auto scores=mul(matmul(q,transpose(k,2,3)),scale);
        if (mask) scores=add(scores,mask);
        else if (causal) scores=add(scores,create_causal_mask(static_cast<int>(S),kFloat32,kCPU));
        if (pad) scores=add(scores,reshape(pad,{B,1,1,S}));
        return matmul(softmax(scores,-1),v);
    }
#endif
    auto out=zeros(shape);
    std::vector<float> p(S);
    for (int64_t b=0; b<B; ++b) for (int64_t h=0; h<H; ++h) for (int64_t i=0; i<S; ++i) {
        probabilities(q,k,mask,pad,scale,causal,b,h,i,p);
        for (int64_t j=0; j<S; ++j) for (int64_t d=0; d<D; ++d)
            out->data<float>()[offset(out,b,h,i,d)] += p[j]*v->data<float>()[offset(v,b,h,j,d)];
    }
#ifdef USE_NEW_AUTOGRAD_ENGINE
    if (q->requires_grad() || k->requires_grad() || v->requires_grad()) {
        out->set_requires_grad(true);
        autograd::Engine::instance().register_node(out,{q,k,v},
            std::make_shared<StreamingBackward>(q,k,v,mask,pad,scale,causal));
    }
#endif
    return out;
}
} // namespace ops
