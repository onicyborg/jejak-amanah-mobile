package id.jejakamanah.data.repository

import android.os.Build
import id.jejakamanah.core.database.AppDatabase
import id.jejakamanah.core.network.APP_VERSION
import id.jejakamanah.core.network.ApiException
import id.jejakamanah.core.network.TokenAuthenticator
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.core.security.TokenStore
import id.jejakamanah.core.session.AppEvents
import id.jejakamanah.data.remote.api.apis.AuthApi
import id.jejakamanah.data.remote.api.models.ChangePasswordDto
import id.jejakamanah.data.remote.api.models.DeviceDto
import id.jejakamanah.data.remote.api.models.LoginDto
import id.jejakamanah.data.remote.api.models.LoginTotpDto
import id.jejakamanah.data.remote.api.models.MeDto
import id.jejakamanah.data.remote.api.models.SessionDto
import id.jejakamanah.data.remote.api.models.SetModeDto
import id.jejakamanah.domain.model.Me
import id.jejakamanah.domain.model.Role
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class SignedIn(val me: Me) : SessionState
}

sealed interface LoginResult {
    data object Done : LoginResult
    data class NeedTotp(val challengeId: String) : LoginResult
}


@Singleton
class SessionRepository @Inject constructor(
    private val api: AuthApi,
    private val tokens: TokenStore,
    private val authenticator: TokenAuthenticator,
    private val events: AppEvents,
    private val db: AppDatabase,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Saat aplikasi dibuka: pakai data tersimpan dulu (bisa tanpa sinyal), lalu segarkan dari server. */
    suspend fun restore() {
        val cached = tokens.cachedMe()?.let { runCatching { json.decodeFromString<Me>(it) }.getOrNull() }
        if (tokens.refreshToken() == null) {
            _state.value = SessionState.SignedOut
            return
        }
        cached?.let { _state.value = SessionState.SignedIn(it) }
        val access = withContext(Dispatchers.IO) { authenticator.refreshBlocking() }
        when {
            access != null -> runCatching { reloadMe() }
            tokens.refreshToken() == null -> signOutLocal(clearData = false)
            cached == null -> _state.value = SessionState.SignedOut
        }
    }

    suspend fun login(identifier: String, password: String): LoginResult {
        val device = DeviceDto(
            deviceUid = tokens.deviceUid(),
            platform = DeviceDto.Platform.ANDROID,
            model = "${Build.MANUFACTURER} ${Build.MODEL}".take(100),
            appVersion = APP_VERSION,
        )
        val res = apiCall { api.authLogin(LoginDto(identifier.trim(), password, device)) }.data
        if (res.totpRequired) return LoginResult.NeedTotp(res.challengeId!!)
        openSession(res.session!!)
        return LoginResult.Done
    }

    suspend fun loginTotp(challengeId: String, code: String) {
        openSession(apiCall { api.authLoginTotp(LoginTotpDto(challengeId, code.trim())) }.data)
    }

    private suspend fun openSession(s: SessionDto) {
        tokens.accessToken = s.accessToken
        tokens.setRefreshToken(s.refreshToken)
        events.resetSessionExpired()
        val me = reloadMe()
        val last = tokens.lastUserId()
        if (last != null && last != me.id) {
            // Akun lain masuk di HP ini: data lokal user sebelumnya tidak boleh terlihat atau terkirim atas nama user baru.
            withContext(Dispatchers.IO) { db.clearAllTables() }
            tokens.setPullCursor(null)
        }
        tokens.setLastUserId(me.id)
    }

    suspend fun reloadMe(): Me {
        val me = apiCall { api.authMe() }.data.toDomain()
        tokens.setCachedMe(json.encodeToString(Me.serializer(), me))
        _state.value = SessionState.SignedIn(me)
        return me
    }

    suspend fun changePassword(current: String, new: String) {
        apiCall { api.authChangePassword(ChangePasswordDto(current, new)) }
        reloadMe()
    }

    /** FR-AUTH-018: ganti mode peran SA di HP ini. */
    suspend fun setMode(mode: Role) {
        val m = if (mode == Role.TREASURER) SetModeDto.Mode.TREASURER else SetModeDto.Mode.FIELD_TEAM
        apiCall { api.authSetMode(SetModeDto(m)) }
        reloadMe()
    }

    suspend fun logout() {
        runCatching { apiCall { api.authLogout() } }
        signOutLocal()
    }

    /**
     * Keluar di HP ini. [clearData] = hapus juga data lokal (keluar biasa, setelah user diingatkan soal antrean).
     * Saat sesi habis, data lokal dibiarkan agar antrean tidak hilang; terkirim setelah user yang sama masuk lagi.
     */
    suspend fun signOutLocal(clearData: Boolean = true) {
        tokens.clearSession()
        if (clearData) {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            tokens.setPullCursor(null)
        }
        _state.value = SessionState.SignedOut
    }

    private fun MeDto.toDomain() = Me(
        id = id,
        fullName = fullName,
        nickname = nickname,
        phone = phone,
        role = Role.valueOf(role.value),
        activeMode = activeMode?.let { Role.valueOf(it.value) },
        mustChangePassword = mustChangePassword,
        modeRequired = modeRequired,
        totpEnabled = totpEnabled,
        permissions = permissions.map { it.value },
    )
}

/** Pesan siap tampil dari error apa pun. */
fun Throwable.userMessage(): String = (this as? ApiException)?.message ?: "Terjadi kesalahan. Coba lagi."

