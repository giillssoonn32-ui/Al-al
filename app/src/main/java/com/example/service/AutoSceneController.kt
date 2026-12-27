package com.example.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Range
import androidx.camera.core.Camera
import com.example.data.model.LightEnvironment
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Snapshot of the active automatic scene adaptation state.
 */
data class AutoSceneSnapshot(
    val environment: LightEnvironment = LightEnvironment.BALANCED,
    val appliedEv: Float = 0f,
    val ambientLux: Float? = null,
    val autoTorchEngaged: Boolean = false
)

/**
 * Real-time automatic lighting & exposure controller for video recording.
 *
 * Combines two real hardware signals with zero extra permissions:
 * 1. Camera2 per-frame sensor telemetry (exposure time, ISO, aperture -> EV100),
 *    which directly reflects what the active recording lens sees even with preview hidden.
 * 2. Device ambient light sensor (Sensor.TYPE_LIGHT in lux) as an immediate startup
 *    reading and fallback for legacy camera drivers.
 *
 * Uses exponential smoothing (EMA), hysteresis deadbands, dwell times, and gradual
 * exposure compensation ramping so brightness transitions stay natural with zero flicker.
 */
class AutoSceneController(context: Context) {

    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    @Volatile
    private var latestLux: Float? = null

    @Volatile
    private var latestLuxAtMs: Long = 0L

    @Volatile
    private var latestEv100: Double? = null

    @Volatile
    private var latestMeterAtMs: Long = 0L

    @Volatile
    private var lastCaptureProcessMs: Long = 0L

    @Volatile
    private var lensApertureF: Float = DEFAULT_APERTURE_F

    private var smoothedEv100: Double? = null
    private var smoothedLux: Float? = null

    private var currentEnv: LightEnvironment = LightEnvironment.BALANCED
    private var candidateEnv: LightEnvironment = LightEnvironment.BALANCED
    private var candidateSinceMs: Long = 0L

    private var currentAppliedIndex: Int? = null
    private var lastAppliedEv: Float = 0f

