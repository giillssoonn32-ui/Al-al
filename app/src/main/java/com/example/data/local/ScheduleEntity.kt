package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "Gravação agendada",
    val triggerAtMs: Long,
    val repeatDaily: Boolean = false,
    val durationMinutes: Int = 5,
    val durationSeconds: Int = 0,
    val cameraLens: String = "REAR",
    val loopRecording: Boolean = false,
    val exactAlarmFix: Boolean = true,
    val isEnabled: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
)
