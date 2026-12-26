package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.util.ShortcutHelper

object WidgetPinHelper {
    fun requestPin(context: Context, providerClass: Class<out AppWidgetProvider>): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return mgr.requestPinAppWidget(ComponentName(context, providerClass), null, null)
    }

    internal fun buildLaunchIntent(context: Context, quickAction: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(ShortcutHelper.EXTRA_QUICK_ACTION, quickAction)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class QuickRecordWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pi = WidgetPinHelper.buildLaunchIntent(context, ShortcutHelper.ACTION_QUICK_START, 301)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_pulse_button).apply {
                setInt(R.id.widget_root, "setBackgroundResource", R.drawable.bg_widget_crimson)
                setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_videocam)
                setTextViewText(R.id.widget_label, "Gravar")
                setOnClickPendingIntent(R.id.widget_root, pi)
            }
            manager.updateAppWidget(id, views)
        }
    }
}

class RearCameraWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pi = WidgetPinHelper.buildLaunchIntent(context, ShortcutHelper.ACTION_START_REAR, 302)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_pulse_button).apply {
                setInt(R.id.widget_root, "setBackgroundResource", R.drawable.bg_widget_blue)
                setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_rear)
                setTextViewText(R.id.widget_label, "Traseira")
                setOnClickPendingIntent(R.id.widget_root, pi)
            }
            manager.updateAppWidget(id, views)
        }
    }
}

class FrontCameraWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pi = WidgetPinHelper.buildLaunchIntent(context, ShortcutHelper.ACTION_START_FRONT, 303)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_pulse_button).apply {
                setInt(R.id.widget_root, "setBackgroundResource", R.drawable.bg_widget_blue)
                setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_front)
                setTextViewText(R.id.widget_label, "Frontal")
                setOnClickPendingIntent(R.id.widget_root, pi)
            }
            manager.updateAppWidget(id, views)
        }
    }
}

class FlashlightWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val toggleIntent = Intent(context, FlashlightWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_TORCH
        }
        val pi = PendingIntent.getBroadcast(
            context,
            304,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isOn = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_TORCH_ON, false)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_pulse_button).apply {
                setInt(R.id.widget_root, "setBackgroundResource", R.drawable.bg_widget_amber)
                setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_flash)
                setTextViewText(R.id.widget_label, if (isOn) "Ligada" else "Lanterna")
                setOnClickPendingIntent(R.id.widget_root, pi)
            }
            manager.updateAppWidget(id, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_TOGGLE_TORCH) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = !prefs.getBoolean(KEY_TORCH_ON, false)

        val cm = context.getSystemService(CameraManager::class.java)
        val torchCamId = runCatching {
            cm?.cameraIdList?.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()

        if (cm != null && torchCamId != null) {
            runCatching {
                cm.setTorchMode(torchCamId, next)
                prefs.edit().putBoolean(KEY_TORCH_ON, next).apply()
            }
        }

        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, FlashlightWidgetProvider::class.java))
        onUpdate(context, manager, ids)
    }

    companion object {
        const val ACTION_TOGGLE_TORCH = "com.example.pulserec.widget.TOGGLE_TORCH"
        private const val PREFS_NAME = "pulserec_widget_prefs"
        private const val KEY_TORCH_ON = "torch_on"
    }
}
