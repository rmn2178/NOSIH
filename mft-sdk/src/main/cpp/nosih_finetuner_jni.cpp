/**
 * @file nosih_finetuner_jni.cpp
 * @brief Native C++17 JNI bridge for the NOSIH :mft-sdk Android LoRA fine-tuning
 *        and inference SDK (20/20 JNI export parity with NosihFineTuner.java).
 *
 * Responsibilities:
 * - Exposes the full closed-loop on-device C++17 lifecycle: AutoModelForCausalLM
 *   loading, native BPE/Gemma/HF tokenization, autoregressive token generation
 *   (greedy and top-k/top-p nucleus sampling), LoRA adapter injection and Adam
 *   training steps, no-grad holdout evaluation, PowerMonitor thermal/battery
 *   throttling, and portable atomic-staged NSL1 LoRA checkpoint export/reload.
 * - Provides iQOO 16 (SM8975 Snapdragon 8 Elite Extreme Gen 6, Oryon 2+3+3 @
 *   5.01 GHz) aware hardware probing via Linux getauxval(AT_HWCAP/AT_HWCAP2)
 *   (NEON, FP16, DOTPROD, I8MM, BF16, SVE, SVE2) and sysfs cpufreq topology
 *   classification (all-big tri-cluster, dual-cluster, big.LITTLE, homogeneous),
 *   plus Linux sched_setaffinity big-core thread pinning and FP32/Q8_0 SIMD
 *   micro-benchmarking.
 * - Thread & exception safety: all stateful session/autograd entrypoints
 *   serialize on native_runtime_mutex and translate C++ exceptions into Java
 *   IllegalArgumentException / IllegalStateException without crossing JNI UB
 *   boundaries.
 */

#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif

#include <jni.h>

#include "mobile_finetuner/mobile_finetuner.h"
#include "finetune_ops/core/autograd_engine.h"
#include "finetune_ops/core/lm_loss.h"
#include "finetune_ops/core/tokenizer.h"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <exception>
#include <filesystem>
#include <fstream>
#include <functional>
#include <iomanip>
#include <limits>
#include <locale>
#include <map>
#include <memory>
#include <mutex>
#include <random>
#include <set>
#include <sstream>
#include <stdexcept>
#include <string>
#include <thread>
#include <unordered_map>
#include <utility>
#include <vector>

#if defined(__linux__)
#include <sched.h>
#include <unistd.h>
#endif

#if defined(__aarch64__)
#include <arm_neon.h>
#if defined(__linux__) || defined(__ANDROID__)
#include <sys/auxv.h>
#ifndef AT_HWCAP
#define AT_HWCAP 16
#endif
#ifndef AT_HWCAP2
#define AT_HWCAP2 26
#endif
#ifndef HWCAP_ASIMD
#define HWCAP_ASIMD (1UL << 1)
#endif
#ifndef HWCAP_FPHP
#define HWCAP_FPHP (1UL << 9)
#endif
#ifndef HWCAP_ASIMDHP
#define HWCAP_ASIMDHP (1UL << 10)
#endif
#ifndef HWCAP_ASIMDDP
#define HWCAP_ASIMDDP (1UL << 20)
#endif
#ifndef HWCAP_SVE
#define HWCAP_SVE (1UL << 22)
#endif
#ifndef HWCAP2_SVE2
#define HWCAP2_SVE2 (1UL << 1)
#endif
#ifndef HWCAP2_I8MM
#define HWCAP2_I8MM (1UL << 13)
#endif
#ifndef HWCAP2_BF16
#define HWCAP2_BF16 (1UL << 14)
#endif
#endif
#elif defined(__x86_64__) || defined(_M_X64)
#include <immintrin.h>
#endif

namespace {

static_assert(sizeof(jint) == sizeof(int32_t), "jint must match int32_t");
static_assert(sizeof(jfloat) == sizeof(float), "jfloat must match float");

constexpr jint kMaxLoraRank = 1024;
constexpr jsize kMaxTargetModules = 256;
constexpr jint kMaxBatchSize = 1024;
constexpr jint kMaxSequenceLength = 32768;
constexpr jint kMaxNewTokens = 4096;
constexpr float kMinTempThresholdC = -20.0f;
constexpr float kMaxTempThresholdC = 120.0f;
constexpr float kMinSensorTempC = -40.0f;
constexpr float kMaxSensorTempC = 150.0f;
constexpr int kTopKLimit = 32;
constexpr float kTopPThreshold = 0.90f;
constexpr jint kMinBenchDim = 32;
constexpr jint kMaxBenchDim = 4096;
constexpr jint kMaxBenchIterations = 100000;
constexpr int kMaxProbedCpus = 256;
constexpr int kQ8BlockSize = 32;

struct NativeSession {
    // Destruction order is reverse of declaration: trainer references model,
    // so trainer must be declared after model.
    std::unique_ptr<ops::AutoModelForCausalLM> model;
    std::unique_ptr<ops::AutoTrainer> trainer;
    ops::AutoTrainerConfig trainer_config;
    bool has_trainer_config = false;
    std::unique_ptr<ops::energy::PowerMonitor> power_monitor;
    std::unique_ptr<ops::Tokenizer> tokenizer;
};

// Autograd, memory pool, and live session handles are process-wide.
// All JNI entrypoints serialize on runtime_mutex(). Process-lifetime heap
// storage prevents static-destruction-order crashes against MemoryManager /
// autograd::Engine singletons if the JVM exits with unclosed handles.
std::mutex& runtime_mutex() {
    static auto* mtx = new std::mutex();
    return *mtx;
}

std::unordered_map<jlong, std::unique_ptr<NativeSession>>& session_registry() {
    static auto* sessions = new std::unordered_map<jlong, std::unique_ptr<NativeSession>>();
    return *sessions;
}
jlong g_next_session_id = 1;

template <typename T>
class ScopedLocalRef {
public:
    ScopedLocalRef(JNIEnv* env, T ref) noexcept : env_(env), ref_(ref) {}
    ~ScopedLocalRef() {
        if (env_ != nullptr && ref_ != nullptr) {
            env_->DeleteLocalRef(ref_);
        }
    }
    ScopedLocalRef(const ScopedLocalRef&) = delete;
    ScopedLocalRef& operator=(const ScopedLocalRef&) = delete;

    T get() const noexcept { return ref_; }
    explicit operator bool() const noexcept { return ref_ != nullptr; }

private:
    JNIEnv* env_;
    T ref_;
};

class ScopedStringChars {
public:
    ScopedStringChars(JNIEnv* env, jstring str)
        : env_(env), str_(str), chars_(nullptr), length_(0) {
        if (env_ != nullptr && str_ != nullptr) {
            length_ = env_->GetStringLength(str_);
            if (!env_->ExceptionCheck() && length_ > 0) {
                chars_ = env_->GetStringChars(str_, nullptr);
            }
        }
    }
    ~ScopedStringChars() {
        if (env_ != nullptr && str_ != nullptr && chars_ != nullptr) {
            env_->ReleaseStringChars(str_, chars_);
        }
    }
    ScopedStringChars(const ScopedStringChars&) = delete;
    ScopedStringChars& operator=(const ScopedStringChars&) = delete;

