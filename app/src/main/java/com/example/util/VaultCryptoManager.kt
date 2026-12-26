package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object VaultCryptoManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "pulserecc_vault_aes256_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val CHUNK_SIZE = 64 * 1024
    private const val MAGIC = 0x50564C31 // "PVL1"

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun getVaultDir(context: Context): File {
        val dir = File(context.filesDir, "vault")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getVaultThumbsDir(context: Context): File {
        val dir = File(getVaultDir(context), "thumbs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getTempPlaybackDir(context: Context): File {
        val dir = File(context.cacheDir, "vault_play")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getTempPlaybackFile(context: Context, id: Long): File {
        return File(getTempPlaybackDir(context), "play_$id.mp4")
    }

    fun clearTempPlaybackDir(context: Context) {
        val dir = File(context.cacheDir, "vault_play")
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    fun isEncryptedPath(path: String): Boolean = path.endsWith(".enc", ignoreCase = true)

    fun getEncryptedThumbFile(context: Context, encVideoFile: File): File {
        return File(getVaultThumbsDir(context), "${encVideoFile.nameWithoutExtension}.tenc")
    }

    suspend fun encryptFile(source: File, destination: File): Boolean = withContext(Dispatchers.IO) {
        if (!source.exists() || source.length() == 0L) return@withContext false
        val tempDest = File(destination.parentFile, "${destination.name}.tmp")
        try {
            val secretKey = getOrCreateSecretKey()
            val buffer = ByteArray(CHUNK_SIZE)
            FileInputStream(source).use { input ->
                DataOutputStream(FileOutputStream(tempDest).buffered()).use { output ->
                    output.writeInt(MAGIC)
                    output.writeInt(CHUNK_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        val cipher = Cipher.getInstance(TRANSFORMATION)
                        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                        val iv = cipher.iv
                        val encrypted = cipher.doFinal(buffer, 0, read)
                        output.writeByte(iv.size)
                        output.write(iv)
                        output.writeInt(encrypted.size)
                        output.write(encrypted)
                    }
                    output.flush()
                }
            }
            if (destination.exists()) destination.delete()
            if (!tempDest.renameTo(destination)) {
                tempDest.copyTo(destination, overwrite = true)
                tempDest.delete()
            }
            true
        } catch (_: Exception) {
            runCatching { tempDest.delete() }
            false
        }
    }

    suspend fun decryptFile(source: File, destination: File): Boolean = withContext(Dispatchers.IO) {
        if (!source.exists() || source.length() == 0L) return@withContext false
        destination.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val tempDest = File(destination.parentFile, "${destination.name}.tmp")
        try {
            val secretKey = getOrCreateSecretKey()
            DataInputStream(FileInputStream(source).buffered()).use { input ->
                val magic = input.readInt()
                if (magic != MAGIC) return@withContext false
                val chunkSize = input.readInt()
                if (chunkSize <= 0 || chunkSize > 4 * 1024 * 1024) return@withContext false

                FileOutputStream(tempDest).buffered().use { output ->
                    while (true) {
                        val ivLen = try {
                            input.readUnsignedByte()
                        } catch (_: EOFException) {
                            break
                        }
                        if (ivLen != GCM_IV_BYTES) return@withContext false
                        val iv = ByteArray(ivLen)
                        input.readFully(iv)
                        val encLen = input.readInt()
                        if (encLen <= 0 || encLen > chunkSize + 64) return@withContext false
                        val encrypted = ByteArray(encLen)
                        input.readFully(encrypted)

                        val cipher = Cipher.getInstance(TRANSFORMATION)
                        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                        val decrypted = cipher.doFinal(encrypted)
                        output.write(decrypted)
                    }
                    output.flush()
                }
            }
            if (destination.exists()) destination.delete()
            if (!tempDest.renameTo(destination)) {
                tempDest.copyTo(destination, overwrite = true)
                tempDest.delete()
            }
            true
        } catch (_: Exception) {
            runCatching { tempDest.delete() }
            false
        }
    }

    suspend fun saveEncryptedThumbnail(context: Context, videoSource: File, encVideoFile: File) =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(videoSource.absolutePath)
                val bitmap = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                    ?: return@withContext
                val scaled = scaleBitmap(bitmap, 480)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                val bytes = baos.toByteArray()
                val thumbFile = getEncryptedThumbFile(context, encVideoFile)
                encryptBytes(bytes, thumbFile)
            } catch (_: Exception) {
                // Best effort only
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun loadEncryptedThumbnail(context: Context, encVideoFile: File): Bitmap? =
        withContext(Dispatchers.IO) {
            val thumbFile = getEncryptedThumbFile(context, encVideoFile)
            if (!thumbFile.exists()) return@withContext null
            val bytes = decryptBytes(thumbFile) ?: return@withContext null
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }

    fun deleteEncryptedThumbnail(context: Context, encVideoFile: File) {
        runCatching { getEncryptedThumbFile(context, encVideoFile).delete() }
    }

    private fun encryptBytes(plain: ByteArray, dest: File): Boolean {
        return try {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain)
            DataOutputStream(FileOutputStream(dest).buffered()).use { out ->
                out.writeInt(MAGIC)
                out.writeByte(iv.size)
                out.write(iv)
                out.writeInt(encrypted.size)
                out.write(encrypted)
                out.flush()
            }
            true
        } catch (_: Exception) {
            runCatching { dest.delete() }
            false
        }
    }

    private fun decryptBytes(source: File): ByteArray? {
        return try {
            val secretKey = getOrCreateSecretKey()
            DataInputStream(FileInputStream(source).buffered()).use { input ->
                if (input.readInt() != MAGIC) return null
                val ivLen = input.readUnsignedByte()
                if (ivLen != GCM_IV_BYTES) return null
                val iv = ByteArray(ivLen)
                input.readFully(iv)
                val encLen = input.readInt()
                if (encLen <= 0 || encLen > 5 * 1024 * 1024) return null
                val encrypted = ByteArray(encLen)
                input.readFully(encrypted)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(encrypted)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleBitmap(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val height = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, height, true)
    }
}
