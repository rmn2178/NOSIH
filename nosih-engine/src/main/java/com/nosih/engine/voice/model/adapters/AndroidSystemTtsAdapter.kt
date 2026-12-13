package com.nosih.engine.voice.model.adapters

import android.content.Context
import com.nosih.core.model.TtsCapabilities
import com.nosih.core.model.TtsModel
import com.nosih.engine.i18n.AppLanguage
import com.nosih.engine.voice.AndroidSystemTtsEngine
import com.nosih.engine.voice.SystemTtsEngine
import com.nosih.engine.voice.SystemTtsModel
import com.nosih.engine.voice.model.ResolvedVoiceModel
import com.nosih.engine.voice.model.TtsProtocol
import com.nosih.engine.voice.model.VoiceCapability
import com.nosih.engine.voice.model.VoiceModelError
import java.io.File

/**
 * 内置 Android 系统 TTS:一次合成一个完整 WAV,非流式,能力声明不交给云端或第二套播放路径。
 * 用哪个引擎看绑定里的 [com.nosih.engine.voice.model.TtsBinding.engine](空 = 手机默认引擎)。
 */
class AndroidSystemTtsAdapter(
    private val engineFactory: (context: Context, enginePackage: String?) -> SystemTtsEngine =
        { context, enginePackage -> AndroidSystemTtsEngine(context, enginePackage) },
) : TtsAdapter {
    override val protocol = TtsProtocol.AndroidSystem

    override fun create(context: Context, model: ResolvedVoiceModel, capabilities: TtsCapabilities): TtsModel {
        val binding = model.model.tts ?: throw VoiceModelError.Unsupported(VoiceCapability.TTS)
        if (binding.protocol != protocol) throw VoiceModelError.Unsupported(VoiceCapability.TTS, binding.protocol.name)
        val app = context.applicationContext
        val engine = binding.engine.trim().ifEmpty { null }
        return SystemTtsModel(
            context = app,
            engineFactory = { engineFactory(it, engine) },
            resolvedLanguage = { AppLanguage.resolved(app) },
            outputDir = { File(app.cacheDir, "voice") },
            maxChars = capabilities.maxChars,
        )
    }
}
