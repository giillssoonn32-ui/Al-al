package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.location.Location
import android.location.LocationManager
import android.media.MediaActionSound
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Range
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.PulseRecApp
import com.example.R
import com.example.data.model.AutofocusOption
import com.example.data.model.CameraLensOption
import com.example.data.model.ColorEffectOption
import com.example.data.model.FrameRateOption
import com.example.data.model.NoiseReductionOption
import com.example.data.model.OrientationOption
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingPhase
import com.example.data.model.RecordingSessionState
import com.example.data.model.ResolutionOption
import com.example.data.model.WhiteBalanceOption
import com.example.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class RecordingService : LifecycleService() {

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var previewUseCase: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var activeOutputFile: File? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var currentSettings: RecorderSettings = RecorderSettings()
    private var activeCameraLens: CameraLensOption = CameraLensOption.REAR
    private var scheduledDurationSec: Int? = null
    private var userRequestedStop: Boolean = false
    private var sessionSegment: Int = 1
    private var previousFilter: Int? = null
    private var timerJob: Job? = null
    private var surfaceObserverJob: Job? = null
    private var accumulatedMillis: Long = 0L
    private var lastTickMs: Long = 0L
    private var capturedLocation: Location? = null
    private var isScreenReceiverRegistered: Boolean = false
    private var hasBoundPreview: Boolean = false
    private var headlessRetryAttempted: Boolean = false
    private var hasRecordingStarted: Boolean = false
    private var audioFallbackAttempted: Boolean = false
    private var currentRecordedBytes: Long = 0L
    private val autoSceneController by lazy { AutoSceneController(this) }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Detach preview surface cleanly before display window tears down
                    previewUseCase?.setSurfaceProvider(null)
                    if (_sessionState.value.phase == RecordingPhase.RECORDING ||
                        _sessionState.value.phase == RecordingPhase.PAUSED
                    ) {
                        acquireWakeLock()
                        updateNotification()
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (currentSettings.previewMode && hasBoundPreview) {
                        previewSurfaceProviderFlow.value?.let { provider ->
                            previewUseCase?.setSurfaceProvider(provider)
                        }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerScreenStateReceiver()
        surfaceObserverJob = lifecycleScope.launch {
            previewSurfaceProviderFlow.collect { provider ->
                if (hasBoundPreview && isScreenInteractive()) {
                    previewUseCase?.setSurfaceProvider(provider)
                } else {
                    previewUseCase?.setSurfaceProvider(null)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val cameraOverride = intent.getStringExtra(EXTRA_CAMERA_LENS)
                    ?.let { runCatching { CameraLensOption.valueOf(it) }.getOrNull() }
                val durationSec = intent.getIntExtra(EXTRA_DURATION_SECONDS, -1)
                    .takeIf { it > 0 }
                startRecordingFlow(cameraOverride, durationSec)
            }
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecordingFlow()
            ACTION_TOGGLE_TORCH -> toggleTorch()
            ACTION_SET_ZOOM -> {
                val zoom = intent.getFloatExtra(EXTRA_ZOOM, 1.0f)
                camera?.cameraControl?.setZoomRatio(zoom)
            }
            ACTION_SET_EXPOSURE -> {
                val ev = intent.getFloatExtra(EXTRA_EXPOSURE, 0f)
                currentSettings = currentSettings.copy(exposureEv = ev)
                if (currentSettings.autoSceneAdjustment) {
                    evaluateAutoScene()
                } else {
                    val effectiveEv = if (currentSettings.nightVision) (ev + 1.0f).coerceAtMost(2.0f) else ev
                    applyExposure(effectiveEv)
                }
            }
            ACTION_SWITCH_CAMERA -> {
                val next = if (activeCameraLens == CameraLensOption.REAR) {
                    CameraLensOption.FRONT
                } else {
                    CameraLensOption.REAR
                }
                if (_sessionState.value.phase == RecordingPhase.RECORDING ||
                    _sessionState.value.phase == RecordingPhase.PAUSED
                ) {
                    stopForCameraSwitchAndRestart(next)
                } else {
                    activeCameraLens = next
                    _sessionState.update { it.copy(activeCamera = next) }
                }
            }
        }
        return if (_sessionState.value.phase == RecordingPhase.RECORDING ||
            _sessionState.value.phase == RecordingPhase.PAUSED
        ) {
            START_STICKY
        } else {
            START_NOT_STICKY
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep active foreground recording alive even if the user swipes the app from Recents
        super.onTaskRemoved(rootIntent)
    }

    private fun startRecordingFlow(cameraOverride: CameraLensOption?, durationSec: Int?) {
        val currentPhase = _sessionState.value.phase
        if (currentPhase == RecordingPhase.RECORDING || currentPhase == RecordingPhase.PAUSED) {
            return
        }

        if (!hasPermission(Manifest.permission.CAMERA)) {
            _sessionState.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Permissão de câmera necessária para gravar."
                )
            }
            stopSelf()
            return
        }

        val app = application as PulseRecApp
        lifecycleScope.launch {
            currentSettings = app.settingsRepository.getCurrent()
            activeCameraLens = cameraOverride ?: currentSettings.defaultCamera
            scheduledDurationSec = durationSec
            userRequestedStop = false
            headlessRetryAttempted = false
            hasRecordingStarted = false
            audioFallbackAttempted = false
            currentRecordedBytes = 0L
            sessionSegment = 1
            accumulatedMillis = 0L

            val includeAudio = !currentSettings.muteAudio && hasPermission(Manifest.permission.RECORD_AUDIO)
            enterForeground(includeAudio)
            acquireWakeLock()
            maybeEnableDnd()
            capturedLocation = if (currentSettings.saveGpsLocation) readLastKnownLocation() else null

            if (currentSettings.shutterSound) {
                playShutterSound(MediaActionSound.START_VIDEO_RECORDING)
            }
            if (currentSettings.vibrateOnStart) {
                vibrateShort()
            }

            _sessionState.value = RecordingSessionState(
                phase = RecordingPhase.RECORDING,
                elapsedMillis = 0L,
                activeCamera = activeCameraLens,
                isMuted = !includeAudio,
                isTorchOn = currentSettings.flashEnabled && activeCameraLens == CameraLensOption.REAR,
                isDashCamSession = currentSettings.dashCamMode,
                scheduledDurationSeconds = scheduledDurationSec,
                segmentNumber = sessionSegment
            )

            bindCameraAndStartSegment(includeAudio)
        }
    }

    private fun stopForCameraSwitchAndRestart(nextLens: CameraLensOption) {
        activeCameraLens = nextLens
        userRequestedStop = true
        activeRecording?.stop()
        lifecycleScope.launch {
            delay(350)
            startRecordingFlow(nextLens, scheduledDurationSec)
        }
    }

    private fun enterForeground(includeAudio: Boolean) {
        val notification = buildRecordingNotification(
            phase = RecordingPhase.RECORDING,
            elapsedMillis = 0L,
            isTorchOn = currentSettings.flashEnabled && activeCameraLens == CameraLensOption.REAR
        )
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (includeAudio) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            type
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID_RECORDING, notification, serviceType)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindCameraAndStartSegment(includeAudio: Boolean, forceHeadless: Boolean = false) {
        val app = application as PulseRecApp
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                provider.unbindAll()

                val selector = if (activeCameraLens == CameraLensOption.FRONT) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                // Resolve CameraInfo & validate actual supported SDR video qualities first
                val targetCameraInfo: CameraInfo? = runCatching {
                    selector.filter(provider.availableCameraInfos).firstOrNull()
                }.getOrNull() ?: provider.availableCameraInfos.firstOrNull()

                if (targetCameraInfo == null) {
                    failAndStop("Nenhuma câmera disponível neste aparelho.")
                    return@addListener
                }

                val capabilities = runCatching {
                    Recorder.getVideoCapabilities(targetCameraInfo)
                }.getOrNull()
                val supportedQualities = runCatching {
                    capabilities?.getSupportedQualities(DynamicRange.SDR).orEmpty()
                }.getOrDefault(emptyList())

                if (supportedQualities.isEmpty()) {
                    failAndStop("A câmera selecionada não oferece perfis de vídeo compatíveis neste aparelho.")
                    return@addListener
                }

                val preferredQuality = when (currentSettings.videoResolution) {
                    ResolutionOption.HIGHEST -> Quality.HIGHEST
                    ResolutionOption.UHD_4K -> Quality.UHD
                    ResolutionOption.FHD_1080 -> Quality.FHD
                    ResolutionOption.HD_720 -> Quality.HD
                    ResolutionOption.SD_480 -> Quality.SD
                }
                val orderedQualities = buildList {
                    if (preferredQuality in supportedQualities) add(preferredQuality)
                    supportedQualities.forEach { q -> if (q !in this) add(q) }
                }
                val qualitySelector = QualitySelector.fromOrderedList(
                    orderedQualities,
                    FallbackStrategy.higherQualityOrLowerThan(supportedQualities.last())
                )

                val recorderBuilder = Recorder.Builder().setQualitySelector(qualitySelector)
                if (currentSettings.videoBitrate.bps > 0) {
                    recorderBuilder.setTargetVideoEncodingBitRate(currentSettings.videoBitrate.bps)
                }
                if (currentSettings.fixAspectRatio) {
                    recorderBuilder.setAspectRatio(AspectRatio.RATIO_16_9)
                }

                val camera2Info = runCatching { Camera2CameraInfo.from(targetCameraInfo) }.getOrNull()
                val supportedStabModes = camera2Info?.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
                )
                val supportsStab = supportedStabModes?.contains(
                    CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON
                ) == true

                val videoBuilder = VideoCapture.Builder(recorderBuilder.build())
                    .setVideoStabilizationEnabled(currentSettings.videoStabilization && supportsStab)

                // Apply manual orientation lock when requested
                when (currentSettings.videoOrientation) {
                    OrientationOption.PORTRAIT -> videoBuilder.setTargetRotation(Surface.ROTATION_0)
                    OrientationOption.LANDSCAPE -> videoBuilder.setTargetRotation(Surface.ROTATION_90)
                    OrientationOption.AUTO -> Unit
                }

                // Apply target frame rate (or flexible variable FPS range for auto low-light when set to Default)
                val supportedFpsRanges = camera2Info?.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
                )
                val requestedFpsRange = when {
                    currentSettings.frameRate != FrameRateOption.DEFAULT -> {
                        val fps = currentSettings.frameRate.fps
                        Range(fps, fps).takeIf { range -> supportedFpsRanges?.contains(range) == true }
                    }
                    currentSettings.autoSceneAdjustment && currentSettings.autoLowLightFps -> {
                        AutoSceneController.pickAdaptiveLowLightFpsRange(supportedFpsRanges)
                    }
                    else -> null
                }
                if (requestedFpsRange != null) {
                    videoBuilder.setTargetFrameRate(requestedFpsRange)
                }

                // Start real-time ambient light & Camera2 metering controller
                val defaultAperture = camera2Info?.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES
                )?.firstOrNull()
                autoSceneController.start(defaultAperture)

                // Apply only supported Camera2Interop driver controls + metering callback
                val videoInterop = Camera2Interop.Extender(videoBuilder)
                applyCamera2Interop(
                    extender = videoInterop,
                    settings = currentSettings,
                    camera2Info = camera2Info,
                    verifiedFpsRange = requestedFpsRange
                )
                if (currentSettings.autoSceneAdjustment) {
                    videoInterop.setSessionCaptureCallback(autoSceneController.captureCallback)
                }
                val videoCap = videoBuilder.build()
                videoCapture = videoCap

                val shouldBindPreview = !forceHeadless &&
                    currentSettings.previewMode &&
                    isScreenInteractive() &&
                    previewSurfaceProviderFlow.value != null

                val boundCamera = if (shouldBindPreview) {
                    val previewBuilder = Preview.Builder()
                    applyCamera2Interop(
                        extender = Camera2Interop.Extender(previewBuilder),
                        settings = currentSettings,
                        camera2Info = camera2Info,
                        verifiedFpsRange = requestedFpsRange
                    )
                    val preview = previewBuilder.build().also { p ->
                        p.setSurfaceProvider(previewSurfaceProviderFlow.value)
                    }
                    previewUseCase = preview
                    hasBoundPreview = true
                    provider.bindToLifecycle(this, selector, preview, videoCap)
                } else {
                    previewUseCase = null
                    hasBoundPreview = false
                    provider.bindToLifecycle(this, selector, videoCap)
                }
                camera = boundCamera

                // Apply zoom (with macro lens safe minimum floor on rear lens) & exposure boost
                val zoomState = boundCamera.cameraInfo.zoomState.value
                val maxZoom = zoomState?.maxZoomRatio ?: 1f
                val minZoom = if (currentSettings.macroLensFix && activeCameraLens == CameraLensOption.REAR) {
                    1.0f.coerceAtLeast(zoomState?.minZoomRatio ?: 1f)
                } else {
                    zoomState?.minZoomRatio ?: 1f
                }
                boundCamera.cameraControl.setZoomRatio(currentSettings.zoomRatio.coerceIn(minZoom, maxZoom))

                if (currentSettings.autoSceneAdjustment) {
                    evaluateAutoScene()
                } else {
                    val effectiveEv = if (currentSettings.nightVision) {
                        (currentSettings.exposureEv + 1.0f).coerceAtMost(2.0f)
                    } else {
                        currentSettings.exposureEv
                    }
                    applyExposure(effectiveEv)
                }

                if (currentSettings.flashEnabled && activeCameraLens == CameraLensOption.REAR && boundCamera.cameraInfo.hasFlashUnit()) {
                    boundCamera.cameraControl.enableTorch(true)
                }

                val outputFile = app.recordingRepository.createOutputFile(currentSettings, sessionSegment)
                activeOutputFile = outputFile
                val outputBuilder = FileOutputOptions.Builder(outputFile)

                val effectiveDurationLimitMs = when {
                    scheduledDurationSec != null -> scheduledDurationSec!! * 1000L
                    currentSettings.timeLimitEnabled -> (currentSettings.timeLimitMinutes * 60L + currentSettings.timeLimitSeconds) * 1000L
                    else -> 0L
                }
                if (effectiveDurationLimitMs > 0L) {
                    outputBuilder.setDurationLimitMillis(effectiveDurationLimitMs)
                }
                if (currentSettings.maxFileSizeEnabled && currentSettings.maxFileSizeMb > 0) {
                    outputBuilder.setFileSizeLimit(currentSettings.maxFileSizeMb.toLong() * 1024L * 1024L)
                }

                var pending = videoCap.output.prepareRecording(this, outputBuilder.build())
                if (includeAudio && hasPermission(Manifest.permission.RECORD_AUDIO)) {
                    @SuppressLint("MissingPermission")
                    pending = pending.withAudioEnabled()
                }

                _sessionState.update {
                    it.copy(
                        phase = RecordingPhase.RECORDING,
                        activeFileName = outputFile.nameWithoutExtension,
                        segmentNumber = sessionSegment,
                        errorMessage = null
                    )
                }
                startTimer()

                activeRecording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
                    handleRecordEvent(event, outputFile, includeAudio)
                }
            } catch (e: Exception) {
                failAndStop("Não foi possível iniciar a câmera: ${e.localizedMessage ?: "dispositivo indisponível"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun failAndStop(message: String) {
        stopTimer()
        autoSceneController.stop()
        releaseWakeLock()
        restoreDnd()
        _sessionState.update {
            it.copy(
                phase = RecordingPhase.IDLE,
                errorMessage = message
            )
        }
        stopForegroundAndSelf()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun <T> applyCamera2Interop(
        extender: Camera2Interop.Extender<T>,
        settings: RecorderSettings,
        camera2Info: Camera2CameraInfo?,
        verifiedFpsRange: Range<Int>?
    ) {
        // Autofocus mode (only if advertised by lens)
        val afModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        val afMode = when (settings.autofocusMode) {
            AutofocusOption.CONTINUOUS_VIDEO -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            AutofocusOption.AUTO -> CaptureRequest.CONTROL_AF_MODE_AUTO
            AutofocusOption.LOCKED -> CaptureRequest.CONTROL_AF_MODE_OFF
        }
        if (afModes?.contains(afMode) == true) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, afMode)
        }

        // Auto-3A baseline (exposure, antibanding 50/60Hz, edge & noise clarity)
        if (settings.autoSceneAdjustment) {
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_MODE,
                CaptureRequest.CONTROL_MODE_AUTO
            )
            val aeModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            if (aeModes?.contains(CaptureRequest.CONTROL_AE_MODE_ON) == true) {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON
                )
            }
            if (settings.autoAntiBanding) {
                val abModes = camera2Info?.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES
                )
                if (abModes?.contains(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO) == true) {
                    extender.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                        CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
                    )
                }
            }
            val edgeModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
            val edgeTarget = when {
                edgeModes?.contains(CaptureRequest.EDGE_MODE_HIGH_QUALITY) == true -> CaptureRequest.EDGE_MODE_HIGH_QUALITY
                edgeModes?.contains(CaptureRequest.EDGE_MODE_FAST) == true -> CaptureRequest.EDGE_MODE_FAST
                else -> null
            }
            if (edgeTarget != null) {
                extender.setCaptureRequestOption(CaptureRequest.EDGE_MODE, edgeTarget)
            }
        }

        // Noise reduction mode (only if advertised; auto-enhances clarity when Default + Auto Scene ON)
        val nrModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
        val nrMode = when (settings.noiseReduction) {
            NoiseReductionOption.HIGH_QUALITY -> CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
            NoiseReductionOption.FAST -> CaptureRequest.NOISE_REDUCTION_MODE_FAST
            NoiseReductionOption.OFF -> CaptureRequest.NOISE_REDUCTION_MODE_OFF
            NoiseReductionOption.DEFAULT -> if (settings.autoSceneAdjustment) {
                when {
                    nrModes?.contains(CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY) == true -> CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                    nrModes?.contains(CaptureRequest.NOISE_REDUCTION_MODE_FAST) == true -> CaptureRequest.NOISE_REDUCTION_MODE_FAST
                    else -> null
                }
            } else null
        }
        if (nrMode != null && nrModes?.contains(nrMode) == true) {
            extender.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, nrMode)
        }

        // Video stabilization mode (only if supported)
        val stabModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
        val stabTarget = if (settings.videoStabilization) {
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
        } else {
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        }
        if (stabModes?.contains(stabTarget) == true) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, stabTarget)
        }

        // White balance (forced to AUTO when Auto Scene is active so mixed lighting stays accurate)
        val awbModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
        val awbMode = if (settings.autoSceneAdjustment) {
            CaptureRequest.CONTROL_AWB_MODE_AUTO
        } else {
            when (settings.whiteBalance) {
                WhiteBalanceOption.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
                WhiteBalanceOption.INCANDESCENT -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
                WhiteBalanceOption.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
                WhiteBalanceOption.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                WhiteBalanceOption.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
            }
        }
        if (awbModes?.contains(awbMode) == true) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbMode)
        }

        // Color effects (only if advertised)
        val effectModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS)
        val effectMode = when (settings.colorEffect) {
            ColorEffectOption.NONE -> CaptureRequest.CONTROL_EFFECT_MODE_OFF
            ColorEffectOption.MONO -> CaptureRequest.CONTROL_EFFECT_MODE_MONO
            ColorEffectOption.SEPIA -> CaptureRequest.CONTROL_EFFECT_MODE_SEPIA
            ColorEffectOption.VIVID -> CaptureRequest.CONTROL_EFFECT_MODE_OFF
        }
        if (effectModes?.contains(effectMode) == true) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_EFFECT_MODE, effectMode)
        }

        // Legacy scene night mode only when Auto Scene is disabled (avoids locking out AE/AWB compensation)
        if (settings.nightVision && !settings.autoSceneAdjustment) {
            val sceneModes = camera2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES)
            if (sceneModes?.contains(CaptureRequest.CONTROL_SCENE_MODE_NIGHT) == true) {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_SCENE_MODE,
                    CaptureRequest.CONTROL_SCENE_MODE_NIGHT
                )
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_MODE,
                    CaptureRequest.CONTROL_MODE_USE_SCENE_MODE
                )
            }
        }

        // Verified FPS range only
        if (verifiedFpsRange != null) {
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                verifiedFpsRange
            )
        }
    }

    private fun handleRecordEvent(event: VideoRecordEvent, outputFile: File, includeAudio: Boolean) {
        when (event) {
            is VideoRecordEvent.Start -> {
                hasRecordingStarted = true
            }
            is VideoRecordEvent.Status -> {
                val bytes = event.recordingStats.numBytesRecorded
                currentRecordedBytes = bytes
                if (bytes > 0L || event.recordingStats.recordedDurationNanos > 0L) {
                    hasRecordingStarted = true
                }
                _sessionState.update {
                    it.copy(recordedBytes = bytes)
                }
            }
            is VideoRecordEvent.Pause -> {
                _sessionState.update { it.copy(phase = RecordingPhase.PAUSED) }
                stopTimer()
                updateNotification()
            }
            is VideoRecordEvent.Resume -> {
                _sessionState.update { it.copy(phase = RecordingPhase.RECORDING) }
                startTimer()
                updateNotification()
            }
            is VideoRecordEvent.Finalize -> {
                val app = application as PulseRecApp
                val error = event.error
                val recordedAnyData = currentRecordedBytes > 0L || outputFile.length() > 0L

                if (error != VideoRecordEvent.Finalize.ERROR_NONE && outputFile.length() == 0L) {
                    runCatching { outputFile.delete() }
                }

                val shouldRetryWithoutAudio = !userRequestedStop &&
                    includeAudio &&
                    !audioFallbackAttempted &&
                    !recordedAnyData &&
                    (error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA ||
                        error == VideoRecordEvent.Finalize.ERROR_ENCODING_FAILED ||
                        error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE)

                val shouldRotate = !userRequestedStop &&
                    (currentSettings.loopRecording || currentSettings.dashCamMode) &&
                    (error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED ||
                        error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED)

                lifecycleScope.launch {
                    val saved = if (outputFile.exists() && outputFile.length() > 0L) {
                        app.recordingRepository.registerFinishedRecording(
                            file = outputFile,
                            cameraLens = activeCameraLens.name,
                            isDashCam = currentSettings.dashCamMode,
                            dashCamKeepCount = currentSettings.dashCamKeepCount,
                            latitude = capturedLocation?.latitude,
                            longitude = capturedLocation?.longitude,
                            hideImmediately = currentSettings.autoHideNewRecordings,
                            encryptIfHidden = currentSettings.encryptHiddenVideos
                        )
                    } else {
                        null
                    }

                    val shouldRecoverHeadless = !userRequestedStop &&
                        !headlessRetryAttempted &&
                        hasBoundPreview &&
                        !isScreenInteractive() &&
                        error != VideoRecordEvent.Finalize.ERROR_NONE &&
                        error != VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED &&
                        error != VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED

                    when {
                        shouldRetryWithoutAudio -> {
                            audioFallbackAttempted = true
                            hasRecordingStarted = false
                            _sessionState.update { it.copy(isMuted = true) }
                            bindCameraAndStartSegment(includeAudio = false, forceHeadless = !isScreenInteractive())
                        }
                        shouldRotate -> {
                            sessionSegment++
                            hasRecordingStarted = false
                            currentRecordedBytes = 0L
                            bindCameraAndStartSegment(includeAudio, forceHeadless = !isScreenInteractive())
                        }
                        shouldRecoverHeadless -> {
                            headlessRetryAttempted = true
                            sessionSegment++
                            hasRecordingStarted = false
                            currentRecordedBytes = 0L
                            acquireWakeLock()
                            bindCameraAndStartSegment(includeAudio, forceHeadless = true)
                        }
                        else -> {
                            stopTimer()
                            if (currentSettings.shutterSound && hasRecordingStarted) {
                                playShutterSound(MediaActionSound.STOP_VIDEO_RECORDING)
                            }
                            if (currentSettings.vibrateOnStop) {
                                vibrateShort()
                            }
                            if (saved != null && currentSettings.notifyOnComplete) {
                                postCompletionNotification(saved.displayName, saved.durationMs)
                            }
                            val errMsg = if (error != VideoRecordEvent.Finalize.ERROR_NONE &&
                                error != VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED &&
                                error != VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED &&
                                error != VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA &&
                                !userRequestedStop
                            ) {
                                "Gravação encerrada (${event.cause?.localizedMessage ?: "código $error"})"
                            } else if (error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA && !userRequestedStop) {
                                "Nenhum dado de vídeo foi gravado. Verifique se outra câmera está em uso."
                            } else {
                                null
                            }

                            runCatching { camera?.cameraControl?.enableTorch(false) }
                            autoSceneController.stop()
                            runCatching { cameraProvider?.unbindAll() }
                            activeRecording = null
                            hasRecordingStarted = false
                            currentRecordedBytes = 0L
                            releaseWakeLock()
                            restoreDnd()
                            _sessionState.value = RecordingSessionState(
                                phase = RecordingPhase.IDLE,
                                activeCamera = activeCameraLens,
                                errorMessage = errMsg
                            )
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
        }
    }

    private fun pauseRecording() {
        if (_sessionState.value.phase == RecordingPhase.RECORDING) {
            activeRecording?.pause()
        }
    }

    private fun resumeRecording() {
        if (_sessionState.value.phase == RecordingPhase.PAUSED) {
            activeRecording?.resume()
        }
    }

    private fun stopRecordingFlow() {
        userRequestedStop = true
        _sessionState.update { it.copy(phase = RecordingPhase.STOPPING) }
        val rec = activeRecording
        if (rec != null) {
            rec.stop()
            activeRecording = null
        } else {
            stopTimer()
            autoSceneController.stop()
            releaseWakeLock()
            restoreDnd()
            _sessionState.value = RecordingSessionState(phase = RecordingPhase.IDLE, activeCamera = activeCameraLens)
            stopForegroundAndSelf()
        }
    }

    private fun toggleTorch() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) return
        val next = !_sessionState.value.isTorchOn
        autoSceneController.notifyManualTorchOverride()
        cam.cameraControl.enableTorch(next)
        _sessionState.update { it.copy(isTorchOn = next) }
        updateNotification()
    }

    private fun applyExposure(ev: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return
        val step = state.exposureCompensationStep.toFloat()
        if (step <= 0f) return
        val range: Range<Int> = state.exposureCompensationRange
        val index = (ev / step).toInt().coerceIn(range.lower, range.upper)
        cam.cameraControl.setExposureCompensationIndex(index)
    }

    private fun startTimer() {
        timerJob?.cancel()
        lastTickMs = System.currentTimeMillis()
        timerJob = lifecycleScope.launch {
            while (true) {
                delay(500L)
                val now = System.currentTimeMillis()
                accumulatedMillis += (now - lastTickMs)
                lastTickMs = now
                _sessionState.update { it.copy(elapsedMillis = accumulatedMillis) }
                if (currentSettings.autoSceneAdjustment) {
                    evaluateAutoScene()
                }
                updateNotification()
            }
        }
    }

    private fun evaluateAutoScene() {
        val snap = autoSceneController.evaluateAndApply(
            camera = camera,
            autoSceneEnabled = currentSettings.autoSceneAdjustment,
            userExposureBiasEv = currentSettings.exposureEv,
            nightVisionEnabled = currentSettings.nightVision,
            autoTorchInDarkEnabled = currentSettings.autoTorchInDark,
            canUseTorch = activeCameraLens == CameraLensOption.REAR,
            isTorchCurrentlyOn = _sessionState.value.isTorchOn,
            onAutoTorchChanged = { torchOn ->
                _sessionState.update { it.copy(isTorchOn = torchOn) }
                updateNotification()
            }
        )
        _sessionState.update {
            it.copy(
                detectedLightEnv = snap.environment,
                autoExposureAppliedEv = snap.appliedEv,
                ambientLux = snap.ambientLux
            )
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun updateNotification() {
        val s = _sessionState.value
        val notif = buildRecordingNotification(s.phase, s.elapsedMillis, s.isTorchOn)
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID_RECORDING, notif)
    }

    private fun buildRecordingNotification(
        phase: RecordingPhase,
        elapsedMillis: Long,
        isTorchOn: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusLabel = if (phase == RecordingPhase.PAUSED) "PAUSADO" else "REC"
        val title = currentSettings.notificationTitle.ifBlank { getString(R.string.notification_default_title) }
        val text = "$statusLabel • ${Formatters.durationClock(elapsedMillis)} • ${currentSettings.notificationSubtitle}"

        val builder = NotificationCompat.Builder(this, PulseRecApp.CHANNEL_RECORDING)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPi)

        if (currentSettings.showPauseResumeInNotification) {
            if (phase == RecordingPhase.PAUSED) {
                builder.addAction(0, "Retomar", servicePendingIntent(ACTION_RESUME, 11))
            } else {
                builder.addAction(0, "Pausar", servicePendingIntent(ACTION_PAUSE, 12))
            }
        }
        if (currentSettings.showTorchInNotification && activeCameraLens == CameraLensOption.REAR) {
            val label = if (isTorchOn) "Apagar flash" else "Flash"
            builder.addAction(0, label, servicePendingIntent(ACTION_TOGGLE_TORCH, 13))
        }
        builder.addAction(0, "Parar", servicePendingIntent(ACTION_STOP, 14))
        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, RecordingService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postCompletionNotification(name: String, durationMs: Long) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            99,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, PulseRecApp.CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Vídeo salvo")
            .setContentText("$name • ${Formatters.durationShort(durationMs)}")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (canNotify) {
            runCatching {
                NotificationManagerCompat.from(this).notify(NOTIFICATION_ID_COMPLETE, notif)
            }
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        if (wakeLock?.isHeld == true) return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseRec::RecordingLock").apply {
            setReferenceCounted(false)
            acquire(4 * 60 * 60 * 1000L)
        }
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java) ?: return true
        return pm.isInteractive
    }

    private fun registerScreenStateReceiver() {
        if (isScreenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isScreenReceiverRegistered = true
    }

    private fun unregisterScreenStateReceiver() {
        if (!isScreenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        isScreenReceiverRegistered = false
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun maybeEnableDnd() {
        if (!currentSettings.enableDndWhileRecording) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted) {
            previousFilter = nm.currentInterruptionFilter
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        }
    }

    private fun restoreDnd() {
        val prev = previousFilter ?: return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(prev)
        }
        previousFilter = null
    }

    private fun vibrateShort() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(90)
            }
        }
    }

    private fun playShutterSound(soundId: Int) {
        runCatching {
            MediaActionSound().play(soundId)
        }
    }

    @SuppressLint("MissingPermission")
    private fun readLastKnownLocation(): Location? {
        if (!hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val lm = getSystemService(LocationManager::class.java) ?: return null
        return runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        }.getOrNull()
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopTimer()
        autoSceneController.stop()
        surfaceObserverJob?.cancel()
        unregisterScreenStateReceiver()
        releaseWakeLock()
        restoreDnd()
        headlessRetryAttempted = false
        hasBoundPreview = false
        runCatching { cameraProvider?.unbindAll() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.pulserec.START"
        const val ACTION_PAUSE = "com.example.pulserec.PAUSE"
        const val ACTION_RESUME = "com.example.pulserec.RESUME"
        const val ACTION_STOP = "com.example.pulserec.STOP"
        const val ACTION_TOGGLE_TORCH = "com.example.pulserec.TOGGLE_TORCH"
        const val ACTION_SWITCH_CAMERA = "com.example.pulserec.SWITCH_CAMERA"
        const val ACTION_SET_ZOOM = "com.example.pulserec.SET_ZOOM"
        const val ACTION_SET_EXPOSURE = "com.example.pulserec.SET_EXPOSURE"

        const val EXTRA_CAMERA_LENS = "extra_camera_lens"
        const val EXTRA_DURATION_SECONDS = "extra_duration_seconds"
        const val EXTRA_ZOOM = "extra_zoom"
        const val EXTRA_EXPOSURE = "extra_exposure"

        private const val NOTIFICATION_ID_RECORDING = 1001
        private const val NOTIFICATION_ID_COMPLETE = 1002

        private val _sessionState = MutableStateFlow(RecordingSessionState())
        val sessionState: StateFlow<RecordingSessionState> = _sessionState.asStateFlow()

        val previewSurfaceProviderFlow = MutableStateFlow<Preview.SurfaceProvider?>(null)

        fun startRecording(
            context: Context,
            cameraOverride: CameraLensOption? = null,
            durationSec: Int? = null
        ) {
            val intent = Intent(context, RecordingService::class.java).apply {
                action = ACTION_START
                cameraOverride?.let { putExtra(EXTRA_CAMERA_LENS, it.name) }
                durationSec?.let { putExtra(EXTRA_DURATION_SECONDS, it) }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RecordingService::class.java).apply { this.action = action }
            context.startService(intent)
        }

        fun setZoom(context: Context, zoom: Float) {
            val intent = Intent(context, RecordingService::class.java).apply {
                action = ACTION_SET_ZOOM
                putExtra(EXTRA_ZOOM, zoom)
            }
            context.startService(intent)
        }

        fun setExposure(context: Context, ev: Float) {
            val intent = Intent(context, RecordingService::class.java).apply {
                action = ACTION_SET_EXPOSURE
                putExtra(EXTRA_EXPOSURE, ev)
            }
            context.startService(intent)
        }

        fun clearError() {
            _sessionState.update { it.copy(errorMessage = null) }
        }
    }
}
