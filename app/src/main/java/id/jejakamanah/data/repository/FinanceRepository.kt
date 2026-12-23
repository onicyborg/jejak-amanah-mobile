package id.jejakamanah.data.repository

import id.jejakamanah.core.database.LocalPhotoDao
import id.jejakamanah.core.database.LocalPhotoEntity
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.core.sync.MediaUploader
import id.jejakamanah.data.remote.api.apis.AuthApi
import id.jejakamanah.data.remote.api.apis.BatchesApi
import id.jejakamanah.data.remote.api.apis.CashApi
import id.jejakamanah.data.remote.api.apis.CountingsApi
import id.jejakamanah.data.remote.api.apis.MediaApi
import id.jejakamanah.data.remote.api.apis.NotificationsApi
import id.jejakamanah.data.remote.api.apis.TripsApi
import id.jejakamanah.data.remote.api.apis.UsersApi
import id.jejakamanah.data.remote.api.models.ConfirmTripDto
import id.jejakamanah.data.remote.api.models.CreateCountingDto
import id.jejakamanah.data.remote.api.models.RequestTransferDto
import id.jejakamanah.data.remote.api.models.RespondTransferDto
import id.jejakamanah.data.remote.api.models.TotpCodeDto
import id.jejakamanah.data.remote.api.models.WitnessConfirmDto
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Langkah yang butuh sinyal (SRS §11): kas lapangan, penghitungan (kode keamanan di server, BR-11),
 * batch, konfirmasi perjalanan, notifikasi, dan pemasangan kode keamanan.
 */
@Singleton
class FinanceRepository @Inject constructor(
    private val cashApi: CashApi,
    private val countingsApi: CountingsApi,
    private val batchesApi: BatchesApi,
    private val notificationsApi: NotificationsApi,
    private val tripsApi: TripsApi,
    private val usersApi: UsersApi,
    private val authApi: AuthApi,
    private val mediaApi: MediaApi,
    private val photos: LocalPhotoDao,
    private val uploader: MediaUploader,
    private val tripRepository: TripRepository,
) {
    suspend fun cashMe() = apiCall { cashApi.cashMe() }.data
    suspend fun cycle(id: String) = apiCall { cashApi.cashCycle(id) }.data
    suspend fun gallery(cycleId: String) = apiCall { cashApi.cashGallery(cycleId) }.data
    suspend fun handoverPeople() = apiCall { usersApi.usersPeople(UsersApi.PurposeUsersPeople.TRIP) }.data

    /** FR-CASH-004: minta pindah kas ke rekan; penerima mengonfirmasi dengan foto. */
    suspend fun requestTransfer(cycleId: String, toUserId: String, note: String?) =
        apiCall { cashApi.cashRequestTransfer(cycleId, RequestTransferDto(UUID.fromString(toUserId), note?.ifBlank { null })) }.data

    suspend fun respondTransfer(eventId: String, accept: Boolean, photoMediaId: String?, fix: GeoFix?, note: String?) {
        photoMediaId?.let { uploader.upload(it) }
        apiCall {
            cashApi.cashRespondTransfer(
                eventId,
                RespondTransferDto(
                    decision = if (accept) RespondTransferDto.Decision.ACCEPT else RespondTransferDto.Decision.REJECT,
                    photoMediaId = photoMediaId?.let(UUID::fromString), lat = fix?.lat, lng = fix?.lng, note = note?.ifBlank { null },
                ),
            )
        }
    }

    /** FR-CNT-001..005: penghitungan dengan kode keamanan. `attemptId` dipakai sebagai Idempotency-Key. */
    suspend fun count(
        attemptId: String,
        cycleId: String,
        amount: Long,
        denominations: Map<String, Long>?,
        photoMediaId: String,
        witnessId: String?,
        note: String?,
        totp: String,
    ) = run {
        uploader.upload(photoMediaId)
        apiCall {
            countingsApi.countingsCreate(
                CreateCountingDto(
                    cashCycleId = UUID.fromString(cycleId), countedAmount = amount, photoMediaId = UUID.fromString(photoMediaId),
                    totpCode = totp, denominations = denominations?.takeIf { it.isNotEmpty() },
                    witnessId = witnessId?.let(UUID::fromString), note = note?.ifBlank { null },
                ),
                idempotencyKey = attemptId,
            )
        }.data.also {
            // Perjalanan di HP ikut jadi "Sudah dihitung", supaya BR-05 tanpa sinyal tidak salah minta foto sebelum.
            runCatching { tripRepository.refresh() }
        }
    }

    suspend fun counting(id: String) = apiCall { countingsApi.countingsGet(id) }.data
    suspend fun witnessConfirm(id: String, totp: String) = apiCall { countingsApi.countingsWitnessConfirm(id, WitnessConfirmDto(totp)) }.data

    suspend fun myBatches() = apiCall { batchesApi.batchesMine() }.data
    suspend fun batch(id: String) = apiCall { batchesApi.batchesGet(id) }.data

    suspend fun notifications(cursor: String? = null) = apiCall { notificationsApi.notificationsList(cursor = cursor, limit = 30) }
    suspend fun unreadCount() = apiCall { notificationsApi.notificationsList(limit = 1, unreadOnly = true) }.unread
    suspend fun markRead(id: String) { apiCall { notificationsApi.notificationsRead(id) } }
    suspend fun markAllRead() { apiCall { notificationsApi.notificationsReadAll() } }

    /** FR-TRIP-010: anggota mengonfirmasi atau menyanggah ringkasan perjalanan. */
    suspend fun confirmTrip(tripId: String, agree: Boolean, note: String?) =
        apiCall { tripsApi.tripsConfirm(tripId, ConfirmTripDto(if (agree) ConfirmTripDto.Decision.CONFIRM else ConfirmTripDto.Decision.DISPUTE, note?.ifBlank { null })) }.data

    /** FR-CASH-003: penyimpan kas menyatakan dana perjalanan sudah diterima. */
    suspend fun keeperConfirm(tripId: String) = apiCall { tripsApi.tripsKeeperConfirm(tripId) }.data
    suspend fun trip(id: String) = apiCall { tripsApi.tripsGet(id) }.data
    suspend fun awaitingTrips() = apiCall { tripsApi.tripsList(limit = 30, status = TripsApi.StatusTripsList.AWAITING_CONFIRM) }.data

    suspend fun totpSetup() = apiCall { authApi.authTotpSetup() }.data
    suspend fun totpActivate(code: String) = apiCall { authApi.authTotpActivate(TotpCodeDto(code)) }.data.backupCodes

    suspend fun savePhoto(p: LocalPhotoEntity) = photos.insert(p)

    suspend fun photoUrl(mediaId: String, thumb: Boolean = true): String? = photos.get(mediaId)?.filePath?.let { "file://$it" }
        ?: runCatching {
            apiCall { mediaApi.mediaUrl(mediaId, if (thumb) MediaApi.VariantMediaUrl.thumb else MediaApi.VariantMediaUrl.full) }.data.url
        }.getOrNull()
}
