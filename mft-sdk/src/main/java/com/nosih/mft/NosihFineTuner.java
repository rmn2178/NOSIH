package com.nosih.mft;

import java.io.File;
import java.util.Arrays;

/**
 * Java-facing Android SDK for NOSIH's on-device C++17 LoRA fine-tuning &amp; inference engine
 * ({@code :mft-sdk}), built on the Apache-2.0 MobileFineTuner C++17 operator core with exact
 * 20/20 JNI export parity against {@code nosih_finetuner_jni.cpp}.
 *
 * <p>Supports the complete closed-loop on-device lifecycle in pure C++17 with zero network calls:
 * pretrained model loading, BPE/Gemma/HF tokenization, in-process autoregressive text generation
 * (greedy and top-k/top-p nucleus sampling), LoRA adapter training, no-grad holdout validation loss,
 * PowerMonitor thermal/battery throttling, portable NSL1 LoRA checkpoint export &amp; reload,
 * iQOO 16 ({@code SM8975} Snapdragon 8 Elite Extreme Gen 6, Oryon 2+3+3 @ 5.01 GHz) aware CPU
 * topology &amp; ARMv9 SIMD ISA probing ({@code NEON}/{@code FP16}/{@code DOTPROD}/{@code I8MM}/
 * {@code BF16}/{@code SVE}/{@code SVE2}), big-core thread affinity pinning, and vectorized
 * FP32/Q8_0 GEMM micro-benchmarking.</p>
 */
public final class NosihFineTuner implements AutoCloseable {
    private static final int MAX_LORA_RANK = 1024;
    private static final int MAX_BATCH_SIZE = 1024;
    private static final int MAX_SEQUENCE_LENGTH = 32768;
    private static final int MAX_NEW_TOKENS = 4096;
    private static final float MIN_TEMP_THRESHOLD_C = -20.0f;
    private static final float MAX_TEMP_THRESHOLD_C = 120.0f;
    private static final int MAX_CPU_SETSIZE = 1024;
    private static final int MIN_BENCH_DIM = 32;
    private static final int MAX_BENCH_DIM = 4096;
    private static final int MAX_BENCH_ITERATIONS = 100000;

    private static volatile boolean NATIVE_LOADED = false;

    static {
        try {
            System.loadLibrary("nosih_finetuner_jni");
            NATIVE_LOADED = true;
        } catch (UnsatisfiedLinkError ignored) {
            NATIVE_LOADED = false;
        }
    }

    public static boolean isNativeLibraryLoaded() {
        return NATIVE_LOADED;
    }

    private long nativeHandle;

    private NosihFineTuner(long nativeHandle) {
        if (nativeHandle <= 0L) {
            throw new IllegalStateException("Native NosihFineTuner session was not created");
        }
        this.nativeHandle = nativeHandle;
    }

    public static String buildInfo() {
        return nativeBuildInfo();
    }

    public static SelfTestResult selfTest(File workingDir) {
        if (workingDir == null) {
            throw new IllegalArgumentException("workingDir must not be null");
        }
        double[] result = nativeSelfTest(workingDir.getAbsolutePath());
        if (result == null || result.length < 3) {
            throw new IllegalStateException("Native selfTest returned invalid result");
        }
        return new SelfTestResult((float) result[0], (int) result[1], result[2]);
    }

    /**
     * Probes real Linux/Android CPU topology (prime/mid/big vs little core IDs via sysfs cpufreq,
     * including iQOO 16 SM8975 all-big tri-cluster 2+3+3 @ 5.01 GHz classification) and native
     * SIMD ISA capabilities (ARM64 NEON/FP16/DotProd/I8MM/BF16/SVE/SVE2 or x86_64 AVX2/FMA).
     */
    public static NativeCpuFeatureReport probeNativeCpuFeatures() {
        String json = nativeProbeNativeCpuFeatures();
        if (json == null || json.isEmpty()) {
            throw new IllegalStateException("Native probeNativeCpuFeatures returned empty JSON");
        }
        return NativeCpuFeatureReport.fromJson(json);
    }

    /**
     * Pins the calling inference or training worker thread to the specified CPU core IDs
     * using Linux {@code sched_setaffinity}. Returns {@code false} cleanly if the kernel
     * restricts thread affinity changes.
     */
    public static boolean pinCurrentThreadToBigCores(int[] coreIds) {
        if (coreIds == null || coreIds.length == 0) {
            throw new IllegalArgumentException("coreIds must not be null or empty");
        }
        if (coreIds.length > MAX_CPU_SETSIZE) {
            throw new IllegalArgumentException("coreIds length must not exceed " + MAX_CPU_SETSIZE);
        }
        for (int i = 0; i < coreIds.length; i++) {
            int id = coreIds[i];
            if (id < 0 || id >= MAX_CPU_SETSIZE) {
                throw new IllegalArgumentException(
                        "coreIds[" + i + "] must be in [0, " + (MAX_CPU_SETSIZE - 1) + "], got " + id
                );
            }
        }
        return nativePinCurrentThreadToBigCores(coreIds);
    }

