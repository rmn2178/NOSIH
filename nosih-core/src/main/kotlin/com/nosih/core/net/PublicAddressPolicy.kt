package com.nosih.core.net

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException

/**
 * 公共网络地址策略:只允许 http(s)、不带 userinfo、且非本机/局域网/保留段的地址。
 *
 * 代理软件(Clash/mihomo、sing-box、Surge 等)的 Fake-IP 模式把每个域名先解析成一个假地址,连接时再换回域名走代理。
 * 这些假地址落在 198.18.0.0/15(RFC 2544 基准测试段)、fc00::/8、fdfe:dcba:9876::/64 这类不属于任何真实局域网的段里,
 * 照常放行;真正的本机、局域网段照旧拦。
 */
object PublicAddressPolicy {
    /** 不能取的原因;能取为 null。 */
    fun refusal(url: String, allowLoopback: Boolean = false): String? {
        val parsed = url.trim().toHttpUrlOrNull() ?: return "not a web address"
        if (parsed.scheme != "http" && parsed.scheme != "https") return "only http/https URLs are allowed"
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return "URL must not contain credentials"
        val host = parsed.host
        return if (blockedHost(host, allowLoopback)) "$host is a local or private network address" else null
    }

    /** 是否为本机回环主机名或回环字面 IP。 */
    fun isLoopbackHost(host: String): Boolean {
        val h = normalizeHost(host)
        if (h.isEmpty()) return false
        if (h == "localhost" || h.endsWith(".localhost")) return true
        if (!IPV4.matches(h) && ':' !in h) return false
        val a = runCatching { InetAddress.getByName(h) }.getOrNull() ?: return false
        return a.isLoopbackAddress
    }

    /** 本机或局域网的名字,或字面上就是内网/保留的 IP。普通域名要等解析后由 [guardedDns] 判。 */
    fun blockedHost(host: String, allowLoopback: Boolean = false): Boolean {
        val h = normalizeHost(host)
        if (h.isEmpty()) return true
        if (allowLoopback && isLoopbackHost(h)) return false
        if (h == "localhost" || LOCAL_SUFFIXES.any { h.endsWith(it) }) return true
        if (NUMERIC_OR_HEX_IPV4.matches(h) && h.split('.').any { NON_DECIMAL_IPV4_PART.matches(it) }) return true
        if (!IPV4.matches(h) && ':' !in h) return false
        // 字面 IP:getByName 不查 DNS
        val a = runCatching { InetAddress.getByName(h) }.getOrNull() ?: return true
        return blockedAddress(a, allowLoopback)
    }

