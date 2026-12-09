package com.example.data.sync

import com.example.data.local.NoteDao
import com.example.data.model.NoteEntity
import com.example.data.model.SafSyncRecord
import com.example.data.model.SyncSettings
import com.example.data.model.SyncStatus
import com.example.data.model.NoteType
import java.util.UUID

internal class SafFileSync(private val dao: NoteDao, private val files: SafDocumentStore) {
    suspend fun sync(settings: SyncSettings): String {
        val folder = settings.saf.folderUri
        val listing = files.listFiles(folder).getOrThrow()
        val indexFile = listing.singleOrNull { it.name == NoteFileCodec.INDEX_FILENAME }
        val indexText = indexFile?.let { files.readText(it.uri).getOrThrow() }
        val originalIndex = indexText?.let(NoteFileCodec::decodeIndexStrict).orEmpty()
        val index = originalIndex.toMutableMap()
        val notes = dao.getAllNotesIncludingDeleted().associateBy { it.id }
        val records = dao.getSafSyncRecords(folder).associateBy { it.noteId }
        val byDocument = records.values.groupBy { it.documentUri }
        val byName = notes.values.filter { it.remoteFilename.isNotBlank() }.groupBy { it.remoteFilename }
        val remote = mutableMapOf<String, SafFileEntry>()
        val unlinked = mutableSetOf<String>()

        for (file in listing.filter { isNoteFile(it.name) }) {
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
            val id = candidates.singleOrNull() ?: UUID.randomUUID().toString().also { unlinked.add(it) }
            check(remote.put(id, file) == null) { "Identité SAF ambiguë : plusieurs fichiers correspondent à la même note" }
        }

        var pushed = 0
        var pulled = 0
        var deleted = 0
        var conflicts = 0
        val unidentifiedRename = records.values.any { !it.deleted && it.noteId !in remote &&
            (settings.syncVaultEncryptedFiles || !it.filename.endsWith(".plume.enc", ignoreCase = true)) }
        val safOnly = !settings.googleDrive.enabled && !settings.webDav.enabled && !settings.calDav.enabled

        for (id in notes.keys + remote.keys + records.keys) {
            if (unidentifiedRename && id in unlinked) {
                conflicts++
                continue
            }
            val note = notes[id]
            val file = remote[id]
            val previous = records[id]
            val encrypted = file?.name?.endsWith(".plume.enc", ignoreCase = true) == true
            if ((note?.isVaulted == true || encrypted) && !settings.syncVaultEncryptedFiles) continue

            if (note?.isDeleted == true || (note == null && previous != null)) {
                if (file != null) {
                    val raw = files.readText(file.uri).getOrThrow()
                    if (previous == null || previous.deleted || contentHash(raw) != previous.remoteHash) {
                        conflicts++
                        continue
                    }
                    files.deleteFile(file.uri).getOrThrow()
                    index.remove(file.name)
                    deleted++
                }
                if (previous != null && !previous.deleted) {
                    if (index[previous.filename]?.id == id) index.remove(previous.filename)
                    dao.putSafSyncRecord(previous.copy(deleted = true, conflict = false))
                }
                continue
            }

            if (file == null && note != null) {
                if (previous != null && !previous.deleted) {
                    // A missing SAF entry may be a provider cache issue or an unrecognised rename.
                    conflicts++
                    continue
                }
                if (previous == null && note.syncStatus == SyncStatus.SYNCED && safOnly) continue
                val name = "$id.${if (note.isVaulted) "plume.enc" else note.type.extension}"
                val payload = payload(note)
                check(dao.getNoteById(id) == note) { "Une note a changé pendant la synchronisation SAF" }
                val uri = files.writeText(folder, name, payload, null).getOrThrow()
                val saved = if (safOnly) note.copy(remoteFilename = name, syncStatus = SyncStatus.SYNCED) else note
                dao.commitSafSync(note, saved, record(folder, saved, name, uri.toString(), payload))
                updateIndex(index, saved.copy(remoteFilename = name))
                pushed++
                continue
            }

            if (file == null) continue
            val raw = files.readText(file.uri).getOrThrow()
            val oldEntry = index[file.name] ?: previous?.let { index[it.filename] }
            if (note != null && note.isVaulted != encrypted) {
                conflicts++
                continue
            }
            val action = if (note == null) FileAction.PULL else reconcileFile(
                fingerprint(note), contentHash(raw), previous?.localHash?.takeIf(String::isNotEmpty), previous?.remoteHash?.takeIf(String::isNotEmpty),
                payload(note) == raw,
                legacySynced = previous == null && safOnly && note.syncStatus == SyncStatus.SYNCED
            )
            if (action == FileAction.CONFLICT) {
                val conflict = previous ?: SafSyncRecord(folder, id, file.name, file.uri.toString(), "", "", 0L)
                if (!conflict.conflict) dao.putSafSyncRecord(conflict.copy(conflict = true))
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
                        val title = (oldEntry?.title ?: note?.title).orEmpty().trim()
                        val prefix = if (base.type == NoteType.MARKDOWN) "# $title" else title
                        val body = when {
                            title.isEmpty() -> raw
                            raw.startsWith("$prefix\r\n\r\n") -> raw.removePrefix("$prefix\r\n\r\n")
                            else -> raw.removePrefix("$prefix\n\n")
                        }
                        base.copy(
                            content = body,
                            updatedAt = System.currentTimeMillis(),
                            formattingJson = if (body == base.content) base.formattingJson else ""
                        )
                    }
                }
                FileAction.PUSH -> {
                    val current = checkNotNull(note)
                    check(dao.getNoteById(id) == current) { "Une note a changé pendant la synchronisation SAF" }
                    remoteContent = payload(current)
                    if (remoteContent != raw) {
                        files.writeText(folder, file.name, remoteContent, file.uri, raw).getOrThrow()
                        pushed++
                    }
                    current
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
            if (saved != note || previous?.copy(syncedAt = current.syncedAt) != current) {
                dao.commitSafSync(note, saved, current)
            }
            if (previous != null && previous.filename != file.name && index[previous.filename]?.id == id) {
                index.remove(previous.filename)
            }
            updateIndex(index, saved.copy(remoteFilename = file.name))
        }

        val updatedIndex = NoteFileCodec.encodeIndexEntries(index.values)
        if (index != originalIndex) {
            files.writeText(folder, NoteFileCodec.INDEX_FILENAME, updatedIndex, indexFile?.uri, indexText).getOrThrow()
        }
        check(conflicts == 0) { "$conflicts conflit(s) SAF. Les versions ont été conservées." }
        return "$pushed↑ $pulled↓ $deleted×"
    }

    private fun updateIndex(index: MutableMap<String, PlumeIndexEntry>, note: NoteEntity) {
        if (note.isVaulted) {
            index.remove(note.remoteFilename)
        } else {
            index[note.remoteFilename] = NoteFileCodec.indexEntry(note)
        }
    }

    private fun record(folder: String, note: NoteEntity, name: String, uri: String, raw: String) =
        SafSyncRecord(folder, note.id, name, uri, fingerprint(note), contentHash(raw), System.currentTimeMillis())

    private fun fingerprint(note: NoteEntity): String {
        val metadata = NoteFileCodec.indexEntry(note.copy(remoteFilename = "", updatedAt = 0L))
        return contentHash(payload(note) + "\u0000" + NoteFileCodec.encodeIndexEntries(listOf(metadata)))
    }

    private fun payload(note: NoteEntity): String = if (note.isVaulted) {
        NoteFileCodec.serializeVaultNote(note)
    } else {
        NoteFileCodec.serializePublicNoteContent(note)
    }

    private fun isNoteFile(name: String): Boolean =
        listOf(".txt", ".md", ".markdown", ".plume.enc").any { name.endsWith(it, ignoreCase = true) }
}
