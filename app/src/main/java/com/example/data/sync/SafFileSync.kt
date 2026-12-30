package com.example.data.sync

import com.example.data.local.NoteDao
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.AppLanguage
import com.example.data.model.NoteAttachmentCodec
import com.example.data.model.NoteEntity
import com.example.data.model.SafSyncRecord
import com.example.data.model.SyncSettings
import com.example.data.model.SyncStatus
import com.example.data.model.NoteType
import java.util.UUID

internal class SafFileSync(
    private val dao: NoteDao,
    private val files: SafDocumentStore,
    private val imageAttachmentManager: ImageAttachmentManager? = null
) {
    suspend fun conflicts(settings: SyncSettings): List<SafConflictLabel> {
        if (!settings.saf.enabled) return emptyList()
        return dao.getSafSyncRecords(settings.saf.folderUri)
            .filter { it.conflict && !it.deleted }
            .mapNotNull { record ->
                val note = dao.getNoteById(record.noteId)
                note?.takeUnless { it.isVaulted }?.let {
                    SafConflictLabel(note.id, note.title.ifBlank { record.filename })
                }
            }
    }

    suspend fun preview(settings: SyncSettings, id: String): SafConflictPreview {
        check(settings.saf.enabled) { "Le dossier SAF est désactivé." }
        val record = dao.getSafSyncRecords(settings.saf.folderUri).singleOrNull {
            it.noteId == id && it.conflict && !it.deleted
        } ?: error("Ce conflit a déjà été résolu ou le dossier a changé.")
        val note = dao.getNoteById(id)?.takeUnless { it.isVaulted }
            ?: error("Cette note ne peut pas être ouverte dans les paramètres.")
        val listing = files.listFiles(settings.saf.folderUri).getOrThrow()
        if (record.remoteMissing) {
            check(listing.none { it.uri.toString() == record.documentUri || it.name == record.filename }) {
                "Le fichier SAF est de nouveau accessible. Relancez une synchronisation."
            }
            return SafConflictPreview(record, note, "", "")
        }
        val file = listing.singleOrNull { it.uri.toString() == record.documentUri && it.name == record.filename }
            ?: error("Le fichier distant a été déplacé. Relancez une synchronisation.")
        check(!file.name.endsWith(".plume.enc", ignoreCase = true)) { "Ce fichier est chiffré." }
        val raw = files.readText(file.uri).getOrThrow()
        val index = listing.singleOrNull { it.name == NoteFileCodec.INDEX_FILENAME }?.let {
            NoteFileCodec.decodeIndexStrict(files.readText(it.uri).getOrThrow())
        }.orEmpty()
        return SafConflictPreview(
            record, note, contentHash(raw), publicBody(note, raw, (index[file.name] ?: index.values.singleOrNull { it.id == id })?.title, file.name)
        )
    }

    suspend fun sync(
        settings: SyncSettings,
        resolution: SafConflictResolution? = null,
        language: AppLanguage = AppLanguage.FR
    ): String {
        val folder = settings.saf.folderUri
        val review = resolution?.preview
        check(review == null || (settings.saf.enabled && review.record.folderUri == folder)) {
            "Le dossier SAF a changé depuis la comparaison."
        }
        val listing = files.listFiles(folder).getOrThrow()
        val indexFile = listing.singleOrNull { it.name == NoteFileCodec.INDEX_FILENAME }
        val indexText = indexFile?.let { files.readText(it.uri).getOrThrow() }
        val originalIndex = indexText?.let(NoteFileCodec::decodeIndexStrict).orEmpty()
        val index = originalIndex.toMutableMap()
        val notes = dao.getAllNotesIncludingDeleted().associateBy { it.id }
        val records = dao.getSafSyncRecords(folder).associateBy { it.noteId }
        val byDocument = records.values.groupBy { it.documentUri }
        val activeRecordsByName = records.values.filterNot { it.deleted }.groupBy { it.filename }
        val listedUris = listing.mapTo(mutableSetOf()) { it.uri.toString() }
        val byName = notes.values.filter { it.remoteFilename.isNotBlank() }.groupBy { it.remoteFilename }
        val remote = mutableMapOf<String, SafFileEntry>()
        val unlinked = mutableSetOf<String>()

        for (file in listing.filter { isNoteFile(it.name) }) {
            val migration = records[file.name.removeSuffix(".md")]
            if (migration != null && migration.migrationHash.isNotEmpty() &&
                file.name == "${migration.noteId}.md" &&
                listing.any { it.uri.toString() == migration.documentUri }
            ) continue
            val embeddedId = file.name.substringBefore('.').let {
                runCatching { UUID.fromString(it) }.getOrNull()?.toString()?.takeIf { id -> id == it }
            }
            val vaultId = if (file.name.endsWith(".plume.enc", ignoreCase = true)) {
                if (!settings.syncVaultEncryptedFiles) continue
                NoteFileCodec.vaultId(files.readText(file.uri).getOrThrow())
            } else null
            val candidates = buildSet {
                vaultId?.let { add(it) }
                embeddedId?.let { add(it) }
                index[file.name]?.id?.let { add(it) }
                byDocument[file.uri.toString()].orEmpty().forEach { add(it.noteId) }
                byName[file.name].orEmpty().forEach { add(it.id) }
            }
            check(candidates.size <= 1) { "Identité SAF ambiguë : plusieurs notes correspondent au même fichier" }
            val knownName = if (candidates.isEmpty()) activeRecordsByName[file.name].orEmpty()
                .filter { it.documentUri !in listedUris } else emptyList()
            check(knownName.size <= 1) { "Identité SAF ambiguë : plusieurs notes correspondent au même nom" }
            val id = candidates.singleOrNull() ?: knownName.singleOrNull()?.noteId
                ?: UUID.randomUUID().toString().also { unlinked.add(it) }
            check(remote.put(id, file) == null) { "Identité SAF ambiguë : plusieurs fichiers correspondent à la même note" }
        }

        var pushed = 0
        var pulled = 0
        var deleted = 0
        var conflicts = 0
        var resolved = false
        val unidentifiedRename = records.values.any { !it.deleted && it.noteId !in remote &&
            (settings.syncVaultEncryptedFiles || !it.filename.endsWith(".plume.enc", ignoreCase = true)) }
        val safOnly = !settings.googleDrive.enabled && !settings.webDav.enabled && !settings.calDav.enabled

        for (id in notes.keys + remote.keys + records.keys) {
            if (review != null && id != review.record.noteId) continue
            if (unidentifiedRename && id in unlinked) {
                conflicts++
                continue
            }
            val note = notes[id]
            val file = remote[id]
            val previous = records[id]
            val encrypted = file?.name?.endsWith(".plume.enc", ignoreCase = true) == true
            if (review != null) {
                val sameFile = if (review.remoteMissing) file == null else
                    file != null && file.uri.toString() == review.record.documentUri && file.name == review.record.filename
                check(note == review.local && previous == review.record && sameFile) { "Les versions ont changé. Ouvrez à nouveau le conflit." }
            }
            if ((note?.isVaulted == true || encrypted) && !settings.syncVaultEncryptedFiles) continue

            if (review?.remoteMissing == true) {
                check(resolution?.choice == SafConflictChoice.REMOTE)
                val missing = checkNotNull(previous)
                val current = checkNotNull(note)
                dao.commitSafSync(
                    current, current.copy(isDeleted = true, updatedAt = System.currentTimeMillis()),
                    missing.copy(deleted = true, conflict = false, remoteMissing = false)
                )
                index.entries.removeAll { it.value.id == id }
                resolved = true
                continue
            }

            val restoreRemote = review?.localTrashed == true && resolution?.choice == SafConflictChoice.REMOTE
            if ((note?.isDeleted == true && !restoreRemote) || (note == null && previous != null)) {
                if (file != null) {
                    val raw = files.readText(file.uri).getOrThrow()
                    val hash = contentHash(raw)
                    val reviewedDelete = review?.localTrashed == true &&
                        resolution?.choice == SafConflictChoice.LOCAL && review.remoteHash == hash
                    check(review == null || reviewedDelete) { "Le fichier SAF a changé. Rouvre le conflit." }
                    if (previous == null || (previous.deleted && !reviewedDelete) ||
                        (!reviewedDelete && hash != previous.remoteHash)
                    ) {
                        val record = previous ?: SafSyncRecord(folder, id, file.name, file.uri.toString(), "", "", 0L)
                        dao.putSafSyncRecord(record.copy(
                            conflict = true, remoteMissing = false, filename = file.name, documentUri = file.uri.toString()
                        ))
                        conflicts++
                        continue
                    }
                    check(dao.getNoteById(id) == note) { "La note a été restaurée pendant la synchronisation" }
                    dao.putSafSyncRecord(previous.copy(deletionStarted = true))
                    files.deleteFile(file.uri, raw).getOrThrow()
                    index.remove(file.name)
                    deleted++
                }
                if (previous != null && !previous.deleted) {
                    if (file == null && !previous.deletionStarted) {
                        val missing = previous.copy(conflict = true, remoteMissing = true)
                        if (missing != previous) dao.putSafSyncRecord(missing)
                        conflicts++
                        continue
                    }
                    if (index[previous.filename]?.id == id) index.remove(previous.filename)
                    dao.putSafSyncRecord(previous.copy(deleted = true, conflict = false, deletionStarted = false, remoteMissing = false))
                }
                resolved = review != null
                continue
            }

            if (file == null && note != null) {
                if (previous != null && !previous.deleted && !previous.deletionStarted) {
                    val missing = previous.copy(conflict = true, remoteMissing = true)
                    if (missing != previous) dao.putSafSyncRecord(missing)
                    conflicts++
                    continue
                }
                // Legacy WebDAV conflict snapshots stay local unless the user edits them.
                if (previous == null && note.syncStatus == SyncStatus.CONFLICT) continue
                if (previous == null && note.syncStatus == SyncStatus.SYNCED && safOnly) continue
                val extension = when {
                    note.isVaulted -> "plume.enc"
                    SafMarkdown.isFormattedSimple(note) -> "md"
                    else -> note.type.extension
                }
                val name = "$id.$extension"
                val payload = payload(note, name)
                check(dao.getNoteById(id) == note) { "Une note a changé pendant la synchronisation SAF" }
                val uri = files.writeText(folder, name, payload, null).getOrThrow()
                val saved = if (safOnly) note.copy(remoteFilename = name, syncStatus = SyncStatus.SYNCED) else note
                dao.commitSafSync(note, saved, record(folder, saved, name, uri.toString(), payload))
                updateIndex(index, saved.copy(remoteFilename = name), payload)
                pushed++
                continue
            }

            if (file == null) continue
            val raw = files.readText(file.uri).getOrThrow()
            if (review == null && note != null && !encrypted && !note.isVaulted &&
                (previous?.migrationHash?.isNotEmpty() == true || (
                    file.name.endsWith(".txt", ignoreCase = true) && SafMarkdown.isFormattedSimple(note) &&
                        ((previous != null && !previous.conflict && previous.remoteHash == contentHash(raw)) ||
                            (previous == null && NoteFileCodec.serializePublicNoteContent(note) == raw))
                ))
            ) {
                val name = "$id.md"
                val markdown = SafMarkdown.render(note)
                val hash = contentHash(markdown)
                val original = previous ?: record(folder, note, file.name, file.uri.toString(), raw)
                check(original.migrationHash.isEmpty() || original.migrationHash == hash) {
                    "La note a changé pendant sa migration Markdown. Les fichiers SAF ont été conservés."
                }
                val target = listing.singleOrNull { it.name == name }
                check(target == null || files.readText(target.uri).getOrThrow() == markdown) {
                    "La destination Markdown existe avec un autre contenu."
                }
                val oldFile = file.takeUnless { it.name == name }
                check(oldFile == null || (original.documentUri == oldFile.uri.toString() &&
                    original.remoteHash == contentHash(raw))) {
                    "Le TXT a changé pendant la migration Markdown."
                }
                check(dao.getNoteById(id) == note) { "La note a changé pendant la migration Markdown." }
                val pending = original.copy(migrationHash = hash)
                if (pending != previous) dao.putSafSyncRecord(pending)
                val uri = target?.uri ?: files.writeText(folder, name, markdown, null).getOrThrow()
                if (oldFile != null) {
                    check(files.listFiles(folder).getOrThrow().any { it.uri == uri && it.name == name } &&
                        files.readText(uri).getOrThrow() == markdown
                    ) { "Le fichier Markdown n’a pas pu être confirmé dans le dossier." }
                    files.deleteFile(oldFile.uri, raw).getOrThrow()
                }
                val saved = if (safOnly) note.copy(remoteFilename = name, syncStatus = SyncStatus.SYNCED) else note
                dao.commitSafSync(note, saved, record(folder, saved, name, uri.toString(), markdown))
                index.entries.removeAll { it.value.id == id }
                updateIndex(index, saved.copy(remoteFilename = name), markdown)
                pushed++
                continue
            }
            val oldEntry = index[file.name] ?: index.values.singleOrNull { it.id == id }
            val remoteHash = contentHash(raw)
            check(review == null || (
                review.remoteHash == remoteHash &&
                    review.remoteContent == publicBody(review.local, raw, oldEntry?.title, file.name)
            )) { "Le fichier distant a changé. Ouvrez à nouveau le conflit." }
            if (note != null && note.isVaulted != encrypted) {
                conflicts++
                continue
            }
            val action = when (resolution?.choice) {
                SafConflictChoice.LOCAL, SafConflictChoice.MERGE -> FileAction.PUSH
                SafConflictChoice.REMOTE, SafConflictChoice.BOTH -> FileAction.PULL
                null -> if (note == null) FileAction.PULL else reconcileFile(
                    fingerprint(note), remoteHash,
                    previous?.localHash?.takeIf(String::isNotEmpty),
                    previous?.remoteHash?.takeIf(String::isNotEmpty),
                    payload(note, file.name) == raw,
                    legacySynced = previous == null && safOnly && note.syncStatus == SyncStatus.SYNCED
                )
            }
            if (action == FileAction.CONFLICT) {
                val conflict = previous ?: SafSyncRecord(folder, id, file.name, file.uri.toString(), "", "", 0L)
                val updated = conflict.copy(conflict = true, remoteMissing = false, filename = file.name, documentUri = file.uri.toString())
                if (updated != previous) dao.putSafSyncRecord(updated)
                conflicts++
                continue
            }

            var remoteContent = raw
            val saved = when (action) {
                FileAction.PULL -> {
                    val incoming = NoteFileCodec.parseImportedNote(file.name, raw, oldEntry, System.currentTimeMillis())
                    check(!encrypted || (incoming.isVaulted && incoming.id == id)) {
                        "Fichier de coffre SAF invalide ou identité incohérente"
                    }
                    pulled++
                    if (encrypted) {
                        incoming.copy(id = id)
                    } else {
                        val base = note ?: incoming.copy(id = id)
                        val body = publicBody(base, raw, oldEntry?.title ?: note?.title ?: "", file.name)
                        val (content, docJson) = if (oldEntry?.formattedMarkdownHash == remoteHash && oldEntry.documentJson.isNotBlank()) {
                            (oldEntry.formattedMarkdownPlainText
                                ?: com.example.ui.components.BlockDocumentCodec.toPlainText(
                                    com.example.ui.components.BlockDocumentCodec.decode(oldEntry.documentJson)
                                )) to oldEntry.documentJson
                        } else {
                            SafMarkdown.parse(body, oldEntry?.attachmentsJson ?: base.attachmentsJson)
                        }
                        base.copy(
                            content = content,
                            updatedAt = System.currentTimeMillis(),
                            documentJson = docJson,
                            schemaVersion = oldEntry?.schemaVersion ?: com.example.data.model.PLUME_DOCUMENT_SCHEMA_VERSION,
                            attachmentsJson = oldEntry?.attachmentsJson ?: base.attachmentsJson,
                            isDeleted = false
                        )
                    }
                }
                FileAction.PUSH -> {
                    val current = checkNotNull(note)
                    check(dao.getNoteById(id) == current) { "Une note a changé pendant la synchronisation SAF" }
                    val chosen = if (resolution?.choice == SafConflictChoice.MERGE) {
                        val mergedDocJson = if (resolution.mergedContent == current.content && current.documentJson.isNotBlank()) {
                            current.documentJson
                        } else {
                            com.example.ui.components.BlockDocumentCodec.encode(
                                com.example.ui.components.BlockDocumentCodec.fromMarkdown(
                                    resolution.mergedContent,
                                    attachments = NoteAttachmentCodec.decode(current.attachmentsJson)
                                )
                            )
                        }
                        current.copy(
                            content = resolution.mergedContent,
                            documentJson = mergedDocJson,
                            updatedAt = System.currentTimeMillis()
                        )
                    } else current
                    remoteContent = payload(chosen, file.name)
                    if (remoteContent != raw) {
                        files.writeText(folder, file.name, remoteContent, file.uri, raw).getOrThrow()
                        pushed++
                    }
                    chosen
                }
                FileAction.RECORD -> checkNotNull(note)
                FileAction.CONFLICT -> error("Conflit SAF non résolu")
            }.let {
                it.copy(
                    remoteFilename = if (safOnly || note == null) file.name else note.remoteFilename,
                    syncStatus = if (safOnly) SyncStatus.SYNCED else (note?.syncStatus ?: SyncStatus.PENDING)
                )
            }
            val current = record(folder, saved, file.name, file.uri.toString(), remoteContent)
            val copy = if (resolution?.choice == SafConflictChoice.BOTH) {
                checkNotNull(note).copy(
                    id = UUID.randomUUID().toString(),
                    title = "${note.title} (copie locale)",
                    remoteFilename = "",
                    remoteEtag = null,
                    syncStatus = SyncStatus.PENDING,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            } else null
            if (saved != note || previous?.copy(syncedAt = current.syncedAt) != current) {
                dao.commitSafSync(note, saved, current, copy)
            }
            index.entries.removeAll { (name, entry) -> entry.id == id && name != file.name }
            resolved = review != null
            updateIndex(index, saved.copy(remoteFilename = file.name), remoteContent)
        }

        check(review == null || resolved) { "Ce conflit n’est plus disponible." }
        val updatedIndex = NoteFileCodec.encodeIndexEntries(index.values)
        if (index != originalIndex) {
            files.writeText(folder, NoteFileCodec.INDEX_FILENAME, updatedIndex, indexFile?.uri, indexText).getOrThrow()
        }
        check(conflicts == 0) { "$conflicts conflit(s) SAF. Les versions ont été conservées." }
        if (resolved) return "Conflit SAF résolu."
        syncSafAssets(folder, settings)
        val french = language == AppLanguage.FR
        return buildList {
            if (pushed > 0) add(if (!french) "$pushed sent" else if (pushed == 1) "1 note envoyée" else "$pushed notes envoyées")
            if (pulled > 0) add(if (!french) "$pulled received" else if (pulled == 1) "1 note reçue" else "$pulled notes reçues")
            if (deleted > 0) add(if (!french) "$deleted deleted" else if (deleted == 1) "1 fichier supprimé" else "$deleted fichiers supprimés")
        }.joinToString(" · ").ifEmpty { if (french) "Aucun changement" else "No changes" }
    }

    private suspend fun syncSafAssets(folder: String, settings: SyncSettings) {
        val manager = imageAttachmentManager ?: return
        val remoteAssets = files.listSubfolderFiles(folder, ImageAttachmentManager.ASSETS_SUBFOLDER)
            .getOrElse { emptyList() }
        val remoteByName = remoteAssets.associateBy { it.name }
        val activeNotes = dao.getAllNotesIncludingDeleted().filter { !it.isDeleted }

        val referencedPublicAssets = buildSet {
            for (note in activeNotes) {
                if (note.isVaulted) continue
                val attachments = NoteAttachmentCodec.decode(note.attachmentsJson)
                for (att in attachments) {
                    for (storageName in att.storageFilenames()) {
                        add(storageName)
                        val remoteEntry = remoteByName[storageName]
                        val mime = if (storageName.contains(".plumedraw")) {
                            "application/json"
                        } else {
                            att.mimeType.ifBlank { "image/jpeg" }
                        }
                        if (remoteEntry == null && manager.hasLocalStorageFile(storageName)) {
                            val bytes = manager.readStoredBytesForStorageName(storageName) ?: continue
                            files.writeBinary(
                                folder,
                                ImageAttachmentManager.ASSETS_SUBFOLDER,
                                storageName,
                                bytes,
                                mime
                            )
                        } else if (remoteEntry != null && !manager.hasLocalStorageFile(storageName)) {
                            files.readBinary(remoteEntry.uri).onSuccess { bytes ->
                                manager.writeSyncedBytes(storageName, bytes)
                            }
                        }
                    }
                }
            }
        }

        for (remoteEntry in remoteAssets) {
            if (!remoteEntry.name.endsWith(".enc", ignoreCase = true) &&
                remoteEntry.name !in referencedPublicAssets
            ) {
                files.deleteSubfolderFile(remoteEntry.uri)
            }
        }

        if (settings.syncVaultEncryptedFiles) {
            for (file in manager.listAllStoredFiles()) {
                if (file.name.endsWith(".enc", ignoreCase = true) && file.name !in remoteByName) {
                    files.writeBinary(
                        folder,
                        ImageAttachmentManager.ASSETS_SUBFOLDER,
                        file.name,
                        file.readBytes(),
                        "application/octet-stream"
                    )
                }
            }
        }
        if (settings.syncVaultEncryptedFiles) {
            for (remoteEntry in remoteAssets) {
                if (remoteEntry.name.endsWith(".enc", ignoreCase = true) &&
                    !manager.hasLocalStorageFile(remoteEntry.name)
                ) {
                    files.readBinary(remoteEntry.uri).onSuccess { bytes ->
                        manager.writeSyncedBytes(remoteEntry.name, bytes)
                    }
                }
            }
        }
    }

    private fun publicBody(note: NoteEntity, raw: String, indexedTitle: String?, filename: String): String {
        val title = (indexedTitle ?: note.title).trim()
        if (title.isEmpty()) return raw
        val prefix = if (note.type == NoteType.MARKDOWN || isVisualMarkdown(note, filename)) "# $title" else title
        return if (raw.startsWith("$prefix\r\n\r\n")) raw.removePrefix("$prefix\r\n\r\n")
        else raw.removePrefix("$prefix\n\n")
    }

    private fun updateIndex(index: MutableMap<String, PlumeIndexEntry>, note: NoteEntity, raw: String) {
        if (note.isVaulted) {
            index.remove(note.remoteFilename)
        } else {
            val entry = NoteFileCodec.indexEntry(note)
            index[note.remoteFilename] = if (isVisualMarkdown(note, note.remoteFilename)) {
                entry.copy(formattedMarkdownHash = contentHash(raw), formattedMarkdownPlainText = note.content)
            } else entry
        }
    }

    private fun record(folder: String, note: NoteEntity, name: String, uri: String, raw: String) =
        SafSyncRecord(folder, note.id, name, uri, fingerprint(note), contentHash(raw), System.currentTimeMillis())

    private fun fingerprint(note: NoteEntity): String {
        val metadata = NoteFileCodec.indexEntry(note.copy(remoteFilename = "", updatedAt = 0L))
        return contentHash(payload(note) + "\u0000" + NoteFileCodec.encodeIndexEntries(listOf(metadata)))
    }

    private fun isVisualMarkdown(note: NoteEntity, name: String): Boolean =
        !note.isVaulted && note.documentJson.isNotBlank() && name.endsWith(".md", ignoreCase = true)

    private fun payload(note: NoteEntity, name: String = ""): String = when {
        note.isVaulted -> NoteFileCodec.serializeVaultNote(note)
        isVisualMarkdown(note, name) -> SafMarkdown.render(note)
        else -> NoteFileCodec.serializePublicNoteContent(note)
    }

    private fun isNoteFile(name: String): Boolean =
        listOf(".txt", ".md", ".markdown", ".plume.enc").any { name.endsWith(it, ignoreCase = true) }
}
