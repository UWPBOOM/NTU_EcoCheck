package com.ntu.electricity

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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

@Composable
internal fun EcoCheck(model: HomeViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    var history by rememberSaveable { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf<PickerStep?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val snackbars = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbars.showSnackbar(it)
            model.showMessage(null)
        }
    }
    NTUElectricityTheme(colorIndex = state.colorIndex) {
        BackHandler(enabled = history) { history = false }
        val query = state.activeQuery
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbars) },
            containerColor = MaterialTheme.colorScheme.surface
        ) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                if (query != null) {
                    PortalScreen(query, model.loginVault, onClose = model::cancelQuery, onBalance = model::onBalance)
                } else {
                    Box(Modifier.widthIn(max = 630.dp).fillMaxSize()) {
                        if (history) {
                            HistoryScreen(
                                history = state.history,
                                current = state.selected?.dormitory,
                                onClear = model::clearHistory,
                                onBack = { history = false }
                            )
                        } else {
                            HomeScreen(
                                state,
                                onPick = { picker = it },
                                onQuery = model::query,
                                onReload = model::loadRooms,
                                onHistory = { history = true },
                                onSettings = { settings = true }
                            )
                        }
                    }
                }
            }
        }
        val catalog = state.catalog
        val step = picker
        if (catalog != null && step != null) {
            RoomPicker(
                catalog, state.selected?.dormitory, step,
                onChoose = { model.selectRoom(it); picker = null },
                onClose = { picker = null }
            )
        }
        if (settings) {
            SettingsSheet(
                loginVault = model.loginVault,
                colorIndex = state.colorIndex, onColor = model::setColor,
                onClear = { settings = false; model.showMessage("已清除本机登录状态") },
                onClose = { settings = false }
            )
        }
    }
}
