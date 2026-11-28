package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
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
    version = 1,
    exportSchema = false
)
@TypeConverters(ArchiveConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun archiveItemDao(): ArchiveItemDao

    companion object {
        private const val DATABASE_NAME = "wayback_batch_archiver.db"

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
