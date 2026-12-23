package com.ntu.electricity

import com.ntu.electricity.portal.ElectricityReading
import com.ntu.electricity.portal.PortalPolicy
import com.ntu.electricity.portal.QueryScript
import org.junit.Assert.*
import org.junit.Test

class PortalPolicyTest {
    @Test
    fun autofillRequiresTheExactSignInPageAndService() {
        val login = PortalPolicy.BROWSER
        assertTrue(PortalPolicy.isPasswordLogin(login))
        assertTrue(PortalPolicy.isPasswordLogin(login.replace("https%3A", "http%3A")))
        assertTrue(PortalPolicy.isPasswordLogin(PortalPolicy.LOGIN_ORIGIN + "/authserver/login?service=" + PortalPolicy.MOBILE))
        listOf(
            null, PortalPolicy.MOBILE, PortalPolicy.DESKTOP, login + "#mfa", login + "&service=other",
            login.replace("pay.ntu.edu.cn", "pay.ntu.edu.cn.example.com"),
            login.replace("authserver.ntu.edu.cn", "other.ntu.edu.cn"),
            login.replace("/login?", "/mfa?"), login.replace("/login?", "/login/extra?"),
            login.replace("https://", "http://"), login.replace("https%3A", "file%3A"),
            login.replace("authserver.ntu.edu.cn", "authserver.ntu.edu.cn:8443"),
            login.replace("openUserPayProList.do", "other.do"),
            "https://authserver.ntu.edu.cn/authserver/login"
        ).forEach { assertFalse(it, PortalPolicy.isPasswordLogin(it)) }
    }

    @Test
    fun preservesServiceParameterWhenUpgradingTheTransport() {
        val legacy = "http://authserver.ntu.edu.cn:80/authserver/login?service=http%3A%2F%2Fpay.ntu.edu.cn%2F"
        val nav = requireNotNull(PortalPolicy.navigation(legacy))
        assertTrue(nav.upgrade)
        assertEquals("https://authserver.ntu.edu.cn/authserver/login?service=http%3A%2F%2Fpay.ntu.edu.cn%2F", nav.httpsUrl)
        assertNull(PortalPolicy.navigation(legacy, "POST"))
    }

    @Test
    fun allowlistUsesExactOriginAndNoCustomSchemes() {
        listOf(
            null, "", "file:///sdcard/test", "javascript:alert(1)", "data:text/plain,abc",
            "https://pay.ntu.edu.cn.example.org/", "https://example.org#pay.ntu.edu.cn",
            "https://pay.ntu.edu.cn:8443/", "https://user@pay.ntu.edu.cn/",
            "https://pay.ntu.edu.cn@example.org/", "https://authserver.ntu.edu.cn./",
            "https://open.weixin.qq.com/", "http://open.weixin.qq.com/connect/qrconnect",
            "https://open.weixin.qq.com/connect/../other"
        ).forEach { assertNull(it, PortalPolicy.navigation(it)) }
        assertNotNull(PortalPolicy.navigation("https://open.weixin.qq.com/connect/qrconnect"))
        assertNotNull(PortalPolicy.navigation("https://cas.ntu.edu.cn:443/"))
        assertNotNull(PortalPolicy.navigation(PortalPolicy.MOBILE))
        assertNotNull(PortalPolicy.navigation(PortalPolicy.DESKTOP))
    }

    @Test
    fun scriptsOnlyRunOnAuthenticatedPaymentPages() {
        listOf(
            PortalPolicy.DESKTOP, PortalPolicy.MOBILE, PortalPolicy.BROWSER, "https://pay.ntu.edu.cn/innerUserLogin",
            "https://authserver.ntu.edu.cn/authserver/login", "https://authserver.ntu.edu.cn/mfa",
            "https://cas.ntu.edu.cn/", "http://pay.ntu.edu.cn/project", "https://open.weixin.qq.com/connect/qrconnect"
        ).forEach { assertFalse(it, PortalPolicy.canAssist(it)) }
        assertTrue(PortalPolicy.canAssist("https://pay.ntu.edu.cn/openUserPayProList"))
        assertTrue(PortalPolicy.canAssist("https://pay.ntu.edu.cn/MNetWorkUI/elecdetails5118E017"))
    }

    @Test
    fun desktopOptionKeepsTheActualEngineVersion() {
        val mobile = "Mozilla/5.0 (Linux; Android 16; Build; wv) AppleWebKit/537.36 Version/4.0 Chrome/133.0.0.0 Mobile Safari/537.36"
        val desktop = PortalPolicy.desktopUserAgent(mobile)
        assertFalse("Android" in desktop || "Mobile" in desktop)
        assertTrue("Chrome/133.0.0.0" in desktop)
    }

    @Test
    fun balancesAreValidatedRatherThanScrapingArbitraryDigits() {
        mapOf(
            "0" to "0", "0.00 度" to "0.00", "−4.25 kWh" to "-4.25", "-0.1千瓦时" to "-0.1",
            "剩余电量： 1,250.35 度" to "1250.35", " 17.450 " to "17.450", "52.7 kW·h" to "52.7"
        ).forEach { (raw, expected) -> assertEquals(expected, ElectricityReading.parse(raw)) }
        listOf("", "--", "加载中", "房间303 电量4.5", "0.5元", "1.2.3", "123456789", "1e9", "4度 2026", "10%")
            .forEach { assertNull(it, ElectricityReading.parse(it)) }
    }

    @Test
    fun mobilePortalDegreeSymbolRetainsAllFiveDecimals() {
        listOf(
            "剩余电量：69.43945 °", "69.43945°", "69.43945 º", "\n 69.43945\u00a0°\n",
            "剩余电量: 69.43945\u200b　˚", "69.43945 ゜", "69.43945 度"
        ).forEach { assertEquals(it, "69.43945", ElectricityReading.parse(it)) }
        assertNull(ElectricityReading.parse("69.43945 °C"))
        assertNull(ElectricityReading.parse("输入金额 30 元 剩余电量：69.43945 °"))
    }

    @Test
    fun pageResponsesRequireAShortJsonString() {
        assertEquals("result:12.54", QueryScript.response("\"result:12.54\""))
        val longString = "\"" + "x".repeat(512) + "\""
        listOf(null, "null", "false", "{}", longString).forEach { assertNull(QueryScript.response(it)) }
    }
}
