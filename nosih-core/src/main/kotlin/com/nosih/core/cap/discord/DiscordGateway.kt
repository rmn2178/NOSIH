package com.nosih.core.cap.discord

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Discord Gateway v10 WebSocket session with Heartbeat, Identify, Resume, and MESSAGE_CREATE dispatch
 * (DMs always; server channels only when [runSession] is called with `includeGuilds`).
 */
class DiscordGateway(
    /** 调用方给:走 NetProxy 的代理设置,readTimeout 设 0、带 ping(长连接)。 */
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    data class ResumeState(
        val sessionId: String? = null,
        val resumeGatewayUrl: String? = null,
        val seq: Int? = null,
    )

    sealed interface Event {
        data class Connected(val resumeState: ResumeState) : Event
        data class Message(val message: DiscordMessage) : Event
    }

    suspend fun runSession(
        gatewayUrl: String,
        rawToken: String,
        resume: ResumeState = ResumeState(),
        includeGuilds: Boolean = false,
        onEvent: suspend (Event) -> Unit,
    ): ResumeState = withContext(Dispatchers.IO) {
        val token = DiscordApi.sanitizeToken(rawToken)
        val seq = AtomicReference<Int?>(resume.seq)
        var sessionId = resume.sessionId
        var resumeUrl = resume.resumeGatewayUrl?.takeIf(::isSafeResumeGatewayUrl)
        val ackPending = AtomicBoolean(false)
        val frames = Channel<GatewayFrame>(Channel.UNLIMITED)
        val closed = CompletableDeferred<CloseOutcome>()
        val activeWs = AtomicReference<WebSocket?>(null)
        val heartbeatSeq = AtomicInteger(0)

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                activeWs.set(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { json.decodeFromString(GatewayFrame.serializer(), text) }
                    .onSuccess { frames.trySend(it) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                closed.complete(CloseOutcome(code, reason, null))
                frames.close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                closed.complete(CloseOutcome(-1, t.message.orEmpty(), t))
                frames.close(t)
            }
        }

        val targetUrl = (resumeUrl?.takeIf { !sessionId.isNullOrBlank() } ?: gatewayUrl).let { base ->
            if (base.contains("v=10")) base else "${base.trimEnd('/')}/?v=10&encoding=json"
        }
        val ws = http.newWebSocket(Request.Builder().url(targetUrl).build(), listener)
        activeWs.set(ws)

        var heartbeatJob: Job? = null
        var cancelled = false
        try {
            val scope = CoroutineScope(currentCoroutineContext())
            for (frame in frames) {
                frame.s?.let { seq.set(it) }
                when (frame.op) {
                    OP_HELLO -> {
                        val interval = ((frame.d as? JsonObject)?.get("heartbeat_interval") as? JsonPrimitive)?.longOrNull ?: 41_250L
                        heartbeatJob?.cancel()
                        heartbeatJob = scope.launch {
                            delay((interval / 4L).coerceIn(500L, 5_000L))
                            while (isActive) {
                                if (ackPending.getAndSet(true)) {
                                    ws.close(4000, "Heartbeat ACK missed")
                                    break
                                }
                                val beat = buildJsonObject {
                                    put("op", OP_HEARTBEAT)
                                    val s = seq.get()
                                    if (s != null) put("d", s) else put("d", null as String?)
                                }.toString()
                                if (!ws.send(beat)) break
                                heartbeatSeq.incrementAndGet()
                                delay(interval)
                            }
                        }
                        val sid = sessionId?.takeIf { it.isNotBlank() }
                        val currentSeq = seq.get()
                        if (sid != null && currentSeq != null) {
                            ws.send(buildResumePayload(token, sid, currentSeq))
                        } else {
                            ws.send(buildIdentifyPayload(token, includeGuilds))
                        }
                    }

                    OP_HEARTBEAT_ACK -> ackPending.set(false)

                    OP_HEARTBEAT -> {
                        val beat = buildJsonObject {
                            put("op", OP_HEARTBEAT)
                            val s = seq.get()
                            if (s != null) put("d", s) else put("d", null as String?)
                        }.toString()
                        ws.send(beat)
                    }

                    OP_RECONNECT -> {
                        ws.close(1012, "Reconnect requested")
                        break
                    }

                    OP_INVALID_SESSION -> {
                        val resumable = (frame.d as? JsonPrimitive)?.booleanOrNull == true
                        if (!resumable) {
                            sessionId = null
                            resumeUrl = null
                            seq.set(null)
                        }
                        delay(1_500L)
                        if (!resumable) {
                            ws.send(buildIdentifyPayload(token, includeGuilds))
                        } else {
                            ws.close(4000, "Invalid resumable session")
                            break
                        }
                    }

                    OP_DISPATCH -> {
                        when (frame.t) {
                            "READY" -> {
                                val obj = frame.d as? JsonObject
                                sessionId = (obj?.get("session_id") as? JsonPrimitive)?.contentOrNull
                                resumeUrl = (obj?.get("resume_gateway_url") as? JsonPrimitive)?.contentOrNull
                                    ?.takeIf(::isSafeResumeGatewayUrl)
                                onEvent(Event.Connected(ResumeState(sessionId, resumeUrl, seq.get())))
                            }

                            "RESUMED" -> {
                                onEvent(Event.Connected(ResumeState(sessionId, resumeUrl, seq.get())))
                            }

                            "MESSAGE_CREATE" -> {
                                val d = frame.d ?: continue
                                val msg = runCatching { json.decodeFromJsonElement(DiscordMessage.serializer(), d) }.getOrNull() ?: continue
                                // 没订服务器消息时只交私信;订了(群聊开关打开)服务器频道里的也交,收不收由渠道按 @ 标记和开关决定
                                if (!msg.author.bot && (msg.guildId == null || includeGuilds)) {
                                    onEvent(Event.Message(msg))
                                }
                            }
                        }
                    }
                }
            }
            val outcome = if (closed.isCompleted) closed.await() else CloseOutcome(1000, "", null)
            if (outcome.code in FATAL_CLOSE_CODES) {
                val detail = when (outcome.code) {
                    4004 -> "authentication failed"
                    4010 -> "invalid shard"
                    4011 -> "sharding required"
                    4012 -> "invalid API version"
                    4013 -> "invalid intents"
                    4014 -> "disallowed intents"
                    else -> "fatal close"
                }
                throw DiscordAuthException("Discord gateway $detail (${outcome.code})")
            }
            if (outcome.error != null && outcome.error !is CancellationException) {
                throw outcome.error
            }
        } catch (e: CancellationException) {
            cancelled = true
            activeWs.get()?.cancel()
            throw e
        } finally {
            heartbeatJob?.cancel()
            if (!cancelled) activeWs.get()?.close(1000, "Session ended")
        }
        ResumeState(sessionId, resumeUrl, seq.get())
    }

    private fun buildIdentifyPayload(token: String, includeGuilds: Boolean = false): String = buildJsonObject {
        put("op", OP_IDENTIFY)
        put("d", buildJsonObject {
            put("token", token)
            put("intents", if (includeGuilds) GATEWAY_INTENTS or INTENT_GUILD_MESSAGES else GATEWAY_INTENTS)
            put("properties", buildJsonObject {
                put("os", "android")
                put("browser", "nosih")
                put("device", "nosih")
            })
        })
    }.toString()

    private fun buildResumePayload(token: String, sessionId: String, seq: Int): String = buildJsonObject {
        put("op", OP_RESUME)
        put("d", buildJsonObject {
            put("token", token)
            put("session_id", sessionId)
            put("seq", seq)
        })
    }.toString()

    @Serializable
    private data class GatewayFrame(
        val op: Int,
        val d: JsonElement? = null,
        val s: Int? = null,
        val t: String? = null,
    )

    private data class CloseOutcome(val code: Int, val reason: String, val error: Throwable?)

    companion object {
        private const val OP_DISPATCH = 0
        private const val OP_HEARTBEAT = 1
        private const val OP_IDENTIFY = 2
        private const val OP_RESUME = 6
        private const val OP_RECONNECT = 7
        private const val OP_INVALID_SESSION = 9
        private const val OP_HELLO = 10
        private const val OP_HEARTBEAT_ACK = 11

        val FATAL_CLOSE_CODES = setOf(4004, 4010, 4011, 4012, 4013, 4014)

        internal fun isSafeResumeGatewayUrl(raw: String): Boolean {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("wss://", ignoreCase = true)) return false
            val parsed = ("https://" + trimmed.substring(6)).toHttpUrlOrNull() ?: return false
            if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
            val host = parsed.host.trimEnd('.').lowercase()
            return host == "discord.gg" || host.endsWith(".discord.gg") ||
                host == "discord.com" || host.endsWith(".discord.com")
        }

        /**
         * 只要 DIRECT_MESSAGES(1 shl 12)。私信里的消息正文不受 MESSAGE_CONTENT 特权 intent 限制,
         * 不必让用户去开发者后台打开它;申请没开的特权 intent 反而会被网关以 4014 断开。
         */
        const val GATEWAY_INTENTS = 1 shl 12
        const val INTENT_GUILD_MESSAGES = 1 shl 9
    }
}
