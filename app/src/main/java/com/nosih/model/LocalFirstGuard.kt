/**
 * Strict local-first runtime enforcement guard preventing silent cloud AI or web requests
 * while NOSIH is operating in FULLY_OFFLINE or local-only mode.
 */
package com.nosih.model

import com.nosih.NosihRuntime
import com.nosih.privacy.OutboundActionKind
import java.net.URI

/**
 * Runtime enforcement gate for NOSIH's Strict Local-First Guarantee.
 *
 * Cloud clients ([OpenAiResponsesClient], [ChatCompletionsClient], [ClaudeClient]) call this guard
 * before opening any network request:
 * - Loopback endpoints (`localhost`, `127.0.0.1`, `::1`) are always permitted so on-device
 *   `llama-server` / local inference daemons work seamlessly offline.
 * - Remote cloud AI endpoints are hard-blocked with a clear, non-retryable [ModelException]
 *   whenever [NosihRuntime] is initialized and either [NosihRuntime.localOnlyMode] is enabled
 *   or [NosihRuntime.privacyGuardian] disallows [OutboundActionKind.EXTERNAL_AI_API].
 * - Hosted web search is blocked with a clear, non-retryable [ModelException] whenever
 *   [NosihRuntime.privacyGuardian] disallows [OutboundActionKind.WEB_RETRIEVAL].
 *
 * When [NosihRuntime.isReady] is `false` (for example in isolated JVM unit tests), checks are
 * skipped so pure client unit tests continue to run against local mock servers without Android init.
 */
object LocalFirstGuard {

    /** Stable [ModelException.code] emitted when a cloud AI request is blocked in offline/local-only mode. */
    const val OFFLINE_CLOUD_BLOCKED = "nosih_offline_cloud_blocked"

    /** Stable [ModelException.code] emitted when internet/web search is requested in offline mode. */
    const val OFFLINE_WEB_BLOCKED = "nosih_offline_web_blocked"

    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "::1", "[::1]")

    /**
     * Returns `true` if [url] explicitly targets a local loopback interface on this device.
     */
    fun isLoopbackUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url.trim()).host?.lowercase() }.getOrNull() ?: return false
        return host in LOOPBACK_HOSTS
    }

    /**
     * Enforces that an external/cloud AI call to [baseUrl] is explicitly authorized.
     * Local loopback URLs are always allowed. Throws a non-retryable [ModelException]
     * if NOSIH is running in `FULLY_OFFLINE` / local-only mode.
     */
    fun enforceExternalAiAllowed(baseUrl: String?) {
        if (isLoopbackUrl(baseUrl)) return
        if (!NosihRuntime.isReady) return

        val decision = NosihRuntime.privacyGuardian.checkOutboundAction(OutboundActionKind.EXTERNAL_AI_API)
        if (NosihRuntime.localOnlyMode.value || !decision.allowed) {
            val detail = if (!decision.allowed) {
                decision.explanation
            } else {
                "Blocked by NOSIH local-only mode: cloud AI requests are disabled while running fully offline."
            }
            throw ModelException(
                status = null,
                message = detail,
                code = OFFLINE_CLOUD_BLOCKED,
                retryable = false,
            )
        }
    }

    /**
     * Enforces that internet/web search is permitted under the active [com.nosih.privacy.NosihOperatingMode].
     * Throws a non-retryable [ModelException] with a clear explanation if web access is requested offline.
     */
    fun enforceWebSearchAllowed(webSearchRequested: Boolean) {
        if (!webSearchRequested) return
        if (!NosihRuntime.isReady) return

        val decision = NosihRuntime.privacyGuardian.checkOutboundAction(OutboundActionKind.WEB_RETRIEVAL)
        if (!decision.allowed) {
            throw ModelException(
                status = null,
                message = decision.explanation,
                code = OFFLINE_WEB_BLOCKED,
                retryable = false,
            )
        }
    }
}