    fun blockedAddress(a: InetAddress, allowLoopback: Boolean = false): Boolean {
        if (allowLoopback && a.isLoopbackAddress) return false
        if (a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return true
        val b = a.address
        return when (a) {
            is Inet4Address -> blockedV4(b)
            is Inet6Address -> {
                val u0 = b[0].toInt() and 0xff
                val u1 = b[1].toInt() and 0xff
                val u2 = b[2].toInt() and 0xff
                val u3 = b[3].toInt() and 0xff
                val u4 = b[4].toInt() and 0xff
                val u5 = b[5].toInt() and 0xff
                // fc00::/7 唯一本地里只有 fd00::/8 是局域网自己分配的(RFC 4193);fc00::/8 和 Fake-IP 常用的 fdfe:dcba:9876::/64 不算。
                // ::ffff:a.b.c.d 与 64:ff9b::/96 内嵌的 IPv4 按 IPv4 判;
                // IPv4-translated (::ffff:0:0:0/96)、local-use NAT64 (64:ff9b:1::/48)、6to4 (2002::/16)、Teredo (2001::/32)、
                // 以及废弃的 IPv4-compatible (::/96) 一律拦截。
                val isUlaFd = u0 == 0xfd && !b.copyOfRange(0, 8).contentEquals(FAKE_IP6)
                val isV4Mapped = b.copyOfRange(0, 10).all { it == 0.toByte() } && b[10] == 0xff.toByte() && b[11] == 0xff.toByte()
                val isWellKnownNat64 = b.copyOfRange(0, 12).contentEquals(NAT64)
                val isV4Translated = b.copyOfRange(0, 8).all { it == 0.toByte() } &&
                    b[8] == 0xff.toByte() && b[9] == 0xff.toByte() && b[10] == 0.toByte() && b[11] == 0.toByte()
                val isLocalNat64 = u0 == 0x00 && u1 == 0x64 && u2 == 0xff && u3 == 0x9b && u4 == 0x00 && u5 == 0x01
                val is6to4 = u0 == 0x20 && u1 == 0x02
                val isTeredo = u0 == 0x20 && u1 == 0x01 && u2 == 0x00 && u3 == 0x00
                val isV4Compatible = b.copyOfRange(0, 12).all { it == 0.toByte() }
                isUlaFd ||
                    (isV4Mapped && blockedV4(b.copyOfRange(12, 16))) ||
                    (isWellKnownNat64 && blockedV4(b.copyOfRange(12, 16))) ||
                    isV4Translated ||
                    isLocalNat64 ||
                    is6to4 ||
                    isTeredo ||
                    isV4Compatible
            }
            else -> true
        }
    }

    private fun blockedV4(b: ByteArray): Boolean {
        val o0 = b[0].toInt() and 0xff
        val o1 = b[1].toInt() and 0xff
        return o0 == 0 || o0 == 10 || o0 == 127 || o0 >= 224 ||
            (o0 == 100 && o1 in 64..127) || (o0 == 169 && o1 == 254) || (o0 == 172 && o1 in 16..31) ||
            (o0 == 192 && o1 == 168) || (o0 == 192 && o1 == 0 && (b[2].toInt() and 0xff) == 0)
    }

    /** 解析到的地址里有一个是内网/保留地址就整个拒绝。 */
    fun guardedDns(
        delegate: Dns = Dns.SYSTEM,
        allowLoopback: Boolean = false,
        onBlocked: (String, String?) -> UnknownHostException = ::BlockedAddress,
    ): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (blockedHost(hostname, allowLoopback)) throw onBlocked(hostname, null)
            val all = delegate.lookup(hostname)
            all.firstOrNull { blockedAddress(it, allowLoopback) }?.let { throw onBlocked(hostname, it.hostAddress) }
            return all
        }
    }

    /**
     * OkHttp 走 HTTP/SOCKS 代理时会跳过本地 [OkHttpClient.dns]，将域名直接交给代理。
     * 若当前目标会经过代理，则在发请求前先用受控 [dns] 解析并校验，防止代理绕过 SSRF 防护。
     */
    internal fun preValidateIfProxied(client: OkHttpClient, url: HttpUrl, dns: Dns) {
        val directProxy = client.proxy
        val proxied = when {
            directProxy != null -> directProxy.type() != Proxy.Type.DIRECT
            else -> runCatching { client.proxySelector.select(url.toUri()) }
                .getOrDefault(emptyList())
                .any { it.type() != Proxy.Type.DIRECT }
        }
        if (proxied) dns.lookup(url.host)
    }

    /** [address] 是解析出来、被拦下的那个地址;主机名本身就被拦时为 null。 */
    open class BlockedAddress(val host: String, val address: String?) : UnknownHostException(
        if (address == null) "$host is a local or private network address" else "$host resolves to $address, a local or private network address",
    )

    private fun normalizeHost(host: String): String =
        host.trim().trimEnd('.').lowercase().removePrefix("[").removeSuffix("]")

    // getByName 还认 127.1 / 2130706433 / 0300.0250.0.1 这类短写、整数、八进制 IPv4;
    // 只由数字和点组成的主机都当字面 IP 交给它解析,再按解析结果判内网;十六进制或八进制字面 IPv4 直接拒绝。
    private val IPV4 = Regex("^[0-9]+(?:\\.[0-9]+)*$")
    private val NUMERIC_OR_HEX_IPV4 = Regex("^(?:0x[0-9a-f]+|[0-9]+)(?:\\.(?:0x[0-9a-f]+|[0-9]+)){0,3}$")
    private val NON_DECIMAL_IPV4_PART = Regex("^(?:0x[0-9a-f]+|0[0-9]+)$")
    private val LOCAL_SUFFIXES = listOf(".localhost", ".local", ".lan", ".home.arpa", ".internal", ".intranet")
    private val NAT64 = byteArrayOf(0, 0x64, 0xff.toByte(), 0x9b.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
    private val FAKE_IP6 = byteArrayOf(0xfd.toByte(), 0xfe.toByte(), 0xdc.toByte(), 0xba.toByte(), 0x98.toByte(), 0x76, 0, 0)
}
