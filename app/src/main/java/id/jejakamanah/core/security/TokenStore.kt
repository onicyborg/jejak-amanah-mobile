package id.jejakamanah.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.util.uuid7
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val Context.secureStore by preferencesDataStore("secure")

/**
 * Token disimpan terenkripsi AES-GCM dengan kunci di Android Keystore (NFR-SEC-08).
 * Access token hanya di memori; refresh token di DataStore terenkripsi.
 */
@Singleton
class TokenStore @Inject constructor(@ApplicationContext private val context: Context) {
    @Volatile var accessToken: String? = null

    private val refreshKey = stringPreferencesKey("rt")
    private val deviceKey = stringPreferencesKey("device_uid")
    private val cursorKey = stringPreferencesKey("pull_cursor")
    private val meKey = stringPreferencesKey("me")
    private val lastUserKey = stringPreferencesKey("last_user")

    /** User terakhir di HP ini; data lokal milik user lain dihapus saat ganti akun. */
    suspend fun lastUserId(): String? = context.secureStore.data.first()[lastUserKey]
    suspend fun setLastUserId(id: String) { context.secureStore.edit { it[lastUserKey] = id } }

    suspend fun refreshToken(): String? = context.secureStore.data.first()[refreshKey]?.let(::decrypt)

    suspend fun setRefreshToken(token: String?) {
        context.secureStore.edit { if (token == null) it.remove(refreshKey) else it[refreshKey] = encrypt(token) }
    }

    /** Id perangkat tetap per instalasi; dipakai server untuk user_devices dan mode peran. */
    suspend fun deviceUid(): String {
        context.secureStore.data.first()[deviceKey]?.let { return it }
        val id = uuid7()
        context.secureStore.edit { it[deviceKey] = id }
        return id
    }

    suspend fun pullCursor(): String? = context.secureStore.data.first()[cursorKey]
    suspend fun setPullCursor(c: String?) {
        context.secureStore.edit { if (c == null) it.remove(cursorKey) else it[cursorKey] = c }
    }

    /** Data /auth/me terakhir (terenkripsi) agar aplikasi tetap bisa dibuka tanpa sinyal. */
    suspend fun cachedMe(): String? = context.secureStore.data.first()[meKey]?.let(::decrypt)
    suspend fun setCachedMe(json: String?) {
        context.secureStore.edit { if (json == null) it.remove(meKey) else it[meKey] = encrypt(json) }
    }

    suspend fun clearSession() {
        accessToken = null
        context.secureStore.edit {
            it.remove(refreshKey)
            it.remove(meKey)
        }
    }

    fun refreshTokenBlocking(): String? = runBlocking { refreshToken() }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(enc: String): String? = runCatching {
        val raw = Base64.decode(enc, Base64.NO_WRAP)
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        String(c.doFinal(raw, 12, raw.size - 12))
    }.getOrNull()

    private companion object {
        const val ALIAS = "jejak_amanah_tokens"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
