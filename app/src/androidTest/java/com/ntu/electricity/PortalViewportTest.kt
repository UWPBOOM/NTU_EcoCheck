package com.ntu.electricity

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.data.model.QueryTarget
import com.ntu.electricity.data.local.LoginVault
import com.ntu.electricity.portal.PortalPolicy
import com.ntu.electricity.portal.SchoolAutofill
import com.ntu.electricity.portal.QueryScript
import com.ntu.electricity.portal.ElectricityReading
import com.ntu.electricity.ui.screens.PortalViewport
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Synthetic documents only. No account, live login, network calls or database writes. */
@RunWith(AndroidJUnit4::class)
class PortalViewportTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    private fun page(body: String, url: String = "https://fixture.invalid/") {
        val ready = CountDownLatch(1)
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                Text("本地页面测试")
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        PortalViewport(context).apply {
                            web = browser
                            browser.settings.blockNetworkLoads = true
                            browser.settings.javaScriptEnabled = true
                            browser.settings.useWideViewPort = true
                            browser.settings.loadWithOverviewMode = true
                            browser.webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) { ready.countDown() }
                            }
                            browser.doOnLayout {
                                browser.loadDataWithBaseURL(
                                    url, "<!doctype html>" + body,
                                    "text/html", "utf-8", url
                                )
                            }
                        }
                    },
                    onRelease = { it.release() }
                )
            }
        }
        assertTrue("WebView did not finish", ready.await(15, TimeUnit.SECONDS))
    }

    private fun js(script: String): String {
        val reply = AtomicReference<String>()
        val latch = CountDownLatch(1)
        compose.runOnUiThread {
            web.evaluateJavascript(script) { reply.set(it); latch.countDown() }
        }
        assertTrue("JS result timed out", latch.await(8, TimeUnit.SECONDS))
        return reply.get()
    }

    @Test
    fun loginFillsOnlyTheVisiblePasswordFormAndLeavesSubmissionToTheUser() {
        // Synthetic document in a network-blocked WebView. The duplicate username is intentional.
        page("""
            <meta name="viewport" content="width=device-width">
            <form method="post" id="loginFromId">
              <input name="username" type="text" id="username">
              <input name="dynamicCode" type="text" id="dynamicCode">
            </form>
            <form method="post" id="loginFromId" style="display:none" onsubmit="window.submitted=true;return false">
              <input name="username" type="text" id="username">
              <input name="userPassword" type="password" id="password" maxlength="32">
              <input name="captcha" id="captcha"><button>提交</button>
            </form>
        """, PortalPolicy.BROWSER)
        val prefs = compose.activity.getSharedPreferences("test_form", Context.MODE_PRIVATE)
        val vault = LoginVault(prefs, "ecocheck_test_form")
        val helper = SchoolAutofill(vault)
        try {
            assertTrue(runBlocking { vault.save("demo", "ab'12#中文*") })
            compose.runOnUiThread {
                assertTrue("Unexpected local URL " + web.url?.substringBefore('?'), PortalPolicy.isPasswordLogin(web.url))
            }
            js("""window.testMessageSeen=false; window.addEventListener('message',e=>{window.testMessageSeen=e.ports.length===1});true""")
            val filled = CountDownLatch(1)
            compose.runOnUiThread { helper.fill(web) { filled.countDown() } }
            assertFalse(filled.await(350, TimeUnit.MILLISECONDS))
            js("document.forms[1].style.display='block'")
            if (!filled.await(5, TimeUnit.SECONDS)) {
                val stage = js("""
                    [window.testMessageSeen, document.hidden, document.forms[1].method,
                     new URL(document.forms[1].action).pathname, document.getElementById('password').getClientRects().length,
                     document.forms[1].elements.username.value.length > 0, location.origin]
                """)
                fail("The visible password form must be filled. Fixture state " + stage + " vault " + vault.status.value)
            }
            assertEquals("true", js("""
                document.forms[0].elements.username.value === '' &&
                document.forms[0].elements.dynamicCode.value === '' &&
                document.forms[1].elements.username.value === 'demo' &&
                document.forms[1].elements.userPassword.value === "ab'12#中文*" &&
                document.forms[1].elements.captcha.value === '' && !window.submitted
            """))
            js("document.forms[1].elements.username.value='changed';document.forms[1].elements.userPassword.value=''")
            val repeat = CountDownLatch(1)
            compose.runOnUiThread { helper.fill(web) { repeat.countDown() } }
            assertFalse(repeat.await(450, TimeUnit.MILLISECONDS))
            assertEquals("true", js("document.forms[1].elements.username.value==='changed' && document.forms[1].elements.userPassword.value===''"))
            js("document.forms[1].elements.username.value='';document.forms[1].action='https://fixture.invalid/'")
            compose.runOnUiThread { helper.fill(web) { repeat.countDown() } }
            assertFalse(repeat.await(450, TimeUnit.MILLISECONDS))
            assertEquals("true", js("document.forms[1].elements.username.value==='' && document.forms[1].elements.userPassword.value===''"))
            assertTrue(runBlocking { vault.setEnabled(false) })
            js("document.forms[1].removeAttribute('action')")
            compose.runOnUiThread { helper.fill(web) { repeat.countDown() } }
            assertFalse(repeat.await(450, TimeUnit.MILLISECONDS))
            assertEquals("true", js("document.forms[1].elements.username.value==='' && document.forms[1].elements.userPassword.value===''"))
        } finally {
            compose.runOnUiThread { helper.dispose() }
            runBlocking { vault.forget() }
            compose.activity.deleteSharedPreferences("test_form")
        }
    }

    @Test
    fun cssViewportFitsFullHeightAuthenticationLayout() {
        page("""
            <style>
            body {position:relative; overflow:hidden; margin:0}
            main {position:absolute; top:0; width:100%; height:100vh; display:flex; align-items:center}
            section {height:320px; width:630px}
            </style>
            <main><section>顶部选项<p>另一项</p></section></main>
        """)
        assertEquals("true", js("""
            (function(){
              var page = document.querySelector('main').getBoundingClientRect();
              var panel = document.querySelector('section').getBoundingClientRect();
              return page.height > 320 && panel.top >= 0 && panel.bottom <= page.height + 1;
            })()
        """))
    }

    @Test
    fun cssPercentageHeightKeepsMobileOptionsVisible() {
        page("""
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
            html,body { height:100%; margin:0 }
            header { height:44px }
            section { height:calc(100% - 44px); overflow:auto }
            </style>
            <header>认证</header><section><button>选项一</button><button>选项二</button></section>
        """)
        assertEquals("true", js("document.querySelector('section').clientHeight > 80"))
    }

    private val target = QueryTarget(Dormitory("测试校区", "3号楼", "3101"), "2", "3", "3001")

    private fun queryScript(): QueryScript {
        val source = compose.activity.assets.open("electricity.js").bufferedReader().use { it.readText() }
        return QueryScript(source.replace("https://pay.ntu.edu.cn", "https://fixture.invalid"), target)
    }

    private fun fixture() = page("""
        <select id="schoolid"><option>请选择</option><option value="2">测试校区</option></select>
        <select id="building"><option>请选择</option></select>
        <select id="room"><option>请选择</option></select>
        <table><tr><td id="zhye">99.8 度</td></tr></table>
        <button onclick="window.payment = true">缴费</button>
        <script>
        document.getElementById('schoolid').onchange = function(){
            document.getElementById('building').add(new Option('3号楼', '3'))
        }
        document.getElementById('building').onchange = function(){
            document.getElementById('room').add(new Option('3101', '3001'))
        }
        </script>
    """)

    private fun select(query: QueryScript) {
        assertEquals("building", QueryScript.response(js(query.step("inspect"))))
        assertEquals("room", QueryScript.response(js(query.step("building"))))
        assertEquals("balance", QueryScript.response(js(query.step("room"))))
    }

    @Test
    fun onlyARewrittenBalanceBelongsToThisQuery() {
        fixture()
        val script = queryScript()
        select(script)
        assertEquals("balance", QueryScript.response(js(script.step("balance"))))
        js("document.getElementById('zhye').textContent = '−0.50 度'")
        assertEquals("result:−0.50 度", QueryScript.response(js(script.step("balance"))))
        assertEquals("true", js("window.payment === undefined"))
    }

    @Test
    fun mobileBalanceWithNestedTextAndDegreeSymbol() {
        fixture()
        val script = queryScript()
        select(script)
        js("""document.getElementById('zhye').innerHTML = '剩余电量： <span>69.43945</span>&nbsp;&deg;<span hidden>旧记录 12</span>'""")
        val raw = QueryScript.response(js(script.step("balance")))
        assertNotNull(raw)
        assertEquals("69.43945", ElectricityReading.parse(raw!!.removePrefix("result:")))
        assertEquals("true", js("window.payment === undefined"))
    }

    @Test
    fun rejectAResultIfTheUserChangesTheRoom() {
        fixture()
        val script = queryScript()
        select(script)
        js("document.getElementById('room').selectedIndex=0; document.getElementById('zhye').textContent = '78度'")
        assertEquals("changed", QueryScript.response(js(script.step("balance"))))
    }

    @Test
    fun changedPortalNameDoesNotSelectASimilarRoom() {
        fixture()
        val script = queryScript()
        assertEquals("building", QueryScript.response(js(script.step("inspect"))))
        js("document.getElementById('building').options[1].text='13号楼'")
        assertEquals("building", QueryScript.response(js(script.step("building"))))
        assertEquals("0", js("document.getElementById('building').selectedIndex"))
    }
}
