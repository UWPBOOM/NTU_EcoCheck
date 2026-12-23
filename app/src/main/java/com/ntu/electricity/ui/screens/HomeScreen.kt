@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ntu.electricity.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ntu.electricity.portal.PortalPolicy
import com.ntu.electricity.ui.components.*
import com.ntu.electricity.viewmodel.HomeState

@Composable
fun HomeScreen(
    state: HomeState,
    onPick: () -> Unit,
    onQuery: () -> Unit,
    onReload: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    anchors: HomeAnchors = remember { HomeAnchors() }
) {
    val dorm = state.selected?.dormitory
    val readings = remember(state.history, dorm) {
        if (dorm == null) emptyList() else state.history.filter(dorm::matches)
    }
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val hasTrend = readings.size >= 2
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fraction = if (hasTrend) .355f else .39f
        val dialSize = minOf(maxWidth - 46.dp, (maxHeight * fraction).coerceIn(226.dp, 330.dp))
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("宿舍电量", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                ActionIcon(Icons.Rounded.History, "查询记录", Modifier.origin(anchors.history), onHistory)
                ActionIcon(Icons.Outlined.Settings, "设置", Modifier.origin(anchors.settings), onSettings)
            }
            Spacer(Modifier.height(if (hasTrend) 20.dp else 30.dp))
            EnergyDial(readings.firstOrNull(), dorm != null, Modifier.width(dialSize))
            Spacer(Modifier.height(if (hasTrend) 18.dp else 28.dp))
            when {
                state.catalogFailed -> {
                    Text("宿舍目录加载失败", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onReload) { Text("重新加载") }
                }
                state.catalog == null -> LoadingIndicator()
                dorm == null -> {
                    Text("选择你的宿舍", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "选好房间后，就能登录学校查询电量",
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(25.dp))
                    QueryButton("选择宿舍", choose = true, modifier = Modifier.origin(anchors.choose), onClick = onPick)
                    Spacer(Modifier.height(24.dp))
                    PortalLink { openWebsite(context, PortalPolicy.BROWSER) }
                }
                else -> {
                    QueryButton(if (readings.isEmpty()) "查询电量" else "刷新电量", choose = false, onClick = onQuery)
                    Spacer(Modifier.height(if (hasTrend) 16.dp else 22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        ActionRow(
                            0, 2, dorm.building + " · " + dorm.room, Icons.Outlined.Apartment,
                            subtitle = dorm.campus, modifier = Modifier.origin(anchors.room), onClick = onPick
                        )
                        ActionRow(1, 2, "学校缴费平台", Icons.AutoMirrored.Outlined.OpenInNew) {
                            openWebsite(context, PortalPolicy.BROWSER)
                        }
                    }
                    if (hasTrend) {
                        Spacer(Modifier.height(16.dp))
                        ReadingChart(readings.take(7).reversed())
                    }
                }
            }
        }
    }
}

@Composable
private fun PortalLink(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text("学校缴费平台", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp))
    }
}

@Composable
private fun QueryButton(label: String, choose: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val height = 64.dp
    Button(
        onClick = onClick, shapes = ButtonDefaults.shapesFor(height),
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        contentPadding = ButtonDefaults.contentPaddingFor(height)
    ) {
        Icon(if (choose) Icons.Outlined.Apartment else Icons.Rounded.Refresh, null, Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
    }
}
