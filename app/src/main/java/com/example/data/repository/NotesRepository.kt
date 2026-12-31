package com.example.data.repository

import com.example.data.crypto.CryptoManager
import com.example.data.local.NoteDao
import com.example.data.local.PreferencesRepository
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.Note
import com.example.data.model.NoteAttachmentCodec
import com.example.data.model.NoteColor
import com.example.data.model.NoteEntity
import com.example.data.model.NoteRevision
import com.example.data.model.NoteRevisionEntity
import com.example.data.model.NoteType
import com.example.data.model.PLUME_DOCUMENT_SCHEMA_VERSION
import com.example.data.model.SyncStatus
import com.example.ui.components.BlockDocumentCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.Normalizer
import java.util.UUID
import javax.crypto.SecretKey

class NotesRepository(
    private val noteDao: NoteDao,
    private val prefsRepo: PreferencesRepository,
    private val imageAttachmentManager: ImageAttachmentManager? = null
) {
    private val _vaultKeyFlow = MutableStateFlow<SecretKey?>(null)
    private val _vaultUnlockedState = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlockedState.asStateFlow()

    fun getActiveVaultKey(): SecretKey? = _vaultKeyFlow.value
    val activeVaultKeyFlow: StateFlow<SecretKey?> = _vaultKeyFlow.asStateFlow()

    fun observePublicNotes(): Flow<List<Note>> {
        return noteDao.observePublicNotes().map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeVaultNotes(): Flow<List<Note>> {
        return combine(noteDao.observeVaultNotes(), _vaultKeyFlow) { entities, key ->
            if (key == null) {
                emptyList()
            } else {
                entities.mapNotNull { entity ->
                    runCatching {
                        entity.copy(
                            title = CryptoManager.decryptWithKey(entity.title, key),
                            content = CryptoManager.decryptWithKey(entity.content, key),
                            documentJson = decryptOptionalWithKey(entity.documentJson, key),
                            attachmentsJson = decryptOptionalWithKey(entity.attachmentsJson, key)
                        ).toDomain()
                    }.getOrNull()
                }
            }
        }
    }

    suspend fun getNoteById(id: String): Note? {
        val entity = noteDao.getNoteById(id) ?: return null
        if (!entity.isVaulted) return entity.toDomain()
        val key = _vaultKeyFlow.value ?: return null
        return runCatching {
            entity.copy(
                title = CryptoManager.decryptWithKey(entity.title, key),
                content = CryptoManager.decryptWithKey(entity.content, key),
                documentJson = decryptOptionalWithKey(entity.documentJson, key),
                attachmentsJson = decryptOptionalWithKey(entity.attachmentsJson, key)
            ).toDomain()
        }.getOrNull()
    }

    suspend fun createNote(
        type: NoteType = NoteType.MARKDOWN,
        color: NoteColor = NoteColor.PAPER,
        isVaulted: Boolean = false
    ): Note {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val emptyDocJson = BlockDocumentCodec.encode(BlockDocumentCodec.createEmpty())
        val note = Note(
            id = id,
            title = "",
            content = "",
            type = type,
            color = color,
            tags = emptyList(),
            isPinned = false,
            isVaulted = isVaulted,
            isDeleted = false,
            createdAt = now,
            updatedAt = now,
            remoteFilename = buildRemoteFilename("", id, type, isVaulted),
            remoteEtag = null,
            syncStatus = SyncStatus.PENDING,
            documentJson = emptyDocJson,
            schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION
        )
        saveNote(note)
        return note
    }

    suspend fun saveNote(note: Note) {
        val now = System.currentTimeMillis()
        val filename = buildRemoteFilename(note.title, note.id, note.type, note.isVaulted)
        val resolvedDocJson = if (note.documentJson.isNotBlank()) {
            note.documentJson
        } else {
            BlockDocumentCodec.encode(
                BlockDocumentCodec.fromMarkdown(note.content, attachments = note.attachments)
            )
        }
        val resolvedDoc = BlockDocumentCodec.decode(resolvedDocJson)
        val derivedContent = BlockDocumentCodec.toPlainText(resolvedDoc)

        val updated = note.copy(
            content = derivedContent,
            documentJson = resolvedDocJson,
            schemaVersion = resolvedDoc.schemaVersion.coerceAtLeast(PLUME_DOCUMENT_SCHEMA_VERSION),
            updatedAt = now,
            remoteFilename = filename,
            syncStatus = SyncStatus.PENDING
        )
        val entity = if (updated.isVaulted) {
            val key = _vaultKeyFlow.value
                ?: throw IllegalStateException("Vault is locked")
            val rawAttachmentsJson = NoteAttachmentCodec.encode(updated.attachments)
            NoteEntity(
                id = updated.id,
                title = CryptoManager.encryptWithKey(updated.title, key),
                content = CryptoManager.encryptWithKey(updated.content, key),
                type = updated.type,
                color = updated.color,
                tagsCsv = updated.tags.joinToString(","),
                isPinned = updated.isPinned,
                isArchived = updated.isArchived,
                isVaulted = true,
                isDeleted = updated.isDeleted,
                createdAt = updated.createdAt,
                updatedAt = updated.updatedAt,
                remoteFilename = updated.remoteFilename,
                remoteEtag = updated.remoteEtag,
                syncStatus = updated.syncStatus,
                documentJson = if (updated.documentJson.isNotBlank()) {
                    CryptoManager.encryptWithKey(updated.documentJson, key)
                } else {
                    ""
                },
                schemaVersion = updated.schemaVersion,
                fontStyleOverride = updated.fontStyleOverride,
                fontSizeOverride = updated.fontSizeOverride,
                isReadOnly = updated.isReadOnly,
                attachmentsJson = if (rawAttachmentsJson.isNotBlank()) {
                    CryptoManager.encryptWithKey(rawAttachmentsJson, key)
                } else {
                    ""
                },
                reminderAt = updated.reminderAt,
                reminderNotifiedAt = updated.reminderNotifiedAt
            )
        } else {
            updated.toEntity()
        }
        noteDao.upsertNote(entity)
        recordRevisionIfNeeded(entity, now)
    }

    private suspend fun recordRevisionIfNeeded(entity: NoteEntity, now: Long) {
        val latest = noteDao.getLatestRevisionForNote(entity.id)
        val shouldRecord = if (latest == null) {
            entity.content.isNotBlank() || entity.title.isNotBlank() || entity.documentJson.isNotBlank()
        } else {
            val timeElapsed = now - latest.createdAt
            val contentChanged = latest.content != entity.content ||
                latest.title != entity.title ||
                latest.documentJson != entity.documentJson
            val significantDelta = kotlin.math.abs(latest.content.length - entity.content.length) >= 40
            contentChanged && (timeElapsed >= 120_000L || significantDelta)
        }
        if (shouldRecord) {
            noteDao.insertRevision(
                NoteRevisionEntity(
                    noteId = entity.id,
                    title = entity.title,
                    content = entity.content,
                    documentJson = entity.documentJson,
                    schemaVersion = entity.schemaVersion,
                    createdAt = now
                )
            )
            noteDao.pruneOldRevisions(entity.id, keepCount = 12)
        }
    }

    fun observeRevisions(noteId: String, isVaulted: Boolean): Flow<List<NoteRevision>> {
        return combine(noteDao.observeRevisionsForNote(noteId), _vaultKeyFlow) { list, key ->
            list.mapNotNull { rev ->
                if (!isVaulted) {
                    NoteRevision(
                        id = rev.id,
                        noteId = rev.noteId,
                        title = rev.title,
                        content = rev.content,
                        documentJson = rev.documentJson,
                        schemaVersion = rev.schemaVersion,
                        createdAt = rev.createdAt
                    )
                } else if (key == null) {
                    null
                } else {
                    runCatching {
                        NoteRevision(
                            id = rev.id,
                            noteId = rev.noteId,
                            title = CryptoManager.decryptWithKey(rev.title, key),
                            content = CryptoManager.decryptWithKey(rev.content, key),
                            documentJson = decryptOptionalWithKey(rev.documentJson, key),
                            schemaVersion = rev.schemaVersion,
                            createdAt = rev.createdAt
                        )
                    }.getOrNull()
                }
            }
        }
    }

    suspend fun togglePin(noteId: String) {
        val note = getNoteById(noteId) ?: return
        saveNote(note.copy(isPinned = !note.isPinned))
    }

    suspend fun batchSetPin(noteIds: Set<String>, pinned: Boolean) {
        for (id in noteIds) {
            val note = getNoteById(id) ?: continue
            if (note.isPinned != pinned) saveNote(note.copy(isPinned = pinned))
        }
    }

    suspend fun batchSetColor(noteIds: Set<String>, color: NoteColor) {
        for (id in noteIds) {
            val note = getNoteById(id) ?: continue
            saveNote(note.copy(color = color))
        }
    }

    suspend fun batchSoftDelete(noteIds: Set<String>) {
        for (id in noteIds) {
            noteDao.softDeleteNote(id)
        }
    }

    suspend fun batchMoveToVault(noteIds: Set<String>) {
        if (!_vaultUnlockedState.value) return
        for (id in noteIds) {
            moveNoteVaultState(id, true)
        }
    }

    suspend fun moveNoteVaultState(noteId: String, moveToVault: Boolean): Boolean {
        val key = _vaultKeyFlow.value ?: return false
        val entity = noteDao.getNoteById(noteId) ?: return false
        if (entity.isVaulted == moveToVault) return true

        val plainNote = if (entity.isVaulted) {
            runCatching {
                entity.copy(
                    title = CryptoManager.decryptWithKey(entity.title, key),
                    content = CryptoManager.decryptWithKey(entity.content, key),
                    documentJson = decryptOptionalWithKey(entity.documentJson, key),
                    attachmentsJson = decryptOptionalWithKey(entity.attachmentsJson, key)
                ).toDomain()
            }.getOrNull() ?: return false
        } else {
            entity.toDomain()
        }

        val migratedAttachments = plainNote.attachments.map { att ->
            if (imageAttachmentManager == null) {
                att.copy(isEncrypted = moveToVault)
            } else if (moveToVault) {
                imageAttachmentManager.encryptAttachmentForVault(att, key)
            } else {
                imageAttachmentManager.decryptAttachmentFromVault(att, key)
            }
        }

        saveNote(plainNote.copy(isVaulted = moveToVault, attachments = migratedAttachments))
        return true
    }

    suspend fun softDeleteNote(id: String) {
        noteDao.softDeleteNote(id)
    }

    suspend fun restoreNote(note: Note) {
        saveNote(note.copy(isDeleted = false))
    }

    fun observeArchivedNotes(): Flow<List<Note>> {
        return noteDao.observeArchivedNotes().map { list -> list.map { it.toDomain() } }
    }

    suspend fun setNoteArchived(id: String, archived: Boolean) {
        noteDao.setNoteArchived(id, archived)
    }

    fun observeTrashNotes(): Flow<List<Note>> {
        return noteDao.observeTrashNotes().map { list -> list.map { it.toDomain() } }
    }

    suspend fun restoreFromTrash(id: String) {
        noteDao.restoreFromTrash(id)
    }

    suspend fun hardDeleteNote(id: String): Int {
        val existing = noteDao.getNoteById(id)
        val count = noteDao.hardDeleteNote(id, prefsRepo.syncSettings.first().saf.folderUri)
        if (count > 0 && existing != null && imageAttachmentManager != null) {
            val rawAttachmentsJson = if (existing.isVaulted) {
                val key = _vaultKeyFlow.value
                if (key != null && existing.attachmentsJson.isNotBlank()) {
                    decryptOptionalWithKey(existing.attachmentsJson, key)
                } else {
                    ""
                }
            } else {
                existing.attachmentsJson
            }
            NoteAttachmentCodec.decode(rawAttachmentsJson).forEach { att ->
                imageAttachmentManager.deleteAttachmentFile(att)
            }
        }
        return count
    }

    suspend fun emptyTrash(): Int {
        val trashNotes = noteDao.getAllNotesIncludingDeleted().filter { it.isDeleted && !it.isVaulted }
        val count = noteDao.emptyTrash(prefsRepo.syncSettings.first().saf.folderUri)
        if (count > 0 && imageAttachmentManager != null) {
            val remainingIds = noteDao.getAllNotesIncludingDeleted().map { it.id }.toSet()
            trashNotes.filter { it.id !in remainingIds }.forEach { deleted ->
                NoteAttachmentCodec.decode(deleted.attachmentsJson).forEach { att ->
                    imageAttachmentManager.deleteAttachmentFile(att)
                }
            }
        }
        return count
    }

    suspend fun hasVaultPassword(): Boolean {
        return !prefsRepo.getVaultVerificationToken().isNullOrBlank()
    }

    suspend fun setupVaultPassword(password: String, enableBiometric: Boolean): Boolean {
        if (password.length < 6) return false
        val (token, key) = CryptoManager.createMasterVerificationToken(password)
        prefsRepo.setVaultVerificationToken(token)
        prefsRepo.setVaultBiometric(enableBiometric, if (enableBiometric) password else null)
        _vaultKeyFlow.value = key
        _vaultUnlockedState.value = true
        return true
    }

    suspend fun changeMasterPassword(currentPassword: String, newPassword: String): Boolean {
        if (newPassword.length < 6) return false
        val token = prefsRepo.getVaultVerificationToken() ?: return false
        val oldKey = CryptoManager.verifyMasterPassword(currentPassword, token) ?: return false
        val (newToken, newKey) = CryptoManager.createMasterVerificationToken(newPassword)

        // Re-encrypt all existing vaulted notes with the new key
        val vaultedEntities = noteDao.getAllNotesIncludingDeleted().filter { it.isVaulted }
        val reEncrypted = try {
            vaultedEntities.map { entity ->
                val title = CryptoManager.decryptWithKey(entity.title, oldKey)
                val content = CryptoManager.decryptWithKey(entity.content, oldKey)
                val docJson = if (entity.documentJson.isBlank()) "" else {
                    CryptoManager.decryptWithKey(entity.documentJson, oldKey)
                }
                val attachmentsRaw = if (entity.attachmentsJson.isBlank()) "" else {
                    CryptoManager.decryptWithKey(entity.attachmentsJson, oldKey)
                }
                if (attachmentsRaw.isNotBlank() && imageAttachmentManager != null) {
                    NoteAttachmentCodec.decode(attachmentsRaw).forEach { att ->
                        imageAttachmentManager.reEncryptAttachment(att, oldKey, newKey)
                    }
                }
                entity.copy(
                    title = CryptoManager.encryptWithKey(title, newKey),
                    content = CryptoManager.encryptWithKey(content, newKey),
                    documentJson = if (docJson.isBlank()) "" else {
                        CryptoManager.encryptWithKey(docJson, newKey)
                    },
                    attachmentsJson = if (attachmentsRaw.isBlank()) "" else {
                        CryptoManager.encryptWithKey(attachmentsRaw, newKey)
                    },
                    updatedAt = System.currentTimeMillis(),
                    syncStatus = SyncStatus.PENDING
                )
            }
        } catch (_: java.security.GeneralSecurityException) {
            return false
        } catch (_: IllegalArgumentException) {
            return false
        }
        noteDao.upsertNotes(reEncrypted)
        prefsRepo.setVaultVerificationToken(newToken)
        if (prefsRepo.getBiometricWrappedPassword() != null) {
            prefsRepo.setVaultBiometric(true, newPassword)
        }
        _vaultKeyFlow.value = newKey
        _vaultUnlockedState.value = true
        return true
    }

    private fun decryptOptionalWithKey(raw: String, key: SecretKey): String {
        if (raw.isBlank()) return ""
        return runCatching { CryptoManager.decryptWithKey(raw, key) }.getOrElse { "" }
    }

    suspend fun unlockVault(password: String): Boolean {
        val token = prefsRepo.getVaultVerificationToken() ?: return false
        val key = CryptoManager.verifyMasterPassword(password, token) ?: return false
        _vaultKeyFlow.value = key
        _vaultUnlockedState.value = true
        return true
    }

    suspend fun unlockVaultWithBiometric(): Boolean {
        val savedPass = prefsRepo.getBiometricWrappedPassword() ?: return false
        return unlockVault(savedPass)
    }

    fun lockVault() {
        _vaultKeyFlow.value = null
        _vaultUnlockedState.value = false
    }

    suspend fun getWidgetNotes(limit: Int = 6): List<Note> {
        return noteDao.getWidgetNotes(limit).map { it.toDomain() }
    }

    companion object {
        fun buildRemoteFilename(
            title: String,
            id: String,
            type: NoteType,
            isVaulted: Boolean
        ): String {
            val shortId = id.take(8)
            val normalized = Normalizer.normalize(title.trim(), Normalizer.Form.NFD)
                .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
                .replace("[^a-zA-Z0-9\\-_ ]".toRegex(), "")
                .trim()
                .replace("\\s+".toRegex(), "_")
                .take(40)
                .ifBlank { "note" }
            val ext = if (isVaulted) "plume.enc" else type.extension
            return "${normalized}__${shortId}.$ext"
        }
    }
}

fun NoteEntity.toDomain(): Note = Note(
    id = id,
    title = title,
    content = content,
    type = type,
    color = color,
    tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    isPinned = isPinned,
    isVaulted = isVaulted,
    isDeleted = isDeleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
    remoteFilename = remoteFilename,
    remoteEtag = remoteEtag,
    syncStatus = syncStatus,
    documentJson = documentJson,
    schemaVersion = schemaVersion,
    fontStyleOverride = fontStyleOverride,
    fontSizeOverride = fontSizeOverride,
    isReadOnly = isReadOnly,
    attachments = NoteAttachmentCodec.decode(attachmentsJson),
    isArchived = isArchived,
    reminderAt = reminderAt,
    reminderNotifiedAt = reminderNotifiedAt
)

fun Note.toEntity(): NoteEntity = NoteEntity(
    id = id,
    title = title,
    content = content,
    type = type,
    color = color,
    tagsCsv = tags.joinToString(","),
    isPinned = isPinned,
    isArchived = isArchived,
    isVaulted = isVaulted,
    isDeleted = isDeleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
    remoteFilename = remoteFilename,
    remoteEtag = remoteEtag,
    syncStatus = syncStatus,
    documentJson = documentJson,
    schemaVersion = schemaVersion,
    fontStyleOverride = fontStyleOverride,
    fontSizeOverride = fontSizeOverride,
    isReadOnly = isReadOnly,
    attachmentsJson = NoteAttachmentCodec.encode(attachments),
    reminderAt = reminderAt,
    reminderNotifiedAt = reminderNotifiedAt
)
