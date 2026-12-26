package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.data.local.RecordingDao
import com.example.data.local.RecordingEntity
import com.example.data.local.ScheduleDao
import com.example.data.local.ScheduleEntity
import com.example.data.local.isEncrypted
import com.example.data.model.RecorderSettings
import com.example.data.model.StorageInfo
import com.example.util.VaultCryptoManager
import com.example.util.VideoThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordingRepository(
    private val context: Context,
    private val recordingDao: RecordingDao,
    private val scheduleDao: ScheduleDao
) {
    val recordings: Flow<List<RecordingEntity>> = recordingDao.observeAll()
    val schedules: Flow<List<ScheduleEntity>> = scheduleDao.observeAll()

    fun getRecordingsDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(context.filesDir, "recordings")
        val dir = File(base, "Pulserecc")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun applySystemHideFlag(hide: Boolean) {
        val dir = getRecordingsDir()
        val noMedia = File(dir, ".nomedia")
        runCatching {
            if (hide) {
                if (!noMedia.exists()) noMedia.createNewFile()
            } else {
                if (noMedia.exists()) noMedia.delete()
            }
        }
    }

    fun createOutputFile(settings: RecorderSettings, segment: Int = 1): File {
        val pattern = settings.fileNamePattern.ifBlank { "yyyy_MM_dd_HH_mm_ss" }
        val formatter = runCatching { SimpleDateFormat(pattern, Locale.US) }
            .getOrElse { SimpleDateFormat("yyyy_MM_dd_HH_mm_ss", Locale.US) }
        val timestamp = formatter.format(Date())
        val prefix = settings.filePrefix.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        val suffix = if (segment > 1) "_p$segment" else ""
        val name = buildString {
            if (prefix.isNotEmpty()) append("${prefix}_")
            append(timestamp)
            append(suffix)
            append(".mp4")
        }
        return File(getRecordingsDir(), name)
    }

    suspend fun getStorageInfo(): StorageInfo = withContext(Dispatchers.IO) {
        val dir = getRecordingsDir()
        val stat = runCatching { StatFs(dir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L
        val usedRegular = dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
            ?.sumOf { it.length() } ?: 0L
        val usedVault = VaultCryptoManager.getVaultDir(context).listFiles()
            ?.filter { it.isFile && it.extension.equals("enc", ignoreCase = true) }
            ?.sumOf { it.length() } ?: 0L
        val usedByApp = usedRegular + usedVault
        StorageInfo(
            freeBytes = freeBytes,
            totalBytes = totalBytes,
            usedByAppBytes = usedByApp,
            storagePath = dir.absolutePath
        )
    }

    suspend fun registerFinishedRecording(
        file: File,
        cameraLens: String,
        isDashCam: Boolean,
        dashCamKeepCount: Int,
        latitude: Double? = null,
        longitude: Double? = null,
        hideImmediately: Boolean = false,
        encryptIfHidden: Boolean = true
    ): RecordingEntity? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) return@withContext null

        val meta = extractVideoMetadata(file)
        val initialSize = file.length()
        val entity = RecordingEntity(
            displayName = file.nameWithoutExtension,
            filePath = file.absolutePath,
            durationMs = meta.durationMs,
            sizeBytes = initialSize,
            width = meta.width,
            height = meta.height,
            cameraLens = cameraLens,
            createdAtMs = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
            isHidden = hideImmediately,
            isDashCam = isDashCam && !hideImmediately,
            latitude = latitude,
            longitude = longitude
        )
        val id = recordingDao.insert(entity)
        var finalEntity = entity.copy(id = id)

        if (hideImmediately && encryptIfHidden) {
            val encFile = File(VaultCryptoManager.getVaultDir(context), "v_${id}_${System.currentTimeMillis()}.enc")
            VaultCryptoManager.saveEncryptedThumbnail(context, file, encFile)
            val encrypted = VaultCryptoManager.encryptFile(file, encFile)
            if (encrypted) {
                VideoThumbnailLoader.evict(file.absolutePath)
                runCatching { file.delete() }
                finalEntity = finalEntity.copy(filePath = encFile.absolutePath, isHidden = true)
                recordingDao.update(finalEntity)
            } else {
                VaultCryptoManager.deleteEncryptedThumbnail(context, encFile)
            }
        }

        if (isDashCam && !hideImmediately && dashCamKeepCount > 0) {
            pruneDashCamClips(dashCamKeepCount)
        }
        finalEntity
    }

    private suspend fun pruneDashCamClips(keepCount: Int) {
        val clips = recordingDao.getPrunableDashCamClips()
        if (clips.size > keepCount) {
            clips.drop(keepCount).forEach { old ->
                runCatching { File(old.filePath).delete() }
                recordingDao.delete(old)
            }
        }
    }

    suspend fun syncWithDisk() = withContext(Dispatchers.IO) {
        val dir = getRecordingsDir()
        val diskFiles = dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) && it.length() > 0L }
            ?.associateBy { it.absolutePath }
            ?: emptyMap()

        val vaultFiles = VaultCryptoManager.getVaultDir(context).listFiles()
            ?.filter { it.isFile && it.extension.equals("enc", ignoreCase = true) && it.length() > 0L }
            ?.associateBy { it.absolutePath }
            ?: emptyMap()

        val dbItems = recordingDao.getAllNow()
        // Remove orphaned entries (keep both valid mp4 and encrypted vault .enc files)
        dbItems.forEach { item ->
            val existsOnDisk = diskFiles.containsKey(item.filePath) || vaultFiles.containsKey(item.filePath)
            if (!existsOnDisk) {
                recordingDao.delete(item)
            }
        }
        // Add untracked MP4s on disk
        val knownPaths = dbItems.map { it.filePath }.toSet()
        diskFiles.values.forEach { file ->
            if (file.absolutePath !in knownPaths) {
                val meta = extractVideoMetadata(file)
                recordingDao.insert(
                    RecordingEntity(
                        displayName = file.nameWithoutExtension,
                        filePath = file.absolutePath,
                        durationMs = meta.durationMs,
                        sizeBytes = file.length(),
                        width = meta.width,
                        height = meta.height,
                        createdAtMs = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun toggleFavorite(entity: RecordingEntity) {
        recordingDao.update(entity.copy(isFavorite = !entity.isFavorite))
    }

    suspend fun toggleHidden(entity: RecordingEntity, encryptWhenHiding: Boolean): RecordingEntity =
        withContext(Dispatchers.IO) {
            if (!entity.isHidden) {
                if (encryptWhenHiding && !entity.isEncrypted) {
                    val src = File(entity.filePath)
                    if (src.exists()) {
                        val encFile = File(
                            VaultCryptoManager.getVaultDir(context),
                            "v_${entity.id}_${System.currentTimeMillis()}.enc"
                        )
                        VaultCryptoManager.saveEncryptedThumbnail(context, src, encFile)
                        if (VaultCryptoManager.encryptFile(src, encFile)) {
                            VideoThumbnailLoader.evict(src.absolutePath)
                            runCatching { src.delete() }
                            val updated = entity.copy(isHidden = true, filePath = encFile.absolutePath)
                            recordingDao.update(updated)
                            return@withContext updated
                        } else {
                            VaultCryptoManager.deleteEncryptedThumbnail(context, encFile)
                        }
                    }
                }
                val updated = entity.copy(isHidden = true)
                recordingDao.update(updated)
                updated
            } else {
                if (entity.isEncrypted) {
                    val encFile = File(entity.filePath)
                    if (encFile.exists()) {
                        val safeName = entity.displayName
                            .trim()
                            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            .ifBlank { "video_${entity.id}" }
                        var dest = File(getRecordingsDir(), "$safeName.mp4")
                        if (dest.exists()) {
                            dest = File(getRecordingsDir(), "${safeName}_${entity.id}.mp4")
                        }
                        if (VaultCryptoManager.decryptFile(encFile, dest)) {
                            VaultCryptoManager.deleteEncryptedThumbnail(context, encFile)
                            runCatching { encFile.delete() }
                            val updated = entity.copy(isHidden = false, filePath = dest.absolutePath)
                            recordingDao.update(updated)
                            return@withContext updated
                        }
                    }
                }
                val updated = entity.copy(isHidden = false)
                recordingDao.update(updated)
                updated
            }
        }

    suspend fun preparePlaybackFile(entity: RecordingEntity): File? = withContext(Dispatchers.IO) {
        val src = File(entity.filePath)
        if (!src.exists()) return@withContext null
        if (!entity.isEncrypted) return@withContext src
        val tempFile = VaultCryptoManager.getTempPlaybackFile(context, entity.id)
        if (VaultCryptoManager.decryptFile(src, tempFile)) tempFile else null
    }

    suspend fun renameRecording(entity: RecordingEntity, newName: String) {
        val cleaned = newName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (cleaned.isEmpty()) return
        recordingDao.update(entity.copy(displayName = cleaned))
    }

    suspend fun deleteRecording(entity: RecordingEntity) = withContext(Dispatchers.IO) {
        val file = File(entity.filePath)
        if (entity.isEncrypted) {
            VaultCryptoManager.deleteEncryptedThumbnail(context, file)
        }
        runCatching { file.delete() }
        recordingDao.delete(entity)
    }

    suspend fun exportToSystemGallery(entity: RecordingEntity): Boolean = withContext(Dispatchers.IO) {
        val rawFile = File(entity.filePath)
        if (!rawFile.exists()) return@withContext false

        val isTemp = entity.isEncrypted
        val source = if (isTemp) {
            val temp = File(VaultCryptoManager.getTempPlaybackDir(context), "export_${entity.id}_${System.currentTimeMillis()}.mp4")
            if (!VaultCryptoManager.decryptFile(rawFile, temp)) return@withContext false
            temp
        } else {
            rawFile
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "${entity.displayName}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Pulserecc")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: run {
            if (isTemp) runCatching { source.delete() }
            return@withContext false
        }
        return@withContext try {
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: return@withContext false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
            }
            true
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            false
        } finally {
            if (isTemp) runCatching { source.delete() }
        }
    }

    suspend fun saveSchedule(entity: ScheduleEntity): Long = scheduleDao.insert(entity)

    suspend fun updateSchedule(entity: ScheduleEntity) = scheduleDao.update(entity)

    suspend fun deleteSchedule(id: Long) = scheduleDao.deleteById(id)

    suspend fun getEnabledSchedules(): List<ScheduleEntity> = scheduleDao.getEnabledNow()

    suspend fun getScheduleById(id: Long): ScheduleEntity? = scheduleDao.findById(id)

    private data class VideoMeta(val durationMs: Long, val width: Int, val height: Int)

    private fun extractVideoMetadata(file: File): VideoMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            VideoMeta(duration, width, height)
        } catch (_: Exception) {
            VideoMeta(0L, 0, 0)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
