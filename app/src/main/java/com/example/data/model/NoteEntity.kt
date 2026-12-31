package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val type: NoteType = NoteType.SIMPLE,
    val color: NoteColor = NoteColor.PAPER,
    val tagsCsv: String = "",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isVaulted: Boolean = false,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val remoteFilename: String = "",
    val remoteEtag: String? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val documentJson: String = "",
    val schemaVersion: Int = PLUME_DOCUMENT_SCHEMA_VERSION,
    val fontStyleOverride: EditorFontStyle? = null,
    val fontSizeOverride: EditorFontSize? = null,
    val isReadOnly: Boolean = false,
    val attachmentsJson: String = "",
    val reminderAt: Long? = null,
    val reminderNotifiedAt: Long? = null
)
