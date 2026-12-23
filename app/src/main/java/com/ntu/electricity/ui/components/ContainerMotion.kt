package com.ntu.electricity.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Stable
class HomeAnchors {
    val history = MotionOrigin()
    val settings = MotionOrigin()
    val choose = MotionOrigin()
    val room = MotionOrigin()
}

@Stable
class MotionOrigin {
    internal var bounds by mutableStateOf(Rect.Zero)
}

fun Modifier.origin(source: MotionOrigin) = onGloballyPositioned {
    source.bounds = Rect(it.positionInRoot(), it.size.toSize())
}

internal val Emphasized = CubicBezierEasing(.2f, 0f, .06f, 1f)
private val Returning = CubicBezierEasing(.34f, 0f, .16f, 1f)

private fun Float.segment(start: Float, end: Float): Float =
    ((this - start) / (end - start)).coerceIn(0f, 1f)

/**
 * The source and the destination share the activity root. Only the clip and the content layer
 * move, so even a full list is measured at its final width throughout the transform.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MotionPanel(
    origin: MotionOrigin,
    originColor: Color,
    fullScreen: Boolean,
    onDismissed: () -> Unit,
    content: @Composable (close: () -> Unit, compact: Boolean) -> Unit
) {
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val close = {
        focus.clearFocus()
        closing = true
    }
    val settle = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(closing) {
        if (closing) {
            progress.animateTo(0f, tween(330, easing = Returning))
            onDismissed()
        } else {
            progress.animateTo(1f, tween(if (fullScreen) 470 else 430, easing = Emphasized))
        }
    }
    PredictiveBackHandler {
        val start = progress.value
        try {
            it.collect { event ->
                if (!closing) progress.snapTo(start * (1f - .38f * event.progress))
            }
            close()
        } catch (_: CancellationException) {
            if (!closing) scope.launch { progress.animateTo(1f, settle) }
        }
    }

    val destination = remember { MotionOrigin() }
    val surface = MaterialTheme.colorScheme.surface
    val scrim = MaterialTheme.colorScheme.scrim
    val fade = Modifier.graphicsLayer { alpha = progress.value.segment(.19f, .78f) }
    Box(
        Modifier.fillMaxSize()
            .drawWithCache {
                val path = Path()
                val radius = 30.dp.toPx()
                onDrawWithContent {
                    val target = if (fullScreen) size.toRect() else destination.bounds
                    val p = progress.value.coerceIn(0f, 1f)
                    if (target.isEmpty || p <= 0f) return@onDrawWithContent
                    if (fullScreen && p == 1f) {
                        drawRect(surface)
                        drawContent()
                        return@onDrawWithContent
                    }
                    val source = origin.bounds.takeUnless { it.isEmpty } ?: target
                    val fractionVisible = ((size.height - target.top) / target.height).coerceIn(0f, 1f)
                    drawRect(scrim, alpha = p * fractionVisible * if (fullScreen) .15f else .32f)

                    // Open the width just ahead of the height. The same curve runs in reverse
                    // when closing, including when the user turns around halfway through.
                    val x = p + .7f * p * (1f - p)
                    val frame = Rect(
                        lerp(source.left, target.left, x), lerp(source.top, target.top, p),
                        lerp(source.right, target.right, x), lerp(source.bottom, target.bottom, p)
                    )
                    val start = minOf(source.height / 2f, radius)
                    val corner = lerp(start, radius, p)
                    val bottom = CornerRadius(corner * (1f - p * p * p * p))
                    val top = if (fullScreen) bottom else CornerRadius(corner)
                    path.rewind()
                    path.addRoundRect(RoundRect(frame, top, top, bottom, bottom))
                    val color = lerp(originColor, surface, p.segment(0f, .55f))
                    drawPath(path, color, alpha = p.segment(0f, .18f))
                    clipPath(path) {
                        // Keep the header just below the moving top edge, even during a reversal.
                        val zoom = lerp(if (fullScreen) .24f else .84f, 1f, p)
                        withTransform({
                            translate(frame.center.x - target.center.x, frame.top - target.top)
                            scale(zoom, zoom, Offset(target.center.x, target.top))
                        }) { this@onDrawWithContent.drawContent() }
                    }
                }
            }
    ) {
        if (fullScreen) {
            Box(
                Modifier.fillMaxSize().then(fade)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                    .semantics { paneTitle = "查询记录" }
            ) { content(close, false) }
        } else {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = null, indication = null, onClickLabel = "关闭面板", onClick = close
            ))
            val sheet = rememberBottomSheetState(
                initialValue = SheetValue.Expanded, enabledValues = setOf(SheetValue.Expanded, SheetValue.Hidden)
            )
            BottomSheet(
                modifier = Modifier.align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                state = sheet, backHandlerEnabled = false, onDismissRequest = onDismissed,
                shape = RectangleShape, containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                contentWindowInsets = { WindowInsets(0) }, dragHandle = null,
                gesturesEnabled = !closing
            ) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth().origin(destination).then(fade)
                        .navigationBarsPadding().imePadding()
                ) {
                    val compact = maxHeight < 260.dp && WindowInsets.isImeVisible
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!compact) {
                            Box(
                                Modifier.fillMaxWidth().clickable(onClick = close)
                                    .semantics { dismiss { close(); true } },
                                contentAlignment = Alignment.Center
                            ) { BottomSheetDefaults.DragHandle() }
                        }
                        content(close, compact)
                    }
                }
            }
        }
        // Hit boxes are at their final positions. Block taps while they don't match the drawing.
        val entering by remember { derivedStateOf { progress.value < .88f } }
        if (closing || entering) Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
    }
}
