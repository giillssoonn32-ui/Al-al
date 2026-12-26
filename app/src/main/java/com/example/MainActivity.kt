package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CameraLensOption
import com.example.data.model.RecordingPhase
import com.example.data.model.ThemeModeOption
import com.example.receiver.ScheduleReceiver
import com.example.ui.AppDestination
import com.example.ui.PulseRecViewModel
import com.example.ui.components.BlackScreenOverlay
import com.example.ui.components.PinLockScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.RecorderScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PulseRecTheme
import com.example.util.ShortcutHelper

class MainActivity : ComponentActivity() {
    private val viewModel: PulseRecViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShortcutIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeModeOption.SYSTEM -> isSystemInDarkTheme()
                ThemeModeOption.DARK -> true
                ThemeModeOption.LIGHT -> false
            }

            PulseRecTheme(
                darkTheme = darkTheme,
                accentColor = settings.accentColor
            ) {
                PulseRecRoot(viewModel = viewModel, onShareIntent = { shareIntent ->
                    startActivity(Intent.createChooser(shareIntent, "Compartilhar vídeo"))
                })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        viewModel.lockVault()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            viewModel.settings.value.volumeKeyToggle &&
            viewModel.isUnlocked.value
        ) {
            val phase = viewModel.sessionState.value.phase
            if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
                viewModel.stopRecording()
            } else {
                val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (hasCam) {
                    viewModel.startRecording()
                } else {
                    viewModel.showMessage("Conceda permissão de câmera para usar a tecla de volume.")
                }
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val action = intent?.getStringExtra(ShortcutHelper.EXTRA_QUICK_ACTION) ?: return
        val durationSec = intent.getIntExtra(ScheduleReceiver.EXTRA_DURATION_SECONDS, -1).takeIf { it > 0 }
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasCam) return

        when (action) {
            ShortcutHelper.ACTION_QUICK_START -> viewModel.startRecording(durationSec = durationSec)
            ShortcutHelper.ACTION_START_REAR -> viewModel.startRecording(CameraLensOption.REAR, durationSec)
            ShortcutHelper.ACTION_START_FRONT -> viewModel.startRecording(CameraLensOption.FRONT, durationSec)
        }
        intent.removeExtra(ShortcutHelper.EXTRA_QUICK_ACTION)
    }
}