    /**
     * Runs a native on-device vectorized GEMM/dot-product micro-benchmark (FP32 NEON/AVX2 or
     * symmetric Q8_0 int8xint8 mirroring LFM2.5-8B-A1B mobile decode matvec).
     */
    public static SimdMicrobenchResult runSimdGemmMicrobench(
            int dim,
            int iterations,
            boolean useQ8Quantized
    ) {
        if (dim < MIN_BENCH_DIM || dim > MAX_BENCH_DIM) {
            throw new IllegalArgumentException(
                    "dim must be in [" + MIN_BENCH_DIM + ", " + MAX_BENCH_DIM + "], got " + dim
            );
        }
        if (iterations < 1 || iterations > MAX_BENCH_ITERATIONS) {
            throw new IllegalArgumentException(
                    "iterations must be in [1, " + MAX_BENCH_ITERATIONS + "], got " + iterations
            );
        }
        String json = nativeRunSimdGemmMicrobench(dim, iterations, useQ8Quantized);
        if (json == null || json.isEmpty()) {
            throw new IllegalStateException("Native runSimdGemmMicrobench returned empty JSON");
        }
        return SimdMicrobenchResult.fromJson(json);
    }

    public static NosihFineTuner open(String modelDir) {
        return open(modelDir, true);
    }

    public static NosihFineTuner open(String modelDir, boolean loadWeights) {
        if (modelDir == null || modelDir.isEmpty()) {
            throw new IllegalArgumentException("modelDir must not be empty");
        }
        return new NosihFineTuner(nativeCreate(modelDir, loadWeights));
    }

