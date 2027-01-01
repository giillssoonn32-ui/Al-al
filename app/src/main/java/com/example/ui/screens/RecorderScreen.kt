package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.local.ScheduleEntity
import com.example.data.model.CameraLensOption
import com.example.data.model.LightEnvironment
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingPhase
import com.example.data.model.RecordingSessionState
import com.example.data.model.StorageInfo
import com.example.service.RecordingService
import com.example.ui.components.PulseRecordButton
import androidx.compose.ui.platform.LocalLocale
import com.example.util.Formatters
import com.example.util.ScheduleAlarmHelper

@Composable
fun RecorderScreen(
    settings: RecorderSettings,
    session: RecordingSessionState,
    selectedCamera: CameraLensOption,
    storageInfo: StorageInfo,
    recordingsCount: Int,
    nextSchedule: ScheduleEntity?,
    onStartStopClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleFlash: () -> Unit,
    onToggleMute: () -> Unit,
    onTogglePreview: () -> Unit,
    onEnterBlackScreen: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onExposureChange: (Float) -> Unit,
    onNavigateGallery: () -> Unit,
    onNavigateSchedule: () -> Unit
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val isRecording = session.phase == RecordingPhase.RECORDING
    val isPaused = session.phase == RecordingPhase.PAUSED
    val isBusy = isRecording || isPaused
    val hasCameraPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var showAdjustSliders by remember { mutableStateOf(false) }

    val activeLens = if (isBusy) session.activeCamera else selectedCamera
    val isTorchActive = if (isBusy) session.isTorchOn else settings.flashEnabled
    val isMuted = if (isBusy) session.isMuted else settings.muteAudio

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Brand header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isRecording -> MaterialTheme.colorScheme.primary
                                    isPaused -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.tertiary
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pulserecc",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Active Profile Pill
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${settings.videoResolution.shortLabel} • ${settings.frameRate.fps}fps • ${if (activeLens == CameraLensOption.FRONT) "Frontal" else "Traseira"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Live Preview OR Studio Radar Viewfinder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (settings.previewMode && isBusy && hasCameraPerm) 4f / 3f else 16f / 10f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceContainer,
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (isRecording) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(26.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (settings.previewMode && isBusy && hasCameraPerm) {
                    LiveCameraPreviewBridge(modifier = Modifier.fillMaxSize())
                } else {
                    // Minimal studio viewfinder chrome
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        StatusBadge(phase = session.phase, segment = session.segmentNumber, isDashCam = settings.dashCamMode)
                        Spacer(modifier = Modifier.height(12.dp))
                        if (settings.showChronometer) {
                            Text(
                                text = Formatters.durationClock(session.elapsedMillis),
                                style = MaterialTheme.typography.displayLarge,
                                color = if (isRecording) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = if (isRecording) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(52.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                isRecording -> "${Formatters.bytes(session.recordedBytes)} gravados • ${if (isMuted) "Sem som" else "Com áudio"}"
                                isPaused -> "Gravação pausada • Toque para retomar"
                                !settings.previewMode -> "Prévia oculta • Pronto para gravar"
                                else -> "Toque no botão vermelho para iniciar"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (settings.autoSceneAdjustment) {
                            Spacer(modifier = Modifier.height(10.dp))
                            AutoLightPill(
                                environment = if (isBusy) session.detectedLightEnv else null,
                                appliedEv = if (isBusy) session.autoExposureAppliedEv else 0f,
                                onOverlay = false
                            )
                        }
                    }
                }

                // Top overlay chips when live preview is active
                if (settings.previewMode && isBusy && hasCameraPerm) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(phase = session.phase, segment = session.segmentNumber, isDashCam = settings.dashCamMode)
                        if (settings.showChronometer) {
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = Color.Black.copy(alpha = 0.62f)
                            ) {
                                Text(
                                    text = Formatters.durationClock(session.elapsedMillis),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (settings.autoSceneAdjustment) {
                        AutoLightPill(
                            environment = session.detectedLightEnv,
                            appliedEv = session.autoExposureAppliedEv,
                            onOverlay = true,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick studio toolbar (all 48dp+ touch targets)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickActionIcon(
                        icon = Icons.Rounded.Cameraswitch,
                        label = "Câmera",
                        active = false,
                        onClick = onSwitchCamera,
                        testTag = "quick_switch_camera"
                    )
                    QuickActionIcon(
                        icon = if (isTorchActive) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        label = "Flash",
                        active = isTorchActive,
                        onClick = onToggleFlash,
                        testTag = "quick_toggle_flash"
                    )
                    QuickActionIcon(
                        icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (isMuted) "Mudo" else "Áudio",
                        active = !isMuted,
                        onClick = onToggleMute,
                        testTag = "quick_toggle_mute"
                    )
                    QuickActionIcon(
                        icon = if (settings.previewMode) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        label = "Prévia",
                        active = settings.previewMode,
                        onClick = onTogglePreview,
                        testTag = "quick_toggle_preview"
                    )
                    QuickActionIcon(
                        icon = Icons.Rounded.Exposure,
                        label = "Ajustar",
                        active = showAdjustSliders,
                        onClick = { showAdjustSliders = !showAdjustSliders },
                        testTag = "quick_toggle_sliders"
                    )
                }
            }

            // Expandable quick Zoom & Exposure sliders
            AnimatedVisibility(visible = showAdjustSliders) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Zoom", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                String.format(locale, "%.1fx", settings.zoomRatio),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.zoomRatio,
                            onValueChange = onZoomChange,
                            valueRange = 1.0f..4.0f
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Exposure, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (settings.autoSceneAdjustment) "Ajuste fino de brilho (Auto)" else "Exposição (EV)",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                String.format(locale, "%+.1f EV", settings.exposureEv),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Slider(
                            value = settings.exposureEv,
                            onValueChange = onExposureChange,
                            valueRange = -2.0f..2.0f
                        )
                        if (settings.autoSceneAdjustment) {
                            Text(
                                text = "Brilho, balanço de brancos, ruído e anticintilação estão sendo ajustados automaticamente.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Record / Pause / Black Screen Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isBusy) {
                    FilledTonalIconButton(
                        onClick = onPauseResumeClick,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Retomar gravação" else "Pausar gravação",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                PulseRecordButton(
                    phase = session.phase,
                    onClick = onStartStopClick
                )

                if (isBusy) {
                    Spacer(modifier = Modifier.width(12.dp))
                    FilledTonalIconButton(
                        onClick = onEnterBlackScreen,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("black_screen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = "Tela preta OLED",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            if (isBusy) {
                Text(
                    text = "Toque no quadrado vermelho para encerrar e salvar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Compact Studio Dashboard Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InfoMetricCard(
                    icon = Icons.Rounded.Storage,
                    title = "Espaço livre",
                    value = Formatters.bytes(storageInfo.freeBytes),
                    caption = "App: ${Formatters.bytes(storageInfo.usedByAppBytes)}",
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = onNavigateGallery,
                    modifier = Modifier.weight(1f)
                )
                InfoMetricCard(
                    icon = Icons.Rounded.VideoLibrary,
                    title = "Vídeos salvos",
                    value = "$recordingsCount",
                    caption = if (settings.hideFromSystemGallery) "Ocultos do sistema" else "Na galeria",
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = onNavigateGallery,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InfoMetricCard(
                    icon = if (settings.dashCamMode) Icons.Rounded.DirectionsCar else Icons.Rounded.Repeat,
                    title = if (settings.dashCamMode) "Dash Cam" else "Modo Loop",
                    value = when {
                        settings.dashCamMode -> "Últimos ${settings.dashCamKeepCount}"
                        settings.loopRecording -> "Contínuo"
                        else -> "Desligado"
                    },
                    caption = if (settings.timeLimitEnabled) "Limite: ${settings.timeLimitMinutes}m" else "Sem limite",
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = onNavigateSchedule,
                    modifier = Modifier.weight(1f)
                )
                InfoMetricCard(
                    icon = Icons.Rounded.Alarm,
                    title = "Agendamento",
                    value = if (nextSchedule != null) Formatters.timePt(nextSchedule.triggerAtMs) else "Nenhum",
                    caption = if (nextSchedule != null) Formatters.countdownPt(nextSchedule.triggerAtMs) else "Toque p/ agendar",
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = onNavigateSchedule,
                    modifier = Modifier.weight(1f)
                )
            }

            // Helpful OEM screen-off stability banner when battery optimization restricts the app
            val isIgnoringBattery = remember(context) {
                context.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
            if (!isIgnoringBattery) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    onClick = { ScheduleAlarmHelper.openBatteryOptimizationSettings(context) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("battery_optimization_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatterySaver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gravar com tela apagada",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Toque para desativar restrição de bateria e evitar paradas ao bloquear a tela.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // One-tap Airplane Mode reminder/shortcut (reflects live read-only state)
            val isAirplaneOn = remember(context, session.phase) {
                ScheduleAlarmHelper.isAirplaneModeOn(context)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                onClick = { ScheduleAlarmHelper.openAirplaneModeSettings(context) },
                shape = RoundedCornerShape(16.dp),
                color = if (isAirplaneOn) MaterialTheme.colorScheme.tertiaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("airplane_mode_shortcut_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AirplanemodeActive,
                        contentDescription = null,
                        tint = if (isAirplaneOn) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAirplaneOn) "Modo avião ativado" else "Evitar chamadas e alertas",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isAirplaneOn) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isAirplaneOn) "Rede isolada — gravação protegida"
                            else "Toque para abrir o Modo Avião antes de gravar",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAirplaneOn) MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusBadge(phase: RecordingPhase, segment: Int, isDashCam: Boolean) {
    val blinkTransition = rememberInfiniteTransition(label = "blink")
    val dotAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "dot_alpha"
    )
    val label = when (phase) {
        RecordingPhase.RECORDING -> if (isDashCam) "DASH • P$segment" else "GRAVANDO"
        RecordingPhase.PAUSED -> "PAUSADO"
        RecordingPhase.STOPPING -> "SALVANDO..."
        RecordingPhase.IDLE -> "PRONTO"
    }
    val color = when (phase) {
        RecordingPhase.RECORDING -> MaterialTheme.colorScheme.primary
        RecordingPhase.PAUSED -> MaterialTheme.colorScheme.secondary
        RecordingPhase.STOPPING -> MaterialTheme.colorScheme.onSurfaceVariant
        RecordingPhase.IDLE -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(if (phase == RecordingPhase.RECORDING) dotAlpha else 1f)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AutoLightPill(
    environment: LightEnvironment?,
    appliedEv: Float,
    onOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val icon = when (environment) {
        LightEnvironment.BRIGHT -> Icons.Rounded.WbSunny
        LightEnvironment.LOW_LIGHT -> Icons.Rounded.BrightnessMedium
        LightEnvironment.DARK -> Icons.Rounded.NightsStay
        LightEnvironment.BALANCED, null -> Icons.Rounded.AutoAwesome
    }
    val locale = LocalLocale.current.platformLocale
    val text = if (environment == null) {
        "Luz Auto ativa"
    } else {
        val evPart = if (kotlin.math.abs(appliedEv) >= 0.05f) {
            String.format(locale, " • %+.1f EV", appliedEv)
        } else {
            ""
        }
        "Auto: ${environment.label}$evPart"
    }
    val bg = if (onOverlay) Color.Black.copy(alpha = 0.62f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (onOverlay) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = bg,
        modifier = modifier.testTag("auto_light_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

@Composable
private fun QuickActionIcon(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InfoMetricCard(
    icon: ImageVector,
    title: String,
    value: String,
    caption: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LiveCameraPreviewBridge(modifier: Modifier = Modifier) {
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(previewViewRef) {
        val view = previewViewRef
        if (view != null) {
            RecordingService.previewSurfaceProviderFlow.value = view.surfaceProvider
        }
        onDispose {
            RecordingService.previewSurfaceProviderFlow.value = null
        }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                previewViewRef = this
            }
        },
        modifier = modifier
    )
}
