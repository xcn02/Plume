package com.example

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.CryptoManager
import com.example.data.model.AudioBlock
import com.example.data.model.BlockListStyle
import com.example.data.model.DrawingBlock
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.MediaKind
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteType
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.SyncStatus
import com.example.data.model.TextRun
import com.example.features.drawing.DrawingBitmapRenderer
import com.example.features.drawing.DrawingCodec
import com.example.features.drawing.DrawingDocument
import com.example.features.drawing.DrawingPoint
import com.example.features.drawing.DrawingStroke
import com.example.features.drawing.DrawingTool
import com.example.features.tasks.TasksManager
import com.example.ui.components.BlockDocumentCodec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlumeFeatures20Test {

    @Test
    fun `feature toggles default to true and toggle independently`() {
        runBlocking {
        val app = ApplicationProvider.getApplicationContext<PlumeApplication>()
        val prefs = app.preferencesRepository

        // Ensure baseline true
        prefs.setDrawingEnabled(true)
        prefs.setVoiceEnabled(true)
        prefs.setTasksEnabled(true)

        val initial = prefs.uiPreferences.first()
        assertTrue(initial.drawingEnabled)
        assertTrue(initial.voiceEnabled)
        assertTrue(initial.tasksEnabled)

        // Toggle drawing off alone
        prefs.setDrawingEnabled(false)
        var ui = prefs.uiPreferences.first()
        assertFalse(ui.drawingEnabled)
        assertTrue(ui.voiceEnabled)
        assertTrue(ui.tasksEnabled)

        // Toggle voice off, tasks stays true
        prefs.setVoiceEnabled(false)
        ui = prefs.uiPreferences.first()
        assertFalse(ui.drawingEnabled)
        assertFalse(ui.voiceEnabled)
        assertTrue(ui.tasksEnabled)

        // Toggle tasks off, drawing back on
        prefs.setTasksEnabled(false)
        prefs.setDrawingEnabled(true)
        ui = prefs.uiPreferences.first()
        assertTrue(ui.drawingEnabled)
        assertFalse(ui.voiceEnabled)
        assertFalse(ui.tasksEnabled)

        // Restore defaults
        prefs.setDrawingEnabled(true)
        prefs.setVoiceEnabled(true)
        prefs.setTasksEnabled(true)
        }
    }

    @Test
    fun `drawing codec and bitmap renderer produce valid roundtrip json and png`() {
        val doc = DrawingDocument(
            version = 1,
            width = 1200,
            height = 1500,
            backgroundArgb = 0xFFFFFFFFL,
            strokes = listOf(
                DrawingStroke(
                    id = "s-pen",
                    tool = DrawingTool.PEN,
                    colorArgb = 0xFF1E1D1BL,
                    strokeWidth = 0.008f,
                    points = listOf(
                        DrawingPoint(0.1f, 0.2f),
                        DrawingPoint(0.4f, 0.5f),
                        DrawingPoint(0.8f, 0.3f)
                    )
                ),
                DrawingStroke(
                    id = "s-hl",
                    tool = DrawingTool.HIGHLIGHTER,
                    colorArgb = 0xFFFFD54FL,
                    strokeWidth = 0.015f,
                    points = listOf(DrawingPoint(0.5f, 0.6f))
                )
            )
        )

        val encoded = DrawingCodec.encode(doc)
        val decoded = DrawingCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(doc, decoded)
        assertNull(DrawingCodec.decode("   "))
        assertNull(DrawingCodec.decode("{invalid json"))

        val pngBytes = DrawingBitmapRenderer.renderToPngBytes(doc, targetWidth = 640)
        assertTrue(pngBytes.isNotEmpty())
        val bitmap = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
        assertNotNull(bitmap)
        assertEquals(640, bitmap.width)
        assertEquals(800, bitmap.height)
        bitmap.recycle()
    }

    @Test
    fun `drawing and audio attachments encrypt with vault, survive re-encryption, and prune preserves companion`() {
        runBlocking {
        val app = ApplicationProvider.getApplicationContext<PlumeApplication>()
        val manager = app.imageAttachmentManager

        val drawDoc = DrawingDocument(
            strokes = listOf(
                DrawingStroke(
                    id = "st-1",
                    tool = DrawingTool.PENCIL,
                    points = listOf(DrawingPoint(0.2f, 0.2f), DrawingPoint(0.7f, 0.8f))
                )
            )
        )
        val drawJson = DrawingCodec.encode(drawDoc)
        val drawPng = DrawingBitmapRenderer.renderToPngBytes(drawDoc, targetWidth = 400)

        val plainDrawingAtt = manager.saveDrawing(
            drawingJson = drawJson,
            previewPngBytes = drawPng,
            width = drawDoc.width,
            height = drawDoc.height,
            vaultKey = null
        ).getOrThrow()

        assertEquals(MediaKind.DRAWING, plainDrawingAtt.mediaType)
        assertTrue(plainDrawingAtt.companionFilename.endsWith(".plumedraw"))
        assertTrue(manager.hasLocalFile(plainDrawingAtt))
        assertEquals(drawJson, manager.loadDrawingJson(plainDrawingAtt, vaultKey = null))

        // Record audio file import
        val tempAudio = File(app.cacheDir, "unit_rec.m4a").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x11, 0x22, 0x33))
        }
        val plainAudioAtt = manager.importRecordedAudioFile(
            sourceFile = tempAudio,
            durationMs = 4500L,
            vaultKey = null
        ).getOrThrow()
        assertEquals(MediaKind.AUDIO, plainAudioAtt.mediaType)
        assertEquals(4500L, plainAudioAtt.durationMs)
        assertTrue(manager.hasLocalFile(plainAudioAtt))

        // Prune keeps both preview + .plumedraw companion + audio, deletes orphan
        val orphan = manager.fileForStorageName("orphan_unused.tmp").apply { writeText("junk") }
        assertTrue(orphan.exists())
        manager.pruneUnreferencedFiles(listOf(plainDrawingAtt, plainAudioAtt))
        assertFalse(orphan.exists())
        assertTrue(manager.hasLocalFile(plainDrawingAtt))
        assertTrue(manager.hasLocalFile(plainAudioAtt))

        // Encrypt for vault -> both PNG + .plumedraw + audio encrypted
        val (_, key1) = CryptoManager.createMasterVerificationToken("pass-one")
        val (_, key2) = CryptoManager.createMasterVerificationToken("pass-two")

        val encDrawing = manager.encryptAttachmentForVault(plainDrawingAtt, key1)
        val encAudio = manager.encryptAttachmentForVault(plainAudioAtt, key1)
        assertTrue(encDrawing.isEncrypted)
        assertTrue(encAudio.isEncrypted)
        assertTrue(manager.hasLocalFile(encDrawing))
        assertTrue(manager.hasLocalFile(encAudio))
        assertNull(manager.loadDrawingJson(encDrawing, vaultKey = null))
        assertEquals(drawJson, manager.loadDrawingJson(encDrawing, vaultKey = key1))

        val playbackFile = manager.prepareAudioPlaybackFile(encAudio, vaultKey = key1)
        assertNotNull(playbackFile)
        assertTrue(playbackFile!!.exists() && playbackFile.length() == 7L)

        // Re-encrypt with new key
        manager.reEncryptAttachment(encDrawing, key1, key2)
        manager.reEncryptAttachment(encAudio, key1, key2)
        assertNull(manager.loadDrawingJson(encDrawing, vaultKey = key1))
        assertEquals(drawJson, manager.loadDrawingJson(encDrawing, vaultKey = key2))
        assertNotNull(manager.prepareAudioPlaybackFile(encAudio, vaultKey = key2))

        // Decrypt back to public
        val decDrawing = manager.decryptAttachmentFromVault(encDrawing, key2)
        val decAudio = manager.decryptAttachmentFromVault(encAudio, key2)
        assertFalse(decDrawing.isEncrypted)
        assertFalse(decAudio.isEncrypted)
        assertEquals(drawJson, manager.loadDrawingJson(decDrawing, vaultKey = null))

        manager.deleteAttachmentFile(decDrawing)
        manager.deleteAttachmentFile(decAudio)
        assertFalse(manager.hasLocalFile(decDrawing))
        assertFalse(manager.hasLocalFile(decAudio))
        }
    }

    @Test
    fun `blockDocumentCodec and backupManager zip preserve drawingBlock, audioBlock and assets`() {
        runBlocking {
        val app = ApplicationProvider.getApplicationContext<PlumeApplication>()
        val repo = app.notesRepository
        val manager = app.imageAttachmentManager

        val drawDoc = DrawingDocument(
            strokes = listOf(
                DrawingStroke(
                    id = "s-zip",
                    tool = DrawingTool.PEN,
                    points = listOf(DrawingPoint(0.1f, 0.1f), DrawingPoint(0.9f, 0.9f))
                )
            )
        )
        val drawJson = DrawingCodec.encode(drawDoc)
        val drawPng = DrawingBitmapRenderer.renderToPngBytes(drawDoc, targetWidth = 400)
        val drawingAtt = manager.saveDrawing(
            drawingJson = drawJson,
            previewPngBytes = drawPng,
            width = drawDoc.width,
            height = drawDoc.height,
            vaultKey = null
        ).getOrThrow()

        val tempAudio = File(app.cacheDir, "zip_audio.m4a").apply {
            writeBytes(byteArrayOf(0x10, 0x20, 0x30, 0x40))
        }
        val audioAtt = manager.importRecordedAudioFile(tempAudio, durationMs = 2200L, vaultKey = null).getOrThrow()

        val doc = PlumeDocument(
            schemaVersion = 1,
            blocks = listOf(
                DrawingBlock(
                    id = "blk-draw",
                    attachmentId = drawingAtt.id,
                    previewFilename = drawingAtt.filename,
                    drawingFilename = drawingAtt.companionFilename,
                    title = "Schéma",
                    width = drawingAtt.width,
                    height = drawingAtt.height
                ),
                AudioBlock(
                    id = "blk-audio",
                    attachmentId = audioAtt.id,
                    filename = audioAtt.filename,
                    title = "Mémo",
                    durationMs = 2200L
                )
            )
        )

        val encodedDoc = BlockDocumentCodec.encode(doc)
        val decodedDoc = BlockDocumentCodec.decode(encodedDoc)
        assertEquals(2, decodedDoc.blocks.size)
        assertTrue(decodedDoc.blocks[0] is DrawingBlock)
        assertTrue(decodedDoc.blocks[1] is AudioBlock)

        val md = BlockDocumentCodec.toMarkdown(decodedDoc)
        assertTrue(md.contains(drawingAtt.filename))
        assertTrue(md.contains(audioAtt.filename))

        val reparsed = BlockDocumentCodec.fromMarkdown(md, existingDoc = decodedDoc)
        assertTrue(reparsed.blocks.any { it is DrawingBlock && it.previewFilename == drawingAtt.filename })
        assertTrue(reparsed.blocks.any { it is AudioBlock && it.filename == audioAtt.filename })

        val note = repo.createNote(NoteType.MARKDOWN).copy(
            title = "Note Médias 2.0",
            content = BlockDocumentCodec.toPlainText(doc),
            documentJson = encodedDoc,
            attachments = listOf(drawingAtt, audioAtt)
        )
        repo.saveNote(note)

        val zipFile = File(app.cacheDir, "plume20_media_backup.zip")
        val zipUri = Uri.fromFile(zipFile)
        val exported = app.backupManager.exportAllToZip(zipUri).getOrThrow()
        assertTrue(exported >= 1)

        // Hard delete local note + media files
        repo.softDeleteNote(note.id)
        assertEquals(1, repo.hardDeleteNote(note.id))
        assertFalse(manager.hasLocalFile(drawingAtt))
        assertFalse(manager.hasLocalFile(audioAtt))

        // Restore from ZIP
        val imported = app.backupManager.importFromZip(zipUri).getOrThrow()
        assertTrue(imported >= 1)

        val restored = repo.getNoteById(note.id)
        assertNotNull(restored)
        assertEquals(2, restored!!.attachments.size)
        val restoredDraw = restored.attachments.first { it.mediaType == MediaKind.DRAWING }
        val restoredAudio = restored.attachments.first { it.mediaType == MediaKind.AUDIO }
        assertTrue(manager.hasLocalFile(restoredDraw))
        assertEquals(drawJson, manager.loadDrawingJson(restoredDraw, vaultKey = null))
        assertTrue(manager.hasLocalFile(restoredAudio))

        repo.softDeleteNote(note.id)
        repo.hardDeleteNote(note.id)
        zipFile.delete()
        }
    }

    @Test
    fun `tasksManager extracts active tasks, sorts unchecked first, and mutates checklist blocks cleanly`() {
        val docActive = PlumeDocument(
            blocks = listOf(
                ListBlock(
                    id = "chk-1",
                    style = BlockListStyle.CHECKLIST,
                    items = listOf(
                        ListItemData(id = "t-done", checked = true, runs = listOf(TextRun("Fait"))),
                        ListItemData(id = "t-todo", checked = false, runs = listOf(TextRun("À faire"))),
                        ListItemData(id = "t-empty", checked = false, runs = listOf(TextRun("   ")))
                    )
                )
            )
        )
        fun makeNote(
            id: String,
            title: String,
            doc: PlumeDocument,
            isDeleted: Boolean = false,
            isArchived: Boolean = false,
            isVaulted: Boolean = false,
            updatedAt: Long = 100L
        ): Note = Note(
            id = id,
            title = title,
            content = BlockDocumentCodec.toPlainText(doc),
            documentJson = BlockDocumentCodec.encode(doc),
            type = NoteType.MARKDOWN,
            color = NoteColor.PAPER,
            tags = emptyList(),
            isPinned = false,
            isVaulted = isVaulted,
            isArchived = isArchived,
            isDeleted = isDeleted,
            createdAt = 10L,
            updatedAt = updatedAt,
            remoteFilename = "$id.md",
            remoteEtag = null,
            syncStatus = SyncStatus.SYNCED
        )

        val normalNote = makeNote("n-active", "Courses", docActive, updatedAt = 500L)
        val deletedNote = makeNote("n-del", "Corbeille", docActive, isDeleted = true)
        val archivedNote = makeNote("n-arch", "Archive", docActive, isArchived = true)
        val vaultedNote = makeNote("n-vault", "Coffre", docActive, isVaulted = true)
        val plainNote = makeNote(
            "n-plain",
            "Note simple",
            PlumeDocument(blocks = listOf(ParagraphBlock(runs = listOf(TextRun("Texte"))))),
            updatedAt = 900L
        )

        val allNotes = listOf(plainNote, deletedNote, archivedNote, vaultedNote, normalNote)

        val tasks = TasksManager.extractTasks(allNotes)
        assertEquals(2, tasks.size)
        // Unchecked appears before checked, blank item excluded, deleted/archived/vaulted excluded
        assertEquals("t-todo", tasks[0].itemId)
        assertFalse(tasks[0].checked)
        assertEquals("t-done", tasks[1].itemId)
        assertTrue(tasks[1].checked)

        val targets = TasksManager.extractTargetNotes(allNotes)
        assertEquals(listOf("n-active", "n-plain"), targets.map { it.id })
        assertTrue(targets[0].hasChecklist)
        assertFalse(targets[1].hasChecklist)

        // Add task to blank paragraph note replaces empty paragraph with checklist
        val emptyDoc = PlumeDocument(blocks = listOf(ParagraphBlock()))
        val afterAdd = TasksManager.addTaskToDocument(emptyDoc, "  Acheter du pain  ")
        assertEquals(1, afterAdd.blocks.size)
        val addedList = afterAdd.blocks.single() as ListBlock
        assertEquals(BlockListStyle.CHECKLIST, addedList.style)
        assertEquals("Acheter du pain", BlockDocumentCodec.runsPlainText(addedList.items.single().runs))
        val itemId = addedList.items.single().id

        // Toggle task
        val afterToggle = TasksManager.toggleTaskInDocument(afterAdd, addedList.id, itemId)
        assertTrue((afterToggle.blocks.single() as ListBlock).items.single().checked)

        // Rename task
        val afterRename = TasksManager.renameTaskInDocument(afterToggle, addedList.id, itemId, "Acheter du lait")
        assertEquals(
            "Acheter du lait",
            BlockDocumentCodec.runsPlainText((afterRename.blocks.single() as ListBlock).items.single().runs)
        )

        // Delete last task falls back cleanly to ParagraphBlock
        val afterDelete = TasksManager.deleteTaskFromDocument(afterRename, addedList.id, itemId)
        assertEquals(1, afterDelete.blocks.size)
        assertTrue(afterDelete.blocks.single() is ParagraphBlock)
    }
}
