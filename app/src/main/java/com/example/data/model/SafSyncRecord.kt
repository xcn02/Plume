package com.example.data.model

import androidx.room.Entity
import androidx.room.ColumnInfo

@Entity(tableName = "saf_sync_records", primaryKeys = ["folderUri", "noteId"])
data class SafSyncRecord(
    val folderUri: String,
    val noteId: String,
    val filename: String,
    val documentUri: String,
    val localHash: String,
    val remoteHash: String,
    val syncedAt: Long,
    val conflict: Boolean = false,
    val deleted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val deletionStarted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val remoteMissing: Boolean = false,
    @ColumnInfo(defaultValue = "''") val migrationHash: String = ""
)
