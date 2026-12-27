package com.example.receiver

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PulseRecApp
import com.example.R
import com.example.util.ScheduleAlarmHelper
import com.example.util.ShortcutHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra(ScheduleAlarmHelper.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return

        val pendingResult = goAsync()
        val app = context.applicationContext as PulseRecApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val schedule = app.recordingRepository.getScheduleById(scheduleId) ?: return@launch
                if (!schedule.isEnabled) return@launch

                // Reschedule next day if repeating, otherwise mark finished
                if (schedule.repeatDaily) {
                    val nextTrigger = schedule.triggerAtMs + 24L * 60L * 60L * 1000L
                    val updated = schedule.copy(triggerAtMs = nextTrigger)
                    app.recordingRepository.updateSchedule(updated)
                    ScheduleAlarmHelper.scheduleAlarm(context, updated)
                } else {
                    app.recordingRepository.updateSchedule(schedule.copy(isEnabled = false))
                }

                // Post high-priority notification to start scheduled recording cleanly (Android 14+ camera FGS compliant)
                val actionKey = if (schedule.cameraLens == "FRONT") {
                    ShortcutHelper.ACTION_START_FRONT
                } else {
                    ShortcutHelper.ACTION_START_REAR
                }
                val startIntent = Intent(context, MainActivity::class.java).apply {
                    putExtra(ShortcutHelper.EXTRA_QUICK_ACTION, actionKey)
                    putExtra(EXTRA_DURATION_SECONDS, schedule.durationMinutes * 60 + schedule.durationSeconds)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    context,
                    scheduleId.toInt(),
                    startIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notif = NotificationCompat.Builder(context, PulseRecApp.CHANNEL_SCHEDULE)
                    .setSmallIcon(R.mipmap.ic_launcher_round)
                    .setContentTitle("Agendamento: ${schedule.label}")
                    .setContentText("Toque para iniciar a gravação (${schedule.durationMinutes} min)")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .addAction(0, "Gravar agora", pi)
                    .build()

                val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                if (canNotify) {
                    runCatching {
                        NotificationManagerCompat.from(context).notify(scheduleId.toInt() + 2000, notif)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_DURATION_SECONDS = "extra_duration_seconds"
    }
}
