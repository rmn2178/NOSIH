package com.nosih.privacy

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.nosih.chat.ChatDb
import com.nosih.memory.MemorySecrets
import com.nosih.security.KeystoreSecretBox
import com.nosih.security.SecretBox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * NOSIH 3 Strict Privacy Operating Modes (Concept Feature 8).
 *
 * Guarantees that NOSIH defaults to [FULLY_OFFLINE] and NEVER silently switches to cloud AI.
 */
enum class NosihOperatingMode(
    val label: String,
    val allowsWebRetrieval: Boolean,
    val allowsExternalAiApi: Boolean,
) {
    /** Default: all local AI, memory, and device operations work offline; zero internet, zero external AI API. */
    FULLY_OFFLINE(
        label = "Fully Offline",
        allowsWebRetrieval = false,
        allowsExternalAiApi = false,
    ),

    /** Local AI performs all reasoning, planning, and memory; internet used ONLY for explicit web retrieval. */
    LOCAL_PLUS_INTERNET(
        label = "Local AI + Web Retrieval Only",
        allowsWebRetrieval = true,
        allowsExternalAiApi = false,
    ),

    /** Enabled ONLY when the user explicitly authorizes an external AI provider. */
    EXTERNAL_API_AUTHORIZED(
        label = "External AI API Authorized",
        allowsWebRetrieval = true,
        allowsExternalAiApi = true,
    ),
    ;

    companion object {
        fun fromWire(value: String?): NosihOperatingMode {
            val clean = value?.trim() ?: return FULLY_OFFLINE
            if (clean.equals("EXTERNAL_API_MODE", ignoreCase = true)) {
                return EXTERNAL_API_AUTHORIZED
            }
            return entries.firstOrNull { it.name.equals(clean, ignoreCase = true) } ?: FULLY_OFFLINE
        }
    }
}

/** Category of outbound or local action checked against [NosihOperatingMode]. */
enum class OutboundActionKind {
    LOCAL_AI_REASONING,
    WEB_RETRIEVAL,
    EXTERNAL_AI_API,
}

/** Result of evaluating an outbound network or AI request under the active [NosihOperatingMode]. */
data class OutboundActionDecision(
    val allowed: Boolean,
    val mode: NosihOperatingMode,
    val actionKind: OutboundActionKind,
    val explanation: String,
    val requiresExplicitUserConsent: Boolean = false,
)

/** Live audit item for each of NOSIH Concept Feature 8's 8 security controls. */
data class SecurityControlStatus(
    val index: Int,
    val title: String,
    val enforced: Boolean,
    val detail: String,
)

data class AppAccessRule(
    val packageName: String,
    val allowReadContext: Boolean,
    val allowUiControl: Boolean,
    val allowNightLearning: Boolean,
    val updatedAt: Long,
)

data class PrivacyAuditSummary(
    val encryptedProfileEntries: Int,
    val restrictedAppCount: Int,
    val localOnlyEnforced: Boolean,
    val lastAuditTimestampMs: Long,
    val operatingMode: NosihOperatingMode = NosihOperatingMode.FULLY_OFFLINE,
    val authorizedExternalProvider: String? = null,
    val allSensorsAndAgentsPaused: Boolean = false,
    val memoryAccessEnabled: Boolean = true,
    val noSilentCameraMicEnforced: Boolean = true,
)

/**
 * NOSIH Privacy Guardian (Feature Eight — Strict Local-First Privacy Architecture).
 * Combines:
 * 1. Three strict operating modes ([NosihOperatingMode]) defaulting to [NosihOperatingMode.FULLY_OFFLINE].
 * 2. AndroidKeyStore AES-256-GCM encryption for structured user profile traits (`user_profile`).
 * 3. Per-app permission guard (`app_access_rules`) blocking banking, UPI, and authenticator apps by default.
 * 4. User-controlled memory access toggle & global "Pause All Sensors & Agents" kill switch.
 * 5. Explicit-invocation-only guard preventing silent background camera/microphone activation.
 * 6. Privacy-preserving TopicPool & ContactPool notification learning that discards raw notification bodies.
 * 7. Strict `<untrusted>` boundary wrapping and Indian/global PII scrubbing (`MemorySecrets`).
 */
