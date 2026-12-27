package com.example.data.repository

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
import com.example.data.model.ThemeModeOption
import com.example.data.model.UpdateChannelOption
import com.example.data.model.VideoBitrateOption
import com.example.data.model.VideoCodecOption
import com.example.data.model.WhiteBalanceOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "pulserec_settings")

object SecurePinHasher {
    fun generateSalt(): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val combined = "$salt:$pin".toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(digest.digest(combined), Base64.NO_WRAP)
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean {
        if (salt.isEmpty() || expectedHash.isEmpty()) return false
        return MessageDigest.isEqual(
            hashPin(pin, salt).toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val CAMERA_API = stringPreferencesKey("camera_api")
        val DEFAULT_CAMERA = stringPreferencesKey("default_camera")
        val MACRO_FIX = booleanPreferencesKey("macro_fix")
        val FLASH_ENABLED = booleanPreferencesKey("flash_enabled")
        val AUTOFOCUS = stringPreferencesKey("autofocus")
        val NOISE_REDUCTION = stringPreferencesKey("noise_reduction")
        val STABILIZATION = booleanPreferencesKey("stabilization")
        val PREVIEW_MODE = booleanPreferencesKey("preview_mode")
        val SHOW_CHRONOMETER = booleanPreferencesKey("show_chronometer")
        val ZOOM_RATIO = floatPreferencesKey("zoom_ratio")
        val WHITE_BALANCE = stringPreferencesKey("white_balance")
        val COLOR_EFFECT = stringPreferencesKey("color_effect")
        val NIGHT_VISION = booleanPreferencesKey("night_vision")
        val EXPOSURE_EV = floatPreferencesKey("exposure_ev")
        val AUTO_SCENE = booleanPreferencesKey("auto_scene_adjustment")
        val AUTO_LOW_LIGHT_FPS = booleanPreferencesKey("auto_low_light_fps")
        val AUTO_ANTIBANDING = booleanPreferencesKey("auto_antibanding")
        val AUTO_TORCH_DARK = booleanPreferencesKey("auto_torch_in_dark")
        val ANTI_FREEZE = booleanPreferencesKey("anti_freeze")

        val FILE_PATTERN = stringPreferencesKey("file_pattern")
        val FILE_PREFIX = stringPreferencesKey("file_prefix")
        val SAVE_GPS = booleanPreferencesKey("save_gps")
        val ORIENTATION = stringPreferencesKey("orientation")
        val RESOLUTION = stringPreferencesKey("resolution")
        val FIX_ASPECT = booleanPreferencesKey("fix_aspect")
        val FRAME_RATE = stringPreferencesKey("frame_rate")
        val VIDEO_BITRATE = stringPreferencesKey("video_bitrate")
        val VIDEO_CODEC = stringPreferencesKey("video_codec")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val AUDIO_BITRATE = stringPreferencesKey("audio_bitrate")
        val AUDIO_SAMPLE_RATE = stringPreferencesKey("audio_sample_rate")
        val MUTE_AUDIO = booleanPreferencesKey("mute_audio")

        val TIME_LIMIT_ENABLED = booleanPreferencesKey("time_limit_enabled")
        val TIME_LIMIT_MINUTES = intPreferencesKey("time_limit_minutes")
        val TIME_LIMIT_SECONDS = intPreferencesKey("time_limit_seconds")
        val MAX_FILE_SIZE_ENABLED = booleanPreferencesKey("max_file_size_enabled")
        val MAX_FILE_SIZE_MB = intPreferencesKey("max_file_size_mb")
        val LOOP_RECORDING = booleanPreferencesKey("loop_recording")
        val LOOP_FIX = booleanPreferencesKey("loop_fix")
        val DASH_CAM_MODE = booleanPreferencesKey("dash_cam_mode")
        val DASH_CAM_KEEP = intPreferencesKey("dash_cam_keep")

        val NOTIFY_COMPLETE = booleanPreferencesKey("notify_complete")
        val VIBRATE_START = booleanPreferencesKey("vibrate_start")
        val VIBRATE_STOP = booleanPreferencesKey("vibrate_stop")
        val ENABLE_DND = booleanPreferencesKey("enable_dnd")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val NOTIF_PAUSE = booleanPreferencesKey("notif_pause")
        val NOTIF_TORCH = booleanPreferencesKey("notif_torch")
        val VOLUME_KEY_TOGGLE = booleanPreferencesKey("volume_key_toggle")
        val NOTIF_TITLE = stringPreferencesKey("notif_title")
        val NOTIF_SUBTITLE = stringPreferencesKey("notif_subtitle")

        val HIDE_IN_APP = booleanPreferencesKey("hide_in_app")
        val HIDE_FROM_SYSTEM = booleanPreferencesKey("hide_from_system")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val VAULT_PIN_ENABLED = booleanPreferencesKey("vault_pin_enabled")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val ENCRYPT_HIDDEN = booleanPreferencesKey("encrypt_hidden")
        val AUTO_HIDE_NEW = booleanPreferencesKey("auto_hide_new")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
    }

    val settingsFlow: Flow<RecorderSettings> = context.settingsDataStore.data.map { p ->
        RecorderSettings(
            cameraApi = enumOrDefault(p[Keys.CAMERA_API], CameraApiOption.CAMERA2),
            defaultCamera = enumOrDefault(p[Keys.DEFAULT_CAMERA], CameraLensOption.REAR),
            macroLensFix = p[Keys.MACRO_FIX] ?: false,
            flashEnabled = p[Keys.FLASH_ENABLED] ?: false,
            autofocusMode = enumOrDefault(p[Keys.AUTOFOCUS], AutofocusOption.CONTINUOUS_VIDEO),
            noiseReduction = enumOrDefault(p[Keys.NOISE_REDUCTION], NoiseReductionOption.DEFAULT),
            videoStabilization = p[Keys.STABILIZATION] ?: true,
            previewMode = p[Keys.PREVIEW_MODE] ?: true,
            showChronometer = p[Keys.SHOW_CHRONOMETER] ?: true,
            zoomRatio = p[Keys.ZOOM_RATIO] ?: 1.0f,
            whiteBalance = enumOrDefault(p[Keys.WHITE_BALANCE], WhiteBalanceOption.AUTO),
            colorEffect = enumOrDefault(p[Keys.COLOR_EFFECT], ColorEffectOption.NONE),
            nightVision = p[Keys.NIGHT_VISION] ?: false,
            exposureEv = p[Keys.EXPOSURE_EV] ?: 0.0f,
            autoSceneAdjustment = p[Keys.AUTO_SCENE] ?: true,
            autoLowLightFps = p[Keys.AUTO_LOW_LIGHT_FPS] ?: true,
            autoAntiBanding = p[Keys.AUTO_ANTIBANDING] ?: true,
            autoTorchInDark = p[Keys.AUTO_TORCH_DARK] ?: false,
            antiFreezeBlackScreen = p[Keys.ANTI_FREEZE] ?: false,

            fileNamePattern = p[Keys.FILE_PATTERN] ?: "yyyy_MM_dd_HH_mm_ss",
            filePrefix = p[Keys.FILE_PREFIX] ?: "PR",
            saveGpsLocation = p[Keys.SAVE_GPS] ?: false,
            videoOrientation = enumOrDefault(p[Keys.ORIENTATION], OrientationOption.AUTO),
            videoResolution = enumOrDefault(p[Keys.RESOLUTION], ResolutionOption.FHD_1080),
            fixAspectRatio = p[Keys.FIX_ASPECT] ?: false,
            frameRate = enumOrDefault(p[Keys.FRAME_RATE], FrameRateOption.DEFAULT),
            videoBitrate = enumOrDefault(p[Keys.VIDEO_BITRATE], VideoBitrateOption.DEFAULT),
            videoCodec = enumOrDefault(p[Keys.VIDEO_CODEC], VideoCodecOption.DEFAULT),
            audioSource = enumOrDefault(p[Keys.AUDIO_SOURCE], AudioSourceOption.CAMCORDER),
            audioBitrate = enumOrDefault(p[Keys.AUDIO_BITRATE], AudioBitrateOption.DEFAULT),
            audioSampleRate = enumOrDefault(p[Keys.AUDIO_SAMPLE_RATE], AudioSampleRateOption.DEFAULT),
            muteAudio = p[Keys.MUTE_AUDIO] ?: false,

            timeLimitEnabled = p[Keys.TIME_LIMIT_ENABLED] ?: false,
            timeLimitMinutes = p[Keys.TIME_LIMIT_MINUTES] ?: 60,
            timeLimitSeconds = p[Keys.TIME_LIMIT_SECONDS] ?: 0,
            maxFileSizeEnabled = p[Keys.MAX_FILE_SIZE_ENABLED] ?: false,
            maxFileSizeMb = p[Keys.MAX_FILE_SIZE_MB] ?: 300,
            loopRecording = p[Keys.LOOP_RECORDING] ?: false,
            loopFixMode = p[Keys.LOOP_FIX] ?: false,
            dashCamMode = p[Keys.DASH_CAM_MODE] ?: false,
            dashCamKeepCount = p[Keys.DASH_CAM_KEEP] ?: 5,

            notifyOnComplete = p[Keys.NOTIFY_COMPLETE] ?: true,
            vibrateOnStart = p[Keys.VIBRATE_START] ?: true,
            vibrateOnStop = p[Keys.VIBRATE_STOP] ?: true,
            enableDndWhileRecording = p[Keys.ENABLE_DND] ?: false,
            shutterSound = p[Keys.SHUTTER_SOUND] ?: false,
            showPauseResumeInNotification = p[Keys.NOTIF_PAUSE] ?: true,
            showTorchInNotification = p[Keys.NOTIF_TORCH] ?: true,
            volumeKeyToggle = p[Keys.VOLUME_KEY_TOGGLE] ?: false,
            notificationTitle = p[Keys.NOTIF_TITLE] ?: "Pulserecc • Gravando",
            notificationSubtitle = p[Keys.NOTIF_SUBTITLE] ?: "Toque para abrir os controles",

            hideInAppGallery = p[Keys.HIDE_IN_APP] ?: false,
            hideFromSystemGallery = p[Keys.HIDE_FROM_SYSTEM] ?: false,
            pinLockEnabled = p[Keys.PIN_ENABLED] ?: false,
            pinHash = p[Keys.PIN_HASH] ?: "",
            pinSalt = p[Keys.PIN_SALT] ?: "",
            vaultSeparatePinEnabled = p[Keys.VAULT_PIN_ENABLED] ?: false,
            vaultPinHash = p[Keys.VAULT_PIN_HASH] ?: "",
            vaultPinSalt = p[Keys.VAULT_PIN_SALT] ?: "",
            encryptHiddenVideos = p[Keys.ENCRYPT_HIDDEN] ?: true,
            autoHideNewRecordings = p[Keys.AUTO_HIDE_NEW] ?: false,
            blockScreenshotsInVault = p[Keys.BLOCK_SCREENSHOTS] ?: true,

            themeMode = enumOrDefault(p[Keys.THEME_MODE], ThemeModeOption.SYSTEM),
            accentColor = enumOrDefault(p[Keys.ACCENT_COLOR], AccentColorOption.CRIMSON),
            updateChannel = enumOrDefault(p[Keys.UPDATE_CHANNEL], UpdateChannelOption.GITHUB),
            githubRepoSlug = p[Keys.GITHUB_REPO_SLUG] ?: ""
        )
    }

    suspend fun getCurrent(): RecorderSettings = settingsFlow.first()

    suspend fun update(transform: (RecorderSettings) -> RecorderSettings) {
        context.settingsDataStore.edit { p ->
            val current = RecorderSettings(
                cameraApi = enumOrDefault(p[Keys.CAMERA_API], CameraApiOption.CAMERA2),
                defaultCamera = enumOrDefault(p[Keys.DEFAULT_CAMERA], CameraLensOption.REAR),
                macroLensFix = p[Keys.MACRO_FIX] ?: false,
                flashEnabled = p[Keys.FLASH_ENABLED] ?: false,
                autofocusMode = enumOrDefault(p[Keys.AUTOFOCUS], AutofocusOption.CONTINUOUS_VIDEO),
                noiseReduction = enumOrDefault(p[Keys.NOISE_REDUCTION], NoiseReductionOption.DEFAULT),
                videoStabilization = p[Keys.STABILIZATION] ?: true,
                previewMode = p[Keys.PREVIEW_MODE] ?: true,
                showChronometer = p[Keys.SHOW_CHRONOMETER] ?: true,
                zoomRatio = p[Keys.ZOOM_RATIO] ?: 1.0f,
                whiteBalance = enumOrDefault(p[Keys.WHITE_BALANCE], WhiteBalanceOption.AUTO),
                colorEffect = enumOrDefault(p[Keys.COLOR_EFFECT], ColorEffectOption.NONE),
                nightVision = p[Keys.NIGHT_VISION] ?: false,
                exposureEv = p[Keys.EXPOSURE_EV] ?: 0.0f,
                autoSceneAdjustment = p[Keys.AUTO_SCENE] ?: true,
                autoLowLightFps = p[Keys.AUTO_LOW_LIGHT_FPS] ?: true,
                autoAntiBanding = p[Keys.AUTO_ANTIBANDING] ?: true,
                autoTorchInDark = p[Keys.AUTO_TORCH_DARK] ?: false,
                antiFreezeBlackScreen = p[Keys.ANTI_FREEZE] ?: false,
                fileNamePattern = p[Keys.FILE_PATTERN] ?: "yyyy_MM_dd_HH_mm_ss",
                filePrefix = p[Keys.FILE_PREFIX] ?: "PR",
                saveGpsLocation = p[Keys.SAVE_GPS] ?: false,
                videoOrientation = enumOrDefault(p[Keys.ORIENTATION], OrientationOption.AUTO),
                videoResolution = enumOrDefault(p[Keys.RESOLUTION], ResolutionOption.FHD_1080),
                fixAspectRatio = p[Keys.FIX_ASPECT] ?: false,
                frameRate = enumOrDefault(p[Keys.FRAME_RATE], FrameRateOption.DEFAULT),
                videoBitrate = enumOrDefault(p[Keys.VIDEO_BITRATE], VideoBitrateOption.DEFAULT),
                videoCodec = enumOrDefault(p[Keys.VIDEO_CODEC], VideoCodecOption.DEFAULT),
                audioSource = enumOrDefault(p[Keys.AUDIO_SOURCE], AudioSourceOption.CAMCORDER),
                audioBitrate = enumOrDefault(p[Keys.AUDIO_BITRATE], AudioBitrateOption.DEFAULT),
                audioSampleRate = enumOrDefault(p[Keys.AUDIO_SAMPLE_RATE], AudioSampleRateOption.DEFAULT),
                muteAudio = p[Keys.MUTE_AUDIO] ?: false,
                timeLimitEnabled = p[Keys.TIME_LIMIT_ENABLED] ?: false,
                timeLimitMinutes = p[Keys.TIME_LIMIT_MINUTES] ?: 60,
                timeLimitSeconds = p[Keys.TIME_LIMIT_SECONDS] ?: 0,
                maxFileSizeEnabled = p[Keys.MAX_FILE_SIZE_ENABLED] ?: false,
                maxFileSizeMb = p[Keys.MAX_FILE_SIZE_MB] ?: 300,
                loopRecording = p[Keys.LOOP_RECORDING] ?: false,
                loopFixMode = p[Keys.LOOP_FIX] ?: false,
                dashCamMode = p[Keys.DASH_CAM_MODE] ?: false,
                dashCamKeepCount = p[Keys.DASH_CAM_KEEP] ?: 5,
                notifyOnComplete = p[Keys.NOTIFY_COMPLETE] ?: true,
                vibrateOnStart = p[Keys.VIBRATE_START] ?: true,
                vibrateOnStop = p[Keys.VIBRATE_STOP] ?: true,
                enableDndWhileRecording = p[Keys.ENABLE_DND] ?: false,
                shutterSound = p[Keys.SHUTTER_SOUND] ?: false,
                showPauseResumeInNotification = p[Keys.NOTIF_PAUSE] ?: true,
                showTorchInNotification = p[Keys.NOTIF_TORCH] ?: true,
                volumeKeyToggle = p[Keys.VOLUME_KEY_TOGGLE] ?: false,
                notificationTitle = p[Keys.NOTIF_TITLE] ?: "Pulserecc • Gravando",
                notificationSubtitle = p[Keys.NOTIF_SUBTITLE] ?: "Toque para abrir os controles",
                hideInAppGallery = p[Keys.HIDE_IN_APP] ?: false,
                hideFromSystemGallery = p[Keys.HIDE_FROM_SYSTEM] ?: false,
                pinLockEnabled = p[Keys.PIN_ENABLED] ?: false,
                pinHash = p[Keys.PIN_HASH] ?: "",
                pinSalt = p[Keys.PIN_SALT] ?: "",
                vaultSeparatePinEnabled = p[Keys.VAULT_PIN_ENABLED] ?: false,
                vaultPinHash = p[Keys.VAULT_PIN_HASH] ?: "",
                vaultPinSalt = p[Keys.VAULT_PIN_SALT] ?: "",
                encryptHiddenVideos = p[Keys.ENCRYPT_HIDDEN] ?: true,
                autoHideNewRecordings = p[Keys.AUTO_HIDE_NEW] ?: false,
                blockScreenshotsInVault = p[Keys.BLOCK_SCREENSHOTS] ?: true,
                themeMode = enumOrDefault(p[Keys.THEME_MODE], ThemeModeOption.SYSTEM),
                accentColor = enumOrDefault(p[Keys.ACCENT_COLOR], AccentColorOption.CRIMSON),
                updateChannel = enumOrDefault(p[Keys.UPDATE_CHANNEL], UpdateChannelOption.GITHUB),
                githubRepoSlug = p[Keys.GITHUB_REPO_SLUG] ?: ""
            )
            val updated = transform(current)
            p[Keys.CAMERA_API] = updated.cameraApi.name
            p[Keys.DEFAULT_CAMERA] = updated.defaultCamera.name
            p[Keys.MACRO_FIX] = updated.macroLensFix
            p[Keys.FLASH_ENABLED] = updated.flashEnabled
            p[Keys.AUTOFOCUS] = updated.autofocusMode.name
            p[Keys.NOISE_REDUCTION] = updated.noiseReduction.name
            p[Keys.STABILIZATION] = updated.videoStabilization
            p[Keys.PREVIEW_MODE] = updated.previewMode
            p[Keys.SHOW_CHRONOMETER] = updated.showChronometer
            p[Keys.ZOOM_RATIO] = updated.zoomRatio
            p[Keys.WHITE_BALANCE] = updated.whiteBalance.name
            p[Keys.COLOR_EFFECT] = updated.colorEffect.name
            p[Keys.NIGHT_VISION] = updated.nightVision
            p[Keys.EXPOSURE_EV] = updated.exposureEv
            p[Keys.AUTO_SCENE] = updated.autoSceneAdjustment
            p[Keys.AUTO_LOW_LIGHT_FPS] = updated.autoLowLightFps
            p[Keys.AUTO_ANTIBANDING] = updated.autoAntiBanding
            p[Keys.AUTO_TORCH_DARK] = updated.autoTorchInDark
            p[Keys.ANTI_FREEZE] = updated.antiFreezeBlackScreen

            p[Keys.FILE_PATTERN] = updated.fileNamePattern
            p[Keys.FILE_PREFIX] = updated.filePrefix
            p[Keys.SAVE_GPS] = updated.saveGpsLocation
            p[Keys.ORIENTATION] = updated.videoOrientation.name
            p[Keys.RESOLUTION] = updated.videoResolution.name
            p[Keys.FIX_ASPECT] = updated.fixAspectRatio
            p[Keys.FRAME_RATE] = updated.frameRate.name
            p[Keys.VIDEO_BITRATE] = updated.videoBitrate.name
            p[Keys.VIDEO_CODEC] = updated.videoCodec.name
            p[Keys.AUDIO_SOURCE] = updated.audioSource.name
            p[Keys.AUDIO_BITRATE] = updated.audioBitrate.name
            p[Keys.AUDIO_SAMPLE_RATE] = updated.audioSampleRate.name
            p[Keys.MUTE_AUDIO] = updated.muteAudio

            p[Keys.TIME_LIMIT_ENABLED] = updated.timeLimitEnabled
            p[Keys.TIME_LIMIT_MINUTES] = updated.timeLimitMinutes
            p[Keys.TIME_LIMIT_SECONDS] = updated.timeLimitSeconds
            p[Keys.MAX_FILE_SIZE_ENABLED] = updated.maxFileSizeEnabled
            p[Keys.MAX_FILE_SIZE_MB] = updated.maxFileSizeMb
            p[Keys.LOOP_RECORDING] = updated.loopRecording
            p[Keys.LOOP_FIX] = updated.loopFixMode
            p[Keys.DASH_CAM_MODE] = updated.dashCamMode
            p[Keys.DASH_CAM_KEEP] = updated.dashCamKeepCount

            p[Keys.NOTIFY_COMPLETE] = updated.notifyOnComplete
            p[Keys.VIBRATE_START] = updated.vibrateOnStart
            p[Keys.VIBRATE_STOP] = updated.vibrateOnStop
            p[Keys.ENABLE_DND] = updated.enableDndWhileRecording
            p[Keys.SHUTTER_SOUND] = updated.shutterSound
            p[Keys.NOTIF_PAUSE] = updated.showPauseResumeInNotification
            p[Keys.NOTIF_TORCH] = updated.showTorchInNotification
            p[Keys.VOLUME_KEY_TOGGLE] = updated.volumeKeyToggle
            p[Keys.NOTIF_TITLE] = updated.notificationTitle
            p[Keys.NOTIF_SUBTITLE] = updated.notificationSubtitle

            p[Keys.HIDE_IN_APP] = updated.hideInAppGallery
            p[Keys.HIDE_FROM_SYSTEM] = updated.hideFromSystemGallery
            p[Keys.PIN_ENABLED] = updated.pinLockEnabled
            p[Keys.PIN_HASH] = updated.pinHash
            p[Keys.PIN_SALT] = updated.pinSalt
            p[Keys.VAULT_PIN_ENABLED] = updated.vaultSeparatePinEnabled
            p[Keys.VAULT_PIN_HASH] = updated.vaultPinHash
            p[Keys.VAULT_PIN_SALT] = updated.vaultPinSalt
            p[Keys.ENCRYPT_HIDDEN] = updated.encryptHiddenVideos
            p[Keys.AUTO_HIDE_NEW] = updated.autoHideNewRecordings
            p[Keys.BLOCK_SCREENSHOTS] = updated.blockScreenshotsInVault

            p[Keys.THEME_MODE] = updated.themeMode.name
            p[Keys.ACCENT_COLOR] = updated.accentColor.name
            p[Keys.UPDATE_CHANNEL] = updated.updateChannel.name
            p[Keys.GITHUB_REPO_SLUG] = updated.githubRepoSlug
        }
    }

    suspend fun setPin(newPin: String, enableLock: Boolean = true) {
        val salt = SecurePinHasher.generateSalt()
        val hash = SecurePinHasher.hashPin(newPin, salt)
        update { it.copy(pinSalt = salt, pinHash = hash, pinLockEnabled = enableLock) }
    }

    suspend fun disablePin() {
        update { it.copy(pinLockEnabled = false) }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val s = getCurrent()
        return SecurePinHasher.verify(pin, s.pinSalt, s.pinHash)
    }

    suspend fun setVaultPin(newPin: String, enableLock: Boolean = true) {
        val salt = SecurePinHasher.generateSalt()
        val hash = SecurePinHasher.hashPin(newPin, salt)
        update { it.copy(vaultPinSalt = salt, vaultPinHash = hash, vaultSeparatePinEnabled = enableLock) }
    }

    suspend fun disableVaultPin() {
        update { it.copy(vaultSeparatePinEnabled = false) }
    }

    suspend fun verifyVaultPin(pin: String): Boolean {
        val s = getCurrent()
        return SecurePinHasher.verify(pin, s.vaultPinSalt, s.vaultPinHash)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
