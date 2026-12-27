package com.example.data.model

enum class CameraLensOption(val label: String) {
    REAR("Câmera Traseira"),
    FRONT("Câmera Frontal")
}

enum class CameraApiOption(val label: String) {
    CAMERA2("API Camera2 (CameraX)"),
    COMPAT("Modo Compatibilidade")
}

enum class AutofocusOption(val label: String) {
    CONTINUOUS_VIDEO("Vídeo contínuo"),
    AUTO("Automático"),
    LOCKED("Foco travado")
}

enum class NoiseReductionOption(val label: String) {
    DEFAULT("Padrão"),
    HIGH_QUALITY("Alta qualidade"),
    FAST("Rápido"),
    OFF("Desligado")
}

enum class WhiteBalanceOption(val label: String) {
    AUTO("Automático"),
    INCANDESCENT("Incandescente"),
    FLUORESCENT("Fluorescente"),
    DAYLIGHT("Luz do dia"),
    CLOUDY("Nublado")
}

enum class ColorEffectOption(val label: String) {
    NONE("Nenhum"),
    MONO("Preto e branco"),
    SEPIA("Sépia"),
    VIVID("Vívido")
}

enum class OrientationOption(val label: String) {
    AUTO("Automático"),
    PORTRAIT("Retrato (vertical)"),
    LANDSCAPE("Paisagem (horizontal)")
}

enum class ResolutionOption(val label: String, val shortLabel: String) {
    HIGHEST("Qualidade mais alta", "MAX"),
    UHD_4K("4K Ultra HD (2160p)", "4K"),
    FHD_1080("Full HD (1080p)", "1080p"),
    HD_720("HD (720p)", "720p"),
    SD_480("SD (480p)", "480p")
}

enum class FrameRateOption(val label: String, val fps: Int) {
    DEFAULT("Padrão", 30),
    FPS_24("24 fps (cinema)", 24),
    FPS_30("30 fps (equilibrado)", 30),
    FPS_60("60 fps (fluido)", 60)
}

enum class VideoBitrateOption(val label: String, val bps: Int) {
    DEFAULT("Padrão", 0),
    MBPS_4("4 Mbps (leve)", 4_000_000),
    MBPS_8("8 Mbps (bom)", 8_000_000),
    MBPS_12("12 Mbps (alto)", 12_000_000),
    MBPS_20("20 Mbps (estúdio)", 20_000_000)
}

enum class VideoCodecOption(val label: String) {
    DEFAULT("Padrão (H.264)"),
    H264("H.264 / AVC"),
    H265("H.265 / HEVC")
}

enum class AudioSourceOption(val label: String) {
    CAMCORDER("Camcorder (microfone)"),
    MIC("Microfone principal"),
    UNPROCESSED("Sem processamento")
}

enum class AudioBitrateOption(val label: String, val bps: Int) {
    DEFAULT("Padrão", 0),
    KBPS_96("96 kbps", 96_000),
    KBPS_128("128 kbps", 128_000),
    KBPS_192("192 kbps", 192_000),
    KBPS_256("256 kbps", 256_000)
}

enum class AudioSampleRateOption(val label: String, val hz: Int) {
    DEFAULT("Padrão", 0),
    HZ_44100("44,1 kHz", 44_100),
    HZ_48000("48 kHz", 48_000)
}

enum class ThemeModeOption(val label: String) {
    SYSTEM("Seguir o sistema"),
    DARK("Escuro (Estúdio)"),
    LIGHT("Claro")
}

enum class AccentColorOption(val label: String) {
    CRIMSON("Carmim Estúdio"),
    EMERALD("Verde Esmeralda"),
    AZURE("Azul Sinal")
}

enum class UpdateChannelOption(val label: String) {
    GITHUB("GitHub Releases"),
    PLAY_STORE("Google Play")
}

