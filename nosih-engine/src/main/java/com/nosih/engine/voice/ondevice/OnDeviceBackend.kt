package com.nosih.engine.voice.ondevice

import com.nosih.engine.nosih.NosihAgentBridge
import java.io.File

/**
 * 本机离线语音识别(STT)后端 SPI 契约,如 [SherpaOnnxBackend]。
 *
 * 职责划分:
 * - [OnDeviceSttBackend] 负责按清单中的 `backend` 与 `family` 校验 ABI、验证离线包完整性并加载 [OnDeviceSttEngine]。
 * - [EngineOptions] 结合 [NosihAgentBridge.isLocalLlmResident] 动态协调 CPU 线程预算与执行后端
 *   (`cpu` / `nnapi`),防止离线 ASR 在本机 LLM (如 LFM2.5-8B-A1B) 解码期间抢占大核。
 * - [OnDeviceBackends] 注册可用后端供语音包目录筛选与调度。
 */
interface OnDeviceSttBackend {
    /** 和清单的 `backend` 字段对应,如 `sherpa-onnx`。 */
    val id: String

    /** 这个后端认不认这种模型([VoicePackEntry.family])。 */
    fun supports(family: String): Boolean

    /** 这台设备能不能跑(处理器架构)。 */
    fun abiSupported(): Boolean

    /** 加载一个已安装、已校验的包;失败抛 [OnDeviceSttException]。可能很慢,在后台线程调。 */
    fun load(pack: InstalledVoicePack, options: EngineOptions): OnDeviceSttEngine
}

/** 加载好的一个模型,常驻内存,直到 [close]。 */
interface OnDeviceSttEngine : AutoCloseable {
    /** 16 kHz 单声道 PCM 进、文字出。[language] 是 ISO 639 语言部分,null 是自动检测。 */
    suspend fun transcribe(pcm: ShortArray, language: String?): String
}

data class EngineOptions(
    val threads: Int,
    val provider: String = PROVIDER_CPU,
) {
    companion object {
        const val PROVIDER_CPU = "cpu"
        const val PROVIDER_NNAPI = "nnapi"

        /**
         * 动态计算本机 ASR 线程数:
         * - 本机 LLM 常驻内存([llmResident])时压低到 `min(2, max(1, cores / 4))`,避免与 LFM2.5 解码抢占大核;
         * - 否则取 CPU 核数和 4 中较小的那个(至少 1)。
         */
        fun optimalThreadCount(
            availableCores: Int = Runtime.getRuntime().availableProcessors(),
            llmResident: Boolean = NosihAgentBridge.isLocalLlmResident(),
        ): Int {
            val safeCores = availableCores.coerceAtLeast(1)
            return if (llmResident) {
                minOf(2, maxOf(1, safeCores / 4))
            } else {
                minOf(safeCores, 4)
            }
        }

        /** 默认选项:按本机 LLM 驻留状态动态限制线程数,执行后端默认按需由后端解析。 */
        fun default(
            availableCores: Int = Runtime.getRuntime().availableProcessors(),
            llmResident: Boolean = NosihAgentBridge.isLocalLlmResident(),
            provider: String = PROVIDER_CPU,
        ) = EngineOptions(
            threads = optimalThreadCount(availableCores = availableCores, llmResident = llmResident),
            provider = provider,
        )
    }
}

/** 清单里一个包,加上安装位置;文件按 role 取路径,不按文件名。 */
data class InstalledVoicePack(val entry: VoicePackEntry, val dir: File) {
    /** [role] 对应的文件;清单里这个包没有这个 role 时抛 [OnDeviceSttException.Kind.Missing]。 */
    fun file(role: String): File {
        val f = entry.files.firstOrNull { it.role == role }
            ?: throw OnDeviceSttException(OnDeviceSttException.Kind.Missing, "voice pack ${entry.id} has no '$role' file")
        return File(dir, f.name)
    }
}

/** 本机识别的失败,按 [kind] 分类,接入语音目录时再换成 `VoiceModelError`。 */
class OnDeviceSttException(val kind: Kind, message: String, cause: Throwable? = null) : Exception(message, cause) {
    /**
     * [Corrupt] 只用于加载失败(文件读不出、模型建不起来),界面会让用户重新下载;
     * [Failed] 是模型已经加载好、这一次解码出了意外,重新下载没用,只让用户重试。
     */
    enum class Kind { Missing, Corrupt, OutOfMemory, Timeout, Unsupported, Failed }
}

/** 后端注册表:构造时传入列表,测试换成假的。 */
class OnDeviceBackends(private val backends: List<OnDeviceSttBackend> = listOf(SherpaOnnxBackend())) {
    fun find(id: String): OnDeviceSttBackend? = backends.firstOrNull { it.id == id }

    /** 有这个后端、而且它认这种模型;清单解析时用它筛掉当前版本跑不了的包。 */
    fun supports(backend: String, family: String): Boolean = find(backend)?.supports(family) == true
}
