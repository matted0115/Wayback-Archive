package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.ArchiveStatus

class ArchiveConverters {
    @TypeConverter
    fun fromStatus(status: ArchiveStatus): String = status.name

    @TypeConverter
    fun toStatus(value: String): ArchiveStatus =
        runCatching { ArchiveStatus.valueOf(value) }.getOrDefault(ArchiveStatus.QUEUED)
}

@Database(
    entities = [ArchiveItemEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(ArchiveConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun archiveItemDao(): ArchiveItemDao

    companion object {
        private const val DATABASE_NAME = "wayback_batch_archiver.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE archive_items ADD COLUMN screenshotUrl TEXT DEFAULT NULL")
            }
        }

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
