package com.ntu.electricity.portal

import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import androidx.core.net.toUri
import com.ntu.electricity.data.local.LoginStatus
import com.ntu.electricity.data.local.LoginVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

/** A channel belongs to one top-level login document and one user-initiated query. */
internal class SchoolAutofill(private val vault: LoginVault) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session = 0
    private var task: Job? = null
    private var port: WebMessagePort? = null

    fun reset() {
        session++
        task?.cancel()
        task = null
        port?.let { runCatching { it.close() } }
        port = null
    }

    fun dispose() {
        reset()
        scope.cancel()
    }

    fun fill(view: WebView, onFilled: () -> Unit) {
        reset()
        val page = view.url ?: return
        if (!PortalPolicy.isPasswordLogin(page)) return
        val current = session
        fun active() = current == session && view.url == page && view.isAttachedToWindow &&
            vault.status.value == LoginStatus.ENABLED

        task = scope.launch {
            if (vault.status.first { it != LoginStatus.LOADING } != LoginStatus.ENABLED || !active()) return@launch
            val id = UUID.randomUUID().toString()
            val source = view.context.assets.open("login-fill.js").bufferedReader().use { it.readText() }
            view.evaluateJavascript(source.trim() + "('" + id + "')") { installed ->
                if (installed != "true" || !active()) return@evaluateJavascript
                val ports = view.createWebMessageChannel()
                val local = ports[0]
                port = local
                var used = false
                local.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                    override fun onMessage(port: WebMessagePort, message: WebMessage) {
                        if (!active() || this@SchoolAutofill.port !== local) return
                        when (message.data) {
                            "ready" -> if (!used) {
                                used = true
                                scope.launch send@{
                                    val data = vault.payloadForLogin() ?: return@send
                                    if (active()) runCatching { local.postMessage(WebMessage(data)) }
                                }
                            }
                            "filled" -> if (used) {
                                reset()
                                onFilled()
                            }
                        }
                    }
                })
                // The remote port is transferred only to the exact university HTTPS origin.
                runCatching {
                    view.postWebMessage(WebMessage(id, arrayOf(ports[1])), PortalPolicy.LOGIN_ORIGIN.toUri())
                }.onFailure { reset() }
            }
            delay(60_000)
            if (current == session) reset()
        }
    }
}
