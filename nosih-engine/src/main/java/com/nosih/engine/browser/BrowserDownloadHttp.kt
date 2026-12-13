package com.nosih.engine.browser

import com.nosih.engine.nosih.NosihAgentBridge
import okhttp3.OkHttpClient
import java.io.IOException

/** Redirects can keep downloading, but only the original origin may receive WebView cookies. */
internal fun browserDownloadClient(http: OkHttpClient, cookies: (String) -> String?): OkHttpClient =
    http.newBuilder().addNetworkInterceptor { chain ->
        val request = chain.request()
        val origin = chain.call().request().url
        val url = request.url
        if (NosihAgentBridge.isExternalNetworkBlocked(url.toString())) {
            throw IOException("External downloads are blocked in fully offline mode")
        }
        val outgoing = request.newBuilder().removeHeader("Cookie")
        if (url.scheme == origin.scheme && url.host == origin.host && url.port == origin.port) {
            cookies(url.toString())?.takeIf { it.isNotBlank() }?.let { outgoing.header("Cookie", it) }
        }
        chain.proceed(outgoing.build())
    }.build()
