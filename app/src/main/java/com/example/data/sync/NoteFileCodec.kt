package com.example.data.sync

import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.NoteColor
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.model.SyncStatus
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
    val formattingJson: String = "",
    val fontStyleOverride: String? = null,
    val fontSizeOverride: String? = null,
    val isReadOnly: Boolean = false,
    val formattedMarkdownHash: String? = null,
    val formattedMarkdownPlainText: String? = null,
    val attachmentsJson: String = ""
)

@Serializable
data class PlumeIndexFile(
    val version: Int = 2,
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
    val encryptedFormattingJson: String = "",
    val fontStyleOverride: String? = null,
    val fontSizeOverride: String? = null,
    val isReadOnly: Boolean = false,
    val encryptedAttachmentsJson: String = ""
)

object NoteFileCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    const val INDEX_FILENAME = ".plume-index.json"

    fun serializePublicNoteContent(note: NoteEntity): String {
        return if (note.type == NoteType.MARKDOWN) {
            val trimmedTitle = note.title.trim()
            val body = note.content
            if (trimmedTitle.isNotEmpty() && !body.trimStart().startsWith("# ")) {
                "# $trimmedTitle\n\n$body"
            } else {
                body
            }
        } else {
            val trimmedTitle = note.title.trim()
            if (trimmedTitle.isNotEmpty() && !note.content.startsWith(trimmedTitle)) {
                "$trimmedTitle\n\n${note.content}"
            } else {
                note.content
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
                type = runCatching { NoteType.valueOf(payload.type) }.getOrDefault(NoteType.SIMPLE),
                color = runCatching { NoteColor.valueOf(payload.color) }.getOrDefault(NoteColor.PAPER),
                tagsCsv = payload.tagsCsv,
                isPinned = payload.isPinned,
                isVaulted = true,
                isDeleted = false,
                createdAt = payload.createdAt,
                updatedAt = payload.updatedAt,
                remoteFilename = filename,
                syncStatus = SyncStatus.SYNCED,
                formattingJson = payload.encryptedFormattingJson,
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

        val (parsedTitle, parsedContent) = extractTitleAndContent(
            rawText = rawText,
            fallbackFilename = filename,
            isMarkdown = inferredType == NoteType.MARKDOWN
        )

        return NoteEntity(
            id = indexEntry?.id ?: UUID.randomUUID().toString(),
            title = indexEntry?.title?.takeIf { it.isNotBlank() } ?: parsedTitle,
            content = parsedContent,
            type = inferredType,
            color = indexEntry?.let { runCatching { NoteColor.valueOf(it.color) }.getOrNull() }
                ?: NoteColor.PAPER,
            tagsCsv = indexEntry?.tagsCsv ?: "",
            isPinned = indexEntry?.isPinned ?: false,
            isVaulted = false,
            isDeleted = false,
            createdAt = indexEntry?.createdAt ?: lastModified,
            updatedAt = maxOf(indexEntry?.updatedAt ?: 0L, lastModified),
            remoteFilename = filename,
            syncStatus = SyncStatus.SYNCED,
            formattingJson = indexEntry?.formattingJson ?: "",
            fontStyleOverride = indexEntry?.fontStyleOverride?.let {
                runCatching { EditorFontStyle.valueOf(it) }.getOrNull()
            },
            fontSizeOverride = indexEntry?.fontSizeOverride?.let {
                runCatching { EditorFontSize.valueOf(it) }.getOrNull()
            },
            isReadOnly = indexEntry?.isReadOnly ?: false,
            attachmentsJson = indexEntry?.attachmentsJson.orEmpty()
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
            encryptedFormattingJson = note.formattingJson,
            fontStyleOverride = note.fontStyleOverride?.name,
            fontSizeOverride = note.fontSizeOverride?.name,
            isReadOnly = note.isReadOnly,
            encryptedAttachmentsJson = note.attachmentsJson
        )
        return json.encodeToString(payload)
    }

    fun encodeIndex(notes: List<NoteEntity>): String {
        return encodeIndexEntries(notes.filter { !it.isDeleted }.map(::indexEntry))
    }

    fun encodeIndexEntries(entries: Collection<PlumeIndexEntry>): String =
        json.encodeToString(PlumeIndexFile(notes = entries.sortedBy { it.filename }))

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
            formattingJson = if (note.isVaulted) "" else note.formattingJson,
            fontStyleOverride = note.fontStyleOverride?.name,
            fontSizeOverride = note.fontSizeOverride?.name,
            isReadOnly = note.isReadOnly,
            attachmentsJson = if (note.isVaulted) "" else note.attachmentsJson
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
