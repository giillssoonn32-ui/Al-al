package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val filePath: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val cameraLens: String = "REAR",
    val createdAtMs: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val isDashCam: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null
)

val RecordingEntity.isEncrypted: Boolean
    get() = filePath.endsWith(".enc", ignoreCase = true)

