/**
 * Multilingual voice-first accessibility bridge managing localized speech recognition and TTS across Indian and global languages.
 */
package com.nosih.voice

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class SupportedLanguage(
    val code: String,
    val displayName: String,
    val locale: Locale,
    val bilingualStyleHint: String? = null,
)

/**
 * Snapshot of a single conversational voice turn retained across follow-up interactions
 * for NOSIH Feature Seven (Conversational AI Companion).
 */
data class CompanionVoiceTurn(
    val role: String,
    val text: String,
    val languageTag: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val memoryExplanation: String? = null,
)

/**
 * NOSIH Multilingual & Voice-First Accessibility Bridge.
 *
 * Supports Indian & global locales—including English (`en-IN`), Tamil-English (`ta-IN`),
 * Hindi-English (`hi-IN`), Telugu, Kannada, Korean, Chinese, Japanese, and Spanish—with
 * thread-safe on-device Android [TextToSpeech], queued cold-start delivery, clean barge-in
 * interruption, conversational turn context retention, spoken memory explainability,
 * natural spoken summaries for long-running agentic tasks, and senior-accessible pacing.
 */
class VoiceAccessibilityBridge(context: Context) {
    private val app = context.applicationContext ?: context
    private val ttsLock = Any()

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var ttsInitializing = false
    @Volatile
    private var ttsGeneration = 0L

    private var deferredInitStatus: Int? = null
    private var pendingUtterance: PendingSpeech? = null
    private var lastQueuedUtteranceId: String? = null
    private val utteranceCounter = AtomicLong(0L)
    @Volatile
    private var lastMilestoneSpokenAtMs = 0L

    private data class PendingSpeech(
        val spokenText: String,
        val targetLocale: Locale,
        val interruptCurrent: Boolean,
    )

    private val _selectedLanguage = MutableStateFlow(SUPPORTED_LANGUAGES.first())
    val selectedLanguage: StateFlow<SupportedLanguage> = _selectedLanguage.asStateFlow()

    private val _seniorAccessibleMode = MutableStateFlow(false)
    val seniorAccessibleMode: StateFlow<Boolean> = _seniorAccessibleMode.asStateFlow()

    private val _voiceRepliesEnabled = MutableStateFlow(false)
    val voiceRepliesEnabled: StateFlow<Boolean> = _voiceRepliesEnabled.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _activeTtsLocaleWarning = MutableStateFlow<String?>(null)
    val activeTtsLocaleWarning: StateFlow<String?> = _activeTtsLocaleWarning.asStateFlow()

    private val _recentVoiceTurns = MutableStateFlow<List<CompanionVoiceTurn>>(emptyList())
    val recentVoiceTurns: StateFlow<List<CompanionVoiceTurn>> = _recentVoiceTurns.asStateFlow()

    fun setLanguage(code: String) {
        val found = SUPPORTED_LANGUAGES.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: return
        _selectedLanguage.value = found
        synchronized(ttsLock) {
            val engine = tts
            if (ttsReady && engine != null) {
                applyTtsLocaleLocked(engine, found.locale)
            }
        }
    }

    fun setSeniorAccessibleMode(enabled: Boolean) {
        _seniorAccessibleMode.value = enabled
        synchronized(ttsLock) {
            val engine = tts
            if (ttsReady && engine != null) {
                runCatching { engine.setSpeechRate(speechRateForMode(enabled)) }
            }
        }
    }

    fun setVoiceRepliesEnabled(enabled: Boolean) {
        _voiceRepliesEnabled.value = enabled
        if (enabled) {
            initTts()
        } else {
            stopSpeaking()
        }
    }

