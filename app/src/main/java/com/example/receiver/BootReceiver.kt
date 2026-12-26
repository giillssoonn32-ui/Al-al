package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.PulseRecApp
import com.example.util.ScheduleAlarmHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val app = context.applicationContext as PulseRecApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val schedules = app.recordingRepository.getEnabledSchedules()
                schedules.forEach { schedule ->
                    ScheduleAlarmHelper.scheduleAlarm(context, schedule)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
