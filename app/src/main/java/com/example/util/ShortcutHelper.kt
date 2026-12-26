package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

object ShortcutHelper {
    const val EXTRA_QUICK_ACTION = "extra_quick_action"
    const val ACTION_QUICK_START = "quick_start"
    const val ACTION_START_REAR = "start_rear"
    const val ACTION_START_FRONT = "start_front"

    fun publishDynamicShortcuts(context: Context) {
        val shortcuts = listOf(
            buildShortcut(
                context = context,
                id = "quick_record",
                shortLabel = context.getString(R.string.shortcut_quick_short),
                longLabel = context.getString(R.string.shortcut_quick_long),
                action = ACTION_QUICK_START
            ),
            buildShortcut(
                context = context,
                id = "rear_record",
                shortLabel = context.getString(R.string.shortcut_rear_short),
                longLabel = context.getString(R.string.shortcut_rear_long),
                action = ACTION_START_REAR
            ),
            buildShortcut(
                context = context,
                id = "front_record",
                shortLabel = context.getString(R.string.shortcut_front_short),
                longLabel = context.getString(R.string.shortcut_front_long),
                action = ACTION_START_FRONT
            )
        )
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }

    fun requestPinShortcut(
        context: Context,
        id: String,
        shortLabel: String,
        longLabel: String,
        action: String
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val info = buildShortcut(context, id, shortLabel, longLabel, action)
        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }

    private fun buildShortcut(
        context: Context,
        id: String,
        shortLabel: String,
        longLabel: String,
        action: String
    ): ShortcutInfoCompat {
        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = Intent.ACTION_VIEW
            putExtra(EXTRA_QUICK_ACTION, action)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher_round))
            .setIntent(intent)
            .build()
    }
}
