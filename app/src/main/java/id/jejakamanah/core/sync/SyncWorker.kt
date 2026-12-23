package id.jejakamanah.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import id.jejakamanah.core.database.BoxDao
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.database.LocalPhotoDao
import id.jejakamanah.core.database.SyncOutboxDao
import id.jejakamanah.core.database.SyncOutboxEntity
import id.jejakamanah.core.database.SyncState
import id.jejakamanah.core.network.ApiException
import id.jejakamanah.core.network.BoxRawApi
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.core.security.TokenStore
import id.jejakamanah.data.remote.api.apis.BoxesApi
import id.jejakamanah.data.remote.api.apis.MediaApi
import id.jejakamanah.data.remote.api.models.AddPhotoDto
import id.jejakamanah.data.remote.api.models.BoxDto
import id.jejakamanah.data.remote.api.models.BoxPhotoInput
import id.jejakamanah.data.remote.api.models.CreateBoxDto
import id.jejakamanah.data.remote.api.models.MoveBoxDto
import id.jejakamanah.data.remote.api.models.PlaceBoxDto
import id.jejakamanah.data.remote.api.models.WithdrawBoxDto
import id.jejakamanah.data.remote.api.models.UploadUrlDto
import id.jejakamanah.data.remote.api.models.UploadUrlResultDto
import id.jejakamanah.data.repository.BoxOp
import id.jejakamanah.data.repository.BoxPhotoOp
import id.jejakamanah.data.repository.BoxPlaceOp
import id.jejakamanah.data.repository.BoxWithdrawOp
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.BoxUpdateOp
import id.jejakamanah.data.repository.OpType
import id.jejakamanah.data.repository.TripOp
import id.jejakamanah.data.repository.TripOpType
import id.jejakamanah.data.repository.json
import id.jejakamanah.data.repository.photos
import id.jejakamanah.data.repository.toEntity
import java.io.File
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Named
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