@Composable
private fun PulseRecRoot(
    viewModel: PulseRecViewModel,
    onShareIntent: (Intent) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val storageInfo by viewModel.storageInfo.collectAsStateWithLifecycle()
    val selectedCamera by viewModel.selectedCamera.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val isVaultBusy by viewModel.isVaultBusy.collectAsStateWithLifecycle()
    val blackScreenActive by viewModel.blackScreenActive.collectAsStateWithLifecycle()

    var destination by rememberSaveable { mutableStateOf(AppDestination.RECORDER) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var isSecureScreenActive by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

    val shouldBlockScreenshots = settings.blockScreenshotsInVault &&
        ((!isUnlocked && settings.pinLockEnabled) || isSecureScreenActive)

    androidx.compose.runtime.DisposableEffect(shouldBlockScreenshots, context) {
        val window = (context as? android.app.Activity)?.window
        if (shouldBlockScreenshots) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back from secondary tabs returns to Recorder home
    BackHandler(enabled = destination != AppDestination.RECORDER && isUnlocked && !blackScreenActive) {
        destination = AppDestination.RECORDER
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camGranted = grants[Manifest.permission.CAMERA] == true
        if (camGranted) {
            viewModel.startRecording()
        } else {
            viewModel.showMessage("A permissão de câmera é obrigatória para gravar vídeos.")
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.updateSettings { it.copy(saveGpsLocation = false) }
            viewModel.showMessage("Permissão de localização negada.")
        }
    }

    val startOrStop: () -> Unit = {
        if (session.phase == RecordingPhase.RECORDING || session.phase == RecordingPhase.PAUSED) {
            viewModel.stopRecording()
        } else {
            val perms = buildList {
                add(Manifest.permission.CAMERA)
                if (!settings.muteAudio) add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            recordPermissionLauncher.launch(perms.toTypedArray())
        }
    }

    if (!isUnlocked && settings.pinLockEnabled) {
        PinLockScreen(
            title = "Pulserecc bloqueado",
            subtitle = "Digite seu PIN de 4 dígitos para acessar",
            errorText = pinError,
            onPinComplete = { code ->
                viewModel.verifyPinAndUnlock(code) { ok ->
                    pinError = if (ok) null else "PIN incorreto. Tente novamente."
                }
            }
        )
        return
    }

    val nextSchedule = remember(schedules) {
        val now = System.currentTimeMillis()
        schedules.firstOrNull { it.isEnabled && it.triggerAtMs > now }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            AppDestination.entries.forEach { tab ->
                                val selected = destination == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { destination = tab },
                                    icon = { Icon(navIcon(tab, selected), contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            AppDestination.entries.forEach { tab ->
                                val selected = destination == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { destination = tab },
                                    icon = { Icon(navIcon(tab, selected), contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (destination) {
                            AppDestination.RECORDER -> RecorderScreen(
                                settings = settings,
                                session = session,
                                selectedCamera = selectedCamera,
                                storageInfo = storageInfo,
                                recordingsCount = recordings.size,
                                nextSchedule = nextSchedule,
                                onStartStopClick = startOrStop,
                                onPauseResumeClick = viewModel::pauseOrResumeRecording,
                                onSwitchCamera = viewModel::toggleSelectedCamera,
                                onToggleFlash = viewModel::toggleFlashQuick,
                                onToggleMute = viewModel::toggleMuteQuick,
                                onTogglePreview = viewModel::togglePreviewQuick,
                                onEnterBlackScreen = { viewModel.setBlackScreenActive(true) },
                                onZoomChange = viewModel::setZoomQuick,
                                onExposureChange = viewModel::setExposureQuick,
                                onNavigateGallery = { destination = AppDestination.GALLERY },
                                onNavigateSchedule = { destination = AppDestination.SCHEDULE }
                            )

                            AppDestination.GALLERY -> GalleryScreen(
                                recordings = recordings,
                                hideGalleryGlobal = settings.hideInAppGallery,
                                vaultPinEnabled = settings.vaultSeparatePinEnabled && settings.vaultPinHash.isNotEmpty(),
                                isVaultUnlocked = isVaultUnlocked,
                                isVaultBusy = isVaultBusy,
                                onVerifyVaultPin = viewModel::verifyVaultPinAndUnlock,
                                onLockVault = viewModel::lockVault,
                                onPreparePlayback = viewModel::prepareVideoForPlayback,
                                onCleanupPlayback = viewModel::cleanupPlaybackTemp,
                                onLoadThumbnail = viewModel::loadThumbnail,
                                onSecureContentChanged = { secure -> isSecureScreenActive = secure },
                                onRefresh = viewModel::syncRecordings,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onToggleHidden = viewModel::toggleHidden,
                                onRename = viewModel::renameRecording,
                                onDelete = viewModel::deleteRecording,
                                onShare = { entity ->
                                    viewModel.prepareShareIntent(entity) { shareIntent ->
                                        shareIntent?.let(onShareIntent)
                                            ?: viewModel.showMessage("Arquivo indisponível para compartilhar.")
                                    }
                                },
                                onExportToGallery = viewModel::exportToGallery,
                                onStartRecordingNow = {
                                    destination = AppDestination.RECORDER
                                }
                            )

                            AppDestination.SCHEDULE -> ScheduleScreen(
                                schedules = schedules,
                                onSaveSchedule = viewModel::saveSchedule,
                                onToggleSchedule = viewModel::toggleSchedule,
                                onDeleteSchedule = viewModel::deleteSchedule
                            )

                            AppDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                storageInfo = storageInfo,
                                onUpdate = viewModel::updateSettings,
                                onRequestLocationPermission = {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                },
                                onSetNewPin = viewModel::saveNewPin,
                                onDisablePin = viewModel::disablePinLock,
                                onSetNewVaultPin = viewModel::saveNewVaultPin,
                                onDisableVaultPin = viewModel::disableVaultPinLock,
                                onPreviewBlackScreen = { viewModel.setBlackScreenActive(true) },
                                onMessage = viewModel::showMessage
                            )
                        }
                    }
                }
            }
        }

        if (blackScreenActive) {
            BlackScreenOverlay(
                elapsedMillis = session.elapsedMillis,
                onDoubleTapExit = { viewModel.setBlackScreenActive(false) }
            )
        }
    }
}

private fun navIcon(tab: AppDestination, selected: Boolean): ImageVector = when (tab) {
    AppDestination.RECORDER -> if (selected) Icons.Rounded.Videocam else Icons.Outlined.Videocam
    AppDestination.GALLERY -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
    AppDestination.SCHEDULE -> if (selected) Icons.Rounded.Alarm else Icons.Outlined.Alarm
    AppDestination.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
