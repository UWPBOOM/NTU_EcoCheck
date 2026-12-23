@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.ntu.electricity.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ntu.electricity.data.local.entity.QueryHistoryEntity
import java.time.LocalDate
import kotlin.math.cos

/**
 * The rays are a decorative motif, not a battery percentage. The school returns kWh
 * with no fixed capacity, so the numeric reading is the only measure of remaining energy.
 */
@Composable
fun EnergyDial(latest: QueryHistoryEntity?, hasRoom: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val reveal = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(latest?.id, hasRoom) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, spec)
    }
    val date = latest?.let {
        val d = if (it.date == LocalDate.now().toString()) "今天" else it.date.replace('-', '/')
        d + " " + it.time.take(5) + " 更新"
    }
    BoxWithConstraints(
        modifier.aspectRatio(1f).clearAndSetSemantics {
            contentDescription = when {
                latest != null -> "剩余电量 " + latest.electricity + " 度，" + date
                hasRoom -> "尚未查询电量"
                else -> "宿舍电量"
            }
        },
        contentAlignment = Alignment.Center
    ) {
        val side = maxWidth
        val stretch = side.value / 300f
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * .49f
            val progress = reveal.value
            val lineWidth = radius * .023f
            val fill = if (hasRoom) colors.secondaryContainer else colors.primaryContainer
            val strokes = if (hasRoom) colors.primary else colors.onPrimaryContainer
            drawCircle(fill, radius * .85f)
            repeat(84) { i ->
                val phase = i / 84f
                val wave = (.5 + .5 * cos(phase * Math.PI * 12 - progress * 3.2)).toFloat()
                val length = radius * (.043f + wave * .067f) * progress
                rotate(phase * 360f + 8f * (1 - progress)) {
                    val y = center.y - radius
                    drawLine(
                        lerp(colors.surface, strokes, .40f + wave * .55f),
                        Offset(center.x, y), Offset(center.x, y + length), lineWidth, StrokeCap.Round
                    )
                }
            }
        }
        if (!hasRoom) {
            Box(
                Modifier.size(side * .55f).rotate(-10f)
                    .background(colors.onPrimaryContainer, MaterialShapes.Cookie12Sided.toShape()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Bolt, null, Modifier.size(side * .38f).rotate(10f),
                    tint = colors.primaryContainer
                )
            }
        } else if (latest == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(side * .32f)
                        .background(colors.primaryContainer, MaterialShapes.Cookie12Sided.toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Bolt, null, Modifier.size(side * .22f),
                        tint = colors.onPrimaryContainer
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("等待首次查询", style = MaterialTheme.typography.titleSmall, color = colors.onSecondaryContainer)
            }
        } else {
            val amount = latest.electricity
            val textSize = (302f / amount.length.coerceAtLeast(4)).coerceIn(19f, 72f) * stretch
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("剩余电量", style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer)
                AnimatedContent(amount, label = "电量") { value ->
                    Row(Modifier.widthIn(max = side * .77f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            value, Modifier.weight(1f, fill = false).alignByBaseline(),
                            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = textSize.coerceAtLeast(9f).sp),
                            letterSpacing = (-.036f).em, lineHeight = 1.12.em,
                            fontWeight = FontWeight.Medium, color = colors.onSurface, maxLines = 1
                        )
                        Text("度", Modifier.alignByBaseline().padding(start = 5.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    date.orEmpty(), Modifier.widthIn(max = side * .63f),
                    maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
