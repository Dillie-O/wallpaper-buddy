package dev.dillieo.wallpaperbuddy.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [WallpaperEntity::class, DeletedImport::class],
    version = 4,
    exportSchema = false,
)
abstract class WallpaperDatabase : RoomDatabase() {
    abstract fun wallpaperDao(): WallpaperDao

    companion object {
        @Volatile
        private var instance: WallpaperDatabase? = null

        /** v2: content-hash dedup column + deletion tombstones for folder sync. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `contentHash` TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `deleted_imports` " +
                        "(`contentHash` TEXT NOT NULL, PRIMARY KEY(`contentHash`))"
                )
            }
        }

        /** v3: cached content-aware suggested crop columns. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `suggestedCropLeft` REAL")
                db.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `suggestedCropTop` REAL")
                db.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `suggestedCropRight` REAL")
                db.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `suggestedCropBottom` REAL")
            }
        }

        /** v4: per-row suggestion algorithm version, so stale suggestions recompute. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `suggestionVersion` INTEGER")
            }
        }

        fun get(context: Context): WallpaperDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WallpaperDatabase::class.java,
                    "wallpaper-buddy.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
                    .also { instance = it }
            }
    }
}
