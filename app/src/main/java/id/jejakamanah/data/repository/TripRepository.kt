package id.jejakamanah.data.repository

import id.jejakamanah.core.database.LocalPhotoDao
import id.jejakamanah.core.database.LocalPhotoEntity
import id.jejakamanah.core.database.PeopleDao
import id.jejakamanah.core.database.PersonEntity
import id.jejakamanah.core.database.PickupDao
import id.jejakamanah.core.database.PickupEntity
import id.jejakamanah.core.database.SyncOutboxDao
import id.jejakamanah.core.database.SyncOutboxEntity
import id.jejakamanah.core.database.TeamEntity
import id.jejakamanah.core.database.TripDao
import id.jejakamanah.core.database.TripEntity
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.network.Connectivity
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.remote.api.apis.TeamsApi
import id.jejakamanah.data.remote.api.apis.TripsApi
import id.jejakamanah.data.remote.api.apis.UsersApi
import id.jejakamanah.data.remote.api.models.TripDetailDto
import id.jejakamanah.data.remote.api.models.TripDto
import id.jejakamanah.domain.model.Me
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

@Serializable data class MemberRef(val id: String, val name: String, val isDefaultTripHolder: Boolean = false)
private val members = ListSerializer(MemberRef.serializer())
fun TripEntity.members(): List<MemberRef> = runCatching { json.decodeFromString(members, membersJson) }.getOrDefault(emptyList())
fun TeamEntity.members(): List<MemberRef> = runCatching { json.decodeFromString(members, membersJson) }.getOrDefault(emptyList())

/** Isi operasi perjalanan di antrean. Data lengkapnya dibaca dari Room saat dikirim. */
@Serializable data class TripOp(val tripId: String, val pickupId: String? = null, val reason: String? = null)

object TripOpType {
    const val START = "TRIP_START"
    const val PICKUP = "TRIP_PICKUP"
    const val PICKUP_REMOVE = "TRIP_PICKUP_REMOVE"
    const val FINISH = "TRIP_FINISH"
    const val CANCEL = "TRIP_CANCEL"
    val all = setOf(START, PICKUP, PICKUP_REMOVE, FINISH, CANCEL)
}

data class StartInput(
    val teamId: String?,
    val teamName: String?,
    val members: List<MemberRef>,
    val cashKeeper: MemberRef,
    val beforePhotoMediaId: String?,
    val fix: GeoFix?,
)

data class PickupInput(
    val boxId: String,
    val boxCode: String?,
    val boxName: String,
    val condition: String,
    val photoMediaId: String?,
    val note: String?,
    val fix: GeoFix?,
)

/**
 * Perjalanan & pengambilan (FR-TRIP-001..009) dengan pola offline-first: tulis ke Room + antrean,
 * WorkManager mengirim saat ada sinyal. Server menerima kiriman ulang dengan id yang sama.
 */
