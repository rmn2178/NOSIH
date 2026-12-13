# ==============================================================================
# NOSIH :mft-sdk Native C++17 JNI Build Configuration
# ==============================================================================
# Builds libnosih_finetuner_jni.so on top of the Apache-2.0 MobileFineTuner
# C++17 operator library (38 FINETUNE_SOURCES + nosih_finetuner_jni.cpp).
#
# Target Hardware & SIMD Policy:
# - Default Android arm64-v8a builds target portable -march=armv8.2-a+dotprod+fp16
#   so a single AAR runs safely across minSdk 29+ ARM64 devices while runtime
#   getauxval(AT_HWCAP/AT_HWCAP2) probing detects DOTPROD/FP16/I8MM/BF16/SVE/SVE2.
# - Dedicated iQOO 16 (SM8975 Snapdragon 8 Elite Extreme Gen 6, Oryon 2+3+3 @
#   5.01 GHz) builds can pass -DNOSIH_TARGET_SOC=SM8975 (or -DNOSIH_ENABLE_ARMV9_ORYON=ON)
#   to unlock ARMv9-A + I8MM + BF16 + FP16 + DOTPROD + SVE2 codegen when supported
#   by the active NDK toolchain, with automatic fallback if a flag is unavailable.
# - Strictly avoids -ffast-math so IEEE-754 NaN/Inf guards (std::isfinite /
#   std::isnan) remain exact across autograd, Adam, and JNI boundary checks.
# ==============================================================================

cmake_minimum_required(VERSION 3.22.1)
project(nosih_finetuner_android_sdk LANGUAGES CXX)

include(CheckCXXCompilerFlag)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

set(NOSIH_TARGET_SOC "GENERIC_ARM64" CACHE STRING
    "Target SoC tuning profile (GENERIC_ARM64 or SM8975/IQOO16 for iQOO 16 Oryon 2+3+3)")
option(NOSIH_ENABLE_ARMV9_ORYON
    "Enable ARMv9-A + I8MM + BF16 + SVE2 compiler codegen for iQOO 16 (SM8975)" OFF)

string(TOUPPER "${NOSIH_TARGET_SOC}" _NOSIH_SOC_UPPER)
if(_NOSIH_SOC_UPPER STREQUAL "SM8975" OR _NOSIH_SOC_UPPER STREQUAL "IQOO16")
    set(NOSIH_ENABLE_ARMV9_ORYON ON)
endif()

set(MFT_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../native/mobilefinetuner")

set(BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(OPERATORS_WARNINGS_AS_ERRORS OFF CACHE BOOL "" FORCE)
set(USE_BLAS OFF CACHE BOOL "" FORCE)

add_subdirectory("${MFT_ROOT}/operator" "${CMAKE_BINARY_DIR}/mobilefinetuner-operator")

add_library(nosih_finetuner_jni SHARED
    nosih_finetuner_jni.cpp
)

target_compile_options(nosih_finetuner_jni
    PRIVATE
        -Wall
        -Wextra
        -Werror
        -Wshadow
)

# Aggressive, IEEE-754-safe Release/Android ARM64 SIMD tuning; portable flags on x86_64 host.
if(ANDROID_ABI STREQUAL "arm64-v8a" OR CMAKE_SYSTEM_PROCESSOR MATCHES "^(aarch64|arm64|ARM64)")
    set(NOSIH_ARM64_MARCH_FLAG "-march=armv8.2-a+dotprod+fp16")
    if(NOSIH_ENABLE_ARMV9_ORYON)
        check_cxx_compiler_flag("-march=armv9-a+i8mm+bf16+fp16+dotprod+sve2" NOSIH_HAS_ARMV9_ORYON_FLAG)
        check_cxx_compiler_flag("-march=armv8.6-a+i8mm+bf16+fp16+dotprod" NOSIH_HAS_ARMV86_I8MM_FLAG)
        if(NOSIH_HAS_ARMV9_ORYON_FLAG)
            set(NOSIH_ARM64_MARCH_FLAG "-march=armv9-a+i8mm+bf16+fp16+dotprod+sve2")
        elseif(NOSIH_HAS_ARMV86_I8MM_FLAG)
            set(NOSIH_ARM64_MARCH_FLAG "-march=armv8.6-a+i8mm+bf16+fp16+dotprod")
        endif()
        target_compile_definitions(nosih_finetuner_jni PRIVATE NOSIH_TARGET_SM8975=1)
        if(TARGET operators)
            target_compile_definitions(operators PRIVATE NOSIH_TARGET_SM8975=1)
        endif()
        message(STATUS "NOSIH :mft-sdk iQOO 16 (SM8975 Oryon 2+3+3) ISA flag: ${NOSIH_ARM64_MARCH_FLAG}")
    endif()

    set(NOSIH_ARM64_SIMD_FLAGS
        -O3
        -fno-math-errno
        -fno-trapping-math
        -ftree-vectorize
        ${NOSIH_ARM64_MARCH_FLAG}
    )
    target_compile_options(nosih_finetuner_jni PRIVATE ${NOSIH_ARM64_SIMD_FLAGS})
    if(TARGET operators)
        target_compile_options(operators PRIVATE ${NOSIH_ARM64_SIMD_FLAGS})
    endif()
elseif(CMAKE_SYSTEM_PROCESSOR MATCHES "^(x86_64|AMD64|amd64)$")
    target_compile_options(nosih_finetuner_jni
        PRIVATE
            $<$<NOT:$<CONFIG:Debug>>:-O3>
            -fno-math-errno
            -fno-trapping-math
            -ftree-vectorize
    )
endif()

target_include_directories(nosih_finetuner_jni
    PRIVATE
        "${MFT_ROOT}/operator/include"
        "${MFT_ROOT}/operator"
        "${MFT_ROOT}/operator/finetune_ops"
)

find_library(log_lib log)

target_link_libraries(nosih_finetuner_jni
    PRIVATE
        operators
)

if(log_lib)
    target_link_libraries(nosih_finetuner_jni PRIVATE ${log_lib})
endif()
