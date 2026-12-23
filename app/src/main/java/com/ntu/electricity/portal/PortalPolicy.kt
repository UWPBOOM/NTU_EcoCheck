package com.ntu.electricity.portal

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/** Only known top-level university pages may run in the query window. */
object PortalPolicy {
    const val LOGIN_ORIGIN = "https://authserver.ntu.edu.cn"
    const val PAY_HOST = "pay.ntu.edu.cn"
    const val DESKTOP = "https://pay.ntu.edu.cn/signAuthentication?url=openUserPayProList"
    const val MOBILE = "https://pay.ntu.edu.cn/MNetWorkUI/signAuthentication?url=publicPayPro!openUserPayProList.do"
    const val BROWSER = "https://authserver.ntu.edu.cn/authserver/login?service=" +
        "https%3A%2F%2Fpay.ntu.edu.cn%2FMNetWorkUI%2FsignAuthentication%3Furl%3DpublicPayPro%21openUserPayProList.do"

    private val hosts = setOf(PAY_HOST, "authserver.ntu.edu.cn", "cas.ntu.edu.cn")
    private val qrHosts = setOf("open.weixin.qq.com", "open.work.weixin.qq.com")

    // Request the desktop layout while keeping this device's real browser engine version.
    fun desktopUserAgent(mobile: String): String = mobile
        .replace(Regex("""\(Linux;[^)]*Android[^)]*\)"""), "(X11; Linux x86_64)")
        .replace(" Mobile ", " ")
        .replace(" Version/4.0 ", " ")

    data class Navigation(val host: String, val httpsUrl: String, val upgrade: Boolean)

    fun navigation(raw: String?, method: String = "GET"): Navigation? {
        if (raw == null) return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (uri.rawUserInfo != null) return null
        val secure = uri.scheme.equals("https", true)
        val qr = host in qrHosts && secure && uri.path.orEmpty().startsWith("/connect/") &&
            uri.path.split('/').none { it == "." || it == ".." }
        if (host !in hosts && !qr) return null
        val legacy = uri.scheme.equals("http", true) && method == "GET"
        if (!secure && !legacy) return null
        val port = if (secure) 443 else 80
        if (uri.port != -1 && uri.port != port) return null
        if (!uri.rawAuthority.equals(host, true) && !uri.rawAuthority.equals("$host:$port", true)) {
            return null
        }

        // Legacy CAS redirects include http in the encoded service identifier. Keep that
        // identifier byte-for-byte intact and upgrade only the outer transport before loading.
        val url = if (secure) raw else buildString {
            append("https://").append(host).append(uri.rawPath)
            uri.rawQuery?.let { append('?').append(it) }
            uri.rawFragment?.let { append('#').append(it) }
        }
        return Navigation(host, url, legacy)
    }

    fun canAssist(raw: String?): Boolean {
        val page = navigation(raw) ?: return false
        if (page.upgrade || page.host != PAY_HOST) return false
        val path = URI(page.httpsUrl).path.orEmpty().lowercase(Locale.ROOT)
        return !path.contains("login") && !path.contains("signauthentication")
    }

    /** The legacy HTTP service identifier is data inside the HTTPS login URL only. */
    fun isPasswordLogin(raw: String?): Boolean {
        val page = navigation(raw) ?: return false
        if (page.upgrade || page.host != "authserver.ntu.edu.cn") return false
        val uri = URI(page.httpsUrl)
        if (uri.rawPath != "/authserver/login" || !uri.rawFragment.isNullOrEmpty()) return false
        val query = uri.rawQuery ?: return false
        if (!query.startsWith("service=") || '&' in query) return false
        val service = URLDecoder.decode(query.removePrefix("service="), "UTF-8")
        return service == MOBILE || service == DESKTOP ||
            service == MOBILE.replaceFirst("https://", "http://") ||
            service == DESKTOP.replaceFirst("https://", "http://")
    }
}

object ElectricityReading {
    private val balance = Regex(
        """(?:剩余电量|电量余额|剩余|余额)?\s*[:：]?\s*([+-]?(?:\d{1,8}|\d{1,3}(?:,\d{3}){1,2})(?:\.\d{1,12})?)\s*(?:度|[°º˚゜]|kW[·⋅. ]?h|千瓦时)?""",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String): String? {
        if (raw.length > 64) return null
        val text = raw.filterNot { it == '\u200b' || it == '\ufeff' }
            .map { if (it.isWhitespace()) ' ' else it }.joinToString("")
            .trim().replace('−', '-').replace('－', '-')
        return balance.matchEntire(text)?.groupValues?.get(1)?.replace(",", "")?.removePrefix("+")
    }
}
