package com.ntu.electricity

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ntu.electricity.ui.components.HomeAnchors
import com.ntu.electricity.ui.components.MotionPanel
import com.ntu.electricity.ui.screens.*
import com.ntu.electricity.ui.theme.NTUElectricityTheme
import com.ntu.electricity.viewmodel.HomeViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { EcoCheck() }
    }
}

private enum class Panel { HISTORY, PICKER, SETTINGS }

@Composable
internal fun EcoCheck(model: HomeViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    val anchors = remember { HomeAnchors() }
    val snackbars = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbars.showSnackbar(it)
            model.showMessage(null)
        }
    }
    NTUElectricityTheme(colorIndex = state.colorIndex) {
        val query = state.activeQuery
        val colors = MaterialTheme.colorScheme
        Scaffold(
            contentWindowInsets = if (query != null) WindowInsets.safeDrawing
                else WindowInsets.systemBars.union(WindowInsets.displayCutout),
            snackbarHost = { SnackbarHost(snackbars) },
            containerColor = colors.surface
        ) { padding ->
            val page = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
            if (query != null) {
                Box(page) {
                    PortalScreen(query, model.loginVault, onClose = model::cancelQuery, onBalance = model::onBalance)
                }
                return@Scaffold
            }
            val catalog = state.catalog
            val current = state.selected?.dormitory
            val active = panel.takeUnless { it == Panel.PICKER && catalog == null }
            // Retain the exact scroll position and the original dial while another surface is open.
            Box(
                if (active == null) page else page.clearAndSetSemantics {}.focusProperties { canFocus = false },
                contentAlignment = Alignment.TopCenter
            ) {
                Box(Modifier.widthIn(max = 630.dp).fillMaxSize()) {
                    HomeScreen(
                        state, onPick = { panel = Panel.PICKER },
                        onQuery = model::query, onReload = model::loadRooms,
                        onHistory = { panel = Panel.HISTORY },
                        onSettings = { panel = Panel.SETTINGS }, anchors = anchors
                    )
                }
            }
            if (active != null) {
                val anchor = when (active) {
                    Panel.HISTORY -> anchors.history
                    Panel.SETTINGS -> anchors.settings
                    Panel.PICKER -> if (current == null) anchors.choose else anchors.room
                }
                MotionPanel(
                    origin = anchor,
                    originColor = when (anchor) {
                        anchors.choose -> colors.primary
                        anchors.room -> colors.surfaceContainerLow
                        else -> colors.surfaceContainerHigh
                    },
                    fullScreen = active == Panel.HISTORY,
                    onDismissed = { panel = null }
                ) { close, compact ->
                    when (active) {
                        Panel.HISTORY -> Box(page, contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 630.dp).fillMaxSize()) {
                                HistoryScreen(state.history, current, model::clearHistory, close)
                            }
                        }
                        Panel.PICKER -> RoomPicker(
                            requireNotNull(catalog), current, compact,
                            onChoose = { model.selectRoom(it); close() }, onClose = close
                        )
                        Panel.SETTINGS -> SettingsSheet(
                            loginVault = model.loginVault,
                            colorIndex = state.colorIndex, onColor = model::setColor,
                            onClear = { close(); model.showMessage("已清除本机登录状态") },
                            onClose = close
                        )
                    }
                }
            }
        }
    }
}