    fun initTts() {
        val generation: Long
        synchronized(ttsLock) {
            if (tts != null || ttsInitializing) return
            ttsInitializing = true
            deferredInitStatus = null
            generation = ++ttsGeneration
        }

        val engineRef = AtomicReference<TextToSpeech?>(null)
        val created = runCatching {
            val instance = TextToSpeech(app) { status ->
                val resolved = engineRef.get()
                if (resolved != null) {
                    onTtsInitialized(generation, resolved, status)
                } else {
                    synchronized(ttsLock) {
                        if (ttsGeneration == generation) {
                            deferredInitStatus = status
                        }
                    }
                }
            }
            engineRef.set(instance)
            instance
        }.getOrNull()

        if (created == null) {
            synchronized(ttsLock) {
                if (ttsGeneration == generation) {
                    ttsInitializing = false
                    ttsReady = false
                    deferredInitStatus = null
                    pendingUtterance = null
                }
            }
            return
        }

        var earlyStatus: Int? = null
        synchronized(ttsLock) {
            if (ttsGeneration != generation) {
                // shutdown() happened while constructor was running
                runCatching { created.stop() }
                runCatching { created.shutdown() }
                return
            }
            tts = created
            attachUtteranceListenerLocked(created, generation)
            earlyStatus = deferredInitStatus
            deferredInitStatus = null
        }

        earlyStatus?.let { status ->
            onTtsInitialized(generation, created, status)
        }
    }

    fun speak(text: String) {
        speak(text = text, interruptCurrent = true, forceSpeak = false)
    }

    /**
     * Speaks [text] on-device with automatic language detection for Tamil-English (`ta-IN`),
     * Hindi-English (`hi-IN`), and Indian English (`en-IN`). If TTS is still initializing on
     * first use, queues the utterance and speaks it immediately once ready instead of dropping it.
     */
    fun speak(
        text: String,
        interruptCurrent: Boolean,
        forceSpeak: Boolean = false,
    ) {
        if ((!_voiceRepliesEnabled.value && !forceSpeak) || text.isBlank()) return
        val spoken = formatForSpeech(text)
        if (spoken.isBlank()) return

        val resolvedLocale = resolveSpeechLocale(spoken, _selectedLanguage.value)

        var shouldInit = false
        synchronized(ttsLock) {
            val engine = tts
            if (engine != null && ttsReady) {
                dispatchSpeakLocked(engine, spoken, resolvedLocale, interruptCurrent)
            } else {
                pendingUtterance = PendingSpeech(spoken, resolvedLocale, interruptCurrent)
                if (engine == null && !ttsInitializing) {
                    shouldInit = true
                }
            }
        }
        if (shouldInit) {
            initTts()
        }
    }

    /**
     * Records a conversational turn (user or assistant) in the bounded voice companion window
     * so multi-turn follow-ups and interruptions retain short-term spoken context.
     */
    fun recordVoiceTurn(
        role: String,
        text: String,
        memoryExplanation: String? = null,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val entry = CompanionVoiceTurn(
            role = role,
            text = clean.take(400),
            languageTag = _selectedLanguage.value.code,
            memoryExplanation = memoryExplanation?.trim()?.takeIf { it.isNotEmpty() },
        )
        synchronized(ttsLock) {
            _recentVoiceTurns.value = (_recentVoiceTurns.value + entry).takeLast(MAX_VOICE_TURNS)
        }
    }

    /** Clears retained conversational voice turns (for example when starting a new conversation). */
    fun clearVoiceContext() {
        synchronized(ttsLock) {
            _recentVoiceTurns.value = emptyList()
        }
    }

    /**
     * Handles user barge-in during assistant speech: immediately silences TTS, discards queued
     * utterances, and optionally records the interrupting follow-up turn.
     */
    fun interruptForFollowUp(followUpPrompt: String? = null) {
        interrupt()
        if (!followUpPrompt.isNullOrBlank()) {
            recordVoiceTurn(role = "user", text = followUpPrompt)
        }
    }

    /**
     * Builds and optionally speaks a transparent "why was this memory used?" explanation
     * localized to the active companion language (`en-IN`, `ta-IN` Tanglish, `hi-IN` Hinglish).
     */
    fun speakMemoryExplanation(
        reasons: List<String>,
        forceSpeak: Boolean = false,
    ): String {
        val cleanReasons = reasons.map { formatForSpeech(it) }.filter { it.isNotBlank() }.take(3)
        val lang = _selectedLanguage.value.code.lowercase(Locale.US)
        val explanation = if (cleanReasons.isEmpty()) {
            when (lang) {
                "ta-in" -> "Indha reply-ku எந்த personal memory-um use pannala."
                "hi-in" -> "Is jawab ke liye koi personal memory use nahi ki gayi."
                else -> "No personal memories were used for this reply."
            }
        } else {
            val joined = cleanReasons.joinToString("; ")
            when (lang) {
                "ta-in" -> "Naan indha personal memory-a use pannen: $joined."
                "hi-in" -> "Maine yeh personal memory use ki: $joined."
                else -> "I used this personal memory because: $joined."
            }
        }
        speak(explanation, interruptCurrent = true, forceSpeak = forceSpeak)
        return explanation
    }

