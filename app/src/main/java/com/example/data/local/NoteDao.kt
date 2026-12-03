package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun observePublicNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 1 ORDER BY isPinned DESC, updatedAt DESC")
    fun observeVaultNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE remoteFilename = :filename AND isDeleted = 0 LIMIT 1")
    suspend fun getNoteByFilename(filename: String): NoteEntity?

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isVaulted = 0 ORDER BY isPinned DESC, updatedAt DESC LIMIT :limit")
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

    @Query("DELETE FROM notes WHERE isDeleted = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun hardDeleteNote(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevision(revision: com.example.data.model.NoteRevisionEntity)

    @Query("SELECT * FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun observeRevisionsForNote(noteId: String): Flow<List<com.example.data.model.NoteRevisionEntity>>

    @Query("SELECT * FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestRevisionForNote(noteId: String): com.example.data.model.NoteRevisionEntity?

    @Query("DELETE FROM note_revisions WHERE noteId = :noteId AND id NOT IN (SELECT id FROM note_revisions WHERE noteId = :noteId ORDER BY createdAt DESC LIMIT :keepCount)")
    suspend fun pruneOldRevisions(noteId: String, keepCount: Int = 12)
}
