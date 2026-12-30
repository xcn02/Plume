package com.example.data.sync

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlumeDatabase
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.SafConfig
import com.example.data.model.SyncSettings
import com.example.data.model.SyncStatus
import com.example.data.model.TextMarks
import com.example.data.model.TextRun
import com.example.data.model.WebDavConfig
import com.example.ui.components.BlockDocumentCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafFileSyncTest {
    @Test
    fun externalMarkdownSaveUpdatesTheOriginalAndRepeatedSyncDoesNotWrite() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PlumeDatabase::class.java
        ).build()
        try {
            val dao = database.noteDao()
            val provider = FakeDocuments()
            val settings = SyncSettings(saf = SafConfig(enabled = true, folderUri = "content://test/tree"))
            val engine = SafFileSync(dao, provider)
            val note = NoteEntity(
                id = UUID.randomUUID().toString(), title = "Test",
                content = "Original", type = NoteType.MARKDOWN
            )
            dao.upsertNote(note)
            engine.sync(settings)
            val (oldUri, original) = provider.contents.entries.single { it.value.first.endsWith(".md") }
            val savedUri = Uri.parse("content://test/document/replacement")
            provider.contents.remove(oldUri)
            val edited = "# Test\r\n\r\n**Retouche kDrive**"
            provider.contents[savedUri] = original.first to edited

            assertEquals("1 note reçue", engine.sync(settings))
            val writes = provider.writes
            repeat(2) { assertEquals("Aucun changement", engine.sync(settings)) }
            val imported = dao.getAllNotesIncludingDeleted().single()
            assertEquals(note.id, imported.id)
            assertEquals("Retouche kDrive", imported.content)
            assertEquals(
                "**Retouche kDrive**",
                BlockDocumentCodec.toMarkdown(BlockDocumentCodec.decode(imported.documentJson))
            )
            assertEquals(edited, provider.contents.getValue(savedUri).second)
            assertEquals(writes, provider.writes)
            assertTrue(engine.conflicts(settings).isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun replacementOfNonCanonicalFileReusesTheSafRecordWithoutAnIndex() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PlumeDatabase::class.java
        ).build()
        try {
            val dao = database.noteDao()
            val provider = FakeDocuments()
            val settings = SyncSettings(
                saf = SafConfig(enabled = true, folderUri = "content://test/tree"),
                webDav = WebDavConfig(enabled = true)
            )
            val engine = SafFileSync(dao, provider)
            val oldUri = Uri.parse("content://test/document/external")
            provider.contents[oldUri] = "test.md" to "Original"
            engine.sync(settings)
            val original = dao.getAllNotesIncludingDeleted().single()
            dao.upsertNote(original.copy(remoteFilename = "autre-connecteur.md"))
            dao.upsertNote(NoteEntity(
                id = UUID.randomUUID().toString(), title = "Ancienne copie",
                content = "Sauvegarde", syncStatus = SyncStatus.CONFLICT
            ))
            provider.contents.clear()
            provider.contents[Uri.parse("content://test/document/replacement")] = "test.md" to "Actualisé"

            engine.sync(settings)
            val writes = provider.writes
            engine.sync(settings)
            assertEquals(2, dao.getAllNotesIncludingDeleted().size)
            assertEquals("Actualisé", dao.getNoteById(original.id)?.content)
            assertEquals(listOf("test.md"), provider.contents.values.map { it.first }.filter { it.endsWith(".md") })
            assertEquals(2, provider.contents.size)
            assertEquals(writes, provider.writes)
        } finally {
            database.close()
        }
    }

    @Test
    fun renameAndEditWithoutTimestampChangePreserveIdentityAndConflicts() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PlumeDatabase::class.java
        ).build()
        try {
            val dao = database.noteDao()
            val provider = FakeDocuments()
            val settings = SyncSettings(saf = SafConfig(enabled = true, folderUri = "content://test/tree"))
            val engine = SafFileSync(dao, provider)
            val note = NoteEntity(id = UUID.randomUUID().toString(), title = "Test", content = "Original")
            dao.upsertNote(note)
            engine.sync(settings)
            val uri = provider.contents.entries.single { it.value.first.endsWith(".txt") }.key

            provider.contents[uri] = "renamed.txt" to "Test\n\nRemote edit"
            engine.sync(settings)
            val imported = dao.getAllNotesIncludingDeleted().single()
            assertEquals(note.id, imported.id)
            assertEquals("Remote edit", imported.content)
            assertEquals("renamed.txt", imported.remoteFilename)

            val writes = provider.writes
            engine.sync(settings)
            assertEquals(writes, provider.writes)

            dao.upsertNote(
                imported.copy(
                    content = "Local edit",
                    documentJson = BlockDocumentCodec.encode(BlockDocumentCodec.fromMarkdown("Local edit"))
                )
            )
            provider.contents[uri] = "renamed.txt" to "Different remote edit"
            repeat(2) { assertTrue(runCatching { engine.sync(settings) }.isFailure) }
            assertEquals("Local edit", dao.getAllNotesIncludingDeleted().single().content)
            assertEquals("Different remote edit", provider.contents.getValue(uri).second)
            assertTrue(dao.getSafSyncRecords(settings.saf.folderUri).single().conflict)

            provider.offline = true
            assertTrue(runCatching { engine.sync(settings) }.isFailure)
            assertEquals(1, dao.getAllNotesIncludingDeleted().size)
            assertEquals(2, provider.contents.size)
        } finally {
            database.close()
        }
    }

    @Test
    fun stalePreviewIsRejectedAndKeepingBothCreatesOneCopy() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PlumeDatabase::class.java
        ).build()
        try {
            val dao = database.noteDao()
            val provider = FakeDocuments()
            val settings = SyncSettings(saf = SafConfig(enabled = true, folderUri = "content://test/tree"))
            val engine = SafFileSync(dao, provider)
            val note = NoteEntity(id = UUID.randomUUID().toString(), title = "Test", content = "Original")
            dao.upsertNote(note)
            engine.sync(settings)
            val (uri, original) = provider.contents.entries.single { it.value.first.endsWith(".txt") }
            dao.upsertNote(dao.getNoteById(note.id)!!.copy(content = "Local edit"))
            provider.contents[uri] = original.first to "Remote edit"
            assertTrue(runCatching { engine.sync(settings) }.isFailure)
            val stale = engine.preview(settings, note.id)
            assertEquals("Local edit", stale.localContent)
            assertEquals("Remote edit", stale.remoteContent)

            provider.contents[uri] = original.first to "New remote edit"
            assertTrue(runCatching {
                engine.sync(settings, SafConflictResolution(stale, SafConflictChoice.LOCAL, ""))
            }.isFailure)
            assertEquals("New remote edit", provider.contents.getValue(uri).second)

            val current = engine.preview(settings, note.id)
            engine.sync(settings, SafConflictResolution(current, SafConflictChoice.BOTH, ""))
            assertTrue(engine.conflicts(settings).isEmpty())
            assertEquals("New remote edit", dao.getNoteById(note.id)?.content)
            val copy = dao.getAllNotesIncludingDeleted().single { it.id != note.id }
            assertEquals("Local edit", copy.content)

            assertTrue(runCatching {
                engine.sync(settings, SafConflictResolution(current, SafConflictChoice.BOTH, ""))
            }.isFailure)
            engine.sync(settings)
            assertEquals(2, dao.getAllNotesIncludingDeleted().size)
            assertEquals(2, provider.contents.values.count { it.first.endsWith(".txt") })
        } finally {
            database.close()
        }
    }

    @Test
    fun migrationResumesAfterMarkdownWriteAndRestorationReusesUuid() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), PlumeDatabase::class.java
        ).build()
        try {
            val dao = database.noteDao()
            val provider = FakeDocuments()
            val settings = SyncSettings(saf = SafConfig(enabled = true, folderUri = "content://test/tree"))
            val engine = SafFileSync(dao, provider)
            val note = NoteEntity(id = UUID.randomUUID().toString(), title = "Test", content = "Original")
            dao.upsertNote(note)
            engine.sync(settings)
            val plainFile = provider.contents.entries.single { it.value.first.endsWith(".txt") }.key
            dao.upsertNote(dao.getNoteById(note.id)!!.copy(
                documentJson = BlockDocumentCodec.encode(
                    PlumeDocument(
                        blocks = listOf(
                            ParagraphBlock(
                                runs = listOf(TextRun(text = "Original", marks = TextMarks(bold = true)))
                            )
                        )
                    )
                )
            ))
            provider.failDeletes = true
            assertTrue(runCatching { engine.sync(settings) }.isFailure)
            assertTrue(provider.contents.containsKey(plainFile))
            assertEquals(1, provider.contents.values.count { it.first == "${note.id}.md" })
            provider.failDeletes = false
            engine.sync(settings)
            assertTrue(!provider.contents.containsKey(plainFile))
            val markdown = provider.contents.entries.single { it.value.first == "${note.id}.md" }
            assertTrue(markdown.value.second.contains("**Original**"))

            provider.contents.remove(markdown.key)
            assertTrue(runCatching { engine.sync(settings) }.isFailure)
            assertTrue(!dao.getNoteById(note.id)!!.isDeleted)
            val missing = engine.preview(settings, note.id)
            assertTrue(missing.remoteMissing)
            engine.sync(settings, SafConflictResolution(missing, SafConflictChoice.REMOTE, ""))
            assertTrue(dao.getNoteById(note.id)!!.isDeleted)
            dao.restoreFromTrash(note.id)
            engine.sync(settings)
            assertEquals(note.id, dao.getAllNotesIncludingDeleted().single().id)
            assertEquals(1, provider.contents.values.count { it.first == "${note.id}.md" })
        } finally {
            database.close()
        }
    }

    private class FakeDocuments : SafDocumentStore {
        val contents = linkedMapOf<Uri, Pair<String, String>>()
        var writes = 0
        var offline = false
        var failDeletes = false

        override suspend fun listFiles(treeUriString: String): Result<List<SafFileEntry>> = runCatching {
            check(!offline)
            contents.map { (id, value) -> SafFileEntry(value.first, 0, id) }
        }

        override suspend fun readText(uri: Uri): Result<String> = runCatching {
            contents.getValue(uri).second
        }

        override suspend fun writeText(
            treeUriString: String,
            filename: String,
            content: String,
            expectedUri: Uri?,
            expectedContent: String?
        ): Result<Uri> = runCatching {
            val existing = contents.entries.singleOrNull { it.value.first == filename }
            check(existing?.key == expectedUri && existing?.value?.second == expectedContent)
            val uri = expectedUri ?: Uri.parse("content://test/document/$writes")
            writes++
            contents[uri] = filename to content
            uri
        }

        override suspend fun deleteFile(uri: Uri, expectedContent: String): Result<Unit> = runCatching {
            check(!failDeletes && contents.getValue(uri).second == expectedContent)
            contents.remove(uri)
            Unit
        }
    }
}
