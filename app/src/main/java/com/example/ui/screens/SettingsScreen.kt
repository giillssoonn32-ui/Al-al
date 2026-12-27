package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Deblur
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccentColorOption
import com.example.data.model.AudioBitrateOption
import com.example.data.model.AudioSampleRateOption
import com.example.data.model.AudioSourceOption
import com.example.data.model.AutofocusOption
import com.example.data.model.CameraApiOption
import com.example.data.model.CameraLensOption
import com.example.data.model.ColorEffectOption
import com.example.data.model.FrameRateOption
import com.example.data.model.NoiseReductionOption
import com.example.data.model.OrientationOption
import com.example.data.model.RecorderSettings
import com.example.data.model.ResolutionOption
import com.example.data.model.StorageInfo
import com.example.data.model.ThemeModeOption
import com.example.BuildConfig
import com.example.data.model.UpdateChannelOption
import com.example.data.model.VideoBitrateOption
import com.example.data.model.VideoCodecOption
import com.example.data.model.WhiteBalanceOption
import com.example.ui.components.OptionPickerDialog
import com.example.ui.components.PinLockScreen
import com.example.ui.components.SettingSectionHeader
import com.example.ui.components.SettingSliderRow
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.SettingValueRow
import com.example.ui.components.SettingsDivider
import com.example.util.ScheduleAlarmHelper
import com.example.util.ShortcutHelper
import com.example.util.UpdateCheckResult
import com.example.util.UpdateChecker
import com.example.widget.FlashlightWidgetProvider
import com.example.widget.FrontCameraWidgetProvider
import com.example.widget.QuickRecordWidgetProvider
import com.example.widget.RearCameraWidgetProvider
import androidx.compose.ui.platform.LocalLocale
import com.example.widget.WidgetPinHelper
import kotlinx.coroutines.launch

private enum class ActiveDialog {
    NONE, CAMERA_API, DEFAULT_CAMERA, AUTOFOCUS, NOISE_REDUCTION, WHITE_BALANCE, COLOR_EFFECT,
    ORIENTATION, RESOLUTION, FRAME_RATE, VIDEO_BITRATE, VIDEO_CODEC, AUDIO_SOURCE,
    AUDIO_BITRATE, AUDIO_SAMPLE_RATE, THEME, ACCENT_COLOR, FILE_PREFIX, FILE_PATTERN, NOTIF_CUSTOM,
    TIME_LIMIT, MAX_FILE_SIZE, DASH_CAM_COUNT, SET_PIN, SET_VAULT_PIN, UPDATE_CHANNEL, GITHUB_REPO
}