    /**
     * Generates and speaks a natural, human-friendly summary of a long-running NOSIH task
     * in the user's selected locale (`en-IN`, `ta-IN`, `hi-IN`, etc.).
     */
    fun speakTaskSummary(
        taskGoal: String,
        status: String,
        stepsCompleted: Int = 0,
        totalSteps: Int = 0,
        outcomeDetail: String? = null,
        forceSpeak: Boolean = false,
    ): String {
        val summary = buildTaskSummaryForSpeech(
            taskGoal = taskGoal,
            status = status,
            stepsCompleted = stepsCompleted,
            totalSteps = totalSteps,
            outcomeDetail = outcomeDetail,
        )
        speak(summary, interruptCurrent = true, forceSpeak = forceSpeak)
        return summary
    }

    /**
     * Speaks a concise progress milestone for a long-running background task, throttled to prevent
     * overlapping voice spam and always flushing stale status speech.
     */
    fun speakProgressMilestone(
        stepLabel: String,
        stepIndex: Int,
        totalSteps: Int,
    ) {
        if (!_voiceRepliesEnabled.value || stepLabel.isBlank()) return
        val now = runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.currentTimeMillis() }
        if (now - lastMilestoneSpokenAtMs < MIN_MILESTONE_INTERVAL_MS) return
        lastMilestoneSpokenAtMs = now

