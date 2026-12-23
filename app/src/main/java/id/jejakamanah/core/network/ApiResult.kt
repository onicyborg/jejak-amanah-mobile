package id.jejakamanah.core.network

import id.jejakamanah.data.remote.api.infrastructure.Serializer
import java.io.IOException
import kotlinx.serialization.Serializable
import retrofit2.Response

/** Error dari backend dengan kode SRS §15; `message` sudah berbahasa Indonesia dan siap ditampilkan. */
class ApiException(val status: Int, val code: String, override val message: String) : Exception(message)

@Serializable
private data class ErrorEnvelope(val error: ErrorBody)

@Serializable
private data class ErrorBody(val code: String, val message: String)

private const val GENERIC = "Terjadi kesalahan di server. Coba lagi beberapa saat lagi."
const val OFFLINE_MESSAGE = "Tidak bisa terhubung ke server. Periksa sinyal lalu coba lagi."

/** Jalankan panggilan Retrofit dan ubah semua kegagalan menjadi [ApiException]. */
suspend fun <T : Any> apiCall(block: suspend () -> Response<T>): T {
    val res = try {
        block()
    } catch (e: IOException) {
        throw ApiException(0, "NETWORK_ERROR", OFFLINE_MESSAGE)
    }
    if (res.isSuccessful) {
        // 204 tanpa isi = berhasil (endpoint bertipe Response<Unit>).
        @Suppress("UNCHECKED_CAST")
        if (res.code() == 204) return Unit as T
        return res.body() ?: throw ApiException(res.code(), "INTERNAL_ERROR", GENERIC)
    }
    val parsed = runCatching {
        Serializer.kotlinxSerializationJson.decodeFromString<ErrorEnvelope>(res.errorBody()!!.string()).error
    }.getOrNull()
    throw ApiException(res.code(), parsed?.code ?: "INTERNAL_ERROR", parsed?.message ?: GENERIC)
}
