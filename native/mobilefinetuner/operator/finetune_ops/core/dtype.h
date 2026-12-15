/**
 * @file dtype.h
 * @brief Tensor element data types (FP32, FP16, BF16, INT8/32/64, BOOL) and
 *        IEEE-754 bit-exact scalar conversion helpers used across CPU kernels
 *        and Q8_0 block quantization.
 */
#pragma once

#include <cstdint>
#include <cstring>
#include <string>

namespace ops {

enum class DType : int8_t {
    kFloat32 = 0,
    kFloat16 = 1,
    kBFloat16 = 2,
    kInt32 = 3,
    kInt64 = 4,
    kInt8 = 5,
    kBool = 6,
    kUInt8 = 7
};

struct DTypeUtils {
    static size_t size_of(DType dtype) {
        switch (dtype) {
            case DType::kFloat32: return sizeof(float);
            case DType::kFloat16: return sizeof(uint16_t);
            case DType::kBFloat16: return sizeof(uint16_t);
            case DType::kInt32: return sizeof(int32_t);
            case DType::kInt64: return sizeof(int64_t);
            case DType::kInt8: return sizeof(int8_t);
            case DType::kBool: return sizeof(bool);
            case DType::kUInt8: return sizeof(uint8_t);
            default: return 0;
        }
    }

    static std::string to_string(DType dtype) {
        switch (dtype) {
            case DType::kFloat32: return "float32";
            case DType::kFloat16: return "float16";
            case DType::kBFloat16: return "bfloat16";
            case DType::kInt32: return "int32";
            case DType::kInt64: return "int64";
            case DType::kInt8: return "int8";
            case DType::kBool: return "bool";
            case DType::kUInt8: return "uint8";
            default: return "unknown";
        }
    }

    static bool is_floating_point(DType dtype) {
        return dtype == DType::kFloat32 || dtype == DType::kFloat16 || dtype == DType::kBFloat16;
    }

    static bool is_integer(DType dtype) {
        return dtype == DType::kInt32 || dtype == DType::kInt64 ||
               dtype == DType::kInt8 || dtype == DType::kUInt8;
    }
};

inline uint16_t float32_to_fp16_bits(float value) {
    uint32_t bits;
    std::memcpy(&bits, &value, sizeof(bits));
    const uint32_t sign = (bits >> 16) & 0x8000u;
    const uint32_t raw_exp = (bits >> 23) & 0xFFu;
    uint32_t mantissa = bits & 0x7FFFFFu;

    if (raw_exp == 0xFFu) {
        if (mantissa == 0) {
            return static_cast<uint16_t>(sign | 0x7C00u);
        }
        return static_cast<uint16_t>(sign | 0x7E00u | (mantissa >> 13));
    }

    const int32_t exponent = static_cast<int32_t>(raw_exp) - 127 + 15;

    // IEEE-754 round-to-nearest-even for subnormals and underflow
    if (exponent <= 0) {
        if (exponent < -10) {
            return static_cast<uint16_t>(sign);
        }
        const uint32_t sig = mantissa | 0x800000u;
        const uint32_t shift = static_cast<uint32_t>(14 - exponent);
        uint32_t shifted = sig >> shift;
        const uint32_t rem = sig & ((1u << shift) - 1u);
        const uint32_t half = 1u << (shift - 1u);
        if (rem > half || (rem == half && (shifted & 1u))) {
            ++shifted;
        }
        return static_cast<uint16_t>(sign | shifted);
    }

    if (exponent >= 31) {
        return static_cast<uint16_t>(sign | 0x7C00u);
    }

    // IEEE-754 round-to-nearest-even for normal values
    uint32_t fp16_mant = mantissa >> 13;
    const uint32_t rem = mantissa & 0x1FFFu;
    constexpr uint32_t half = 0x1000u;
    uint32_t fp16_exp = static_cast<uint32_t>(exponent);
    if (rem > half || (rem == half && (fp16_mant & 1u))) {
        ++fp16_mant;
        if (fp16_mant == 0x400u) {
            fp16_mant = 0;
            ++fp16_exp;
            if (fp16_exp >= 31u) {
                return static_cast<uint16_t>(sign | 0x7C00u);
            }
        }
    }

    return static_cast<uint16_t>(sign | (fp16_exp << 10) | fp16_mant);
}

inline float fp16_bits_to_float32(uint16_t value) {
    uint32_t sign = (value & 0x8000u) << 16;
    uint32_t exponent = (value >> 10) & 0x1Fu;
    uint32_t mantissa = value & 0x3FFu;

    uint32_t bits = 0;
    if (exponent == 0) {
        if (mantissa == 0) {
            bits = sign;
        } else {
            int32_t exp_i = 1;
            while ((mantissa & 0x400u) == 0) {
                mantissa <<= 1;
                --exp_i;
            }
            mantissa &= 0x3FFu;
            // exp_i already tracks the leading-one normalization shifts.
            // Subtracting one again would halve every nonzero FP16 subnormal.
            const uint32_t f32_exp = static_cast<uint32_t>(exp_i + 127 - 15);
            bits = sign | (f32_exp << 23) | (mantissa << 13);
        }
    } else if (exponent == 0x1F) {
        bits = sign | 0x7F800000u | (mantissa << 13);
    } else {
        exponent = exponent - 15 + 127;
        bits = sign | (exponent << 23) | (mantissa << 13);
    }

    float result;
    std::memcpy(&result, &bits, sizeof(result));
    return result;
}

inline uint16_t float32_to_bf16_bits(float value) {
    uint32_t bits;
    std::memcpy(&bits, &value, sizeof(bits));
    // Preserve NaNs without overflowing payload into Inf/zero.
    if ((bits & 0x7FFFFFFFu) > 0x7F800000u) {
        return static_cast<uint16_t>((bits >> 16) | 0x0040u);
    }
    // Round-to-nearest-even before truncating low 16 mantissa bits.
    uint32_t lsb = (bits >> 16) & 1u;
    bits += 0x7FFFu + lsb;
    return static_cast<uint16_t>(bits >> 16);
}

inline float bf16_bits_to_float32(uint16_t value) {
    uint32_t bits = static_cast<uint32_t>(value) << 16;
    float result;
    std::memcpy(&result, &bits, sizeof(result));
    return result;
}

inline float lowp_to_float32(uint16_t value, DType dtype) {
    if (dtype == DType::kFloat16) {
        return fp16_bits_to_float32(value);
    }
    if (dtype == DType::kBFloat16) {
        return bf16_bits_to_float32(value);
    }
    return 0.0f;
}

constexpr DType kFloat32 = DType::kFloat32;
constexpr DType kFloat16 = DType::kFloat16;
constexpr DType kBFloat16 = DType::kBFloat16;
constexpr DType kInt32 = DType::kInt32;
constexpr DType kInt64 = DType::kInt64;
constexpr DType kInt8 = DType::kInt8;
constexpr DType kBool = DType::kBool;
constexpr DType kUInt8 = DType::kUInt8;

}
