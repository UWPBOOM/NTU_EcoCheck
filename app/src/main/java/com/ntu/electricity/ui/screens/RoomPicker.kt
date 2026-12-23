package com.ntu.electricity.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.data.model.RoomCatalog
import com.ntu.electricity.ui.components.AppSheet

enum class PickerStep(val label: String) { CAMPUS("校区"), BUILDING("楼栋"), ROOM("房间") }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoomPicker(
    catalog: RoomCatalog,
    current: Dormitory?,
    initial: PickerStep,
    onChoose: (Dormitory) -> Unit,
    onClose: () -> Unit
) {
    var campus by rememberSaveable { mutableStateOf(current?.campus.orEmpty()) }
    var building by rememberSaveable { mutableStateOf(current?.building.orEmpty()) }
    var step by rememberSaveable { mutableStateOf(initial) }
    var term by rememberSaveable(step) { mutableStateOf("") }
    val choices = remember(catalog, campus, building, step) {
        when (step) {
            PickerStep.CAMPUS -> catalog.campusNames
            PickerStep.BUILDING -> catalog.buildings(campus)
            PickerStep.ROOM -> catalog.rooms(campus, building)
        }
    }
    val results = remember(choices, term) {
        if (term.isBlank()) choices else choices.filter { it.contains(term.trim(), ignoreCase = true) }
    }
    val selected = when (step) {
        PickerStep.CAMPUS -> campus
        PickerStep.BUILDING -> building
        PickerStep.ROOM -> current?.takeIf { it.campus == campus && it.building == building }?.room
    }
    val colors = MaterialTheme.colorScheme
    AppSheet(onClose) {
        val focus = LocalFocusManager.current
        fun go(to: PickerStep) {
            focus.clearFocus()
            step = to
        }
        fun select(name: String) {
            when (step) {
                PickerStep.CAMPUS -> {
                    if (campus != name) building = ""
                    campus = name
                    go(PickerStep.BUILDING)
                }
                PickerStep.BUILDING -> {
                    building = name
                    go(PickerStep.ROOM)
                }
                PickerStep.ROOM -> {
                    focus.clearFocus()
                    onChoose(Dormitory(campus, building, name))
                }
            }
        }
        fun back() = go(PickerStep.entries[step.ordinal - 1])
        BackHandler(enabled = step != PickerStep.CAMPUS, onBack = ::back)
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (step != PickerStep.CAMPUS) {
                    IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "上一步") }
                }
                Text("选择" + step.label, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "关闭选择") }
            }
            if (step == PickerStep.CAMPUS) {
                Spacer(Modifier.height(18.dp))
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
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
                        ) { Text(name, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { go(PickerStep.CAMPUS) }) { Text(campus) }
                    if (step == PickerStep.ROOM) {
                        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = colors.outline)
                        TextButton(onClick = { go(PickerStep.BUILDING) }) {
                            Text(building, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                val numeric = remember(choices) { choices.all { name -> name.all(Char::isDigit) } }
                TextField(
                    value = term, onValueChange = { term = it },
                    placeholder = { Text(if (step == PickerStep.ROOM) "搜索房间号" else "搜索楼栋") },
                    modifier = Modifier.fillMaxWidth(),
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
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = colors.surfaceContainerHigh,
                        focusedContainerColor = colors.surfaceContainerHigh
                    )
                )
                Spacer(Modifier.height(14.dp))
                key(step, term) {
                    if (results.isEmpty()) {
                        Box(Modifier.fillMaxWidth().height(131.dp), contentAlignment = Alignment.Center) {
                            Text("没有匹配的" + step.label, color = colors.onSurfaceVariant)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(
                                (if (step == PickerStep.ROOM) 76.dp else 96.dp) *
                                    LocalDensity.current.fontScale.coerceAtLeast(1f)
                            ),
                            modifier = Modifier.heightIn(max = 368.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(results, key = { it }) { name ->
                                val chosen = selected == name
                                FilledTonalButton(
                                    onClick = { select(name) },
                                    shapes = ButtonDefaults.shapes(
                                        shape = if (chosen) CircleShape else MaterialTheme.shapes.medium,
                                        pressedShape = CircleShape
                                    ),
                                    modifier = Modifier.heightIn(min = 52.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (chosen) colors.primary else colors.surfaceContainerLow,
                                        contentColor = if (chosen) colors.onPrimary else colors.onSurface
                                    )
                                ) { Text(name) }
                            }
                        }
                    }
                }
            }
        }
    }
}
