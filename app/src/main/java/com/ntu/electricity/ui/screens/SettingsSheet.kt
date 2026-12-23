package com.ntu.electricity.ui.screens

import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ntu.electricity.BuildConfig
import com.ntu.electricity.data.local.LoginVault
import com.ntu.electricity.ui.components.ActionRow
import com.ntu.electricity.ui.components.AppSheet
import com.ntu.electricity.ui.theme.SYSTEM_COLOR
import com.ntu.electricity.ui.theme.palettes

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsSheet(
    loginVault: LoginVault,
    colorIndex: Int,
    onColor: (Int) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var manageLogin by remember { mutableStateOf(false) }
    val loginStatus by loginVault.status.collectAsState()
    val colors = MaterialTheme.colorScheme
    AppSheet(onClose) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 24.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("设置", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "关闭设置") }
            }
            Spacer(Modifier.height(18.dp))
            Text("主题颜色", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 12.dp).selectableGroup(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                (listOf(palettes.lastIndex) + (0 until palettes.lastIndex)).forEach { index ->
                    val palette = palettes[index]
                    val selected = index == colorIndex
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .semantics { contentDescription = palette.name }
                            .selectable(selected, role = Role.RadioButton) { onColor(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(if (selected) 44.dp else 34.dp).background(
                                palette.primary, if (selected) MaterialShapes.Cookie7Sided.toShape() else CircleShape
                            ), contentAlignment = Alignment.Center
                        ) {
                            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(21.dp), tint = Color.White)
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val dynamic = colorIndex == SYSTEM_COLOR
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .toggleable(dynamic, role = Role.Switch) { onColor(if (it) SYSTEM_COLOR else palettes.lastIndex) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("使用系统动态配色", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(dynamic, onCheckedChange = null)
                }
            }
            Spacer(Modifier.height(22.dp))
            ActionRow(0, 3, "账号自动填充", Icons.Outlined.Key, loginStatus.description) { manageLogin = true }
            Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
            ActionRow(1, 3, "清除登录状态", Icons.Outlined.AccountCircle, "下次查询时重新登录或切换账号") { confirm = true }
            Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
            ActionRow(2, 3, "关于应用", Icons.Outlined.Info, "NTU EcoCheck  " + BuildConfig.VERSION_NAME) {
                openWebsite(context, "https://github.com/UWPBOOM/NTU_EcoCheck")
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "自动填充只保存在本机。登录和多因子验证由你在学校页面完成。",
                modifier = Modifier.padding(horizontal = 7.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
            )
        }
    }
    if (manageLogin) {
        LoginDialog(
            vault = loginVault, onDismiss = { manageLogin = false }, onSaved = { manageLogin = false }
        )
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("清除登录状态？") },
            text = { Text("将清除学校网站的登录状态，保留自动填充设置、已选宿舍和查询记录。可在「账号自动填充」中删除保存的账号。") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    if (WebView.getCurrentWebViewPackage() != null) {
                        WebStorage.getInstance().deleteAllData()
                        val cookies = CookieManager.getInstance()
                        cookies.removeAllCookies {
                            cookies.flush()
                            onClear()
                        }
                    } else onClose()
                }) { Text("确认清除", color = colors.error) }
            }
        )
    }
}
