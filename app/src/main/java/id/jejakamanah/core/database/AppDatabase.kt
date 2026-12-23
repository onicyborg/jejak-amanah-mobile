package id.jejakamanah.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.DeleteColumn
import androidx.room.RenameColumn
import androidx.room.migration.AutoMigrationSpec
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// Room = sumber kebenaran UI (offline-first). Naikkan version + migrasi setiap skema berubah.
@Database(
    entities = [
        SyncOutboxEntity::class, BoxEntity::class, AreaEntity::class, LocalPhotoEntity::class,
        TripEntity::class, PickupEntity::class, PersonEntity::class, TeamEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = BoxPlacementMigration::class),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun boxDao(): BoxDao
    abstract fun areaDao(): AreaDao
    abstract fun localPhotoDao(): LocalPhotoDao
    abstract fun tripDao(): TripDao
    abstract fun pickupDao(): PickupDao
    abstract fun peopleDao(): PeopleDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "jejak-amanah.db").build()

    @Provides fun syncOutboxDao(db: AppDatabase): SyncOutboxDao = db.syncOutboxDao()
    @Provides fun boxDao(db: AppDatabase): BoxDao = db.boxDao()
    @Provides fun areaDao(db: AppDatabase): AreaDao = db.areaDao()
    @Provides fun localPhotoDao(db: AppDatabase): LocalPhotoDao = db.localPhotoDao()
    @Provides fun tripDao(db: AppDatabase): TripDao = db.tripDao()
    @Provides fun pickupDao(db: AppDatabase): PickupDao = db.pickupDao()
    @Provides fun peopleDao(db: AppDatabase): PeopleDao = db.peopleDao()
}

/**
 * v4: kotak vs penempatan. PIC tempat lama jadi kontak tempat, status data (verifikasi) dihapus,
 * lokasi boleh kosong (kotak di gudang).
 */
@RenameColumn(tableName = "boxes", fromColumnName = "picName", toColumnName = "contactName")
@RenameColumn(tableName = "boxes", fromColumnName = "picPhone", toColumnName = "contactPhone")
@DeleteColumn(tableName = "boxes", columnName = "dataStatus")
class BoxPlacementMigration : AutoMigrationSpec
