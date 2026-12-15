package com.nosih.core.cap.mcp

import com.nosih.core.model.oauth.Pkce
import com.nosih.core.net.PublicAddressPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** OAuth 失败;消息只带错误类别/代码,不带令牌或响应正文。 */
class McpOAuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 一次 OAuth 登录的随机值。[redirectUri] 是本机回调地址。 */
data class McpOAuthAttempt(
    val state: String,
    val verifier: String,
    val redirectUri: String,
) {
    val challenge: String get() = Pkce.challenge(verifier)
}

/** 授权服务器的端点(RFC 8414 / RFC 9728 发现结果)。 */
data class McpOAuthServer(
    val authorizationEndpoint: HttpUrl,
    val tokenEndpoint: HttpUrl,
    val registrationEndpoint: HttpUrl?,
    val resource: HttpUrl?,
    val scope: String? = null,
)

/** 动态注册得到的公开客户端(RFC 7591)。 */
data class McpOAuthRegistration(val clientId: String, val clientSecret: String?)

/** 加密存储的令牌;刷新时只需要 tokenEndpoint、clientId 和 refreshToken。 */
@Serializable
data class McpOAuthTokens(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtMs: Long? = null,
    val clientId: String,
    val clientSecret: String? = null,
    val tokenEndpoint: String,
    val resource: String? = null,
) {
    fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs == null || nowMs < expiresAtMs - 60_000
}

/**
 * MCP 的 OAuth 2.1 客户端(RFC 9728 资源元数据 → RFC 8414 授权服务器元数据 → RFC 7591 动态注册 → PKCE 授权码)。
 *
 * 只做公开客户端:注册时 `token_endpoint_auth_method=none`,不保存密钥(个别服务器仍会给 client_secret,原样带上)。
 * 所有端点必须是 HTTPS 且非回环;只有当 MCP server 地址本身就是回环时才允许回环端点。令牌只进内存/加密存储,不进日志。
 */
