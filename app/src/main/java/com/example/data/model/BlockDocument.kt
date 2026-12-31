package com.example.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator
import java.util.UUID

/**
 * Schema version for Plume's structured block document JSON.
 * Version 1:
 *  - Versioned envelope (`schemaVersion = 1`)
 *  - Every block has a stable UUID `id`
 *  - Inline rich text runs with marks (bold, italic, underline, strikethrough, code, colors, fontScale, links)
 *  - Media blocks (image, audio) reference separately stored files via `attachmentId` and `filename`
 */
const val PLUME_DOCUMENT_SCHEMA_VERSION = 1

@Serializable
data class PlumeDocument(
    val schemaVersion: Int = PLUME_DOCUMENT_SCHEMA_VERSION,
    val blocks: List<PlumeBlock> = listOf(ParagraphBlock())
) {
    fun headingBlocks(): List<HeadingBlock> = blocks.filterIsInstance<HeadingBlock>()

    fun findBlock(blockId: String): PlumeBlock? = blocks.firstOrNull { it.id == blockId }

    fun referencedAttachmentIds(): Set<String> = buildSet {
        for (block in blocks) {
            when (block) {
                is ImageBlock -> if (block.attachmentId.isNotBlank()) add(block.attachmentId)
                is AudioBlock -> if (block.attachmentId.isNotBlank()) add(block.attachmentId)
                is DrawingBlock -> if (block.attachmentId.isNotBlank()) add(block.attachmentId)
                else -> Unit
            }
        }
    }

    fun referencedFilenames(): Set<String> = buildSet {
        for (block in blocks) {
            when (block) {
                is ImageBlock -> if (block.filename.isNotBlank()) add(block.filename)
                is AudioBlock -> if (block.filename.isNotBlank()) add(block.filename)
                is DrawingBlock -> {
                    if (block.previewFilename.isNotBlank()) add(block.previewFilename)
                    if (block.drawingFilename.isNotBlank()) add(block.drawingFilename)
                }
                else -> Unit
            }
        }
    }
}

@Serializable
data class LinkRef(
    val url: String,
    val noteId: String? = null,
    val blockId: String? = null
) {
    val isInternal: Boolean get() = !noteId.isNullOrBlank()
}

@Serializable
data class TextMarks(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val code: Boolean = false,
    val textColor: String? = null,
    val highlightColor: String? = null,
    val fontScale: Float? = null,
    val link: LinkRef? = null
) {
    fun isEmpty(): Boolean =
        !bold &&
            !italic &&
            !underline &&
            !strikethrough &&
            !code &&
            textColor.isNullOrBlank() &&
            highlightColor.isNullOrBlank() &&
            (fontScale == null || fontScale == 1.0f) &&
            link == null
}

@Serializable
data class TextRun(
    val text: String = "",
    val marks: TextMarks = TextMarks()
)

@Serializable
enum class BlockListStyle {
    @SerialName("bullet")
    BULLET,

    @SerialName("ordered")
    ORDERED,

    @SerialName("checklist")
    CHECKLIST
}

@Serializable
enum class CalloutTone {
    @SerialName("info")
    INFO,

    @SerialName("warning")
    WARNING,

    @SerialName("tip")
    TIP
}

@Serializable
enum class TaskRecurrence {
    @SerialName("daily")
    DAILY,

    @SerialName("weekdays")
    WEEKDAYS,

    @SerialName("weekly")
    WEEKLY,

    @SerialName("monthly")
    MONTHLY,

    @SerialName("yearly")
    YEARLY
}

@Serializable
data class ListItemData(
    val id: String = newBlockUuid(),
    val indent: Int = 0,
    val checked: Boolean = false,
    val runs: List<TextRun> = emptyList(),
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    val recurrence: TaskRecurrence? = null
)

@Serializable
data class TableCellData(
    val id: String = newBlockUuid(),
    val runs: List<TextRun> = emptyList()
)

@Serializable
data class TableRowData(
    val id: String = newBlockUuid(),
    val isHeader: Boolean = false,
    val cells: List<TableCellData> = emptyList()
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class PlumeBlock {
    abstract val id: String
}

@Serializable
@SerialName("paragraph")
data class ParagraphBlock(
    override val id: String = newBlockUuid(),
    val runs: List<TextRun> = emptyList(),
    val indent: Int = 0
) : PlumeBlock()

@Serializable
@SerialName("heading")
data class HeadingBlock(
    override val id: String = newBlockUuid(),
    val level: Int = 1,
    val runs: List<TextRun> = emptyList()
) : PlumeBlock()

@Serializable
@SerialName("list")
data class ListBlock(
    override val id: String = newBlockUuid(),
    val style: BlockListStyle = BlockListStyle.BULLET,
    val items: List<ListItemData> = emptyList()
) : PlumeBlock()

@Serializable
@SerialName("table")
data class TableBlock(
    override val id: String = newBlockUuid(),
    val rows: List<TableRowData> = emptyList()
) : PlumeBlock()

@Serializable
@SerialName("quote")
data class QuoteBlock(
    override val id: String = newBlockUuid(),
    val runs: List<TextRun> = emptyList(),
    val indent: Int = 0
) : PlumeBlock()

@Serializable
@SerialName("code")
data class CodeBlock(
    override val id: String = newBlockUuid(),
    val language: String = "",
    val code: String = ""
) : PlumeBlock()

@Serializable
@SerialName("callout")
data class CalloutBlock(
    override val id: String = newBlockUuid(),
    val tone: CalloutTone = CalloutTone.INFO,
    val runs: List<TextRun> = emptyList()
) : PlumeBlock()

@Serializable
@SerialName("divider")
data class DividerBlock(
    override val id: String = newBlockUuid()
) : PlumeBlock()

@Serializable
@SerialName("image")
data class ImageBlock(
    override val id: String = newBlockUuid(),
    val attachmentId: String = "",
    val filename: String = "",
    val caption: String = "",
    val displayWidthPercent: Int = 92
) : PlumeBlock()

@Serializable
@SerialName("audio")
data class AudioBlock(
    override val id: String = newBlockUuid(),
    val attachmentId: String = "",
    val filename: String = "",
    val title: String = "",
    val durationMs: Long = 0L
) : PlumeBlock()

@Serializable
@SerialName("drawing")
data class DrawingBlock(
    override val id: String = newBlockUuid(),
    val attachmentId: String = "",
    val previewFilename: String = "",
    val drawingFilename: String = "",
    val title: String = "",
    val width: Int = 0,
    val height: Int = 0
) : PlumeBlock()

fun newBlockUuid(): String = UUID.randomUUID().toString()
