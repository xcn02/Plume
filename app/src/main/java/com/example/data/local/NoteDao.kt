package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.model.NoteEntity
import com.example.data.model.SafSyncRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM saf_sync_records WHERE folderUri = :folderUri")
    suspend fun getSafSyncRecords(folderUri: String): List<SafSyncRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSafSyncRecord(record: SafSyncRecord)

    @Transaction
    suspend fun commitSafSync(
        expected: NoteEntity?,
        note: NoteEntity,
        record: SafSyncRecord,
        copy: NoteEntity? = null
    ) {
        check(getNoteById(note.id) == expected) { "Une note a changé pendant la synchronisation SAF" }
        if (expected != note) upsertNote(note)
        putSafSyncRecord(record)
        if (copy != null) upsertNote(copy)
    }

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 0 AND isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun observePublicNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 0 AND isArchived = 1 ORDER BY updatedAt DESC")
    fun observeArchivedNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 1 ORDER BY isPinned DESC, updatedAt DESC")
    fun observeVaultNotes(): Flow<List<NoteEntity>>

    @Query("UPDATE notes SET isArchived = :archived, isPinned = CASE WHEN :archived = 1 THEN 0 ELSE isPinned END, syncStatus = 'PENDING', updatedAt = :timestamp WHERE id = :id")
    suspend fun setNoteArchived(id: String, archived: Boolean, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE remoteFilename = :filename AND isDeleted = 0 LIMIT 1")
    suspend fun getNoteByFilename(filename: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 0 AND isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC LIMIT :limit")
    suspend fun getWidgetNotes(limit: Int = 6): List<NoteEntity>

    @Query("SELECT * FROM notes")
    suspend fun getAllNotesIncludingDeleted(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Query("SELECT * FROM notes WHERE isDeleted = 1 AND isVaulted = 0 ORDER BY updatedAt DESC")
    fun observeTrashNotes(): Flow<List<NoteEntity>>

    @Query("UPDATE notes SET isDeleted = 0, syncStatus = 'PENDING', updatedAt = :timestamp WHERE id = :id")
    suspend fun restoreFromTrash(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isDeleted = 1, syncStatus = 'PENDING', updatedAt = :timestamp WHERE id = :id")
    suspend fun softDeleteNote(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("""
        DELETE FROM notes WHERE isDeleted = 1 AND NOT EXISTS (
            SELECT 1 FROM saf_sync_records WHERE noteId = notes.id AND folderUri = :folderUri AND deleted = 0
        )
    """)
    suspend fun emptyTrash(folderUri: String = ""): Int

    @Query("""
        DELETE FROM notes WHERE id = :id AND isDeleted = 1 AND NOT EXISTS (
            SELECT 1 FROM saf_sync_records WHERE noteId = notes.id AND folderUri = :folderUri AND deleted = 0
        )
    """)
    suspend fun hardDeleteNote(id: String, folderUri: String = ""): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevision(revision: com.example.data.model.NoteRevisionEntity)

    @Query("SELECT * FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun observeRevisionsForNote(noteId: String): Flow<List<com.example.data.model.NoteRevisionEntity>>

    @Query("SELECT * FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestRevisionForNote(noteId: String): com.example.data.model.NoteRevisionEntity?

    @Query("DELETE FROM note_revisions WHERE noteId = :noteId AND id NOT IN (SELECT id FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC LIMIT :keepCount)")
    suspend fun pruneOldRevisions(noteId: String, keepCount: Int = 12)
}
