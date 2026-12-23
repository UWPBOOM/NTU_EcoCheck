package com.ntu.electricity.data.local

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class LoginStatus(val description: String) {
    LOADING("正在检查本机设置"),
    EMPTY("保存学校账号和密码"),
    ENABLED("已开启 · 仅填入学校登录页"),
    PAUSED("已暂停 · 账号仍保存在本机"),
    UNAVAILABLE("无法使用已存信息，请重新设置")
}

/** Keeps plaintext out of view-model state, saved state, logging and WebView scripts. */
class LoginVault internal constructor(
    private val prefs: SharedPreferences,
    private val alias: String = "ntu_ecocheck_login_v1"
) {
    private val lock = Mutex()
    private val statusFlow = MutableStateFlow(LoginStatus.LOADING)
    val status = statusFlow.asStateFlow()

    private suspend fun <T> onDisk(action: () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { action() }
    }

    /** Replace old cleartext and store the encrypted entry in a single preference transaction. */
    suspend fun initialize() = onDisk {
        if (statusFlow.value != LoginStatus.LOADING) return@onDisk
        val legacy = prefs.contains("password") || prefs.contains("student_id") || prefs.contains("remember_selection")
        if (legacy) {
            val change = prefs.edit().remove("student_id").remove("password").remove("remember_selection")
            var failed = false
            if (!prefs.contains(DATA) && prefs.getBoolean("remember_selection", true)) {
                val user = prefs.getString("student_id", null)?.trim().orEmpty()
                val password = prefs.getString("password", null).orEmpty()
                if (user.isNotBlank() && password.isNotEmpty()) {
                    try {
                        change.putString(DATA, seal(user, password)).putBoolean(ENABLED, true)
                    } catch (_: Exception) {
                        // Never keep a cleartext fallback on devices with an unavailable keystore.
                        failed = true
                    }
                }
            }
            if (!change.commit() || failed) {
                statusFlow.value = LoginStatus.UNAVAILABLE
                return@onDisk
            }
        }
        statusFlow.value = when {
            !prefs.contains(DATA) -> LoginStatus.EMPTY
            prefs.getBoolean(ENABLED, false) -> LoginStatus.ENABLED
            else -> LoginStatus.PAUSED
        }
    }

    suspend fun save(user: String, password: String): Boolean = onDisk {
        if (user.isBlank() || password.isEmpty()) return@onDisk false
        val entry = try { seal(user.trim(), password) } catch (_: Exception) { return@onDisk false }
        val ok = prefs.edit().putString(DATA, entry).putBoolean(ENABLED, true).commit()
        statusFlow.value = if (ok) LoginStatus.ENABLED else LoginStatus.UNAVAILABLE
        ok
    }

    suspend fun setEnabled(enabled: Boolean): Boolean = onDisk {
        if (statusFlow.value !in listOf(LoginStatus.ENABLED, LoginStatus.PAUSED)) return@onDisk false
        if (!prefs.edit().putBoolean(ENABLED, enabled).commit()) return@onDisk false
        statusFlow.value = if (enabled) LoginStatus.ENABLED else LoginStatus.PAUSED
        true
    }

    suspend fun forget(): Boolean = onDisk {
        val ok = prefs.edit().remove(DATA).remove(ENABLED).remove("student_id").remove("password")
            .remove("remember_selection").commit()
        val deleted = runCatching { keyStore().deleteEntry(alias) }.isSuccess
        statusFlow.value = if (ok && deleted) LoginStatus.EMPTY else LoginStatus.UNAVAILABLE
        ok && deleted
    }

    /** Only the short-lived port for a verified password form calls this. */
    internal suspend fun payloadForLogin(): String? = onDisk {
        if (statusFlow.value != LoginStatus.ENABLED || !prefs.getBoolean(ENABLED, false)) return@onDisk null
        try {
            val encrypted = Base64.decode(checkNotNull(prefs.getString(DATA, null)), Base64.NO_WRAP)
            require(encrypted.size >= IV_LENGTH + 16)
            val key = keyStore().getKey(alias, null) as SecretKey
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, encrypted, 0, IV_LENGTH))
            val bytes = cipher.doFinal(encrypted, IV_LENGTH, encrypted.size - IV_LENGTH)
            try { bytes.decodeToString() } finally { bytes.fill(0) }
        } catch (_: Exception) {
            statusFlow.value = LoginStatus.UNAVAILABLE
            null
        }
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun seal(user: String, password: String): String {
        val key = keyStore().getKey(alias, null) as? SecretKey ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generator.generateKey()
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == IV_LENGTH)
        val bytes = Json.encodeToString(listOf(user, password)).encodeToByteArray()
        return try {
            Base64.encodeToString(cipher.iv + cipher.doFinal(bytes), Base64.NO_WRAP)
        } finally {
            bytes.fill(0)
        }
    }

    private companion object {
        const val IV_LENGTH = 12
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DATA = "school_login_encrypted_v1"
        const val ENABLED = "school_login_enabled"
    }
}
