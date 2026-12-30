package com.example.data.sync

import android.content.Context
import com.example.data.local.NoteDao
import com.example.data.local.PreferencesRepository
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.NoteAttachmentCodec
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val prefsRepo: PreferencesRepository,
    private val imageAttachmentManager: ImageAttachmentManager? = null
) {
    private val webDavClient = WebDavSyncClient()
    private val calDavClient = CalDavSyncClient()
    private val safSync = SafFileSync(noteDao, SafSyncManager(context), imageAttachmentManager)
    private val syncMutex = Mutex()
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

    suspend fun safConflicts(settings: SyncSettings): List<SafConflictLabel> = safSync.conflicts(settings)

    suspend fun previewSafConflict(id: String): SafConflictPreview = syncMutex.withLock {
        safSync.preview(prefsRepo.syncSettings.first(), id)
    }

    suspend fun resolveSafConflict(
        preview: SafConflictPreview,
        choice: SafConflictChoice,
        mergedContent: String
    ): String = syncMutex.withLock {
        val message = safSync.sync(
            prefsRepo.syncSettings.first(), SafConflictResolution(preview, choice, mergedContent)
        )
        prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "SAF", message))
        PlumeWidgetUpdater.refreshAll(context)
        message
    }

    suspend fun syncAll(googleAccessToken: String? = null): SyncState = syncMutex.withLock {
        _syncState.value = SyncState.Syncing
        try {
            performSync(googleAccessToken).also { _syncState.value = it }
        } catch (cancelled: CancellationException) {
            _syncState.value = SyncState.Idle
            throw cancelled
        } catch (failure: Exception) {
            SyncState.Error(failure.message ?: "Échec de synchronisation").also { _syncState.value = it }
        }
    }

    private suspend fun performSync(googleAccessToken: String?): SyncState {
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
                summaries.add("WebDAV : $msg")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "WebDAV", msg, isError = true))
            }
        }

        if (settings.saf.enabled && settings.saf.folderUri.isNotBlank()) {
            val res = runCatching { safSync.sync(settings, language = prefsRepo.uiPreferences.first().language) }
            res.exceptionOrNull()?.let { if (it is CancellationException) throw it }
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

        if (settings.googleDrive.enabled) {
            val res = runCatching {
                val token = googleAccessToken?.takeIf { it.isNotBlank() }
                    ?: silentDriveToken(context, settings.googleDrive.accountEmail)
                    ?: error("Reconnectez Google Drive depuis les paramètres.")
                syncGoogleDrive(settings, token).getOrThrow()
            }
            res.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            res.onSuccess {
                summaries.add("Google Drive: $it")
                prefsRepo.appendSyncLog(SyncLogEntry(System.currentTimeMillis(), "Google Drive", it))
            }.onFailure { err ->
                hasErrors = true
                val msg = err.message ?: "Erreur Google Drive"
                summaries.add("Google Drive : $msg")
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

        check(remoteByName.size == remoteItems.size) { "Plusieurs fichiers WebDAV portent le même nom" }
        val indexItem = remoteByName[NoteFileCodec.INDEX_FILENAME]
        val indexText = indexItem?.let {
            webDavClient.downloadFile(config, NoteFileCodec.INDEX_FILENAME).getOrThrow()
        }
        val indexMap = indexText?.let(NoteFileCodec::decodeIndexStrict).orEmpty()

        val localNotes = noteDao.getAllNotesIncludingDeleted()
        val localByFilename = localNotes.associateBy {
            it.remoteFilename.ifBlank {
                NotesRepository.buildRemoteFilename(it.title, it.id, it.type, it.isVaulted)
            }
        }

        val processed = mutableSetOf<String>()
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
                    check(note.remoteEtag != null && remote.etag?.trim('"') == note.remoteEtag.trim('"')) {
                        "WebDAV : suppression en conflit avec la version distante"
                    }
                    webDavClient.deleteFile(config, remote).getOrThrow()
                    deleted++
                }
                continue
            }

            if (remote == null || note.syncStatus == SyncStatus.PENDING) {
                if (remote == null && note.syncStatus == SyncStatus.CONFLICT) continue
                val payload = if (note.isVaulted) {
                    NoteFileCodec.serializeVaultNote(note)
                } else {
                    NoteFileCodec.serializePublicNoteContent(note)
                }
                if (remote != null && note.remoteEtag != null && remote.etag != null &&
                    remote.etag.trim('"') != note.remoteEtag.trim('"')
                ) {
                    val remoteText = webDavClient.downloadFile(config, filename).getOrThrow()
                    if (remoteText == payload) {
                        noteDao.upsertNote(note.copy(
                            remoteFilename = filename,
                            remoteEtag = remote.etag.trim('"'),
                            syncStatus = SyncStatus.SYNCED
                        ))
                        processed.add(filename)
                        continue
                    }
                    when (settings.conflictStrategy) {
                        com.example.data.model.ConflictStrategy.KEEP_BOTH -> {
                            saveConflictCopy(note.id, filename, remoteText, indexMap[filename], remote.lastModified)
                        }
                        com.example.data.model.ConflictStrategy.PREFER_REMOTE -> {
                            val parsed = NoteFileCodec.parseImportedNote(
                                filename = filename,
                                rawText = remoteText,
                                indexEntry = indexMap[filename],
                                lastModified = remote.lastModified
                            )
                            noteDao.upsertNote(
                                parsed.copy(
                                    id = note.id,
                                    remoteEtag = remote.etag?.trim('"'),
                                    syncStatus = SyncStatus.SYNCED
                                )
                            )
                            processed.add(filename)
                            downloaded++
                            continue
                        }
                        com.example.data.model.ConflictStrategy.PREFER_LOCAL -> {
                            // Proceed to overwrite remote with local version
                        }
                    }
                }
                val newEtag = if (remote != null && note.remoteEtag == null) {
                    val remoteText = webDavClient.downloadFile(config, filename).getOrThrow()
                    if (remoteText == payload) {
                        remote.etag
                    } else {
                        when (settings.conflictStrategy) {
                            com.example.data.model.ConflictStrategy.KEEP_BOTH -> {
                                saveConflictCopy(note.id, filename, remoteText, indexMap[filename], remote.lastModified)
                                webDavClient.uploadFile(config, filename, payload, remote).getOrThrow()
                            }
                            com.example.data.model.ConflictStrategy.PREFER_REMOTE -> {
                                val parsed = NoteFileCodec.parseImportedNote(
                                    filename = filename,
                                    rawText = remoteText,
                                    indexEntry = indexMap[filename],
                                    lastModified = remote.lastModified
                                )
                                noteDao.upsertNote(
                                    parsed.copy(
                                        id = note.id,
                                        remoteEtag = remote.etag?.trim('"'),
                                        syncStatus = SyncStatus.SYNCED
                                    )
                                )
                                processed.add(filename)
                                downloaded++
                                continue
                            }
                            com.example.data.model.ConflictStrategy.PREFER_LOCAL -> {
                                webDavClient.uploadFile(config, filename, payload, remote).getOrThrow()
                            }
                        }
                    }
                } else {
                    webDavClient.uploadFile(config, filename, payload, remote).getOrThrow()
                }
                noteDao.upsertNote(
                    note.copy(
                        remoteFilename = filename,
                        remoteEtag = newEtag?.trim('"') ?: note.remoteEtag,
                        syncStatus = SyncStatus.SYNCED
                    )
                )
                processed.add(filename)
                uploaded++
            }
        }

        // 2. Pull remote files newer or unseen
        for (item in remoteItems) {
            if (item.filename == NoteFileCodec.INDEX_FILENAME || item.filename in processed) continue
            if (!isSyncableFilename(item.filename)) continue
            if (item.filename.endsWith(".plume.enc") && !settings.syncVaultEncryptedFiles) continue

            val existing = localByFilename[item.filename] ?: noteDao.getNoteByFilename(item.filename)
            if (existing?.isDeleted == true) continue
            val shouldDownload = existing == null ||
                (existing.remoteEtag != null && item.etag != null && existing.remoteEtag.trim('"') != item.etag.trim('"')) ||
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
                    parsed.copy(id = existing.id, remoteEtag = item.etag?.trim('"'), syncStatus = SyncStatus.SYNCED)
                } else {
                    parsed.copy(remoteEtag = item.etag?.trim('"'), syncStatus = SyncStatus.SYNCED)
                }
                noteDao.upsertNote(merged)
                downloaded++
            }
        }

        // 3. Update remote index with per-note merge (id + updatedAt)
        val allAfter = noteDao.getAllNotesIncludingDeleted()
        val deletedIds = allAfter.filter { it.isDeleted }.map { it.id }.toSet()
        val latest = allAfter.filter {
            !it.isDeleted && (it.syncStatus != SyncStatus.CONFLICT || it.remoteFilename in remoteByName)
        }
        val mergedIndex = NoteFileCodec.mergeIndexEntries(indexMap, latest, deletedIds)
        val newIndex = NoteFileCodec.encodeIndexEntries(mergedIndex.values)
        if (newIndex != indexText) {
            webDavClient.uploadFile(config, NoteFileCodec.INDEX_FILENAME, newIndex, indexItem).getOrThrow()
        }

        // 4. Sync .plume-assets image attachments
        syncWebDavAssets(config, settings, latest)

        "$uploaded↑ $downloaded↓ $deleted×"
    }

    private suspend fun syncWebDavAssets(
        config: com.example.data.model.WebDavConfig,
        settings: SyncSettings,
        activeNotes: List<NoteEntity>
    ) {
        val manager = imageAttachmentManager ?: return
        val hasPublicAttachments = activeNotes.any { !it.isVaulted && it.attachmentsJson.isNotBlank() }
        val hasEncryptedFiles = settings.syncVaultEncryptedFiles &&
            manager.listAllStoredFiles().any { it.name.endsWith(".enc", ignoreCase = true) }

        val existingSubfolderFiles = webDavClient.listSubfolderFiles(
            config, ImageAttachmentManager.ASSETS_SUBFOLDER
        ).getOrElse { emptyList() }

        if (!hasPublicAttachments && !hasEncryptedFiles && existingSubfolderFiles.isEmpty()) return

        webDavClient.ensureSubfolder(config, ImageAttachmentManager.ASSETS_SUBFOLDER).getOrNull() ?: return
        val remoteAssetNames = webDavClient.listSubfolderFiles(config, ImageAttachmentManager.ASSETS_SUBFOLDER)
            .getOrElse { existingSubfolderFiles }
            .map { it.filename }
            .toMutableSet()

        val referencedPublicAssets = buildSet {
            for (note in activeNotes) {
                if (note.isVaulted) continue
                val attachments = NoteAttachmentCodec.decode(note.attachmentsJson)
                for (att in attachments) {
                    for (storageName in att.storageFilenames()) {
                        add(storageName)
                        val mime = if (storageName.contains(".plumedraw")) {
                            "application/json"
                        } else {
                            att.mimeType.ifBlank { "image/jpeg" }
                        }
                        if (storageName !in remoteAssetNames && manager.hasLocalStorageFile(storageName)) {
                            val bytes = manager.readStoredBytesForStorageName(storageName) ?: continue
                            webDavClient.uploadBinaryFile(
                                config,
                                ImageAttachmentManager.ASSETS_SUBFOLDER,
                                storageName,
                                bytes,
                                mime
                            ).onSuccess { remoteAssetNames.add(storageName) }
                        } else if (storageName in remoteAssetNames && !manager.hasLocalStorageFile(storageName)) {
                            webDavClient.downloadBinaryFile(
                                config,
                                ImageAttachmentManager.ASSETS_SUBFOLDER,
                                storageName
                            ).onSuccess { bytes ->
                                manager.writeSyncedBytes(storageName, bytes)
                            }
                        }
                    }
                }
            }
        }

        for (remoteName in remoteAssetNames.toList()) {
            if (!remoteName.endsWith(".enc", ignoreCase = true) && remoteName !in referencedPublicAssets) {
                webDavClient.deleteSubfolderFile(config, ImageAttachmentManager.ASSETS_SUBFOLDER, remoteName)
                    .onSuccess { remoteAssetNames.remove(remoteName) }
            }
        }

        if (settings.syncVaultEncryptedFiles) {
            for (file in manager.listAllStoredFiles()) {
                if (file.name.endsWith(".enc", ignoreCase = true) && file.name !in remoteAssetNames) {
                    webDavClient.uploadBinaryFile(
                        config,
                        ImageAttachmentManager.ASSETS_SUBFOLDER,
                        file.name,
                        file.readBytes(),
                        "application/octet-stream"
                    ).onSuccess { remoteAssetNames.add(file.name) }
                }
            }
            for (remoteName in remoteAssetNames) {
                if (remoteName.endsWith(".enc", ignoreCase = true) && !manager.hasLocalStorageFile(remoteName)) {
                    webDavClient.downloadBinaryFile(
                        config,
                        ImageAttachmentManager.ASSETS_SUBFOLDER,
                        remoteName
                    ).onSuccess { bytes ->
                        manager.writeSyncedBytes(remoteName, bytes)
                    }
                }
            }
        }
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
            check(remoteByName.size == remoteFiles.size) { "Plusieurs fichiers Google Drive portent le même nom" }

            val indexMap = remoteByName[NoteFileCodec.INDEX_FILENAME]?.let {
                NoteFileCodec.decodeIndexStrict(driveClient.downloadFile(accessToken, it.id).getOrThrow())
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
                    if (remote != null) driveClient.deleteFile(accessToken, remote.id).getOrThrow()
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
                if (existing?.isDeleted == true) continue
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

            val allAfter = noteDao.getAllNotesIncludingDeleted()
            val deletedIds = allAfter.filter { it.isDeleted }.map { it.id }.toSet()
            val latest = allAfter.filter { !it.isDeleted }
            val mergedIndex = NoteFileCodec.mergeIndexEntries(indexMap, latest, deletedIds)
            driveClient.uploadOrUpdateFile(
                accessToken = accessToken,
                folderId = folderId,
                existingFileId = remoteByName[NoteFileCodec.INDEX_FILENAME]?.id,
                filename = NoteFileCodec.INDEX_FILENAME,
                content = NoteFileCodec.encodeIndexEntries(mergedIndex.values)
            ).getOrThrow()

            syncGoogleDriveAssets(accessToken, folderId, settings, latest)

            "$uploaded↑ $downloaded↓"
        }

    private suspend fun syncGoogleDriveAssets(
        accessToken: String,
        parentFolderId: String,
        settings: SyncSettings,
        activeNotes: List<NoteEntity>
    ) {
        val manager = imageAttachmentManager ?: return
        val hasPublicAttachments = activeNotes.any { !it.isVaulted && it.attachmentsJson.isNotBlank() }
        val hasEncryptedFiles = settings.syncVaultEncryptedFiles &&
            manager.listAllStoredFiles().any { it.name.endsWith(".enc", ignoreCase = true) }
        val existingSubfolderId = driveClient.findSubfolderId(
            accessToken, parentFolderId, ImageAttachmentManager.ASSETS_SUBFOLDER
        ).getOrNull()

        if (existingSubfolderId == null && !hasPublicAttachments && !hasEncryptedFiles) return

        val assetsFolderId = existingSubfolderId ?: driveClient.getOrCreateSubfolderId(
            accessToken, parentFolderId, ImageAttachmentManager.ASSETS_SUBFOLDER
        ).getOrNull() ?: return
        val remoteAssets = driveClient.listFilesInFolder(accessToken, assetsFolderId)
            .getOrElse { emptyList() }
        val remoteByName = remoteAssets.associateBy { it.name }

        val referencedPublicAssets = buildSet {
            for (note in activeNotes) {
                if (note.isVaulted) continue
                val attachments = NoteAttachmentCodec.decode(note.attachmentsJson)
                for (att in attachments) {
                    for (storageName in att.storageFilenames()) {
                        add(storageName)
                        val remoteItem = remoteByName[storageName]
                        val mime = if (storageName.contains(".plumedraw")) {
                            "application/json"
                        } else {
                            att.mimeType.ifBlank { "image/jpeg" }
                        }
                        if (remoteItem == null && manager.hasLocalStorageFile(storageName)) {
                            val bytes = manager.readStoredBytesForStorageName(storageName) ?: continue
                            driveClient.uploadOrUpdateBinaryFile(
                                accessToken = accessToken,
                                folderId = assetsFolderId,
                                existingFileId = null,
                                filename = storageName,
                                bytes = bytes,
                                mimeType = mime
                            )
                        } else if (remoteItem != null && !manager.hasLocalStorageFile(storageName)) {
                            driveClient.downloadBinaryFile(accessToken, remoteItem.id).onSuccess { bytes ->
                                manager.writeSyncedBytes(storageName, bytes)
                            }
                        }
                    }
                }
            }
        }

        for (remoteItem in remoteAssets) {
            if (!remoteItem.name.endsWith(".enc", ignoreCase = true) &&
                remoteItem.name !in referencedPublicAssets
            ) {
                driveClient.deleteFile(accessToken, remoteItem.id)
            }
        }

        if (settings.syncVaultEncryptedFiles) {
            for (file in manager.listAllStoredFiles()) {
                if (file.name.endsWith(".enc", ignoreCase = true) && file.name !in remoteByName) {
                    driveClient.uploadOrUpdateBinaryFile(
                        accessToken = accessToken,
                        folderId = assetsFolderId,
                        existingFileId = null,
                        filename = file.name,
                        bytes = file.readBytes(),
                        mimeType = "application/octet-stream"
                    )
                }
            }
            for (remoteItem in remoteAssets) {
                if (remoteItem.name.endsWith(".enc", ignoreCase = true) &&
                    !manager.hasLocalStorageFile(remoteItem.name)
                ) {
                    driveClient.downloadBinaryFile(accessToken, remoteItem.id).onSuccess { bytes ->
                        manager.writeSyncedBytes(remoteItem.name, bytes)
                    }
                }
            }
        }
    }

    private suspend fun saveConflictCopy(
        noteId: String,
        filename: String,
        rawText: String,
        indexEntry: PlumeIndexEntry?,
        lastModified: Long
    ) {
        val conflictId = UUID.nameUUIDFromBytes("webdav-conflict:$noteId:${contentHash(rawText)}".toByteArray()).toString()
        if (noteDao.getNoteById(conflictId) != null) return
        val parsed = NoteFileCodec.parseImportedNote(filename, rawText, indexEntry, lastModified)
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
