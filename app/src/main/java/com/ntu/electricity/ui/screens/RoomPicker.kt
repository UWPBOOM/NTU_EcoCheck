package com.ntu.electricity.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.data.model.RoomCatalog
import com.ntu.electricity.ui.components.Emphasized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class PickerStep(val label: String) {
    CAMPUS("校区"), BUILDING("楼栋"), ROOM("房间");

    val parent get() = entries.getOrNull(ordinal - 1)
}

private const val LevelDuration = 400

private fun AnimatedContentTransitionScope<PickerStep>.levelChange(title: Boolean = false): ContentTransform {
    val direction = if (targetState > initialState) 1 else -1
    val travel = tween<IntOffset>(LevelDuration, easing = Emphasized)
    // Use a common moving edge. A paused back gesture must never show overlapping room numbers.
    val enter = if (title) {
        slideInVertically(travel) { it * direction } + fadeIn(tween(175, delayMillis = 48))
    } else slideInHorizontally(travel) { it * direction }
    val exit = if (title) {
        slideOutVertically(travel) { -it * direction } + fadeOut(tween(110))
    } else slideOutHorizontally(travel) { -it * direction }
    return (enter togetherWith exit).using(SizeTransform { _, _ -> tween(LevelDuration, easing = Emphasized) })
}