@Singleton
class TripRepository @Inject constructor(
    private val trips: TripDao,
    private val pickups: PickupDao,
    private val people: PeopleDao,
    private val photos: LocalPhotoDao,
    private val outbox: SyncOutboxDao,
    private val tripsApi: TripsApi,
    private val teamsApi: TeamsApi,
    private val usersApi: UsersApi,
    private val connectivity: Connectivity,
) {
    fun observeActive(userId: String) = trips.observeActive(userId)
    fun observeTrip(id: String) = trips.observe(id)
    fun observePickups(tripId: String) = pickups.observeForTrip(tripId)
    fun observeRecent() = trips.observeRecent()
    fun observePeople(): Flow<List<PersonEntity>> = people.observeAll()
    fun observeTeams(): Flow<List<TeamEntity>> = people.observeTeams()
    suspend fun savePhoto(p: LocalPhotoEntity) = photos.insert(p)

    /** Segarkan daftar orang, tim, dan perjalanan terbaru dari server. Diam saja bila tanpa sinyal. */
    suspend fun refresh() {
        if (!connectivity.isOnline()) return
        runCatching {
            val list = apiCall { usersApi.usersPeople(UsersApi.PurposeUsersPeople.TRIP) }.data
            people.clear()
            people.upsertAll(list.map { PersonEntity(it.id, it.fullName, it.nickname, it.role.value) })
        }
        runCatching {
            val list = apiCall { teamsApi.teamsList(mine = true) }.data
            people.clearTeams()
            people.upsertTeams(
                list.filter { it.isActive }.map { t ->
                    TeamEntity(
                        t.id, t.name, t.defaultCashKeeper?.id, t.defaultCashKeeper?.fullName,
                        json.encodeToString(members, t.members.map { MemberRef(it.id, it.fullName, it.isDefaultTripHolder) }),
                    )
                },
            )
        }
        runCatching {
            val pending = trips.pendingIds().toSet()
            apiCall { tripsApi.tripsActive() }.data?.let { if (it.id !in pending) saveDetail(it) }
            apiCall { tripsApi.tripsList(limit = 30) }.data.filter { it.id !in pending }.forEach { saveSummary(it) }
        }
    }

    /**
     * BR-05: foto sebelum wajib bila siklus kas penyimpan sudah berisi perjalanan.
     * Tanpa sinyal dihitung dari data di HP; server memeriksa ulang saat sinkron (SRS §11.1).
     */
    suspend fun beforePhotoRequired(cashKeeperId: String): Pair<Boolean, Boolean> {
        val local = trips.inCashCount(cashKeeperId) > 0
        if (!connectivity.isOnline()) return local to true
        // Online: server yang tahu isi kas; data HP hanya menambah perjalanan yang belum terkirim.
        val pending = trips.inCashPendingCount(cashKeeperId) > 0
        return runCatching { (apiCall { tripsApi.tripsStartRequirements(UUID.fromString(cashKeeperId)) }.data.beforePhotoRequired || pending) to false }
            .getOrElse { local to true }
    }

    suspend fun start(me: Me, input: StartInput): String {
        check(trips.active(me.id) == null) { "Masih ada perjalanan berlangsung." } // BR-08
        val id = uuid7()
        val offline = !connectivity.isOnline()
        trips.upsert(
            TripEntity(
                id = id, code = null, status = "IN_PROGRESS",
                holderId = me.id, holderName = me.fullName,
                teamId = input.teamId, teamName = input.teamName,
                cashKeeperId = input.cashKeeper.id, cashKeeperName = input.cashKeeper.name,
                membersJson = json.encodeToString(members, input.members.filter { it.id != me.id }),
                beforePhotoMediaId = input.beforePhotoMediaId,
                beforePhotoSkippedReason = if (input.beforePhotoMediaId == null) "CASH_EMPTY" else null,
                afterPhotoMediaId = null,
                startedAtMs = System.currentTimeMillis(), endedAtMs = null,
                startLat = input.fix?.lat, startLng = input.fix?.lng, endLat = null, endLng = null,
                createdOffline = offline, pendingSync = true,
            ),
        )
        enqueue(TripOpType.START, TripOp(id))
        return id
    }

    /** FR-TRIP-004: catat kotak. Jarak ke kotak dihitung server (BR-26) dan muncul setelah sinkron. */
    suspend fun addPickup(trip: TripEntity, input: PickupInput): String {
        require(pickups.forTrip(trip.id).none { it.boxId == input.boxId }) { "Kotak ini sudah dicatat di perjalanan ini." } // BR-07
        val id = uuid7()
        pickups.upsert(
            PickupEntity(
                id = id, tripId = trip.id, boxId = input.boxId, boxCode = input.boxCode, boxName = input.boxName,
                condition = input.condition, photoMediaId = input.photoMediaId, note = input.note?.ifBlank { null },
                pickedAtMs = System.currentTimeMillis(),
                lat = input.fix?.lat, lng = input.fix?.lng, accuracyM = input.fix?.accuracyM, isMock = input.fix?.isMock ?: false,
            ),
        )
        trips.setPending(trip.id, true)
        enqueue(TripOpType.PICKUP, TripOp(trip.id, id))
        return id
    }

    /** FR-TRIP-007: hapus pengambilan hanya selama perjalanan berlangsung, dengan alasan. */
    suspend fun removePickup(p: PickupEntity, reason: String) {
        pickups.upsert(p.copy(deleted = true, deletedReason = reason))
        trips.setPending(p.tripId, true)
        enqueue(TripOpType.PICKUP_REMOVE, TripOp(p.tripId, p.id, reason))
    }

    /** BR-06: selesai wajib foto sesudah. */
    suspend fun finish(trip: TripEntity, afterPhotoMediaId: String, fix: GeoFix?) {
        trips.upsert(
            trip.copy(
                status = "AWAITING_CONFIRM", afterPhotoMediaId = afterPhotoMediaId,
                endedAtMs = System.currentTimeMillis(), endLat = fix?.lat, endLng = fix?.lng, pendingSync = true,
            ),
        )
        enqueue(TripOpType.FINISH, TripOp(trip.id))
    }

    /** Batal hanya bila belum ada kotak yang dicatat (§5.1). */
    suspend fun cancel(trip: TripEntity, reason: String?) {
        require(pickups.forTrip(trip.id).isEmpty()) { "Perjalanan yang sudah mencatat kotak tidak bisa dibatalkan." }
        trips.upsert(trip.copy(status = "CANCELLED", cancelledReason = reason, pendingSync = true))
        enqueue(TripOpType.CANCEL, TripOp(trip.id, reason = reason))
    }

    /** Dipanggil SyncWorker setelah semua operasi perjalanan ini diterima server. */
    suspend fun saveDetail(d: TripDetailDto) {
        saveSummary(d.toSummary())
        pickups.upsertAll(
            d.pickups.map { p ->
                PickupEntity(
                    id = p.id, tripId = d.id, boxId = p.boxId, boxCode = p.boxCode, boxName = p.boxPlaceName,
                    condition = p.condition.value, photoMediaId = p.photoMediaId, note = p.note,
                    pickedAtMs = p.pickedAt.toInstant().toEpochMilli(),
                    lat = p.lat, lng = p.lng, accuracyM = p.accuracyM?.toDouble(), isMock = p.isMockLocation,
                    distanceM = p.distanceM?.toDouble(), distanceFlagged = p.isDistanceFlagged,
                    deletedReason = p.deletedReason, deleted = p.deletedAt != null,
                )
            },
        )
    }

    private suspend fun saveSummary(t: TripDto) {
        val old = trips.get(t.id)
        trips.upsert(
            TripEntity(
                id = t.id, code = t.code, status = t.status.value,
                holderId = t.tripHolder.id, holderName = t.tripHolder.fullName,
                teamId = t.team?.id, teamName = t.team?.name,
                cashKeeperId = t.cashKeeper.id, cashKeeperName = t.cashKeeper.fullName,
                membersJson = json.encodeToString(members, t.members.filter { it.id != t.tripHolder.id }.map { MemberRef(it.id, it.fullName) }),
                beforePhotoMediaId = t.beforePhotoMediaId, beforePhotoSkippedReason = t.beforePhotoSkippedReason?.value,
                afterPhotoMediaId = t.afterPhotoMediaId,
                startedAtMs = t.startedAt.toInstant().toEpochMilli(), endedAtMs = t.endedAt?.toInstant()?.toEpochMilli(),
                startLat = t.startLat, startLng = t.startLng, endLat = t.endLat, endLng = t.endLng,
                createdOffline = old?.createdOffline ?: false,
                beforePhotoMissingFlag = t.beforePhotoMissingFlag, cancelledReason = t.cancelledReason,
                pendingSync = false,
            ),
        )
    }

    private suspend fun enqueue(type: String, op: TripOp) {
        outbox.insert(
            SyncOutboxEntity(opId = uuid7(), type = type, payloadJson = json.encodeToString(TripOp.serializer(), op), createdAtEpochMs = System.currentTimeMillis()),
        )
    }
}

private fun TripDetailDto.toSummary() = TripDto(
    id = id, code = code, status = TripDto.Status.valueOf(status.name), tripHolder = tripHolder, cashKeeper = cashKeeper,
    startedAt = startedAt, beforePhotoMissingFlag = beforePhotoMissingFlag, pickupCount = pickupCount, members = members,
    updatedAt = updatedAt, team = team, cashCycleId = cashCycleId, cashKeeperConfirmedAt = cashKeeperConfirmedAt,
    startLat = startLat, startLng = startLng, endedAt = endedAt, endLat = endLat, endLng = endLng,
    beforePhotoMediaId = beforePhotoMediaId,
    beforePhotoSkippedReason = beforePhotoSkippedReason?.let { TripDto.BeforePhotoSkippedReason.valueOf(it.name) },
    afterPhotoMediaId = afterPhotoMediaId, cancelledReason = cancelledReason,
)
