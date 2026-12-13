package com.nosih.engine.voice.ondevice

import android.os.Build
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineDolphinModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.nosih.engine.nosih.NosihAgentBridge
import com.nosih.engine.voice.Wav
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * sherpa-onnx 离线识别器(`OfflineRecognizer`,随 APK 的 AAR,只带 arm64-v8a)。
 * 清单里的 `family` 决定配哪种模型配置,文件按 `role` 填进配置;再接一种 sherpa-onnx 已支持的模型,
 * 在 [FAMILIES] 和 [modelConfig] 里各加一个分支。
 *
 * 线程与执行后端协作:
 * - 当本机 LLM 常驻内存([NosihAgentBridge.isLocalLlmResident])时,自动将 ASR 线程压低到
 *   `min(2, max(1, cores / 4))`,避免与 LFM2.5 解码抢占大核。
 * - 通过 [resolveOptimalAsrProvider] 优先在具备完整 NNAPI 算子支持的 arm64 SoC
 *   (含 Qualcomm Snapdragon 旗舰如 `SM8975` / iQOO 16、MediaTek Dimensity、Google Tensor、Samsung Exynos)
 *   上启用 `"nnapi"`,并在原生会话初始化失败时安全回落到 `"cpu"`,防止缺少 NNAPI 算子覆盖的机型崩溃。
 */
class SherpaOnnxBackend : OnDeviceSttBackend {
    override val id = ID

    override fun supports(family: String) = family in FAMILIES

    override fun abiSupported() = ABI in Build.SUPPORTED_ABIS

