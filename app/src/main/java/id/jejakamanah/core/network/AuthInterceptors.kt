package id.jejakamanah.core.network

import id.jejakamanah.BuildConfig
import id.jejakamanah.core.security.TokenStore
import id.jejakamanah.core.session.AppEvents
import id.jejakamanah.data.remote.api.infrastructure.Serializer
import id.jejakamanah.data.remote.api.models.RefreshDto
import id.jejakamanah.data.remote.api.models.SessionResponse
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route

val APP_VERSION: String = BuildConfig.VERSION_NAME.removeSuffix("-debug")

/** Menambah Bearer token dan X-App-Version (NFR-MNT-03); 426 → layar wajib perbarui. */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokens: TokenStore,
    private val events: AppEvents,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val b = chain.request().newBuilder().header("X-App-Version", APP_VERSION)
        tokens.accessToken?.let { b.header("Authorization", "Bearer $it") }
        val res = chain.proceed(b.build())
        if (res.code == 426) events.upgradeRequired()
        return res
    }
}

/**
 * Saat 401: tukar refresh token sekali (dikunci agar tidak ada dua refresh bersamaan, yang akan
 * dianggap pemakaian ulang token oleh server), lalu ulangi request.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val tokens: TokenStore,
    private val events: AppEvents,
) : Authenticator {
    private val plain = OkHttpClient()

    // Satu kunci untuk semua refresh: refresh token berotasi dan server mencabut sesi bila token lama
    // dipakai dua kali (reuse detection), jadi dua refresh bersamaan akan mengeluarkan user.
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.url.encodedPath.contains("/auth/")) return null
        if (response.priorResponse != null) return null
        synchronized(lock) {
            val sent = response.request.header("Authorization")?.removePrefix("Bearer ")
            val current = tokens.accessToken
            if (current != null && current != sent) return retry(response, current)
            val fresh = refreshLocked() ?: run {
                // Refresh ditolak server (token dihapus) → sesi habis; gagal jaringan → biarkan.
                if (tokens.refreshTokenBlocking() == null) events.sessionExpired()
                return null
            }
            return retry(response, fresh)
        }
    }

    /** Saat aplikasi dibuka: pakai access token yang mungkin baru saja didapat proses lain, bila belum ada baru refresh. */
    fun refreshBlocking(): String? = synchronized(lock) { tokens.accessToken ?: refreshLocked() }

    private fun refreshLocked(): String? {
        val rt = tokens.refreshTokenBlocking() ?: return null
        val body = Serializer.kotlinxSerializationJson.encodeToString(RefreshDto.serializer(), RefreshDto(rt))
        val req = Request.Builder()
            .url(BuildConfig.API_BASE_URL + "api/v1/auth/refresh")
            .header("X-App-Version", APP_VERSION)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            plain.newCall(req).execute().use { res ->
                if (res.code == 426) events.upgradeRequired()
                if (!res.isSuccessful) {
                    if (res.code == 401) runBlocking { tokens.setRefreshToken(null) }
                    return null
                }
                val s = Serializer.kotlinxSerializationJson.decodeFromString(SessionResponse.serializer(), res.body.string()).data
                runBlocking { tokens.setRefreshToken(s.refreshToken) }
                tokens.accessToken = s.accessToken
                s.accessToken
            }
        } catch (e: java.io.IOException) {
            null
        }
    }

    private fun retry(response: Response, token: String) =
        response.request.newBuilder().header("Authorization", "Bearer $token").build()
}
