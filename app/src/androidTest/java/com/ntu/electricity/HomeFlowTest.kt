package com.ntu.electricity

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ntu.electricity.data.local.AppDatabase
import com.ntu.electricity.data.local.LoginStatus
import com.ntu.electricity.data.local.LoginVault
import com.ntu.electricity.data.local.UserPreferences
import com.ntu.electricity.data.local.entity.QueryHistoryEntity
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.ui.screens.HomeScreen
import com.ntu.electricity.ui.theme.NTUElectricityTheme
import com.ntu.electricity.viewmodel.HomeState
import com.ntu.electricity.viewmodel.HomeViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** The tests never load a school page. All records are fixtures in an in-memory Room database. */
@RunWith(AndroidJUnit4::class)
class HomeFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = compose.activity.application
    private val testPrefs get() = app.getSharedPreferences("ecocheck_test_preferences", Context.MODE_PRIVATE)
    private lateinit var database: AppDatabase
    private lateinit var model: HomeViewModel
    private lateinit var vault: LoginVault
    private val room = Dormitory("啬园校区", "3号楼", "3101")

    @Before fun start() {
        testPrefs.edit { clear() }
        vault = LoginVault(testPrefs, "ecocheck_test_ui")
        database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        compose.runOnUiThread {
            model = HomeViewModel(app, UserPreferences(testPrefs, vault), database.queryHistoryDao())
        }
        compose.waitUntil(10_000) { model.state.value.catalog != null }
    }

    @After fun finish() {
        compose.runOnUiThread { model.viewModelScope.cancel() }
        database.close()
        runBlocking { vault.forget() }
        app.deleteSharedPreferences("ecocheck_test_preferences")
    }

    @Test fun rememberDisabledDoesNotImportOldCredentials() {
        val prefs = UserPreferences(testPrefs)
        prefs.dormitory = room
        prefs.colorIndex = 3
        testPrefs.edit {
            putString("student_id", "fixture")
            putString("password", "fixture")
            putBoolean("remember_selection", false)
        }
        val migrated = LoginVault(testPrefs, "ecocheck_test_ui")
        runBlocking { migrated.initialize() }
        assertEquals(LoginStatus.EMPTY, migrated.status.value)
        assertEquals(setOf("color_index", "campus", "building", "room"), testPrefs.all.keys)
        assertEquals(room, prefs.dormitory)
        assertEquals(3, prefs.colorIndex)
    }

    @Test fun manageAutomaticFillFromSettings() {
        compose.setContent { EcoCheck(model) }
        compose.onNodeWithContentDescription("设置").performClick()
        compose.onNodeWithText("账号自动填充").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("example")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("example-only")
        compose.onNodeWithText("保存并启用").performClick()
        compose.waitUntil(5_000) { vault.status.value == LoginStatus.ENABLED }
        compose.waitForIdle()
        compose.onNodeWithText("账号自动填充").performClick()
        compose.onNodeWithText("暂停填充").performClick()
        compose.waitUntil(5_000) { vault.status.value == LoginStatus.PAUSED }
        compose.waitForIdle()
        compose.onNodeWithText("账号自动填充").performClick()
        compose.onNodeWithText("删除已存账号").performClick()
        compose.onNodeWithText("确认删除").performClick()
        compose.waitUntil(5_000) { vault.status.value == LoginStatus.EMPTY }
        assertNull(runBlocking { vault.payloadForLogin() })
    }

    @Test fun canceledAndDuplicateCallbacksAreIgnored() {
        compose.runOnUiThread {
            model.selectRoom(room)
            model.query()
            model.cancelQuery()
            model.onBalance("123")
            model.query()
            model.onBalance("65.03210")
            model.onBalance("999")
        }
        compose.waitUntil(5_000) { model.state.value.history.isNotEmpty() }
        val record = runBlocking { database.queryHistoryDao().getAllHistory().first().single() }
        assertTrue(room.matches(record))
        assertEquals("65.03210", record.electricity)
        assertNull(model.state.value.activeQuery)
    }

    @Test fun searchSelectAndSwitchRooms() {
        compose.setContent { EcoCheck(model) }
        compose.onNodeWithText("选择宿舍").performClick()
        compose.onNodeWithText(room.campus).performClick()
        compose.onNodeWithText(room.building).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("00000")
        compose.onNodeWithText("没有匹配的房间").assertExists()
        compose.onNodeWithContentDescription("清空搜索").performClick()
        compose.onNodeWithContentDescription("清空搜索").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement(room.room)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("查询电量").assertExists()
        assertEquals(room, model.state.value.selected?.dormitory)
        assertEquals(room, UserPreferences(testPrefs).dormitory)
        compose.onNodeWithText("3号楼 · 3101").performClick()
        compose.onNodeWithText("3103").performClick()
        assertEquals("3103", model.state.value.selected?.dormitory?.room)
        compose.onNodeWithContentDescription("尚未查询电量").assertExists()
    }

    @Test fun returningToBuildingsRestoresScrollAndSearch() {
        val building = requireNotNull(model.state.value.catalog).buildings(room.campus)[24]
        compose.setContent { EcoCheck(model) }
        compose.onNodeWithText("选择宿舍").performClick()
        compose.onNodeWithText(room.campus).performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(24)
        compose.onNodeWithText(building).assertIsDisplayed().performClick()
        compose.onNodeWithText("选择房间").assertIsDisplayed()
        compose.onNodeWithContentDescription("上一步").performClick()
        compose.onNodeWithText(building).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("3")
        compose.onNodeWithText(room.building).performClick()
        compose.onNode(hasSetTextAction()).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )
        cancelPredictiveBack()
        compose.onNodeWithText("选择房间").assertIsDisplayed()
        compose.onNodeWithText("选择楼栋").assertDoesNotExist()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNode(hasSetTextAction()).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("3"))
        )
        compose.onNodeWithText(room.building).assertIsDisplayed()
        compose.onNodeWithText(room.campus).performClick()
        compose.onNodeWithText("选择校区").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭选择").performClick()
        compose.onNodeWithText("选择宿舍").assertIsDisplayed()
        assertNull(model.state.value.selected)
    }

    private fun cancelPredictiveBack() {
        val back = compose.activity.onBackPressedDispatcher
        compose.runOnIdle {
            back.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(180f, 300f, .8f, BackEventCompat.EDGE_LEFT))
        }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnUiThread { back.dispatchOnBackCancelled() }
    }

    @Test fun reversingAPickerTransitionDoesNotSelectAnOutgoingRoom() {
        compose.setContent { EcoCheck(model) }
        compose.onNodeWithText("选择宿舍").performClick()
        compose.onNodeWithText(room.campus).performClick()
        compose.onNodeWithText(room.building).assertIsDisplayed()
        val back = compose.activity.onBackPressedDispatcher
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText(room.building).performClick()
            compose.mainClock.advanceTimeBy(144)
            compose.onNodeWithText("选择房间").assertExists()
            compose.runOnUiThread { back.onBackPressed() }
            compose.mainClock.advanceTimeBy(64)
            compose.onNodeWithText(room.room).performClick()
            compose.mainClock.advanceTimeBy(700)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("选择楼栋").assertIsDisplayed()
        compose.onNodeWithText("选择房间").assertDoesNotExist()
        assertNull(model.state.value.selected)
        compose.onNodeWithText(room.building).performClick()
        compose.onNodeWithText(room.room).performClick()
        compose.onNodeWithText("3号楼 · 3101").assertIsDisplayed()
    }

    @Test fun historyGestureCanCancelOrReverseMidFlight() {
        compose.setContent { EcoCheck(model) }
        val back = compose.activity.onBackPressedDispatcher
        compose.onNodeWithContentDescription("查询记录").performClick()
        compose.onNodeWithText("还没有查询记录").assertIsDisplayed()
        compose.onNodeWithText("选择宿舍").assertDoesNotExist()
        cancelPredictiveBack()
        compose.onNodeWithText("还没有查询记录").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("选择宿舍").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("查询记录").performClick()
            compose.mainClock.advanceTimeBy(120)
            compose.runOnIdle { back.onBackPressed() }
            compose.mainClock.advanceTimeBy(80)
            compose.onNodeWithText("还没有查询记录").assertExists()
            compose.mainClock.advanceTimeBy(650)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("选择宿舍").assertIsDisplayed()
        compose.onNodeWithText("还没有查询记录").assertDoesNotExist()
    }

    private fun sampleHistory(): List<QueryHistoryEntity> {
        val today = LocalDate.now()
        return listOf("56.82746", "58.305", "60.914", "62.72", "66.12", "67.08", "69.23").mapIndexed { index, value ->
            QueryHistoryEntity(
                id = (10 - index).toLong(),
                date = today.minusDays((index / 2).toLong()).toString(),
                time = if (index % 2 == 0) "14:20:00" else "08:36:12",
                electricity = value, campus = room.campus, building = room.building, room = room.room,
                timestamp = (100 - index).toLong()
            )
        }
    }

    @Test fun historyFilterAndConfirmationAreIndependentOfSelectedRoom() {
        val samples = sampleHistory()
        val other = samples.first().copy(id = 20, room = "3103", electricity = "14.23", timestamp = 101)
        runBlocking {
            for (record in samples + other) database.queryHistoryDao().insert(record)
        }
        compose.runOnUiThread { model.selectRoom(room) }
        compose.waitUntil(5_000) { model.state.value.history.size == samples.size + 1 }
        compose.setContent { EcoCheck(model) }
        compose.onNodeWithContentDescription("剩余电量 56.82746 度", substring = true).assertExists()
        compose.onNodeWithText("刷新电量").assertExists()
        compose.onNodeWithContentDescription("查询记录").performClick()
        compose.onNodeWithText("14.23 度").assertExists()
        compose.onNodeWithText("当前宿舍").performClick()
        compose.onNodeWithText("14.23 度").assertDoesNotExist()
        compose.onNodeWithText("56.82746 度").assertExists()
        capture("history")
        compose.onNodeWithContentDescription("清空全部记录").performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(8, model.state.value.history.size)
        compose.onNodeWithContentDescription("清空全部记录").performClick()
        compose.onNodeWithText("全部清空").performClick()
        compose.waitUntil(5_000) { model.state.value.history.isEmpty() }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("尚未查询电量").assertExists()
        assertEquals(room, model.state.value.selected?.dormitory)
    }

    @Test fun pickingARoomAndReturningFromHistoryKeepsTheLastReading() {
        val samples = sampleHistory()
        val other = samples.first().copy(id = 15, room = "3103", electricity = "14.23", timestamp = 101)
        runBlocking { (samples + other).forEach { database.queryHistoryDao().insert(it) } }
        compose.waitUntil(5_000) { model.state.value.history.size == samples.size + 1 }
        compose.setContent { EcoCheck(model) }
        compose.onNodeWithText("选择宿舍").assertIsDisplayed()

        val record = InstrumentationRegistry.getArguments().getString("captureMotion") == "true"
        var index = 0
        fun settle(frames: Int = 58) {
            if (!record) return compose.waitForIdle()
            repeat(frames) {
                compose.mainClock.advanceTimeByFrame()
                writeFrame("motion-" + (index++).toString().padStart(4, '0'))
            }
        }
        if (record) compose.mainClock.autoAdvance = false
        try {
            settle(32)
            compose.onNodeWithText("选择宿舍").performClick()
            settle()
            compose.onNodeWithText(room.campus).performClick()
            settle()
            compose.onNodeWithText(room.building).performClick()
            settle()
            compose.onNodeWithText(room.room).performClick()
            settle(82)
            val reading = compose.onNodeWithContentDescription("剩余电量 56.82746 度", substring = true)
            val position = reading.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            compose.onNodeWithContentDescription("查询记录").performClick()
            settle(77)
            compose.onNodeWithText("当前宿舍").performClick()
            settle(65)
            compose.onNodeWithText("14.23 度").assertDoesNotExist()
            compose.onNodeWithContentDescription("返回").performClick()
            settle(68)
            assertEquals(position, reading.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
            assertEquals(room, model.state.value.selected?.dormitory)
            assertEquals(samples.size + 1, model.state.value.history.size)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun lightHome() = sampleHome(false)
    @Test fun darkHome() = sampleHome(true)

    private fun sampleHome(dark: Boolean) {
        val catalog = requireNotNull(model.state.value.catalog)
        val sample = HomeState(catalog = catalog, selected = catalog.resolve(room), history = sampleHistory())
        compose.setContent {
            NTUElectricityTheme(dark = dark) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        HomeScreen(sample, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("剩余电量 56.82746 度", substring = true).assertIsDisplayed()
        capture(if (dark) "home-dark" else "home")
        compose.onNodeWithText("电量变化").performScrollTo().assertIsDisplayed()
    }

    // Optional documentation images only ever show synthetic data in this test activity.
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureScreens") != "true") return
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        writeFrame(name)
    }

    private fun writeFrame(name: String) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(app.cacheDir, "$name.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
