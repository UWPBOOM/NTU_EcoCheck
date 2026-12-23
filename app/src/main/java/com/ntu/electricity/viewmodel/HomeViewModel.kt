package com.ntu.electricity.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ntu.electricity.EcoCheckApplication
import com.ntu.electricity.data.local.LoginStatus
import com.ntu.electricity.data.local.UserPreferences
import com.ntu.electricity.data.local.dao.QueryHistoryDao
import com.ntu.electricity.data.local.entity.QueryHistoryEntity
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.data.model.QueryTarget
import com.ntu.electricity.data.model.RoomCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class HomeState(
    val catalog: RoomCatalog? = null,
    val catalogFailed: Boolean = false,
    val selected: QueryTarget? = null,
    val activeQuery: QueryTarget? = null,
    val history: List<QueryHistoryEntity> = emptyList(),
    val colorIndex: Int = 0,
    val message: String? = null
)

class HomeViewModel internal constructor(
    application: Application,
    private val prefs: UserPreferences,
    private val historyDao: QueryHistoryDao
) : AndroidViewModel(application) {
    constructor(application: Application) : this(
        application, (application as EcoCheckApplication).preferences, application.database.queryHistoryDao()
    )

    private val mutableState = MutableStateFlow(HomeState(colorIndex = prefs.colorIndex))
    val state = mutableState.asStateFlow()
    val loginVault = prefs.loginVault

    init {
        viewModelScope.launch {
            loginVault.initialize()
            if (loginVault.status.value == LoginStatus.UNAVAILABLE) {
                showMessage("自动填充需要重新设置，可在学校网页手动登录")
            }
        }
        loadRooms()
        viewModelScope.launch {
            historyDao.getAllHistory()
                .catch { showMessage("暂时无法读取本机的查询记录") }
                .collect { records -> mutableState.update { it.copy(history = records) } }
        }
    }

    fun loadRooms() {
        mutableState.update { it.copy(catalogFailed = false) }
        viewModelScope.launch {
            try {
                val catalog = withContext(Dispatchers.IO) {
                    getApplication<Application>().assets.open("ntu_electricity_rooms.json").bufferedReader().use {
                        RoomCatalog.parse(it.readText())
                    }
                }
                val selected = catalog.resolve(prefs.dormitory)
                mutableState.update { it.copy(catalog = catalog, selected = selected) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(catalogFailed = true) }
            }
        }
    }

    fun selectRoom(dormitory: Dormitory) {
        val target = state.value.catalog?.resolve(dormitory)
            ?: return showMessage("找不到这间宿舍，请重新选择")
        prefs.dormitory = dormitory
        mutableState.update { it.copy(selected = target) }
    }

    fun setColor(index: Int) {
        prefs.colorIndex = index
        mutableState.update { it.copy(colorIndex = index) }
    }

    fun query() {
        val target = state.value.selected ?: return
        mutableState.update { it.copy(activeQuery = target, message = null) }
    }

    fun cancelQuery() {
        mutableState.update { it.copy(activeQuery = null) }
    }

    // Consume the active request before leaving the WebView or doing asynchronous I/O.
    fun onBalance(value: String) {
        val room = state.value.activeQuery?.dormitory ?: return
        cancelQuery()
        val now = LocalDateTime.now()
        val record = QueryHistoryEntity(
            date = now.toLocalDate().toString(),
            time = now.format(DateTimeFormatter.ofPattern("HH:mm:ss")),
            electricity = value,
            campus = room.campus,
            building = room.building,
            room = room.room
        )
        viewModelScope.launch {
            try {
                historyDao.insert(record)
                showMessage("已更新电量")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showMessage("剩余 " + value + " 度，本次结果未能保存")
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                historyDao.deleteAll()
                showMessage("已清空查询记录")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showMessage("清空失败，请稍后重试")
            }
        }
    }

    fun showMessage(message: String?) {
        mutableState.update { it.copy(message = message) }
    }
}
