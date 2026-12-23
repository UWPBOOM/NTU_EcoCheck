package com.ntu.electricity.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.ntu.electricity.data.local.LoginStatus
import com.ntu.electricity.data.local.LoginVault
import kotlinx.coroutines.launch

@Composable
internal fun LoginDialog(vault: LoginVault, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val status by vault.status.collectAsState()
    val hasLogin = status == LoginStatus.ENABLED || status == LoginStatus.PAUSED
    var replace by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // Deliberately avoid rememberSaveable and never read the saved password back into this UI.
    var username by remember { mutableStateOf("") }
    val password = remember { TextFieldState() }
    val scope = rememberCoroutineScope()
    val editing = !hasLogin || replace
    val ready = status != LoginStatus.LOADING && !working
    val valid = username.isNotBlank() && password.text.isNotEmpty()
    fun finish(saved: Boolean) {
        username = ""
        password.clearText()
        if (saved) onSaved() else onDismiss()
    }
    fun applyChange() {
        if (!ready || (editing && !deleting && !valid)) return
        working = true
        failed = false
        val enabling = !deleting && (editing || status == LoginStatus.PAUSED)
        scope.launch {
            val ok = when {
                deleting -> vault.forget()
                editing -> vault.save(username, password.text.toString())
                else -> vault.setEnabled(enabling)
            }
            working = false
            if (ok) finish(enabling) else failed = true
        }
    }
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { if (!working) finish(false) },
        icon = { Icon(Icons.Outlined.Key, null) },
        title = { Text(if (deleting) "删除保存的账号？" else "账号自动填充") },
        text = {
            val focus = LocalFocusManager.current
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    deleting -> Text("将从本机删除已保存的账号和密码。宿舍、历史记录和当前网页登录状态会保留。")
                    status == LoginStatus.LOADING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    editing -> {
                        Text("账号和密码加密保存在本机。只填入南通大学统一身份认证的密码登录页，登录和二次验证由你确认。")
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it; failed = false },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = ready,
                            label = { Text("学号或工号") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
                        )
                        OutlinedSecureTextField(
                            state = password,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = ready,
                            label = { Text("统一身份认证密码") },
                            textObfuscationMode = TextObfuscationMode.Hidden,
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done
                            ),
                            onKeyboardAction = { applyChange() }
                        )
                    }
                    else -> {
                        Text(if (status == LoginStatus.ENABLED)
                            "已开启。打开学校密码登录页时会自动填入账号和密码，点击登录后再按学校提示完成验证。"
                            else "已暂停。账号和密码仍加密保存在这台设备上。")
                        OutlinedButton(
                            enabled = ready, modifier = Modifier.fillMaxWidth(),
                            onClick = { replace = true; failed = false }
                        ) { Text("更换账号或密码") }
                    }
                }
                if (!deleting && !replace && (hasLogin || status == LoginStatus.UNAVAILABLE)) {
                    TextButton(onClick = { deleting = true; failed = false }, enabled = ready) {
                        Text("删除已存账号", color = MaterialTheme.colorScheme.error)
                    }
                }
                if (failed) Text("操作失败，请检查设备安全设置或手动登录。", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = ::applyChange, enabled = ready && (deleting || !editing || valid)) {
                Text(when {
                    deleting -> "确认删除"
                    editing -> "保存并启用"
                    status == LoginStatus.ENABLED -> "暂停填充"
                    else -> "启用填充"
                })
            }
        },
        dismissButton = {
            TextButton(onClick = { finish(false) }, enabled = !working) { Text("取消") }
        }
    )
}
