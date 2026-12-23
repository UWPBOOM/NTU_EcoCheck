package com.ntu.electricity.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ntu.electricity.data.local.LoginStatus
import com.ntu.electricity.data.local.LoginVault
import com.ntu.electricity.data.model.QueryTarget
import com.ntu.electricity.portal.PortalClient
import com.ntu.electricity.portal.PortalMode
import com.ntu.electricity.portal.PortalPolicy
import com.ntu.electricity.portal.PortalStatus

internal fun openWebsite(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "未找到可用的浏览器", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PortalScreen(
    target: QueryTarget,
    loginVault: LoginVault,
    onClose: () -> Unit,
    onBalance: (String) -> Unit
) {
    val context = LocalContext.current
    val loginStatus by loginVault.status.collectAsState()
    val window = (context as? Activity)?.window
    DisposableEffect(window) {
        val wasSecure = (window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!wasSecure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var entry by remember { mutableStateOf(PortalPolicy.MOBILE) }
    var attempt by remember { mutableIntStateOf(0) }
    val available = remember { WebView.getCurrentWebViewPackage() != null }
    key(attempt, entry) {
        var webView by remember { mutableStateOf<WebView?>(null) }
        var menu by remember { mutableStateOf(false) }
        var manageLogin by remember { mutableStateOf(false) }
        var status by remember {
            mutableStateOf(if (available) PortalStatus() else PortalStatus(
                mode = PortalMode.FAILED, hint = "请先启用或更新 Android 系统 WebView。"
            ))
        }
        val result by rememberUpdatedState(onBalance)
        val client = remember { PortalClient(target, loginVault, { status = it }, { result(it) }) }
        if (manageLogin) {
            LoginDialog(
                vault = loginVault, onDismiss = { manageLogin = false },
                onSaved = {
                    manageLogin = false
                    webView?.let(client::fillLogin)
                }
            )
        }
        fun close() {
            client.dispose()
            onClose()
        }
        fun retry(switchEntry: Boolean = false) {
            client.dispose()
            if (switchEntry) {
                entry = if (entry == PortalPolicy.DESKTOP) PortalPolicy.MOBILE else PortalPolicy.DESKTOP
            }
            attempt++
        }
        BackHandler { close() }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle, client) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> webView?.onResume()
                    Lifecycle.Event.ON_PAUSE -> webView?.onPause()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                client.dispose()
            }
        }
        val colors = MaterialTheme.colorScheme
        val title = when (status.mode) {
            PortalMode.AUTHENTICATING -> "统一身份认证"
            PortalMode.QUERYING -> "查询电量"
            else -> "学校缴费平台"
        }
        val alternate = if (entry == PortalPolicy.DESKTOP) "切换到手机版" else "切换到电脑版"
        Column(Modifier.fillMaxSize().background(colors.surface)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::close) { Icon(Icons.Rounded.Close, "关闭查询") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (status.mode != PortalMode.FAILED) {
                            Icon(Icons.Outlined.Lock, null, Modifier.size(12.dp), tint = colors.onSurfaceVariant)
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(status.host, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "更多操作") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (status.loginPage) {
                            DropdownMenuItem(
                                text = { Text("账号自动填充") },
                                onClick = { menu = false; manageLogin = true }
                            )
                        }
                        if (status.mode == PortalMode.QUERYING) {
                            DropdownMenuItem(
                                text = { Text("暂停自动查询") },
                                onClick = { menu = false; client.pauseQuery() }
                            )
                        }
                        if (available) {
                            DropdownMenuItem(
                                text = { Text("重新开始") },
                                onClick = { menu = false; retry() }
                            )
                            DropdownMenuItem(
                                text = { Text(alternate) },
                                onClick = { menu = false; retry(true) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("在浏览器中手动查询") },
                            onClick = { menu = false; openWebsite(context, PortalPolicy.BROWSER) }
                        )
                    }
                }
            }
            if (status.mode == PortalMode.FAILED) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                ) {
                    Icon(Icons.Outlined.CloudOff, null, Modifier.size(48.dp), tint = colors.primary)
                    Text("网页打开失败", style = MaterialTheme.typography.titleLarge)
                    Text(status.hint, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
                    if (available) {
                        Button(onClick = { retry() }) { Text("重新打开") }
                        OutlinedButton(onClick = { retry(true) }) { Text(alternate) }
                    }
                    TextButton(onClick = { openWebsite(context, PortalPolicy.BROWSER) }) {
                        Text("在浏览器中手动查询")
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().background(colors.secondaryContainer)
                        .padding(horizontal = 16.dp, vertical = 3.dp).heightIn(min = 42.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    if (status.mode == PortalMode.LOADING || status.mode == PortalMode.QUERYING) {
                        LoadingIndicator(Modifier.size(24.dp))
                    }
                    Text(
                        status.hint,
                        Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        color = colors.onSecondaryContainer, style = MaterialTheme.typography.bodySmall
                    )
                    if (status.mode == PortalMode.MANUAL) {
                        TextButton(onClick = { webView?.let(client::resumeQuery) }) { Text("继续查询") }
                    } else if (status.loginPage && loginStatus != LoginStatus.ENABLED) {
                        TextButton(onClick = { manageLogin = true }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                            Text("账号自动填充", style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (status.mode == PortalMode.AUTHENTICATING) {
                        TextButton(onClick = { retry(true) }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                            Text(if (entry == PortalPolicy.DESKTOP) "切换手机版" else "切换电脑版", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { ctx ->
                        PortalViewport(ctx).apply {
                            webView = browser
                            browser.doOnLayout { client.attach(browser, entry) }
                        }
                    },
                    onRelease = { viewport ->
                        client.dispose()
                        webView = null
                        viewport.release()
                    }
                )
            }
        }
    }
}

// Chromium treats layout_height=wrap_content as a zero-height CSS viewport. Compose
// can still draw the View at full size in that case, masking the issue until a page
// lays out its controls with 100vh or height:100%. Set native layout parameters too.
internal class PortalViewport(context: Context) : FrameLayout(context) {
    val browser = WebView(context)

    init {
        layoutParams = LayoutParams(MATCH_PARENT, MATCH_PARENT)
        addView(browser, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    fun release() {
        removeView(browser)
        browser.destroy()
    }
}
