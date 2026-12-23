package id.jejakamanah.core.sync

import id.jejakamanah.core.database.LocalPhotoDao
import id.jejakamanah.core.network.ApiException
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.data.remote.api.apis.MediaApi
import id.jejakamanah.data.remote.api.models.UploadUrlDto
import id.jejakamanah.data.remote.api.models.UploadUrlResultDto
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

/** Unggah foto dari HP: upload-url → PUT ke penyimpanan → complete (cek ukuran + SHA-256). Aman diulang. */
@Singleton
class MediaUploader @Inject constructor(
    private val photos: LocalPhotoDao,
    private val mediaApi: MediaApi,
    @param:Named("upload") private val upload: OkHttpClient,
) {
    suspend fun upload(mediaId: String) {
        val p = photos.get(mediaId) ?: return // foto dari server, sudah READY
        if (p.uploaded) return
        val file = File(p.filePath)
        val res = apiCall {
            mediaApi.mediaUploadUrl(
                UploadUrlDto(
                    id = UUID.fromString(p.mediaId),
                    purpose = UploadUrlDto.Purpose.valueOf(p.purpose),
                    mime = UploadUrlDto.Mime.imageSlashJpeg,
                    sizeBytes = p.sizeBytes.toInt(),
                    sha256 = p.sha256,
                    // BR-24: hanya tangkapan layar mutasi yang boleh dari galeri.
                    source = if (p.kind == GALLERY_KIND && p.purpose == "BANK_MUTATION") UploadUrlDto.Source.GALLERY else UploadUrlDto.Source.CAMERA,
                    capturedAt = Instant.ofEpochMilli(p.capturedAtMs).toString(),
                    lat = p.lat,
                    lng = p.lng,
                    accuracyM = p.accuracyM,
                    isMockLocation = p.isMock,
                ),
            )
        }.data
        if (res.status != UploadUrlResultDto.Status.READY) {
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url(res.uploadUrl).apply { res.headers.forEach { (k, v) -> header(k, v) } }
                    .put(file.asRequestBody("image/jpeg".toMediaType())).build()
                upload.newCall(req).execute().use {
                    if (!it.isSuccessful) throw ApiException(if (it.code >= 500) it.code else 503, "UPLOAD_FAILED", "Unggah foto gagal. Akan dicoba lagi.")
                }
            }
            apiCall { mediaApi.mediaComplete(p.mediaId) }
        }
        photos.markUploaded(p.mediaId)
    }

}

/** Penanda `LocalPhotoEntity.kind` untuk gambar yang dipilih dari galeri. */
const val GALLERY_KIND = "GALLERY"
