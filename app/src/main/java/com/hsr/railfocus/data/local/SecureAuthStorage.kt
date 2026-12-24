package com.hsr.railfocus.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.util.appJson
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(name = "railfocus_auth_secure")

@Serializable
data class StoredAuthSession(
    val accessToken: String,
    val accessExpiresAtMs: Long,
    val refreshToken: String,
    val refreshExpiresAtMs: Long,
    val user: AccountUser,
)

/**
 * 鉴权会话存储抽象（便于单元测试与安全持久化实现解耦）。
 */
interface AuthSessionStore {
    suspend fun loadSession(): StoredAuthSession?
    suspend fun saveSession(session: StoredAuthSession)
    suspend fun clearSession()
    suspend fun getOrCreateDeviceId(): String
}

/**
 * 基于 Android Keystore (AES-256-GCM) 的加密会话存储。
 * 存放在独立的 DataStore 文件中，绝不会被导出到用户本地数据备份中。
 */
@Singleton
class SecureAuthStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AuthSessionStore {

    private object Keys {
        val ENCRYPTED_SESSION = stringPreferencesKey("encrypted_session_v1")
        val DEVICE_ID = stringPreferencesKey("device_id_v1")
    }

    override suspend fun loadSession(): StoredAuthSession? {
        val prefs = context.authDataStore.data.first()
        val encoded = prefs[Keys.ENCRYPTED_SESSION] ?: return null
        return runCatching {
            val plaintext = decrypt(encoded)
            appJson.decodeFromString<StoredAuthSession>(plaintext)
        }.onFailure {
            // 密钥轮换或损坏时安全清空，回退为未登录而非崩溃
            clearSession()
        }.getOrNull()
    }

    override suspend fun saveSession(session: StoredAuthSession) {
        val json = appJson.encodeToString(StoredAuthSession.serializer(), session)
        val encrypted = encrypt(json)
        context.authDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_SESSION] = encrypted
        }
    }

    override suspend fun clearSession() {
        context.authDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_SESSION)
        }
    }

    override suspend fun getOrCreateDeviceId(): String {
        val prefs = context.authDataStore.data.first()
        prefs[Keys.DEVICE_ID]?.takeIf { it.isNotBlank() }?.let { return it }
        val generated = UUID.randomUUID().toString()
        context.authDataStore.edit { mutable ->
            if (mutable[Keys.DEVICE_ID].isNullOrBlank()) {
                mutable[Keys.DEVICE_ID] = generated
            }
        }
        return context.authDataStore.data.first()[Keys.DEVICE_ID] ?: generated
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val bodyB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$bodyB64"
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(':', limit = 2)
        require(parts.size == 2) { "Malformed encrypted payload" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "railfocus_auth_session_aes256"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
