package com.nosih.core.search

import com.nosih.core.net.NetProxy
import com.nosih.core.net.PublicAddressPolicy
import com.nosih.core.net.awaitBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import java.io.IOException

/**
 * 不经任何服务、直接用 HTTP 取一页,HTML 经 [HtmlReader] 读成文字;纯文本、JSON、XML 原样给。
 * 不跑脚本:非 2xx、不是网页的内容、要跑脚本才出内容(或被拦了)都算没取到,由 web_fetch 让模型改用浏览器。
 * 正文短本身不算:本来就短的静态页照常给,见 [needsScripts]。
 */
class DirectFetch(
    private val client: OkHttpClient = NetProxy.shared.client(),
    private val allowLoopbackForTest: Boolean = false,
) : WebFetch {
    private val safeDns = PublicAddressPolicy.guardedDns(client.dns, allowLoopback = allowLoopbackForTest)
    private val safeClient: OkHttpClient = client.newBuilder()
        .dns(safeDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun fetch(url: String): WebFetchResult {
        val initial = WebFetch.parseUrl(url)
            ?: return WebFetchResult.Failure("invalid_url", "Enter an HTTP or HTTPS address.")
        PublicAddressPolicy.refusal(initial.toString(), allowLoopback = allowLoopbackForTest)?.let {
            return WebFetchResult.Failure("blocked_address", it)
        }
        var current = initial
        return try {
            for (hop in 0..MAX_REDIRECTS) {
                withContext(Dispatchers.IO) {
                    PublicAddressPolicy.preValidateIfProxied(safeClient, current, safeDns)
                }
                val request = Request.Builder().url(current)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5")
                    .get().build()
                val step = safeClient.newCall(request).awaitBody(TIMEOUT_SEC) { response ->
                    if (response.code in REDIRECT_CODES) {
                        val location = response.header("Location")
                            ?: return@awaitBody Step.Done(WebFetchResult.Failure("http_error", "The page returned HTTP ${response.code}."))
                        val next = current.resolve(location)
                            ?.takeIf { WebFetch.parseUrl(it.toString()) != null }
                            ?: return@awaitBody Step.Done(WebFetchResult.Failure("invalid_url", "The page redirected to an invalid address."))
                        PublicAddressPolicy.refusal(next.toString(), allowLoopback = allowLoopbackForTest)?.let {
                            return@awaitBody Step.Done(WebFetchResult.Failure("blocked_address", it))
                        }
                        Step.Redirect(next)
                    } else {
                        Step.Done(read(initial.toString(), response))
                    }
                }
                when (step) {
                    is Step.Done -> return step.result
                    is Step.Redirect -> {
                        if (hop == MAX_REDIRECTS) {
                            return WebFetchResult.Failure("too_many_redirects", "The page redirected too many times.")
                        }
                        current = step.next
                    }
                }
            }
            WebFetchResult.Failure("too_many_redirects", "The page redirected too many times.")
        } catch (e: PublicAddressPolicy.BlockedAddress) {
            WebFetchResult.Failure("blocked_address", e.message ?: "Blocked local or private network address.")
        } catch (e: IOException) {
            WebFetchResult.Failure("unreachable", "The page could not be reached (${e.javaClass.simpleName}).")
        }
    }

    private sealed interface Step {
        data class Done(val result: WebFetchResult) : Step
        data class Redirect(val next: okhttp3.HttpUrl) : Step
    }

    private fun read(requested: String, response: Response): WebFetchResult {
        val final = response.request.url.toString()
        if (!response.isSuccessful) {
            return WebFetchResult.Failure("http_error", "The page returned HTTP ${response.code}.")
        }
        val body = response.body ?: return WebFetchResult.Failure("no_text", "The page returned no content.")
        val type = body.contentType()
        val mime = type?.let { "${it.type}/${it.subtype}".lowercase() }
        val source = body.source()
        // 超过上限的只读前面这些:长页的正文大多在前面,整页报失败反而什么都拿不到;没读完的由 [WebPage.cut] 告诉模型
        val cut = source.request(MAX_BYTES + 1)
        val bytes = source.buffer.readByteArray(minOf(source.buffer.size, MAX_BYTES))
        return when {
            mime == null || mime == "text/html" || mime == "application/xhtml+xml" -> {
                val doc = Jsoup.parse(bytes.inputStream(), type?.charset()?.name(), final)
                // 脚本的迹象要在读正文之前看:读的时候 script、noscript 会被拿掉
                val signs = ScriptSigns(doc.select("noscript").isNotEmpty(), doc.select("script").sumOf { it.data().length })
                val page = HtmlReader.read(doc)
                if (needsScripts(page.text, signs)) {
                    WebFetchResult.Failure(
                        "no_text",
                        "Only ${page.text.length} characters of text came back without running the page's scripts; " +
                            "the page probably needs JavaScript, a sign-in, or blocks plain fetches.",
                    )
                } else {
                    WebFetchResult.Success(WebPage(requested, final, page.title, page.text, page.links, cut))
                }
            }
            mime.startsWith("text/") || mime.endsWith("/json") || mime.endsWith("+json") || mime.endsWith("/xml") || mime.endsWith("+xml") -> {
                val text = String(bytes, type.charset() ?: Charsets.UTF_8).trim()
                if (text.isEmpty()) WebFetchResult.Failure("no_text", "The page returned no text.")
                else WebFetchResult.Success(WebPage(requested, final, "", text, cut = cut))
            }
            else -> WebFetchResult.Failure("unsupported_content", "The address returned $mime, not a readable page.")
        }
    }

    internal data class ScriptSigns(val noscript: Boolean, val inlineScriptChars: Int)

    companion object {
        /**
         * 不跑脚本读出来的正文是不是没取到内容:一个字没有;或者字少、页面又显出要靠脚本出内容的样子
         * (有 `<noscript>` 提示,或内联脚本比正文还长,如单页应用的壳、人机验证页)。字少但没有这些迹象的是本来就短的页。
         */
        internal fun needsScripts(text: String, signs: ScriptSigns): Boolean =
            text.isEmpty() || (text.length < MIN_HTML_CHARS && (signs.noscript || signs.inlineScriptChars > text.length))

        /** 只读这么多字节:够一篇长文的 HTML,不把超大文件整个拉下来。 */
        private const val MAX_BYTES = 3L * 1024 * 1024
        /** HTML 读出来少于这么多字时,再看有没有要靠脚本的迹象(见 [needsScripts])。 */
        const val MIN_HTML_CHARS = 200
        private const val TIMEOUT_SEC = 30
        private const val MAX_REDIRECTS = 10
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        /** 不少网站拒绝认不出的客户端:按安卓上的 Chrome 报。 */
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
