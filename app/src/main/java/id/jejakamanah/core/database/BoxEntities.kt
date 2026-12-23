package id.jejakamanah.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Salinan kotak di HP (Room = sumber data UI, SRS §11). `pendingSync` = ada perubahan lokal yang
 * belum diterima server; tarikan data dari server tidak menimpanya.
 */
@Entity(tableName = "boxes")
data class BoxEntity(
    @PrimaryKey val id: String,
    val code: String?,
    /** Lokasi = salinan penempatan aktif; null bila kotak tidak terpasang (di gudang, rusak, dst.). */
    val placeName: String?,
    val areaId: String?,
    val areaCode: String?,
    val areaName: String?,
    val lat: Double?,
    val lng: Double?,
    val gpsAccuracyM: Double?,
    val address: String?,
    val addressSource: String,
    val landmark: String?,
    /** Kontak di tempat titipan. */
    val contactName: String?,
    val contactPhone: String?,
    /** PIC kotak: akun aplikasi. */
    val picUserId: String? = null,
    val picUserName: String? = null,
    val notes: String?,
    val targetIntervalDays: Int?,
    val status: String,
    val lastPickedAtMs: Long?,
    val createdById: String,
    val createdByName: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    /** JSON daftar foto aktif: [{"kind":"POSITION","mediaId":"…"}] */
    val photosJson: String,
    val duplicateOverrideReason: String?,
    val pendingSync: Boolean = false,
)

@Entity(tableName = "areas")
data class AreaEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val isActive: Boolean,
)

/**
 * Foto yang diambil di HP. File ada di penyimpanan internal aplikasi, bukan galeri (SRS §12).
 * `boxId` = pemilik foto (kotak, perjalanan, atau pengambilan); `purpose` = tujuan media di server.
 */
@Entity(tableName = "local_photos")
data class LocalPhotoEntity(
    @PrimaryKey val mediaId: String,
    val boxId: String,
    val kind: String,
    val filePath: String,
    val sha256: String,
    val sizeBytes: Long,
    val lat: Double?,
    val lng: Double?,
    val accuracyM: Double?,
    val isMock: Boolean,
    val capturedAtMs: Long,
    val uploaded: Boolean = false,
    @ColumnInfo(defaultValue = "BOX") val purpose: String = "BOX",
)

@Dao
interface BoxDao {
    @Query("SELECT * FROM boxes ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<BoxEntity>>

    @Query(
        """SELECT * FROM boxes WHERE (:q = '' OR placeName LIKE '%' || :q || '%' OR code LIKE '%' || :q || '%')
           AND (:areaId IS NULL OR areaId = :areaId) AND (:status IS NULL OR status = :status)
           ORDER BY updatedAtMs DESC""",
    )
    fun search(q: String, areaId: String?, status: String?): Flow<List<BoxEntity>>

    @Query("SELECT * FROM boxes WHERE id = :id")
    fun observe(id: String): Flow<BoxEntity?>

    @Query("SELECT * FROM boxes WHERE id = :id")
    suspend fun get(id: String): BoxEntity?

    @Query("SELECT * FROM boxes WHERE code = :code LIMIT 1")
    suspend fun byCode(code: String): BoxEntity?

    @Upsert
    suspend fun upsert(box: BoxEntity)

    /** Data dari server: dilewati bila kotak itu masih punya perubahan lokal. */
    @Query("SELECT id FROM boxes WHERE pendingSync = 1")
    suspend fun pendingIds(): List<String>

    @Upsert
    suspend fun upsertAll(boxes: List<BoxEntity>)
}

@Dao
interface AreaDao {
    @Query("SELECT * FROM areas WHERE isActive = 1 ORDER BY name")
    fun observeActive(): Flow<List<AreaEntity>>

    @Query("SELECT * FROM areas ORDER BY name")
    fun observeAll(): Flow<List<AreaEntity>>

    @Upsert
    suspend fun upsertAll(areas: List<AreaEntity>)
}

@Dao
interface LocalPhotoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(p: LocalPhotoEntity)

    @Query("SELECT * FROM local_photos WHERE mediaId = :id")
    suspend fun get(id: String): LocalPhotoEntity?

    @Query("SELECT * FROM local_photos WHERE boxId = :boxId")
    fun observeForBox(boxId: String): Flow<List<LocalPhotoEntity>>

    @Query("SELECT * FROM local_photos WHERE boxId = :boxId")
    suspend fun forBox(boxId: String): List<LocalPhotoEntity>

    @Query("UPDATE local_photos SET uploaded = 1 WHERE mediaId = :id")
    suspend fun markUploaded(id: String)
}
