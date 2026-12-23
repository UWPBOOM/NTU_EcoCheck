package com.ntu.electricity.ui.screens

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ntu.electricity.data.local.entity.QueryHistoryEntity
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.ui.components.ActionIcon
import java.time.LocalDate

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryScreen(
    history: List<QueryHistoryEntity>,
    current: Dormitory?,
    onClear: () -> Unit,
    onBack: () -> Unit
) {
    var onlyCurrent by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val displayed = remember(history, current, onlyCurrent) {
        val records = if (onlyCurrent && current != null) history.filter(current::matches) else history
        records.groupBy { it.date }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
            Text("查询记录", Modifier.weight(1f).padding(start = 9.dp), style = MaterialTheme.typography.headlineMedium)
            if (history.isNotEmpty()) ActionIcon(Icons.Outlined.DeleteSweep, "清空全部记录") { confirming = true }
        }
        if (current != null && history.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                listOf("全部宿舍", "当前宿舍").forEachIndexed { i, label ->
                    ToggleButton(
                        checked = onlyCurrent == (i == 1),
                        onCheckedChange = { onlyCurrent = i == 1 },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                            else ButtonGroupDefaults.connectedTrailingButtonShapes()
                    ) { Text(label) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp, top = 5.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                displayed.forEach { (date, records) ->
                    item(key = "date-" + date) {
                        Text(
                            dateLabel(date), Modifier.animateItem().padding(start = 4.dp, top = 18.dp, bottom = 9.dp),
                            style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant
                        )
                    }
                    itemsIndexed(records, key = { _, record -> record.id }) { index, record ->
                        val stacked = LocalDensity.current.fontScale > 1.2f || record.electricity.length > 10
                        val energy: @Composable () -> Unit = {
                            Text(
                                record.electricity + " 度",
                                fontWeight = FontWeight.Medium, fontSize = 20.sp, color = colors.primary
                            )
                        }
                        SegmentedListItem(
                            modifier = Modifier.animateItem(),
                            shapes = ListItemDefaults.segmentedShapes(index, records.size),
                            colors = ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainerLow),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                            supportingContent = {
                                Text(record.campus + "   " + record.time, style = MaterialTheme.typography.bodySmall)
                            },
                            trailingContent = if (stacked) null else energy
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (stacked) energy()
                                Text(record.building + " · " + record.room, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = displayed.isEmpty(),
                enter = fadeIn() + scaleIn(initialScale = .94f),
                exit = fadeOut() + scaleOut(targetScale = .96f)
            ) {
                Column(
                    Modifier.fillMaxSize().padding(bottom = 84.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier.size(100.dp).background(colors.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.History, null, Modifier.size(46.dp), tint = colors.onSecondaryContainer)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        if (onlyCurrent && history.isNotEmpty()) "这间宿舍还没有记录" else "还没有查询记录",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("成功查询的电量会保存在本机", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("清空全部记录？") },
            text = { Text("将删除本机所有宿舍的 " + history.size + " 条查询记录，删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = { confirming = false; onClear() }) { Text("全部清空", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("取消") } }
        )
    }
}

private fun dateLabel(date: String): String {
    val today = LocalDate.now()
    return when (date) {
        today.toString() -> "今天"
        today.minusDays(1).toString() -> "昨天"
        else -> date.replace('-', '/')
    }
}

@Composable
fun ReadingChart(records: List<QueryHistoryEntity>) {
    val values = remember(records) { records.mapNotNull { it.electricity.toDoubleOrNull()?.takeIf(Double::isFinite) } }
    if (values.size < 2 || values.size != records.size) return
    val min = values.min()
    val max = values.max()
    val colors = MaterialTheme.colorScheme
    val label = "按查询顺序的剩余电量，单位为度。" + records.joinToString("，") { it.electricity }
    Column(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("电量变化", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("最近 " + records.size + " 次 · 度", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = label }) {
            val pad = 7.dp.toPx()
            val points = values.mapIndexed { index, value ->
                val y = if (min == max) .5f else ((max - value) / (max - min)).toFloat()
                Offset(pad + index * (size.width - 2 * pad) / values.lastIndex, pad + y * (size.height - 2 * pad))
            }
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            points.forEach { p ->
                drawLine(colors.outlineVariant, p, Offset(p.x, size.height), 1.dp.toPx())
            }
            drawPath(path, colors.primary, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEachIndexed { i, p ->
                drawCircle(colors.primary, if (i == points.lastIndex) 6.dp.toPx() else 4.dp.toPx(), p)
                drawCircle(colors.surface, 2.dp.toPx(), p)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(records.first(), records.last()).forEachIndexed { i, record ->
                Text(
                    record.date.drop(5).replace('-', '/') + "  " + record.time.take(5) + "  " + record.electricity,
                    Modifier.weight(1f), textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                )
            }
        }
    }
}
