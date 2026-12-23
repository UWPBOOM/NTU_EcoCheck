package com.ntu.electricity.portal

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.ntu.electricity.data.local.LoginVault
import com.ntu.electricity.data.model.QueryTarget

enum class PortalMode { LOADING, AUTHENTICATING, QUERYING, MANUAL, FAILED }

data class PortalStatus(
    val mode: PortalMode = PortalMode.LOADING,
    val host: String = PortalPolicy.PAY_HOST,
    val hint: String = "正在打开学校缴费平台",
    val loginPage: Boolean = false
)

/**
 * The sign-in form and room selector are separate. Never read form values into the app,
 * copy cookies, submit credentials or automate the school's verification step.
 */
class PortalClient(
    private val target: QueryTarget,
    loginVault: LoginVault,
    private val onStatus: (PortalStatus) -> Unit,
    private val onBalance: (String) -> Unit
) : WebViewClient() {
    private val handler = Handler(Looper.getMainLooper())
    private val autofill = SchoolAutofill(loginVault)
    private lateinit var query: QueryScript
    private var generation = 0
    private var stage = "inspect"
    private var startedAt = 0L
    private var status = PortalStatus()
    private var finished = false
    private var automatic = true
    private var menuVisits = 0
    private var desktop = false

    @SuppressLint("SetJavaScriptEnabled")
    fun attach(view: WebView, entry: String) {
        desktop = entry == PortalPolicy.DESKTOP
        query = QueryScript(
            view.context.assets.open("electricity.js").bufferedReader().use { it.readText() },
            target
        )
        WebView.setWebContentsDebuggingEnabled(false)
        view.isSaveEnabled = false
        view.settings.apply {
            javaScriptEnabled = true // The university's login, MFA and room selectors require JS.
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            if (desktop) userAgentString = PortalPolicy.desktopUserAgent(userAgentString)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, false)
        }
        view.webViewClient = this
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
        }
        require(entry == PortalPolicy.DESKTOP || entry == PortalPolicy.MOBILE)
        view.loadUrl(entry)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!request.isForMainFrame) return false
        if (finished) return true
        val dest = PortalPolicy.navigation(request.url.toString(), request.method)
        if (dest == null) {
            manual("无法在应用内打开这个链接，可尝试短信验证或系统浏览器。")
            return true
        }
        if (dest.upgrade) {
            view.loadUrl(dest.httpsUrl)
            return true
        }
        return false
    }

    // shouldOverrideUrlLoading is not called for form POSTs.
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (request.isForMainFrame) {
            val dest = PortalPolicy.navigation(request.url.toString(), request.method)
            if (dest == null || dest.upgrade) {
                return WebResourceResponse(
                    "text/plain", "utf-8", 403, "Blocked", emptyMap(), null
                )
            }
        }
        return null
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        if (finished) return
        autofill.reset()
        invalidate()
        val dest = PortalPolicy.navigation(url)
        if (dest == null || dest.upgrade) {
            view.stopLoading()
            fail("链接不属于受支持的学校 HTTPS 页面。")
            return
        }
        if (dest.host != PortalPolicy.PAY_HOST) {
            update(PortalMode.AUTHENTICATING, authHint, dest.host)
        } else {
            update(PortalMode.LOADING, "正在连接缴费平台", dest.host)
        }
        val current = generation
        handler.postDelayed({
            if (generation == current && !finished && status.mode == PortalMode.LOADING) {
                manual("加载时间较长，可继续等待或从菜单重新打开。")
            }
        }, 30_000L)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        if (finished || url == null || view.url != url) return
        val dest = PortalPolicy.navigation(url) ?: return
        if (dest.upgrade) return
        if (dest.host != PortalPolicy.PAY_HOST) {
            invalidate()
            update(PortalMode.AUTHENTICATING, authHint, dest.host, loginPage = PortalPolicy.isPasswordLogin(url))
            fillLogin(view)
        } else if (!automatic) {
            manual("已暂停自动查询，可在网页中手动操作。")
        } else if (!PortalPolicy.canAssist(url)) {
            // CAS may be redirecting or awaiting an interactive login. No deadline for MFA.
            update(PortalMode.AUTHENTICATING, authHint, dest.host)
        } else if (status.mode != PortalMode.QUERYING) {
            begin(view)
        }
    }

    fun fillLogin(view: WebView) {
        if (finished || !PortalPolicy.isPasswordLogin(view.url)) return
        autofill.fill(view) {
            update(PortalMode.AUTHENTICATING, "已填入账号和密码，请确认登录并完成学校验证。", loginPage = true)
        }
    }

    fun pauseQuery() {
        automatic = false
        manual("已暂停自动查询，可在网页中手动操作。")
    }

    fun resumeQuery(view: WebView) {
        if (finished) return
        automatic = true
        menuVisits = 0
        if (PortalPolicy.canAssist(view.url)) {
            begin(view)
        } else {
            update(PortalMode.AUTHENTICATING, authHint)
        }
    }

    private fun begin(view: WebView) {
        invalidate()
        stage = "inspect"
        startedAt = SystemClock.elapsedRealtime()
        update(PortalMode.QUERYING, "正在查找学生宿舍电费", PortalPolicy.PAY_HOST)
        schedule(view)
    }

    private fun schedule(view: WebView) {
        val current = generation
        handler.postDelayed({
            if (finished || current != generation || !PortalPolicy.canAssist(view.url)) return@postDelayed
            view.evaluateJavascript(query.step(stage)) { raw ->
                if (finished || current != generation || !PortalPolicy.canAssist(view.url)) {
                    return@evaluateJavascript
                }
                handle(view, QueryScript.response(raw))
            }
        }, 380L)
    }

    private fun handle(view: WebView, next: String?) {
        if (next != null && next.startsWith("result:")) {
            val reading = ElectricityReading.parse(next.removePrefix("result:"))
            if (reading == null) {
                manual("无法确认电量数值，请核对学校页面。本次不会写入记录。")
            } else {
                dispose()
                onBalance(reading)
            }
            return
        }
        val hint = when (next) {
            "inspect" -> "正在查找学生宿舍电费"
            "opening" -> "正在打开学生宿舍电费"
            "campus" -> "正在选择" + target.dormitory.campus
            "building" -> "正在选择" + target.dormitory.building
            "room" -> "正在选择房间 " + target.dormitory.room
            "balance" -> "正在读取剩余电量"
            "changed" -> return manual("网页中的宿舍与所选宿舍不一致，已暂停查询。")
            else -> return manual("无法识别当前页面，可手动操作或切换入口。")
        }
        if (stage != next) {
            if (next == "opening" && ++menuVisits > 2) {
                return manual("未能进入宿舍电费页面，请在网页中手动打开。")
            }
            stage = next
            startedAt = SystemClock.elapsedRealtime()
            update(PortalMode.QUERYING, hint)
        } else if (SystemClock.elapsedRealtime() - startedAt > if (stage == "inspect") 6000L else 20000L) {
            return manual(
                when (stage) {
                    "inspect", "opening" -> "请在网页中打开「学生宿舍电费」，或切换入口。"
                    "balance" -> "学校页面没有返回新读数，请核对宿舍后重试。"
                    else -> "未找到对应的宿舍选项，可手动选择或切换入口。"
                }
            )
        }
        schedule(view)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame && !finished) {
            fail("无法连接学校网站，请检查网络后重试。")
        }
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
        if (request.isForMainFrame && !finished) {
            fail("学校网站暂时无法处理请求（HTTP " + response.statusCode + "）。")
        }
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        if (!finished && error.url == view.url) fail("网站证书验证失败，已停止连接。")
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        fail("网页进程已关闭，请重新打开。")
        return true
    }

    private fun manual(hint: String) {
        invalidate()
        update(PortalMode.MANUAL, hint)
    }

    private fun fail(hint: String) {
        if (finished) return
        update(PortalMode.FAILED, hint)
        dispose()
    }

    private fun update(mode: PortalMode, hint: String, host: String = status.host, loginPage: Boolean = false) {
        if (finished) return
        status = PortalStatus(mode, host, hint, loginPage)
        onStatus(status)
    }

    private fun invalidate() {
        generation++
        handler.removeCallbacksAndMessages(null)
    }

    fun dispose() {
        finished = true
        autofill.dispose()
        invalidate()
    }

    private val authHint: String
        get() = if (desktop) "电脑版支持双指缩放。请按学校提示完成验证。"
            else "请完成学校验证，随后将自动查询电量。"
}