@Composable
fun RoomPicker(
    catalog: RoomCatalog,
    current: Dormitory?,
    compact: Boolean,
    onChoose: (Dormitory) -> Unit,
    onClose: () -> Unit
) {
    var campus by rememberSaveable { mutableStateOf(current?.campus.orEmpty()) }
    var building by rememberSaveable { mutableStateOf(current?.building.orEmpty()) }
    var step by rememberSaveable { mutableStateOf(if (current == null) PickerStep.CAMPUS else PickerStep.ROOM) }
    val motion = remember { SeekableTransitionState(step) }
    val transition = rememberTransition(motion, label = "宿舍选择")
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val pages = rememberSaveableStateHolder()
    fun go(to: PickerStep) {
        focus.clearFocus()
        step = to
    }
    fun back() = step.parent?.let(::go) ?: onClose()
    LaunchedEffect(step) { motion.animateTo(step) }
    PredictiveBackHandler(enabled = step.parent != null) { events ->
        val from = step
        val parent = from.parent
        val settled = motion.currentState == from && motion.targetState == from
        try {
            events.collect { event ->
                if (parent != null && settled && step == from) {
                    motion.seekTo(.36f * event.progress, parent)
                }
            }
            if (step == from) back()
        } catch (_: CancellationException) {
            if (step == from) scope.launch { motion.animateTo(from) }
        }
    }

    val searchOnly = compact && step != PickerStep.CAMPUS
    Column(
        Modifier.fillMaxWidth()
            .padding(top = if (searchOnly) 8.dp else 0.dp, bottom = if (searchOnly) 0.dp else 16.dp)
    ) {
        if (!searchOnly) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    // Give the incoming title its final inset from the first frame, independent
                    // of how far the arrow's appearance or disappearance has progressed.
                    transition.AnimatedContent(
                        Modifier.fillMaxWidth(), transitionSpec = { levelChange(title = true) }
                    ) { level ->
                        Text(
                            "选择" + level.label,
                            Modifier.padding(start = if (level == PickerStep.CAMPUS) 0.dp else 48.dp),
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    transition.AnimatedVisibility(
                        visible = { it != PickerStep.CAMPUS },
                        enter = fadeIn(tween(130, 85)) + scaleIn(tween(245, 75, Emphasized), initialScale = .65f),
                        exit = fadeOut(tween(65)) + scaleOut(tween(90), targetScale = .8f)
                    ) {
                        IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "上一步") }
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "关闭选择") }
            }
        }
        SharedTransitionLayout(Modifier.fillMaxWidth()) {
            transition.AnimatedContent(transitionSpec = { levelChange() }) { page ->
                // Each outgoing page keeps its own data and handlers until the transition ends.
                val pageScope = this
                val key = when (page) {
                    PickerStep.CAMPUS -> "campuses"
                    PickerStep.BUILDING -> "buildings/$campus"
                    PickerStep.ROOM -> "rooms/$campus/$building"
                }
                pages.SaveableStateProvider(key) {
                    val choices = when (page) {
                        PickerStep.CAMPUS -> catalog.campusNames
                        PickerStep.BUILDING -> catalog.buildings(campus)
                        PickerStep.ROOM -> catalog.rooms(campus, building)
                    }
                    val label: @Composable (PickerStep, String) -> Unit = { level, name ->
                        MovingLabel(level, name, page, building, pageScope)
                    }
                    if (page == PickerStep.CAMPUS) {
                        CampusList(choices, campus, label) { name ->
                            if (step == page) {
                                if (campus != name) building = ""
                                campus = name
                                go(PickerStep.BUILDING)
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                            if (!searchOnly) {
                                PickerPath(page, campus, building, label) { if (step == page) go(it) }
                            }
                            val selected = if (page == PickerStep.BUILDING) building
                                else current?.takeIf { it.campus == campus && it.building == building }?.room
                            val search = Modifier.sharedElement(
                                rememberSharedContentState("search"), pageScope, boundsTransform = NameMotion
                            )
                            ChoiceGrid(page, choices, selected, searchOnly, search, label) { name ->
                                if (step == page) {
                                    if (page == PickerStep.BUILDING) {
                                        building = name
                                        go(PickerStep.ROOM)
                                    } else {
                                        focus.clearFocus()
                                        onChoose(Dormitory(campus, building, name))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val NameMotion = BoundsTransform { _, _ -> tween(LevelDuration, easing = Emphasized) }

// The label and its backing travel together above the search field. Use real padding so that
// the shared layer always has room for the rounded ends, including on slow back gestures.
@Composable
private fun SharedTransitionScope.MovingLabel(
    level: PickerStep,
    name: String,
    page: PickerStep,
    selectedBuilding: String,
    visibility: AnimatedVisibilityScope
) {
    val shared = rememberSharedContentState(level to name)
    val colors = MaterialTheme.colorScheme
    val backing = when {
        level != page -> colors.surface
        page == PickerStep.BUILDING && selectedBuilding == name -> colors.primary
        else -> colors.surfaceContainerLow
    }
    Text(
        name,
        modifier = Modifier.sharedElement(shared, visibility, boundsTransform = NameMotion, zIndexInOverlay = 1f)
            .drawBehind {
                if (shared.isMatchFound) drawRoundRect(backing, cornerRadius = CornerRadius(size.height / 2))
            }
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = if (page == PickerStep.CAMPUS) MaterialTheme.typography.titleMedium
            else MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center, maxLines = if (level == page) 2 else 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun PickerPath(
    page: PickerStep,
    campus: String,
    building: String,
    label: @Composable (PickerStep, String) -> Unit,
    go: (PickerStep) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { go(PickerStep.CAMPUS) }) { label(PickerStep.CAMPUS, campus) }
        if (page == PickerStep.ROOM) {
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
            TextButton(onClick = { go(PickerStep.BUILDING) }) { label(PickerStep.BUILDING, building) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CampusList(
    choices: List<String>,
    selected: String,
    label: @Composable (PickerStep, String) -> Unit,
    select: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 18.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        choices.forEachIndexed { i, name ->
            SegmentedListItem(
                onClick = { select(name) },
                shapes = ListItemDefaults.segmentedShapes(i, choices.size),
                leadingContent = {
                    Box(
                        Modifier.size(42.dp).background(
                            if (selected == name) colors.primaryContainer else colors.secondaryContainer,
                            MaterialShapes.Cookie7Sided.toShape()
                        ), contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.School, null, Modifier.size(22.dp), tint = colors.onSecondaryContainer)
                    }
                },
                trailingContent = {
                    Icon(if (selected == name) Icons.Rounded.Check else Icons.Rounded.ChevronRight, null)
                },
                colors = ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainerLow),
                contentPadding = PaddingValues(17.dp)
            ) { label(PickerStep.CAMPUS, name) }
        }
    }
}

@Composable
private fun ChoiceGrid(
    page: PickerStep,
    choices: List<String>,
    selected: String?,
    compact: Boolean,
    modifier: Modifier,
    label: @Composable (PickerStep, String) -> Unit,
    select: (String) -> Unit
) {
    var term by rememberSaveable { mutableStateOf("") }
    val results = remember(choices, term) {
        if (term.isBlank()) choices else choices.filter { it.contains(term.trim(), ignoreCase = true) }
    }
    val numeric = remember(choices) { choices.all { name -> name.all(Char::isDigit) } }
    // Base the column width on the full list. Filtering or returning to this page
    // must not change the column count underneath the selected room.
    val cellWidth = remember(page, choices) {
        when {
            page == PickerStep.BUILDING -> 96.dp
            choices.count { it.length > 6 } > choices.size / 2 -> 124.dp
            else -> 76.dp
        }
    }
    val colors = MaterialTheme.colorScheme
    val normalShape = ButtonDefaults.shapes(shape = MaterialTheme.shapes.medium, pressedShape = CircleShape)
    val selectedShape = ButtonDefaults.shapes(shape = CircleShape, pressedShape = CircleShape)
    val normalColors = ButtonDefaults.filledTonalButtonColors(
        containerColor = colors.surfaceContainerLow, contentColor = colors.onSurface
    )
    val selectedColors = ButtonDefaults.filledTonalButtonColors(
        containerColor = colors.primary, contentColor = colors.onPrimary
    )
    val focus = LocalFocusManager.current
    TextField(
        value = term, onValueChange = { term = it },
        placeholder = { Text(if (page == PickerStep.ROOM) "搜索房间号" else "搜索楼栋") },
        modifier = modifier.fillMaxWidth(),
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = if (term.isNotEmpty()) {
            { IconButton(onClick = { term = "" }) { Icon(Icons.Rounded.Close, "清空搜索") } }
        } else null,
        singleLine = true, shape = CircleShape,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(onSearch = {
            if (results.size == 1) select(results.first()) else focus.clearFocus()
        }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = colors.surfaceContainerHigh, unfocusedContainerColor = colors.surfaceContainerHigh
        )
    )
    Spacer(Modifier.height(if (compact) 4.dp else 14.dp))
    // A short search result must not move the search field or the user's finger.
    Box(Modifier.fillMaxWidth().height(368.dp)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(cellWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(results, key = { it }) { name ->
                val chosen = selected == name
                FilledTonalButton(
                    onClick = { select(name) },
                    shapes = if (chosen) selectedShape else normalShape,
                    modifier = Modifier.animateItem().heightIn(min = 52.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                    elevation = null,
                    colors = if (chosen) selectedColors else normalColors
                ) {
                    if (page == PickerStep.BUILDING) label(page, name) else Text(name, textAlign = TextAlign.Center)
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(results.isEmpty(), Modifier.align(Alignment.Center)) {
            Text("没有匹配的" + page.label, color = colors.onSurfaceVariant)
        }
    }
}