    const jchar* data() const noexcept { return chars_; }
    jsize length() const noexcept { return length_; }

private:
    JNIEnv* env_;
    jstring str_;
    const jchar* chars_;
    jsize length_;
};

class ScopedGraphCleaner {
public:
    ScopedGraphCleaner() = default;
    ~ScopedGraphCleaner() {
        ops::autograd::Engine::instance().clear_graph();
    }
    ScopedGraphCleaner(const ScopedGraphCleaner&) = delete;
    ScopedGraphCleaner& operator=(const ScopedGraphCleaner&) = delete;
};

void throw_java(JNIEnv* env, const char* class_name, const std::string& message) {
    if (env == nullptr || env->ExceptionCheck()) {
        return;
    }
    ScopedLocalRef<jclass> clazz(env, env->FindClass(class_name));
    if (clazz) {
        env->ThrowNew(clazz.get(), message.c_str());
    }
}

void throw_illegal_state(JNIEnv* env, const std::string& message) {
    throw_java(env, "java/lang/IllegalStateException", message);
}

void throw_illegal_argument(JNIEnv* env, const std::string& message) {
    throw_java(env, "java/lang/IllegalArgumentException", message);
}

void append_utf8_codepoint(std::string& out, uint32_t cp) {
    if (cp <= 0x7Fu) {
        out.push_back(static_cast<char>(cp));
    } else if (cp <= 0x7FFu) {
        out.push_back(static_cast<char>(0xC0u | (cp >> 6)));
        out.push_back(static_cast<char>(0x80u | (cp & 0x3Fu)));
    } else if (cp <= 0xFFFFu) {
        out.push_back(static_cast<char>(0xE0u | (cp >> 12)));
        out.push_back(static_cast<char>(0x80u | ((cp >> 6) & 0x3Fu)));
        out.push_back(static_cast<char>(0x80u | (cp & 0x3Fu)));
    } else if (cp <= 0x10FFFFu) {
        out.push_back(static_cast<char>(0xF0u | (cp >> 18)));
        out.push_back(static_cast<char>(0x80u | ((cp >> 12) & 0x3Fu)));
        out.push_back(static_cast<char>(0x80u | ((cp >> 6) & 0x3Fu)));
        out.push_back(static_cast<char>(0x80u | (cp & 0x3Fu)));
    } else {
        out.push_back(static_cast<char>(0xEF));
        out.push_back(static_cast<char>(0xBF));
        out.push_back(static_cast<char>(0xBD));
    }
}

std::string utf16_to_utf8(const jchar* chars, jsize length) {
    if (chars == nullptr || length <= 0) {
        return {};
    }
    std::string out;
    out.reserve(static_cast<size_t>(length));
    for (jsize i = 0; i < length; ++i) {
        uint32_t cp = static_cast<uint32_t>(chars[i]);
        if (cp >= 0xD800u && cp <= 0xDBFFu) {
            if (i + 1 < length) {
                const uint32_t low = static_cast<uint32_t>(chars[i + 1]);
                if (low >= 0xDC00u && low <= 0xDFFFu) {
                    cp = 0x10000u + (((cp - 0xD800u) << 10) | (low - 0xDC00u));
                    ++i;
                } else {
                    cp = 0xFFFDu;
                }
            } else {
                cp = 0xFFFDu;
            }
        } else if (cp >= 0xDC00u && cp <= 0xDFFFu) {
            cp = 0xFFFDu;
        }
        append_utf8_codepoint(out, cp);
    }
    return out;
}

jstring utf8_to_jstring(JNIEnv* env, const std::string& utf8) {
    if (env == nullptr) {
        return nullptr;
    }
    std::vector<jchar> utf16;
    utf16.reserve(utf8.size());
    const size_t n = utf8.size();
    size_t i = 0;
    while (i < n) {
        const uint8_t b0 = static_cast<uint8_t>(utf8[i]);
        if (b0 < 0x80u) {
            utf16.push_back(static_cast<jchar>(b0));
            ++i;
            continue;
        }
        if (b0 >= 0xC2u && b0 <= 0xDFu) {
            if (i + 1 < n) {
                const uint8_t b1 = static_cast<uint8_t>(utf8[i + 1]);
                if ((b1 & 0xC0u) == 0x80u) {
                    const uint32_t cp = ((static_cast<uint32_t>(b0 & 0x1Fu)) << 6) |
                                        static_cast<uint32_t>(b1 & 0x3Fu);
                    utf16.push_back(static_cast<jchar>(cp));
                    i += 2;
                    continue;
                }
            }
            utf16.push_back(static_cast<jchar>(0xFFFDu));
            ++i;
            continue;
        }
        if (b0 >= 0xE0u && b0 <= 0xEFu) {
            if (i + 2 < n) {
                const uint8_t b1 = static_cast<uint8_t>(utf8[i + 1]);
                const uint8_t b2 = static_cast<uint8_t>(utf8[i + 2]);
                if ((b1 & 0xC0u) == 0x80u && (b2 & 0xC0u) == 0x80u) {
                    const uint32_t cp = ((static_cast<uint32_t>(b0 & 0x0Fu)) << 12) |
                                        ((static_cast<uint32_t>(b1 & 0x3Fu)) << 6) |
                                        static_cast<uint32_t>(b2 & 0x3Fu);
                    if (cp >= 0x800u && !(cp >= 0xD800u && cp <= 0xDFFFu)) {
                        utf16.push_back(static_cast<jchar>(cp));
                        i += 3;
                        continue;
                    }
                }
            }
            utf16.push_back(static_cast<jchar>(0xFFFDu));
            ++i;
            continue;
        }
        if (b0 >= 0xF0u && b0 <= 0xF4u) {
            if (i + 3 < n) {
                const uint8_t b1 = static_cast<uint8_t>(utf8[i + 1]);
                const uint8_t b2 = static_cast<uint8_t>(utf8[i + 2]);
                const uint8_t b3 = static_cast<uint8_t>(utf8[i + 3]);
                if ((b1 & 0xC0u) == 0x80u && (b2 & 0xC0u) == 0x80u && (b3 & 0xC0u) == 0x80u) {
                    const uint32_t cp = ((static_cast<uint32_t>(b0 & 0x07u)) << 18) |
                                        ((static_cast<uint32_t>(b1 & 0x3Fu)) << 12) |
                                        ((static_cast<uint32_t>(b2 & 0x3Fu)) << 6) |
                                        static_cast<uint32_t>(b3 & 0x3Fu);
                    if (cp >= 0x10000u && cp <= 0x10FFFFu) {
                        const uint32_t u = cp - 0x10000u;
                        utf16.push_back(static_cast<jchar>(0xD800u + (u >> 10)));
                        utf16.push_back(static_cast<jchar>(0xDC00u + (u & 0x3FFu)));
                        i += 4;
                        continue;
                    }
                }
            }
            utf16.push_back(static_cast<jchar>(0xFFFDu));
            ++i;
            continue;
        }
        utf16.push_back(static_cast<jchar>(0xFFFDu));
        ++i;
    }
    if (utf16.size() > static_cast<size_t>(std::numeric_limits<jsize>::max())) {
        throw std::length_error("UTF-16 string exceeds JNI jsize limit");
    }
    const jchar empty_char = 0;
    return env->NewString(utf16.empty() ? &empty_char : utf16.data(),
                          static_cast<jsize>(utf16.size()));
}

std::string to_string(JNIEnv* env, jstring value) {
    if (env == nullptr || value == nullptr) {
        return {};
    }
    ScopedStringChars chars(env, value);
    if (env->ExceptionCheck() || chars.length() <= 0 || chars.data() == nullptr) {
        return {};
    }
    return utf16_to_utf8(chars.data(), chars.length());
}

std::vector<std::string> to_string_vector(JNIEnv* env, jobjectArray values) {
    std::vector<std::string> out;
    if (env == nullptr || values == nullptr) {
        return out;
    }

    const jsize length = env->GetArrayLength(values);
    if (length < 0 || length > kMaxTargetModules) {
        throw std::invalid_argument("targetModules array length is out of bounds");
    }
    out.reserve(static_cast<size_t>(length));
    for (jsize i = 0; i < length; ++i) {
        ScopedLocalRef<jstring> item(
            env,
            static_cast<jstring>(env->GetObjectArrayElement(values, i)));
        if (env->ExceptionCheck()) {
            return {};
        }
        if (item) {
            std::string entry = to_string(env, item.get());
            if (env->ExceptionCheck()) {
                return {};
            }
            if (!entry.empty()) {
                out.push_back(std::move(entry));
            }
        }
    }
    return out;
}

// Caller must hold native_runtime_mutex.
jlong register_session_locked(std::unique_ptr<NativeSession> session) {
    while (g_next_session_id <= 0 || session_registry().find(g_next_session_id) != session_registry().end()) {
        if (g_next_session_id == std::numeric_limits<jlong>::max()) {
            g_next_session_id = 1;
        } else {
            ++g_next_session_id;
        }
    }
    const jlong id = g_next_session_id++;
    if (g_next_session_id <= 0) {
        g_next_session_id = 1;
    }
    session_registry().emplace(id, std::move(session));
    return id;
}

// Caller must hold native_runtime_mutex.
NativeSession* require_session(JNIEnv* env, jlong handle) {
    if (handle <= 0) {
        throw_illegal_state(env, "NosihFineTuner native session is closed");
        return nullptr;
    }
    const auto it = session_registry().find(handle);
    if (it == session_registry().end() || !it->second) {
        throw_illegal_state(env, "NosihFineTuner native session is closed or invalid");
        return nullptr;
    }
    return it->second.get();
}

template <typename Body, typename Result>
Result guarded(JNIEnv* env, Body&& body, Result fallback) {
    if (env == nullptr) {
        return fallback;
    }
    try {
        std::lock_guard<std::mutex> lock(runtime_mutex());
        return body();
    } catch (const std::invalid_argument& e) {
        throw_illegal_argument(env, e.what());
    } catch (const std::exception& e) {
        throw_illegal_state(env, e.what());
    } catch (...) {
        throw_illegal_state(env, "Unknown native NosihFineTuner error");
    }
    return fallback;
}

template <typename Body>
void guarded_void(JNIEnv* env, Body&& body) {
    if (env == nullptr) {
        return;
    }
    try {
        std::lock_guard<std::mutex> lock(runtime_mutex());
        body();
    } catch (const std::invalid_argument& e) {
        throw_illegal_argument(env, e.what());
    } catch (const std::exception& e) {
        throw_illegal_state(env, e.what());
    } catch (...) {
        throw_illegal_state(env, "Unknown native NosihFineTuner error");
    }
}

int64_t validate_batch_and_seq(jint batch_size, jint sequence_length) {
    if (batch_size <= 0 || batch_size > kMaxBatchSize) {
        throw std::invalid_argument("batchSize must be in [1, 1024]");
    }
    if (sequence_length <= 1 || sequence_length > kMaxSequenceLength) {
        throw std::invalid_argument("sequenceLength must be in [2, 32768]");
    }
    const int64_t count = static_cast<int64_t>(batch_size) * static_cast<int64_t>(sequence_length);
    if (count <= 0 || count > std::numeric_limits<jsize>::max()) {
        throw std::invalid_argument("batchSize * sequenceLength exceeds JNI array limit");
    }
    return count;
}

std::vector<jint> copy_int_array(JNIEnv* env, jintArray array, int64_t count, const char* name) {
    if (array == nullptr) {
        throw_illegal_argument(env, std::string(name) + " must not be null");
        return {};
    }
    if (count <= 0 || count > std::numeric_limits<jsize>::max()) {
        throw_illegal_argument(env, std::string(name) + " expected length is out of bounds");
        return {};
    }
    const jsize expected = static_cast<jsize>(count);
    if (env->GetArrayLength(array) != expected) {
        throw_illegal_argument(env, std::string(name) + " has unexpected length");
        return {};
    }
    std::vector<jint> values(static_cast<size_t>(expected));
    env->GetIntArrayRegion(array, 0, expected, values.data());
    if (env->ExceptionCheck()) {
        return {};
    }
    return values;
}

std::vector<jfloat> copy_float_array(JNIEnv* env, jfloatArray array, int64_t count, const char* name) {
    if (array == nullptr) {
        throw_illegal_argument(env, std::string(name) + " must not be null");
        return {};
    }
    if (count <= 0 || count > std::numeric_limits<jsize>::max()) {
        throw_illegal_argument(env, std::string(name) + " expected length is out of bounds");
        return {};
    }
    const jsize expected = static_cast<jsize>(count);
    if (env->GetArrayLength(array) != expected) {
        throw_illegal_argument(env, std::string(name) + " has unexpected length");
        return {};
    }
    std::vector<jfloat> values(static_cast<size_t>(expected));
    env->GetFloatArrayRegion(array, 0, expected, values.data());
    if (env->ExceptionCheck()) {
        return {};
    }
    return values;
}

jdoubleArray make_double_array(JNIEnv* env, const jdouble* values, jsize count) {
    if (count < 0) {
        throw std::runtime_error("Negative output array length");
    }
    jdoubleArray out = env->NewDoubleArray(count);
    if (out == nullptr) {
        return nullptr;
    }
    if (count > 0) {
        env->SetDoubleArrayRegion(out, 0, count, values);
        if (env->ExceptionCheck()) {
            env->DeleteLocalRef(out);
            return nullptr;
        }
    }
    return out;
}

jintArray make_int_array(JNIEnv* env, const std::vector<int>& values) {
    if (values.size() > static_cast<size_t>(std::numeric_limits<jsize>::max())) {
        throw std::runtime_error("Token array length exceeds JNI jsize limit");
    }
    const jsize count = static_cast<jsize>(values.size());
    jintArray out = env->NewIntArray(count);
    if (out == nullptr) {
        return nullptr;
    }
    if (count > 0) {
        std::vector<jint> buf(values.begin(), values.end());
        env->SetIntArrayRegion(out, 0, count, buf.data());
        if (env->ExceptionCheck()) {
            env->DeleteLocalRef(out);
            return nullptr;
        }
    }
    return out;
}

int resolve_fallback_vocab_size(ops::AutoModelForCausalLM* model) {
    if (model != nullptr) {
        if (auto* gemma = model->gemma(); gemma != nullptr && gemma->config().vocab_size > 0) {
            return gemma->config().vocab_size;
        }
        if (auto* gpt2 = model->gpt2(); gpt2 != nullptr && gpt2->config().vocab_size > 0) {
            return gpt2->config().vocab_size;
        }
        if (auto* qwen = model->qwen(); qwen != nullptr && qwen->config().vocab_size > 0) {
            return qwen->config().vocab_size;
        }
    }
    return 256;
}

void fill_deterministic_parameters(ops::AutoModelForCausalLM& model) {
    uint64_t seed = 0x9E3779B97F4A7C15ULL;
    for (const auto& param : model.parameters()) {
        if (!param || param->dtype() != ops::kFloat32) {
            continue;
        }
        float* data = param->data<float>();
        for (int64_t i = 0; i < param->numel(); ++i) {
            seed = seed * 6364136223846793005ULL + 1442695040888963407ULL;
            float unit = static_cast<float>((seed >> 40) & 0xFFFFFF) / static_cast<float>(0x1000000);
            data[i] = (unit - 0.5f) * 0.04f;
        }
    }
}

int sample_next_token(const float* logits,
                      int64_t vocab_size,
                      const std::vector<int32_t>& history,
                      float temperature,
                      float repetition_penalty,
                      std::mt19937& rng) {
    if (logits == nullptr || vocab_size <= 0) {
        throw std::runtime_error("Invalid logits buffer or vocab size");
    }

    std::vector<float> scores(static_cast<size_t>(vocab_size));
    for (int64_t v = 0; v < vocab_size; ++v) {
        const float val = logits[v];
        scores[static_cast<size_t>(v)] = std::isfinite(val) ? val : -1e9f;
    }

    // Apply CTRL-style repetition penalty once per unique token in history.
    if (std::isfinite(repetition_penalty) && repetition_penalty > 1.0f) {
        std::vector<uint8_t> penalized(static_cast<size_t>(vocab_size), 0);
        for (int32_t tok : history) {
            if (tok >= 0 && tok < vocab_size) {
                const size_t idx = static_cast<size_t>(tok);
                if (!penalized[idx]) {
                    penalized[idx] = 1;
                    float& s = scores[idx];
                    const float adjusted = (s > 0.0f) ? (s / repetition_penalty) : (s * repetition_penalty);
                    s = std::isfinite(adjusted) ? adjusted : -1e9f;
                }
            }
        }
    }

    if (!std::isfinite(temperature) || temperature <= 0.05f) {
        int best_id = 0;
        float best_val = -std::numeric_limits<float>::infinity();
        for (int64_t v = 0; v < vocab_size; ++v) {
            if (scores[static_cast<size_t>(v)] > best_val) {
                best_val = scores[static_cast<size_t>(v)];
                best_id = static_cast<int>(v);
            }
        }
        return best_id;
    }

    // Top-k (k <= 32) + Top-p (nucleus p = 0.90) temperature-scaled softmax sampling.
    const int k = static_cast<int>(std::min<int64_t>(kTopKLimit, vocab_size));
    std::vector<int> idx(static_cast<size_t>(vocab_size));
    for (int64_t v = 0; v < vocab_size; ++v) {
        idx[static_cast<size_t>(v)] = static_cast<int>(v);
    }
    std::partial_sort(idx.begin(), idx.begin() + k, idx.end(), [&](int a, int b) {
        return scores[static_cast<size_t>(a)] > scores[static_cast<size_t>(b)];
    });

    const float max_logit = scores[static_cast<size_t>(idx[0])];
    std::vector<float> probs(static_cast<size_t>(k));
    float sum = 0.0f;
    for (int i = 0; i < k; ++i) {
        const float scaled = (scores[static_cast<size_t>(idx[i])] - max_logit) / temperature;
        const float p = std::isfinite(scaled) ? std::exp(std::max(-80.0f, std::min(0.0f, scaled))) : 0.0f;
        probs[static_cast<size_t>(i)] = p;
        sum += p;
    }
    if (!std::isfinite(sum) || sum <= 0.0f) {
        return idx[0];
    }

    // Apply nucleus (top-p) cutoff over the sorted top-k probabilities.
    int nucleus_count = 0;
    float nucleus_sum = 0.0f;
    const float target_mass = sum * kTopPThreshold;
    for (int i = 0; i < k; ++i) {
        nucleus_sum += probs[static_cast<size_t>(i)];
        nucleus_count = i + 1;
        if (nucleus_sum >= target_mass) {
            break;
        }
    }
    if (!std::isfinite(nucleus_sum) || nucleus_sum <= 0.0f) {
        return idx[0];
    }

    std::uniform_real_distribution<float> dist(0.0f, nucleus_sum);
    const float r = dist(rng);
    float acc = 0.0f;
    for (int i = 0; i < nucleus_count; ++i) {
        acc += probs[static_cast<size_t>(i)];
        if (r <= acc) {
            return idx[static_cast<size_t>(i)];
        }
    }
    return idx[0];
}

// ============================================================================
// Native Hardware Probing & ARMv9 / AVX2 SIMD Compute Micro-Benchmark Helpers
// ============================================================================

void append_json_int_array(std::ostringstream& oss, const std::vector<int>& values) {
    oss << '[';
    for (size_t i = 0; i < values.size(); ++i) {
        if (i > 0) {
            oss << ',';
        }
        oss << values[i];
    }
    oss << ']';
}

bool read_sysfs_int64(const std::string& path, int64_t& out_value) {
    std::ifstream in(path);
    if (!in.is_open()) {
        return false;
    }
    int64_t val = 0;
    in >> val;
    if (!in.fail() && val > 0) {
        out_value = val;
        return true;
    }
    return false;
}

std::string read_sysfs_ascii_token(const std::string& path) {
    std::ifstream in(path);
    if (!in.is_open()) {
        return {};
    }
    std::string line;
    std::getline(in, line);
    std::string out;
    out.reserve(std::min<size_t>(line.size(), 64));
    for (char ch : line) {
        if (out.size() >= 64) {
            break;
        }
        const unsigned char uch = static_cast<unsigned char>(ch);
        if (std::isalnum(uch) || ch == '_' || ch == '-' || ch == '.') {
            out.push_back(static_cast<char>(std::toupper(uch)));
        }
    }
    return out;
}

struct CpuTopologySummary {
    int online_cores = 1;
    int configured_cores = 1;
    bool cpufreq_available = false;
    bool heterogeneous = false;
    bool all_big_architecture = false;
    bool tri_cluster = false;
    int cluster_count = 1;
    int64_t max_freq_khz = 0;
    int64_t min_freq_khz = 0;
    std::vector<int> prime_cores;
    std::vector<int> mid_cores;
    std::vector<int> big_cores;
    std::vector<int> little_cores;
    std::string cluster_pattern;
    std::string topology_class;
    std::string soc_hint;
};

// Classifies mobile/desktop CPU clusters safely with zero division-by-zero and
// zero empty-cluster edge cases. Recognizes flagship all-big tri-cluster SoCs
// such as iQOO 16 SM8975 (Snapdragon 8 Elite Extreme Gen 6 Oryon 2+3+3 @ 5.01 GHz).
CpuTopologySummary classify_cpu_topology(
        int raw_online_cores,
        int raw_configured_cores,
        const std::vector<std::pair<int, int64_t>>& raw_core_freqs,
        const std::string& arch,
        const std::string& sysfs_soc_marker) {
    constexpr int64_t kAllBigMinFreqKhz = 2600000;      // >= 2.60 GHz lowest cluster => all-big (no A5xx LITTLE)
    constexpr int64_t kSm8975PrimeFreqKhz = 4750000;    // ~5.01 GHz SM8975 Oryon prime tier
    constexpr int64_t kSm8750PrimeFreqKhz = 4100000;    // ~4.32 GHz SM8750 Oryon prime tier

    CpuTopologySummary out;
    out.online_cores = std::clamp(raw_online_cores, 1, kMaxProbedCpus);
    out.configured_cores = std::clamp(std::max(raw_configured_cores, out.online_cores), 1, kMaxProbedCpus);

    // Filter out invalid CPU IDs and non-positive frequencies, deduplicating CPU IDs.
    std::map<int, int64_t> valid_cpu_freqs;
    for (const auto& entry : raw_core_freqs) {
        const int cpu = entry.first;
        const int64_t freq = entry.second;
        if (cpu >= 0 && cpu < kMaxProbedCpus && freq > 0) {
            valid_cpu_freqs[cpu] = freq;
        }
    }

    out.cpufreq_available = !valid_cpu_freqs.empty();
    if (!out.cpufreq_available) {
        out.cluster_count = 1;
        out.heterogeneous = false;
        out.all_big_architecture = false;
        out.tri_cluster = false;
        out.max_freq_khz = 0;
        out.min_freq_khz = 0;
        out.prime_cores.reserve(static_cast<size_t>(out.online_cores));
        out.big_cores.reserve(static_cast<size_t>(out.online_cores));
        for (int cpu = 0; cpu < out.online_cores; ++cpu) {
            out.prime_cores.push_back(cpu);
            out.big_cores.push_back(cpu);
        }
        out.cluster_pattern = std::to_string(out.online_cores);
        out.topology_class = "homogeneous-unknown-freq";
    } else {
        // Group CPUs by distinct max frequency in strictly descending order.
        std::map<int64_t, std::vector<int>, std::greater<int64_t>> freq_clusters;
        for (const auto& kv : valid_cpu_freqs) {
            freq_clusters[kv.second].push_back(kv.first);
        }

        std::vector<std::pair<int64_t, std::vector<int>>> tiers;
        tiers.reserve(freq_clusters.size());
        std::ostringstream pattern_ss;
        bool first_tier = true;
        for (auto& kv : freq_clusters) {
            std::sort(kv.second.begin(), kv.second.end());
            if (!first_tier) {
                pattern_ss << '+';
            }
            first_tier = false;
            pattern_ss << kv.second.size();
            tiers.emplace_back(kv.first, std::move(kv.second));
        }

        out.cluster_pattern = pattern_ss.str();
        out.cluster_count = static_cast<int>(tiers.size());
        out.max_freq_khz = tiers.front().first;
        out.min_freq_khz = tiers.back().first;
        out.heterogeneous = (out.cluster_count > 1);
        out.tri_cluster = (out.cluster_count == 3);

        // Guard ratio computation explicitly against max_freq_khz <= 0 (impossible here, kept defensive).
        const double min_to_max_ratio = (out.max_freq_khz > 0)
            ? (static_cast<double>(out.min_freq_khz) / static_cast<double>(out.max_freq_khz))
            : 1.0;

        if (!out.heterogeneous) {
            out.prime_cores = tiers[0].second;
            out.big_cores = tiers[0].second;
            out.all_big_architecture = (out.max_freq_khz >= kAllBigMinFreqKhz);
            out.topology_class = "homogeneous";
        } else {
            out.prime_cores = tiers[0].second;
            // All-big mobile architecture: lowest cluster is >= 2.60 GHz (e.g. Oryon/Cortex-A7xx+
            // with zero sub-2.5 GHz efficiency cores), or tight >= 0.72 ratio at >= 2.40 GHz.
            out.all_big_architecture =
                (out.min_freq_khz >= kAllBigMinFreqKhz) ||
                (out.min_freq_khz >= 2400000 && min_to_max_ratio >= 0.72);

            if (out.all_big_architecture) {
                // Every cluster is performance/big class: expose prime tier, mid tier(s),
                // and include all big-class cores in bigCoreIds so no Oryon performance core
                // is misclassified as a slow LITTLE core.
                for (size_t t = 0; t < tiers.size(); ++t) {
                    for (int cpu : tiers[t].second) {
                        out.big_cores.push_back(cpu);
                    }
                    if (t == 1) {
                        out.mid_cores = tiers[t].second;
                    }
                }
                if (out.cluster_count == 3) {
                    out.topology_class = "all-big-tri-cluster";
                } else if (out.cluster_count == 2) {
                    out.topology_class = "all-big-dual-cluster";
                } else {
                    out.topology_class = "all-big-multi-cluster";
                }
            } else {
                // Classic big.LITTLE: top tier = prime, intermediate tiers = mid/big, lowest tier = little.
                for (size_t t = 0; t + 1 < tiers.size(); ++t) {
                    for (int cpu : tiers[t].second) {
                        out.big_cores.push_back(cpu);
                    }
                    if (t > 0) {
                        for (int cpu : tiers[t].second) {
                            out.mid_cores.push_back(cpu);
                        }
                    }
                }
                out.little_cores = tiers.back().second;
                if (out.cluster_count == 3) {
                    out.topology_class = "tri-cluster-big-little";
                } else if (out.cluster_count == 2) {
                    out.topology_class = "dual-cluster-big-little";
                } else {
                    out.topology_class = "multi-cluster-big-little";
                }
            }
            std::sort(out.big_cores.begin(), out.big_cores.end());
            std::sort(out.mid_cores.begin(), out.mid_cores.end());
        }
    }

    // Defensive postcondition: prime_cores and big_cores are never empty.
    if (out.prime_cores.empty()) {
        out.prime_cores.push_back(0);
    }
    if (out.big_cores.empty()) {
        out.big_cores = out.prime_cores;
    }

    // Resolve SoC hint with explicit iQOO 16 (SM8975 Oryon 2+3+3 @ 5.01 GHz) awareness.
    const bool sysfs_is_sm8975 = (sysfs_soc_marker.find("SM8975") != std::string::npos);
    const bool sysfs_is_sm8750 = (sysfs_soc_marker.find("SM8750") != std::string::npos);
    if (sysfs_is_sm8975 ||
        (arch == "aarch64" && out.all_big_architecture && out.tri_cluster &&
         out.cluster_pattern == "2+3+3" && out.max_freq_khz >= kSm8975PrimeFreqKhz)) {
        out.soc_hint = "SM8975_IQOO16_ORYON_2P3P3";
    } else if (sysfs_is_sm8750 ||
               (arch == "aarch64" && out.all_big_architecture && out.cluster_count == 2 &&
                out.cluster_pattern == "2+6" && out.max_freq_khz >= kSm8750PrimeFreqKhz)) {
        out.soc_hint = "SM8750_ORYON_2P6";
    } else if (arch == "aarch64") {
        out.soc_hint = out.all_big_architecture ? "ARM64_ALL_BIG" : "ARM64_GENERIC";
    } else {
        out.soc_hint = "HOST_" + arch;
    }
    return out;
}

struct BlockQ8_0 {
    float scale = 0.0f;
    int8_t qs[kQ8BlockSize]{};
};

static_assert(sizeof(BlockQ8_0) == 36, "BlockQ8_0 must be 4-byte scale + 32 int8 weights");

void quantize_row_q8_0(const float* src, int cols, BlockQ8_0* dst, int num_blocks) {
    for (int b = 0; b < num_blocks; ++b) {
        const int base = b * kQ8BlockSize;
        float max_abs = 0.0f;
        for (int j = 0; j < kQ8BlockSize; ++j) {
            const int idx = base + j;
            const float v = (idx < cols) ? src[idx] : 0.0f;
            const float a = std::fabs(v);
            if (a > max_abs) {
                max_abs = a;
            }
        }
        const float scale = (max_abs > 0.0f) ? (max_abs / 127.0f) : 0.0f;
        const float inv_scale = (scale > 0.0f) ? (1.0f / scale) : 0.0f;
        dst[b].scale = scale;
        for (int j = 0; j < kQ8BlockSize; ++j) {
            const int idx = base + j;
            const float v = (idx < cols) ? src[idx] : 0.0f;
            int q = static_cast<int>(std::lrintf(v * inv_scale));
            if (q > 127) q = 127;
            if (q < -127) q = -127;
            dst[b].qs[j] = static_cast<int8_t>(q);
        }
    }
}

[[maybe_unused]] float dot_fp32_portable(const float* a, const float* b, int n) {
    float acc0 = 0.0f;
    float acc1 = 0.0f;
    float acc2 = 0.0f;
    float acc3 = 0.0f;
    int i = 0;
    for (; i + 3 < n; i += 4) {
        acc0 += a[i] * b[i];
        acc1 += a[i + 1] * b[i + 1];
        acc2 += a[i + 2] * b[i + 2];
        acc3 += a[i + 3] * b[i + 3];
    }
    float total = (acc0 + acc1) + (acc2 + acc3);
    for (; i < n; ++i) {
        total += a[i] * b[i];
    }
    return total;
}

[[maybe_unused]] float dot_q8_0_portable(const BlockQ8_0* w_row, const BlockQ8_0* x_blocks, int num_blocks) {
    float total = 0.0f;
    for (int b = 0; b < num_blocks; ++b) {
        const int8_t* wq = w_row[b].qs;
        const int8_t* xq = x_blocks[b].qs;
        int32_t s0 = 0;
        int32_t s1 = 0;
        int32_t s2 = 0;
        int32_t s3 = 0;
        for (int j = 0; j < kQ8BlockSize; j += 4) {
            s0 += static_cast<int32_t>(wq[j]) * static_cast<int32_t>(xq[j]);
            s1 += static_cast<int32_t>(wq[j + 1]) * static_cast<int32_t>(xq[j + 1]);
            s2 += static_cast<int32_t>(wq[j + 2]) * static_cast<int32_t>(xq[j + 2]);
            s3 += static_cast<int32_t>(wq[j + 3]) * static_cast<int32_t>(xq[j + 3]);
        }
        const int32_t block_sum = (s0 + s1) + (s2 + s3);
        total += static_cast<float>(block_sum) * (w_row[b].scale * x_blocks[b].scale);
    }
    return total;
}

#if defined(__aarch64__)
float dot_fp32_neon(const float* a, const float* b, int n) {
    float32x4_t acc0 = vdupq_n_f32(0.0f);
    float32x4_t acc1 = vdupq_n_f32(0.0f);
    float32x4_t acc2 = vdupq_n_f32(0.0f);
    float32x4_t acc3 = vdupq_n_f32(0.0f);
    int i = 0;
    for (; i + 15 < n; i += 16) {
        acc0 = vfmaq_f32(acc0, vld1q_f32(a + i), vld1q_f32(b + i));
        acc1 = vfmaq_f32(acc1, vld1q_f32(a + i + 4), vld1q_f32(b + i + 4));
        acc2 = vfmaq_f32(acc2, vld1q_f32(a + i + 8), vld1q_f32(b + i + 8));
        acc3 = vfmaq_f32(acc3, vld1q_f32(a + i + 12), vld1q_f32(b + i + 12));
    }
    float32x4_t sum = vaddq_f32(vaddq_f32(acc0, acc1), vaddq_f32(acc2, acc3));
    for (; i + 3 < n; i += 4) {
        sum = vfmaq_f32(sum, vld1q_f32(a + i), vld1q_f32(b + i));
    }
    float total = vaddvq_f32(sum);
    for (; i < n; ++i) {
        total += a[i] * b[i];
    }
    return total;
}

inline bool arm64_runtime_has_dotprod() {
    static const bool supported = []() -> bool {
#if defined(__ARM_FEATURE_DOTPROD)
        return true;
#elif defined(__linux__) || defined(__ANDROID__)
        return (getauxval(AT_HWCAP) & HWCAP_ASIMDDP) != 0;
#else
        return false;
#endif
    }();
    return supported;
}

#if defined(__GNUC__) || defined(__clang__)
inline __attribute__((target("dotprod"), always_inline))
int32_t dot_q8_0_block_dotprod(const int8_t* wq, const int8_t* xq) {
    const int8x16_t w0 = vld1q_s8(wq);
    const int8x16_t w1 = vld1q_s8(wq + 16);
    const int8x16_t x0 = vld1q_s8(xq);
    const int8x16_t x1 = vld1q_s8(xq + 16);
    const int32x4_t acc0 = vdotq_s32(vdupq_n_s32(0), w0, x0);
    const int32x4_t acc1 = vdotq_s32(vdupq_n_s32(0), w1, x1);
    return vaddvq_s32(vaddq_s32(acc0, acc1));
}

__attribute__((target("dotprod")))
float dot_q8_0_neon_dotprod(const BlockQ8_0* w_row, const BlockQ8_0* x_blocks, int num_blocks) {
    float total0 = 0.0f;
    float total1 = 0.0f;
    int b = 0;
    for (; b + 1 < num_blocks; b += 2) {
        const int32_t sum0 = dot_q8_0_block_dotprod(w_row[b].qs, x_blocks[b].qs);
        const int32_t sum1 = dot_q8_0_block_dotprod(w_row[b + 1].qs, x_blocks[b + 1].qs);
        total0 += static_cast<float>(sum0) * (w_row[b].scale * x_blocks[b].scale);
        total1 += static_cast<float>(sum1) * (w_row[b + 1].scale * x_blocks[b + 1].scale);
    }
    float total = total0 + total1;
    for (; b < num_blocks; ++b) {
        const int32_t block_sum = dot_q8_0_block_dotprod(w_row[b].qs, x_blocks[b].qs);
        total += static_cast<float>(block_sum) * (w_row[b].scale * x_blocks[b].scale);
    }
    return total;
}
#endif

float dot_q8_0_neon_baseline(const BlockQ8_0* w_row, const BlockQ8_0* x_blocks, int num_blocks) {
    auto block_dot = [](const int8_t* wq, const int8_t* xq) -> int32_t {
        const int8x16_t w0 = vld1q_s8(wq);
        const int8x16_t w1 = vld1q_s8(wq + 16);
        const int8x16_t x0 = vld1q_s8(xq);
        const int8x16_t x1 = vld1q_s8(xq + 16);
        // Widen each 8-lane product to int32 before adding so even (-128)*(-128) never overflows int16.
        const int32x4_t s0 = vpaddlq_s16(vmull_s8(vget_low_s8(w0), vget_low_s8(x0)));
        const int32x4_t s1 = vpaddlq_s16(vmull_s8(vget_high_s8(w0), vget_high_s8(x0)));
        const int32x4_t s2 = vpaddlq_s16(vmull_s8(vget_low_s8(w1), vget_low_s8(x1)));
        const int32x4_t s3 = vpaddlq_s16(vmull_s8(vget_high_s8(w1), vget_high_s8(x1)));
        return vaddvq_s32(vaddq_s32(vaddq_s32(s0, s1), vaddq_s32(s2, s3)));
    };
    float total0 = 0.0f;
    float total1 = 0.0f;
    int b = 0;
    for (; b + 1 < num_blocks; b += 2) {
        const int32_t sum0 = block_dot(w_row[b].qs, x_blocks[b].qs);
        const int32_t sum1 = block_dot(w_row[b + 1].qs, x_blocks[b + 1].qs);
        total0 += static_cast<float>(sum0) * (w_row[b].scale * x_blocks[b].scale);
        total1 += static_cast<float>(sum1) * (w_row[b + 1].scale * x_blocks[b + 1].scale);
    }
    float total = total0 + total1;
    for (; b < num_blocks; ++b) {
        const int32_t block_sum = block_dot(w_row[b].qs, x_blocks[b].qs);
        total += static_cast<float>(block_sum) * (w_row[b].scale * x_blocks[b].scale);
    }
    return total;
}

float dot_q8_0_neon(const BlockQ8_0* w_row, const BlockQ8_0* x_blocks, int num_blocks) {
#if defined(__GNUC__) || defined(__clang__)
    if (arm64_runtime_has_dotprod()) {
        return dot_q8_0_neon_dotprod(w_row, x_blocks, num_blocks);
    }
#endif
    return dot_q8_0_neon_baseline(w_row, x_blocks, num_blocks);
}
#endif

#if (defined(__x86_64__) || defined(_M_X64)) && (defined(__GNUC__) || defined(__clang__))
__attribute__((target("avx2,fma")))
float dot_fp32_avx2(const float* a, const float* b, int n) {
    __m256 acc0 = _mm256_setzero_ps();
    __m256 acc1 = _mm256_setzero_ps();
    int i = 0;
    for (; i + 15 < n; i += 16) {
        acc0 = _mm256_fmadd_ps(_mm256_loadu_ps(a + i), _mm256_loadu_ps(b + i), acc0);
        acc1 = _mm256_fmadd_ps(_mm256_loadu_ps(a + i + 8), _mm256_loadu_ps(b + i + 8), acc1);
    }
    __m256 sum = _mm256_add_ps(acc0, acc1);
    for (; i + 7 < n; i += 8) {
        sum = _mm256_fmadd_ps(_mm256_loadu_ps(a + i), _mm256_loadu_ps(b + i), sum);
    }
    const __m128 lo = _mm256_castps256_ps128(sum);
    const __m128 hi = _mm256_extractf128_ps(sum, 1);
    __m128 sum128 = _mm_add_ps(lo, hi);
    sum128 = _mm_add_ps(sum128, _mm_movehl_ps(sum128, sum128));
    sum128 = _mm_add_ss(sum128, _mm_shuffle_ps(sum128, sum128, 1));
    float total = _mm_cvtss_f32(sum128);
    for (; i < n; ++i) {
        total += a[i] * b[i];
    }
    return total;
}

__attribute__((target("avx2,fma")))
float dot_q8_0_avx2(const BlockQ8_0* w_row, const BlockQ8_0* x_blocks, int num_blocks) {
    const __m256i ones = _mm256_set1_epi16(1);
    float total = 0.0f;
    for (int b = 0; b < num_blocks; ++b) {
        const __m256i vw = _mm256_loadu_si256(reinterpret_cast<const __m256i*>(w_row[b].qs));
        const __m256i vx = _mm256_loadu_si256(reinterpret_cast<const __m256i*>(x_blocks[b].qs));
        // Symmetric Q8_0 values are in [-127, 127], so abs(vw) fits unsigned [0, 127] without overflow.
        const __m256i aw = _mm256_sign_epi8(vw, vw);
        const __m256i sx = _mm256_sign_epi8(vx, vw);
        const __m256i prod16 = _mm256_maddubs_epi16(aw, sx);
        const __m256i prod32 = _mm256_madd_epi16(prod16, ones);
        const __m128i lo = _mm256_castsi256_si128(prod32);
        const __m128i hi = _mm256_extracti128_si256(prod32, 1);
        __m128i sum128 = _mm_add_epi32(lo, hi);
        sum128 = _mm_add_epi32(sum128, _mm_srli_si128(sum128, 8));
        sum128 = _mm_add_epi32(sum128, _mm_srli_si128(sum128, 4));
        const int32_t block_sum = _mm_cvtsi128_si32(sum128);
        total += static_cast<float>(block_sum) * (w_row[b].scale * x_blocks[b].scale);
    }
    return total;
}

bool host_supports_avx2_fma() {
    __builtin_cpu_init();
    return (__builtin_cpu_supports("avx2") != 0) && (__builtin_cpu_supports("fma") != 0);
}
#endif

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeBuildInfo(JNIEnv* env, jclass) {
    if (env == nullptr) {
        return nullptr;
    }
    return utf8_to_jstring(
        env,
        "NosihFineTuner Android SDK JNI (C++17): AutoModel + AutoTrainer + PowerMonitor + NativeGenerate + NSL1 Reload + iQOO16-SM8975-Oryon + ARMv9-SIMD + CoreAffinity");
}

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeSelfTest(
        JNIEnv* env,
        jclass,
        jstring working_dir) {
    return guarded(env, [&]() -> jdoubleArray {
        if (working_dir == nullptr) {
            throw std::invalid_argument("workingDir must not be null");
        }
        const std::string working_dir_string = to_string(env, working_dir);
        if (env->ExceptionCheck()) {
            return nullptr;
        }
        if (working_dir_string.empty()) {
            throw std::invalid_argument("workingDir must not be empty");
        }

        ScopedGraphCleaner graph_cleaner;
        ops::autograd::GradModeGuard grad_on(true);

        namespace fs = std::filesystem;
        const fs::path root = fs::path(working_dir_string) / "mft_sdk_native_self_test";
        fs::create_directories(root);
        {
            std::ofstream config(root / "config.json");
            if (!config.is_open()) {
                throw std::runtime_error("Failed to create self-test config.json");
            }
            config << R"({"model_type":"gpt2","vocab_size":16,"n_positions":8,"n_embd":8,"n_layer":1,"n_head":2})";
            config.flush();
            if (!config.good()) {
                throw std::runtime_error("Failed to write self-test config.json");
            }
        }

        const auto t0 = std::chrono::steady_clock::now();

        ops::AutoModelLoadOptions options;
        options.load_weights = false;
        options.verbose = false;

        auto model = ops::AutoModelForCausalLM::from_pretrained(root.string(), options);
        if (!model) {
            throw std::runtime_error("AutoModelForCausalLM::from_pretrained returned null in selfTest");
        }
        fill_deterministic_parameters(*model);

        ops::AutoLoraConfig lora;
        lora.rank = 2;
        lora.alpha = 4.0f;
        lora.dropout = 0.0f;
        lora.seed = 7;
        model->init_lora(lora);

        int32_t ids[] = {1, 2, 3};
        float mask[] = {1.0f, 1.0f, 1.0f};
        int32_t labels[] = {-100, 2, 3};
        auto input_ids = std::make_shared<ops::Tensor>(
            std::vector<int64_t>{1, 3}, ids, ops::kInt32, ops::kCPU);
        auto attention_mask = std::make_shared<ops::Tensor>(
            std::vector<int64_t>{1, 3}, mask, ops::kFloat32, ops::kCPU);
        auto label_tensor = std::make_shared<ops::Tensor>(
            std::vector<int64_t>{1, 3}, labels, ops::kInt32, ops::kCPU);

        ops::AutoTrainerConfig trainer_cfg;
        trainer_cfg.learning_rate = 1e-3f;
        ops::AutoTrainer trainer(*model, trainer_cfg);
        const ops::AutoTrainStepResult step =
            trainer.train_step(input_ids, attention_mask, label_tensor);

        const auto t1 = std::chrono::steady_clock::now();
        const double elapsed_ms =
            std::chrono::duration<double, std::milli>(t1 - t0).count();

        jdouble values[3] = {
            static_cast<jdouble>(step.loss),
            static_cast<jdouble>(step.trainable_tensor_count),
            static_cast<jdouble>(elapsed_ms)
        };
        return make_double_array(env, values, 3);
    }, static_cast<jdoubleArray>(nullptr));
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeCreate(
        JNIEnv* env,
        jclass,
        jstring model_dir,
        jboolean load_weights) {
    return guarded(env, [&]() -> jlong {
        if (model_dir == nullptr) {
            throw std::invalid_argument("modelDir must not be null");
        }
        const std::string model_dir_string = to_string(env, model_dir);
        if (env->ExceptionCheck()) {
            return 0;
        }
        if (model_dir_string.empty()) {
            throw std::invalid_argument("modelDir must not be empty");
        }

        ops::AutoModelLoadOptions options;
        options.load_weights = (load_weights == JNI_TRUE);
        options.verbose = false;

        auto session = std::make_unique<NativeSession>();
        session->model = ops::AutoModelForCausalLM::from_pretrained(model_dir_string, options);
        if (!session->model) {
            throw std::runtime_error("AutoModelForCausalLM::from_pretrained returned null");
        }
        if (!options.load_weights) {
            fill_deterministic_parameters(*session->model);
        }
        return register_session_locked(std::move(session));
    }, static_cast<jlong>(0));
}

extern "C" JNIEXPORT void JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeInitLora(
        JNIEnv* env,
        jclass,
        jlong handle,
        jint rank,
        jfloat alpha,
        jfloat dropout,
        jlong seed,
        jobjectArray target_modules) {
    guarded_void(env, [&]() {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return;
        if (!session->model) throw std::runtime_error("Model is not initialized");
        if (rank <= 0 || rank > kMaxLoraRank) {
            throw std::invalid_argument("rank must be in [1, 1024]");
        }
        if (!std::isfinite(alpha) || alpha <= 0.0f) {
            throw std::invalid_argument("alpha must be finite and positive");
        }
        if (!std::isfinite(dropout) || dropout < 0.0f || dropout >= 1.0f) {
            throw std::invalid_argument("dropout must be finite and in [0, 1)");
        }

        ops::AutoLoraConfig config;
        config.rank = rank;
        config.alpha = alpha;
        config.dropout = dropout;
        config.seed = static_cast<uint64_t>(seed);
        config.target_modules = to_string_vector(env, target_modules);
        if (env->ExceptionCheck()) return;
        session->model->init_lora(config);
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeCreateTrainer(
        JNIEnv* env,
        jclass,
        jlong handle,
        jfloat learning_rate,
        jfloat weight_decay,
        jfloat max_grad_norm,
        jint ignore_index) {
    guarded_void(env, [&]() {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return;
        if (!session->model) throw std::runtime_error("Model is not initialized");
        if (!std::isfinite(learning_rate) || learning_rate <= 0.0f) {
            throw std::invalid_argument("learningRate must be finite and positive");
        }
        if (!std::isfinite(weight_decay) || weight_decay < 0.0f) {
            throw std::invalid_argument("weightDecay must be finite and non-negative");
        }
        if (!std::isfinite(max_grad_norm) || max_grad_norm <= 0.0f) {
            throw std::invalid_argument("maxGradNorm must be finite and positive");
        }

        ops::AutoTrainerConfig config;
        config.learning_rate = learning_rate;
        config.weight_decay = weight_decay;
        config.max_grad_norm = max_grad_norm;
        config.ignore_index = ignore_index;
        session->trainer_config = config;
        session->has_trainer_config = true;
        session->trainer = std::make_unique<ops::AutoTrainer>(*session->model, config);
    });
}

extern "C" JNIEXPORT void JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeConfigurePowerMonitor(
        JNIEnv* env,
        jclass,
        jlong handle,
        jint check_interval_steps,
        jfloat battery_threshold,
        jfloat temp_threshold,
        jfloat freq_high,
        jfloat freq_low) {
    guarded_void(env, [&]() {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return;
        if (check_interval_steps < 0) {
            throw std::invalid_argument("checkIntervalSteps must be non-negative");
        }
        if (!std::isfinite(battery_threshold) || battery_threshold < 0.0f || battery_threshold > 100.0f) {
            throw std::invalid_argument("batteryThreshold must be finite and in [0, 100]");
        }
        if (!std::isfinite(temp_threshold) || temp_threshold < kMinTempThresholdC || temp_threshold > kMaxTempThresholdC) {
            throw std::invalid_argument("tempThreshold must be finite and in [-20, 120] Celsius");
        }
        if (!std::isfinite(freq_high) || freq_high <= 0.0f || !std::isfinite(freq_low) || freq_low <= 0.0f) {
            throw std::invalid_argument("freqHigh and freqLow must be finite and positive");
        }
        if (freq_low > freq_high) {
            throw std::invalid_argument("freqLow must not exceed freqHigh");
        }

        ops::energy::PowerConfig cfg;
        cfg.check_interval_steps = check_interval_steps;
        cfg.battery_threshold = battery_threshold;
        cfg.temp_threshold = temp_threshold;
        cfg.freq_b_high = freq_high;
        cfg.freq_b_low = freq_low;
        cfg.freq_t_high = freq_high;
        cfg.freq_t_low = freq_low;
        cfg.enable_battery = true;
        cfg.enable_temp = true;
        session->power_monitor = std::make_unique<ops::energy::PowerMonitor>(cfg);
    });
}

extern "C" JNIEXPORT jint JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeSuggestThrottleSleepMs(
        JNIEnv* env,
        jclass,
        jlong handle,
        jlong global_step,
        jdouble compute_time_ms,
        jfloat battery_percent,
        jfloat cpu_temp_c) {
    return guarded(env, [&]() -> jint {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return 0;
        if (global_step < 0) {
            throw std::invalid_argument("globalStep must be non-negative");
        }
        if (!std::isfinite(compute_time_ms) || compute_time_ms < 0.0) {
            throw std::invalid_argument("computeTimeMs must be finite and non-negative");
        }
        if (!std::isnan(battery_percent) &&
            (!std::isfinite(battery_percent) || battery_percent < 0.0f || battery_percent > 100.0f)) {
            throw std::invalid_argument("batteryPercent must be NaN or in [0, 100]");
        }
        if (!std::isnan(cpu_temp_c) &&
            (!std::isfinite(cpu_temp_c) || cpu_temp_c < kMinSensorTempC || cpu_temp_c > kMaxSensorTempC)) {
            throw std::invalid_argument("cpuTempC must be NaN or in [-40, 150] Celsius");
        }
        if (!session->power_monitor) return 0;

        session->power_monitor->set_manual_readings(battery_percent, cpu_temp_c);
        return static_cast<jint>(session->power_monitor->suggest_sleep_ms(
            static_cast<int64_t>(global_step),
            static_cast<double>(compute_time_ms)));
    }, static_cast<jint>(0));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeExportTrainableCheckpoint(
        JNIEnv* env,
        jclass,
        jlong handle,
        jstring output_path) {
    return guarded(env, [&]() -> jint {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return 0;
        if (!session->model) throw std::runtime_error("Model is not initialized");
        if (output_path == nullptr) throw std::invalid_argument("outputPath must not be null");
        const std::string path_str = to_string(env, output_path);
        if (env->ExceptionCheck()) return 0;
        if (path_str.empty()) throw std::invalid_argument("outputPath must not be empty");

        const auto params = session->model->trainable_parameters();
        if (params.size() > static_cast<size_t>(std::numeric_limits<jint>::max())) {
            throw std::runtime_error("Trainable parameter count exceeds JNI jint limit");
        }
        for (const auto& t : params) {
            if (!t) {
                throw std::runtime_error("Encountered null trainable parameter tensor");
            }
            if (t->dtype() != ops::kFloat32) {
                throw std::runtime_error("NSL1 export requires float32 trainable tensors");
            }
            if (t->numel() < 0) {
                throw std::runtime_error("Invalid negative tensor element count");
            }
            const float* raw = t->data<float>();
            for (int64_t i = 0; i < t->numel(); ++i) {
                if (!std::isfinite(raw[i])) {
                    throw std::runtime_error("NSL1 export rejected non-finite trainable weight");
                }
            }
        }

        namespace fs = std::filesystem;
        const fs::path final_path(path_str);
        const fs::path tmp_path(path_str + ".tmp");
        const uint32_t count = static_cast<uint32_t>(params.size());
        try {
            std::ofstream out(tmp_path, std::ios::binary | std::ios::trunc);
            if (!out.is_open()) throw std::runtime_error("Failed to open LoRA checkpoint file for writing");

            const char magic[4] = {'N', 'S', 'L', '1'};
            out.write(magic, 4);
            out.write(reinterpret_cast<const char*>(&count), sizeof(count));

            for (const auto& t : params) {
                const auto& shape = t->shape();
                const uint32_t ndim = static_cast<uint32_t>(shape.size());
                out.write(reinterpret_cast<const char*>(&ndim), sizeof(ndim));
                for (int64_t d : shape) {
                    out.write(reinterpret_cast<const char*>(&d), sizeof(d));
                }
                const int64_t n = t->numel();
                out.write(reinterpret_cast<const char*>(&n), sizeof(n));
                if (n > 0) {
                    const uint64_t byte_count = static_cast<uint64_t>(n) * sizeof(float);
                    if (byte_count > static_cast<uint64_t>(std::numeric_limits<std::streamsize>::max())) {
                        throw std::runtime_error("NSL1 tensor byte size exceeds stream limit");
                    }
                    out.write(reinterpret_cast<const char*>(t->data<float>()),
                              static_cast<std::streamsize>(byte_count));
                }
            }
            out.flush();
            if (!out.good()) throw std::runtime_error("I/O error writing LoRA checkpoint");
            out.close();
            if (out.fail()) throw std::runtime_error("I/O error closing LoRA checkpoint");
            fs::rename(tmp_path, final_path);
        } catch (...) {
            std::error_code ec;
            fs::remove(tmp_path, ec);
            throw;
        }
        return static_cast<jint>(count);
    }, static_cast<jint>(0));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeLoadTrainableCheckpoint(
        JNIEnv* env,
        jclass,
        jlong handle,
        jstring input_path) {
    return guarded(env, [&]() -> jint {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return 0;
        if (!session->model) throw std::runtime_error("Model is not initialized");
        if (input_path == nullptr) throw std::invalid_argument("inputPath must not be null");
        const std::string path_str = to_string(env, input_path);
        if (env->ExceptionCheck()) return 0;
        if (path_str.empty()) throw std::invalid_argument("inputPath must not be empty");

        const auto params = session->model->trainable_parameters();
        if (params.empty()) throw std::runtime_error("LoRA adapters must be initialized before loading checkpoint");

        std::ifstream in(path_str, std::ios::binary);
        if (!in.is_open()) throw std::runtime_error("Failed to open NSL1 checkpoint file");

        char magic[4] = {0, 0, 0, 0};
        in.read(magic, 4);
        if (!in.good() || std::memcmp(magic, "NSL1", 4) != 0) {
            throw std::runtime_error("Invalid NSL1 magic header");
        }

        uint32_t count = 0;
        in.read(reinterpret_cast<char*>(&count), sizeof(count));
        if (!in.good()) {
            throw std::runtime_error("NSL1 checkpoint header truncated");
        }
        if (count != static_cast<uint32_t>(params.size())) {
            throw std::runtime_error("NSL1 tensor count does not match initialized LoRA architecture");
        }

        // Read into temporary staging buffers first so partial failure never corrupts live weights.
        std::vector<std::vector<float>> staged(count);
        for (uint32_t i = 0; i < count; ++i) {
            const auto& target = params[i];
            if (!target || target->dtype() != ops::kFloat32) {
                throw std::runtime_error("NSL1 target tensor is null or not float32");
            }
            uint32_t ndim = 0;
            in.read(reinterpret_cast<char*>(&ndim), sizeof(ndim));
            if (!in.good()) throw std::runtime_error("NSL1 checkpoint truncated reading ndim");
            if (ndim != static_cast<uint32_t>(target->shape().size())) {
                throw std::runtime_error("NSL1 tensor rank mismatch");
            }
            for (uint32_t d = 0; d < ndim; ++d) {
                int64_t dim = 0;
                in.read(reinterpret_cast<char*>(&dim), sizeof(dim));
                if (!in.good()) throw std::runtime_error("NSL1 checkpoint truncated reading shape");
                if (dim != target->shape()[d]) {
                    throw std::runtime_error("NSL1 tensor shape mismatch");
                }
            }
            int64_t n = 0;
            in.read(reinterpret_cast<char*>(&n), sizeof(n));
            if (!in.good()) throw std::runtime_error("NSL1 checkpoint truncated reading numel");
            if (n < 0 || n != target->numel()) {
                throw std::runtime_error("NSL1 tensor element count mismatch");
            }
            staged[i].resize(static_cast<size_t>(n));
            if (n > 0) {
                const uint64_t byte_count = static_cast<uint64_t>(n) * sizeof(float);
                if (byte_count > static_cast<uint64_t>(std::numeric_limits<std::streamsize>::max())) {
                    throw std::runtime_error("NSL1 tensor byte size exceeds stream limit");
                }
                in.read(reinterpret_cast<char*>(staged[i].data()),
                        static_cast<std::streamsize>(byte_count));
                if (!in.good()) throw std::runtime_error("NSL1 checkpoint truncated reading tensor data");
                for (float v : staged[i]) {
                    if (!std::isfinite(v)) throw std::runtime_error("NSL1 checkpoint contains non-finite float");
                }
            }
        }
        if (!in.good()) throw std::runtime_error("NSL1 checkpoint truncated or unreadable");
        if (in.peek() != std::ifstream::traits_type::eof()) {
            throw std::runtime_error("NSL1 checkpoint contains unexpected trailing bytes");
        }

        for (uint32_t i = 0; i < count; ++i) {
            const auto& target = params[i];
            if (!staged[i].empty()) {
                std::memcpy(target->data<float>(), staged[i].data(), staged[i].size() * sizeof(float));
            }
            target->zero_grad();
        }
        if (session->trainer) {
            if (session->has_trainer_config) {
                session->trainer = std::make_unique<ops::AutoTrainer>(*session->model, session->trainer_config);
            } else {
                session->trainer.reset();
            }
        }
        return static_cast<jint>(count);
    }, static_cast<jint>(0));
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeEvaluateLoss(
        JNIEnv* env,
        jclass,
        jlong handle,
        jintArray input_ids,
        jfloatArray attention_mask,
        jintArray labels,
        jint batch_size,
        jint sequence_length,
        jint ignore_index) {
    return guarded(env, [&]() -> jfloat {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return 0.0f;
        if (!session->model) throw std::runtime_error("Model is not initialized");

        const int64_t count = validate_batch_and_seq(batch_size, sequence_length);
        auto ids = copy_int_array(env, input_ids, count, "inputIds");
        if (env->ExceptionCheck()) return 0.0f;
        auto mask = copy_float_array(env, attention_mask, count, "attentionMask");
        if (env->ExceptionCheck()) return 0.0f;
        auto y = copy_int_array(env, labels, count, "labels");
        if (env->ExceptionCheck()) return 0.0f;

        const std::vector<int64_t> shape{
            static_cast<int64_t>(batch_size),
            static_cast<int64_t>(sequence_length)
        };
        auto input_tensor = std::make_shared<ops::Tensor>(shape, ids.data(), ops::kInt32, ops::kCPU);
        auto mask_tensor = std::make_shared<ops::Tensor>(shape, mask.data(), ops::kFloat32, ops::kCPU);
        auto label_tensor = std::make_shared<ops::Tensor>(shape, y.data(), ops::kInt32, ops::kCPU);

        ScopedGraphCleaner graph_cleaner;
        ops::autograd::GradModeGuard no_grad(false);

        auto logits = session->model->forward(input_tensor, mask_tensor);
        auto loss = ops::lm_cross_entropy(logits, label_tensor, ignore_index, "mean");
        if (!loss || loss->dtype() != ops::kFloat32 || loss->numel() <= 0) {
            throw std::runtime_error("Unexpected loss tensor from lm_cross_entropy");
        }
        return static_cast<jfloat>(loss->data<float>()[0]);
    }, static_cast<jfloat>(0.0f));
}

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeGenerateTokens(
        JNIEnv* env,
        jclass,
        jlong handle,
        jintArray prompt_ids,
        jint max_new_tokens,
        jint eos_token_id,
        jfloat temperature,
        jfloat repetition_penalty) {
    return guarded(env, [&]() -> jdoubleArray {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return nullptr;
        if (!session->model) throw std::runtime_error("Model is not initialized");
        if (prompt_ids == nullptr) throw std::invalid_argument("promptIds must not be null");
        const jsize prompt_len = env->GetArrayLength(prompt_ids);
        if (prompt_len <= 0 || prompt_len > kMaxSequenceLength) {
            throw std::invalid_argument("promptIds length must be in [1, 32768]");
        }
        if (max_new_tokens <= 0 || max_new_tokens > kMaxNewTokens) {
            throw std::invalid_argument("maxNewTokens must be in [1, 4096]");
        }
        if (!std::isfinite(temperature) || temperature < 0.0f) {
            throw std::invalid_argument("temperature must be finite and non-negative");
        }
        if (!std::isfinite(repetition_penalty) || repetition_penalty <= 0.0f) {
            throw std::invalid_argument("repetitionPenalty must be finite and positive");
        }

        std::vector<int32_t> seq(static_cast<size_t>(prompt_len));
        env->GetIntArrayRegion(prompt_ids, 0, prompt_len, seq.data());
        if (env->ExceptionCheck()) return nullptr;

        std::vector<int32_t> generated;
        generated.reserve(static_cast<size_t>(max_new_tokens));
        std::vector<float> mask(seq.size(), 1.0f);
        mask.reserve(seq.size() + static_cast<size_t>(max_new_tokens));
        std::mt19937 rng(42);

        ScopedGraphCleaner graph_cleaner;
        ops::autograd::GradModeGuard no_grad(false);

        const auto t_start = std::chrono::steady_clock::now();
        double ttft_ms = 0.0;

        for (int step = 0; step < max_new_tokens; ++step) {
            const int64_t cur_len = static_cast<int64_t>(seq.size());
            auto input_t = std::make_shared<ops::Tensor>(
                std::vector<int64_t>{1, cur_len}, seq.data(), ops::kInt32, ops::kCPU);
            auto mask_t = std::make_shared<ops::Tensor>(
                std::vector<int64_t>{1, cur_len}, mask.data(), ops::kFloat32, ops::kCPU);

            auto logits = session->model->forward(input_t, mask_t);
            if (!logits || logits->dtype() != ops::kFloat32) {
                throw std::runtime_error("Unexpected logits tensor from model forward");
            }
            const auto& lshape = logits->shape();
            if (lshape.size() != 3 || lshape[0] != 1 || lshape[1] != cur_len || lshape[2] <= 0) {
                throw std::runtime_error("Unexpected logits shape from model forward");
            }
            const int64_t vocab = lshape[2];
            const float* last_logits = logits->data<float>() + (cur_len - 1) * vocab;
            const int next_id = sample_next_token(last_logits, vocab, seq, temperature, repetition_penalty, rng);
            ops::autograd::Engine::instance().clear_graph();

            if (step == 0) {
                ttft_ms = std::chrono::duration<double, std::milli>(
                    std::chrono::steady_clock::now() - t_start).count();
            }

            generated.push_back(next_id);
            seq.push_back(next_id);
            mask.push_back(1.0f);
            if (eos_token_id >= 0 && next_id == eos_token_id) {
                break;
            }
        }

        const double total_ms = std::max(
            0.001,
            std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t_start).count());
        const double tok_per_sec = (static_cast<double>(generated.size()) * 1000.0) / total_ms;

        // Output layout: [ttft_ms, total_ms, tok_per_sec, token_0, token_1, ...]
        std::vector<jdouble> packed;
        packed.reserve(3 + generated.size());
        packed.push_back(ttft_ms);
        packed.push_back(total_ms);
        packed.push_back(tok_per_sec);
        for (int32_t tok : generated) packed.push_back(static_cast<jdouble>(tok));
        return make_double_array(env, packed.data(), static_cast<jsize>(packed.size()));
    }, static_cast<jdoubleArray>(nullptr));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeLoadTokenizer(
        JNIEnv* env,
        jclass,
        jlong handle,
        jstring model_dir) {
    return guarded(env, [&]() -> jboolean {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return JNI_FALSE;
        if (model_dir == nullptr) {
            throw std::invalid_argument("modelDir must not be null");
        }
        const std::string dir = to_string(env, model_dir);
        if (env->ExceptionCheck()) return JNI_FALSE;
        if (dir.empty()) {
            throw std::invalid_argument("modelDir must not be empty");
        }
        try {
            session->tokenizer = ops::TokenizerFactory::from_pretrained(dir);
            if (session->tokenizer) {
                return JNI_TRUE;
            }
            session->tokenizer = std::make_unique<ops::SimpleTokenizer>(
                resolve_fallback_vocab_size(session->model.get()));
            return JNI_FALSE;
        } catch (...) {
            session->tokenizer = std::make_unique<ops::SimpleTokenizer>(
                resolve_fallback_vocab_size(session->model.get()));
            return JNI_FALSE;
        }
    }, JNI_FALSE);
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeTokenize(
        JNIEnv* env,
        jclass,
        jlong handle,
        jstring text) {
    return guarded(env, [&]() -> jintArray {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return nullptr;
        if (!session->tokenizer) {
            session->tokenizer = std::make_unique<ops::SimpleTokenizer>(
                resolve_fallback_vocab_size(session->model.get()));
        }
        const std::string input = to_string(env, text);
        if (env->ExceptionCheck()) return nullptr;
        const std::vector<int> ids = session->tokenizer->encode(input);
        return make_int_array(env, ids);
    }, static_cast<jintArray>(nullptr));
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeDetokenize(
        JNIEnv* env,
        jclass,
        jlong handle,
        jintArray token_ids) {
    return guarded(env, [&]() -> jstring {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return nullptr;
        if (!session->tokenizer) {
            session->tokenizer = std::make_unique<ops::SimpleTokenizer>(
                resolve_fallback_vocab_size(session->model.get()));
        }
        const jsize len = token_ids != nullptr ? env->GetArrayLength(token_ids) : 0;
        if (len < 0) {
            throw std::invalid_argument("tokenIds length must be non-negative");
        }
        std::vector<jint> raw(static_cast<size_t>(len));
        if (len > 0) {
            env->GetIntArrayRegion(token_ids, 0, len, raw.data());
            if (env->ExceptionCheck()) return nullptr;
        }
        std::vector<int> ids(raw.begin(), raw.end());
        const std::string decoded = session->tokenizer->decode(ids);
        return utf8_to_jstring(env, decoded);
    }, static_cast<jstring>(nullptr));
}

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeTrainStep(
        JNIEnv* env,
        jclass,
        jlong handle,
        jintArray input_ids,
        jfloatArray attention_mask,
        jintArray labels,
        jint batch_size,
        jint sequence_length) {
    return guarded(env, [&]() -> jdoubleArray {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return nullptr;
        if (!session->trainer) throw std::runtime_error("Trainer is not initialized; call createTrainer first");

        const int64_t count = validate_batch_and_seq(batch_size, sequence_length);
        auto ids = copy_int_array(env, input_ids, count, "inputIds");
        if (env->ExceptionCheck()) return nullptr;
        auto mask = copy_float_array(env, attention_mask, count, "attentionMask");
        if (env->ExceptionCheck()) return nullptr;
        auto y = copy_int_array(env, labels, count, "labels");
        if (env->ExceptionCheck()) return nullptr;

        const std::vector<int64_t> shape{
            static_cast<int64_t>(batch_size),
            static_cast<int64_t>(sequence_length)
        };
        auto input_tensor = std::make_shared<ops::Tensor>(shape, ids.data(), ops::kInt32, ops::kCPU);
        auto mask_tensor = std::make_shared<ops::Tensor>(shape, mask.data(), ops::kFloat32, ops::kCPU);
        auto label_tensor = std::make_shared<ops::Tensor>(shape, y.data(), ops::kInt32, ops::kCPU);

        ScopedGraphCleaner graph_cleaner;
        ops::autograd::GradModeGuard grad_on(true);
        const ops::AutoTrainStepResult result =
            session->trainer->train_step(input_tensor, mask_tensor, label_tensor);

        jdouble values[2] = {
            static_cast<jdouble>(result.loss),
            static_cast<jdouble>(result.trainable_tensor_count)
        };
        return make_double_array(env, values, 2);
    }, static_cast<jdoubleArray>(nullptr));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeTrainableTensorCount(
        JNIEnv* env,
        jclass,
        jlong handle) {
    return guarded(env, [&]() -> jint {
        NativeSession* session = require_session(env, handle);
        if (session == nullptr) return 0;
        if (!session->model) throw std::runtime_error("Model is not initialized");
        const size_t count = session->model->trainable_parameters().size();
        if (count > static_cast<size_t>(std::numeric_limits<jint>::max())) {
            throw std::runtime_error("Trainable parameter count exceeds JNI jint limit");
        }
        return static_cast<jint>(count);
    }, static_cast<jint>(0));
}

extern "C" JNIEXPORT void JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeClose(JNIEnv* env, jclass, jlong handle) {
    guarded_void(env, [&]() {
        if (handle <= 0) {
            return;
        }
        const auto it = session_registry().find(handle);
        if (it != session_registry().end()) {
            ops::autograd::Engine::instance().clear_graph();
            session_registry().erase(it);
        }
    });
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeProbeNativeCpuFeatures(JNIEnv* env, jclass) {
    if (env == nullptr) {
        return nullptr;
    }
    try {
        int online_cores = 0;
        int configured_cores = 0;
#if defined(__linux__)
        const long onln = sysconf(_SC_NPROCESSORS_ONLN);
        const long conf = sysconf(_SC_NPROCESSORS_CONF);
        if (onln > 0) {
            online_cores = static_cast<int>(std::min<long>(onln, kMaxProbedCpus));
        }
        if (conf > 0) {
            configured_cores = static_cast<int>(std::min<long>(conf, kMaxProbedCpus));
        }
#endif
        if (online_cores <= 0) {
            const unsigned int hc = std::thread::hardware_concurrency();
            online_cores = hc > 0 ? static_cast<int>(std::min<unsigned int>(hc, kMaxProbedCpus)) : 1;
        }
        if (configured_cores < online_cores) {
            configured_cores = online_cores;
        }

        std::vector<std::pair<int, int64_t>> core_freqs;
        core_freqs.reserve(static_cast<size_t>(configured_cores));
        std::string sysfs_soc_marker;

#if defined(__linux__)
        for (int cpu = 0; cpu < configured_cores; ++cpu) {
            const std::string base = "/sys/devices/system/cpu/cpu" + std::to_string(cpu) + "/cpufreq/";
            int64_t freq_khz = 0;
            if (read_sysfs_int64(base + "cpuinfo_max_freq", freq_khz) ||
                read_sysfs_int64(base + "scaling_max_freq", freq_khz)) {
                core_freqs.emplace_back(cpu, freq_khz);
            }
        }
        sysfs_soc_marker = read_sysfs_ascii_token("/sys/devices/soc0/soc_id");
        if (sysfs_soc_marker.empty()) {
            sysfs_soc_marker = read_sysfs_ascii_token("/sys/devices/soc0/machine");
        }
#endif

        std::string arch = "unknown";
        bool has_neon = false;
        bool has_fp16 = false;
        bool has_dotprod = false;
        bool has_i8mm = false;
        bool has_bf16 = false;
        bool has_sve = false;
        bool has_sve2 = false;
        bool has_avx2 = false;
        bool has_fma = false;

#if defined(__aarch64__)
        arch = "aarch64";
#if defined(__linux__)
        const unsigned long hwcap = getauxval(AT_HWCAP);
        const unsigned long hwcap2 = getauxval(AT_HWCAP2);
        has_neon = (hwcap & HWCAP_ASIMD) != 0;
        has_fp16 = ((hwcap & HWCAP_ASIMDHP) != 0) || ((hwcap & HWCAP_FPHP) != 0);
        has_dotprod = (hwcap & HWCAP_ASIMDDP) != 0;
        has_i8mm = (hwcap2 & HWCAP2_I8MM) != 0;
        has_bf16 = (hwcap2 & HWCAP2_BF16) != 0;
        has_sve2 = (hwcap2 & HWCAP2_SVE2) != 0;
        has_sve = ((hwcap & HWCAP_SVE) != 0) || has_sve2;
#else
        has_neon = true;
#if defined(__ARM_FEATURE_FP16_VECTOR_ARITHMETIC)
        has_fp16 = true;
#endif
#if defined(__ARM_FEATURE_DOTPROD)
        has_dotprod = true;
#endif
#if defined(__ARM_FEATURE_MATMUL_INT8)
        has_i8mm = true;
#endif
#if defined(__ARM_FEATURE_BF16_VECTOR_ARITHMETIC)
        has_bf16 = true;
#endif
#if defined(__ARM_FEATURE_SVE)
        has_sve = true;
#endif
#if defined(__ARM_FEATURE_SVE2)
        has_sve2 = true;
        has_sve = true;
#endif
#endif
#elif defined(__x86_64__) || defined(_M_X64)
        arch = "x86_64";
#if defined(__GNUC__) || defined(__clang__)
        __builtin_cpu_init();
        has_avx2 = (__builtin_cpu_supports("avx2") != 0);
        has_fma = (__builtin_cpu_supports("fma") != 0);
#endif
#endif

        const CpuTopologySummary topo = classify_cpu_topology(
            online_cores, configured_cores, core_freqs, arch, sysfs_soc_marker);

        std::string simd_backend = "Portable-SIMD";
#if defined(__aarch64__)
        if (has_neon && has_dotprod && has_fp16 && has_i8mm && has_bf16 && has_sve2) {
            simd_backend = "ARMv9-SVE2-I8MM-BF16-DotProd-FP16";
        } else if (has_neon && has_dotprod && has_fp16 && has_i8mm && has_bf16 && has_sve) {
            simd_backend = "ARMv9-SVE-I8MM-BF16-DotProd-FP16";
        } else if (has_neon && has_dotprod && has_fp16 && (has_i8mm || has_bf16)) {
            simd_backend = "ARMv8.6-NEON-I8MM-BF16-DotProd-FP16";
        } else if (has_neon && (has_dotprod || has_fp16)) {
            simd_backend = "ARM64-NEON-FP16-DotProd";
        } else if (has_neon) {
            simd_backend = "ARM64-NEON";
        }
#elif defined(__x86_64__) || defined(_M_X64)
        if (has_avx2 && has_fma) {
            simd_backend = "x86_64-AVX2-FMA";
        } else if (has_avx2) {
            simd_backend = "x86_64-AVX2";
        }
#endif

        std::ostringstream oss;
        oss.imbue(std::locale::classic());
        oss << "{"
            << "\"arch\":\"" << arch << "\","
            << "\"onlineCores\":" << topo.online_cores << ","
            << "\"configuredCores\":" << topo.configured_cores << ","
            << "\"heterogeneousTopology\":" << (topo.heterogeneous ? "true" : "false") << ","
            << "\"cpufreqAvailable\":" << (topo.cpufreq_available ? "true" : "false") << ","
            << "\"maxFreqKhz\":" << topo.max_freq_khz << ","
            << "\"minFreqKhz\":" << topo.min_freq_khz << ","
            << "\"clusterCount\":" << topo.cluster_count << ","
            << "\"clusterPattern\":\"" << topo.cluster_pattern << "\","
            << "\"allBigArchitecture\":" << (topo.all_big_architecture ? "true" : "false") << ","
            << "\"triCluster\":" << (topo.tri_cluster ? "true" : "false") << ","
            << "\"topologyClass\":\"" << topo.topology_class << "\","
            << "\"socHint\":\"" << topo.soc_hint << "\","
            << "\"primeCoreIds\":";
        append_json_int_array(oss, topo.prime_cores);
        oss << ",\"midCoreIds\":";
        append_json_int_array(oss, topo.mid_cores);
        oss << ",\"bigCoreIds\":";
        append_json_int_array(oss, topo.big_cores);
        oss << ",\"littleCoreIds\":";
        append_json_int_array(oss, topo.little_cores);
        oss << ",\"features\":{"
            << "\"neon\":" << (has_neon ? "true" : "false") << ","
            << "\"fp16\":" << (has_fp16 ? "true" : "false") << ","
            << "\"dotProd\":" << (has_dotprod ? "true" : "false") << ","
            << "\"i8mm\":" << (has_i8mm ? "true" : "false") << ","
            << "\"bf16\":" << (has_bf16 ? "true" : "false") << ","
            << "\"sve\":" << (has_sve ? "true" : "false") << ","
            << "\"sve2\":" << (has_sve2 ? "true" : "false") << ","
            << "\"avx2\":" << (has_avx2 ? "true" : "false") << ","
            << "\"fma\":" << (has_fma ? "true" : "false")
            << "},"
            << "\"simdBackend\":\"" << simd_backend << "\""
            << "}";

        const std::string json = oss.str();
        return utf8_to_jstring(env, json);
    } catch (const std::exception& e) {
        throw_illegal_state(env, e.what());
        return nullptr;
    } catch (...) {
        throw_illegal_state(env, "Unknown native CPU probe error");
        return nullptr;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nosih_mft_NosihFineTuner_nativePinCurrentThreadToBigCores(
        JNIEnv* env,
        jclass,
        jintArray core_ids) {
    if (env == nullptr || core_ids == nullptr) {
        return JNI_FALSE;
    }
#if defined(__linux__)
    const jsize length = env->GetArrayLength(core_ids);
    if (env->ExceptionCheck() || length <= 0 || length > CPU_SETSIZE) {
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
        return JNI_FALSE;
    }

    std::vector<jint> ids(static_cast<size_t>(length));
    env->GetIntArrayRegion(core_ids, 0, length, ids.data());
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return JNI_FALSE;
    }

    cpu_set_t mask;
    CPU_ZERO(&mask);
    int added = 0;
    for (jint id : ids) {
        if (id < 0 || id >= CPU_SETSIZE) {
            return JNI_FALSE;
        }
        CPU_SET(static_cast<int>(id), &mask);
        ++added;
    }
    if (added <= 0) {
        return JNI_FALSE;
    }

    const int rc = sched_setaffinity(0, sizeof(cpu_set_t), &mask);
    return (rc == 0) ? JNI_TRUE : JNI_FALSE;
#else
    (void)core_ids;
    return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nosih_mft_NosihFineTuner_nativeRunSimdGemmMicrobench(
        JNIEnv* env,
        jclass,
        jint dim,
        jint iterations,
        jboolean use_q8_quantized) {
    if (env == nullptr) {
        return nullptr;
    }
    try {
        if (dim < kMinBenchDim || dim > kMaxBenchDim) {
            throw std::invalid_argument("dim must be in [32, 4096]");
        }
        if (iterations < 1 || iterations > kMaxBenchIterations) {
            throw std::invalid_argument("iterations must be in [1, 100000]");
        }

        const int rows = static_cast<int>(dim);
        const int cols = static_cast<int>(dim);
        const bool quantized = (use_q8_quantized == JNI_TRUE);

        // Deterministic PRNG initialization matching realistic centered layer weights.
        std::vector<float> weights(static_cast<size_t>(rows) * static_cast<size_t>(cols));
        std::vector<float> x(static_cast<size_t>(cols));
        std::vector<float> y(static_cast<size_t>(rows), 0.0f);

        uint64_t seed = 0xD1B54A32D192ED03ULL;
        for (float& w : weights) {
            seed = seed * 6364136223846793005ULL + 1442695040888963407ULL;
            w = (static_cast<float>((seed >> 40) & 0xFFFF) / 65536.0f - 0.5f) * 0.25f;
        }
        for (float& v : x) {
            seed = seed * 6364136223846793005ULL + 1442695040888963407ULL;
            v = (static_cast<float>((seed >> 40) & 0xFFFF) / 65536.0f - 0.5f) * 2.0f;
        }

        std::string simd_backend = "Portable-SIMD";
        double checksum = 0.0;
        double elapsed_ms = 0.0;
        double ops_per_iter = 0.0;
        double bytes_per_iter = 0.0;

#if (defined(__x86_64__) || defined(_M_X64)) && (defined(__GNUC__) || defined(__clang__))
        const bool use_avx2 = host_supports_avx2_fma();
#endif

        if (!quantized) {
            auto run_fp32_pass = [&]() -> double {
                double acc_sum = 0.0;
                for (int r = 0; r < rows; ++r) {
                    const float* row_ptr = weights.data() + static_cast<size_t>(r) * static_cast<size_t>(cols);
                    float dot = 0.0f;
#if defined(__aarch64__)
                    dot = dot_fp32_neon(row_ptr, x.data(), cols);
#elif (defined(__x86_64__) || defined(_M_X64)) && (defined(__GNUC__) || defined(__clang__))
                    dot = use_avx2 ? dot_fp32_avx2(row_ptr, x.data(), cols)
                                   : dot_fp32_portable(row_ptr, x.data(), cols);
#else
                    dot = dot_fp32_portable(row_ptr, x.data(), cols);
#endif
                    y[static_cast<size_t>(r)] = dot;
                    acc_sum += static_cast<double>(dot);
                }
                return acc_sum;
            };

#if defined(__aarch64__)
#if defined(__ARM_FEATURE_SVE2) && defined(__ARM_FEATURE_DOTPROD)
            simd_backend = "ARMv9-SVE2-NEON-FMA-DotProd";
#elif defined(__ARM_FEATURE_MATMUL_INT8) && defined(__ARM_FEATURE_DOTPROD)
            simd_backend = "ARMv8.6-I8MM-NEON-FMA-DotProd";
#elif defined(__ARM_FEATURE_DOTPROD)
            simd_backend = "ARM64-NEON-FP16-DotProd";
#else
            simd_backend = "ARM64-NEON";
#endif
#elif (defined(__x86_64__) || defined(_M_X64)) && (defined(__GNUC__) || defined(__clang__))
            simd_backend = use_avx2 ? "x86_64-AVX2-FMA" : "Portable-SIMD";
#endif

            // Warmup passes to stabilize instruction/data caches and frequency scaling.
            for (int w = 0; w < 2; ++w) {
                checksum += run_fp32_pass();
            }
            checksum = 0.0;

            const auto t0 = std::chrono::steady_clock::now();
            for (int it = 0; it < iterations; ++it) {
                checksum += run_fp32_pass();
                // Tiny deterministic perturbation to prevent loop hoisting across iterations.
                x[static_cast<size_t>(it % cols)] += 1e-7f;
            }
            const auto t1 = std::chrono::steady_clock::now();
            elapsed_ms = std::chrono::duration<double, std::milli>(t1 - t0).count();

            ops_per_iter = 2.0 * static_cast<double>(rows) * static_cast<double>(cols);
            bytes_per_iter = (static_cast<double>(rows) * static_cast<double>(cols) +
                              static_cast<double>(cols) + static_cast<double>(rows)) *
                             static_cast<double>(sizeof(float));
        } else {
            const int num_blocks = (cols + kQ8BlockSize - 1) / kQ8BlockSize;
            const int padded_cols = num_blocks * kQ8BlockSize;
            std::vector<BlockQ8_0> q_weights(static_cast<size_t>(rows) * static_cast<size_t>(num_blocks));
            std::vector<BlockQ8_0> q_x(static_cast<size_t>(num_blocks));

            for (int r = 0; r < rows; ++r) {
                quantize_row_q8_0(
                    weights.data() + static_cast<size_t>(r) * static_cast<size_t>(cols),
                    cols,
                    q_weights.data() + static_cast<size_t>(r) * static_cast<size_t>(num_blocks),
                    num_blocks);
            }
            quantize_row_q8_0(x.data(), cols, q_x.data(), num_blocks);

            auto run_q8_pass = [&]() -> double {
                double acc_sum = 0.0;
                for (int r = 0; r < rows; ++r) {
                    const BlockQ8_0* row_ptr =
                        q_weights.data() + static_cast<size_t>(r) * static_cast<size_t>(num_blocks);
                    float dot = 0.0f;
#if defined(__aarch64__)
                    dot = dot_q8_0_neon(row_ptr, q_x.data(), num_blocks);
#elif (defined(__x86_64__) || defined(_M_X64)) && (defined(__GNUC__) || defined(__clang__))
                    dot = use_avx2 ? dot_q8_0_avx2(row_ptr, q_x.data(), num_blocks)
                                   : dot_q8_0_portable(row_ptr, q_x.data(), num_blocks);
#else
                    dot = dot_q8_0_portable(row_ptr, q_x.data(), num_blocks);
#endif
                    y[static_cast<size_t>(r)] = dot;
                    acc_sum += static_cast<double>(dot);
                }
                return acc_sum;
            };

#if defined(__aarch64__)
#if defined(__ARM_FEATURE_SVE2) && defined(__ARM_FEATURE_DOTPROD)
            simd_backend = "ARMv9-SVE2-NEON-FMA-DotProd";
#elif defined(__ARM_FEATURE_MATMUL_INT8) && defined(__ARM_FEATURE_DOTPROD)
            simd_backend = "ARMv8.6-I8MM-NEON-FMA-DotProd";
#elif defined(__ARM_FEATURE_DOTPROD)
            simd_backend = "ARM64-NEON-FP16-DotProd";
#else
            simd_backend = arm64_runtime_has_dotprod() ? "ARM64-NEON-DotProd" : "ARM64-NEON";
#endif
#elif (defined(__x86_64__) || defined(_M_X64)) && (defined(__GNUC__) || defined(__clang__))
            simd_backend = use_avx2 ? "x86_64-AVX2-FMA" : "Portable-SIMD";
#endif

            for (int w = 0; w < 2; ++w) {
                checksum += run_q8_pass();
            }
            checksum = 0.0;

            const auto t0 = std::chrono::steady_clock::now();
            for (int it = 0; it < iterations; ++it) {
                checksum += run_q8_pass();
                q_x[static_cast<size_t>(it % num_blocks)].scale *= (1.0f + 1e-7f);
            }
            const auto t1 = std::chrono::steady_clock::now();
            elapsed_ms = std::chrono::duration<double, std::milli>(t1 - t0).count();

            ops_per_iter = 2.0 * static_cast<double>(rows) * static_cast<double>(padded_cols);
            bytes_per_iter =
                (static_cast<double>(rows) * static_cast<double>(num_blocks) + static_cast<double>(num_blocks)) *
                    static_cast<double>(sizeof(BlockQ8_0)) +
                static_cast<double>(rows) * static_cast<double>(sizeof(float));
        }

        const double safe_elapsed_ms = std::max(elapsed_ms, 0.001);
        const double elapsed_sec = safe_elapsed_ms / 1000.0;
        const double total_ops = ops_per_iter * static_cast<double>(iterations);
        const double total_bytes = bytes_per_iter * static_cast<double>(iterations);
        const double gflops = (total_ops / elapsed_sec) / 1e9;
        const double bandwidth_gb_s = (total_bytes / elapsed_sec) / 1e9;

        // Roofline decode throughput estimate for LFM2.5-8B-A1B (~1.0B active params/token):
        // ~2.0 GFLOPs/tok compute and ~0.65 GB/tok (Q4/Q8 mobile quantized) or ~4.0 GB/tok (FP32).
        constexpr double kMoeActiveGflopsPerTok = 2.0;
        const double active_gb_per_tok = quantized ? 0.65 : 4.0;
        const double compute_limited_tps = gflops / kMoeActiveGflopsPerTok;
        const double bw_limited_tps = bandwidth_gb_s / active_gb_per_tok;
        const double estimated_moe_tps = std::min(compute_limited_tps, bw_limited_tps);

        const double safe_checksum = std::isfinite(checksum) ? checksum : 0.0;

        std::ostringstream oss;
        oss.imbue(std::locale::classic());
        oss << std::fixed << std::setprecision(4)
            << "{"
            << "\"dim\":" << rows << ","
            << "\"iterations\":" << iterations << ","
            << "\"quantizedQ8\":" << (quantized ? "true" : "false") << ","
            << "\"gflops\":" << gflops << ","
            << "\"effectiveBandwidthGbPerSec\":" << bandwidth_gb_s << ","
            << "\"elapsedMs\":" << safe_elapsed_ms << ","
            << "\"simdBackend\":\"" << simd_backend << "\","
            << "\"estimatedMoeDecodeTokPerSec\":" << estimated_moe_tps << ","
            << "\"checksum\":" << safe_checksum
            << "}";

        const std::string json = oss.str();
        return utf8_to_jstring(env, json);
    } catch (const std::invalid_argument& e) {
        throw_illegal_argument(env, e.what());
        return nullptr;
    } catch (const std::exception& e) {
        throw_illegal_state(env, e.what());
        return nullptr;
    } catch (...) {
        throw_illegal_state(env, "Unknown native SIMD micro-benchmark error");
        return nullptr;
    }
}