    override fun load(pack: InstalledVoicePack, options: EngineOptions): OnDeviceSttEngine {
        if (!abiSupported()) throw OnDeviceSttException(OnDeviceSttException.Kind.Unsupported, "sherpa-onnx needs $ABI")
        pack.entry.files.map { File(pack.dir, it.name) }.firstOrNull { !it.isFile }?.let {
            throw OnDeviceSttException(OnDeviceSttException.Kind.Missing, "voice pack ${pack.entry.id} is missing ${it.name}")
        }
        val preferredProvider = if (options.provider == EngineOptions.PROVIDER_CPU) {
            resolveOptimalAsrProvider(family = pack.entry.family)
        } else {
            options.provider
        }
        val tunedOptions = options.copy(
            threads = effectiveThreadCount(options.threads),
            provider = preferredProvider,
        )
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = Wav.RATE, featureDim = 80),
            modelConfig = modelConfig(pack, tunedOptions),
        )
        val (recognizer, activeConfig) = if (tunedOptions.provider != EngineOptions.PROVIDER_CPU) {
            try {
                OfflineRecognizer(assetManager = null, config = config) to config
            } catch (e: OutOfMemoryError) {
                throw e
            } catch (e: UnsatisfiedLinkError) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Sherpa-ONNX provider '${tunedOptions.provider}' failed for ${pack.entry.id}; falling back to cpu", t)
                val cpuConfig = config.copy(
                    modelConfig = modelConfig(pack, tunedOptions.copy(provider = EngineOptions.PROVIDER_CPU)),
                )
                OfflineRecognizer(assetManager = null, config = cpuConfig) to cpuConfig
            }
        } else {
            OfflineRecognizer(assetManager = null, config = config) to config
        }
        // 原生侧拿不到模型时只返回空指针(require 抛 IllegalArgumentException),交给 OnDeviceEngines 记成文件损坏
        return Engine(recognizer, activeConfig, pack.entry.family)
    }

    /** 一个加载好的识别器。解码和释放互斥:不会在解码途中释放原生对象。 */
    private class Engine(
        private val recognizer: OfflineRecognizer,
        private val config: OfflineRecognizerConfig,
        private val family: String,
    ) : OnDeviceSttEngine {
        private val lock = Any()
        private var closed = false
        private var senseVoiceLanguage = config.modelConfig.senseVoice.language

        override suspend fun transcribe(pcm: ShortArray, language: String?): String =
            withContext(Dispatchers.Default) { synchronized(lock) { decode(pcm, language.orEmpty()) } }

        private fun decode(pcm: ShortArray, language: String): String {
            if (closed) throw OnDeviceSttException(OnDeviceSttException.Kind.Missing, "recognizer released")
            if (pcm.isEmpty()) return "" 
            // SenseVoice 的语言只在识别器配置里(解码时读),换语言要改配置;空串是自动
            if (family == SENSE_VOICE && language != senseVoiceLanguage) {
                recognizer.setConfig(
                    config.copy(modelConfig = config.modelConfig.copy(senseVoice = config.modelConfig.senseVoice.copy(language = language))),
                )
                senseVoiceLanguage = language
            }
            val stream = recognizer.createStream()
            try {
                if (family == WHISPER) {
                    // Whisper 每段单独指定语言,空串是自动;默认上限每秒音频 6 个 token,语速快时会截断,放宽到 25
                    stream.setOption("language", language)
                    stream.setOption("max_tokens_per_second", "25")
                }
                stream.acceptWaveform(toFloat(pcm), Wav.RATE)
                recognizer.decode(stream)
                return recognizer.getResult(stream).text.trim()
            } finally {
                runCatching { stream.release() }
            }
        }

        override fun close() = synchronized(lock) {
            if (!closed) {
                closed = true
                runCatching { recognizer.release() }
            }
        }
    }

    companion object {
        const val ID = "sherpa-onnx"
        private const val TAG = "SherpaOnnxBackend"
        private const val ABI = "arm64-v8a"
        private const val SENSE_VOICE = "sense_voice"
        private const val WHISPER = "whisper"
        private const val DOLPHIN = "dolphin"
        private val FAMILIES = setOf(SENSE_VOICE, WHISPER, DOLPHIN)
        private val NNAPI_SAFE_FAMILIES = setOf(SENSE_VOICE, DOLPHIN)
        private val MEDIATEK_HW_REGEX = Regex("\\bmt\\d+")

        /**
         * Resolves effective Sherpa-ONNX thread count without starving a resident local LLM.
         * When [llmResident] is true, caps threads to `min(2, max(1, cores / 4))`.
         */
        fun effectiveThreadCount(
            requestedThreads: Int,
            llmResident: Boolean = NosihAgentBridge.isLocalLlmResident(),
            availableCores: Int = Runtime.getRuntime().availableProcessors(),
        ): Int {
            val requested = requestedThreads.coerceAtLeast(1)
            return if (llmResident) {
                minOf(requested, EngineOptions.optimalThreadCount(availableCores = availableCores, llmResident = true))
            } else {
                requested
            }
        }

        /**
         * Safely selects `"nnapi"` vs `"cpu"` for offline Sherpa-ONNX ASR.
         *
         * Only opts into `"nnapi"` on arm64-v8a Android 11+ (API 30+) non-emulator hardware with
         * NPU/NNAPI-capable SoCs and CTC/non-autoregressive model families ([SENSE_VOICE], [DOLPHIN]);
         * falls back cleanly to `"cpu"` everywhere else and on any initialization error in [load].
         */
        fun resolveOptimalAsrProvider(
            family: String = SENSE_VOICE,
            sdkInt: Int = runCatching { Build.VERSION.SDK_INT }.getOrDefault(0),
            supportedAbis: Array<String> = runCatching { Build.SUPPORTED_ABIS ?: emptyArray() }.getOrDefault(emptyArray()),
            hardware: String = runCatching { Build.HARDWARE.orEmpty() }.getOrDefault(""),
            socManufacturer: String = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MANUFACTURER.orEmpty() else ""
            }.getOrDefault(""),
            fingerprint: String = runCatching { Build.FINGERPRINT.orEmpty() }.getOrDefault(""),
            activeBackendLabel: String? = NosihAgentBridge.resolveLocalInferenceTuning()?.activeBackendLabel,
        ): String {
            if (sdkInt < Build.VERSION_CODES.R) return EngineOptions.PROVIDER_CPU
            if (ABI !in supportedAbis) return EngineOptions.PROVIDER_CPU
            if (family !in NNAPI_SAFE_FAMILIES) return EngineOptions.PROVIDER_CPU
            val hw = hardware.lowercase()
            val fp = fingerprint.lowercase()
            if (hw.contains("goldfish") || hw.contains("ranchu") || fp.contains("generic") || fp.contains("emulator")) {
                return EngineOptions.PROVIDER_CPU
            }
            val soc = socManufacturer.lowercase()
            val backend = activeBackendLabel.orEmpty().lowercase()
            val hasHardwareNpu = soc.contains("qti") ||
                soc.contains("qualcomm") ||
                soc.contains("mediatek") ||
                soc.contains("google") ||
                soc.contains("samsung") ||
                hw.contains("qcom") ||
                hw.contains("qualcomm") ||
                hw.contains("qti") ||
                hw.contains("sm8") ||
                hw.contains("sm7") ||
                hw.contains("mediatek") ||
                MEDIATEK_HW_REGEX.containsMatchIn(hw) ||
                hw.contains("tensor") ||
                hw.contains("exynos") ||
                backend.contains("npu") ||
                backend.contains("qnn") ||
                backend.contains("nnapi")
            return if (hasHardwareNpu) EngineOptions.PROVIDER_NNAPI else EngineOptions.PROVIDER_CPU
        }

        /** 按 family 把包里的文件(按 role)填进模型配置;语言先留空(自动),每次识别再指定。 */
        internal fun modelConfig(pack: InstalledVoicePack, options: EngineOptions): OfflineModelConfig {
            fun path(role: String) = pack.file(role).path
            val provider = options.provider.takeIf { it == EngineOptions.PROVIDER_NNAPI || it == EngineOptions.PROVIDER_CPU }
                ?: EngineOptions.PROVIDER_CPU
            val m = OfflineModelConfig(
                tokens = path("tokens"),
                numThreads = effectiveThreadCount(options.threads),
                provider = provider,
            )
            when (pack.entry.family) {
                SENSE_VOICE -> m.senseVoice = OfflineSenseVoiceModelConfig(model = path("model"), language = "")
                WHISPER -> m.whisper = OfflineWhisperModelConfig(encoder = path("encoder"), decoder = path("decoder"), language = "", task = "transcribe")
                DOLPHIN -> m.dolphin = OfflineDolphinModelConfig(model = path("model"))
                else -> throw OnDeviceSttException(OnDeviceSttException.Kind.Unsupported, "sherpa-onnx family ${pack.entry.family}")
            }
            return m
        }

        internal fun toFloat(pcm: ShortArray) = FloatArray(pcm.size) { pcm[it] / 32768f }
    }
}