    private var darkSinceMs: Long = 0L
    private var autoTorchEngaged: Boolean = false
    private var isSensorRegistered: Boolean = false

    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val lux = event.values.firstOrNull()?.takeIf { it >= 0f && it.isFinite() } ?: return
            latestLux = lux
            latestLuxAtMs = SystemClock.elapsedRealtime()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Lightweight Camera2 session callback to meter real lens brightness
     * in both preview and headless background recording modes.
     */
    val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastCaptureProcessMs < CAPTURE_THROTTLE_MS) return
            lastCaptureProcessMs = now

            val exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: return
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: return
            if (exposureNs <= 0L || iso <= 0) return

            val aperture = result.get(CaptureResult.LENS_APERTURE)
                ?.takeIf { it > 0.5f && it.isFinite() }
                ?: lensApertureF

            val exposureSeconds = exposureNs.toDouble() / 1_000_000_000.0
            val ev100 = log2((aperture * aperture) / exposureSeconds) - log2(iso.toDouble() / 100.0)
            if (ev100.isFinite()) {
                // Compensate out our own applied EV offset so we estimate true scene brightness
                latestEv100 = ev100 + lastAppliedEv.toDouble()
                latestMeterAtMs = now
            }
        }
    }

    fun start(defaultAperture: Float? = null) {
        if (defaultAperture != null && defaultAperture > 0.5f && defaultAperture.isFinite()) {
            lensApertureF = defaultAperture
        }
        resetState()
        val sm = sensorManager
        val sensor = lightSensor
        if (!isSensorRegistered && sensor != null && sm != null) {
            runCatching {
                sm.registerListener(
                    lightListener,
                    sensor,
                    SensorManager.SENSOR_DELAY_NORMAL
                )
                isSensorRegistered = true
            }
        }
    }

    fun stop() {
        val sm = sensorManager
        if (isSensorRegistered && sm != null) {
            runCatching { sm.unregisterListener(lightListener) }
            isSensorRegistered = false
        }
        autoTorchEngaged = false
        darkSinceMs = 0L
    }

    fun notifyManualTorchOverride() {
        // Respect user's manual flash toggle and stop auto-managing it for this state change
        autoTorchEngaged = false
        darkSinceMs = 0L
    }

    fun resetState() {
        latestEv100 = null
        latestMeterAtMs = 0L
        smoothedEv100 = null
        smoothedLux = null
        currentEnv = LightEnvironment.BALANCED
        candidateEnv = LightEnvironment.BALANCED
        candidateSinceMs = 0L
        currentAppliedIndex = null
        lastAppliedEv = 0f
        darkSinceMs = 0L
        autoTorchEngaged = false
    }

    /**
     * Evaluates smoothed scene lighting and smoothly adjusts CameraX exposure compensation
     * (plus optional rear torch in dark rooms). Must be invoked on the main thread.
     */
    fun evaluateAndApply(
        camera: Camera?,
        autoSceneEnabled: Boolean,
        userExposureBiasEv: Float,
        nightVisionEnabled: Boolean,
        autoTorchInDarkEnabled: Boolean,
        canUseTorch: Boolean,
        isTorchCurrentlyOn: Boolean,
        onAutoTorchChanged: (Boolean) -> Unit
    ): AutoSceneSnapshot {
        val now = SystemClock.elapsedRealtime()
        val freshMeter = latestEv100?.takeIf { now - latestMeterAtMs <= METER_STALE_MS }
        val freshLux = latestLux?.takeIf { now - latestLuxAtMs <= LUX_STALE_MS }

        if (freshMeter != null) {
            smoothedEv100 = smoothedEv100?.let { prev ->
                prev * (1.0 - EMA_ALPHA) + freshMeter * EMA_ALPHA
            } ?: freshMeter
        }
        if (freshLux != null) {
            smoothedLux = smoothedLux?.let { prev ->
                prev * (1f - EMA_ALPHA.toFloat()) + freshLux * EMA_ALPHA.toFloat()
            } ?: freshLux
        }

        val desiredEnv = when {
            smoothedEv100 != null -> classifyByEv100(smoothedEv100!!, currentEnv)
            smoothedLux != null -> classifyByLux(smoothedLux!!, currentEnv)
            else -> currentEnv
        }

        if (desiredEnv != currentEnv) {
            if (desiredEnv != candidateEnv) {
                candidateEnv = desiredEnv
                candidateSinceMs = now
            }
            val dramaticJump = isDramaticJump(currentEnv, desiredEnv)
            val requiredDwellMs = if (dramaticJump) FAST_DWELL_MS else STANDARD_DWELL_MS
            if (now - candidateSinceMs >= requiredDwellMs) {
                currentEnv = desiredEnv
            }
        } else {
            candidateEnv = currentEnv
            candidateSinceMs = now
        }

        val targetOffsetEv = if (autoSceneEnabled) {
            val baseEnvEv = when (currentEnv) {
                LightEnvironment.BRIGHT -> -0.55f
                LightEnvironment.BALANCED -> 0.0f
                LightEnvironment.LOW_LIGHT -> 0.65f
                LightEnvironment.DARK -> 1.15f
            }
            val nightBonus = if (nightVisionEnabled && currentEnv != LightEnvironment.BRIGHT) 0.35f else 0f
            (baseEnvEv + nightBonus + userExposureBiasEv).coerceIn(-2.0f, 2.0f)
        } else {
            val nightBonus = if (nightVisionEnabled) 1.0f else 0f
            (userExposureBiasEv + nightBonus).coerceIn(-2.0f, 2.0f)
        }

        val appliedEv = applySmoothExposure(camera, targetOffsetEv, smooth = autoSceneEnabled)

        // Optional auto-torch in dark environments (rear camera only, avoids strobe loops)
        if (autoSceneEnabled && autoTorchInDarkEnabled && canUseTorch && camera?.cameraInfo?.hasFlashUnit() == true) {
            if (currentEnv == LightEnvironment.DARK && !isTorchCurrentlyOn) {
                if (darkSinceMs == 0L) darkSinceMs = now
                if (now - darkSinceMs >= AUTO_TORCH_DWELL_MS) {
                    runCatching { camera.cameraControl.enableTorch(true) }
                    autoTorchEngaged = true
                    onAutoTorchChanged(true)
                }
            } else if (currentEnv != LightEnvironment.DARK) {
                darkSinceMs = 0L
                // Only auto-turn-off when ambient light sensor genuinely confirms bright environment
                // so the torch doesn't turn itself off due to illuminating the scene right in front of it.
                val luxBright = freshLux != null && freshLux >= AUTO_TORCH_OFF_LUX
                if (autoTorchEngaged && isTorchCurrentlyOn && (currentEnv == LightEnvironment.BRIGHT || luxBright)) {
                    runCatching { camera.cameraControl.enableTorch(false) }
                    autoTorchEngaged = false
                    onAutoTorchChanged(false)
                }
            }
        } else {
            darkSinceMs = 0L
        }

        return AutoSceneSnapshot(
            environment = currentEnv,
            appliedEv = appliedEv,
            ambientLux = freshLux,
            autoTorchEngaged = autoTorchEngaged
        )
    }

    private fun applySmoothExposure(camera: Camera?, targetEv: Float, smooth: Boolean): Float {
        val cam = camera ?: return targetEv
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return 0f
        val step = state.exposureCompensationStep.toFloat()
        if (step <= 0f || !step.isFinite()) return 0f

        val range: Range<Int> = state.exposureCompensationRange
        val targetIndex = (targetEv / step).roundToInt().coerceIn(range.lower, range.upper)

        val nextIndex = if (smooth && currentAppliedIndex != null) {
            val prev = currentAppliedIndex!!
            val delta = targetIndex - prev
            val maxStep = (0.30f / step).roundToInt().coerceAtLeast(1)
            when {
                abs(delta) <= maxStep -> targetIndex
                delta > 0 -> prev + maxStep
                else -> prev - maxStep
            }.coerceIn(range.lower, range.upper)
        } else {
            targetIndex
        }

        if (nextIndex != currentAppliedIndex) {
            runCatching { cam.cameraControl.setExposureCompensationIndex(nextIndex) }
            currentAppliedIndex = nextIndex
        }
        lastAppliedEv = nextIndex * step
        return lastAppliedEv
    }

    private fun classifyByEv100(ev100: Double, current: LightEnvironment): LightEnvironment {
        val h = EV_HYSTERESIS
        return when (current) {
            LightEnvironment.BRIGHT -> when {
                ev100 < EV_DARK_MAX -> LightEnvironment.DARK
                ev100 < EV_LOW_MAX -> LightEnvironment.LOW_LIGHT
                ev100 < EV_BRIGHT_MIN - h -> LightEnvironment.BALANCED
                else -> LightEnvironment.BRIGHT
            }
            LightEnvironment.BALANCED -> when {
                ev100 >= EV_BRIGHT_MIN + h -> LightEnvironment.BRIGHT
                ev100 < EV_DARK_MAX - h -> LightEnvironment.DARK
                ev100 < EV_LOW_MAX - h -> LightEnvironment.LOW_LIGHT
                else -> LightEnvironment.BALANCED
            }
            LightEnvironment.LOW_LIGHT -> when {
                ev100 >= EV_BRIGHT_MIN -> LightEnvironment.BRIGHT
                ev100 >= EV_LOW_MAX + h -> LightEnvironment.BALANCED
                ev100 < EV_DARK_MAX - h -> LightEnvironment.DARK
                else -> LightEnvironment.LOW_LIGHT
            }
            LightEnvironment.DARK -> when {
                ev100 >= EV_BRIGHT_MIN -> LightEnvironment.BRIGHT
                ev100 >= EV_LOW_MAX -> LightEnvironment.BALANCED
                ev100 >= EV_DARK_MAX + h -> LightEnvironment.LOW_LIGHT
                else -> LightEnvironment.DARK
            }
        }
    }

    private fun classifyByLux(lux: Float, current: LightEnvironment): LightEnvironment {
        return when (current) {
            LightEnvironment.BRIGHT -> when {
                lux < LUX_DARK_MAX -> LightEnvironment.DARK
                lux < LUX_LOW_MAX -> LightEnvironment.LOW_LIGHT
                lux < LUX_BRIGHT_MIN * 0.75f -> LightEnvironment.BALANCED
                else -> LightEnvironment.BRIGHT
            }
            LightEnvironment.BALANCED -> when {
                lux >= LUX_BRIGHT_MIN * 1.15f -> LightEnvironment.BRIGHT
                lux < LUX_DARK_MAX * 0.85f -> LightEnvironment.DARK
                lux < LUX_LOW_MAX * 0.85f -> LightEnvironment.LOW_LIGHT
                else -> LightEnvironment.BALANCED
            }
            LightEnvironment.LOW_LIGHT -> when {
                lux >= LUX_BRIGHT_MIN -> LightEnvironment.BRIGHT
                lux >= LUX_LOW_MAX * 1.25f -> LightEnvironment.BALANCED
                lux < LUX_DARK_MAX * 0.85f -> LightEnvironment.DARK
                else -> LightEnvironment.LOW_LIGHT
            }
            LightEnvironment.DARK -> when {
                lux >= LUX_BRIGHT_MIN -> LightEnvironment.BRIGHT
                lux >= LUX_LOW_MAX -> LightEnvironment.BALANCED
                lux >= LUX_DARK_MAX * 1.30f -> LightEnvironment.LOW_LIGHT
                else -> LightEnvironment.DARK
            }
        }
    }

    private fun isDramaticJump(from: LightEnvironment, to: LightEnvironment): Boolean {
        return (from == LightEnvironment.DARK && to == LightEnvironment.BRIGHT) ||
            (from == LightEnvironment.BRIGHT && to == LightEnvironment.DARK)
    }

    private fun log2(value: Double): Double = ln(value) / LN_2

    companion object {
        private const val LN_2 = 0.6931471805599453
        private const val DEFAULT_APERTURE_F = 1.9f

        private const val CAPTURE_THROTTLE_MS = 300L
        private const val METER_STALE_MS = 1_800L
        private const val LUX_STALE_MS = 3_000L
        private const val EMA_ALPHA = 0.32

        private const val STANDARD_DWELL_MS = 1_600L
        private const val FAST_DWELL_MS = 600L
        private const val AUTO_TORCH_DWELL_MS = 2_400L
        private const val AUTO_TORCH_OFF_LUX = 220f

        // Real-world APEX EV100 scene thresholds
        private const val EV_BRIGHT_MIN = 11.2
        private const val EV_LOW_MAX = 6.2
        private const val EV_DARK_MAX = 3.2
        private const val EV_HYSTERESIS = 0.55

        // Fallback ambient light sensor thresholds (lux)
        private const val LUX_BRIGHT_MIN = 2_200f
        private const val LUX_LOW_MAX = 55f
        private const val LUX_DARK_MAX = 12f

        /**
         * Selects the best adaptive variable FPS range for automatic low-light recording
         * (e.g. 15..30 fps) so the camera can safely lengthen shutter exposure in dark rooms
         * while keeping crisp 30 fps in daylight.
         */
        fun pickAdaptiveLowLightFpsRange(supportedRanges: Array<Range<Int>>?): Range<Int>? {
            if (supportedRanges.isNullOrEmpty()) return null
            val thirtyCapable = supportedRanges.filter { it.upper == 30 && it.lower in 10..24 }
            if (thirtyCapable.isNotEmpty()) {
                return thirtyCapable.minByOrNull { abs(it.lower - 15) }
            }
            val flexible = supportedRanges.filter { it.upper >= 24 && it.lower < it.upper }
            return flexible.maxByOrNull { it.upper * 100 - it.lower }
        }
    }
}