    public synchronized void initLora(LoraConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config must not be null");
        }
        nativeInitLora(
                requireOpen(),
                config.rank,
                config.alpha,
                config.dropout,
                config.seed,
                config.targetModules
        );
    }

    public synchronized void createTrainer(TrainerConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config must not be null");
        }
        nativeCreateTrainer(
                requireOpen(),
                config.learningRate,
                config.weightDecay,
                config.maxGradNorm,
                config.ignoreIndex
        );
    }

    /** Configures the native C++ PowerMonitor for NOSIH thermal/battery throttling. */
    public synchronized void configurePowerMonitor(PowerPolicyConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config must not be null");
        }
        nativeConfigurePowerMonitor(
                requireOpen(),
                config.checkIntervalSteps,
                config.batteryThresholdPercent,
                config.tempThresholdCelsius,
                config.freqHighHz,
                config.freqLowHz
        );
    }

    /** Returns recommended inter-step sleep milliseconds from native PowerMonitor. */
    public synchronized int suggestThrottleSleepMs(
            long globalStep,
            double computeTimeMs,
            float batteryPercent,
            float cpuTempCelsius
    ) {
        if (globalStep < 0L) {
            throw new IllegalArgumentException("globalStep must be non-negative");
        }
        if (!Double.isFinite(computeTimeMs) || computeTimeMs < 0.0) {
            throw new IllegalArgumentException("computeTimeMs must be finite and non-negative");
        }
        return nativeSuggestThrottleSleepMs(
                requireOpen(),
                globalStep,
                computeTimeMs,
                batteryPercent,
                cpuTempCelsius
        );
    }

    /** Exports trainable LoRA adapter tensors to a portable NSL1 checkpoint file. */
    public synchronized int exportTrainableCheckpoint(File outputFile) {
        if (outputFile == null) {
            throw new IllegalArgumentException("outputFile must not be null");
        }
        return nativeExportTrainableCheckpoint(requireOpen(), outputFile.getAbsolutePath());
    }

    /** Loads a previously exported NSL1 LoRA checkpoint back into the live model's trainable tensors. */
    public synchronized int loadTrainableCheckpoint(File inputFile) {
        if (inputFile == null) {
            throw new IllegalArgumentException("inputFile must not be null");
        }
        return nativeLoadTrainableCheckpoint(requireOpen(), inputFile.getAbsolutePath());
    }

    /** Runs a no-grad forward pass to compute validation cross-entropy loss (for rollback protection). */
    public synchronized float evaluateLoss(
            int[] inputIds,
            float[] attentionMask,
            int[] labels,
            int batchSize,
            int sequenceLength,
            int ignoreIndex
    ) {
        int expected = validateBatchAndSeq(batchSize, sequenceLength);
        requireLength(inputIds, expected, "inputIds");
        requireLength(attentionMask, expected, "attentionMask");
        requireLength(labels, expected, "labels");
        return nativeEvaluateLoss(
                requireOpen(),
                inputIds,
                attentionMask,
                labels,
                batchSize,
                sequenceLength,
                ignoreIndex
        );
    }

    /** Executes in-process C++17 autoregressive decoding directly on the loaded model (+ active LoRA). */
    public synchronized GenerationResult generateTokens(
            int[] promptIds,
            int maxNewTokens,
            int eosTokenId,
            float temperature,
            float repetitionPenalty
    ) {
        if (promptIds == null || promptIds.length == 0 || promptIds.length > MAX_SEQUENCE_LENGTH) {
            throw new IllegalArgumentException("promptIds length must be in [1, " + MAX_SEQUENCE_LENGTH + "]");
        }
        if (maxNewTokens <= 0 || maxNewTokens > MAX_NEW_TOKENS) {
            throw new IllegalArgumentException("maxNewTokens must be in [1, " + MAX_NEW_TOKENS + "]");
        }
        if (!Float.isFinite(temperature) || temperature < 0.0f) {
            throw new IllegalArgumentException("temperature must be finite and non-negative");
        }
        if (!Float.isFinite(repetitionPenalty) || repetitionPenalty <= 0.0f) {
            throw new IllegalArgumentException("repetitionPenalty must be finite and positive");
        }
        double[] packed = nativeGenerateTokens(
                requireOpen(),
                promptIds,
                maxNewTokens,
                eosTokenId,
                temperature,
                repetitionPenalty
        );
        if (packed == null || packed.length < 3) {
            throw new IllegalStateException("Native generateTokens returned invalid result");
        }
        double ttftMs = packed[0];
        double totalMs = packed[1];
        double tokensPerSecond = packed[2];
        int[] tokens = new int[packed.length - 3];
        for (int i = 0; i < tokens.length; i++) {
            tokens[i] = (int) packed[i + 3];
        }
        return new GenerationResult(tokens, ttftMs, totalMs, tokensPerSecond);
    }

    /** Loads the model directory's native pretrained tokenizer (Gemma / Qwen / GPT-2 / HF BPE). */
    public synchronized boolean loadTokenizer(String modelDir) {
        if (modelDir == null || modelDir.isEmpty()) {
            throw new IllegalArgumentException("modelDir must not be empty");
        }
        return nativeLoadTokenizer(requireOpen(), modelDir);
    }

    /** Encodes UTF-8 text into token IDs using the loaded native C++ tokenizer. */
    public synchronized int[] tokenize(String text) {
        int[] ids = nativeTokenize(requireOpen(), text == null ? "" : text);
        return ids == null ? new int[0] : ids;
    }

    /** Decodes token IDs back into UTF-8 text using the loaded native C++ tokenizer. */
    public synchronized String detokenize(int[] tokenIds) {
        String decoded = nativeDetokenize(requireOpen(), tokenIds == null ? new int[0] : tokenIds);
        return decoded == null ? "" : decoded;
    }

    public synchronized TrainStepResult trainStep(
            int[] inputIds,
            float[] attentionMask,
            int[] labels,
            int batchSize,
            int sequenceLength
    ) {
        int expected = validateBatchAndSeq(batchSize, sequenceLength);
        requireLength(inputIds, expected, "inputIds");
        requireLength(attentionMask, expected, "attentionMask");
        requireLength(labels, expected, "labels");

        double[] result = nativeTrainStep(
                requireOpen(),
                inputIds,
                attentionMask,
                labels,
                batchSize,
                sequenceLength
        );
        if (result == null || result.length < 2) {
            throw new IllegalStateException("Native trainStep returned invalid result");
        }
        return new TrainStepResult((float) result[0], (int) result[1]);
    }

    public synchronized int trainableTensorCount() {
        return nativeTrainableTensorCount(requireOpen());
    }

    @Override
    public synchronized void close() {
        long handle = nativeHandle;
        nativeHandle = 0L;
        if (handle > 0L) {
            nativeClose(handle);
        }
    }

    private long requireOpen() {
        if (nativeHandle <= 0L) {
            throw new IllegalStateException("NosihFineTuner session is closed");
        }
        return nativeHandle;
    }

    private static int validateBatchAndSeq(int batchSize, int sequenceLength) {
        if (batchSize <= 0 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("batchSize must be in [1, " + MAX_BATCH_SIZE + "]");
        }
        if (sequenceLength <= 1 || sequenceLength > MAX_SEQUENCE_LENGTH) {
            throw new IllegalArgumentException("sequenceLength must be in [2, " + MAX_SEQUENCE_LENGTH + "]");
        }
        long expected = (long) batchSize * (long) sequenceLength;
        if (expected > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("batchSize * sequenceLength exceeds array size limit");
        }
        return (int) expected;
    }

    private static void requireLength(Object array, int expected, String name) {
        if (array == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        int length;
        if (array instanceof int[]) {
            length = ((int[]) array).length;
        } else if (array instanceof float[]) {
            length = ((float[]) array).length;
        } else {
            throw new IllegalArgumentException(name + " has unsupported array type");
        }
        if (length != expected) {
            throw new IllegalArgumentException(
                    name + " length must be " + expected + ", got " + length
            );
        }
    }

    // Minimal zero-dependency JSON field extractors for structured native hardware reports.
    private static int findJsonValueStartOrNegative(String json, String key) {
        if (json == null || key == null) {
            return -1;
        }
        String token = "\"" + key + "\"";
        int from = 0;
        while (from < json.length()) {
            int idx = json.indexOf(token, from);
            if (idx < 0) {
                return -1;
            }
            if (idx > 0 && json.charAt(idx - 1) == '\\') {
                from = idx + token.length();
                continue;
            }
            int pos = idx + token.length();
            while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) {
                pos++;
            }
            if (pos < json.length() && json.charAt(pos) == ':') {
                pos++;
                while (pos < json.length() && Character.isWhitespace(json.charAt(pos))) {
                    pos++;
                }
                return pos < json.length() ? pos : -1;
            }
            from = idx + token.length();
        }
        return -1;
    }

    private static int findJsonValueStart(String json, String key) {
        int pos = findJsonValueStartOrNegative(json, key);
        if (pos < 0) {
            throw new IllegalStateException("Missing or malformed JSON field: " + key);
        }
        return pos;
    }

    private static String extractJsonString(String json, String key) {
        int pos = findJsonValueStart(json, key);
        if (json.charAt(pos) != '"') {
            throw new IllegalStateException("Expected JSON string for field: " + key);
        }
        StringBuilder sb = new StringBuilder();
        pos++;
        while (pos < json.length()) {
            char c = json.charAt(pos++);
            if (c == '\\' && pos < json.length()) {
                sb.append(json.charAt(pos++));
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        throw new IllegalStateException("Unterminated JSON string for field: " + key);
    }

    private static String extractJsonRawToken(String json, String key) {
        int start = findJsonValueStart(json, key);
        int end = start;
        while (end < json.length()) {
            char c = json.charAt(end);
            if (c == ',' || c == '}' || c == ']' || Character.isWhitespace(c)) {
                break;
            }
            end++;
        }
        if (end == start) {
            throw new IllegalStateException("Empty JSON token for field: " + key);
        }
        return json.substring(start, end);
    }

    private static boolean extractJsonBoolean(String json, String key) {
        String raw = extractJsonRawToken(json, key);
        if ("true".equals(raw)) {
            return true;
        }
        if ("false".equals(raw)) {
            return false;
        }
        throw new IllegalStateException("Expected JSON boolean for field " + key + ", got: " + raw);
    }

    private static long extractJsonLong(String json, String key) {
        String raw = extractJsonRawToken(json, key);
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Expected JSON integer for field " + key + ", got: " + raw, e);
        }
    }

    private static double extractJsonDouble(String json, String key) {
        String raw = extractJsonRawToken(json, key);
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Expected JSON number for field " + key + ", got: " + raw, e);
        }
    }

    private static int[] extractJsonIntArray(String json, String key) {
        int pos = findJsonValueStart(json, key);
        if (json.charAt(pos) != '[') {
            throw new IllegalStateException("Expected JSON array for field: " + key);
        }
        int end = json.indexOf(']', pos + 1);
        if (end < 0) {
            throw new IllegalStateException("Unterminated JSON array for field: " + key);
        }
        String inner = json.substring(pos + 1, end).trim();
        if (inner.isEmpty()) {
            return new int[0];
        }
        String[] parts = inner.split(",");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                throw new IllegalStateException("Invalid integer in JSON array " + key + ": " + parts[i], e);
            }
        }
        return out;
    }

    private static boolean hasJsonField(String json, String key) {
        return findJsonValueStartOrNegative(json, key) >= 0;
    }

    private static String extractJsonStringOrDefault(String json, String key, String defaultValue) {
        return hasJsonField(json, key) ? extractJsonString(json, key) : defaultValue;
    }

    private static boolean extractJsonBooleanOrDefault(String json, String key, boolean defaultValue) {
        return hasJsonField(json, key) ? extractJsonBoolean(json, key) : defaultValue;
    }

    private static long extractJsonLongOrDefault(String json, String key, long defaultValue) {
        return hasJsonField(json, key) ? extractJsonLong(json, key) : defaultValue;
    }

    private static int[] extractJsonIntArrayOrDefault(String json, String key, int[] defaultValue) {
        return hasJsonField(json, key) ? extractJsonIntArray(json, key) : defaultValue;
    }

    private static native String nativeBuildInfo();
    private static native double[] nativeSelfTest(String workingDir);
    private static native long nativeCreate(String modelDir, boolean loadWeights);
    private static native void nativeInitLora(
            long handle,
            int rank,
            float alpha,
            float dropout,
            long seed,
            String[] targetModules
    );
    private static native void nativeCreateTrainer(
            long handle,
            float learningRate,
            float weightDecay,
            float maxGradNorm,
            int ignoreIndex
    );
    private static native void nativeConfigurePowerMonitor(
            long handle,
            int checkIntervalSteps,
            float batteryThreshold,
            float tempThreshold,
            float freqHigh,
            float freqLow
    );
    private static native int nativeSuggestThrottleSleepMs(
            long handle,
            long globalStep,
            double computeTimeMs,
            float batteryPercent,
            float cpuTempC
    );
    private static native int nativeExportTrainableCheckpoint(long handle, String outputPath);
    private static native int nativeLoadTrainableCheckpoint(long handle, String inputPath);
    private static native float nativeEvaluateLoss(
            long handle,
            int[] inputIds,
            float[] attentionMask,
            int[] labels,
            int batchSize,
            int sequenceLength,
            int ignoreIndex
    );
    private static native double[] nativeGenerateTokens(
            long handle,
            int[] promptIds,
            int maxNewTokens,
            int eosTokenId,
            float temperature,
            float repetitionPenalty
    );
    private static native boolean nativeLoadTokenizer(long handle, String modelDir);
    private static native int[] nativeTokenize(long handle, String text);
    private static native String nativeDetokenize(long handle, int[] tokenIds);
    private static native double[] nativeTrainStep(
            long handle,
            int[] inputIds,
            float[] attentionMask,
            int[] labels,
            int batchSize,
            int sequenceLength
    );
    private static native int nativeTrainableTensorCount(long handle);
    private static native void nativeClose(long handle);
    private static native String nativeProbeNativeCpuFeatures();
    private static native boolean nativePinCurrentThreadToBigCores(int[] coreIds);
    private static native String nativeRunSimdGemmMicrobench(
            int dim,
            int iterations,
            boolean useQ8Quantized
    );

    public static final class NativeCpuFeatureReport {
        public final String arch;
        public final int onlineCores;
        public final int configuredCores;
        public final boolean heterogeneousTopology;
        public final boolean cpufreqAvailable;
        public final long maxFreqKhz;
        public final long minFreqKhz;
        public final int[] primeCoreIds;
        public final int[] midCoreIds;
        public final int[] bigCoreIds;
        public final int[] littleCoreIds;
        public final int clusterCount;
        public final String clusterPattern;
        public final boolean allBigArchitecture;
        public final boolean triCluster;
        public final String topologyClass;
        public final String socHint;
        public final boolean hasNeon;
        public final boolean hasFp16;
        public final boolean hasDotProd;
        public final boolean hasI8mm;
        public final boolean hasBf16;
        public final boolean hasSve;
        public final boolean hasSve2;
        public final boolean hasAvx2;
        public final boolean hasFma;
        public final String simdBackend;
        public final String rawJson;

        public NativeCpuFeatureReport(
                String arch,
                int onlineCores,
                int configuredCores,
                boolean heterogeneousTopology,
                boolean cpufreqAvailable,
                long maxFreqKhz,
                long minFreqKhz,
                int[] primeCoreIds,
                int[] bigCoreIds,
                int[] littleCoreIds,
                boolean hasNeon,
                boolean hasFp16,
                boolean hasDotProd,
                boolean hasI8mm,
                boolean hasBf16,
                boolean hasSve2,
                boolean hasAvx2,
                boolean hasFma,
                String simdBackend,
                String rawJson
        ) {
            this(
                    arch,
                    onlineCores,
                    configuredCores,
                    heterogeneousTopology,
                    cpufreqAvailable,
                    maxFreqKhz,
                    minFreqKhz,
                    primeCoreIds,
                    new int[0],
                    bigCoreIds,
                    littleCoreIds,
                    heterogeneousTopology ? 2 : 1,
                    String.valueOf(onlineCores),
                    false,
                    false,
                    heterogeneousTopology ? "heterogeneous" : "homogeneous",
                    "UNKNOWN",
                    hasNeon,
                    hasFp16,
                    hasDotProd,
                    hasI8mm,
                    hasBf16,
                    hasSve2,
                    hasSve2,
                    hasAvx2,
                    hasFma,
                    simdBackend,
                    rawJson
            );
        }

        public NativeCpuFeatureReport(
                String arch,
                int onlineCores,
                int configuredCores,
                boolean heterogeneousTopology,
                boolean cpufreqAvailable,
                long maxFreqKhz,
                long minFreqKhz,
                int[] primeCoreIds,
                int[] midCoreIds,
                int[] bigCoreIds,
                int[] littleCoreIds,
                int clusterCount,
                String clusterPattern,
                boolean allBigArchitecture,
                boolean triCluster,
                String topologyClass,
                String socHint,
                boolean hasNeon,
                boolean hasFp16,
                boolean hasDotProd,
                boolean hasI8mm,
                boolean hasBf16,
                boolean hasSve,
                boolean hasSve2,
                boolean hasAvx2,
                boolean hasFma,
                String simdBackend,
                String rawJson
        ) {
            if (arch == null || arch.isEmpty()) {
                throw new IllegalArgumentException("arch must not be null or empty");
            }
            if (onlineCores <= 0 || configuredCores <= 0) {
                throw new IllegalArgumentException("onlineCores and configuredCores must be positive");
            }
            if (maxFreqKhz < 0L || minFreqKhz < 0L) {
                throw new IllegalArgumentException("frequencies must be non-negative");
            }
            if (clusterCount <= 0) {
                throw new IllegalArgumentException("clusterCount must be positive");
            }
            if (simdBackend == null || simdBackend.isEmpty()) {
                throw new IllegalArgumentException("simdBackend must not be null or empty");
            }
            this.arch = arch;
            this.onlineCores = onlineCores;
            this.configuredCores = configuredCores;
            this.heterogeneousTopology = heterogeneousTopology;
            this.cpufreqAvailable = cpufreqAvailable;
            this.maxFreqKhz = maxFreqKhz;
            this.minFreqKhz = minFreqKhz;
            this.primeCoreIds = primeCoreIds == null ? new int[0] : Arrays.copyOf(primeCoreIds, primeCoreIds.length);
            this.midCoreIds = midCoreIds == null ? new int[0] : Arrays.copyOf(midCoreIds, midCoreIds.length);
            this.bigCoreIds = bigCoreIds == null ? new int[0] : Arrays.copyOf(bigCoreIds, bigCoreIds.length);
            this.littleCoreIds = littleCoreIds == null ? new int[0] : Arrays.copyOf(littleCoreIds, littleCoreIds.length);
            this.clusterCount = clusterCount;
            this.clusterPattern = clusterPattern == null || clusterPattern.isEmpty()
                    ? String.valueOf(onlineCores) : clusterPattern;
            this.allBigArchitecture = allBigArchitecture;
            this.triCluster = triCluster;
            this.topologyClass = topologyClass == null || topologyClass.isEmpty()
                    ? (heterogeneousTopology ? "heterogeneous" : "homogeneous") : topologyClass;
            this.socHint = socHint == null || socHint.isEmpty() ? "UNKNOWN" : socHint;
            this.hasNeon = hasNeon;
            this.hasFp16 = hasFp16;
            this.hasDotProd = hasDotProd;
            this.hasI8mm = hasI8mm;
            this.hasBf16 = hasBf16;
            this.hasSve = hasSve;
            this.hasSve2 = hasSve2;
            this.hasAvx2 = hasAvx2;
            this.hasFma = hasFma;
            this.simdBackend = simdBackend;
            this.rawJson = rawJson == null ? "" : rawJson;
        }

        /** Returns the recommended performance/big core IDs for thread pinning. */
        public int[] preferredPerformanceCoreIds() {
            if (bigCoreIds.length > 0) {
                return Arrays.copyOf(bigCoreIds, bigCoreIds.length);
            }
            return Arrays.copyOf(primeCoreIds, primeCoreIds.length);
        }

        public static NativeCpuFeatureReport fromJson(String json) {
            if (json == null || json.isEmpty()) {
                throw new IllegalArgumentException("json must not be null or empty");
            }
            int online = (int) extractJsonLong(json, "onlineCores");
            boolean hetero = extractJsonBoolean(json, "heterogeneousTopology");
            boolean sve2 = extractJsonBoolean(json, "sve2");
            return new NativeCpuFeatureReport(
                    extractJsonString(json, "arch"),
                    online,
                    (int) extractJsonLong(json, "configuredCores"),
                    hetero,
                    extractJsonBoolean(json, "cpufreqAvailable"),
                    extractJsonLong(json, "maxFreqKhz"),
                    extractJsonLong(json, "minFreqKhz"),
                    extractJsonIntArray(json, "primeCoreIds"),
                    extractJsonIntArrayOrDefault(json, "midCoreIds", new int[0]),
                    extractJsonIntArray(json, "bigCoreIds"),
                    extractJsonIntArray(json, "littleCoreIds"),
                    (int) extractJsonLongOrDefault(json, "clusterCount", hetero ? 2L : 1L),
                    extractJsonStringOrDefault(json, "clusterPattern", String.valueOf(online)),
                    extractJsonBooleanOrDefault(json, "allBigArchitecture", false),
                    extractJsonBooleanOrDefault(json, "triCluster", false),
                    extractJsonStringOrDefault(json, "topologyClass", hetero ? "heterogeneous" : "homogeneous"),
                    extractJsonStringOrDefault(json, "socHint", "UNKNOWN"),
                    extractJsonBoolean(json, "neon"),
                    extractJsonBoolean(json, "fp16"),
                    extractJsonBoolean(json, "dotProd"),
                    extractJsonBoolean(json, "i8mm"),
                    extractJsonBoolean(json, "bf16"),
                    extractJsonBooleanOrDefault(json, "sve", sve2),
                    sve2,
                    extractJsonBoolean(json, "avx2"),
                    extractJsonBoolean(json, "fma"),
                    extractJsonString(json, "simdBackend"),
                    json
            );
        }

        @Override
        public String toString() {
            return "NativeCpuFeatureReport{"
                    + "arch='" + arch + '\''
                    + ", onlineCores=" + onlineCores
                    + ", heterogeneousTopology=" + heterogeneousTopology
                    + ", clusterCount=" + clusterCount
                    + ", clusterPattern='" + clusterPattern + '\''
                    + ", allBigArchitecture=" + allBigArchitecture
                    + ", topologyClass='" + topologyClass + '\''
                    + ", socHint='" + socHint + '\''
                    + ", primeCoreIds=" + Arrays.toString(primeCoreIds)
                    + ", midCoreIds=" + Arrays.toString(midCoreIds)
                    + ", bigCoreIds=" + Arrays.toString(bigCoreIds)
                    + ", littleCoreIds=" + Arrays.toString(littleCoreIds)
                    + ", hasSve=" + hasSve
                    + ", hasSve2=" + hasSve2
                    + ", simdBackend='" + simdBackend + '\''
                    + '}';
        }
    }

    public static final class SimdMicrobenchResult {
        public final int dim;
        public final int iterations;
        public final boolean useQ8Quantized;
        public final double gflops;
        public final double effectiveBandwidthGbPerSec;
        public final double elapsedMs;
        public final String simdBackend;
        public final double estimatedMoeDecodeTokPerSec;
        public final String rawJson;

        public SimdMicrobenchResult(
                int dim,
                int iterations,
                boolean useQ8Quantized,
                double gflops,
                double effectiveBandwidthGbPerSec,
                double elapsedMs,
                String simdBackend,
                double estimatedMoeDecodeTokPerSec,
                String rawJson
        ) {
            if (dim < MIN_BENCH_DIM || dim > MAX_BENCH_DIM) {
                throw new IllegalArgumentException("dim out of range: " + dim);
            }
            if (iterations < 1 || iterations > MAX_BENCH_ITERATIONS) {
                throw new IllegalArgumentException("iterations out of range: " + iterations);
            }
            if (!Double.isFinite(gflops) || gflops < 0.0) {
                throw new IllegalArgumentException("gflops must be finite and non-negative");
            }
            if (!Double.isFinite(effectiveBandwidthGbPerSec) || effectiveBandwidthGbPerSec < 0.0) {
                throw new IllegalArgumentException("effectiveBandwidthGbPerSec must be finite and non-negative");
            }
            if (!Double.isFinite(elapsedMs) || elapsedMs < 0.0) {
                throw new IllegalArgumentException("elapsedMs must be finite and non-negative");
            }
            if (simdBackend == null || simdBackend.isEmpty()) {
                throw new IllegalArgumentException("simdBackend must not be null or empty");
            }
            if (!Double.isFinite(estimatedMoeDecodeTokPerSec) || estimatedMoeDecodeTokPerSec < 0.0) {
                throw new IllegalArgumentException("estimatedMoeDecodeTokPerSec must be finite and non-negative");
            }
            this.dim = dim;
            this.iterations = iterations;
            this.useQ8Quantized = useQ8Quantized;
            this.gflops = gflops;
            this.effectiveBandwidthGbPerSec = effectiveBandwidthGbPerSec;
            this.elapsedMs = elapsedMs;
            this.simdBackend = simdBackend;
            this.estimatedMoeDecodeTokPerSec = estimatedMoeDecodeTokPerSec;
            this.rawJson = rawJson == null ? "" : rawJson;
        }

        public static SimdMicrobenchResult fromJson(String json) {
            if (json == null || json.isEmpty()) {
                throw new IllegalArgumentException("json must not be null or empty");
            }
            return new SimdMicrobenchResult(
                    (int) extractJsonLong(json, "dim"),
                    (int) extractJsonLong(json, "iterations"),
                    extractJsonBoolean(json, "quantizedQ8"),
                    extractJsonDouble(json, "gflops"),
                    extractJsonDouble(json, "effectiveBandwidthGbPerSec"),
                    extractJsonDouble(json, "elapsedMs"),
                    extractJsonString(json, "simdBackend"),
                    extractJsonDouble(json, "estimatedMoeDecodeTokPerSec"),
                    json
            );
        }

        @Override
        public String toString() {
            return "SimdMicrobenchResult{"
                    + "dim=" + dim
                    + ", iterations=" + iterations
                    + ", useQ8Quantized=" + useQ8Quantized
                    + ", gflops=" + gflops
                    + ", effectiveBandwidthGbPerSec=" + effectiveBandwidthGbPerSec
                    + ", elapsedMs=" + elapsedMs
                    + ", simdBackend='" + simdBackend + '\''
                    + ", estimatedMoeDecodeTokPerSec=" + estimatedMoeDecodeTokPerSec
                    + '}';
        }
    }

    public static final class GenerationResult {
        public final int[] tokenIds;
        public final double ttftMillis;
        public final double totalMillis;
        public final double tokensPerSecond;

        private GenerationResult(int[] tokenIds, double ttftMillis, double totalMillis, double tokensPerSecond) {
            this.tokenIds = tokenIds;
            this.ttftMillis = ttftMillis;
            this.totalMillis = totalMillis;
            this.tokensPerSecond = tokensPerSecond;
        }
    }

    public static final class PowerPolicyConfig {
        public final int checkIntervalSteps;
        public final float batteryThresholdPercent;
        public final float tempThresholdCelsius;
        public final float freqHighHz;
        public final float freqLowHz;

        public PowerPolicyConfig(
                int checkIntervalSteps,
                float batteryThresholdPercent,
                float tempThresholdCelsius,
                float freqHighHz,
                float freqLowHz
        ) {
            if (checkIntervalSteps < 0) {
                throw new IllegalArgumentException("checkIntervalSteps must be non-negative");
            }
            if (!Float.isFinite(batteryThresholdPercent)
                    || batteryThresholdPercent < 0.0f
                    || batteryThresholdPercent > 100.0f) {
                throw new IllegalArgumentException("batteryThresholdPercent must be finite and in [0, 100]");
            }
            if (!Float.isFinite(tempThresholdCelsius)
                    || tempThresholdCelsius < MIN_TEMP_THRESHOLD_C
                    || tempThresholdCelsius > MAX_TEMP_THRESHOLD_C) {
                throw new IllegalArgumentException("tempThresholdCelsius must be finite and in [-20, 120]");
            }
            if (!Float.isFinite(freqHighHz) || freqHighHz <= 0.0f) {
                throw new IllegalArgumentException("freqHighHz must be finite and positive");
            }
            if (!Float.isFinite(freqLowHz) || freqLowHz <= 0.0f) {
                throw new IllegalArgumentException("freqLowHz must be finite and positive");
            }
            if (freqLowHz > freqHighHz) {
                throw new IllegalArgumentException("freqLowHz must not exceed freqHighHz");
            }
            this.checkIntervalSteps = checkIntervalSteps;
            this.batteryThresholdPercent = batteryThresholdPercent;
            this.tempThresholdCelsius = tempThresholdCelsius;
            this.freqHighHz = freqHighHz;
            this.freqLowHz = freqLowHz;
        }

        public static PowerPolicyConfig nosihNightDefaults() {
            return new PowerPolicyConfig(2, 30.0f, 40.0f, 2.0f, 0.5f);
        }
    }

    public static final class LoraConfig {
        public final int rank;
        public final float alpha;
        public final float dropout;
        public final long seed;
        public final String[] targetModules;

        public LoraConfig(int rank, float alpha, float dropout, long seed, String[] targetModules) {
            if (rank <= 0 || rank > MAX_LORA_RANK) {
                throw new IllegalArgumentException("rank must be in [1, " + MAX_LORA_RANK + "]");
            }
            if (!Float.isFinite(alpha) || alpha <= 0.0f) {
                throw new IllegalArgumentException("alpha must be finite and positive");
            }
            if (!Float.isFinite(dropout) || dropout < 0.0f || dropout >= 1.0f) {
                throw new IllegalArgumentException("dropout must be finite and in [0, 1)");
            }
            this.rank = rank;
            this.alpha = alpha;
            this.dropout = dropout;
            this.seed = seed;
            this.targetModules = targetModules == null
                    ? new String[0]
                    : Arrays.copyOf(targetModules, targetModules.length);
        }

        public static LoraConfig attentionQkvo() {
            return new LoraConfig(8, 16.0f, 0.05f, 42L, new String[]{"q_proj", "k_proj", "v_proj", "o_proj"});
        }
    }

    public static final class TrainerConfig {
        public final float learningRate;
        public final float weightDecay;
        public final float maxGradNorm;
        public final int ignoreIndex;

        public TrainerConfig(float learningRate, float weightDecay, float maxGradNorm, int ignoreIndex) {
            if (!Float.isFinite(learningRate) || learningRate <= 0.0f) {
                throw new IllegalArgumentException("learningRate must be finite and positive");
            }
            if (!Float.isFinite(weightDecay) || weightDecay < 0.0f) {
                throw new IllegalArgumentException("weightDecay must be finite and non-negative");
            }
            if (!Float.isFinite(maxGradNorm) || maxGradNorm <= 0.0f) {
                throw new IllegalArgumentException("maxGradNorm must be finite and positive");
            }
            this.learningRate = learningRate;
            this.weightDecay = weightDecay;
            this.maxGradNorm = maxGradNorm;
            this.ignoreIndex = ignoreIndex;
        }

        public static TrainerConfig defaults() {
            return new TrainerConfig(2e-4f, 0.0f, 1.0f, -100);
        }
    }

    public static final class TrainStepResult {
        public final float loss;
        public final int trainableTensorCount;

        private TrainStepResult(float loss, int trainableTensorCount) {
            this.loss = loss;
            this.trainableTensorCount = trainableTensorCount;
        }
    }

    public static final class SelfTestResult {
        public final float loss;
        public final int trainableTensorCount;
        public final double elapsedMillis;

        private SelfTestResult(float loss, int trainableTensorCount, double elapsedMillis) {
            this.loss = loss;
            this.trainableTensorCount = trainableTensorCount;
            this.elapsedMillis = elapsedMillis;
        }
    }
}
