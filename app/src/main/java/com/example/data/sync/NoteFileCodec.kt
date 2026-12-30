package com.example.data.sync

import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.NoteAttachmentCodec
import com.example.data.model.NoteColor
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.model.PLUME_DOCUMENT_SCHEMA_VERSION
import com.example.data.model.SyncStatus
import com.example.ui.components.BlockDocumentCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class PlumeIndexEntry(
    val id: String,
    val filename: String,
    val title: String,
    val type: String,
    val color: String,
    val tagsCsv: String,
    val isPinned: Boolean,
    val isVaulted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val documentJson: String = "",
    val schemaVersion: Int = PLUME_DOCUMENT_SCHEMA_VERSION,
    val fontStyleOverride: String? = null,
    val fontSizeOverride: String? = null,
    val isReadOnly: Boolean = false,
    val formattedMarkdownHash: String? = null,
    val formattedMarkdownPlainText: String? = null,
    val attachmentsJson: String = "",
    val isArchived: Boolean = false
)

@Serializable
data class PlumeIndexFile(
    val version: Int = 4,
    val notes: List<PlumeIndexEntry> = emptyList()
)

@Serializable
data class EncryptedVaultNotePayload(
    val id: String,
    val encryptedTitle: String,
    val encryptedContent: String,
    val type: String,
    val color: String,
    val tagsCsv: String,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val encryptedDocumentJson: String = "",
    val schemaVersion: Int = PLUME_DOCUMENT_SCHEMA_VERSION,
    val fontStyleOverride: String? = null,
    val fontSizeOverride: String? = null,
    val isReadOnly: Boolean = false,
    val encryptedAttachmentsJson: String = "",
    val isArchived: Boolean = false
)

object NoteFileCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    const val INDEX_FILENAME = ".plume-index.json"

    fun serializePublicNoteContent(note: NoteEntity): String {
        val mdBody = if (note.documentJson.isNotBlank()) {
            BlockDocumentCodec.toMarkdown(BlockDocumentCodec.decode(note.documentJson))
        } else {
            note.content
        }
        return if (note.type == NoteType.MARKDOWN) {
            val trimmedTitle = note.title.trim()
            if (trimmedTitle.isNotEmpty() && !mdBody.trimStart().startsWith("# ")) {
                "# $trimmedTitle\n\n$mdBody"
            } else {
                mdBody
            }
        } else {
            val trimmedTitle = note.title.trim()
            val plain = if (note.documentJson.isNotBlank()) {
                BlockDocumentCodec.toPlainText(BlockDocumentCodec.decode(note.documentJson))
            } else {
                note.content
            }
            if (trimmedTitle.isNotEmpty() && !plain.startsWith(trimmedTitle)) {
                "$trimmedTitle\n\n$plain"
            } else {
                plain
            }
        }
    }

    fun parseImportedNote(
        filename: String,
        rawText: String,
        indexEntry: PlumeIndexEntry?,
        lastModified: Long
    ): NoteEntity {
        if (filename.endsWith(".plume.enc", ignoreCase = true)) {
            val payload = runCatching {
                json.decodeFromString<EncryptedVaultNotePayload>(rawText)
            }.getOrElse { error("Le fichier chiffré est illisible") }
            check(payload.id.isNotBlank() && payload.encryptedTitle.isNotBlank() &&
                payload.encryptedContent.isNotBlank()) { "Le fichier chiffré est incomplet" }
            return NoteEntity(
                id = payload.id,
                title = payload.encryptedTitle,
                content = payload.encryptedContent,
                type = runCatching { NoteType.valueOf(payload.type) }.getOrDefault(NoteType.MARKDOWN),
                color = runCatching { NoteColor.valueOf(payload.color) }.getOrDefault(NoteColor.PAPER),
                tagsCsv = payload.tagsCsv,
                isPinned = payload.isPinned,
                isArchived = payload.isArchived,
                isVaulted = true,
                isDeleted = false,
                createdAt = payload.createdAt,
                updatedAt = payload.updatedAt,
                remoteFilename = filename,
                syncStatus = SyncStatus.SYNCED,
                documentJson = payload.encryptedDocumentJson,
                schemaVersion = payload.schemaVersion,
                fontStyleOverride = payload.fontStyleOverride?.let {
                    runCatching { EditorFontStyle.valueOf(it) }.getOrNull()
                },
                fontSizeOverride = payload.fontSizeOverride?.let {
                    runCatching { EditorFontSize.valueOf(it) }.getOrNull()
                },
                isReadOnly = payload.isReadOnly,
                attachmentsJson = payload.encryptedAttachmentsJson
            )
        }

        val isMd = filename.endsWith(".md", ignoreCase = true) ||
            filename.endsWith(".markdown", ignoreCase = true)
        val inferredType = indexEntry?.let {
            runCatching { NoteType.valueOf(it.type) }.getOrNull()
        } ?: if (isMd) NoteType.MARKDOWN else NoteType.SIMPLE

        val (parsedTitle, parsedBody) = extractTitleAndContent(
            rawText = rawText,
            fallbackFilename = filename,
            isMarkdown = inferredType == NoteType.MARKDOWN
        )

        val attachmentsJson = indexEntry?.attachmentsJson.orEmpty()
        val attachments = NoteAttachmentCodec.decode(attachmentsJson)
        val indexedDocJson = indexEntry?.documentJson?.takeIf { it.isNotBlank() }
        val resolvedDocJson = indexedDocJson ?: BlockDocumentCodec.encode(
            BlockDocumentCodec.fromMarkdown(parsedBody, attachments = attachments)
        )
        val resolvedPlain = BlockDocumentCodec.toPlainText(BlockDocumentCodec.decode(resolvedDocJson))

        return NoteEntity(
            id = indexEntry?.id ?: UUID.randomUUID().toString(),
            title = indexEntry?.title?.takeIf { it.isNotBlank() } ?: parsedTitle,
            content = resolvedPlain,
            type = inferredType,
            color = indexEntry?.let { runCatching { NoteColor.valueOf(it.color) }.getOrNull() }
                ?: NoteColor.PAPER,
            tagsCsv = indexEntry?.tagsCsv ?: "",
            isPinned = indexEntry?.isPinned ?: false,
            isArchived = indexEntry?.isArchived ?: false,
            isVaulted = false,
            isDeleted = false,
            createdAt = indexEntry?.createdAt ?: lastModified,
            updatedAt = maxOf(indexEntry?.updatedAt ?: 0L, lastModified),
            remoteFilename = filename,
            syncStatus = SyncStatus.SYNCED,
            documentJson = resolvedDocJson,
            schemaVersion = indexEntry?.schemaVersion ?: PLUME_DOCUMENT_SCHEMA_VERSION,
            fontStyleOverride = indexEntry?.fontStyleOverride?.let {
                runCatching { EditorFontStyle.valueOf(it) }.getOrNull()
            },
            fontSizeOverride = indexEntry?.fontSizeOverride?.let {
                runCatching { EditorFontSize.valueOf(it) }.getOrNull()
            },
            isReadOnly = indexEntry?.isReadOnly ?: false,
            attachmentsJson = attachmentsJson
        )
    }

    fun vaultId(raw: String): String = json.decodeFromString<EncryptedVaultNotePayload>(raw).id

    fun serializeVaultNote(note: NoteEntity): String {
        val payload = EncryptedVaultNotePayload(
            id = note.id,
            encryptedTitle = note.title,
            encryptedContent = note.content,
            type = note.type.name,
            color = note.color.name,
            tagsCsv = note.tagsCsv,
            isPinned = note.isPinned,
            createdAt = note.createdAt,
            updatedAt = note.updatedAt,
            encryptedDocumentJson = note.documentJson,
            schemaVersion = note.schemaVersion,
            fontStyleOverride = note.fontStyleOverride?.name,
            fontSizeOverride = note.fontSizeOverride?.name,
            isReadOnly = note.isReadOnly,
            encryptedAttachmentsJson = note.attachmentsJson,
            isArchived = note.isArchived
        )
        return json.encodeToString(payload)
    }

    fun encodeIndex(notes: List<NoteEntity>): String {
        return encodeIndexEntries(notes.filter { !it.isDeleted }.map(::indexEntry))
    }

    fun encodeIndexEntries(entries: Collection<PlumeIndexEntry>): String =
        json.encodeToString(PlumeIndexFile(version = 4, notes = entries.sortedBy { it.filename }))

    /**
     * Per-note merge (id + updatedAt) so remote entries not present locally are preserved
     * and newer metadata wins instead of performing a global index overwrite.
     */
    fun mergeIndexEntries(
        existingRemote: Map<String, PlumeIndexEntry>,
        localNotes: List<NoteEntity>,
        deletedIds: Set<String> = emptySet()
    ): Map<String, PlumeIndexEntry> {
        val mergedById = linkedMapOf<String, PlumeIndexEntry>()
        val withoutId = mutableListOf<PlumeIndexEntry>()
        for (entry in existingRemote.values) {
            if (entry.id in deletedIds) continue
            if (entry.id.isBlank()) {
                withoutId += entry
            } else {
                val prev = mergedById[entry.id]
                if (prev == null || entry.updatedAt >= prev.updatedAt) {
                    mergedById[entry.id] = entry
                }
            }
        }
        for (note in localNotes) {
            if (note.isDeleted || note.id in deletedIds) {
                mergedById.remove(note.id)
                continue
            }
            val candidate = indexEntry(note)
            if (candidate.filename.isBlank()) continue
            val prev = mergedById[candidate.id]
            if (prev == null || candidate.updatedAt >= prev.updatedAt) {
                mergedById[candidate.id] = candidate
            }
        }
        val result = linkedMapOf<String, PlumeIndexEntry>()
        for (entry in withoutId) {
            if (entry.filename.isNotBlank()) result[entry.filename] = entry
        }
        for (entry in mergedById.values) {
            if (entry.filename.isNotBlank()) result[entry.filename] = entry
        }
        return result
    }

    fun indexEntry(note: NoteEntity): PlumeIndexEntry =
        PlumeIndexEntry(
            id = note.id,
            filename = note.remoteFilename,
            title = if (note.isVaulted) "" else note.title,
            type = note.type.name,
            color = note.color.name,
            tagsCsv = note.tagsCsv,
            isPinned = note.isPinned,
            isVaulted = note.isVaulted,
            createdAt = note.createdAt,
            updatedAt = note.updatedAt,
            documentJson = if (note.isVaulted) "" else note.documentJson,
            schemaVersion = note.schemaVersion,
            fontStyleOverride = note.fontStyleOverride?.name,
            fontSizeOverride = note.fontSizeOverride?.name,
            isReadOnly = note.isReadOnly,
            attachmentsJson = if (note.isVaulted) "" else note.attachmentsJson,
            isArchived = note.isArchived
        )

    fun decodeIndex(rawJson: String): Map<String, PlumeIndexEntry> {
        val file = runCatching { json.decodeFromString<PlumeIndexFile>(rawJson) }.getOrNull()
            ?: return emptyMap()
        return file.notes.associateBy { it.filename }
    }

    fun decodeIndexStrict(rawJson: String): Map<String, PlumeIndexEntry> {
        val entries = json.decodeFromString<PlumeIndexFile>(rawJson).notes.filter { it.filename.isNotBlank() }
        val byName = entries.associateBy { it.filename }
        check(byName.size == entries.size) { "Noms de fichiers ambigus dans l’index Plume" }
        return byName
    }

    private fun extractTitleAndContent(
        rawText: String,
        fallbackFilename: String,
        isMarkdown: Boolean
    ): Pair<String, String> {
        val lines = rawText.lines()
        if (lines.isEmpty()) return cleanTitleFromFilename(fallbackFilename) to ""
        val firstLine = lines.first().trim()
        return if (isMarkdown && firstLine.startsWith("# ")) {
            val title = firstLine.removePrefix("# ").trim()
            val rest = lines.drop(1).dropWhile { it.isBlank() }.joinToString("\n")
            title to rest
        } else {
            val title = cleanTitleFromFilename(fallbackFilename)
            title to rawText
        }
    }

    private fun cleanTitleFromFilename(filename: String): String {
        return filename
            .substringBeforeLast(".")
            .substringBefore("__")
            .replace("_", " ")
            .trim()
            .ifBlank { "Note" }
    }
}
