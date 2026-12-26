package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.PulseRecDatabase
import com.example.data.repository.RecordingRepository
import com.example.data.repository.SettingsRepository
import com.example.util.ShortcutHelper

class PulseRecApp : Application() {
    lateinit var database: PulseRecDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var recordingRepository: RecordingRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = PulseRecDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        recordingRepository = RecordingRepository(
            context = this,
            recordingDao = database.recordingDao(),
            scheduleDao = database.scheduleDao()
        )
        createNotificationChannels()
        ShortcutHelper.publishDynamicShortcuts(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            getString(R.string.channel_recording_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_recording_desc)
            setShowBadge(false)
        }

        val scheduleChannel = NotificationChannel(
            CHANNEL_SCHEDULE,
            getString(R.string.channel_schedule_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_schedule_desc)
        }

        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE,
            getString(R.string.channel_complete_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.channel_complete_desc)
        }

        manager.createNotificationChannels(listOf(recordingChannel, scheduleChannel, completeChannel))
    }

    companion object {
        const val CHANNEL_RECORDING = "pulserec_recording"
        const val CHANNEL_SCHEDULE = "pulserec_schedule"
        const val CHANNEL_COMPLETE = "pulserec_complete"
    }
}