data class RecorderSettings(
    // Visualização e Câmera
    val cameraApi: CameraApiOption = CameraApiOption.CAMERA2,
    val defaultCamera: CameraLensOption = CameraLensOption.REAR,
    val macroLensFix: Boolean = false,
    val flashEnabled: Boolean = false,
    val autofocusMode: AutofocusOption = AutofocusOption.CONTINUOUS_VIDEO,
    val noiseReduction: NoiseReductionOption = NoiseReductionOption.DEFAULT,
    val videoStabilization: Boolean = true,
    val previewMode: Boolean = true,
    val showChronometer: Boolean = true,
    val zoomRatio: Float = 1.0f,
    val whiteBalance: WhiteBalanceOption = WhiteBalanceOption.AUTO,
    val colorEffect: ColorEffectOption = ColorEffectOption.NONE,
    val nightVision: Boolean = false,
    val exposureEv: Float = 0.0f,
    val autoSceneAdjustment: Boolean = true,
    val autoLowLightFps: Boolean = true,
    val autoAntiBanding: Boolean = true,
    val autoTorchInDark: Boolean = false,
    val antiFreezeBlackScreen: Boolean = false,

    // Vídeo e Áudio
    val fileNamePattern: String = "yyyy_MM_dd_HH_mm_ss",
    val filePrefix: String = "PR",
    val saveGpsLocation: Boolean = false,
    val videoOrientation: OrientationOption = OrientationOption.AUTO,
    val videoResolution: ResolutionOption = ResolutionOption.FHD_1080,
    val fixAspectRatio: Boolean = false,
    val frameRate: FrameRateOption = FrameRateOption.DEFAULT,
    val videoBitrate: VideoBitrateOption = VideoBitrateOption.DEFAULT,
    val videoCodec: VideoCodecOption = VideoCodecOption.DEFAULT,
    val audioSource: AudioSourceOption = AudioSourceOption.CAMCORDER,
    val audioBitrate: AudioBitrateOption = AudioBitrateOption.DEFAULT,
    val audioSampleRate: AudioSampleRateOption = AudioSampleRateOption.DEFAULT,
    val muteAudio: Boolean = false,

    // Loop e Dash Cam
    val timeLimitEnabled: Boolean = false,
    val timeLimitMinutes: Int = 60,
    val timeLimitSeconds: Int = 0,
    val maxFileSizeEnabled: Boolean = false,
    val maxFileSizeMb: Int = 300,
    val loopRecording: Boolean = false,
    val loopFixMode: Boolean = false,
    val dashCamMode: Boolean = false,
    val dashCamKeepCount: Int = 5,

    // Geral e Notificações
    val notifyOnComplete: Boolean = true,
    val vibrateOnStart: Boolean = true,
    val vibrateOnStop: Boolean = true,
    val enableDndWhileRecording: Boolean = false,
    val shutterSound: Boolean = false,
    val showPauseResumeInNotification: Boolean = true,
    val showTorchInNotification: Boolean = true,
    val volumeKeyToggle: Boolean = false,
    val notificationTitle: String = "Pulserecc • Gravando",
    val notificationSubtitle: String = "Toque para abrir os controles",

    // Segurança e Privacidade
    val hideInAppGallery: Boolean = false,
    val hideFromSystemGallery: Boolean = false,
    val pinLockEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val vaultSeparatePinEnabled: Boolean = false,
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val encryptHiddenVideos: Boolean = true,
    val autoHideNewRecordings: Boolean = false,
    val blockScreenshotsInVault: Boolean = true,

    // Aparência
    val themeMode: ThemeModeOption = ThemeModeOption.SYSTEM,
    val accentColor: AccentColorOption = AccentColorOption.CRIMSON,

    // Atualizações
    val updateChannel: UpdateChannelOption = UpdateChannelOption.GITHUB,
    val githubRepoSlug: String = ""
)

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    STOPPING
}

enum class LightEnvironment(val label: String) {
    BRIGHT("Muito claro"),
    BALANCED("Equilibrado"),
    LOW_LIGHT("Pouca luz"),
    DARK("Escuro")
}

data class RecordingSessionState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMillis: Long = 0L,
    val activeCamera: CameraLensOption = CameraLensOption.REAR,
    val isMuted: Boolean = false,
    val isTorchOn: Boolean = false,
    val activeFileName: String = "",
    val recordedBytes: Long = 0L,
    val segmentNumber: Int = 1,
    val isDashCamSession: Boolean = false,
    val scheduledDurationSeconds: Int? = null,
    val detectedLightEnv: LightEnvironment = LightEnvironment.BALANCED,
    val autoExposureAppliedEv: Float = 0f,
    val ambientLux: Float? = null,
    val errorMessage: String? = null
)

data class StorageInfo(
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val usedByAppBytes: Long = 0L,
    val storagePath: String = ""
)
