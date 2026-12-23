package com.ntu.electricity

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ntu.electricity.data.local.LoginStatus
import com.ntu.electricity.data.local.LoginVault
import com.ntu.electricity.data.local.UserPreferences
import com.ntu.electricity.data.model.Dormitory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginVaultTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs get() = context.getSharedPreferences("test_encrypted_login", Context.MODE_PRIVATE)
    private val alias = "ecocheck_test_migration"
    private val room = Dormitory("啬园校区", "3号楼", "3101")
    private fun instance() = LoginVault(prefs, alias)
    private val samples = listOf("example-login", "  sample'&*测试#\\  ")

    @Before fun start() { prefs.edit { clear() } }
    @After fun finish() {
        runBlocking { instance().forget() }
        context.deleteSharedPreferences("test_encrypted_login")
    }

    @Test fun migrateOnceWithoutChangingRoomOrRoundingAnything() = runBlocking {
        val options = UserPreferences(prefs)
        options.dormitory = room
        options.colorIndex = 3
        prefs.edit {
            putString("student_id", samples[0])
            putString("password", samples[1])
            putBoolean("remember_selection", true)
        }
        val first = instance()
        first.initialize()
        assertEquals(LoginStatus.ENABLED, first.status.value)
        assertFalse(prefs.contains("student_id") || prefs.contains("password") || prefs.contains("remember_selection"))
        assertFalse(samples.any { prefs.all.toString().contains(it) })
        val data = prefs.getString("school_login_encrypted_v1", null)
        val next = instance()
        next.initialize()
        assertEquals(data, prefs.getString("school_login_encrypted_v1", null))
        assertEquals(samples, Json.decodeFromString<List<String>>(requireNotNull(next.payloadForLogin())))
        assertEquals(room, options.dormitory)
        assertEquals(3, options.colorIndex)
    }

    @Test fun pauseReplaceForgetAndRestart() = runBlocking {
        val first = instance()
        first.initialize()
        assertNull(first.payloadForLogin())
        assertTrue(first.save(samples[0], samples[1]))
        assertTrue(first.setEnabled(false))
        val next = instance()
        next.initialize()
        assertEquals(LoginStatus.PAUSED, next.status.value)
        assertNull(next.payloadForLogin())
        assertTrue(next.setEnabled(true))
        assertEquals(samples, Json.decodeFromString<List<String>>(requireNotNull(next.payloadForLogin())))
        assertTrue(next.save("other", "example2"))
        assertEquals(listOf("other", "example2"), Json.decodeFromString<List<String>>(requireNotNull(next.payloadForLogin())))
        assertTrue(next.forget())
        assertFalse(prefs.contains("school_login_encrypted_v1"))
        assertNull(next.payloadForLogin())
    }

    @Test fun unreadableEntryDoesNotDisableManualQueries() = runBlocking {
        val vault = instance()
        vault.initialize()
        assertTrue(vault.save(samples[0], samples[1]))
        prefs.edit { putString("school_login_encrypted_v1", "broken") }
        assertNull(vault.payloadForLogin())
        assertEquals(LoginStatus.UNAVAILABLE, vault.status.value)
        assertTrue(vault.save(samples[0], samples[1]))
        assertEquals(LoginStatus.ENABLED, vault.status.value)
    }
}
