package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.data.model.RecordingPhase
import com.example.service.RecordingService

/**
 * Translucent, no-UI launcher entry point behind the red "Gravar Rápido" icon.
 * One tap starts recording immediately using the user's saved settings;
 * tapping again while recording stops and saves the video.
 */
class QuickToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val currentPhase = RecordingService.sessionState.value.phase
        if (currentPhase == RecordingPhase.RECORDING || currentPhase == RecordingPhase.PAUSED) {
            RecordingService.sendAction(this, RecordingService.ACTION_STOP)
            Toast.makeText(this, getString(R.string.quick_toggle_stopped), Toast.LENGTH_SHORT).show()
            finishSilently()
            return
        }

        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCamera) {
            Toast.makeText(this, getString(R.string.quick_toggle_permission_needed), Toast.LENGTH_LONG).show()
            val openMain = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(openMain)
            finishSilently()
            return
        }

        RecordingService.startRecording(this)
        Toast.makeText(this, getString(R.string.quick_toggle_started), Toast.LENGTH_SHORT).show()
        finishSilently()
    }

    private fun finishSilently() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