/**
 * Mengirim antrean offline saat ada sinyal lalu menarik perubahan (SRS §11).
 * Urutan: per operasi, foto yang dirujuk diunggah dulu (upload-url → PUT → complete), baru datanya.
 * Kirim ulang aman: kotak memakai id UUIDv7 dari HP, media memakai id + SHA-256 yang sama.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val outbox: SyncOutboxDao,
    private val boxes: BoxDao,
    private val photos: LocalPhotoDao,
    private val boxesApi: BoxesApi,
    private val mediaApi: MediaApi,
    private val repo: BoxRepository,
    private val rawApi: BoxRawApi,
    private val tokens: TokenStore,
    @param:Named("upload") private val upload: OkHttpClient,
    private val tripSender: TripSender,
    private val uploader: MediaUploader,
) : CoroutineWorker(context, params) {

    private class Retry : Exception()

    override suspend fun doWork(): Result {
        if (tokens.refreshToken() == null) return Result.success()
        outbox.resetStuck()
        val blocked = mutableSetOf<String>() // kotak/perjalanan yang operasinya gagal: operasi berikutnya ditahan
        try {
            for (op in outbox.pending()) {
                val key = keyOf(op)
                if (key in blocked) continue
                if (op.state == SyncState.FAILED && op.lastError != null && !runAttemptRetriesFailed()) {
                    blocked += key
                    continue
                }
                outbox.mark(op.opId, SyncState.SYNCING)
                try {
                    if (op.type in TripOpType.all) {
                        val op2 = json.decodeFromString(TripOp.serializer(), op.payloadJson)
                        val detail = tripSender.send(op.type, op2) { uploadMedia(it) }
                        outbox.mark(op.opId, SyncState.SYNCED, inc = 1)
                        if (outbox.pending().none { keyOf(it) == key }) tripSender.saved(detail)
                        continue
                    }
                    val dto = send(op)
                    outbox.mark(op.opId, SyncState.SYNCED, inc = 1)
                    if (outbox.pending().none { keyOf(it) == key }) boxes.upsert(dto.toEntity())
                } catch (e: ApiException) {
                    if (e.status == 0 || e.status >= 500 || e.status == 429 || e.status == 401) {
                        outbox.mark(op.opId, SyncState.PENDING, e.message, inc = 1)
                        throw Retry()
                    }
                    outbox.mark(op.opId, SyncState.FAILED, "${e.code}|${e.message}", inc = 1)
                    blocked += key
                }
            }
            outbox.purgeSynced()
            repo.pull()
        } catch (_: Retry) {
            return Result.retry()
        } catch (e: ApiException) {
            return if (e.status == 0 || e.status >= 500) Result.retry() else Result.success()
        }
        return Result.success()
    }

    /** Operasi FAILED hanya dicoba lagi bila user menekan "Coba kirim sekarang" (input manual). */
    private fun runAttemptRetriesFailed() = inputData.getBoolean(KEY_INCLUDE_FAILED, false)

    private fun keyOf(op: SyncOutboxEntity): String = when (op.type) {
        in TripOpType.all -> "trip:" + json.decodeFromString(TripOp.serializer(), op.payloadJson).tripId
        else -> OpType.boxIdOf(op.type, op.payloadJson) ?: op.opId
    }

    private suspend fun send(op: SyncOutboxEntity): BoxDto = when (op.type) {
        OpType.BOX_CREATE -> {
            val box = boxes.get(json.decodeFromString(BoxOp.serializer(), op.payloadJson).boxId)!!
            val refs = box.photos()
            refs.forEach { uploadMedia(it.mediaId) }
            apiCall { boxesApi.boxesCreate(box.toCreateDto(refs.map { BoxPhotoInput(BoxPhotoInput.Kind.valueOf(it.kind), UUID.fromString(it.mediaId)) })) }.data
        }
        OpType.BOX_UPDATE -> {
            val u = json.decodeFromString(BoxUpdateOp.serializer(), op.payloadJson)
            apiCall { rawApi.patch(u.boxId, u.fields.toPatchJson()) }.data
        }
        OpType.BOX_PHOTO -> {
            val p = json.decodeFromString(BoxPhotoOp.serializer(), op.payloadJson)
            uploadMedia(p.mediaId)
            apiCall { boxesApi.boxesAddPhoto(p.boxId, AddPhotoDto(AddPhotoDto.Kind.valueOf(p.kind), UUID.fromString(p.mediaId))) }.data
        }
        OpType.BOX_PLACE, OpType.BOX_MOVE -> {
            val p = json.decodeFromString(BoxPlaceOp.serializer(), op.payloadJson)
            p.photos.forEach { uploadMedia(it.mediaId) }
            val photos = p.photos.map { BoxPhotoInput(BoxPhotoInput.Kind.valueOf(it.kind), UUID.fromString(it.mediaId)) }
            if (op.type == OpType.BOX_PLACE) {
                apiCall {
                    boxesApi.boxesPlace(
                        p.boxId,
                        PlaceBoxDto(
                            placeName = p.placeName, areaId = UUID.fromString(p.areaId), lat = p.lat, lng = p.lng,
                            placementId = UUID.fromString(p.placementId), photos = photos, gpsAccuracyM = p.accuracyM,
                            address = p.address, addressSource = PlaceBoxDto.AddressSource.valueOf(p.addressSource),
                            googlePlaceId = p.googlePlaceId, landmark = p.landmark,
                            contactName = p.contactName, contactPhone = p.contactPhone, duplicateOverrideReason = p.duplicateReason,
                        ),
                    )
                }.data
            } else {
                apiCall {
                    boxesApi.boxesMove(
                        p.boxId,
                        MoveBoxDto(
                            placeName = p.placeName, areaId = UUID.fromString(p.areaId), lat = p.lat, lng = p.lng,
                            placementId = UUID.fromString(p.placementId), photos = photos, reason = p.reason ?: "-",
                            gpsAccuracyM = p.accuracyM, address = p.address,
                            addressSource = MoveBoxDto.AddressSource.valueOf(p.addressSource), googlePlaceId = p.googlePlaceId,
                            landmark = p.landmark, contactName = p.contactName, contactPhone = p.contactPhone,
                            duplicateOverrideReason = p.duplicateReason,
                        ),
                    )
                }.data
            }
        }
        // Isi kotak sudah dicatat sebagai pengambilan di perjalanan (dikirim lebih dulu, urutan antrean).
        OpType.BOX_WITHDRAW -> {
            val w = json.decodeFromString(BoxWithdrawOp.serializer(), op.payloadJson)
            apiCall { boxesApi.boxesWithdraw(w.boxId, WithdrawBoxDto(reason = w.reason)) }.data
        }
        else -> error("Jenis operasi tidak dikenal: ${op.type}")
    }

    private suspend fun uploadMedia(mediaId: String) = uploader.upload(mediaId)

    private fun BoxEntity.toCreateDto(photoInputs: List<BoxPhotoInput>) = CreateBoxDto(
        placeName = placeName,
        areaId = areaId?.let(UUID::fromString),
        lat = lat,
        lng = lng,
        id = UUID.fromString(id),
        photos = photoInputs,
        gpsAccuracyM = gpsAccuracyM,
        address = address,
        addressSource = CreateBoxDto.AddressSource.valueOf(addressSource),
        landmark = landmark,
        contactName = contactName,
        contactPhone = contactPhone,
        targetIntervalDays = targetIntervalDays,
        notes = notes,
        duplicateOverrideReason = duplicateOverrideReason,
        code = code,
        clientCreatedAt = Instant.ofEpochMilli(createdAtMs).toString(),
    )

    /** Hanya field yang berubah; alamat yang diketik ulang tercatat MANUAL (FR-BOX-006). */
    private fun Map<String, String?>.toPatchJson() = buildJsonObject {
        forEach { (k, v) ->
            when {
                v == null -> put(k, JsonNull)
                k == "targetIntervalDays" -> put(k, v.toInt())
                else -> put(k, v)
            }
        }
        if (containsKey("address")) put("addressSource", "MANUAL")
    }

    companion object {
        private const val NAME = "sync"
        private const val KEY_INCLUDE_FAILED = "include_failed"

        fun enqueue(context: Context, includeFailed: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setInputData(androidx.work.workDataOf(KEY_INCLUDE_FAILED to includeFailed))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun workInfo(context: Context) = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(NAME)
    }
}
