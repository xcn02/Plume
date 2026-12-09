package com.example.data.sync

import com.example.data.model.NoteEntity
import com.example.data.model.SafSyncRecord

data class SafConflictLabel(val id: String, val title: String)

class SafConflictPreview internal constructor(
    internal val record: SafSyncRecord,
    internal val local: NoteEntity,
    internal val remoteHash: String,
    val remoteContent: String
) {
    val title: String get() = local.title
    val localContent: String get() = local.content
    val filename: String get() = record.filename
    val localTrashed: Boolean get() = local.isDeleted
    val remoteMissing: Boolean get() = record.remoteMissing
}

enum class SafConflictChoice {
    LOCAL, REMOTE, MERGE, BOTH
}

internal class SafConflictResolution(
    val preview: SafConflictPreview,
    val choice: SafConflictChoice,
    val mergedContent: String
)