        val lang = _selectedLanguage.value.code
        val cleanStep = formatForSpeech(stepLabel).take(120)
        val message = when {
            lang.equals("ta-IN", ignoreCase = true) ->
                if (totalSteps > 0) "Step $stepIndex of $totalSteps: $cleanStep nadakkudhu." else "Update: $cleanStep nadakkudhu."
            lang.equals("hi-IN", ignoreCase = true) ->
                if (totalSteps > 0) "Step $stepIndex of $totalSteps: $cleanStep chal raha hai." else "Update: $cleanStep chal raha hai."
            else ->
                if (totalSteps > 0) "Step $stepIndex of $totalSteps: $cleanStep." else cleanStep
        }
        speak(message, interruptCurrent = true, forceSpeak = false)
    }

    fun buildTaskSummaryForSpeech(
        taskGoal: String,
        status: String,
        stepsCompleted: Int = 0,
        totalSteps: Int = 0,
        outcomeDetail: String? = null,
        languageCode: String = _selectedLanguage.value.code,
        seniorMode: Boolean = _seniorAccessibleMode.value,
    ): String = buildNaturalTaskSummary(
        taskGoal = taskGoal,
        status = status,
        stepsCompleted = stepsCompleted,
        totalSteps = totalSteps,
        outcomeDetail = outcomeDetail,
        languageCode = languageCode,
        seniorMode = seniorMode,
    )

    /** Clean barge-in interruption: immediately silences TTS and discards any queued speech. */
    fun interrupt() {
        stopSpeaking()
    }

    fun stopSpeaking() {
        synchronized(ttsLock) {
            pendingUtterance = null
            lastQueuedUtteranceId = null
            runCatching { tts?.stop() }
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        val engineToClose: TextToSpeech?
        synchronized(ttsLock) {
            ttsGeneration++
            ttsReady = false
            ttsInitializing = false
            deferredInitStatus = null
            pendingUtterance = null
            lastQueuedUtteranceId = null
            engineToClose = tts
            tts = null
        }
        _isSpeaking.value = false
        runCatching {
            engineToClose?.stop()
            engineToClose?.shutdown()
        }
    }

    fun toPromptLanguageDirective(): String = buildString {
        val lang = _selectedLanguage.value
        appendLine("[NOSIH Language & Accessibility]")
        appendLine("- Preferred Language: ${lang.displayName} (${lang.code})")
        when (lang.code.lowercase(Locale.US)) {
            "ta-in" -> appendLine(
                "- Code-Mixing Support: Understand and reply naturally in Tamil or Tamil-English (Tanglish) matching the user's script and tone.",
            )
            "hi-in" -> appendLine(
                "- Code-Mixing Support: Understand and reply naturally in Hindi or Hindi-English (Hinglish) matching the user's script and tone.",
            )
            "en-in" -> appendLine(
                "- Regional Style: Use clear, natural Indian English with concise, spoken-friendly phrasing.",
            )
        }
        if (_seniorAccessibleMode.value) {
            appendLine("- Accessibility Mode: Use short, clear sentences, avoid jargon, and present numbered step-by-step instructions.")
        }
        val recent = _recentVoiceTurns.value
        if (recent.isNotEmpty()) {
            appendLine("- Recent Voice Context: ${recent.size} recent turn(s) retained for natural follow-ups.")
        }
    }.trim()

    private fun onTtsInitialized(generation: Long, engine: TextToSpeech, status: Int) {
        synchronized(ttsLock) {
            if (ttsGeneration != generation) return
            ttsInitializing = false
            ttsReady = status == TextToSpeech.SUCCESS
            if (!ttsReady) {
                pendingUtterance = null
                _activeTtsLocaleWarning.value = "On-device TextToSpeech initialization failed (code $status)."
                return
            }
            applyTtsLocaleLocked(engine, _selectedLanguage.value.locale)
            runCatching { engine.setSpeechRate(speechRateForMode(_seniorAccessibleMode.value)) }
            val queued = pendingUtterance
            pendingUtterance = null
            if (queued != null) {
                dispatchSpeakLocked(engine, queued.spokenText, queued.targetLocale, queued.interruptCurrent)
            }
        }
    }

    private fun attachUtteranceListenerLocked(engine: TextToSpeech, generation: Long) {
        runCatching {
            engine.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (ttsGeneration == generation) _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        markFinishedIfLatest(generation, utteranceId, forceClear = false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        markFinishedIfLatest(generation, utteranceId, forceClear = false)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        markFinishedIfLatest(generation, utteranceId, forceClear = false)
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        markFinishedIfLatest(generation, utteranceId, forceClear = interrupted)
                    }
                },
            )
        }
    }

    private fun markFinishedIfLatest(generation: Long, utteranceId: String?, forceClear: Boolean) {
        synchronized(ttsLock) {
            if (ttsGeneration != generation) return
            if (forceClear || utteranceId == null || utteranceId == lastQueuedUtteranceId) {
                if (utteranceId == lastQueuedUtteranceId) {
                    lastQueuedUtteranceId = null
                }
                _isSpeaking.value = false
            }
        }
    }

    private fun dispatchSpeakLocked(
        engine: TextToSpeech,
        spokenText: String,
        locale: Locale,
        interruptCurrent: Boolean,
    ) {
        applyTtsLocaleLocked(engine, locale)
        val queueMode = if (interruptCurrent) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "nosih_tts_${utteranceCounter.incrementAndGet()}"
        runCatching {
            engine.setSpeechRate(speechRateForMode(_seniorAccessibleMode.value))
            val result = engine.speak(spokenText, queueMode, null, utteranceId)
            if (result == TextToSpeech.SUCCESS) {
                lastQueuedUtteranceId = utteranceId
                _isSpeaking.value = true
            } else {
                if (interruptCurrent) {
                    lastQueuedUtteranceId = null
                    _isSpeaking.value = false
                }
            }
        }.onFailure {
            if (interruptCurrent) {
                lastQueuedUtteranceId = null
                _isSpeaking.value = false
            }
        }
    }

    private fun applyTtsLocaleLocked(engine: TextToSpeech, requested: Locale) {
        val primary = runCatching { engine.setLanguage(requested) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (primary >= TextToSpeech.LANG_AVAILABLE) {
            _activeTtsLocaleWarning.value = null
            return
        }
        // Fallback 1: language without region (e.g. ta / hi / en)
        val baseLocale = Locale.Builder().setLanguage(requested.language).build()
        val baseStatus = runCatching { engine.setLanguage(baseLocale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (baseStatus >= TextToSpeech.LANG_AVAILABLE) {
            _activeTtsLocaleWarning.value = null
            return
        }
        // Fallback 2: Indian English then US English
        val enIn = Locale.Builder().setLanguage("en").setRegion("IN").build()
        val enInStatus = runCatching { engine.setLanguage(enIn) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (enInStatus < TextToSpeech.LANG_AVAILABLE) {
            runCatching { engine.setLanguage(Locale.US) }
        }
        _activeTtsLocaleWarning.value = "Voice pack for ${requested.toLanguageTag()} unavailable; using English fallback."
    }

    companion object {
        private const val MIN_MILESTONE_INTERVAL_MS = 4_000L
        private const val MAX_SPEECH_CHARS = 600
        private const val MAX_VOICE_TURNS = 12

        private val EN_IN_LOCALE: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
        private val TA_IN_LOCALE: Locale = Locale.Builder().setLanguage("ta").setRegion("IN").build()
        private val HI_IN_LOCALE: Locale = Locale.Builder().setLanguage("hi").setRegion("IN").build()
        private val TE_IN_LOCALE: Locale = Locale.Builder().setLanguage("te").setRegion("IN").build()
        private val KN_IN_LOCALE: Locale = Locale.Builder().setLanguage("kn").setRegion("IN").build()
        private val ES_ES_LOCALE: Locale = Locale.Builder().setLanguage("es").setRegion("ES").build()

        val SUPPORTED_LANGUAGES: List<SupportedLanguage> = listOf(
            SupportedLanguage("en-IN", "English (India)", EN_IN_LOCALE, "Indian English"),
            SupportedLanguage("ta-IN", "தமிழ் (Tamil / Tamil-English)", TA_IN_LOCALE, "Tamil & Tanglish"),
            SupportedLanguage("hi-IN", "हिन्दी (Hindi / Hindi-English)", HI_IN_LOCALE, "Hindi & Hinglish"),
            SupportedLanguage("te-IN", "తెలుగు (Telugu)", TE_IN_LOCALE, "Telugu & Telugu-English"),
            SupportedLanguage("kn-IN", "ಕನ್ನಡ (Kannada)", KN_IN_LOCALE, "Kannada & Kannada-English"),
            SupportedLanguage("ko-KR", "한국어 (Korean)", Locale.KOREA),
            SupportedLanguage("zh-CN", "简体中文 (Chinese)", Locale.SIMPLIFIED_CHINESE),
            SupportedLanguage("ja-JP", "日本語 (Japanese)", Locale.JAPAN),
            SupportedLanguage("es-ES", "Español (Spanish)", ES_ES_LOCALE),
        )

        fun speechRateForMode(seniorAccessible: Boolean): Float = if (seniorAccessible) 0.86f else 1.0f

        /**
         * Resolves the best Android TTS [Locale] for [spokenText], supporting Tamil-English (`ta-IN`),
         * Hindi-English (`hi-IN`), Indian English (`en-IN`), Korean, Japanese, and Chinese scripts smoothly.
         */
        fun resolveSpeechLocale(spokenText: String, preferred: SupportedLanguage): Locale {
            var tamilChars = 0
            var devanagariChars = 0
            var teluguChars = 0
            var kannadaChars = 0
            var hangulChars = 0
            var kanaChars = 0
            var hanChars = 0
            var latinChars = 0

            for (ch in spokenText) {
                when (ch.code) {
                    in 0x0B80..0x0BFF -> tamilChars++
                    in 0x0900..0x097F -> devanagariChars++
                    in 0x0C00..0x0C7F -> teluguChars++
                    in 0x0C80..0x0CFF -> kannadaChars++
                    in 0xAC00..0xD7A3, in 0x1100..0x11FF -> hangulChars++
                    in 0x3040..0x30FF -> kanaChars++
                    in 0x4E00..0x9FFF -> hanChars++
                    in 'A'.code..'Z'.code, in 'a'.code..'z'.code -> latinChars++
                }
            }

            return when {
                tamilChars >= 3 -> TA_IN_LOCALE
                devanagariChars >= 3 -> HI_IN_LOCALE
                teluguChars >= 3 -> TE_IN_LOCALE
                kannadaChars >= 3 -> KN_IN_LOCALE
                hangulChars >= 2 -> Locale.KOREA
                kanaChars >= 2 -> Locale.JAPAN
                hanChars >= 2 -> Locale.SIMPLIFIED_CHINESE
                // For Romanized Tamil-English / Hindi-English sentences with zero native script,
                // Indian English TTS pronounces code-mixed Latin words far more naturally.
                latinChars >= 6 && preferred.code.lowercase(Locale.US) in setOf("ta-in", "hi-in", "te-in", "kn-in") ->
                    EN_IN_LOCALE
                else -> preferred.locale
            }
        }

        /**
         * Builds a natural spoken summary for a long-running NOSIH task, tailored to `en-IN`,
         * `ta-IN` (Tamil-English), `hi-IN` (Hindi-English), and senior accessibility mode.
         */
        fun buildNaturalTaskSummary(
            taskGoal: String,
            status: String,
            stepsCompleted: Int = 0,
            totalSteps: Int = 0,
            outcomeDetail: String? = null,
            languageCode: String = "en-IN",
            seniorMode: Boolean = false,
        ): String {
            val cleanGoal = formatForSpeech(taskGoal).take(90).ifEmpty { "your task" }
            val cleanOutcome = outcomeDetail?.let { formatForSpeech(it).take(180) }.orEmpty()
            val normalizedStatus = status.trim().lowercase(Locale.US)
            val progressPhrase = if (stepsCompleted > 0 && totalSteps > 0) {
                "$stepsCompleted of $totalSteps steps"
            } else if (stepsCompleted > 0) {
                "$stepsCompleted steps"
            } else {
                ""
            }

            val rawSummary = when (languageCode.lowercase(Locale.US)) {
                "ta-in" -> when {
                    normalizedStatus in setOf("succeeded", "completed", "done") -> buildString {
                        append("Done! $cleanGoal mudinjiduchu.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    normalizedStatus in setOf("paused", "waiting", "takeover") -> buildString {
                        append("$cleanGoal pause aayirukku — unga confirmation venum.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    normalizedStatus in setOf("failed", "error") -> buildString {
                        append("$cleanGoal complete aagala.")
                        if (cleanOutcome.isNotEmpty()) append(" Reason: $cleanOutcome")
                    }
                    else -> buildString {
                        append("$cleanGoal nadandhukittu irukku")
                        if (progressPhrase.isNotEmpty()) append(" ($progressPhrase)")
                        append(".")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                }
                "hi-in" -> when {
                    normalizedStatus in setOf("succeeded", "completed", "done") -> buildString {
                        append("Ho gaya! $cleanGoal complete ho gaya hai.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    normalizedStatus in setOf("paused", "waiting", "takeover") -> buildString {
                        append("$cleanGoal ruk gaya hai — aapka confirmation chahiye.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    normalizedStatus in setOf("failed", "error") -> buildString {
                        append("$cleanGoal poora nahi ho paya.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    else -> buildString {
                        append("$cleanGoal chal raha hai")
                        if (progressPhrase.isNotEmpty()) append(" ($progressPhrase)")
                        append(".")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                }
                else -> when {
                    normalizedStatus in setOf("succeeded", "completed", "done") -> buildString {
                        append("Finished: $cleanGoal.")
                        if (progressPhrase.isNotEmpty() && !seniorMode) append(" Completed in $progressPhrase.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    normalizedStatus in setOf("paused", "waiting", "takeover") -> buildString {
                        append("Paused $cleanGoal. Your confirmation is needed before continuing.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    normalizedStatus in setOf("cancelled", "stopped") ->
                        "Stopped $cleanGoal. Progress has been saved if you want to continue later."
                    normalizedStatus in setOf("failed", "error") -> buildString {
                        append("Could not finish $cleanGoal.")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                    else -> buildString {
                        append("Working on $cleanGoal")
                        if (progressPhrase.isNotEmpty()) append(", $progressPhrase done")
                        append(".")
                        if (cleanOutcome.isNotEmpty()) append(" $cleanOutcome")
                    }
                }
            }

            return formatForSpeech(rawSummary)
        }

        /** Strips Markdown punctuation, links, bare URLs, and code markers so spoken TTS output sounds natural. */
        fun formatForSpeech(raw: String): String {
            val cleaned = raw
                .replace(Regex("```[\\s\\S]*?```"), " code block omitted ")
                .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("(?m)^\\s*[•\\-]\\s+"), "")
                .replace(Regex("[*_`#>]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length <= MAX_SPEECH_CHARS) return cleaned
            val cut = cleaned.take(MAX_SPEECH_CHARS)
            val lastBoundary = maxOf(cut.lastIndexOf('.'), cut.lastIndexOf(' '))
            return if (lastBoundary > MAX_SPEECH_CHARS / 2) cut.substring(0, lastBoundary).trim() else cut.trim()
        }
    }
}