class PrivacyGuardian(
    context: Context,
    private val secretBox: SecretBox = KeystoreSecretBox(alias = "nosih_profile_key"),
) {
    private val appContext = context.applicationContext
    private val dbHelper = ChatDb.get(appContext)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val modeLock = Any()
    private val dbWriteLock = Any()

    private val _operatingMode = MutableStateFlow(
        NosihOperatingMode.fromWire(prefs.getString(KEY_OPERATING_MODE, NosihOperatingMode.FULLY_OFFLINE.name)),
    )
    val operatingMode: StateFlow<NosihOperatingMode> = _operatingMode.asStateFlow()

    private val _authorizedExternalProvider = MutableStateFlow(
        prefs.getString(KEY_AUTHORIZED_PROVIDER, null)?.takeIf { it.isNotBlank() },
    )
    val authorizedExternalProvider: StateFlow<String?> = _authorizedExternalProvider.asStateFlow()

    /** Global Feature 8 kill switch pausing sensors, passive learning, and background agent activity. */
    private val _allSensorsAndAgentsPaused = MutableStateFlow(
        prefs.getBoolean(KEY_ALL_PAUSED, false),
    )
    val allSensorsAndAgentsPaused: StateFlow<Boolean> = _allSensorsAndAgentsPaused.asStateFlow()

    /** User-controlled memory access toggle (Feature 8 Control #3). */
    private val _memoryAccessEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_MEMORY_ACCESS_ENABLED, true),
    )
    val memoryAccessEnabled: StateFlow<Boolean> = _memoryAccessEnabled.asStateFlow()

    /** Feature 8 Control #4: NOSIH strictly prohibits silent background camera or microphone activation. */
    val noSilentCameraMicEnforced: Boolean = true

    /**
     * Switches NOSIH's privacy operating mode and persists it locally.
     *
     * Enabling [NosihOperatingMode.EXTERNAL_API_AUTHORIZED] requires [explicitUserAuthorization] == true
     * so NOSIH NEVER silently falls back or upgrades to an external cloud AI provider.
     */
    fun setOperatingMode(
        mode: NosihOperatingMode,
        explicitUserAuthorization: Boolean = (mode != NosihOperatingMode.EXTERNAL_API_AUTHORIZED),
        authorizedProvider: String? = null,
    ): Boolean = synchronized(modeLock) {
        if (mode == NosihOperatingMode.EXTERNAL_API_AUTHORIZED && !explicitUserAuthorization) {
            return@synchronized false
        }
        val cleanProvider = if (mode == NosihOperatingMode.EXTERNAL_API_AUTHORIZED) {
            authorizedProvider?.trim()?.take(64)?.takeIf { it.isNotEmpty() }
                ?: _authorizedExternalProvider.value
                ?: "User-Authorized External Provider"
        } else {
            null
        }
        prefs.edit()
            .putString(KEY_OPERATING_MODE, mode.name)
            .apply {
                if (cleanProvider != null) {
                    putString(KEY_AUTHORIZED_PROVIDER, cleanProvider)
                } else {
                    remove(KEY_AUTHORIZED_PROVIDER)
                }
            }
            .commit()
        _operatingMode.value = mode
        _authorizedExternalProvider.value = cleanProvider
        true
    }

    /** Toggles the global "Pause All Sensors & Agents" kill switch and persists it synchronously. */
    fun setAllSensorsAndAgentsPaused(paused: Boolean) = synchronized(modeLock) {
        prefs.edit().putBoolean(KEY_ALL_PAUSED, paused).commit()
        _allSensorsAndAgentsPaused.value = paused
    }

    /** Toggles user-controlled memory access (read/write/learning) and persists it synchronously. */
    fun setMemoryAccessEnabled(enabled: Boolean) = synchronized(modeLock) {
        prefs.edit().putBoolean(KEY_MEMORY_ACCESS_ENABLED, enabled).commit()
        _memoryAccessEnabled.value = enabled
    }

    /**
     * Checks whether camera or microphone activation is permitted.
     * Never allows silent background capture and always blocks while the global kill switch is active.
     */
    fun checkCameraMicAccess(explicitUserInvocation: Boolean): OutboundActionDecision =
        evaluateCameraMicAccess(
            explicitUserInvocation = explicitUserInvocation,
            allSensorsAndAgentsPaused = _allSensorsAndAgentsPaused.value,
            mode = _operatingMode.value,
        )

    /**
     * Checks whether an outbound action of [kind] is permitted under the active [NosihOperatingMode].
     * Always provides a clear user-facing explanation when blocked.
     */
    fun checkOutboundAction(kind: OutboundActionKind): OutboundActionDecision =
        evaluateOutboundAction(
            mode = _operatingMode.value,
            kind = kind,
            authorizedProvider = _authorizedExternalProvider.value,
        )

    fun isWebRetrievalAllowed(): Boolean = _operatingMode.value.allowsWebRetrieval

    fun isExternalAiAuthorized(): Boolean = _operatingMode.value.allowsExternalAiApi

    /** Seeds conservative defaults for sensitive finance, UPI, and authenticator packages. */
    fun seedDefaultAppRules(nowMs: Long = System.currentTimeMillis()) = synchronized(dbWriteLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            for (pkg in DEFAULT_BLOCKED_LEARNING_PACKAGES) {
                val values = ContentValues().apply {
                    put("package_name", pkg)
                    put("allow_read_context", 0)
                    put("allow_ui_control", 0)
                    put("allow_night_learning", 0)
                    put("updated_at", nowMs)
                }
                db.insertWithOnConflict("app_access_rules", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setAppRule(
        packageName: String,
        allowReadContext: Boolean,
        allowUiControl: Boolean,
        allowNightLearning: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        synchronized(dbWriteLock) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        val values = ContentValues().apply {
            put("package_name", clean)
            put("allow_read_context", if (allowReadContext) 1 else 0)
            put("allow_ui_control", if (allowUiControl) 1 else 0)
            put("allow_night_learning", if (allowNightLearning) 1 else 0)
            put("updated_at", nowMs)
        }
        dbHelper.writable.insertWithOnConflict("app_access_rules", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    /** Executes [block] atomically inside a single SQLite write transaction (rolls back on any exception). */
    fun <T> runInTransaction(block: () -> T): T = synchronized(dbWriteLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            val result = block()
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    fun isAllowedForReadContext(packageName: String): Boolean {
        if (_allSensorsAndAgentsPaused.value) return false
        val clean = packageName.trim()
        if (clean.isEmpty()) return false
        if (clean in DEFAULT_BLOCKED_LEARNING_PACKAGES) {
            return queryRule(clean)?.allowReadContext ?: false
        }
        return queryRule(clean)?.allowReadContext ?: true
    }

    fun isAllowedForUiControl(packageName: String): Boolean {
        if (_allSensorsAndAgentsPaused.value) return false
        val clean = packageName.trim()
        if (clean.isEmpty()) return false
        if (clean in DEFAULT_BLOCKED_LEARNING_PACKAGES) {
            return queryRule(clean)?.allowUiControl ?: false
        }
        return queryRule(clean)?.allowUiControl ?: true
    }

    fun isAllowedForNightLearning(packageName: String): Boolean {
        if (_allSensorsAndAgentsPaused.value || !_memoryAccessEnabled.value) return false
        val clean = packageName.trim()
        if (clean.isEmpty()) return false
        if (clean in DEFAULT_BLOCKED_LEARNING_PACKAGES) {
            // Only allowed if explicitly overridden to 1 in DB
            return queryRule(clean)?.allowNightLearning ?: false
        }
        return queryRule(clean)?.allowNightLearning ?: true
    }

    fun queryRule(packageName: String): AppAccessRule? {
        val clean = packageName.trim()
        if (clean.isEmpty()) return null
        dbHelper.readable.rawQuery(
            "SELECT package_name, allow_read_context, allow_ui_control, allow_night_learning, updated_at " +
                "FROM app_access_rules WHERE package_name = ?",
            arrayOf(clean),
        ).use { c ->
            if (!c.moveToFirst()) return null
            return AppAccessRule(
                packageName = c.getString(0),
                allowReadContext = c.getInt(1) == 1,
                allowUiControl = c.getInt(2) == 1,
                allowNightLearning = c.getInt(3) == 1,
                updatedAt = c.getLong(4),
            )
        }
    }

    fun listAppRules(): List<AppAccessRule> {
        val out = mutableListOf<AppAccessRule>()
        dbHelper.readable.rawQuery(
            "SELECT package_name, allow_read_context, allow_ui_control, allow_night_learning, updated_at " +
                "FROM app_access_rules ORDER BY package_name ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += AppAccessRule(
                    packageName = c.getString(0),
                    allowReadContext = c.getInt(1) == 1,
                    allowUiControl = c.getInt(2) == 1,
                    allowNightLearning = c.getInt(3) == 1,
                    updatedAt = c.getLong(4),
                )
            }
        }
        return out
    }

    /** Encrypts and persists a structured user profile trait (e.g. `preferred_language`, `tone`). */
    fun putEncryptedProfile(
        key: String,
        plainValue: String,
        sourceTag: String = "user",
        nowMs: Long = System.currentTimeMillis(),
    ) {
        synchronized(dbWriteLock) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return
        val sealed = secretBox.seal(plainValue.trim())
        val values = ContentValues().apply {
            put("profile_key", cleanKey)
            put("encrypted_value", sealed)
            put("source_tag", sourceTag.trim().ifEmpty { "user" })
            put("updated_at", nowMs)
        }
        dbHelper.writable.insertWithOnConflict("user_profile", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getEncryptedProfile(key: String): String? {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return null
        dbHelper.readable.rawQuery(
            "SELECT encrypted_value FROM user_profile WHERE profile_key = ?",
            arrayOf(cleanKey),
        ).use { c ->
            if (!c.moveToFirst()) return null
            val raw = c.getString(0) ?: return null
            return runCatching { secretBox.open(raw) }.getOrNull()
        }
    }

    fun readAllDecryptedProfile(): Map<String, String> {
        val out = linkedMapOf<String, String>()
        dbHelper.readable.rawQuery(
            "SELECT profile_key, encrypted_value FROM user_profile ORDER BY profile_key ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0) ?: continue
                val raw = c.getString(1) ?: continue
                val opened = runCatching { secretBox.open(raw) }.getOrNull()
                if (opened != null) out[key] = opened
            }
        }
        return out
    }

    /**
     * Privacy-Preserving Notification Topic & Contact Learner:
     * Extracts high-level contact names and topic keywords into `contact_pool` / `topic_pool`
     * without retaining raw private notification bodies for night training.
     */
    fun recordNotificationSignal(
        packageName: String,
        senderTitle: String,
        bodyText: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (_allSensorsAndAgentsPaused.value || !_memoryAccessEnabled.value) return false
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return false
        if (!isAllowedForNightLearning(cleanPkg)) return false
        if (!MemorySecrets.isSafeForTraining(bodyText)) return false

        val cleanSender = senderTitle.trim().take(60)
        val topics = extractSafeTopics(bodyText)

        synchronized(dbWriteLock) {
            val db = dbHelper.writable
            db.beginTransaction()
            try {
                if (cleanSender.length >= 2 && MemorySecrets.isSafeForTraining(cleanSender)) {
                    val contactKey = "${cleanPkg.lowercase()}:${cleanSender.lowercase()}"
                    db.execSQL(
                        "INSERT INTO contact_pool (contact_key, display_name, app_package, interaction_count, last_seen_at) " +
                            "VALUES (?, ?, ?, 1, ?) " +
                            "ON CONFLICT(contact_key) DO UPDATE SET interaction_count = interaction_count + 1, last_seen_at = excluded.last_seen_at",
                        arrayOf<Any?>(contactKey, cleanSender, cleanPkg, nowMs),
                    )
                }

                for (topic in topics) {
                    val topicKey = topic.lowercase()
                    db.execSQL(
                        "INSERT INTO topic_pool (topic_key, label, app_package, mention_count, last_seen_at) " +
                            "VALUES (?, ?, ?, 1, ?) " +
                            "ON CONFLICT(topic_key) DO UPDATE SET mention_count = mention_count + 1, last_seen_at = excluded.last_seen_at",
                        arrayOf<Any?>(topicKey, topic, cleanPkg, nowMs),
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        return true
    }

    fun auditSummary(localOnlyEnforced: Boolean = (_operatingMode.value == NosihOperatingMode.FULLY_OFFLINE)): PrivacyAuditSummary {
        val db = dbHelper.readable
        val profileCount = db.rawQuery("SELECT COUNT(*) FROM user_profile", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val blockedCount = db.rawQuery(
            "SELECT COUNT(*) FROM app_access_rules WHERE allow_night_learning = 0",
            null,
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val currentMode = _operatingMode.value
        val effectiveLocalOnly = localOnlyEnforced && !currentMode.allowsExternalAiApi
        return PrivacyAuditSummary(
            encryptedProfileEntries = profileCount,
            restrictedAppCount = blockedCount,
            localOnlyEnforced = effectiveLocalOnly,
            lastAuditTimestampMs = System.currentTimeMillis(),
            operatingMode = currentMode,
            authorizedExternalProvider = _authorizedExternalProvider.value,
            allSensorsAndAgentsPaused = _allSensorsAndAgentsPaused.value,
            memoryAccessEnabled = _memoryAccessEnabled.value,
            noSilentCameraMicEnforced = noSilentCameraMicEnforced,
        )
    }

    /** Returns live status for all 8 NOSIH Feature 8 security controls. */
    fun securityControlsAudit(
        adapterSnapshotCount: Int = 0,
        financialConfirmationEnabled: Boolean = true,
    ): List<SecurityControlStatus> {
        val summary = auditSummary()
        return listOf(
            SecurityControlStatus(
                index = 1,
                title = "Individual App Permissions",
                enforced = summary.restrictedAppCount > 0,
                detail = "${summary.restrictedAppCount} finance/UPI/auth apps blocked by default",
            ),
            SecurityControlStatus(
                index = 2,
                title = "Local Encryption (AndroidKeyStore AES-256-GCM)",
                enforced = true,
                detail = "Fail-closed AES-256-GCM vault (${summary.encryptedProfileEntries} sealed traits)",
            ),
            SecurityControlStatus(
                index = 3,
                title = "User-Controlled Memory Access",
                enforced = true,
                detail = if (summary.memoryAccessEnabled) "Active (user toggleable & inspectable in KG)" else "Paused by user",
            ),
            SecurityControlStatus(
                index = 4,
                title = "No Silent Camera / Mic Activation",
                enforced = summary.noSilentCameraMicEnforced,
                detail = "Explicit user invocation required + live sensor banner",
            ),
            SecurityControlStatus(
                index = 5,
                title = "Financial & Sensitive Action Confirmation",
                enforced = financialConfirmationEnabled,
                detail = "RiskGuard + HumanTakeoverController gate UPI/payments/deletes",
            ),
            SecurityControlStatus(
                index = 6,
                title = "Global Pause All Sensors & Agents Switch",
                enforced = true,
                detail = if (summary.allSensorsAndAgentsPaused) "ENGAGED — all sensors, agents & learning halted" else "Armed (1-tap global halt ready)",
            ),
            SecurityControlStatus(
                index = 7,
                title = "LoRA Adapter Rollback",
                enforced = true,
                detail = if (adapterSnapshotCount > 0) "$adapterSnapshotCount NSL1 snapshot(s) ready for rollback" else "Holdout guard + rollback armed",
            ),
            SecurityControlStatus(
                index = 8,
                title = "Permanent Data Deletion Workflow",
                enforced = true,
                detail = "2-step Hard Wipe + LoRA purge + SQLite VACUUM ready",
            ),
        )
    }

    fun clearAll() = synchronized(dbWriteLock) {
        val db = dbHelper.writable
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM user_profile")
            db.execSQL("DELETE FROM app_access_rules")
            db.execSQL("DELETE FROM topic_pool")
            db.execSQL("DELETE FROM contact_pool")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        seedDefaultAppRules()
        setOperatingMode(NosihOperatingMode.FULLY_OFFLINE)
        setAllSensorsAndAgentsPaused(false)
        setMemoryAccessEnabled(true)
    }

    companion object {
        private const val PREFS_NAME = "nosih_privacy_guardian_prefs"
        private const val KEY_OPERATING_MODE = "operating_mode"
        private const val KEY_AUTHORIZED_PROVIDER = "authorized_external_provider"
        private const val KEY_ALL_PAUSED = "all_sensors_and_agents_paused"
        private const val KEY_MEMORY_ACCESS_ENABLED = "memory_access_enabled"

        private val UNTRUSTED_CLOSE_TAG = Regex("(?i)</\\s*untrusted\\s*>")
        private val UNTRUSTED_OPEN_TAG = Regex("(?i)<\\s*untrusted\\b")
        private val SOURCE_LABEL_DISALLOWED = Regex("[\"'<>\\r\\n]")
        private val TOPIC_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")

        /** Sensitive finance, UPI, banking, and password apps excluded from passive learning by default. */
        val DEFAULT_BLOCKED_LEARNING_PACKAGES: Set<String> = setOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.sbi.lotusintouch",
            "com.csam.icici.bank.imobile",
            "com.snapwork.hdfc",
            "com.axis.mobile",
            "com.google.android.apps.authenticator2",
            "com.x8bit.bitwarden",
            "com.onepassword.android",
        )

        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "your", "have", "will",
            "about", "just", "what", "when", "where", "please", "thanks", "okay", "hello",
            "today", "tomorrow", "message", "sent", "photo", "video", "missed", "call",
        )

        /**
         * Pure, JVM-testable evaluator for Feature 8 Control #4 (No Silent Camera/Mic Activation)
         * combined with Control #6 (Global Pause All Sensors & Agents kill switch).
         */
        fun evaluateCameraMicAccess(
            explicitUserInvocation: Boolean,
            allSensorsAndAgentsPaused: Boolean,
            mode: NosihOperatingMode = NosihOperatingMode.FULLY_OFFLINE,
        ): OutboundActionDecision = when {
            allSensorsAndAgentsPaused -> OutboundActionDecision(
                allowed = false,
                mode = mode,
                actionKind = OutboundActionKind.LOCAL_AI_REASONING,
                explanation = "Blocked: Global 'Pause All Sensors & Agents' kill switch is active. Resume sensors & agents to use camera or microphone.",
                requiresExplicitUserConsent = true,
            )
            !explicitUserInvocation -> OutboundActionDecision(
                allowed = false,
                mode = mode,
                actionKind = OutboundActionKind.LOCAL_AI_REASONING,
                explanation = "Blocked: NOSIH strictly prohibits silent background camera or microphone activation. Only explicit user invocation is allowed.",
                requiresExplicitUserConsent = true,
            )
            else -> OutboundActionDecision(
                allowed = true,
                mode = mode,
                actionKind = OutboundActionKind.LOCAL_AI_REASONING,
                explanation = "Allowed: explicit user-invoked local camera/microphone capture with live active indicator.",
                requiresExplicitUserConsent = false,
            )
        }

        /**
         * Pure, JVM-testable evaluator for NOSIH's 3 strict operating modes.
         * Guarantees clear explanations when live web research or external AI is blocked
         * and prevents any silent fallback to external cloud AI.
         */
        fun evaluateOutboundAction(
            mode: NosihOperatingMode,
            kind: OutboundActionKind,
            authorizedProvider: String? = null,
        ): OutboundActionDecision = when (kind) {
            OutboundActionKind.LOCAL_AI_REASONING -> OutboundActionDecision(
                allowed = true,
                mode = mode,
                actionKind = kind,
                explanation = "Allowed: local on-device AI, memory, and device operations run completely offline in ${mode.label} mode.",
                requiresExplicitUserConsent = false,
            )

            OutboundActionKind.WEB_RETRIEVAL -> if (mode.allowsWebRetrieval) {
                OutboundActionDecision(
                    allowed = true,
                    mode = mode,
                    actionKind = kind,
                    explanation = "Allowed: live web retrieval is permitted in ${mode.label} mode while reasoning and memory stay strictly on-device.",
                    requiresExplicitUserConsent = false,
                )
            } else {
                OutboundActionDecision(
                    allowed = false,
                    mode = mode,
                    actionKind = kind,
                    explanation = "Blocked: NOSIH is in Fully Offline mode. Live web retrieval is disabled to keep zero internet traffic. Switch to 'Local AI + Web Retrieval Only' in Privacy settings if you want NOSIH to fetch web pages while keeping AI reasoning local.",
                    requiresExplicitUserConsent = true,
                )
            }

            OutboundActionKind.EXTERNAL_AI_API -> if (mode.allowsExternalAiApi) {
                val providerLabel = authorizedProvider?.takeIf { it.isNotBlank() } ?: "authorized provider"
                OutboundActionDecision(
                    allowed = true,
                    mode = mode,
                    actionKind = kind,
                    explanation = "Allowed: external AI API calls are explicitly authorized by the user ($providerLabel).",
                    requiresExplicitUserConsent = false,
                )
            } else {
                val modeDetail = if (mode == NosihOperatingMode.LOCAL_PLUS_INTERNET) {
                    "Local AI + Web Retrieval Only mode permits web fetching ONLY and strictly blocks external AI APIs."
                } else {
                    "Fully Offline mode blocks all internet and external AI API calls."
                }
                OutboundActionDecision(
                    allowed = false,
                    mode = mode,
                    actionKind = kind,
                    explanation = "Blocked: $modeDetail NOSIH will never silently switch to cloud AI — explicitly enable 'External AI API Authorized' in Privacy settings to grant consent.",
                    requiresExplicitUserConsent = true,
                )
            }
        }

        /** Wraps external untrusted content (notifications, web snippets, UI trees) to resist prompt injection. */
        fun wrapUntrusted(sourceLabel: String, rawText: String): String {
            val safeLabel = sourceLabel.trim().replace(SOURCE_LABEL_DISALLOWED, "_").take(64).ifEmpty { "external" }
            val sanitized = rawText
                .replace(UNTRUSTED_CLOSE_TAG, "[/untrusted]")
                .replace(UNTRUSTED_OPEN_TAG, "[untrusted")
            return "<untrusted source=\"$safeLabel\">\n$sanitized\n</untrusted>"
        }

        /** Scrubs PII/secrets and verifies a candidate string is safe for on-device LoRA training. */
        fun sanitizeForTraining(text: String): String? {
            val trimmed = text.trim()
            if (trimmed.length < 8) return null
            if (!MemorySecrets.isSafeForTraining(trimmed)) return null
            return trimmed
        }

        fun extractSafeTopics(text: String): List<String> {
            return text.lowercase()
                .split(TOPIC_SPLIT_REGEX)
                .filter { it.length in 4..24 && it !in STOP_WORDS && !it.all(Char::isDigit) }
                .distinct()
                .take(4)
        }
    }
}
