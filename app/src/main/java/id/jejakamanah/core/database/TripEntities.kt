package id.jejakamanah.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Perjalanan di HP (SRS §11: mulai, pengambilan dan selesai bisa tanpa sinyal). Id UUIDv7 dari HP.
 * `code` baru ada setelah server menerima. `pendingSync` = masih ada operasi di antrean.
 */
@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    val code: String?,
    /** IN_PROGRESS, AWAITING_CONFIRM, IN_CASH, COUNTED, CANCELLED */
    val status: String,
    val holderId: String,
    val holderName: String,
    val teamId: String?,
    val teamName: String?,
    val cashKeeperId: String,
    val cashKeeperName: String,
    /** JSON [{"id":"…","name":"…"}] tanpa pencatat */
    val membersJson: String,
    val beforePhotoMediaId: String?,
    val beforePhotoSkippedReason: String?,
    val afterPhotoMediaId: String?,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val startLat: Double?,
    val startLng: Double?,
    val endLat: Double?,
    val endLng: Double?,
    val createdOffline: Boolean,
    val beforePhotoMissingFlag: Boolean = false,
    val cancelledReason: String? = null,
    val pendingSync: Boolean = false,
)

/** Kotak yang diambil dalam satu perjalanan (BR-07: satu kotak sekali per perjalanan). */
@Entity(tableName = "trip_pickups")
data class PickupEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val boxId: String,
    val boxCode: String?,
    val boxName: String,
    /** NORMAL, EMPTY, DAMAGED, LOST, PLACE_CLOSED, RELOCATED */
    val condition: String,
    val photoMediaId: String?,
    val note: String?,
    val pickedAtMs: Long,
    val lat: Double?,
    val lng: Double?,
    val accuracyM: Double?,
    val isMock: Boolean,
    val distanceM: Double? = null,
    val distanceFlagged: Boolean = false,
    val deletedReason: String? = null,
    val deleted: Boolean = false,
)

/** Orang yang bisa dipilih sebagai anggota / penyimpan kas, disimpan agar bisa dipilih tanpa sinyal. */
@Entity(tableName = "people")
data class PersonEntity(@PrimaryKey val id: String, val fullName: String, val nickname: String?, val role: String)

/** Tim saya: anggota & penyimpan kas default (F-TRP-01). `membersJson` = [{"id","name","isDefaultTripHolder"}]. */
@Entity(tableName = "teams")
data class TeamEntity(
    @PrimaryKey val id: String,
    val name: String,
    val defaultCashKeeperId: String?,
    val defaultCashKeeperName: String?,
    val membersJson: String,
)

@Dao
interface TripDao {
    @Query("SELECT * FROM trips WHERE status = 'IN_PROGRESS' AND holderId = :userId LIMIT 1")
    fun observeActive(userId: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE status = 'IN_PROGRESS' AND holderId = :userId LIMIT 1")
    suspend fun active(userId: String): TripEntity?

    @Query("SELECT * FROM trips WHERE id = :id")
    fun observe(id: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun get(id: String): TripEntity?

    @Query("SELECT * FROM trips ORDER BY startedAtMs DESC LIMIT 50")
    fun observeRecent(): Flow<List<TripEntity>>

    /** BR-05 tanpa sinyal: perjalanan selesai milik penyimpan kas ini yang belum dihitung. */
    @Query("SELECT COUNT(*) FROM trips WHERE cashKeeperId = :keeperId AND status IN ('AWAITING_CONFIRM','IN_CASH')")
    suspend fun inCashCount(keeperId: String): Int

    /** Seperti [inCashCount], tapi hanya perjalanan yang belum terkirim (server belum tahu). */
    @Query("SELECT COUNT(*) FROM trips WHERE cashKeeperId = :keeperId AND status IN ('AWAITING_CONFIRM','IN_CASH') AND pendingSync = 1")
    suspend fun inCashPendingCount(keeperId: String): Int

    @Upsert
    suspend fun upsert(trip: TripEntity)

    @Query("SELECT id FROM trips WHERE pendingSync = 1")
    suspend fun pendingIds(): List<String>

    @Query("UPDATE trips SET pendingSync = :pending WHERE id = :id")
    suspend fun setPending(id: String, pending: Boolean)
}

@Dao
interface PickupDao {
    @Query("SELECT * FROM trip_pickups WHERE tripId = :tripId AND deleted = 0 ORDER BY pickedAtMs")
    fun observeForTrip(tripId: String): Flow<List<PickupEntity>>

    @Query("SELECT * FROM trip_pickups WHERE tripId = :tripId AND deleted = 0 ORDER BY pickedAtMs")
    suspend fun forTrip(tripId: String): List<PickupEntity>

    @Query("SELECT * FROM trip_pickups WHERE id = :id")
    suspend fun get(id: String): PickupEntity?

    @Upsert
    suspend fun upsert(p: PickupEntity)

    @Upsert
    suspend fun upsertAll(p: List<PickupEntity>)
}

@Dao
interface PeopleDao {
    @Query("SELECT * FROM people ORDER BY fullName")
    fun observeAll(): Flow<List<PersonEntity>>

    @Query("DELETE FROM people")
    suspend fun clear()

    @Upsert
    suspend fun upsertAll(p: List<PersonEntity>)

    @Query("SELECT * FROM teams ORDER BY name")
    fun observeTeams(): Flow<List<TeamEntity>>

    @Query("DELETE FROM teams")
    suspend fun clearTeams()

    @Upsert
    suspend fun upsertTeams(t: List<TeamEntity>)
}