class McpOAuth(
    private val http: OkHttpClient,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val publicDns = PublicAddressPolicy.guardedDns(http.dns, allowLoopback = false)
    private val loopbackDns = PublicAddressPolicy.guardedDns(http.dns, allowLoopback = true)
    private val client = http.newBuilder()
        .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .dns(publicDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val loopbackClient = http.newBuilder()
        .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .dns(loopbackDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /** 从 MCP server 地址发现授权服务器;没有资源元数据时退回 server 同源。 */
    suspend fun discover(serverUrl: HttpUrl): McpOAuthServer {
        val allowLoopback = isLoopbackHost(serverUrl.host)
        requireSafeEndpoint(serverUrl, allowLoopback)
        val resourceMetadata = fetchMetadata(
            listOfNotNull(
                serverUrl.newBuilder().encodedPath("/.well-known/oauth-protected-resource").query(null).build(),
                serverUrl.newBuilder().encodedPath("/.well-known/oauth-protected-resource" + serverUrl.encodedPath).query(null).build()
                    .takeIf { serverUrl.encodedPath.isNotEmpty() && serverUrl.encodedPath != "/" },
            ),
            allowLoopback = allowLoopback,
        ) ?: probeResourceMetadata(serverUrl, allowLoopback = allowLoopback)
        val authServer = (resourceMetadata?.get("authorization_servers") as? kotlinx.serialization.json.JsonArray)
            ?.firstOrNull()?.jsonPrimitive?.contentOrNull
            ?.toHttpUrlOrNull()
            ?: serverUrl.newBuilder().encodedPath("/").query(null).build()
        val metadata = fetchMetadata(authServerMetadataUrls(authServer), allowLoopback = allowLoopback)
            ?: throw McpOAuthException("oauth_server_metadata_missing")
        val authorization = metadata["authorization_endpoint"]?.jsonPrimitive?.contentOrNull?.toHttpUrlOrNull()
            ?: throw McpOAuthException("oauth_authorization_endpoint_missing")
        val token = metadata["token_endpoint"]?.jsonPrimitive?.contentOrNull?.toHttpUrlOrNull()
            ?: throw McpOAuthException("oauth_token_endpoint_missing")
        requireSafeEndpoint(authorization, allowLoopback)
        requireSafeEndpoint(token, allowLoopback)
        val registration = metadata["registration_endpoint"]?.jsonPrimitive?.contentOrNull?.toHttpUrlOrNull()
            ?.also { requireSafeEndpoint(it, allowLoopback) }
        val resource = (resourceMetadata?.get("resource") as? JsonPrimitive)?.contentOrNull?.toHttpUrlOrNull() ?: serverUrl
        val scopes = (resourceMetadata?.get("scopes_supported") as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.filter { it.isNotBlank() }
            ?.joinToString(" ")
            ?.takeIf { it.isNotEmpty() }
        return McpOAuthServer(authorization, token, registration, resource, scopes)
    }

    /** 动态注册公开客户端;redirect URI 用本机回调。 */
    suspend fun register(server: McpOAuthServer, redirectUri: String, clientName: String = "NOSIH"): McpOAuthRegistration {
        val endpoint = server.registrationEndpoint ?: throw McpOAuthException("oauth_registration_unsupported")
        val allowLoopback = server.resource?.let { isLoopbackHost(it.host) } ?: false
        requireSafeEndpoint(endpoint, allowLoopback)
        val body = JsonObject(
            mapOf(
                "client_name" to JsonPrimitive(clientName),
                "redirect_uris" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive(redirectUri))),
                "grant_types" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("authorization_code"), JsonPrimitive("refresh_token"))),
                "response_types" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("code"))),
                "token_endpoint_auth_method" to JsonPrimitive("none"),
            ),
        )
        val (status, text) = postJson(endpoint, body.toString(), "application/json", allowLoopback)
        if (status !in 200..299) throw McpOAuthException("oauth_registration_http_$status")
        val root = parseObject(text) ?: throw McpOAuthException("oauth_registration_invalid")
        val clientId = root["client_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: throw McpOAuthException("oauth_registration_no_client")
        return McpOAuthRegistration(clientId, root["client_secret"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() })
    }

    /** 授权页地址(PKCE S256 + state + RFC 8707 resource)。 */
    fun authorizeUrl(
        server: McpOAuthServer,
        registration: McpOAuthRegistration,
        attempt: McpOAuthAttempt,
        resource: HttpUrl?,
    ): String = server.authorizationEndpoint.newBuilder()
        .addQueryParameter("response_type", "code")
        .addQueryParameter("client_id", registration.clientId)
        .addQueryParameter("redirect_uri", attempt.redirectUri)
        .addQueryParameter("code_challenge", attempt.challenge)
        .addQueryParameter("code_challenge_method", "S256")
        .addQueryParameter("state", attempt.state)
        .apply { resource?.let { addQueryParameter("resource", it.toString()) } }
        .apply { server.scope?.let { addQueryParameter("scope", it) } }
        .build().toString()

    /** 用授权码换令牌。 */
    suspend fun exchange(
        server: McpOAuthServer,
        registration: McpOAuthRegistration,
        code: String,
        attempt: McpOAuthAttempt,
        resource: HttpUrl?,
    ): McpOAuthTokens {
        val allowLoopback = (resource ?: server.resource)?.let { isLoopbackHost(it.host) } ?: false
        requireSafeEndpoint(server.tokenEndpoint, allowLoopback)
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", attempt.redirectUri)
            .add("client_id", registration.clientId)
            .apply { registration.clientSecret?.let { add("client_secret", it) } }
            .add("code_verifier", attempt.verifier)
            .apply { resource?.let { add("resource", it.toString()) } }
            .build()
        return readTokens(postForm(server.tokenEndpoint, form, allowLoopback), registration, server.tokenEndpoint, resource)
    }

    /** 用 refresh token 换新 access token;服务器没给新 refresh token 时沿用旧的。 */
    suspend fun refresh(tokens: McpOAuthTokens, allowLoopback: Boolean = false): McpOAuthTokens {
        val refresh = tokens.refreshToken?.takeIf { it.isNotBlank() } ?: throw McpOAuthException("oauth_refresh_missing")
        val endpoint = tokens.tokenEndpoint.toHttpUrlOrNull()
            ?: throw McpOAuthException("oauth_token_endpoint_invalid")
        val loopbackAllowed = allowLoopback || (tokens.resource?.toHttpUrlOrNull()?.let { isLoopbackHost(it.host) } ?: false)
        requireSafeEndpoint(endpoint, loopbackAllowed)
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .add("client_id", tokens.clientId)
            .apply { tokens.clientSecret?.let { add("client_secret", it) } }
            .apply { tokens.resource?.let { add("resource", it) } }
            .build()
        val registration = McpOAuthRegistration(tokens.clientId, tokens.clientSecret)
        val next = readTokens(postForm(endpoint, form, loopbackAllowed), registration, endpoint, tokens.resource?.toHttpUrlOrNull())
        return next.copy(refreshToken = next.refreshToken ?: refresh)
    }

    /** 用户拒绝或回调带错误:只认 state 对得上的。 */
    fun readCallbackError(params: Map<String, String>, attempt: McpOAuthAttempt): McpOAuthException? {
        val state = params["state"]
        if (state != attempt.state) return McpOAuthException("oauth_state_mismatch")
        val code = params["code"]?.takeIf { it.isNotBlank() }
        if (code != null) return null
        return McpOAuthException("oauth_denied_" + (params["error"]?.take(40) ?: "no_code"))
    }

    /** 回调里取授权码;state 必须匹配。 */
    fun readCode(params: Map<String, String>, attempt: McpOAuthAttempt): String {
        if (params["state"] != attempt.state) throw McpOAuthException("oauth_state_mismatch")
        return params["code"]?.takeIf { it.isNotBlank() } ?: throw McpOAuthException("oauth_no_code")
    }

    fun newAttempt(redirectUri: String) =
        McpOAuthAttempt(Pkce.state(), Pkce.verifier(), redirectUri)

    private suspend fun readTokens(
        response: OAuthHttp,
        registration: McpOAuthRegistration,
        tokenEndpoint: HttpUrl,
        resource: HttpUrl?,
    ): McpOAuthTokens {
        if (response.code !in 200..299) {
            val error = runCatching { parseObject(response.body)?.get("error")?.jsonPrimitive?.contentOrNull }.getOrNull()
            throw McpOAuthException("oauth_token_http_${response.code}" + (error?.let { "_$it" } ?: ""))
        }
        val root = parseObject(response.body) ?: throw McpOAuthException("oauth_token_invalid")
        val access = root["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: throw McpOAuthException("oauth_token_missing")
        val expiresIn = root["expires_in"]?.jsonPrimitive?.longOrNull
        return McpOAuthTokens(
            accessToken = access,
            refreshToken = root["refresh_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            expiresAtMs = expiresIn?.takeIf { it > 0 }?.let { now() + it * 1000 - 30_000 },
            clientId = registration.clientId,
            clientSecret = registration.clientSecret,
            tokenEndpoint = tokenEndpoint.toString(),
            resource = resource?.toString(),
        )
    }

    /**
     * 授权服务器元数据的地址,按 MCP 规范的先后试。issuer 带路径(如 `https://auth.example.com/tenant1`)时,
     * RFC 8414 把 well-known 插在主机和路径之间,OpenID 先同样插入、再按 OIDC Discovery 接在路径后面;
     * 不带路径时就是根上的两处。
     */
    private fun authServerMetadataUrls(issuer: HttpUrl): List<HttpUrl> {
        val path = issuer.encodedPath.trimEnd('/')
        fun at(p: String) = issuer.newBuilder().encodedPath(p).query(null).build()
        return listOfNotNull(
            at("/.well-known/oauth-authorization-server$path"),
            at("/.well-known/openid-configuration$path"),
            if (path.isEmpty()) null else at("$path/.well-known/openid-configuration"),
        )
    }

    private suspend fun fetchMetadata(urls: List<HttpUrl>, allowLoopback: Boolean): JsonObject? {
        for (url in urls) {
            requireSafeEndpoint(url, allowLoopback)
            val response = try {
                get(url, allowLoopback)
            } catch (e: IOException) {
                continue
            }
            if (response.code !in 200..299) continue
            return parseObject(response.body)
        }
        return null
    }

    /** 资源元数据不在 well-known 时,按 MCP 规范从 401 的 WWW-Authenticate 里找 `resource_metadata`。 */
    private suspend fun probeResourceMetadata(serverUrl: HttpUrl, allowLoopback: Boolean): JsonObject? {
        val response = try {
            executeRaw(
                Request.Builder().url(serverUrl)
                    .header("Accept", "application/json, text/event-stream").get().build(),
                allowLoopback,
            )
        } catch (e: IOException) {
            return null
        }
        if (response.code != 401) return null
        val header = response.headers["WWW-Authenticate"] ?: return null
        val match = Regex("""resource_metadata=(?:"([^"]+)"|([^,\s]+))""").find(header) ?: return null
        val url = (match.groupValues[1].ifEmpty { match.groupValues[2] }).toHttpUrlOrNull() ?: return null
        return fetchMetadata(listOf(url), allowLoopback = allowLoopback)
    }

    private fun requireSafeEndpoint(url: HttpUrl, allowLoopback: Boolean) {
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            throw McpOAuthException("oauth_insecure_endpoint")
        }
        if (PublicAddressPolicy.refusal(url.toString(), allowLoopback) != null ||
            PublicAddressPolicy.blockedHost(url.host, allowLoopback)
        ) {
            throw McpOAuthException("oauth_insecure_endpoint")
        }
        if (isLoopbackHost(url.host)) {
            if (allowLoopback && (url.isHttps || url.scheme == "http")) return
            throw McpOAuthException("oauth_insecure_endpoint")
        }
        if (url.isHttps) return
        throw McpOAuthException("oauth_insecure_endpoint")
    }

    private suspend fun get(url: HttpUrl, allowLoopback: Boolean): OAuthHttp = executeRaw(
        Request.Builder().url(url).header("Accept", "application/json").get().build(),
        allowLoopback,
    )

    private suspend fun postForm(url: HttpUrl, form: FormBody, allowLoopback: Boolean): OAuthHttp = executeRaw(
        Request.Builder().url(url).header("Accept", "application/json").post(form).build(),
        allowLoopback,
    )

    private suspend fun postJson(url: HttpUrl, body: String, type: String, allowLoopback: Boolean): OAuthHttp = executeRaw(
        Request.Builder().url(url).header("Accept", "application/json")
            .post(body.toRequestBody(type.toMediaType())).build(),
        allowLoopback,
    )

    private suspend fun executeRaw(request: Request, allowLoopback: Boolean): OAuthHttp {
        val targetClient = if (allowLoopback) loopbackClient else client
        val targetDns = if (allowLoopback) loopbackDns else publicDns
        try {
            withContext(Dispatchers.IO) {
                PublicAddressPolicy.preValidateIfProxied(targetClient, request.url, targetDns)
            }
        } catch (e: PublicAddressPolicy.BlockedAddress) {
            throw McpOAuthException("oauth_insecure_endpoint", e)
        }
        val call = targetClient.newCall(request)
        return try {
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (!cont.isActive) {
                            response.close()
                            return
                        }
                        val result = try {
                            response.use { res ->
                                val body = res.body
                                val text = if (body == null) {
                                    ""
                                } else {
                                    val source = body.source()
                                    if (source.request(MAX_RESPONSE_BYTES + 1)) {
                                        throw McpOAuthException("oauth_response_too_large")
                                    }
                                    val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                                    source.readString(charset)
                                }
                                OAuthHttp(res.code, text, res.headers)
                            }
                        } catch (e: Exception) {
                            if (cont.isActive) cont.resumeWithException(e)
                            return
                        }
                        if (cont.isActive) cont.resume(result)
                    }
                })
            }
        } catch (e: PublicAddressPolicy.BlockedAddress) {
            throw McpOAuthException("oauth_insecure_endpoint", e)
        }
    }

    private data class OAuthHttp(val code: Int, val body: String, val headers: okhttp3.Headers)

    private fun parseObject(text: String): JsonObject? =
        runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    private fun isLoopbackHost(host: String): Boolean = PublicAddressPolicy.isLoopbackHost(host)

    companion object {
        const val MAX_RESPONSE_BYTES = 1L shl 20
    }
}
