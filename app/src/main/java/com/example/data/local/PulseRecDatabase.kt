package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RecordingEntity::class, ScheduleEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PulseRecDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        @Volatile
        private var instance: PulseRecDatabase? = null

        fun getInstance(context: Context): PulseRecDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseRecDatabase::class.java,
                    "pulserec.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
