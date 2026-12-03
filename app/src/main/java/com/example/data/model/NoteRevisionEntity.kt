package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "note_revisions",
    indices = [Index(value = ["noteId", "createdAt"])]
)
data class NoteRevisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: String,
    val title: String,
    val content: String,
    val formattingJson: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
