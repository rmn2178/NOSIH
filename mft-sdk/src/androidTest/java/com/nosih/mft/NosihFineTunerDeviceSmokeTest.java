package com.nosih.mft;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import java.io.File;
import java.io.FileWriter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * On-device instrumentation smoke suite for NOSIH {@code :mft-sdk} ({@link NosihFineTuner}).
 * Validates all 20 JNI entrypoints across native library loading, autograd training steps,
 * concurrent serialization, NSL1 checkpoint round-trips, autoregressive generation, iQOO 16
 * ({@code SM8975}) aware CPU topology/SIMD probing, thread affinity, and FP32/Q8_0 micro-benchmarks.
 */
@RunWith(AndroidJUnit4.class)
public final class NosihFineTunerDeviceSmokeTest {
    @Test
    public void nativeLibraryLoads() {
        String buildInfo = NosihFineTuner.buildInfo();
        assertTrue(buildInfo.contains("NosihFineTuner Android SDK JNI"));
    }

    @Test
    public void nativeSelfTestRunsOneTrainingStep() {
        Context context = ApplicationProvider.getApplicationContext();
        NosihFineTuner.SelfTestResult result = NosihFineTuner.selfTest(context.getFilesDir());
        assertTrue(Float.isFinite(result.loss));
        assertTrue(result.trainableTensorCount > 0);
        assertTrue(result.elapsedMillis >= 0.0);
    }

    @Test
    public void concurrentSelfTestsUseSerializedNativeRuntime() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<NosihFineTuner.SelfTestResult> first = workers.submit(
                    () -> NosihFineTuner.selfTest(context.getFilesDir()));
            Future<NosihFineTuner.SelfTestResult> second = workers.submit(
                    () -> NosihFineTuner.selfTest(context.getFilesDir()));
            assertTrue(Float.isFinite(first.get(30, TimeUnit.SECONDS).loss));
            assertTrue(Float.isFinite(second.get(30, TimeUnit.SECONDS).loss));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    public void fullClosedLoopLifecycleWorks() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File modelDir = new File(context.getFilesDir(), "mft_sdk_lifecycle_smoke");
        assertTrue(modelDir.exists() || modelDir.mkdirs());
        File configFile = new File(modelDir, "config.json");
        try (FileWriter writer = new FileWriter(configFile)) {
            writer.write("{\"model_type\":\"gpt2\",\"vocab_size\":16,\"n_positions\":16,\"n_embd\":8,\"n_layer\":1,\"n_head\":2}");
        }
        File ckptFile = new File(modelDir, "adapter.nsl1");

        try (NosihFineTuner session = NosihFineTuner.open(modelDir.getAbsolutePath(), false)) {
            session.loadTokenizer(modelDir.getAbsolutePath());
            int[] tokens = session.tokenize("hello nosih");
            assertNotNull(tokens);
            assertNotNull(session.detokenize(tokens));

            session.initLora(new NosihFineTuner.LoraConfig(2, 4.0f, 0.0f, 7L, new String[]{"q_proj", "v_proj"}));
            int trainableCount = session.trainableTensorCount();
            assertTrue(trainableCount > 0);

            session.createTrainer(NosihFineTuner.TrainerConfig.defaults());
            session.configurePowerMonitor(NosihFineTuner.PowerPolicyConfig.nosihNightDefaults());
            int sleepMs = session.suggestThrottleSleepMs(0L, 10.0, 20.0f, 45.0f);
            assertTrue(sleepMs > 0);

            int[] inputIds = new int[]{1, 2, 3, 4};
            float[] mask = new float[]{1.0f, 1.0f, 1.0f, 1.0f};
            int[] labels = new int[]{-100, 2, 3, 4};

            float evalBefore = session.evaluateLoss(inputIds, mask, labels, 1, 4, -100);
            assertTrue(Float.isFinite(evalBefore));

            NosihFineTuner.TrainStepResult step = session.trainStep(inputIds, mask, labels, 1, 4);
            assertTrue(Float.isFinite(step.loss));
            assertEquals(trainableCount, step.trainableTensorCount);

            int exported = session.exportTrainableCheckpoint(ckptFile);
            assertEquals(trainableCount, exported);
            int reloaded = session.loadTrainableCheckpoint(ckptFile);
            assertEquals(trainableCount, reloaded);

            NosihFineTuner.GenerationResult greedy = session.generateTokens(new int[]{1, 2}, 3, -1, 0.0f, 1.15f);
            assertEquals(3, greedy.tokenIds.length);
            assertTrue(greedy.tokensPerSecond > 0.0);

            NosihFineTuner.GenerationResult sampled = session.generateTokens(new int[]{1, 2}, 3, -1, 0.8f, 1.15f);
            assertEquals(3, sampled.tokenIds.length);
            assertTrue(sampled.tokensPerSecond > 0.0);

            // Idempotent close check
            session.close();
        }
    }

    @Test
    public void nativeHardwareProbeAndSimdMicrobenchWork() {
        NosihFineTuner.NativeCpuFeatureReport report = NosihFineTuner.probeNativeCpuFeatures();
        assertNotNull(report);
        assertTrue(report.onlineCores > 0);
        assertTrue(report.clusterCount >= 1);
        assertTrue(report.primeCoreIds.length > 0);
        assertTrue(report.preferredPerformanceCoreIds().length > 0);

        NosihFineTuner.pinCurrentThreadToBigCores(report.preferredPerformanceCoreIds());

        NosihFineTuner.SimdMicrobenchResult q8 = NosihFineTuner.runSimdGemmMicrobench(128, 20, true);
        assertTrue(Double.isFinite(q8.gflops) && q8.gflops > 0.0);
        assertTrue(Double.isFinite(q8.effectiveBandwidthGbPerSec) && q8.effectiveBandwidthGbPerSec > 0.0);

        NosihFineTuner.SimdMicrobenchResult fp32 = NosihFineTuner.runSimdGemmMicrobench(128, 20, false);
        assertTrue(Double.isFinite(fp32.gflops) && fp32.gflops > 0.0);
        assertTrue(Double.isFinite(fp32.effectiveBandwidthGbPerSec) && fp32.effectiveBandwidthGbPerSec > 0.0);
    }
}
