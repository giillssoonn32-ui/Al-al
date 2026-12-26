package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PulseRecApp
import com.example.data.local.RecordingEntity
import com.example.data.local.ScheduleEntity
import com.example.data.local.isEncrypted
import com.example.data.model.CameraLensOption
import com.example.data.model.RecorderSettings
import com.example.data.model.RecordingPhase
import com.example.data.model.RecordingSessionState
import com.example.data.model.StorageInfo
import com.example.service.RecordingService
import com.example.util.ScheduleAlarmHelper
import com.example.util.VaultCryptoManager
import com.example.util.VideoThumbnailLoader
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class AppDestination(val label: String) {
    RECORDER("Gravar"),
    GALLERY("Vídeos"),
    SCHEDULE("Agenda"),
    SETTINGS("Ajustes")
}

class PulseRecViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PulseRecApp
    private val settingsRepo = app.settingsRepository
    private val recordingRepo = app.recordingRepository

    val settings: StateFlow<RecorderSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecorderSettings())

    val recordings: StateFlow<List<RecordingEntity>> = recordingRepo.recordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val schedules: StateFlow<List<ScheduleEntity>> = recordingRepo.schedules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessionState: StateFlow<RecordingSessionState> = RecordingService.sessionState

    private val _storageInfo = MutableStateFlow(StorageInfo())
    val storageInfo: StateFlow<StorageInfo> = _storageInfo.asStateFlow()

    private val _isUnlocked = MutableStateFlow(true)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(true)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _isVaultBusy = MutableStateFlow(false)
    val isVaultBusy: StateFlow<Boolean> = _isVaultBusy.asStateFlow()

    private val _blackScreenActive = MutableStateFlow(false)
    val blackScreenActive: StateFlow<Boolean> = _blackScreenActive.asStateFlow()

    private val _selectedCamera = MutableStateFlow(CameraLensOption.REAR)
    val selectedCamera: StateFlow<CameraLensOption> = _selectedCamera.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            VaultCryptoManager.clearTempPlaybackDir(app)
            val initial = settingsRepo.settingsFlow.first()
            _selectedCamera.value = initial.defaultCamera
            _isUnlocked.value = !initial.pinLockEnabled || initial.pinHash.isEmpty()
            _isVaultUnlocked.value = !initial.vaultSeparatePinEnabled || initial.vaultPinHash.isEmpty()
            recordingRepo.applySystemHideFlag(initial.hideFromSystemGallery)
            recordingRepo.syncWithDisk()
            refreshStorage()
        }
        viewModelScope.launch {
            sessionState.collect { s ->
                if (s.phase == RecordingPhase.IDLE) {
                    refreshStorage()
                    if (_blackScreenActive.value) _blackScreenActive.value = false
                }
                s.errorMessage?.let { msg ->
                    _messages.emit(msg)
                    RecordingService.clearError()
                }
            }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            _storageInfo.value = recordingRepo.getStorageInfo()
        }
    }

    fun syncRecordings() {
        viewModelScope.launch {
            recordingRepo.syncWithDisk()
            refreshStorage()
        }
    }

    fun updateSettings(transform: (RecorderSettings) -> RecorderSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
            val latest = settingsRepo.getCurrent()
            recordingRepo.applySystemHideFlag(latest.hideFromSystemGallery)
            if (sessionState.value.phase == RecordingPhase.IDLE) {
                _selectedCamera.value = latest.defaultCamera
            }
        }
    }

    fun toggleSelectedCamera() {
        val phase = sessionState.value.phase
        if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
            RecordingService.sendAction(app, RecordingService.ACTION_SWITCH_CAMERA)
        } else {
            val next = if (_selectedCamera.value == CameraLensOption.REAR) {
                CameraLensOption.FRONT
            } else {
                CameraLensOption.REAR
            }
            _selectedCamera.value = next
            updateSettings { it.copy(defaultCamera = next) }
        }
    }

    fun setCameraLens(lens: CameraLensOption) {
        _selectedCamera.value = lens
        updateSettings { it.copy(defaultCamera = lens) }
    }

    fun toggleMuteQuick() {
        updateSettings { it.copy(muteAudio = !it.muteAudio) }
    }

    fun togglePreviewQuick() {
        updateSettings { it.copy(previewMode = !it.previewMode) }
    }

    fun toggleFlashQuick() {
        val phase = sessionState.value.phase
        if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
            RecordingService.sendAction(app, RecordingService.ACTION_TOGGLE_TORCH)
        } else {
            updateSettings { it.copy(flashEnabled = !it.flashEnabled) }
        }
    }

    fun setZoomQuick(zoom: Float) {
        updateSettings { it.copy(zoomRatio = zoom) }
        if (sessionState.value.phase == RecordingPhase.RECORDING ||
            sessionState.value.phase == RecordingPhase.PAUSED
        ) {
            RecordingService.setZoom(app, zoom)
        }
    }

    fun setExposureQuick(ev: Float) {
        updateSettings { it.copy(exposureEv = ev) }
        if (sessionState.value.phase == RecordingPhase.RECORDING ||
            sessionState.value.phase == RecordingPhase.PAUSED
        ) {
            RecordingService.setExposure(app, ev)
        }
    }

    fun setBlackScreenActive(active: Boolean) {
        _blackScreenActive.value = active
    }

    fun startRecording(cameraOverride: CameraLensOption? = null, durationSec: Int? = null) {
        val targetLens = cameraOverride ?: _selectedCamera.value
        _selectedCamera.value = targetLens
        RecordingService.startRecording(app, targetLens, durationSec)
        if (settings.value.antiFreezeBlackScreen) {
            _blackScreenActive.value = true
        }
    }

    fun pauseOrResumeRecording() {
        when (sessionState.value.phase) {
            RecordingPhase.RECORDING -> RecordingService.sendAction(app, RecordingService.ACTION_PAUSE)
            RecordingPhase.PAUSED -> RecordingService.sendAction(app, RecordingService.ACTION_RESUME)
            else -> Unit
        }
    }

    fun stopRecording() {
        RecordingService.sendAction(app, RecordingService.ACTION_STOP)
        _blackScreenActive.value = false
    }

    fun toggleFavorite(entity: RecordingEntity) {
        viewModelScope.launch { recordingRepo.toggleFavorite(entity) }
    }

    fun toggleHidden(entity: RecordingEntity) {
        viewModelScope.launch {
            _isVaultBusy.value = true
            try {
                val encrypt = settings.value.encryptHiddenVideos
                val updated = recordingRepo.toggleHidden(entity, encryptWhenHiding = encrypt)
                refreshStorage()
                val msg = when {
                    !entity.isHidden && updated.isEncrypted -> "Vídeo criptografado (AES-256) e movido para Ocultos"
                    !entity.isHidden -> "Vídeo movido para Ocultos"
                    entity.isEncrypted && !updated.isEncrypted -> "Vídeo descriptografado e visível na galeria"
                    else -> "Vídeo visível na galeria"
                }
                _messages.emit(msg)
            } finally {
                _isVaultBusy.value = false
            }
        }
    }

    suspend fun loadThumbnail(entity: RecordingEntity): Bitmap? {
        return if (entity.isEncrypted) {
            VaultCryptoManager.loadEncryptedThumbnail(app, File(entity.filePath))
        } else {
            VideoThumbnailLoader.load(entity.filePath)
        }
    }

    fun prepareVideoForPlayback(entity: RecordingEntity, onReady: (File?) -> Unit) {
        viewModelScope.launch {
            if (entity.isEncrypted) _isVaultBusy.value = true
            try {
                val file = recordingRepo.preparePlaybackFile(entity)
                if (file == null) _messages.emit("Não foi possível abrir este vídeo protegido.")
                onReady(file)
            } finally {
                _isVaultBusy.value = false
            }
        }
    }

    fun cleanupPlaybackTemp() {
        viewModelScope.launch {
            VaultCryptoManager.clearTempPlaybackDir(app)
        }
    }

    fun renameRecording(entity: RecordingEntity, newName: String) {
        viewModelScope.launch {
            recordingRepo.renameRecording(entity, newName)
            _messages.emit("Nome atualizado")
        }
    }

    fun deleteRecording(entity: RecordingEntity) {
        viewModelScope.launch {
            VideoThumbnailLoader.evict(entity.filePath)
            recordingRepo.deleteRecording(entity)
            refreshStorage()
            _messages.emit("Vídeo excluído")
        }
    }

    fun exportToGallery(entity: RecordingEntity) {
        viewModelScope.launch {
            if (entity.isEncrypted) _isVaultBusy.value = true
            try {
                val ok = recordingRepo.exportToSystemGallery(entity)
                _messages.emit(
                    if (ok) "Cópia salva na Galeria do telefone"
                    else "Não foi possível exportar o vídeo"
                )
            } finally {
                _isVaultBusy.value = false
            }
        }
    }

    fun prepareShareIntent(entity: RecordingEntity, onReady: (Intent?) -> Unit) {
        viewModelScope.launch {
            if (entity.isEncrypted) _isVaultBusy.value = true
            try {
                val file = recordingRepo.preparePlaybackFile(entity)
                if (file == null || !file.exists()) {
                    onReady(null)
                    return@launch
                }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onReady(intent)
            } finally {
                _isVaultBusy.value = false
            }
        }
    }

    fun saveSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch {
            val id = recordingRepo.saveSchedule(schedule)
            val saved = schedule.copy(id = id)
            if (saved.isEnabled) {
                val ok = ScheduleAlarmHelper.scheduleAlarm(app, saved)
                _messages.emit(if (ok) "Gravação agendada com sucesso" else "Horário inválido — escolha uma data futura")
            } else {
                ScheduleAlarmHelper.cancelAlarm(app, id)
                _messages.emit("Agendamento salvo (pausado)")
            }
        }
    }

    fun toggleSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch {
            val updated = schedule.copy(isEnabled = !schedule.isEnabled)
            recordingRepo.updateSchedule(updated)
            if (updated.isEnabled) {
                val ok = ScheduleAlarmHelper.scheduleAlarm(app, updated)
                if (!ok) {
                    recordingRepo.updateSchedule(updated.copy(isEnabled = false))
                    _messages.emit("Este horário já passou. Edite a data.")
                }
            } else {
                ScheduleAlarmHelper.cancelAlarm(app, schedule.id)
            }
        }
    }

    fun deleteSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch {
            ScheduleAlarmHelper.cancelAlarm(app, schedule.id)
            recordingRepo.deleteSchedule(schedule.id)
            _messages.emit("Agendamento removido")
        }
    }

    fun verifyPinAndUnlock(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = settingsRepo.verifyPin(pin)
            if (ok) _isUnlocked.value = true
            onResult(ok)
        }
    }

    fun saveNewPin(pin: String) {
        viewModelScope.launch {
            settingsRepo.setPin(pin, enableLock = true)
            _isUnlocked.value = true
            _messages.emit("Bloqueio por PIN ativado")
        }
    }

    fun disablePinLock() {
        viewModelScope.launch {
            settingsRepo.disablePin()
            _isUnlocked.value = true
            _messages.emit("Bloqueio por PIN desativado")
        }
    }

    fun verifyVaultPinAndUnlock(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = settingsRepo.verifyVaultPin(pin)
            if (ok) _isVaultUnlocked.value = true
            onResult(ok)
        }
    }

    fun saveNewVaultPin(pin: String) {
        viewModelScope.launch {
            settingsRepo.setVaultPin(pin, enableLock = true)
            _isVaultUnlocked.value = true
            _messages.emit("PIN exclusivo da pasta Ocultos ativado")
        }
    }

    fun disableVaultPinLock() {
        viewModelScope.launch {
            settingsRepo.disableVaultPin()
            _isVaultUnlocked.value = true
            _messages.emit("PIN da pasta Ocultos desativado")
        }
    }

    fun lockVault() {
        val s = settings.value
        if (s.vaultSeparatePinEnabled && s.vaultPinHash.isNotEmpty()) {
            _isVaultUnlocked.value = false
        }
    }

    override fun onCleared() {
        VaultCryptoManager.clearTempPlaybackDir(app)
        super.onCleared()
    }

    fun showMessage(msg: String) {
        viewModelScope.launch { _messages.emit(msg) }
    }
}
