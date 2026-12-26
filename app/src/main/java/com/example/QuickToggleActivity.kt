package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.data.model.RecordingPhase
import com.example.service.RecordingService

/**
 * Translucent, no-UI launcher entry point behind the red "Gravar Rápido" icon.
 * One tap starts recording immediately using the user's saved settings (requesting
 * runtime permissions directly if needed, without ever opening MainActivity);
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

        val missingPermissions = buildList {
            if (!hasPermission(Manifest.permission.CAMERA)) {
                add(Manifest.permission.CAMERA)
            }
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (missingPermissions.contains(Manifest.permission.CAMERA)) {
            if (savedInstanceState == null) {
                requestPermissions(missingPermissions.toTypedArray(), REQUEST_PERMISSIONS_CODE)
            }
            return
        }

        startRecordingAndExit()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS_CODE) {
            if (hasPermission(Manifest.permission.CAMERA)) {
                startRecordingAndExit()
            } else {
                Toast.makeText(
                    this,
                    getString(R.string.quick_toggle_permission_needed),
                    Toast.LENGTH_LONG
                ).show()
                finishSilently()
            }
        }
    }

    private fun startRecordingAndExit() {
        RecordingService.startRecording(this)
        Toast.makeText(this, getString(R.string.quick_toggle_started), Toast.LENGTH_SHORT).show()
        finishSilently()
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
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

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 4102
    }
}
