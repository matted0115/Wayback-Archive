package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.ArchiveStatus

@Entity(
    tableName = "archive_items",
    indices = [Index(value = ["originalUrl"], unique = true)]
)
data class ArchiveItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val originalUrl: String,
    val status: ArchiveStatus = ArchiveStatus.QUEUED,
    val jobId: String? = null,
    val snapshotUrl: String? = null,
    val screenshotUrl: String? = null,
    val timestamp: String? = null,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
