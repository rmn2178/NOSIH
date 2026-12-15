package com.nosih.core.cap.web

import com.nosih.core.net.PublicAddressPolicy
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress

/**
 * 下载能取哪些地址:先过 [WebUrlPolicy.checkNavigable](与 web_navigate 同一条规则),再不许本机、局域网与保留地址。
 * 下载是 App 自己在后台发请求,页面借它就能摸到手机所在局域网里的设备,所以比打开网页更严。
 * 每一次跳转、每一次域名解析都按这条规则查([guardedDns] 挡住解析到内网的域名)。
 */
object DownloadAddressPolicy {
    /** 不能取的原因;能取为 null。 */
    fun refusal(url: String): String? {
        WebUrlPolicy.checkNavigable(url)?.let { return it }
        val parsed = url.toHttpUrlOrNull() ?: return "not a web address"
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return "URL must not contain credentials"
        val host = parsed.host
        return if (blockedHost(host)) "$host is a local or private network address" else null
    }

    /** 本机或局域网的名字,或字面上就是内网/保留的 IP。普通域名要等解析后由 [guardedDns] 判。 */
    fun blockedHost(host: String): Boolean = PublicAddressPolicy.blockedHost(host)

    fun blockedAddress(a: InetAddress): Boolean = PublicAddressPolicy.blockedAddress(a)

    /** 解析到的地址里有一个是内网/保留地址就整个拒绝([BlockedAddress])。 */
    fun guardedDns(delegate: Dns = Dns.SYSTEM): Dns =
        PublicAddressPolicy.guardedDns(delegate, allowLoopback = false, onBlocked = ::BlockedAddress)

    /** [address] 是解析出来、被拦下的那个地址;主机名本身就被拦时为 null。 */
    class BlockedAddress(host: String, address: String?) : PublicAddressPolicy.BlockedAddress(host, address)
}
