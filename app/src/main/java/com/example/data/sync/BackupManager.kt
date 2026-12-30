package com.example.data.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.NoteDao
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.Note
import com.example.data.model.NoteAttachmentCodec
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.model.PinnedExternalFile
import com.example.data.model.SyncStatus
import com.example.ui.components.BlockDocumentCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKey

data class ExternalFilePayload(
    val uriString: String,
    val displayName: String,
    val content: String,
    val noteType: NoteType,
    val isWritable: Boolean
)

data class ExternalWorkspaceFile(
    val uriString: String,
    val displayName: String,
    val title: String,
    val noteType: NoteType,
    val content: String,
    val lastModified: Long,
    val isFromFolder: Boolean
)

class BackupManager(
    private val context: Context,
    private val noteDao: NoteDao,
    private val imageAttachmentManager: ImageAttachmentManager? = null
) {
    suspend fun exportAllToZip(destUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val notes = noteDao.getAllNotesIncludingDeleted().filter { !it.isDeleted }
            val indexJson = NoteFileCodec.encodeIndex(notes)
            val writtenZipEntries = mutableSetOf<String>()
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                ZipOutputStream(out).use { zip ->
                    zip.putNextEntry(ZipEntry(NoteFileCodec.INDEX_FILENAME))
                    zip.write(indexJson.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    writtenZipEntries += NoteFileCodec.INDEX_FILENAME

                    for (note in notes) {
                        val content = if (note.isVaulted) {
                            NoteFileCodec.serializeVaultNote(note)
                        } else {
                            NoteFileCodec.serializePublicNoteContent(note)
                        }
                        val name = note.remoteFilename.ifBlank { "${note.id}.${note.type.extension}" }
                        if (writtenZipEntries.add(name)) {
                            zip.putNextEntry(ZipEntry(name))
                            zip.write(content.toByteArray(Charsets.UTF_8))
                            zip.closeEntry()
                        }
                        if (!note.isVaulted && imageAttachmentManager != null && note.attachmentsJson.isNotBlank()) {
                            val attachments = NoteAttachmentCodec.decode(note.attachmentsJson)
                            for (att in attachments) {
                                for (storageName in att.storageFilenames()) {
                                    val entryName = "${ImageAttachmentManager.ASSETS_SUBFOLDER}/$storageName"
                                    val bytes = imageAttachmentManager.readStoredBytesForStorageName(storageName) ?: continue
                                    if (writtenZipEntries.add(entryName)) {
                                        zip.putNextEntry(ZipEntry(entryName))
                                        zip.write(bytes)
                                        zip.closeEntry()
                                    }
                                }
                            }
                        }
                    }

                    // Also include encrypted vault image attachments (.enc) if vaulted notes exist
                    if (imageAttachmentManager != null && notes.any { it.isVaulted }) {
                        for (file in imageAttachmentManager.listAllStoredFiles()) {
                            if (file.name.endsWith(".enc", ignoreCase = true)) {
                                val entryName = "${ImageAttachmentManager.ASSETS_SUBFOLDER}/${file.name}"
                                if (writtenZipEntries.add(entryName)) {
                                    zip.putNextEntry(ZipEntry(entryName))
                                    zip.write(file.readBytes())
                                    zip.closeEntry()
                                }
                            }
                        }
                    }
                }
            } ?: throw IllegalStateException("Impossible d'écrire l'archive ZIP")
            notes.size
        }
    }

    suspend fun importFromZip(sourceUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val noteEntries = mutableMapOf<String, String>()
            val assetEntries = mutableMapOf<String, ByteArray>()
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val rawName = entry.name
                            val name = rawName.substringAfterLast('/')
                            val bytes = zip.readBytes()
                            if (rawName.contains("${ImageAttachmentManager.ASSETS_SUBFOLDER}/") ||
                                rawName.startsWith("note_images/")
                            ) {
                                if (name.isNotBlank()) {
                                    assetEntries[name] = bytes
                                }
                            } else {
                                noteEntries[name] = bytes.toString(Charsets.UTF_8)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Impossible de lire l'archive ZIP")

            if (imageAttachmentManager != null) {
                for ((assetName, assetBytes) in assetEntries) {
                    imageAttachmentManager.writeSyncedBytes(assetName, assetBytes)
                }
            }

            val indexMap = noteEntries[NoteFileCodec.INDEX_FILENAME]
                ?.let { NoteFileCodec.decodeIndex(it) }
                ?: emptyMap()

            var imported = 0
            val now = System.currentTimeMillis()
            for ((filename, text) in noteEntries) {
                if (filename == NoteFileCodec.INDEX_FILENAME) continue
                if (!isSupportedNoteFilename(filename)) continue
                val parsed = NoteFileCodec.parseImportedNote(
                    filename = filename,
                    rawText = text,
                    indexEntry = indexMap[filename],
                    lastModified = now
                )
                noteDao.upsertNote(parsed.copy(syncStatus = SyncStatus.PENDING))
                imported++
            }
            imported
        }
    }

    suspend fun importSingleFiles(uris: List<Uri>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            val now = System.currentTimeMillis()
            for (uri in uris) {
                val name = resolveDisplayName(uri) ?: "import_${now}.md"
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText()
                } ?: continue
                val entity = NoteFileCodec.parseImportedNote(
                    filename = name,
                    rawText = text,
                    indexEntry = null,
                    lastModified = now
                )
                noteDao.upsertNote(entity.copy(syncStatus = SyncStatus.PENDING))
                count++
            }
            count
        }
    }

    suspend fun createShareNoteIntent(note: Note): Intent =
        createShareExportIntent(note, NoteExportFormat.MARKDOWN)

    suspend fun createSharePdfIntent(note: Note): Intent =
        createShareExportIntent(note, NoteExportFormat.PDF)

    suspend fun createShareExportIntent(
        note: Note,
        format: NoteExportFormat,
        vaultKey: SecretKey? = null
    ): Intent = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val filename = NoteExportFormatter.buildExportFilename(note, format)
        val outFile = File(exportDir, filename)

        when (format) {
            NoteExportFormat.PDF -> {
                outFile.outputStream().use { out ->
                    writeNotePdfToStream(note, out)
                }
            }
            NoteExportFormat.RTF -> {
                val images = loadExportImages(note, vaultKey)
                outFile.writeText(NoteExportFormatter.toFormattedRtf(note, images), Charsets.US_ASCII)
            }
            NoteExportFormat.HTML -> {
                outFile.writeText(NoteExportFormatter.toFormattedHtml(note), Charsets.UTF_8)
            }
            NoteExportFormat.MARKDOWN -> {
                outFile.writeText(NoteExportFormatter.toFormattedMarkdown(note), Charsets.UTF_8)
            }
            NoteExportFormat.TEXT -> {
                outFile.writeText(NoteExportFormatter.toPlainText(note), Charsets.UTF_8)
            }
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { "Plume Note" })
            putExtra(Intent.EXTRA_STREAM, uri)
            if (format == NoteExportFormat.MARKDOWN || format == NoteExportFormat.TEXT) {
                val textPayload = if (format == NoteExportFormat.MARKDOWN) {
                    NoteExportFormatter.toFormattedMarkdown(note)
                } else {
                    NoteExportFormatter.toPlainText(note)
                }
                putExtra(Intent.EXTRA_TEXT, textPayload)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun exportNoteToUri(
        note: Note,
        destUri: Uri,
        format: NoteExportFormat,
        vaultKey: SecretKey? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = runCatching { context.contentResolver.openOutputStream(destUri, "wt") }.getOrNull()
                ?: context.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("Impossible d'écrire le fichier exporté")
            stream.use { out ->
                when (format) {
                    NoteExportFormat.PDF -> writeNotePdfToStream(note, out)
                    NoteExportFormat.RTF -> {
                        val images = loadExportImages(note, vaultKey)
                        out.write(NoteExportFormatter.toFormattedRtf(note, images).toByteArray(Charsets.US_ASCII))
                    }
                    NoteExportFormat.HTML -> out.write(NoteExportFormatter.toFormattedHtml(note).toByteArray(Charsets.UTF_8))
                    NoteExportFormat.MARKDOWN -> out.write(NoteExportFormatter.toFormattedMarkdown(note).toByteArray(Charsets.UTF_8))
                    NoteExportFormat.TEXT -> out.write(NoteExportFormatter.toPlainText(note).toByteArray(Charsets.UTF_8))
                }
                out.flush()
            }
        }
    }

    private suspend fun loadExportImages(
        note: Note,
        vaultKey: SecretKey?
    ): Map<String, NoteExportFormatter.RtfImagePayload> {
        val manager = imageAttachmentManager ?: return emptyMap()
        if (note.attachments.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, NoteExportFormatter.RtfImagePayload>()
        for (att in note.attachments) {
            if (att.mediaType == com.example.data.model.MediaKind.AUDIO) continue
            val bytes = manager.loadPlainBytes(att, vaultKey) ?: continue
            var width = att.width
            var height = att.height
            if (width <= 0 || height <= 0) {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    width = opts.outWidth
                    height = opts.outHeight
                }
            }
            result[att.filename] = NoteExportFormatter.RtfImagePayload(
                filename = att.filename,
                bytes = bytes,
                width = width,
                height = height,
                displayWidthPercent = att.displayWidthPercent
            )
        }
        return result
    }

    private fun writeNotePdfToStream(
        note: Note,
        outputStream: OutputStream
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val maxWidth = pageWidth - margin * 2

        val pdfDoc = android.graphics.pdf.PdfDocument()
        var pageNum = 1
        var page = pdfDoc.startPage(
            android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        )
        var canvas = page.canvas
        var y = margin + 10f

        val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(30, 29, 27)
            textSize = 20f
            isFakeBoldText = true
        }
        val metaPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(110, 102, 94)
            textSize = 10f
        }
        val bodyPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(34, 33, 31)
            textSize = 12f
        }
        val headingPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(193, 78, 34)
            textSize = 15f
            isFakeBoldText = true
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - margin) {
                pdfDoc.finishPage(page)
                pageNum++
                page = pdfDoc.startPage(
                    android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                )
                canvas = page.canvas
                y = margin + 10f
            }
        }

        fun drawWrapped(text: String, paint: android.graphics.Paint, lineStep: Float) {
            if (text.isEmpty()) {
                y += lineStep * 0.6f
                return
            }
            var start = 0
            while (start < text.length) {
                val count = paint.breakText(text, start, text.length, true, maxWidth, null)
                val end = (start + count).coerceAtLeast(start + 1)
                ensureSpace(lineStep)
                canvas.drawText(text, start, end, margin, y, paint)
                y += lineStep
                start = end
            }
        }

        val displayTitle = note.title.ifBlank { "Note" }
        drawWrapped(displayTitle, titlePaint, 26f)

        val dateStr = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(note.updatedAt))
        val tagStr = if (note.tags.isNotEmpty()) " • ${note.tags.joinToString(" ") { "#$it" }}" else ""
        drawWrapped("$dateStr$tagStr", metaPaint, 16f)
        y += 8f

        val dividerPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(218, 210, 197)
            strokeWidth = 1f
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 16f

        val doc = NoteExportFormatter.resolveDocument(note)
        val hlPaint = android.graphics.Paint()

        fun drawStyledRuns(runs: List<com.example.data.model.TextRun>, baseFontSize: Float = 12f, indentPx: Float = 0f, baseColor: Int = bodyPaint.color) {
            if (runs.isEmpty()) {
                y += baseFontSize * 1.15f
                return
            }
            val lineStep = (baseFontSize * 1.42f).coerceAtLeast(16f)
            var x = margin + indentPx
            ensureSpace(lineStep)
            for (run in runs) {
                if (run.text.isEmpty()) continue
                val m = run.marks
                val segPaint = android.graphics.Paint(bodyPaint).apply {
                    color = baseColor
                    isFakeBoldText = m.bold
                    textSkewX = if (m.italic) -0.22f else 0f
                    isUnderlineText = m.underline || m.link != null
                    isStrikeThruText = m.strikethrough
                    textSize = baseFontSize * (m.fontScale ?: 1.0f).coerceIn(0.8f, 1.8f)
                    if (!m.textColor.isNullOrBlank()) {
                        runCatching { color = android.graphics.Color.parseColor(m.textColor) }
                    } else if (m.link != null) {
                        color = android.graphics.Color.rgb(193, 78, 34)
                    }
                }
                val subLines = run.text.split('\n')
                subLines.forEachIndexed { lineIdx, partText ->
                    if (lineIdx > 0) {
                        x = margin + indentPx
                        y += lineStep
                        ensureSpace(lineStep)
                    }
                    var idx = 0
                    while (idx < partText.length) {
                        val avail = (pageWidth - margin - x).coerceAtLeast(30f)
                        var count = segPaint.breakText(partText, idx, partText.length, true, avail, null)
                        if (count <= 0 && x > margin + indentPx) {
                            x = margin + indentPx
                            y += lineStep
                            ensureSpace(lineStep)
                            count = segPaint.breakText(partText, idx, partText.length, true, (maxWidth - indentPx).coerceAtLeast(40f), null)
                        }
                        count = count.coerceAtLeast(1)
                        val chunk = partText.substring(idx, idx + count)
                        val w = segPaint.measureText(chunk)
                        if (!m.highlightColor.isNullOrBlank()) {
                            runCatching {
                                hlPaint.color = android.graphics.Color.parseColor(m.highlightColor)
                                hlPaint.alpha = 135
                                canvas.drawRect(x, y - segPaint.textSize, x + w, y + 3f, hlPaint)
                            }
                        }
                        canvas.drawText(chunk, x, y, segPaint)
                        x += w
                        idx += count
                        if (idx < partText.length) {
                            x = margin + indentPx
                            y += lineStep
                            ensureSpace(lineStep)
                        }
                    }
                }
            }
            y += lineStep
        }

        for (block in doc.blocks) {
            when (block) {
                is com.example.data.model.ParagraphBlock -> drawStyledRuns(block.runs)
                is com.example.data.model.HeadingBlock -> {
                    y += 4f
                    val size = when (block.level.coerceIn(1, 6)) {
                        1 -> 17f
                        2 -> 15f
                        3 -> 13.5f
                        else -> 12.5f
                    }
                    drawStyledRuns(
                        block.runs.map { it.copy(marks = it.marks.copy(bold = true)) },
                        baseFontSize = size,
                        baseColor = android.graphics.Color.rgb(193, 78, 34)
                    )
                }
                is com.example.data.model.ListBlock -> {
                    block.items.forEachIndexed { idx, item ->
                        val indentPx = item.indent.coerceIn(0, 4) * 14f
                        val prefix = when (block.style) {
                            com.example.data.model.BlockListStyle.CHECKLIST -> if (item.checked) "☑ " else "☐ "
                            com.example.data.model.BlockListStyle.ORDERED -> "${idx + 1}. "
                            com.example.data.model.BlockListStyle.BULLET -> "• "
                        }
                        drawStyledRuns(
                            listOf(com.example.data.model.TextRun(text = prefix)) + item.runs,
                            indentPx = indentPx
                        )
                    }
                }
                is com.example.data.model.TableBlock -> {
                    for (row in block.rows) {
                        val rowText = row.cells.joinToString(" | ") { BlockDocumentCodec.runsPlainText(it.runs).trim() }
                        drawWrapped(rowText, if (row.isHeader) android.graphics.Paint(bodyPaint).apply { isFakeBoldText = true } else bodyPaint, 17f)
                    }
                    y += 4f
                }
                is com.example.data.model.QuoteBlock -> {
                    drawStyledRuns(block.runs, indentPx = 14f, baseColor = android.graphics.Color.rgb(95, 90, 82))
                }
                is com.example.data.model.CalloutBlock -> {
                    val tag = when (block.tone) {
                        com.example.data.model.CalloutTone.WARNING -> "⚠ "
                        com.example.data.model.CalloutTone.TIP -> "💡 "
                        com.example.data.model.CalloutTone.INFO -> "ℹ "
                    }
                    drawStyledRuns(
                        listOf(com.example.data.model.TextRun(text = tag)) + block.runs,
                        indentPx = 12f
                    )
                }
                is com.example.data.model.CodeBlock -> {
                    val codePaint = android.graphics.Paint(bodyPaint).apply {
                        typeface = android.graphics.Typeface.MONOSPACE
                        textSize = 10.5f
                    }
                    for (line in block.code.lines()) {
                        drawWrapped(line, codePaint, 15f)
                    }
                }
                is com.example.data.model.DividerBlock -> {
                    ensureSpace(14f)
                    canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
                    y += 14f
                }
                is com.example.data.model.ImageBlock -> {
                    drawWrapped("[Image: ${block.caption.ifBlank { block.filename }}]", metaPaint, 15f)
                }
                is com.example.data.model.AudioBlock -> {
                    drawWrapped("🎵 ${block.title.ifBlank { block.filename }}", metaPaint, 15f)
                }
                is com.example.data.model.DrawingBlock -> {
                    drawWrapped("✏️ ${block.title.ifBlank { "Dessin" }}", metaPaint, 15f)
                }
            }
        }

        pdfDoc.finishPage(page)
        pdfDoc.writeTo(outputStream)
        pdfDoc.close()
    }

    suspend fun readExternalTextFile(uri: Uri): Result<ExternalFilePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val name = resolveDisplayName(uri)?.takeIf { it.isNotBlank() } ?: "document.md"
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: throw IllegalStateException("Impossible de lire ce fichier")
            val mime = context.contentResolver.getType(uri).orEmpty()
            val noteType = inferNoteTypeForFile(name, mime)
            val isWritable = when {
                uri.scheme == "file" -> uri.path?.let { File(it).canWrite() } ?: false
                DocumentsContract.isDocumentUri(context, uri) ->
                    DocumentFile.fromSingleUri(context, uri)?.canWrite() ?: true
                else -> true // Attempt direct write via ContentResolver for FileProvider URIs; falls back on write error
            }
            ExternalFilePayload(
                uriString = uri.toString(),
                displayName = name,
                content = text,
                noteType = noteType,
                isWritable = isWritable
            )
        }
    }

    suspend fun writeExternalTextFile(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (uri.scheme == "file") {
                val path = uri.path ?: throw IllegalStateException("Chemin de fichier invalide")
                File(path).writeText(content, Charsets.UTF_8)
                return@runCatching
            }
            val stream = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: runCatching { context.contentResolver.openOutputStream(uri, "rwt") }.getOrNull()
                ?: context.contentResolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("Écriture impossible sur ce fichier")
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    suspend fun listWorkspaceFolderFiles(folderUri: Uri): List<ExternalWorkspaceFile> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(context, folderUri) ?: return@runCatching emptyList()
            if (!tree.exists() || !tree.isDirectory) return@runCatching emptyList()
            tree.listFiles()
                .asSequence()
                .filter { it.isFile }
                .mapNotNull { doc ->
                    val name = doc.name ?: return@mapNotNull null
                    if (!isPlainTextOrMarkdownFilename(name)) return@mapNotNull null
                    val content = runCatching {
                        context.contentResolver.openInputStream(doc.uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull() ?: ""
                    ExternalWorkspaceFile(
                        uriString = doc.uri.toString(),
                        displayName = name,
                        title = name.substringBeforeLast('.').ifBlank { name },
                        noteType = inferNoteTypeForFile(name, doc.type.orEmpty()),
                        content = content,
                        lastModified = doc.lastModified(),
                        isFromFolder = true
                    )
                }
                .sortedByDescending { it.lastModified }
                .toList()
        }.getOrDefault(emptyList())
    }

    suspend fun loadPinnedExternalFiles(pinned: List<PinnedExternalFile>): List<ExternalWorkspaceFile> =
        withContext(Dispatchers.IO) {
            pinned.mapNotNull { item ->
                val uri = Uri.parse(item.uriString)
                val name = runCatching { resolveDisplayName(uri) }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: item.displayName
                val content = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                }.getOrNull() ?: return@mapNotNull null
                val mime = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
                ExternalWorkspaceFile(
                    uriString = item.uriString,
                    displayName = name,
                    title = name.substringBeforeLast('.').ifBlank { name },
                    noteType = inferNoteTypeForFile(name, mime),
                    content = content,
                    lastModified = item.pinnedAt,
                    isFromFolder = false
                )
            }
        }

    suspend fun createFileInWorkspaceFolder(
        folderUri: Uri,
        rawTitle: String,
        initialContent: String = ""
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(context, folderUri)
                ?: throw IllegalStateException("Dossier inaccessible")
            val safeBase = rawTitle.trim()
                .replace(Regex("[/\\\\:*?\"<>|]"), "_")
                .ifBlank { "note_${System.currentTimeMillis() / 1000}" }
            val filename = if (safeBase.endsWith(".md", true) || safeBase.endsWith(".txt", true)) {
                safeBase
            } else {
                "$safeBase.md"
            }
            val mime = if (filename.endsWith(".txt", true)) "text/plain" else "text/markdown"
            val created = tree.createFile(mime, filename)
                ?: throw IllegalStateException("Impossible de créer $filename")
            val body = initialContent.ifBlank { "# ${safeBase.substringBeforeLast('.')}\n\n" }
            writeExternalTextFile(created.uri, body).getOrThrow()
            created.uri
        }
    }

    fun resolveFolderDisplayName(folderUri: Uri): String {
        return runCatching { DocumentFile.fromTreeUri(context, folderUri)?.name }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: folderUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
            ?: "MarkText"
    }

    private fun resolveDisplayName(uri: Uri): String? {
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

    private fun isPlainTextOrMarkdownFilename(name: String): Boolean {
        return name.endsWith(".md", true) ||
            name.endsWith(".markdown", true) ||
            name.endsWith(".txt", true)
    }

    private fun isSupportedNoteFilename(name: String): Boolean {
        return isPlainTextOrMarkdownFilename(name) || name.endsWith(".plume.enc", true)
    }

    companion object {
        fun inferNoteTypeForFile(filename: String, mimeType: String = ""): NoteType {
            return if (
                filename.endsWith(".md", ignoreCase = true) ||
                filename.endsWith(".markdown", ignoreCase = true) ||
                mimeType.contains("markdown", ignoreCase = true)
            ) {
                NoteType.MARKDOWN
            } else {
                NoteType.SIMPLE
            }
        }
    }
}
