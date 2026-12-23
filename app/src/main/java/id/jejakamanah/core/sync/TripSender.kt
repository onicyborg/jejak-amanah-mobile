package id.jejakamanah.core.sync

import id.jejakamanah.core.database.PickupDao
import id.jejakamanah.core.database.TripDao
import id.jejakamanah.core.network.ApiException
import id.jejakamanah.core.network.TripRawApi
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.data.remote.api.apis.TripsApi
import id.jejakamanah.data.remote.api.models.AddPickupDto
import id.jejakamanah.data.remote.api.models.CancelTripDto
import id.jejakamanah.data.remote.api.models.FinishTripDto
import id.jejakamanah.data.remote.api.models.RemovePickupDto
import id.jejakamanah.data.remote.api.models.StartTripDto
import id.jejakamanah.data.remote.api.models.TripDetailDto
import id.jejakamanah.data.repository.TripOp
import id.jejakamanah.data.repository.TripOpType
import id.jejakamanah.data.repository.TripRepository
import id.jejakamanah.data.repository.members
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * Mengirim satu operasi perjalanan. Foto yang dirujuk diunggah dulu lewat [upload].
 * Semua endpoint aman dikirim ulang (id dari HP), jadi percobaan ulang tidak menggandakan data.
 */
class TripSender @Inject constructor(
    private val trips: TripDao,
    private val pickups: PickupDao,
    private val api: TripsApi,
    private val raw: TripRawApi,
    private val repo: TripRepository,
) {
    suspend fun send(type: String, op: TripOp, upload: suspend (String) -> Unit): TripDetailDto? {
        val t = trips.get(op.tripId) ?: return null
        return when (type) {
            TripOpType.START -> {
                t.beforePhotoMediaId?.let { upload(it) }
                apiCall {
                    api.tripsStart(
                        StartTripDto(
                            id = UUID.fromString(t.id),
                            memberIds = t.members().map { UUID.fromString(it.id) },
                            cashKeeperId = UUID.fromString(t.cashKeeperId),
                            startedAt = Instant.ofEpochMilli(t.startedAtMs).toString(),
                            lat = t.startLat, lng = t.startLng,
                            teamId = t.teamId?.let(UUID::fromString),
                            beforePhotoMediaId = t.beforePhotoMediaId?.let(UUID::fromString),
                            createdOffline = t.createdOffline,
                        ),
                        idempotencyKey = t.id,
                    )
                }.data
            }
            TripOpType.PICKUP -> {
                val p = pickups.get(op.pickupId!!) ?: return null
                p.photoMediaId?.let { upload(it) }
                try {
                    apiCall {
                        api.tripsAddPickup(
                            t.id,
                            AddPickupDto(
                                id = UUID.fromString(p.id), boxId = UUID.fromString(p.boxId),
                                pickedAt = Instant.ofEpochMilli(p.pickedAtMs).toString(),
                                condition = AddPickupDto.Condition.valueOf(p.condition),
                                lat = p.lat, lng = p.lng, accuracyM = p.accuracyM?.toFloat(), isMockLocation = p.isMock,
                                photoMediaId = p.photoMediaId?.let(UUID::fromString), note = p.note,
                            ),
                        )
                    }
                } catch (e: ApiException) {
                    // Pengambilan yang sudah dihapus di HP sebelum terkirim: tidak perlu dikirim.
                    if (p.deleted && e.code == "TRIP_NOT_EDITABLE") return null
                    throw e
                }
                null
            }
            TripOpType.PICKUP_REMOVE -> apiCall { raw.removePickup(t.id, op.pickupId!!, RemovePickupDto(op.reason ?: "-")) }.data
            TripOpType.FINISH -> {
                upload(t.afterPhotoMediaId!!)
                apiCall {
                    api.tripsFinish(
                        t.id,
                        FinishTripDto(
                            afterPhotoMediaId = UUID.fromString(t.afterPhotoMediaId),
                            endedAt = Instant.ofEpochMilli(t.endedAtMs ?: System.currentTimeMillis()).toString(),
                            lat = t.endLat, lng = t.endLng,
                        ),
                    )
                }.data
            }
            TripOpType.CANCEL -> apiCall { api.tripsCancel(t.id, CancelTripDto(reason = op.reason)) }.data
            else -> null
        }.let { (it as? TripDetailDto) ?: runCatching { apiCall { api.tripsGet(t.id) }.data }.getOrNull() }
    }

    suspend fun saved(detail: TripDetailDto?) {
        detail?.let { repo.saveDetail(it) }
    }
}
