package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.example.data.crypto.CryptoManager
import com.example.data.model.MediaKind
import com.example.data.model.NoteAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.crypto.SecretKey

class ImageAttachmentManager(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, "note_images").apply { mkdirs() }

    private val cameraCapturesDir: File
        get() = File(context.cacheDir, "camera_captures").apply { mkdirs() }

    private val audioPlaybackDir: File
        get() = File(context.cacheDir, "audio_playback").apply { mkdirs() }

    fun fileFor(attachment: NoteAttachment): File =
        File(imagesDir, attachment.storageFilename())

    fun fileForCompanion(attachment: NoteAttachment): File? =
        attachment.companionStorageFilename()
            .takeIf { it.isNotBlank() }
            ?.let { File(imagesDir, it) }

    fun fileForStorageName(storageFilename: String): File =
        File(imagesDir, storageFilename)

    fun hasLocalFile(attachment: NoteAttachment): Boolean {
        val primaryOk = fileFor(attachment).let { it.exists() && it.length() > 0L }
        if (!primaryOk) return false
        val comp = fileForCompanion(attachment) ?: return true
        return comp.exists() && comp.length() > 0L
    }

    fun hasLocalStorageFile(storageFilename: String): Boolean =
        fileForStorageName(storageFilename).let { it.exists() && it.length() > 0L }

    fun listAllStoredFiles(): List<File> =
        imagesDir.listFiles()?.filter { it.isFile }.orEmpty()

    fun createCameraCaptureTempUri(): Pair<File, Uri> {
        val file = File(cameraCapturesDir, "capture_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    suspend fun importAudioFromUri(
        sourceUri: Uri,
        vaultKey: SecretKey?
    ): Result<NoteAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: error("Impossible de lire le fichier audio sélectionné")
            require(rawBytes.isNotEmpty()) { "Fichier audio vide" }

            val mime = context.contentResolver.getType(sourceUri).orEmpty()
                .ifBlank { "audio/mp4" }
            val displayName = resolveAudioDisplayName(sourceUri)
            val ext = resolveAudioExtension(displayName, mime)
            val id = UUID.randomUUID().toString()
            val shortId = id.take(8)
            val filename = "aud_${System.currentTimeMillis()}_$shortId.$ext"

            val tempFile = File(audioPlaybackDir, "probe_$shortId.$ext")
            val durationMs = try {
                tempFile.writeBytes(rawBytes)
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(tempFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.coerceAtLeast(0L)
                        ?: 0L
                } finally {
                    runCatching { retriever.release() }
                }
            } catch (_: Throwable) {
                0L
            } finally {
                runCatching { tempFile.delete() }
            }

            val isEncrypted = vaultKey != null
            val attachment = NoteAttachment(
                id = id,
                filename = filename,
                mimeType = mime,
                mediaType = MediaKind.AUDIO,
                width = 0,
                height = 0,
                durationMs = durationMs,
                byteSize = rawBytes.size.toLong(),
                createdAt = System.currentTimeMillis(),
                isEncrypted = isEncrypted,
                displayWidthPercent = 100
            )
            val payloadBytes = if (vaultKey != null) {
                CryptoManager.encryptBytesWithKey(rawBytes, vaultKey)
            } else {
                rawBytes
            }
            fileFor(attachment).writeBytes(payloadBytes)
            attachment
        }
    }

    suspend fun importRecordedAudioFile(
        sourceFile: File,
        durationMs: Long,
        vaultKey: SecretKey?
    ): Result<NoteAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) { "Enregistrement audio vide ou introuvable" }
            val rawBytes = sourceFile.readBytes()
            val resolvedDuration = if (durationMs > 0L) durationMs else run {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(sourceFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.coerceAtLeast(0L)
                        ?: 0L
                } catch (_: Throwable) {
                    0L
                } finally {
                    runCatching { retriever.release() }
                }
            }
            val id = UUID.randomUUID().toString()
            val shortId = id.take(8)
            val filename = "aud_${System.currentTimeMillis()}_$shortId.m4a"
            val isEncrypted = vaultKey != null
            val attachment = NoteAttachment(
                id = id,
                filename = filename,
                mimeType = "audio/mp4",
                mediaType = MediaKind.AUDIO,
                width = 0,
                height = 0,
                durationMs = resolvedDuration,
                byteSize = rawBytes.size.toLong(),
                createdAt = System.currentTimeMillis(),
                isEncrypted = isEncrypted,
                displayWidthPercent = 100
            )
            val payloadBytes = if (vaultKey != null) {
                CryptoManager.encryptBytesWithKey(rawBytes, vaultKey)
            } else {
                rawBytes
            }
            fileFor(attachment).writeBytes(payloadBytes)
            runCatching { sourceFile.delete() }
            attachment
        }
    }

    suspend fun saveDrawing(
        drawingJson: String,
        previewPngBytes: ByteArray,
        width: Int,
        height: Int,
        existingAttachment: NoteAttachment? = null,
        vaultKey: SecretKey?
    ): Result<NoteAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            require(previewPngBytes.isNotEmpty()) { "Aperçu du dessin vide" }
            val id = existingAttachment?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val shortId = id.take(8)
            val stamp = System.currentTimeMillis()
            val previewFilename = "draw_${stamp}_$shortId.png"
            val drawingFilename = "draw_${stamp}_$shortId.plumedraw"
            val isEncrypted = vaultKey != null
            val jsonBytes = drawingJson.toByteArray(Charsets.UTF_8)

            val newAttachment = NoteAttachment(
                id = id,
                filename = previewFilename,
                companionFilename = drawingFilename,
                mimeType = "image/png",
                mediaType = MediaKind.DRAWING,
                width = width,
                height = height,
                durationMs = 0L,
                byteSize = previewPngBytes.size.toLong() + jsonBytes.size.toLong(),
                createdAt = existingAttachment?.createdAt ?: stamp,
                isEncrypted = isEncrypted,
                displayWidthPercent = existingAttachment?.displayWidthPercent ?: 100
            )

            val previewPayload = if (vaultKey != null) {
                CryptoManager.encryptBytesWithKey(previewPngBytes, vaultKey)
            } else {
                previewPngBytes
            }
            val jsonPayload = if (vaultKey != null) {
                CryptoManager.encryptBytesWithKey(jsonBytes, vaultKey)
            } else {
                jsonBytes
            }

            fileFor(newAttachment).writeBytes(previewPayload)
            fileForCompanion(newAttachment)?.writeBytes(jsonPayload)

            if (existingAttachment != null) {
                deleteAttachmentFile(existingAttachment)
            }
            newAttachment
        }
    }

    suspend fun loadDrawingJson(
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): String? = withContext(Dispatchers.IO) {
        if (attachment.mediaType != MediaKind.DRAWING || attachment.companionFilename.isBlank()) {
            return@withContext null
        }
        runCatching {
            val file = fileForCompanion(attachment) ?: return@runCatching null
            if (!file.exists()) return@runCatching null
            val storedBytes = file.readBytes()
            val plainBytes = if (attachment.isEncrypted) {
                val key = vaultKey ?: return@runCatching null
                CryptoManager.decryptBytesWithKey(storedBytes, key)
            } else {
                storedBytes
            }
            plainBytes.toString(Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun prepareAudioPlaybackFile(
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): File? = withContext(Dispatchers.IO) {
        val localFile = fileFor(attachment)
        if (!localFile.exists()) return@withContext null
        if (!attachment.isEncrypted) return@withContext localFile
        val plain = loadPlainBytes(attachment, vaultKey) ?: return@withContext null
        val out = File(audioPlaybackDir, "${attachment.id.take(8)}_${attachment.filename}")
        out.writeBytes(plain)
        out
    }

    private fun resolveAudioDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun resolveAudioExtension(displayName: String?, mimeType: String): String {
        val fromName = displayName?.substringAfterLast('.', "")?.lowercase()?.takeIf {
            it in setOf("m4a", "mp3", "wav", "ogg", "aac", "flac", "opus", "webm")
        }
        if (fromName != null) return fromName
        return when {
            mimeType.contains("mpeg") -> "mp3"
            mimeType.contains("wav") -> "wav"
            mimeType.contains("ogg") -> "ogg"
            mimeType.contains("flac") -> "flac"
            mimeType.contains("webm") -> "webm"
            mimeType.contains("aac") -> "aac"
            else -> "m4a"
        }
    }

    suspend fun importImageFromUri(
        sourceUri: Uri,
        vaultKey: SecretKey?,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): Result<NoteAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: error("Impossible de lire l'image sélectionnée")
            importRawImageBytes(
                rawBytes = rawBytes,
                vaultKey = vaultKey,
                maxDimensionPx = maxDimensionPx,
                jpegQuality = jpegQuality
            )
        }
    }

    suspend fun importImageFromFile(
        sourceFile: File,
        vaultKey: SecretKey?,
        deleteSourceOnSuccess: Boolean = true,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): Result<NoteAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) { "Fichier photo introuvable ou vide" }
            val rawBytes = sourceFile.readBytes()
            val attachment = importRawImageBytes(
                rawBytes = rawBytes,
                vaultKey = vaultKey,
                maxDimensionPx = maxDimensionPx,
                jpegQuality = jpegQuality
            )
            if (deleteSourceOnSuccess) {
                runCatching { sourceFile.delete() }
            }
            attachment
        }
    }

    internal fun importRawImageBytes(
        rawBytes: ByteArray,
        vaultKey: SecretKey?,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): NoteAttachment {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        require(rawW > 0 && rawH > 0) { "Format d'image non pris en charge" }

        val sampleSize = computeInSampleSize(rawW, rawH, maxDimensionPx)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: error("Décodage de l'image impossible")

        val oriented = applyExifOrientation(sampled, rawBytes)
        val finalBitmap = scaleDownIfNeeded(oriented, maxDimensionPx)

        val outBytes = ByteArrayOutputStream().use { baos ->
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)
            baos.toByteArray()
        }

        val finalW = finalBitmap.width
        val finalH = finalBitmap.height
        if (finalBitmap !== oriented) finalBitmap.recycle()
        if (oriented !== sampled) oriented.recycle()
        sampled.recycle()

        val id = UUID.randomUUID().toString()
        val shortId = id.take(8)
        val filename = "img_${System.currentTimeMillis()}_$shortId.jpg"
        val isEncrypted = vaultKey != null
        val attachment = NoteAttachment(
            id = id,
            filename = filename,
            mimeType = "image/jpeg",
            mediaType = MediaKind.IMAGE,
            width = finalW,
            height = finalH,
            byteSize = outBytes.size.toLong(),
            createdAt = System.currentTimeMillis(),
            isEncrypted = isEncrypted
        )

        val payloadBytes = if (vaultKey != null) {
            CryptoManager.encryptBytesWithKey(outBytes, vaultKey)
        } else {
            outBytes
        }
        fileFor(attachment).writeBytes(payloadBytes)
        return attachment
    }

    suspend fun loadBitmap(
        attachment: NoteAttachment,
        vaultKey: SecretKey?,
        maxDimensionPx: Int = 1200
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (attachment.mediaType == MediaKind.AUDIO) return@withContext null
        runCatching {
            val file = fileFor(attachment)
            if (!file.exists()) return@runCatching null
            val storedBytes = file.readBytes()
            val plainBytes = if (attachment.isEncrypted) {
                val key = vaultKey ?: return@runCatching null
                CryptoManager.decryptBytesWithKey(storedBytes, key)
            } else {
                storedBytes
            }
            decodeScaledBitmap(plainBytes, maxDimensionPx)
        }.getOrNull()
    }

    suspend fun loadPlainBytes(
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileFor(attachment)
            if (!file.exists()) return@runCatching null
            val storedBytes = file.readBytes()
            if (attachment.isEncrypted) {
                val key = vaultKey ?: return@runCatching null
                CryptoManager.decryptBytesWithKey(storedBytes, key)
            } else {
                storedBytes
            }
        }.getOrNull()
    }

    fun readStoredBytes(attachment: NoteAttachment): ByteArray? {
        val file = fileFor(attachment)
        if (!file.exists()) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    fun readStoredBytesForStorageName(storageFilename: String): ByteArray? {
        val file = fileForStorageName(storageFilename)
        if (!file.exists()) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    fun writeSyncedBytes(storageFilename: String, bytes: ByteArray) {
        val safeName = storageFilename.substringAfterLast('/').substringAfterLast('\\')
        if (safeName.isBlank()) return
        fileForStorageName(safeName).writeBytes(bytes)
    }

    fun encryptAttachmentForVault(attachment: NoteAttachment, vaultKey: SecretKey): NoteAttachment {
        if (attachment.isEncrypted) return attachment
        val plainFile = fileFor(attachment)
        val plainCompFile = fileForCompanion(attachment)
        val encrypted = attachment.copy(isEncrypted = true)
        if (plainFile.exists()) {
            val plainBytes = plainFile.readBytes()
            val encBytes = CryptoManager.encryptBytesWithKey(plainBytes, vaultKey)
            fileFor(encrypted).writeBytes(encBytes)
            plainFile.delete()
        }
        if (plainCompFile != null && plainCompFile.exists()) {
            val plainCompBytes = plainCompFile.readBytes()
            val encCompBytes = CryptoManager.encryptBytesWithKey(plainCompBytes, vaultKey)
            fileForCompanion(encrypted)?.writeBytes(encCompBytes)
            plainCompFile.delete()
        }
        return encrypted
    }

    fun decryptAttachmentFromVault(attachment: NoteAttachment, vaultKey: SecretKey): NoteAttachment {
        if (!attachment.isEncrypted) return attachment
        val encFile = fileFor(attachment)
        val encCompFile = fileForCompanion(attachment)
        val decrypted = attachment.copy(isEncrypted = false)
        if (encFile.exists()) {
            val encBytes = encFile.readBytes()
            val plainBytes = CryptoManager.decryptBytesWithKey(encBytes, vaultKey)
            fileFor(decrypted).writeBytes(plainBytes)
            encFile.delete()
        }
        if (encCompFile != null && encCompFile.exists()) {
            val encCompBytes = encCompFile.readBytes()
            val plainCompBytes = CryptoManager.decryptBytesWithKey(encCompBytes, vaultKey)
            fileForCompanion(decrypted)?.writeBytes(plainCompBytes)
            encCompFile.delete()
        }
        return decrypted
    }

    fun reEncryptAttachment(
        attachment: NoteAttachment,
        oldKey: SecretKey,
        newKey: SecretKey
    ): NoteAttachment {
        if (!attachment.isEncrypted) return attachment
        val file = fileFor(attachment)
        if (file.exists()) {
            val plainBytes = CryptoManager.decryptBytesWithKey(file.readBytes(), oldKey)
            val reEncrypted = CryptoManager.encryptBytesWithKey(plainBytes, newKey)
            file.writeBytes(reEncrypted)
        }
        val compFile = fileForCompanion(attachment)
        if (compFile != null && compFile.exists()) {
            val plainCompBytes = CryptoManager.decryptBytesWithKey(compFile.readBytes(), oldKey)
            val reEncryptedComp = CryptoManager.encryptBytesWithKey(plainCompBytes, newKey)
            compFile.writeBytes(reEncryptedComp)
        }
        return attachment
    }

    suspend fun createClipboardImageUri(
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): Uri? = withContext(Dispatchers.IO) {
        val plainBytes = loadPlainBytes(attachment, vaultKey) ?: return@withContext null
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "clip_${attachment.id.take(8)}_${attachment.filename}")
        outFile.writeBytes(plainBytes)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    suspend fun createShareImageIntent(
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): Intent? = withContext(Dispatchers.IO) {
        val plainBytes = loadPlainBytes(attachment, vaultKey) ?: return@withContext null
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, attachment.filename)
        outFile.writeBytes(plainBytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val defaultMime = if (attachment.mediaType == MediaKind.AUDIO) "audio/*" else "image/jpeg"
        Intent(Intent.ACTION_SEND).apply {
            type = attachment.mimeType.ifBlank { defaultMime }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveImageToDownloads(
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val plainBytes = loadPlainBytes(attachment, vaultKey)
                ?: error("Image introuvable")
            val mime = attachment.mimeType.ifBlank { "image/jpeg" }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, attachment.filename)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Impossible de créer le fichier dans Téléchargements")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(plainBytes)
                    out.flush()
                } ?: error("Impossible d'écrire l'image")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                itemUri
            } catch (err: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw err
            }
        }
    }

    suspend fun writeAttachmentToUri(
        destUri: Uri,
        attachment: NoteAttachment,
        vaultKey: SecretKey?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val plainBytes = loadPlainBytes(attachment, vaultKey)
                ?: error("Image introuvable")
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(plainBytes)
                out.flush()
            } ?: error("Impossible d'écrire le fichier")
            Unit
        }
    }

    fun deleteAttachmentFile(attachment: NoteAttachment) {
        runCatching { fileFor(attachment).delete() }
        runCatching { fileForStorageName(attachment.filename).delete() }
        runCatching { fileForStorageName("${attachment.filename}.enc").delete() }
        if (attachment.companionFilename.isNotBlank()) {
            runCatching { fileForCompanion(attachment)?.delete() }
            runCatching { fileForStorageName(attachment.companionFilename).delete() }
            runCatching { fileForStorageName("${attachment.companionFilename}.enc").delete() }
        }
        if (attachment.mediaType == MediaKind.AUDIO) {
            runCatching {
                File(audioPlaybackDir, "${attachment.id.take(8)}_${attachment.filename}").delete()
            }
        }
    }

    fun pruneUnreferencedFiles(activeAttachments: Collection<NoteAttachment>) {
        val keepNames = activeAttachments.flatMap { it.storageFilenames() }.toSet()
        imagesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keepNames) {
                runCatching { file.delete() }
            }
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimensionPx: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDimensionPx) return bitmap
        val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ByteArrayInputStream(rawBytes).use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    companion object {
        const val ASSETS_SUBFOLDER = ".plume-assets"
        const val DEFAULT_MAX_DIMENSION_PX = 1600
        const val DEFAULT_JPEG_QUALITY = 82
    }
}

internal fun decodeScaledBitmap(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
    val opts = BitmapFactory.Options().apply {
        inSampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimensionPx)
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

internal fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var sample = 1
    val largest = maxOf(width, height)
    while ((largest / sample) > maxDim * 2) {
        sample *= 2
    }
    return sample.coerceAtLeast(1)
}

typealias AttachmentsManager = ImageAttachmentManager