@Composable
fun SettingsScreen(
    settings: RecorderSettings,
    storageInfo: StorageInfo,
    onUpdate: ((RecorderSettings) -> RecorderSettings) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onSetNewPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetNewVaultPin: (String) -> Unit,
    onDisableVaultPin: () -> Unit,
    onPreviewBlackScreen: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf(ActiveDialog.NONE) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    fun matches(vararg words: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return words.any { it.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
            ) {
                Text("Configurações", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar ajuste (ex: Dash Cam, PIN, 4K...)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Limpar busca")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Visualização e Câmera
                if (matches("camera", "câmera", "preview", "prévia", "flash", "zoom", "exposição", "foco", "estabilização", "visão noturna", "cronômetro", "tela preta", "luz", "brilho", "automático", "automatico", "ambiente", "escuro", "cintilação", "fps")) {
                    item {
                        SettingSectionHeader("Visualização e Câmera")
                        SettingsGroupCard {
                            if (matches("luz", "brilho", "automático", "automatico", "ambiente", "exposição", "escuro")) {
                                SettingSwitchRow(
                                    Icons.Rounded.AutoAwesome,
                                    "Ajuste automático de luz",
                                    "Detecta ambientes claros, normais ou escuros e ajusta brilho, branco e nitidez em tempo real",
                                    settings.autoSceneAdjustment,
                                    { v -> onUpdate { it.copy(autoSceneAdjustment = v) } },
                                    testTag = "setting_auto_scene_switch"
                                )
                                SettingsDivider()
                            }
                            if (settings.autoSceneAdjustment && matches("fps", "pouca luz", "escuro", "luz", "automático", "quadros")) {
                                SettingSwitchRow(
                                    Icons.Rounded.Speed,
                                    "FPS adaptativo no escuro",
                                    "Permite reduzir quadros em locais escuros (quando FPS está em Padrão) para capturar mais luz",
                                    settings.autoLowLightFps,
                                    { v -> onUpdate { it.copy(autoLowLightFps = v) } },
                                    testTag = "setting_auto_lowlight_fps_switch"
                                )
                                SettingsDivider()
                            }
                            if (settings.autoSceneAdjustment && matches("cintilação", "cintilacao", "led", "lâmpada", "luz", "50", "60")) {
                                SettingSwitchRow(
                                    Icons.Rounded.Deblur,
                                    "Anticintilação (50/60 Hz)",
                                    "Elimina faixas e piscadas sob luz fluorescente ou LED",
                                    settings.autoAntiBanding,
                                    { v -> onUpdate { it.copy(autoAntiBanding = v) } },
                                    testTag = "setting_auto_antibanding_switch"
                                )
                                SettingsDivider()
                            }
                            if (settings.autoSceneAdjustment && matches("flash", "lanterna", "escuro", "noite", "luz")) {
                                SettingSwitchRow(
                                    Icons.Rounded.FlashOn,
                                    "Flash automático no escuro",
                                    "Opcional: liga o LED traseiro apenas quando o ambiente ficar muito escuro",
                                    settings.autoTorchInDark,
                                    { v -> onUpdate { it.copy(autoTorchInDark = v) } },
                                    testTag = "setting_auto_torch_dark_switch"
                                )
                                SettingsDivider()
                            }
                            if (matches("api", "camera2")) {
                                SettingValueRow(Icons.Rounded.Camera, "API de câmera", settings.cameraApi.label, "Use Camera2/CameraX para mais controles", onClick = { dialog = ActiveDialog.CAMERA_API })
                                SettingsDivider()
                            }
                            if (matches("câmera", "frontal", "traseira")) {
                                SettingValueRow(Icons.Rounded.Videocam, "Câmera padrão", settings.defaultCamera.label, onClick = { dialog = ActiveDialog.DEFAULT_CAMERA })
                                SettingsDivider()
                            }
                            if (matches("macro", "lente")) {
                                SettingSwitchRow(Icons.Rounded.Tune, "Correção de lente macro", "Ajuda a evitar troca indevida na câmera traseira", settings.macroLensFix, { v -> onUpdate { it.copy(macroLensFix = v) } })
                                SettingsDivider()
                            }
                            if (matches("flash", "lanterna")) {
                                SettingSwitchRow(Icons.Rounded.FlashOn, "Flash durante a gravação", "Ativa o LED automaticamente ao iniciar", settings.flashEnabled, { v -> onUpdate { it.copy(flashEnabled = v) } })
                                SettingsDivider()
                            }
                            if (matches("autofoco", "foco")) {
                                SettingValueRow(Icons.Rounded.CenterFocusStrong, "Modo de autofoco", settings.autofocusMode.label, onClick = { dialog = ActiveDialog.AUTOFOCUS })
                                SettingsDivider()
                            }
                            if (matches("ruído", "reducao")) {
                                SettingValueRow(Icons.Rounded.HighQuality, "Redução de ruído", settings.noiseReduction.label, onClick = { dialog = ActiveDialog.NOISE_REDUCTION })
                                SettingsDivider()
                            }
                            if (matches("estabilização", "estabilizacao")) {
                                SettingSwitchRow(Icons.Rounded.VideoSettings, "Estabilização de vídeo", "Reduz tremores ao gravar em movimento", settings.videoStabilization, { v -> onUpdate { it.copy(videoStabilization = v) } })
                                SettingsDivider()
                            }
                            if (matches("prévia", "preview", "exibir")) {
                                SettingSwitchRow(Icons.Rounded.Visibility, "Modo Prévia", "Exibir imagem da câmera enquanto grava", settings.previewMode, { v -> onUpdate { it.copy(previewMode = v) } }, testTag = "setting_preview_switch")
                                SettingsDivider()
                            }
                            if (matches("cronômetro", "timer")) {
                                SettingSwitchRow(Icons.Rounded.Timer, "Mostrar cronômetro", "Exibe o tempo decorrido na tela inicial", settings.showChronometer, { v -> onUpdate { it.copy(showChronometer = v) } })
                                SettingsDivider()
                            }
                            if (matches("zoom")) {
                                SettingSliderRow(
                                    icon = Icons.Rounded.ZoomIn,
                                    title = "Zoom padrão",
                                    valueLabel = String.format(locale, "%.1fx", settings.zoomRatio),
                                    value = settings.zoomRatio,
                                    valueRange = 1.0f..4.0f,
                                    onValueChange = { v -> onUpdate { it.copy(zoomRatio = v) } }
                                )
                                SettingsDivider()
                            }
                            if (matches("balanço", "brancos")) {
                                SettingValueRow(Icons.Rounded.WbSunny, "Balanço de brancos", settings.whiteBalance.label, onClick = { dialog = ActiveDialog.WHITE_BALANCE })
                                SettingsDivider()
                            }
                            if (matches("efeito", "cor")) {
                                SettingValueRow(Icons.Rounded.FilterBAndW, "Efeito de cor", settings.colorEffect.label, onClick = { dialog = ActiveDialog.COLOR_EFFECT })
                                SettingsDivider()
                            }
                            if (matches("visão noturna", "noite", "baixa luz")) {
                                SettingSwitchRow(Icons.Rounded.NightsStay, "Visão Noturna", "Otimiza ganho em ambientes com pouca luz", settings.nightVision, { v -> onUpdate { it.copy(nightVision = v) } })
                                SettingsDivider()
                            }
                            if (matches("exposição", "claridade", "ev")) {
                                SettingSliderRow(
                                    icon = Icons.Rounded.Exposure,
                                    title = "Exposição (EV)",
                                    valueLabel = String.format(locale, "%+.1f", settings.exposureEv),
                                    value = settings.exposureEv,
                                    valueRange = -2.0f..2.0f,
                                    onValueChange = { v -> onUpdate { it.copy(exposureEv = v) } }
                                )
                                SettingsDivider()
                            }
                            if (matches("tela preta", "congelamento", "oled")) {
                                SettingSwitchRow(Icons.Rounded.DarkMode, "Tela preta anti-congelamento", "Mantém a gravação estável com tela OLED apagada. Toque duas vezes para voltar.", settings.antiFreezeBlackScreen, { v -> onUpdate { it.copy(antiFreezeBlackScreen = v) } })
                            }
                        }
                    }
                }

                // 2. Vídeo e Áudio
                if (matches("vídeo", "video", "resolução", "4k", "1080", "fps", "quadros", "bits", "codec", "áudio", "audio", "som", "mudo", "nome", "prefixo", "gps", "orientação")) {
                    item {
                        SettingSectionHeader("Vídeo e Áudio")
                        SettingsGroupCard {
                            SettingValueRow(Icons.Rounded.TextFields, "Formato do nome", settings.fileNamePattern, "Padrão de data/hora do arquivo", onClick = { dialog = ActiveDialog.FILE_PATTERN })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.TextFields, "Prefixo de salvamento", settings.filePrefix.ifBlank { "(nenhum)" }, onClick = { dialog = ActiveDialog.FILE_PREFIX })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.LocationOn, "Salvar localização GPS", "Registra coordenadas aproximadas nos metadados", settings.saveGpsLocation, { v ->
                                onUpdate { it.copy(saveGpsLocation = v) }
                                if (v) onRequestLocationPermission()
                            })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.ScreenRotation, "Orientação do vídeo", settings.videoOrientation.label, onClick = { dialog = ActiveDialog.ORIENTATION })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.HighQuality, "Resolução do vídeo", settings.videoResolution.label, onClick = { dialog = ActiveDialog.RESOLUTION }, testTag = "setting_resolution")
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Tune, "Corrigir proporção", "Ative se o vídeo parecer esticado ou estreito", settings.fixAspectRatio, { v -> onUpdate { it.copy(fixAspectRatio = v) } })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Speed, "Taxa de quadros", settings.frameRate.label, onClick = { dialog = ActiveDialog.FRAME_RATE })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.VideoSettings, "Taxa de bits de vídeo", settings.videoBitrate.label, onClick = { dialog = ActiveDialog.VIDEO_BITRATE })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Settings, "Codificador de vídeo", settings.videoCodec.label, onClick = { dialog = ActiveDialog.VIDEO_CODEC })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Mic, "Origem do áudio", settings.audioSource.label, onClick = { dialog = ActiveDialog.AUDIO_SOURCE })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.GraphicEq, "Taxa de bits de áudio", settings.audioBitrate.label, onClick = { dialog = ActiveDialog.AUDIO_BITRATE })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.GraphicEq, "Amostragem de áudio", settings.audioSampleRate.label, onClick = { dialog = ActiveDialog.AUDIO_SAMPLE_RATE })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.MicOff, "Sem Som (mudo)", "Não grava áudio para reduzir o tamanho do arquivo", settings.muteAudio, { v -> onUpdate { it.copy(muteAudio = v) } })
                        }
                    }
                }

                // 3. Repetir Gravação & Dash Cam
                if (matches("repetir", "loop", "dash", "cam", "limite", "tamanho", "tempo")) {
                    item {
                        SettingSectionHeader("Repetir Gravação e Dash Cam")
                        SettingsGroupCard {
                            SettingSwitchRow(Icons.Rounded.Timer, "Tempo limite (${settings.timeLimitMinutes}m ${settings.timeLimitSeconds}s)", "Divide ou encerra o vídeo ao atingir o limite", settings.timeLimitEnabled, { v -> onUpdate { it.copy(timeLimitEnabled = v) } })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Timer, "Definir tempo limite", "${settings.timeLimitMinutes} min ${settings.timeLimitSeconds} s", onClick = { dialog = ActiveDialog.TIME_LIMIT })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Storage, "Tamanho máximo (${settings.maxFileSizeMb} MB)", "Evita arquivos gigantes acima do limite do sistema", settings.maxFileSizeEnabled, { v -> onUpdate { it.copy(maxFileSizeEnabled = v) } })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Storage, "Definir tamanho máximo", "${settings.maxFileSizeMb} MB", onClick = { dialog = ActiveDialog.MAX_FILE_SIZE })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Repeat, "Repetir gravação (sem limite)", "Inicia novo segmento ao atingir o tempo ou tamanho", settings.loopRecording, { v -> onUpdate { it.copy(loopRecording = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Build, "Correção de repetição", "Usa reinício seguro ao atingir o tamanho máximo", settings.loopFixMode, { v -> onUpdate { it.copy(loopFixMode = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.DirectionsCar, "Modo Dash Cam", "Mantém apenas os últimos ${settings.dashCamKeepCount} clipes (exceto favoritos)", settings.dashCamMode, { v -> onUpdate { it.copy(dashCamMode = v) } }, testTag = "setting_dashcam_switch")
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.DirectionsCar, "Clipes mantidos na Dash Cam", "${settings.dashCamKeepCount} vídeos", onClick = { dialog = ActiveDialog.DASH_CAM_COUNT })
                        }
                    }
                }

                // 4. Geral e Notificações
                if (matches("geral", "notificação", "vibrar", "não perturbe", "som", "obturador", "pausar", "pasta", "bateria", "volume", "título")) {
                    item {
                        SettingSectionHeader("Geral e Notificações")
                        SettingsGroupCard {
                            SettingSwitchRow(Icons.Rounded.NotificationsActive, "Aviso de gravação concluída", "Notifica quando o vídeo terminar de salvar", settings.notifyOnComplete, { v -> onUpdate { it.copy(notifyOnComplete = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Vibration, "Vibrar ao iniciar", null, settings.vibrateOnStart, { v -> onUpdate { it.copy(vibrateOnStart = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Vibration, "Vibrar ao parar", null, settings.vibrateOnStop, { v -> onUpdate { it.copy(vibrateOnStop = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.DoNotDisturbOn, "Silêncio Total (Não Perturbe)", "Silencia chamadas, notificações e vibrações enquanto grava e restaura ao parar", settings.enableDndWhileRecording, { v ->
                                onUpdate { it.copy(enableDndWhileRecording = v) }
                                if (v) ScheduleAlarmHelper.openDndPolicySettings(context)
                            })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.MusicNote, "Som de captura", "Reproduz som ao iniciar e encerrar", settings.shutterSound, { v -> onUpdate { it.copy(shutterSound = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.PauseCircle, "Pausar/Retomar na notificação", "Exibe controles rápidos na barra", settings.showPauseResumeInNotification, { v -> onUpdate { it.copy(showPauseResumeInNotification = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.FlashOn, "Botão Flash na notificação", null, settings.showTorchInNotification, { v -> onUpdate { it.copy(showTorchInNotification = v) } })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Folder, "Pasta de salvamento", storageInfo.storagePath.ifBlank { "Movies/Pulserecc" }, "Armazenamento privado do app (sem permissões invasivas)", onClick = { onMessage("Os vídeos ficam salvos em: ${storageInfo.storagePath}") })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.BatterySaver, "Ignorar otimizações de bateria", "Evita que o sistema encerre a gravação", onClick = { ScheduleAlarmHelper.openBatteryOptimizationSettings(context) })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.VolumeUp, "Tecla de volume inicia/para", "Pressione Vol+ ou Vol- com o app aberto", settings.volumeKeyToggle, { v -> onUpdate { it.copy(volumeKeyToggle = v) } })
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Notifications, "Customizar notificação", settings.notificationTitle, "Define título e subtítulo exibidos enquanto grava", onClick = { dialog = ActiveDialog.NOTIF_CUSTOM })
                        }
                    }
                }

                // 5. Atalhos Rápidos
                if (matches("atalho", "shortcut", "widget", "traseira", "frontal", "rápido")) {
                    item {
                        SettingSectionHeader("Atalhos na Tela Inicial")
                        SettingsGroupCard {
                            SettingValueRow(
                                icon = Icons.Rounded.PushPin,
                                title = "Criar atalho: Gravação Rápida",
                                valueText = "Adicionar ícone ao launcher",
                                accentTint = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    val ok = ShortcutHelper.requestPinShortcut(
                                        context,
                                        "pin_quick",
                                        "Pulserecc Rápido",
                                        "Iniciar gravação rápida",
                                        ShortcutHelper.ACTION_QUICK_START
                                    )
                                    onMessage(if (ok) "Solicitação enviada para a tela inicial" else "Seu launcher não suporta atalhos fixados")
                                }
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.PushPin,
                                title = "Criar atalho: Câmera Traseira",
                                valueText = "Inicia direto pela lente traseira",
                                accentTint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    val ok = ShortcutHelper.requestPinShortcut(
                                        context,
                                        "pin_rear",
                                        "Traseira",
                                        "Gravar câmera traseira",
                                        ShortcutHelper.ACTION_START_REAR
                                    )
                                    onMessage(if (ok) "Atalho da câmera traseira solicitado" else "Seu launcher não suporta atalhos fixados")
                                }
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.PushPin,
                                title = "Criar atalho: Câmera Frontal",
                                valueText = "Inicia direto pela lente frontal",
                                accentTint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    val ok = ShortcutHelper.requestPinShortcut(
                                        context,
                                        "pin_front",
                                        "Frontal",
                                        "Gravar câmera frontal",
                                        ShortcutHelper.ACTION_START_FRONT
                                    )
                                    onMessage(if (ok) "Atalho da câmera frontal solicitado" else "Seu launcher não suporta atalhos fixados")
                                }
                            )
                        }
                    }
                }

                // 5b. Widgets da Tela Inicial
                if (matches("widget", "lanterna", "flash", "traseira", "frontal", "atalho")) {
                    item {
                        SettingSectionHeader("Widgets da Tela Inicial")
                        SettingsGroupCard {
                            SettingValueRow(
                                icon = Icons.Rounded.Videocam,
                                title = "Widget: Gravar rápido",
                                valueText = "Adicionar à tela inicial",
                                accentTint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    val ok = WidgetPinHelper.requestPin(context, QuickRecordWidgetProvider::class.java)
                                    onMessage(if (ok) "Solicitação do widget enviada" else "Adicione manualmente pela área de widgets do launcher")
                                },
                                testTag = "widget_pin_quick"
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.Camera,
                                title = "Widget: Câmera traseira",
                                valueText = "Adicionar à tela inicial",
                                accentTint = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    val ok = WidgetPinHelper.requestPin(context, RearCameraWidgetProvider::class.java)
                                    onMessage(if (ok) "Widget de câmera traseira solicitado" else "Adicione manualmente pela área de widgets do launcher")
                                },
                                testTag = "widget_pin_rear"
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.Videocam,
                                title = "Widget: Câmera frontal",
                                valueText = "Adicionar à tela inicial",
                                accentTint = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    val ok = WidgetPinHelper.requestPin(context, FrontCameraWidgetProvider::class.java)
                                    onMessage(if (ok) "Widget de câmera frontal solicitado" else "Adicione manualmente pela área de widgets do launcher")
                                },
                                testTag = "widget_pin_front"
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.FlashOn,
                                title = "Widget: Lanterna rápida",
                                valueText = "Liga/desliga o LED direto pela tela inicial",
                                onClick = {
                                    val ok = WidgetPinHelper.requestPin(context, FlashlightWidgetProvider::class.java)
                                    onMessage(if (ok) "Widget de lanterna solicitado" else "Adicione manualmente pela área de widgets do launcher")
                                },
                                testTag = "widget_pin_flash"
                            )
                        }
                    }
                }

                // 6. Segurança e Privacidade
                if (matches("segurança", "privacidade", "senha", "pin", "ocultar", "galeria", "cofre", "criptografia", "aes", "print")) {
                    item {
                        SettingSectionHeader("Segurança e Privacidade")
                        SettingsGroupCard {
                            SettingSwitchRow(
                                icon = Icons.Rounded.Security,
                                title = "Criptografar vídeos ocultos (AES-256)",
                                subtitle = "Protege arquivos da pasta Ocultos com chave do aparelho",
                                checked = settings.encryptHiddenVideos,
                                onCheckedChange = { v -> onUpdate { it.copy(encryptHiddenVideos = v) } },
                                testTag = "setting_encrypt_hidden"
                            )
                            SettingsDivider()
                            SettingSwitchRow(
                                icon = Icons.Rounded.VisibilityOff,
                                title = "Auto-ocultar novas gravações",
                                subtitle = "Salva todo novo vídeo direto no cofre Ocultos",
                                checked = settings.autoHideNewRecordings,
                                onCheckedChange = { v -> onUpdate { it.copy(autoHideNewRecordings = v) } },
                                testTag = "setting_auto_hide_new"
                            )
                            SettingsDivider()
                            SettingSwitchRow(
                                icon = Icons.Rounded.Lock,
                                title = "Bloquear print no cofre",
                                subtitle = "Impede capturas de tela e miniatura nos apps recentes",
                                checked = settings.blockScreenshotsInVault,
                                onCheckedChange = { v -> onUpdate { it.copy(blockScreenshotsInVault = v) } },
                                testTag = "setting_block_screenshots"
                            )
                            SettingsDivider()
                            SettingSwitchRow(
                                icon = Icons.Rounded.Pin,
                                title = "PIN separado para Ocultos",
                                subtitle = "Pede senha própria ao abrir a pasta Ocultos",
                                checked = settings.vaultSeparatePinEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        dialog = ActiveDialog.SET_VAULT_PIN
                                    } else {
                                        onDisableVaultPin()
                                    }
                                },
                                testTag = "setting_vault_pin_switch"
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.Pin,
                                title = if (settings.vaultPinHash.isNotEmpty()) "Alterar PIN da pasta Ocultos" else "Definir PIN da pasta Ocultos",
                                valueText = if (settings.vaultSeparatePinEnabled) "Cofre protegido (SHA-256)" else "Não configurado",
                                onClick = { dialog = ActiveDialog.SET_VAULT_PIN },
                                testTag = "setting_vault_pin_value"
                            )
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.VisibilityOff, "Ocultar vídeo na galeria", "Esconde os clipes na aba Vídeos do app", settings.hideInAppGallery, { v -> onUpdate { it.copy(hideInAppGallery = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.VisibilityOff, "Ocultar vídeo do sistema", "Cria arquivo .nomedia na pasta de gravações", settings.hideFromSystemGallery, { v -> onUpdate { it.copy(hideFromSystemGallery = v) } })
                            SettingsDivider()
                            SettingSwitchRow(Icons.Rounded.Lock, "Verificar usuário ao abrir o app", "Protege todo o app com senha numérica", settings.pinLockEnabled, { enable ->
                                if (enable) {
                                    dialog = ActiveDialog.SET_PIN
                                } else {
                                    onDisablePin()
                                }
                            }, testTag = "setting_pin_switch")
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.Pin,
                                title = if (settings.pinHash.isNotEmpty()) "Alterar PIN do app" else "Definir PIN do app (4 dígitos)",
                                valueText = if (settings.pinLockEnabled) "Protegido com criptografia SHA-256" else "Não configurado",
                                onClick = { dialog = ActiveDialog.SET_PIN }
                            )
                        }
                    }
                }

                // 7. Aparência e Idioma
                if (matches("tema", "escuro", "claro", "noturno", "cor", "verde", "esmeralda", "carmim", "azul", "idioma", "português", "descanso", "teste")) {
                    item {
                        SettingSectionHeader("Aparência e Idioma")
                        SettingsGroupCard {
                            SettingValueRow(Icons.Rounded.Brightness4, "Tema / Modo Noturno", settings.themeMode.label, onClick = { dialog = ActiveDialog.THEME }, testTag = "setting_theme")
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Tune, "Cor de destaque do app", settings.accentColor.label, "Aplica ao visual interno do Pulserecc (ex.: Verde Esmeralda)", onClick = { dialog = ActiveDialog.ACCENT_COLOR }, testTag = "setting_accent_color")
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.DarkMode,
                                title = "Testar tela de descanso OLED",
                                valueText = "Visualizar agora",
                                subtitle = "Abre a tela escura interna do app (toque duas vezes para sair)",
                                onClick = onPreviewBlackScreen,
                                testTag = "setting_preview_oled"
                            )
                            SettingsDivider()
                            SettingValueRow(Icons.Rounded.Language, "Idioma", "Português (Brasil)", "Interface nativa em PT-BR", onClick = { onMessage("Idioma atual: Português (Brasil)") })
                        }
                    }
                }

                // 8. Sobre e Atualizações
                if (matches("atualizar", "atualização", "update", "versão", "github", "play", "sobre", "android")) {
                    item {
                        SettingSectionHeader("Sobre e Atualizações")
                        SettingsGroupCard {
                            SettingValueRow(
                                icon = Icons.Rounded.Info,
                                title = "Versão instalada",
                                valueText = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                subtitle = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                                onClick = { onMessage("Pulserecc v${BuildConfig.VERSION_NAME} • Compatível com Android ${Build.VERSION.RELEASE}") },
                                testTag = "setting_app_version"
                            )
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.SystemUpdate,
                                title = "Canal de atualização",
                                valueText = settings.updateChannel.label,
                                subtitle = "Escolha entre GitHub Releases ou Google Play",
                                onClick = { dialog = ActiveDialog.UPDATE_CHANNEL },
                                testTag = "setting_update_channel"
                            )
                            if (settings.updateChannel == UpdateChannelOption.GITHUB) {
                                SettingsDivider()
                                SettingValueRow(
                                    icon = Icons.Rounded.Info,
                                    title = "Repositório GitHub",
                                    valueText = settings.githubRepoSlug.ifBlank { "Toque para configurar" },
                                    subtitle = "Formato: usuario/repositorio",
                                    onClick = { dialog = ActiveDialog.GITHUB_REPO },
                                    testTag = "setting_github_repo"
                                )
                            }
                            SettingsDivider()
                            SettingValueRow(
                                icon = Icons.Rounded.SystemUpdate,
                                title = if (checkingUpdates) "Verificando..." else "Verificar atualizações",
                                valueText = if (checkingUpdates) "Aguarde" else "Checar agora",
                                subtitle = if (settings.updateChannel == UpdateChannelOption.GITHUB) {
                                    "Consulta a última versão no GitHub Releases"
                                } else {
                                    "Abre a página do Pulserecc no Google Play"
                                },
                                accentTint = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    if (checkingUpdates) return@SettingValueRow
                                    if (settings.updateChannel == UpdateChannelOption.PLAY_STORE) {
                                        UpdateChecker.openPlayStore(context)
                                    } else {
                                        val slug = settings.githubRepoSlug.trim()
                                        if (slug.isEmpty()) {
                                            dialog = ActiveDialog.GITHUB_REPO
                                        } else {
                                            checkingUpdates = true
                                            scope.launch {
                                                val res = UpdateChecker.checkGitHubRelease(slug, BuildConfig.VERSION_NAME)
                                                checkingUpdates = false
                                                updateResult = res
                                            }
                                        }
                                    }
                                },
                                testTag = "setting_check_updates"
                            )
                            if (settings.updateChannel == UpdateChannelOption.GITHUB &&
                                UpdateChecker.isValidRepoSlug(settings.githubRepoSlug)
                            ) {
                                SettingsDivider()
                                SettingValueRow(
                                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                    title = "Abrir Lançamentos no navegador",
                                    valueText = "GitHub",
                                    subtitle = "Abre a página oficial de downloads do projeto",
                                    onClick = {
                                        val ok = UpdateChecker.openGitHubReleases(context, settings.githubRepoSlug)
                                        if (!ok) onMessage("Repositório GitHub inválido.")
                                    },
                                    testTag = "setting_open_releases"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Option Picker & Input Dialogs
    when (dialog) {
        ActiveDialog.CAMERA_API -> OptionPickerDialog("API de câmera", CameraApiOption.entries, settings.cameraApi, { it.label }, { v -> onUpdate { it.copy(cameraApi = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.DEFAULT_CAMERA -> OptionPickerDialog("Câmera padrão", CameraLensOption.entries, settings.defaultCamera, { it.label }, { v -> onUpdate { it.copy(defaultCamera = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.AUTOFOCUS -> OptionPickerDialog("Modo de autofoco", AutofocusOption.entries, settings.autofocusMode, { it.label }, { v -> onUpdate { it.copy(autofocusMode = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.NOISE_REDUCTION -> OptionPickerDialog("Redução de ruído", NoiseReductionOption.entries, settings.noiseReduction, { it.label }, { v -> onUpdate { it.copy(noiseReduction = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.WHITE_BALANCE -> OptionPickerDialog("Balanço de brancos", WhiteBalanceOption.entries, settings.whiteBalance, { it.label }, { v -> onUpdate { it.copy(whiteBalance = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.COLOR_EFFECT -> OptionPickerDialog("Efeito de cor", ColorEffectOption.entries, settings.colorEffect, { it.label }, { v -> onUpdate { it.copy(colorEffect = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.ORIENTATION -> OptionPickerDialog("Orientação do vídeo", OrientationOption.entries, settings.videoOrientation, { it.label }, { v -> onUpdate { it.copy(videoOrientation = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.RESOLUTION -> OptionPickerDialog("Resolução do vídeo", ResolutionOption.entries, settings.videoResolution, { it.label }, { v -> onUpdate { it.copy(videoResolution = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.FRAME_RATE -> OptionPickerDialog("Taxa de quadros", FrameRateOption.entries, settings.frameRate, { it.label }, { v -> onUpdate { it.copy(frameRate = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.VIDEO_BITRATE -> OptionPickerDialog("Taxa de bits de vídeo", VideoBitrateOption.entries, settings.videoBitrate, { it.label }, { v -> onUpdate { it.copy(videoBitrate = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.VIDEO_CODEC -> OptionPickerDialog("Codificador de vídeo", VideoCodecOption.entries, settings.videoCodec, { it.label }, { v -> onUpdate { it.copy(videoCodec = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.AUDIO_SOURCE -> OptionPickerDialog("Origem do áudio", AudioSourceOption.entries, settings.audioSource, { it.label }, { v -> onUpdate { it.copy(audioSource = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.AUDIO_BITRATE -> OptionPickerDialog("Taxa de bits de áudio", AudioBitrateOption.entries, settings.audioBitrate, { it.label }, { v -> onUpdate { it.copy(audioBitrate = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.AUDIO_SAMPLE_RATE -> OptionPickerDialog("Amostragem de áudio", AudioSampleRateOption.entries, settings.audioSampleRate, { it.label }, { v -> onUpdate { it.copy(audioSampleRate = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.THEME -> OptionPickerDialog("Tema do aplicativo", ThemeModeOption.entries, settings.themeMode, { it.label }, { v -> onUpdate { it.copy(themeMode = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.ACCENT_COLOR -> OptionPickerDialog("Cor de destaque", AccentColorOption.entries, settings.accentColor, { it.label }, { v -> onUpdate { it.copy(accentColor = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.FILE_PREFIX -> SimpleTextDialog("Prefixo dos arquivos", settings.filePrefix, "Ex: PR, DASH, AULA", { v -> onUpdate { it.copy(filePrefix = v) } }) { dialog = ActiveDialog.NONE }
        ActiveDialog.FILE_PATTERN -> OptionPickerDialog(
            "Formato do nome",
            listOf("yyyy_MM_dd_HH_mm_ss", "dd-MM-yyyy_HH-mm", "yyyyMMdd_HHmmss"),
            settings.fileNamePattern,
            { it },
            { v -> onUpdate { it.copy(fileNamePattern = v) } }
        ) { dialog = ActiveDialog.NONE }
        ActiveDialog.NOTIF_CUSTOM -> {
            var title by remember { mutableStateOf(settings.notificationTitle) }
            var sub by remember { mutableStateOf(settings.notificationSubtitle) }
            AlertDialog(
                onDismissRequest = { dialog = ActiveDialog.NONE },
                title = { Text("Customizar notificação") },
                text = {
                    Column {
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(value = sub, onValueChange = { sub = it }, label = { Text("Subtítulo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdate { it.copy(notificationTitle = title, notificationSubtitle = sub) }
                        dialog = ActiveDialog.NONE
                    }) { Text("Salvar") }
                },
                dismissButton = { TextButton(onClick = { dialog = ActiveDialog.NONE }) { Text("Cancelar") } }
            )
        }
        ActiveDialog.TIME_LIMIT -> OptionPickerDialog(
            "Tempo limite por vídeo",
            listOf(1, 5, 10, 15, 30, 60),
            settings.timeLimitMinutes,
            { "$it minutos" },
            { v -> onUpdate { it.copy(timeLimitMinutes = v, timeLimitSeconds = 0) } }
        ) { dialog = ActiveDialog.NONE }
        ActiveDialog.MAX_FILE_SIZE -> OptionPickerDialog(
            "Tamanho máximo por arquivo",
            listOf(100, 200, 300, 500, 1000, 2000),
            settings.maxFileSizeMb,
            { "$it MB" },
            { v -> onUpdate { it.copy(maxFileSizeMb = v) } }
        ) { dialog = ActiveDialog.NONE }
        ActiveDialog.DASH_CAM_COUNT -> OptionPickerDialog(
            "Clipes mantidos na Dash Cam",
            listOf(3, 5, 10, 15, 20),
            settings.dashCamKeepCount,
            { "Manter últimos $it vídeos" },
            { v -> onUpdate { it.copy(dashCamKeepCount = v) } }
        ) { dialog = ActiveDialog.NONE }
        ActiveDialog.SET_PIN -> {
            PinLockScreen(
                title = "Definir novo PIN",
                subtitle = "Escolha um código de 4 dígitos para proteger o Pulserecc",
                allowCancel = true,
                onCancel = { dialog = ActiveDialog.NONE },
                onPinComplete = { pin ->
                    onSetNewPin(pin)
                    dialog = ActiveDialog.NONE
                }
            )
        }
        ActiveDialog.SET_VAULT_PIN -> {
            PinLockScreen(
                title = "PIN da pasta Ocultos",
                subtitle = "Escolha um código de 4 dígitos exclusivo para o cofre",
                allowCancel = true,
                onCancel = { dialog = ActiveDialog.NONE },
                onPinComplete = { pin ->
                    onSetNewVaultPin(pin)
                    dialog = ActiveDialog.NONE
                }
            )
        }
        ActiveDialog.UPDATE_CHANNEL -> OptionPickerDialog(
            "Canal de atualização",
            UpdateChannelOption.entries,
            settings.updateChannel,
            { it.label },
            { v -> onUpdate { it.copy(updateChannel = v) } }
        ) { dialog = ActiveDialog.NONE }
        ActiveDialog.GITHUB_REPO -> SimpleTextDialog(
            title = "Repositório GitHub",
            initialValue = settings.githubRepoSlug,
            label = "Ex: usuario/repositorio",
            onSave = { raw ->
                val normalized = UpdateChecker.normalizeRepoSlug(raw)
                if (normalized.isEmpty() || UpdateChecker.isValidRepoSlug(normalized)) {
                    onUpdate { it.copy(githubRepoSlug = normalized) }
                    if (normalized.isNotEmpty()) {
                        onMessage("Repositório salvo: $normalized")
                    }
                } else {
                    onMessage("Use o formato usuario/repositorio (sem espaços).")
                }
            },
            onDismiss = { dialog = ActiveDialog.NONE }
        )
        ActiveDialog.NONE -> Unit
    }

    updateResult?.let { result ->
        when (result) {
            is UpdateCheckResult.UpdateAvailable -> AlertDialog(
                onDismissRequest = { updateResult = null },
                title = { Text("Nova versão disponível!") },
                text = {
                    Column {
                        Text("Encontrada: ${result.latestLabel}")
                        Text("Instalada: v${BuildConfig.VERSION_NAME}")
                        if (result.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(result.notes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        UpdateChecker.openUrl(context, result.releaseUrl)
                        updateResult = null
                    }) { Text("Abrir download") }
                },
                dismissButton = {
                    TextButton(onClick = { updateResult = null }) { Text("Depois") }
                }
            )
            is UpdateCheckResult.UpToDate -> AlertDialog(
                onDismissRequest = { updateResult = null },
                title = { Text("Tudo atualizado") },
                text = {
                    Text("Você está na versão mais recente (${result.currentLabel}). Última publicação: ${result.latestLabel}.")
                },
                confirmButton = {
                    Button(onClick = { updateResult = null }) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        UpdateChecker.openUrl(context, result.releaseUrl)
                        updateResult = null
                    }) { Text("Ver lançamentos") }
                }
            )
            is UpdateCheckResult.Error -> AlertDialog(
                onDismissRequest = { updateResult = null },
                title = { Text("Não foi possível verificar") },
                text = { Text(result.message) },
                confirmButton = {
                    Button(onClick = { updateResult = null }) { Text("OK") }
                }
            )
        }
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SimpleTextDialog(
    title: String,
    initialValue: String,
    label: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                onSave(value)
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
