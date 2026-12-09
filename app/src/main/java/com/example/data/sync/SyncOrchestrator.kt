package com.example.data.sync

import android.content.Context
import com.example.data.local.NoteDao
import com.example.data.local.PreferencesRepository
import com.example.data.model.NoteEntity
import com.example.data.model.SyncLogEntry
import com.example.data.model.SyncSettings
import com.example.data.model.SyncStatus
import com.example.data.repository.NotesRepository
import com.example.widget.PlumeWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.util.UUID

sealed interface SyncState {
    data object Idle : SyncState
    data object Syncing : SyncState
    data class Success(val message: String) : SyncState
    data class Error(val message: String) : SyncState
}

class SyncOrchestrator(
    private val context: Context,
    private val noteDao: NoteDao,
    private val prefsRepo: PreferencesRepository
) {
    private val webDavClient = WebDavSyncClient()
    private val calDavClient = CalDavSyncClient()
    private val safManager = SafSyncManager(context)
    private val driveClient = GoogleDriveSyncClient()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    suspend fun testWebDav(): Result<String> {
        val settings = prefsRepo.syncSettings.first()
        return webDavClient.testConnection(settings.webDav)
    }

    suspend fun testCalDav(): Result<String> {
        val settings = prefsRepo.syncSettings.first()
        return calDavClient.testConnection(settings.calDav)
    }

    suspend fun syncAll(googleAccessToken: String? = null): SyncState {
        if (_syncState.value is SyncState.Syncing) return _syncState.value
        _syncState.value = SyncState.Syncing

        val settings: SyncSettings = prefsRepo.syncSettings.first()
        val summaries = mutableListOf<String>()
        var hasErrors = false

        if (settings.webDav.enabled && settings.webDav.serverUrl.isNotBlank()) {
            val res = syncWebDav(settings)
            res.onSuccess {
                summaries.add("WebDAV: $it")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "WebDAV", it))
            }.onFailure { err ->
                hasErrors = true
                val msg = err.message ?: "Erreur WebDAV"
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "WebDAV", msg, isError = true))
            }
        }

        if (settings.saf.enabled && settings.saf.folderUri.isNotBlank()) {
            val res = syncSafFolder(settings)
            res.onSuccess {
                summaries.add("DAVx5/SAF: $it")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "DAVx5/SAF", it))
            }.onFailure { err ->
                hasErrors = true
                val msg = err.message ?: "Erreur SAF"
                summaries.add("SAF : $msg")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "DAVx5/SAF", msg, isError = true))
            }
        }

        if (settings.calDav.enabled && settings.calDav.collectionUrl.isNotBlank()) {
            val res = syncCalDav(settings)
            res.onSuccess {
                summaries.add("CalDAV: $it")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "CalDAV", it))
            }.onFailure { err ->
                hasErrors = true
                val msg = err.message ?: "Erreur CalDAV"
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "CalDAV", msg, isError = true))
            }
        }

        if (settings.googleDrive.enabled && !googleAccessToken.isNullOrBlank()) {
            val res = syncGoogleDrive(settings, googleAccessToken)
            res.onSuccess {
                summaries.add("Google Drive: $it")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "Google Drive", it))
            }.onFailure { err ->
                hasErrors = true
                val msg = err.message ?: "Erreur Google Drive"
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "Google Drive", msg, isError = true))
            }
        }

        if (!hasErrors && summaries.isNotEmpty()) {
            prefsRepo.updateLastSyncTimestamp(System.currentTimeMillis())
        }
        PlumeWidgetUpdater.refreshAll(context)

        val finalState = when {
            summaries.isEmpty() && !hasErrors -> SyncState.Success("Aucun connecteur actif")
            hasErrors -> SyncState.Error(summaries.joinToString(" • ").ifBlank { "Échec de synchronisation" })
            else -> SyncState.Success(summaries.joinToString(" • "))
        }
        _syncState.value = finalState
        return finalState
    }

    private suspend fun syncWebDav(settings: SyncSettings): Result<String> = runCatching {
        val config = settings.webDav
        webDavClient.ensureFolder(config).getOrThrow()
        val remoteItems = webDavClient.listFiles(config).getOrThrow()
        val remoteByName = remoteItems.associateBy { it.filename }

        val indexMap = remoteByName[NoteFileCodec.INDEX_FILENAME]?.let {
            webDavClient.downloadFile(config, NoteFileCodec.INDEX_FILENAME).getOrNull()
                ?.let { raw -> NoteFileCodec.decodeIndex(raw) }
        } ?: emptyMap()

        val localNotes = noteDao.getAllNotesIncludingDeleted()
        val localByFilename = localNotes.associateBy {
            it.remoteFilename.ifBlank {
                NotesRepository.buildRemoteFilename(it.title, it.id, it.type, it.isVaulted)
            }
        }

        var uploaded = 0
        var downloaded = 0
        var deleted = 0

        // 1. Push local changes / deletions
        for (note in localNotes) {
            if (note.isVaulted && !settings.syncVaultEncryptedFiles) continue
            val filename = note.remoteFilename.ifBlank {
                NotesRepository.buildRemoteFilename(note.title, note.id, note.type, note.isVaulted)
            }
            val remote = remoteByName[filename]
            if (note.isDeleted) {
                if (remote != null) {
                    webDavClient.deleteFile(config, filename)
                    deleted++
                }
                noteDao.hardDeleteNote(note.id)
                continue
            }

            if (remote == null || note.syncStatus == SyncStatus.PENDING) {
                if (remote != null && note.remoteEtag != null && remote.etag != null &&
                    remote.etag != note.remoteEtag && remote.lastModified > note.updatedAt
                ) {
                    when (settings.conflictStrategy) {
                        com.example.data.model.ConflictStrategy.KEEP_BOTH -> {
                            val remoteText = webDavClient.downloadFile(config, filename).getOrNull()
                            if (remoteText != null) {
                                saveConflictCopy(filename, remoteText, indexMap[filename], remote.lastModified)
                            }
                        }
                        com.example.data.model.ConflictStrategy.PREFER_REMOTE -> {
                            val remoteText = webDavClient.downloadFile(config, filename).getOrNull()
                            if (remoteText != null) {
                                val parsed = NoteFileCodec.parseImportedNote(
                                    filename = filename,
                                    rawText = remoteText,
                                    indexEntry = indexMap[filename],
                                    lastModified = remote.lastModified
                                )
                                noteDao.upsertNote(
                                    parsed.copy(
                                        id = note.id,
                                        remoteEtag = remote.etag,
                                        syncStatus = SyncStatus.SYNCED
                                    )
                                )
                                downloaded++
                                continue
                            }
                        }
                        com.example.data.model.ConflictStrategy.PREFER_LOCAL -> {
                            // Proceed to overwrite remote with local version
                        }
                    }
                }
                val payload = if (note.isVaulted) {
                    NoteFileCodec.serializeVaultNote(note)
                } else {
                    NoteFileCodec.serializePublicNoteContent(note)
                }
                val newEtag = webDavClient.uploadFile(config, filename, payload).getOrThrow()
                noteDao.upsertNote(
                    note.copy(
                        remoteFilename = filename,
                        remoteEtag = newEtag?.trim('"') ?: note.remoteEtag,
                        syncStatus = SyncStatus.SYNCED
                    )
                )
                uploaded++
            }
        }

        // 2. Pull remote files newer or unseen
        for (item in remoteItems) {
            if (item.filename == NoteFileCodec.INDEX_FILENAME) continue
            if (!isSyncableFilename(item.filename)) continue
            if (item.filename.endsWith(".plume.enc") && !settings.syncVaultEncryptedFiles) continue

            val existing = localByFilename[item.filename] ?: noteDao.getNoteByFilename(item.filename)
            val shouldDownload = existing == null ||
                (existing.remoteEtag != null && item.etag != null && existing.remoteEtag != item.etag && item.lastModified > existing.updatedAt) ||
                (existing.remoteEtag == null && item.lastModified > existing.updatedAt + 2000L)

            if (shouldDownload) {
                val raw = webDavClient.downloadFile(config, item.filename).getOrThrow()
                val parsed = NoteFileCodec.parseImportedNote(
                    filename = item.filename,
                    rawText = raw,
                    indexEntry = indexMap[item.filename],
                    lastModified = item.lastModified.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
                val merged = if (existing != null) {
                    parsed.copy(id = existing.id, remoteEtag = item.etag, syncStatus = SyncStatus.SYNCED)
                } else {
                    parsed.copy(remoteEtag = item.etag, syncStatus = SyncStatus.SYNCED)
                }
                noteDao.upsertNote(merged)
                downloaded++
            }
        }

        // 3. Update remote index
        val latest = noteDao.getAllNotesIncludingDeleted().filter { !it.isDeleted }
        webDavClient.uploadFile(config, NoteFileCodec.INDEX_FILENAME, NoteFileCodec.encodeIndex(latest))

        "$uploaded↑ $downloaded↓ $deleted×"
    }

    private suspend fun syncSafFolder(settings: SyncSettings): Result<String> = runCatching {
        val uriStr = settings.saf.folderUri
        val files = safManager.listFiles(uriStr).getOrThrow()
        val remoteByName = files.associateBy { it.name }
        val indexFile = remoteByName[NoteFileCodec.INDEX_FILENAME]
        val indexText = indexFile?.let { safManager.readText(it.uri).getOrThrow() }
        val indexMap = indexText?.let(NoteFileCodec::decodeIndexStrict).orEmpty()

        val localNotes = noteDao.getAllNotesIncludingDeleted()
        val localByName = localNotes.associateBy {
            it.remoteFilename.ifBlank {
                NotesRepository.buildRemoteFilename(it.title, it.id, it.type, it.isVaulted)
            }
        }

        var pushed = 0
        var pulled = 0

        for (note in localNotes) {
            if (note.isVaulted && !settings.syncVaultEncryptedFiles) continue
            val filename = note.remoteFilename.ifBlank {
                NotesRepository.buildRemoteFilename(note.title, note.id, note.type, note.isVaulted)
            }
            val remote = remoteByName[filename]
            if (note.isDeleted) {
                if (remote != null) safManager.deleteFile(remote.uri).getOrThrow()
                continue
            }
            if (remote == null && note.syncStatus == SyncStatus.SYNCED) continue
            if (remote != null && remote.lastModified > note.updatedAt + 2000L) {
                if (note.syncStatus == SyncStatus.PENDING) {
                    error("SAF conflict: $filename — local and remote changes require reconciliation")
                }
                continue
            }
            if (remote == null || note.syncStatus == SyncStatus.PENDING) {
                val text = if (note.isVaulted) {
                    NoteFileCodec.serializeVaultNote(note)
                } else {
                    NoteFileCodec.serializePublicNoteContent(note)
                }
                safManager.writeText(uriStr, filename, text, remote?.uri).getOrThrow()
                noteDao.upsertNote(note.copy(remoteFilename = filename, syncStatus = SyncStatus.SYNCED))
                pushed++
            }
        }

        for (file in files) {
            if (file.name == NoteFileCodec.INDEX_FILENAME) continue
            if (!isSyncableFilename(file.name)) continue
            if (file.name.endsWith(".plume.enc") && !settings.syncVaultEncryptedFiles) continue
            val existing = localByName[file.name] ?: noteDao.getNoteByFilename(file.name)
            if (existing?.isDeleted == true || existing?.syncStatus == SyncStatus.PENDING) continue
            if (existing == null || file.lastModified > existing.updatedAt + 2000L) {
                val raw = safManager.readText(file.uri).getOrThrow()
                val parsed = NoteFileCodec.parseImportedNote(
                    filename = file.name,
                    rawText = raw,
                    indexEntry = indexMap[file.name],
                    lastModified = file.lastModified.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
                noteDao.upsertNote(
                    if (existing != null) parsed.copy(id = existing.id, syncStatus = SyncStatus.SYNCED)
                    else parsed.copy(syncStatus = SyncStatus.SYNCED)
                )
                pulled++
            }
        }

        val latest = noteDao.getAllNotesIncludingDeleted().filter { !it.isDeleted }
        val newIndex = NoteFileCodec.encodeIndex(latest)
        if (newIndex != indexText) {
            safManager.writeText(uriStr, NoteFileCodec.INDEX_FILENAME, newIndex, indexFile?.uri).getOrThrow()
        }
        "$pushed↑ $pulled↓"
    }

    private suspend fun syncCalDav(settings: SyncSettings): Result<String> = runCatching {
        val config = settings.calDav
        val remoteJournals = calDavClient.listJournals(config).getOrThrow()
        val remoteByName = remoteJournals.associateBy { it.filename }
        val localNotes = noteDao.getAllNotesIncludingDeleted().filter { !it.isVaulted }
        val localById = localNotes.associateBy { it.id }

        var uploaded = 0
        var downloaded = 0

        for (note in localNotes) {
            val fname = "${note.id}.ics"
            val remote = remoteByName[fname]
            if (note.isDeleted) {
                if (remote != null) calDavClient.deleteJournal(config, note.id)
                continue
            }
            if (remote == null || note.syncStatus == SyncStatus.PENDING || note.updatedAt > remote.lastModified + 2000L) {
                calDavClient.uploadNoteAsVJournal(config, note).getOrThrow()
                noteDao.upsertNote(note.copy(syncStatus = SyncStatus.SYNCED))
                uploaded++
            }
        }

        for (item in remoteJournals) {
            val uid = item.filename.removeSuffix(".ics")
            val existing = localById[uid]
            if (existing == null || item.lastModified > existing.updatedAt + 2000L) {
                val journal = calDavClient.downloadJournal(config, item.filename).getOrThrow() ?: continue
                noteDao.upsertNote(journal.toNoteEntity())
                downloaded++
            }
        }
        "$uploaded↑ $downloaded↓"
    }

    private suspend fun syncGoogleDrive(settings: SyncSettings, accessToken: String): Result<String> =
        runCatching {
            val folderId = driveClient.getOrCreateFolderId(accessToken, settings.googleDrive.folderName)
                .getOrThrow()
            val remoteFiles = driveClient.listFilesInFolder(accessToken, folderId).getOrThrow()
            val remoteByName = remoteFiles.associateBy { it.name }

            val indexMap = remoteByName[NoteFileCodec.INDEX_FILENAME]?.let {
                driveClient.downloadFile(accessToken, it.id).getOrNull()
                    ?.let { raw -> NoteFileCodec.decodeIndex(raw) }
            } ?: emptyMap()

            val localNotes = noteDao.getAllNotesIncludingDeleted()
            val localByName = localNotes.associateBy {
                it.remoteFilename.ifBlank {
                    NotesRepository.buildRemoteFilename(it.title, it.id, it.type, it.isVaulted)
                }
            }

            var uploaded = 0
            var downloaded = 0

            for (note in localNotes) {
                if (note.isVaulted && !settings.syncVaultEncryptedFiles) continue
                val filename = note.remoteFilename.ifBlank {
                    NotesRepository.buildRemoteFilename(note.title, note.id, note.type, note.isVaulted)
                }
                val remote = remoteByName[filename]
                if (note.isDeleted) {
                    if (remote != null) driveClient.deleteFile(accessToken, remote.id)
                    continue
                }
                val remoteModified = remote?.modifiedMillis() ?: 0L
                if (remote == null || note.syncStatus == SyncStatus.PENDING || note.updatedAt > remoteModified + 2000L) {
                    val text = if (note.isVaulted) {
                        NoteFileCodec.serializeVaultNote(note)
                    } else {
                        NoteFileCodec.serializePublicNoteContent(note)
                    }
                    driveClient.uploadOrUpdateFile(accessToken, folderId, remote?.id, filename, text).getOrThrow()
                    noteDao.upsertNote(note.copy(remoteFilename = filename, syncStatus = SyncStatus.SYNCED))
                    uploaded++
                }
            }

            for (file in remoteFiles) {
                if (file.name == NoteFileCodec.INDEX_FILENAME) continue
                if (!isSyncableFilename(file.name)) continue
                if (file.name.endsWith(".plume.enc") && !settings.syncVaultEncryptedFiles) continue
                val existing = localByName[file.name] ?: noteDao.getNoteByFilename(file.name)
                val remoteModified = file.modifiedMillis()
                if (existing == null || remoteModified > existing.updatedAt + 2000L) {
                    val raw = driveClient.downloadFile(accessToken, file.id).getOrThrow()
                    val parsed = NoteFileCodec.parseImportedNote(
                        filename = file.name,
                        rawText = raw,
                        indexEntry = indexMap[file.name],
                        lastModified = remoteModified.takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                    noteDao.upsertNote(
                        if (existing != null) parsed.copy(id = existing.id, syncStatus = SyncStatus.SYNCED)
                        else parsed.copy(syncStatus = SyncStatus.SYNCED)
                    )
                    downloaded++
                }
            }

            val latest = noteDao.getAllNotesIncludingDeleted().filter { !it.isDeleted }
            driveClient.uploadOrUpdateFile(
                accessToken = accessToken,
                folderId = folderId,
                existingFileId = remoteByName[NoteFileCodec.INDEX_FILENAME]?.id,
                filename = NoteFileCodec.INDEX_FILENAME,
                content = NoteFileCodec.encodeIndex(latest)
            )
            "$uploaded↑ $downloaded↓"
        }

    private suspend fun saveConflictCopy(
        filename: String,
        rawText: String,
        indexEntry: PlumeIndexEntry?,
        lastModified: Long
    ) {
        val parsed = NoteFileCodec.parseImportedNote(filename, rawText, indexEntry, lastModified)
        val conflictId = UUID.randomUUID().toString()
        val conflictTitle = "${parsed.title.ifBlank { "Note" }} (Conflit)"
        noteDao.upsertNote(
            parsed.copy(
                id = conflictId,
                title = conflictTitle,
                remoteFilename = NotesRepository.buildRemoteFilename(conflictTitle, conflictId, parsed.type, parsed.isVaulted),
                syncStatus = SyncStatus.CONFLICT
            )
        )
    }

    private fun isSyncableFilename(name: String): Boolean {
        return name.endsWith(".md", true) ||
            name.endsWith(".markdown", true) ||
            name.endsWith(".txt", true) ||
            name.endsWith(".plume.enc", true)
    }
}
