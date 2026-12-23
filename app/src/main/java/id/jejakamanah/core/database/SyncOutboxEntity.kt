package id.jejakamanah.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

enum class SyncState { PENDING, SYNCING, SYNCED, FAILED }

/**
 * Antrean operasi offline (SRS §11). `opId` = UUIDv7 dari HP. Dikirim berurutan menurut waktu dibuat;
 * foto yang dirujuk diunggah lebih dulu. `title`/`subtitle` untuk layar M24.
 */
@Entity(tableName = "sync_outbox")
data class SyncOutboxEntity(
    @PrimaryKey val opId: String,
    val type: String,
    val payloadJson: String,
    val state: SyncState = SyncState.PENDING,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAtEpochMs: Long,
)

@Dao
interface SyncOutboxDao {
    @Insert
    suspend fun insert(op: SyncOutboxEntity)

    @Query("SELECT * FROM sync_outbox WHERE state != 'SYNCED' ORDER BY createdAtEpochMs")
    suspend fun pending(): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE state != 'SYNCED' ORDER BY createdAtEpochMs")
    fun observeUnsent(): Flow<List<SyncOutboxEntity>>

    /** Jumlah data belum terkirim, untuk indikator "Antrean sinkron" (M24). */
    @Query("SELECT COUNT(*) FROM sync_outbox WHERE state != 'SYNCED'")
    fun unsentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE state != 'SYNCED'")
    suspend fun unsentCountNow(): Int

    @Query("UPDATE sync_outbox SET state = :state, attempts = attempts + :inc, lastError = :error WHERE opId = :opId")
    suspend fun mark(opId: String, state: SyncState, error: String? = null, inc: Int = 0)

    @Query("UPDATE sync_outbox SET payloadJson = :payload, state = 'PENDING', lastError = NULL WHERE opId = :opId")
    suspend fun updatePayload(opId: String, payload: String)

    @Query("UPDATE sync_outbox SET state = 'PENDING' WHERE state = 'SYNCING'")
    suspend fun resetStuck()

    @Query("DELETE FROM sync_outbox WHERE state = 'SYNCED'")
    suspend fun purgeSynced()
}
