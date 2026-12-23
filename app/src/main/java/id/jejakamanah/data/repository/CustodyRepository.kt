package id.jejakamanah.data.repository

import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.core.sync.MediaUploader
import id.jejakamanah.data.remote.api.apis.DashboardApi
import id.jejakamanah.data.remote.api.apis.SerahTerimaApi
import id.jejakamanah.data.remote.api.apis.SetoranBankApi
import id.jejakamanah.data.remote.api.apis.UsersApi
import id.jejakamanah.data.remote.api.models.CancelHandoverDto
import id.jejakamanah.data.remote.api.models.CreateBankDepositDto
import id.jejakamanah.data.remote.api.models.CreateHandoverDto
import id.jejakamanah.data.remote.api.models.ReceivedItemInput
import id.jejakamanah.data.remote.api.models.RespondHandoverDto
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serah terima (FR-HO-*) dan setoran bank (FR-BANK-*). Semua butuh sinyal karena kode keamanan diperiksa
 * di server (BR-11). `attemptId` dipakai sebagai Idempotency-Key supaya kirim ulang tidak membuat data ganda.
 */
@Singleton
class CustodyRepository @Inject constructor(
    private val handovers: SerahTerimaApi,
    private val bank: SetoranBankApi,
    private val dashboard: DashboardApi,
    private val users: UsersApi,
    private val uploader: MediaUploader,
) {
    suspend fun me() = apiCall { dashboard.dashboardMe() }.data
    suspend fun receivers() = apiCall { users.usersPeople(UsersApi.PurposeUsersPeople.HANDOVER) }.data

    suspend fun handover(id: String) = apiCall { handovers.handoversGet(id) }.data
    suspend fun incoming() = apiCall { handovers.handoversIncoming() }.data
    suspend fun receiptUrl(id: String) = apiCall { handovers.handoversReceipt(id) }.data

    suspend fun give(attemptId: String, batchIds: List<String>, receiverId: String, photoId: String, fix: GeoFix?, totp: String) = run {
        uploader.upload(photoId)
        apiCall {
            handovers.handoversCreate(
                CreateHandoverDto(
                    batchIds = batchIds.map(UUID::fromString), receiverId = UUID.fromString(receiverId), photoMediaId = UUID.fromString(photoId),
                    totpCode = totp, lat = fix?.lat, lng = fix?.lng, accuracyM = fix?.accuracyM?.toFloat(), isMock = fix?.isMock,
                ),
                idempotencyKey = attemptId,
            )
        }.data
    }

    suspend fun respond(
        attemptId: String,
        id: String,
        decision: RespondHandoverDto.Decision,
        received: Map<String, Long>?,
        reason: String?,
        photoId: String?,
        fix: GeoFix?,
        totp: String,
    ) = run {
        photoId?.let { uploader.upload(it) }
        apiCall {
            handovers.handoversRespond(
                id,
                RespondHandoverDto(
                    decision = decision, totpCode = totp, lat = fix?.lat, lng = fix?.lng, accuracyM = fix?.accuracyM?.toFloat(), isMock = fix?.isMock,
                    items = received?.map { (b, a) -> ReceivedItemInput(UUID.fromString(b), a) }, reason = reason?.ifBlank { null },
                    photoMediaId = photoId?.let(UUID::fromString),
                ),
                idempotencyKey = attemptId,
            )
        }.data
    }

    suspend fun cancel(id: String, reason: String?) = apiCall { handovers.handoversCancel(id, CancelHandoverDto(reason?.ifBlank { null })) }.data

    suspend fun bankAccounts() = apiCall { bank.bankAccountsList("false") }.data
    suspend fun deposit(id: String) = apiCall { bank.bankDepositsGet(id) }.data

    suspend fun createDeposit(
        attemptId: String,
        batchIds: List<String>,
        accountId: String,
        depositedAt: String,
        amount: Long,
        slipId: String,
        mutationId: String,
        differenceReason: String?,
        note: String?,
        totp: String,
    ) = run {
        uploader.upload(slipId)
        uploader.upload(mutationId)
        apiCall {
            bank.bankDepositsCreate(
                CreateBankDepositDto(
                    batchIds = batchIds.map(UUID::fromString), bankAccountId = UUID.fromString(accountId), depositedAt = depositedAt, amount = amount,
                    slipMediaId = UUID.fromString(slipId), mutationMediaId = UUID.fromString(mutationId), totpCode = totp,
                    differenceReason = differenceReason?.ifBlank { null }, note = note?.ifBlank { null },
                ),
                idempotencyKey = attemptId,
            )
        }.data
    }
}
