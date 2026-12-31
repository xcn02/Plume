package com.example.ui.components

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.AudioBlock
import com.example.data.model.BlockListStyle
import com.example.data.model.CalloutBlock
import com.example.data.model.CalloutTone
import com.example.data.model.CodeBlock
import com.example.data.model.DividerBlock
import com.example.data.model.DrawingBlock
import com.example.data.model.HeadingBlock
import com.example.data.model.ImageBlock
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.NoteAttachment
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.QuoteBlock
import com.example.data.model.TableBlock
import com.example.data.model.TableCellData
import com.example.data.model.TableRowData
import com.example.data.model.TextRun
import com.example.data.model.newBlockUuid
import com.example.features.drawing.DrawingBlockCard
import com.example.features.voice.VoicePlayerCard
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalPlumeStrings
import kotlinx.coroutines.launch
import javax.crypto.SecretKey

sealed interface BlockFocusTarget {
    val blockId: String

    data class BlockText(override val blockId: String) : BlockFocusTarget
    data class ListItem(override val blockId: String, val itemId: String) : BlockFocusTarget
    data class TableCell(override val blockId: String, val rowId: String, val cellId: String) : BlockFocusTarget
    data class MediaOrAtomic(override val blockId: String) : BlockFocusTarget
}

@Stable
class BlockEditorController(
    initialDocument: PlumeDocument,
    val onDocumentChanged: (PlumeDocument) -> Unit
) {
    var document by mutableStateOf(initialDocument)
        internal set

    var focusTarget by mutableStateOf<BlockFocusTarget?>(null)
        internal set

    var activeStyle by mutableStateOf(RichTextStyleState())
        internal set

    var activeLink by mutableStateOf<DetectedLink?>(null)
        internal set

    var hasTextSelection by mutableStateOf(false)
        internal set

    var selectedTextPreview by mutableStateOf("")
        internal set

    internal var currentSelectionRange by mutableStateOf(TextRange.Zero)
    internal var currentPlainText by mutableStateOf("")
    internal var pendingFocusId by mutableStateOf<String?>(null)

    private var activeApplyMutation: (((List<RichSpan>, Int, Int) -> List<RichSpan>, (RichTextStyleState) -> RichTextStyleState) -> Unit)? = null
    private var activeApplyLink: ((label: String, url: String) -> Unit)? = null
    private var activeRemoveLink: (() -> Unit)? = null
    private var activeApplySmartPaste: ((SmartPasteResult) -> Unit)? = null
    private var activeInsertSnippet: ((String) -> Unit)? = null

    fun captureInsertionPoint(): Pair<String?, Int?> {
        val target = focusTarget ?: return null to null
        val offset = if (target is BlockFocusTarget.BlockText) currentSelectionRange.min else null
        return target.blockId to offset
    }

    fun syncExternalDocument(doc: PlumeDocument) {
        if (doc != document) {
            document = doc
        }
    }

    internal fun updateDocument(next: PlumeDocument) {
        val normalized = if (next.blocks.isEmpty()) {
            next.copy(blocks = listOf(ParagraphBlock()))
        } else {
            next
        }
        document = normalized
        onDocumentChanged(normalized)
    }

    internal fun registerFocusedTextHandlers(
        target: BlockFocusTarget,
        text: String,
        selection: TextRange,
        spans: List<RichSpan>,
        applyMutation: ((List<RichSpan>, Int, Int) -> List<RichSpan>, (RichTextStyleState) -> RichTextStyleState) -> Unit,
        applyLink: (String, String) -> Unit,
        removeLink: () -> Unit,
        applySmartPaste: (SmartPasteResult) -> Unit,
        insertSnippet: (String) -> Unit
    ) {
        focusTarget = target
        currentPlainText = text
        currentSelectionRange = selection
        hasTextSelection = selection.max > selection.min
        selectedTextPreview = if (hasTextSelection) {
            text.substring(selection.min.coerceIn(0, text.length), selection.max.coerceIn(0, text.length))
        } else ""
        activeStyle = RichSpanEngine.styleAt(spans, selection.min, selection.max)
        activeLink = LinkDetectorHelper.findLinkAtOffset(
            text = text,
            offset = selection.start,
            isMarkdown = false,
            richSpans = spans
        )
        activeApplyMutation = applyMutation
        activeApplyLink = applyLink
        activeRemoveLink = removeLink
        activeApplySmartPaste = applySmartPaste
        activeInsertSnippet = insertSnippet
    }

    internal fun clearTextHandlersForNonText(target: BlockFocusTarget) {
        focusTarget = target
        hasTextSelection = false
        selectedTextPreview = ""
        activeStyle = RichTextStyleState()
        activeLink = null
        activeApplyMutation = null
        activeApplyLink = null
        activeRemoveLink = null
        activeApplySmartPaste = null
        activeInsertSnippet = null
    }

    fun activeTableBlock(): TableBlock? {
        val bid = focusTarget?.blockId ?: return null
        return document.blocks.firstOrNull { it.id == bid } as? TableBlock
    }

    fun isInTable(): Boolean = activeTableBlock() != null

    fun canRemoveTableRow(): Boolean = (activeTableBlock()?.rows?.size ?: 0) > 1

    fun canRemoveTableCol(): Boolean = (activeTableBlock()?.rows?.firstOrNull()?.cells?.size ?: 0) > 1

    fun toggleBold() {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.toggleBooleanAttribute(spans, s, e, { it.bold }) { sp, v -> sp.copy(bold = v) } },
            { it.copy(bold = !it.bold) }
        )
    }

    fun toggleItalic() {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.toggleBooleanAttribute(spans, s, e, { it.italic }) { sp, v -> sp.copy(italic = v) } },
            { it.copy(italic = !it.italic) }
        )
    }

    fun toggleUnderline() {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.toggleBooleanAttribute(spans, s, e, { it.underline }) { sp, v -> sp.copy(underline = v) } },
            { it.copy(underline = !it.underline) }
        )
    }

    fun toggleStrike() {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.toggleBooleanAttribute(spans, s, e, { it.strikethrough }) { sp, v -> sp.copy(strikethrough = v) } },
            { it.copy(strikethrough = !it.strikethrough) }
        )
    }

    fun toggleCode() {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.toggleBooleanAttribute(spans, s, e, { it.code }) { sp, v -> sp.copy(code = v) } },
            { it.copy(code = !it.code) }
        )
    }

    fun setTextColor(hex: String?) {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.applyStyleValue(spans, s, e) { it.copy(textColorHex = hex) } },
            { it.copy(textColorHex = hex) }
        )
    }

    fun setHighlightColor(hex: String?) {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.applyStyleValue(spans, s, e) { it.copy(highlightHex = hex) } },
            { it.copy(highlightHex = hex) }
        )
    }

    fun setFontScale(scale: Float?) {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.applyStyleValue(spans, s, e) { it.copy(fontScale = scale) } },
            { it.copy(fontScale = scale) }
        )
    }

    fun clearFormatting() {
        activeApplyMutation?.invoke(
            { spans, s, e -> RichSpanEngine.clearAllFormatting(spans, s, e) },
            { RichTextStyleState() }
        )
    }

    fun buildLinkDraft(): EditorLinkDraft {
        val existing = activeLink
        if (existing != null) {
            return EditorLinkDraft(
                initialLabel = existing.label,
                initialUrl = existing.url,
                selectionStart = existing.start,
                selectionEnd = existing.end,
                existingLink = existing
            )
        }
        val selMin = currentSelectionRange.min.coerceIn(0, currentPlainText.length)
        val selMax = currentSelectionRange.max.coerceIn(selMin, currentPlainText.length)
        if (selMax > selMin) {
            val selected = currentPlainText.substring(selMin, selMax)
            return EditorLinkDraft(
                initialLabel = selected,
                initialUrl = LinkDetectorHelper.normalizeUserLinkInput(selected) ?: "",
                selectionStart = selMin,
                selectionEnd = selMax,
                existingLink = null
            )
        }
        val bare = LinkDetectorHelper.findBareDomainTokenAt(currentPlainText, selMin)
        return if (bare != null) {
            EditorLinkDraft(bare.label, bare.url, bare.start, bare.end, null)
        } else {
            EditorLinkDraft("", "", selMin, selMax, null)
        }
    }

    fun applyLinkEdit(label: String, url: String) {
        if (activeApplyLink != null) {
            activeApplyLink?.invoke(label, url)
        } else {
            val cleanUrl = LinkDetectorHelper.normalizeUserLinkInput(url) ?: return
            val cleanLabel = label.trim().ifEmpty { cleanUrl }
            val parsed = InternalLinkHelper.parseLink(cleanUrl)
            val linkRef = com.example.data.model.LinkRef(cleanUrl, parsed?.noteId, parsed?.targetId)
            val newBlock = ParagraphBlock(
                id = newBlockUuid(),
                runs = listOf(TextRun(cleanLabel, com.example.data.model.TextMarks(underline = true, link = linkRef)))
            )
            insertBlockAfterFocus(newBlock, focusId = newBlock.id)
        }
    }

    fun removeActiveLink() {
        activeRemoveLink?.invoke()
    }

    fun applySmartPaste(result: SmartPasteResult) {
        when (result) {
            is SmartPasteResult.SimpleRichPaste -> {
                if (activeApplySmartPaste != null) {
                    activeApplySmartPaste?.invoke(result)
                } else {
                    val runs = BlockDocumentCodec.richSpansToRuns(result.plainText, result.spans)
                    val blk = ParagraphBlock(runs = runs)
                    insertBlockAfterFocus(blk, focusId = blk.id)
                }
            }
            is SmartPasteResult.MarkdownPaste -> {
                val parsedDoc = BlockDocumentCodec.fromMarkdown(result.markdownText)
                if (parsedDoc.blocks.size == 1 && parsedDoc.blocks.first() is ParagraphBlock && activeApplySmartPaste != null) {
                    val runs = (parsedDoc.blocks.first() as ParagraphBlock).runs
                    val (plain, spans) = BlockDocumentCodec.runsToRichSpans(runs)
                    activeApplySmartPaste?.invoke(SmartPasteResult.SimpleRichPaste(plain, spans))
                } else {
                    insertBlocksAfterFocus(parsedDoc.blocks)
                }
            }
            is SmartPasteResult.ImagePaste -> Unit
        }
    }

    fun insertTimestamp(stamp: String) {
        if (activeInsertSnippet != null) {
            activeInsertSnippet?.invoke(stamp)
        } else {
            val blk = ParagraphBlock(runs = listOf(TextRun(stamp)))
            insertBlockAfterFocus(blk, focusId = blk.id)
        }
    }

    fun convertFocusedBlockOrInsertHeading(level: Int) {
        val bid = focusTarget?.blockId ?: document.blocks.lastOrNull()?.id
        val idx = document.blocks.indexOfFirst { it.id == bid }
        if (idx < 0) {
            val h = HeadingBlock(level = level)
            insertBlockAfterFocus(h, h.id)
            return
        }
        val current = document.blocks[idx]
        val mutable = document.blocks.toMutableList()
        when (current) {
            is HeadingBlock -> {
                val next = if (current.level == level) {
                    ParagraphBlock(id = current.id, runs = current.runs)
                } else {
                    current.copy(level = level)
                }
                mutable[idx] = next
                pendingFocusId = next.id
            }
            is ParagraphBlock -> {
                val plain = BlockDocumentCodec.runsPlainText(current.runs)
                if (plain.contains('\n')) {
                    val (beforeRuns, selectedRuns, afterRuns) = BlockDocumentCodec.extractSelectedLines(
                        current.runs,
                        currentSelectionRange.min,
                        currentSelectionRange.max
                    )
                    val replacements = mutableListOf<PlumeBlock>()
                    if (beforeRuns.isNotEmpty()) {
                        replacements.add(ParagraphBlock(id = current.id, runs = beforeRuns, indent = current.indent))
                    }
                    val heading = HeadingBlock(level = level, runs = selectedRuns)
                    replacements.add(heading)
                    if (afterRuns.isNotEmpty()) {
                        replacements.add(ParagraphBlock(runs = afterRuns, indent = current.indent))
                    }
                    mutable.removeAt(idx)
                    mutable.addAll(idx, replacements)
                    pendingFocusId = heading.id
                } else {
                    val h = HeadingBlock(id = current.id, level = level, runs = current.runs)
                    mutable[idx] = h
                    pendingFocusId = h.id
                }
            }
            is QuoteBlock -> {
                val h = HeadingBlock(id = current.id, level = level, runs = current.runs)
                mutable[idx] = h
                pendingFocusId = h.id
            }
            is CalloutBlock -> {
                val h = HeadingBlock(id = current.id, level = level, runs = current.runs)
                mutable[idx] = h
                pendingFocusId = h.id
            }
            is ListBlock -> {
                val h = HeadingBlock(id = current.id, level = level, runs = mergeListItemsRuns(current.items))
                mutable[idx] = h
                pendingFocusId = h.id
            }
            else -> {
                val h = HeadingBlock(level = level)
                insertBlockAfterFocus(h, h.id)
                return
            }
        }
        updateDocument(document.copy(blocks = mutable))
    }

    fun convertFocusedBlockToParagraph() {
        val bid = focusTarget?.blockId ?: return
        val idx = document.blocks.indexOfFirst { it.id == bid }
        if (idx < 0) return
        val current = document.blocks[idx]
        val runs = when (current) {
            is ParagraphBlock -> return
            is HeadingBlock -> current.runs
            is QuoteBlock -> current.runs
            is CalloutBlock -> current.runs
            is ListBlock -> mergeListItemsRuns(current.items)
            else -> return
        }
        val mutable = document.blocks.toMutableList()
        val p = ParagraphBlock(id = current.id, runs = runs)
        mutable[idx] = p
        pendingFocusId = p.id
        updateDocument(document.copy(blocks = mutable))
    }

    fun toggleListBlock(style: BlockListStyle) {
        val bid = focusTarget?.blockId ?: document.blocks.lastOrNull()?.id
        val idx = document.blocks.indexOfFirst { it.id == bid }
        if (idx < 0) {
            val item = ListItemData()
            val lb = ListBlock(style = style, items = listOf(item))
            insertBlockAfterFocus(lb, item.id)
            return
        }
        val current = document.blocks[idx]
        val mutable = document.blocks.toMutableList()
        when (current) {
            is ListBlock -> {
                if (current.style == style) {
                    val flatRuns = mergeListItemsRuns(current.items)
                    val p = ParagraphBlock(id = current.id, runs = flatRuns)
                    mutable[idx] = p
                    pendingFocusId = p.id
                } else {
                    mutable[idx] = current.copy(style = style)
                }
            }
            is ParagraphBlock -> {
                val plain = BlockDocumentCodec.runsPlainText(current.runs)
                if (plain.contains('\n') && hasTextSelection) {
                    val (beforeRuns, selectedRuns, afterRuns) = BlockDocumentCodec.extractSelectedLines(
                        current.runs,
                        currentSelectionRange.min,
                        currentSelectionRange.max
                    )
                    val items = BlockDocumentCodec.splitRunsByLine(selectedRuns).map { lineRuns ->
                        ListItemData(indent = current.indent, runs = lineRuns)
                    }.ifEmpty { listOf(ListItemData(indent = current.indent)) }
                    val replacements = mutableListOf<PlumeBlock>()
                    if (beforeRuns.isNotEmpty()) {
                        replacements.add(ParagraphBlock(id = current.id, runs = beforeRuns, indent = current.indent))
                    }
                    replacements.add(ListBlock(style = style, items = items))
                    if (afterRuns.isNotEmpty()) {
                        replacements.add(ParagraphBlock(runs = afterRuns, indent = current.indent))
                    }
                    mutable.removeAt(idx)
                    mutable.addAll(idx, replacements)
                    pendingFocusId = items.first().id
                } else {
                    val lineRuns = BlockDocumentCodec.splitRunsByLine(current.runs)
                    val items = lineRuns.map { runs ->
                        ListItemData(indent = current.indent, runs = runs)
                    }.ifEmpty { listOf(ListItemData(indent = current.indent)) }
                    mutable[idx] = ListBlock(id = current.id, style = style, items = items)
                    pendingFocusId = items.first().id
                }
            }
            is HeadingBlock -> {
                val lineRuns = BlockDocumentCodec.splitRunsByLine(current.runs)
                val items = lineRuns.map { runs -> ListItemData(runs = runs) }
                    .ifEmpty { listOf(ListItemData()) }
                mutable[idx] = ListBlock(id = current.id, style = style, items = items)
                pendingFocusId = items.first().id
            }
            is QuoteBlock -> {
                val lineRuns = BlockDocumentCodec.splitRunsByLine(current.runs)
                val items = lineRuns.map { runs -> ListItemData(indent = current.indent, runs = runs) }
                    .ifEmpty { listOf(ListItemData(indent = current.indent)) }
                mutable[idx] = ListBlock(id = current.id, style = style, items = items)
                pendingFocusId = items.first().id
            }
            is CalloutBlock -> {
                val lineRuns = BlockDocumentCodec.splitRunsByLine(current.runs)
                val items = lineRuns.map { runs -> ListItemData(runs = runs) }
                    .ifEmpty { listOf(ListItemData()) }
                mutable[idx] = ListBlock(id = current.id, style = style, items = items)
                pendingFocusId = items.first().id
            }
            else -> {
                val item = ListItemData()
                val lb = ListBlock(style = style, items = listOf(item))
                insertBlockAfterFocus(lb, item.id)
                return
            }
        }
        updateDocument(document.copy(blocks = mutable))
    }

    fun adjustFocusedListIndent(delta: Int) {
        val target = focusTarget ?: return
        val idx = document.blocks.indexOfFirst { it.id == target.blockId }
        val block = document.blocks.getOrNull(idx) ?: return
        val mutable = document.blocks.toMutableList()
        when {
            target is BlockFocusTarget.ListItem && block is ListBlock -> {
                val updatedItems = block.items.map { item ->
                    if (item.id == target.itemId) {
                        item.copy(indent = (item.indent + delta).coerceIn(0, 4))
                    } else {
                        item
                    }
                }
                mutable[idx] = block.copy(items = updatedItems)
                updateDocument(document.copy(blocks = mutable))
            }
            block is ParagraphBlock -> {
                val nextIndent = (block.indent + delta).coerceIn(0, 4)
                if (nextIndent == block.indent) return
                mutable[idx] = block.copy(indent = nextIndent)
                updateDocument(document.copy(blocks = mutable))
            }
            block is QuoteBlock -> {
                val nextIndent = (block.indent + delta).coerceIn(0, 4)
                if (nextIndent == block.indent) return
                mutable[idx] = block.copy(indent = nextIndent)
                updateDocument(document.copy(blocks = mutable))
            }
        }
    }

    fun toggleQuoteBlock() {
        val bid = focusTarget?.blockId ?: document.blocks.lastOrNull()?.id
        val idx = document.blocks.indexOfFirst { it.id == bid }
        if (idx < 0) {
            val q = QuoteBlock()
            insertBlockAfterFocus(q, q.id)
            return
        }
        val current = document.blocks[idx]
        val mutable = document.blocks.toMutableList()
        when (current) {
            is QuoteBlock -> {
                val p = ParagraphBlock(id = current.id, runs = current.runs)
                mutable[idx] = p
                pendingFocusId = p.id
            }
            is ParagraphBlock -> {
                val q = QuoteBlock(id = current.id, runs = current.runs)
                mutable[idx] = q
                pendingFocusId = q.id
            }
            is HeadingBlock -> {
                val q = QuoteBlock(id = current.id, runs = current.runs)
                mutable[idx] = q
                pendingFocusId = q.id
            }
            is CalloutBlock -> {
                val q = QuoteBlock(id = current.id, runs = current.runs)
                mutable[idx] = q
                pendingFocusId = q.id
            }
            is ListBlock -> {
                val q = QuoteBlock(id = current.id, runs = mergeListItemsRuns(current.items))
                mutable[idx] = q
                pendingFocusId = q.id
            }
            else -> {
                val q = QuoteBlock()
                insertBlockAfterFocus(q, q.id)
                return
            }
        }
        updateDocument(document.copy(blocks = mutable))
    }

    fun toggleCalloutBlock(tone: CalloutTone = CalloutTone.INFO) {
        val bid = focusTarget?.blockId ?: document.blocks.lastOrNull()?.id
        val idx = document.blocks.indexOfFirst { it.id == bid }
        if (idx < 0) {
            val c = CalloutBlock(tone = tone)
            insertBlockAfterFocus(c, c.id)
            return
        }
        val current = document.blocks[idx]
        val mutable = document.blocks.toMutableList()
        when (current) {
            is CalloutBlock -> {
                val nextTone = when (current.tone) {
                    CalloutTone.INFO -> CalloutTone.TIP
                    CalloutTone.TIP -> CalloutTone.WARNING
                    CalloutTone.WARNING -> CalloutTone.INFO
                }
                mutable[idx] = current.copy(tone = nextTone)
                updateDocument(document.copy(blocks = mutable))
            }
            is ParagraphBlock -> {
                val plain = BlockDocumentCodec.runsPlainText(current.runs)
                if (plain.isBlank()) {
                    val c = CalloutBlock(id = current.id, tone = tone)
                    mutable[idx] = c
                    pendingFocusId = c.id
                    updateDocument(document.copy(blocks = mutable))
                } else if (hasTextSelection) {
                    val selMin = currentSelectionRange.min.coerceIn(0, plain.length)
                    val selMax = currentSelectionRange.max.coerceIn(selMin, plain.length)
                    val (beforeRuns, restRuns) = BlockDocumentCodec.splitRunsAtOffset(current.runs, selMin)
                    val (selectedRuns, afterRuns) = BlockDocumentCodec.splitRunsAtOffset(restRuns, selMax - selMin)
                    val replacements = mutableListOf<PlumeBlock>()
                    if (beforeRuns.isNotEmpty()) {
                        replacements.add(ParagraphBlock(id = current.id, runs = beforeRuns, indent = current.indent))
                    }
                    val c = CalloutBlock(tone = tone, runs = selectedRuns)
                    replacements.add(c)
                    if (afterRuns.isNotEmpty()) {
                        replacements.add(ParagraphBlock(runs = afterRuns, indent = current.indent))
                    }
                    mutable.removeAt(idx)
                    mutable.addAll(idx, replacements)
                    pendingFocusId = c.id
                    updateDocument(document.copy(blocks = mutable))
                } else {
                    val c = CalloutBlock(tone = tone)
                    insertBlocksAtCursor(listOf(c), focusId = c.id, ensureTrailingParagraph = true)
                }
            }
            is HeadingBlock -> {
                val c = CalloutBlock(id = current.id, tone = tone, runs = current.runs)
                mutable[idx] = c
                pendingFocusId = c.id
                updateDocument(document.copy(blocks = mutable))
            }
            is QuoteBlock -> {
                val c = CalloutBlock(id = current.id, tone = tone, runs = current.runs)
                mutable[idx] = c
                pendingFocusId = c.id
                updateDocument(document.copy(blocks = mutable))
            }
            is ListBlock -> {
                val c = CalloutBlock(id = current.id, tone = tone, runs = mergeListItemsRuns(current.items))
                mutable[idx] = c
                pendingFocusId = c.id
                updateDocument(document.copy(blocks = mutable))
            }
            else -> {
                val c = CalloutBlock(tone = tone)
                insertBlockAfterFocus(c, c.id)
            }
        }
    }

    private fun mergeListItemsRuns(items: List<ListItemData>): List<TextRun> {
        if (items.isEmpty()) return emptyList()
        val out = mutableListOf<TextRun>()
        items.forEachIndexed { index, item ->
            if (index > 0) out.add(TextRun("\n"))
            out.addAll(item.runs)
        }
        return BlockDocumentCodec.mergeAdjacentRuns(out)
    }

    fun insertCodeBlock() {
        val code = CodeBlock()
        insertBlocksAtCursor(listOf(code), focusId = code.id, ensureTrailingParagraph = true)
    }

    fun insertDividerBlock() {
        val divider = DividerBlock()
        val trailing = ParagraphBlock()
        insertBlocksAtCursor(listOf(divider, trailing), focusId = trailing.id, ensureTrailingParagraph = false)
    }

    fun insertDefaultTable() {
        val rows = (0 until 3).map { rIdx ->
            TableRowData(
                isHeader = rIdx == 0,
                cells = (0 until 3).map { TableCellData() }
            )
        }
        val table = TableBlock(rows = rows)
        val firstCellId = rows.firstOrNull()?.cells?.firstOrNull()?.id
        insertBlocksAtCursor(listOf(table), focusId = firstCellId, ensureTrailingParagraph = false)
    }

    fun addTableRow(blockId: String? = focusTarget?.blockId) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val table = document.blocks.getOrNull(idx) as? TableBlock ?: return
        val cols = maxOf(1, table.rows.maxOfOrNull { it.cells.size } ?: 3)
        val newRow = TableRowData(isHeader = false, cells = (0 until cols).map { TableCellData() })
        val mutable = document.blocks.toMutableList()
        mutable[idx] = table.copy(rows = table.rows + newRow)
        pendingFocusId = newRow.cells.firstOrNull()?.id
        updateDocument(document.copy(blocks = mutable))
    }

    fun addTableCol(blockId: String? = focusTarget?.blockId) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val table = document.blocks.getOrNull(idx) as? TableBlock ?: return
        val updatedRows = table.rows.map { row ->
            row.copy(cells = row.cells + TableCellData())
        }
        val mutable = document.blocks.toMutableList()
        mutable[idx] = table.copy(rows = updatedRows)
        updateDocument(document.copy(blocks = mutable))
    }

    fun removeLastTableRow(blockId: String? = focusTarget?.blockId) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val table = document.blocks.getOrNull(idx) as? TableBlock ?: return
        if (table.rows.size <= 1) return
        val focusedRowId = (focusTarget as? BlockFocusTarget.TableCell)?.takeIf { it.blockId == table.id }?.rowId
        val nextRows = if (focusedRowId != null && table.rows.indexOfFirst { it.id == focusedRowId } > 0) {
            table.rows.filterNot { it.id == focusedRowId }
        } else {
            table.rows.dropLast(1)
        }
        val mutable = document.blocks.toMutableList()
        mutable[idx] = table.copy(rows = nextRows)
        updateDocument(document.copy(blocks = mutable))
    }

    fun removeLastTableCol(blockId: String? = focusTarget?.blockId) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val table = document.blocks.getOrNull(idx) as? TableBlock ?: return
        val maxCols = table.rows.maxOfOrNull { it.cells.size } ?: 0
        if (maxCols <= 1) return
        val cellPos = (focusTarget as? BlockFocusTarget.TableCell)?.takeIf { it.blockId == table.id }
        val targetCol = cellPos?.let { pos ->
            table.rows.firstOrNull { it.id == pos.rowId }?.cells?.indexOfFirst { it.id == pos.cellId }
        }?.takeIf { it in 0 until maxCols } ?: (maxCols - 1)

        val nextRows = table.rows.map { row ->
            row.copy(cells = row.cells.filterIndexed { cIdx, _ -> cIdx != targetCol })
        }
        val mutable = document.blocks.toMutableList()
        mutable[idx] = table.copy(rows = nextRows)
        updateDocument(document.copy(blocks = mutable))
    }

    fun deleteBlock(blockId: String) {
        val mutable = document.blocks.filterNot { it.id == blockId }.toMutableList()
        if (mutable.isEmpty()) {
            val fallback = ParagraphBlock()
            mutable.add(fallback)
            pendingFocusId = fallback.id
        }
        if (focusTarget?.blockId == blockId) {
            focusTarget = null
        }
        updateDocument(document.copy(blocks = mutable))
    }

    fun moveBlock(blockId: String, delta: Int) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        val targetIdx = (idx + delta).coerceIn(0, document.blocks.lastIndex)
        if (targetIdx == idx) return
        val mutable = document.blocks.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(targetIdx, item)
        updateDocument(document.copy(blocks = mutable))
    }

    fun insertBlockAfterFocus(block: PlumeBlock, focusId: String? = null) {
        insertBlocksAfterFocus(listOf(block), focusId)
    }

    fun insertBlocksAtCursor(
        blocks: List<PlumeBlock>,
        focusId: String? = null,
        ensureTrailingParagraph: Boolean = false
    ) {
        if (blocks.isEmpty()) return
        val mutable = document.blocks.toMutableList()
        val target = focusTarget
        val idx = if (target != null) mutable.indexOfFirst { it.id == target.blockId } else -1
        if (idx >= 0 && target is BlockFocusTarget.BlockText) {
            val cur = mutable[idx]
            if (cur is ParagraphBlock) {
                val plain = BlockDocumentCodec.runsPlainText(cur.runs)
                if (plain.isBlank()) {
                    val replacements = if (ensureTrailingParagraph && blocks.none { it is ParagraphBlock }) {
                        blocks + ParagraphBlock(indent = cur.indent)
                    } else {
                        blocks
                    }
                    mutable.removeAt(idx)
                    mutable.addAll(idx, replacements)
                    pendingFocusId = focusId
                    updateDocument(document.copy(blocks = mutable))
                    return
                }
                val offset = currentSelectionRange.min.coerceIn(0, plain.length)
                val (beforeRaw, afterRaw) = BlockDocumentCodec.splitRunsAtOffset(cur.runs, offset)
                val beforeTrim = if (offset > 0 && BlockDocumentCodec.runsPlainText(beforeRaw).endsWith('\n')) {
                    BlockDocumentCodec.splitRunsAtOffset(beforeRaw, BlockDocumentCodec.runsPlainText(beforeRaw).length - 1).first
                } else {
                    beforeRaw
                }
                val afterTrim = if (BlockDocumentCodec.runsPlainText(afterRaw).startsWith('\n')) {
                    BlockDocumentCodec.splitRunsAtOffset(afterRaw, 1).second
                } else {
                    afterRaw
                }
                val replacements = mutableListOf<PlumeBlock>()
                if (BlockDocumentCodec.runsPlainText(beforeTrim).isNotEmpty()) {
                    replacements.add(ParagraphBlock(id = cur.id, runs = beforeTrim, indent = cur.indent))
                }
                replacements.addAll(blocks)
                if (BlockDocumentCodec.runsPlainText(afterTrim).isNotEmpty()) {
                    replacements.add(ParagraphBlock(runs = afterTrim, indent = cur.indent))
                } else if (ensureTrailingParagraph && blocks.none { it is ParagraphBlock }) {
                    replacements.add(ParagraphBlock(indent = cur.indent))
                }
                mutable.removeAt(idx)
                mutable.addAll(idx, replacements)
                pendingFocusId = focusId
                updateDocument(document.copy(blocks = mutable))
                return
            }
        }
        insertBlocksAfterFocus(blocks, focusId)
    }

    fun insertBlocksAfterFocus(blocks: List<PlumeBlock>, focusId: String? = null) {
        if (blocks.isEmpty()) return
        val mutable = document.blocks.toMutableList()
        val bid = focusTarget?.blockId
        val idx = if (bid != null) mutable.indexOfFirst { it.id == bid } else -1
        val insertPos = if (idx >= 0) {
            val cur = mutable[idx]
            val isEmptyPara = cur is ParagraphBlock && BlockDocumentCodec.runsPlainText(cur.runs).isBlank()
            if (isEmptyPara && blocks.size == 1) {
                mutable[idx] = blocks.first()
                pendingFocusId = focusId
                updateDocument(document.copy(blocks = mutable))
                return
            }
            idx + 1
        } else {
            mutable.size
        }
        mutable.addAll(insertPos.coerceIn(0, mutable.size), blocks)
        pendingFocusId = focusId
        updateDocument(document.copy(blocks = mutable))
    }
}

@Composable
fun VisualBlockEditor(
    controller: BlockEditorController,
    attachments: List<NoteAttachment>,
    imageAttachmentManager: ImageAttachmentManager,
    vaultKey: SecretKey?,
    readOnly: Boolean,
    bodyTextStyle: TextStyle,
    accentColor: Color,
    isDark: Boolean,
    searchQuery: String = "",
    activeMatchIndex: Int = 0,
    highlightedBlockId: String? = null,
    selectedImageId: String? = null,
    onSelectImage: (String?) -> Unit = {},
    onOpenImageViewer: (NoteAttachment) -> Unit = {},
    onResizeImage: (String, Int) -> Unit = { _, _ -> },
    onRemoveAttachment: (String) -> Unit = {},
    onCopyImage: (NoteAttachment) -> Unit = {},
    onCutImage: (NoteAttachment) -> Unit = {},
    onPasteImage: () -> Unit = {},
    onShareAudio: ((NoteAttachment) -> Unit)? = null,
    onEditDrawing: ((DrawingBlock, NoteAttachment?) -> Unit)? = null,
    onOpenDrawingViewer: ((NoteAttachment) -> Unit)? = null,
    onOpenUrl: ((String) -> Unit)? = null,
    onCopySectionLink: ((HeadingAnchor) -> Unit)? = null,
    onBlockPositioned: ((blockId: String, yInEditor: Float) -> Unit)? = null,
    onSmartPasteDetected: (SmartPasteResult) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val doc = controller.document
    val context = LocalContext.current
    val strings = LocalPlumeStrings.current
    val linkColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        doc.blocks.forEachIndexed { blockIdx, block ->
            val isBlockFocused = controller.focusTarget?.blockId == block.id
            val isTargetFlash = highlightedBlockId == block.id
            val flashBg by animateColorAsState(
                targetValue = if (isTargetFlash) accentColor.copy(alpha = 0.16f) else Color.Transparent,
                label = "block_flash_${block.id}"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(flashBg)
                    .onGloballyPositioned { coords ->
                        onBlockPositioned?.invoke(block.id, coords.positionInParent().y)
                    }
                    .testTag("block_item_${block.id}")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (block) {
                        is ParagraphBlock -> {
                            val isOnlyAndEmpty = doc.blocks.size == 1 && BlockDocumentCodec.runsPlainText(block.runs).isEmpty()
                            RunsTextBlockField(
                                unitId = block.id,
                                target = BlockFocusTarget.BlockText(block.id),
                                runs = block.runs,
                                controller = controller,
                                textStyle = bodyTextStyle,
                                accentColor = accentColor,
                                linkColor = linkColor,
                                mutedColor = mutedColor,
                                isDark = isDark,
                                readOnly = readOnly,
                                placeholder = if (isOnlyAndEmpty) strings.simpleBodyPlaceholder else null,
                                searchQuery = searchQuery,
                                activeMatchIndex = activeMatchIndex,
                                context = context,
                                onSmartPasteDetected = onSmartPasteDetected,
                                onRunsChanged = { nextRuns ->
                                    val idx = doc.blocks.indexOfFirst { it.id == block.id }
                                    if (idx >= 0) {
                                        val mutable = doc.blocks.toMutableList()
                                        mutable[idx] = block.copy(runs = nextRuns)
                                        controller.updateDocument(doc.copy(blocks = mutable))
                                    }
                                },
                                onSplitBlockAt = { beforeRuns, afterRuns ->
                                    val idx = doc.blocks.indexOfFirst { it.id == block.id }
                                    if (idx >= 0) {
                                        val mutable = doc.blocks.toMutableList()
                                        mutable[idx] = block.copy(runs = beforeRuns)
                                        val newPara = ParagraphBlock(runs = afterRuns)
                                        mutable.add(idx + 1, newPara)
                                        controller.pendingFocusId = newPara.id
                                        controller.updateDocument(doc.copy(blocks = mutable))
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (block.indent.coerceIn(0, 4) * 20).dp, top = 2.dp, bottom = 2.dp)
                            )
                        }

                        is HeadingBlock -> {
                            val lvl = block.level.coerceIn(1, 6)
                            val scaleFactor = when (lvl) {
                                1 -> 1.52f
                                2 -> 1.32f
                                3 -> 1.18f
                                4 -> 1.08f
                                5 -> 1.02f
                                else -> 0.96f
                            }
                            val headingStyle = bodyTextStyle.copy(
                                fontFamily = FrauncesFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = (bodyTextStyle.fontSize.value * scaleFactor).sp,
                                lineHeight = (bodyTextStyle.fontSize.value * scaleFactor * 1.28f).sp
                            )
                            RunsTextBlockField(
                                unitId = block.id,
                                target = BlockFocusTarget.BlockText(block.id),
                                runs = block.runs,
                                controller = controller,
                                textStyle = headingStyle,
                                accentColor = accentColor,
                                linkColor = linkColor,
                                mutedColor = mutedColor,
                                isDark = isDark,
                                readOnly = readOnly,
                                placeholder = "${strings.sizeTitleLabel}…",
                                searchQuery = searchQuery,
                                activeMatchIndex = activeMatchIndex,
                                context = context,
                                singleParagraphSplitOnEnter = true,
                                onSmartPasteDetected = onSmartPasteDetected,
                                onRunsChanged = { nextRuns ->
                                    val idx = doc.blocks.indexOfFirst { it.id == block.id }
                                    if (idx >= 0) {
                                        val mutable = doc.blocks.toMutableList()
                                        mutable[idx] = block.copy(runs = nextRuns)
                                        controller.updateDocument(doc.copy(blocks = mutable))
                                    }
                                },
                                onSplitBlockAt = { beforeRuns, afterRuns ->
                                    val idx = doc.blocks.indexOfFirst { it.id == block.id }
                                    if (idx >= 0) {
                                        val mutable = doc.blocks.toMutableList()
                                        mutable[idx] = block.copy(runs = beforeRuns)
                                        val nextPara = ParagraphBlock(runs = afterRuns)
                                        mutable.add(idx + 1, nextPara)
                                        controller.pendingFocusId = nextPara.id
                                        controller.updateDocument(doc.copy(blocks = mutable))
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            )
                        }

                        is ListBlock -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                block.items.forEachIndexed { itemIdx, item ->
                                    val indentDp = (item.indent.coerceIn(0, 4) * 18).dp
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = indentDp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        when (block.style) {
                                            BlockListStyle.CHECKLIST -> {
                                                IconButton(
                                                    onClick = {
                                                        if (!readOnly) {
                                                            val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                                            if (bIdx >= 0) {
                                                                val mutable = doc.blocks.toMutableList()
                                                                val nextItems = block.items.map {
                                                                    if (it.id == item.id) it.copy(checked = !it.checked) else it
                                                                }
                                                                mutable[bIdx] = block.copy(items = nextItems)
                                                                controller.updateDocument(doc.copy(blocks = mutable))
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("block_chk_${item.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = if (item.checked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                                        contentDescription = null,
                                                        tint = if (item.checked) accentColor else mutedColor,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                            BlockListStyle.ORDERED -> {
                                                Text(
                                                    text = "${itemIdx + 1}.",
                                                    style = bodyTextStyle.copy(
                                                        color = accentColor,
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    modifier = Modifier.padding(start = 6.dp, end = 8.dp)
                                                )
                                            }
                                            BlockListStyle.BULLET -> {
                                                Text(
                                                    text = if (item.indent > 0) "◦" else "•",
                                                    style = bodyTextStyle.copy(
                                                        color = accentColor,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    modifier = Modifier.padding(start = 6.dp, end = 8.dp)
                                                )
                                            }
                                        }

                                        val itemStyle = if (block.style == BlockListStyle.CHECKLIST && item.checked) {
                                            bodyTextStyle.copy(
                                                color = mutedColor,
                                                textDecoration = TextDecoration.LineThrough
                                            )
                                        } else {
                                            bodyTextStyle
                                        }

                                        RunsTextBlockField(
                                            unitId = item.id,
                                            target = BlockFocusTarget.ListItem(block.id, item.id),
                                            runs = item.runs,
                                            controller = controller,
                                            textStyle = itemStyle,
                                            accentColor = accentColor,
                                            linkColor = linkColor,
                                            mutedColor = mutedColor,
                                            isDark = isDark,
                                            readOnly = readOnly,
                                            placeholder = if (itemIdx == 0 && BlockDocumentCodec.runsPlainText(item.runs).isEmpty()) {
                                                strings.checklistItemHint
                                            } else null,
                                            searchQuery = searchQuery,
                                            activeMatchIndex = activeMatchIndex,
                                            context = context,
                                            singleParagraphSplitOnEnter = true,
                                            onSmartPasteDetected = onSmartPasteDetected,
                                            onRunsChanged = { nextRuns ->
                                                val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                                if (bIdx >= 0) {
                                                    val mutable = doc.blocks.toMutableList()
                                                    val nextItems = block.items.map {
                                                        if (it.id == item.id) it.copy(runs = nextRuns) else it
                                                    }
                                                    mutable[bIdx] = block.copy(items = nextItems)
                                                    controller.updateDocument(doc.copy(blocks = mutable))
                                                }
                                            },
                                            onSplitBlockAt = { beforeRuns, afterRuns ->
                                                val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                                if (bIdx >= 0) {
                                                    val mutable = doc.blocks.toMutableList()
                                                    val beforeEmpty = BlockDocumentCodec.runsPlainText(beforeRuns).isBlank()
                                                    val afterEmpty = BlockDocumentCodec.runsPlainText(afterRuns).isBlank()
                                                    if (beforeEmpty && afterEmpty && block.items.size > 1 && itemIdx == block.items.lastIndex) {
                                                        val trimmedItems = block.items.dropLast(1)
                                                        mutable[bIdx] = block.copy(items = trimmedItems)
                                                        val newPara = ParagraphBlock()
                                                        mutable.add(bIdx + 1, newPara)
                                                        controller.pendingFocusId = newPara.id
                                                    } else {
                                                        val nextItem = ListItemData(indent = item.indent, checked = false, runs = afterRuns)
                                                        val nextList = block.items.toMutableList()
                                                        nextList[itemIdx] = item.copy(runs = beforeRuns)
                                                        nextList.add(itemIdx + 1, nextItem)
                                                        mutable[bIdx] = block.copy(items = nextList)
                                                        controller.pendingFocusId = nextItem.id
                                                    }
                                                    controller.updateDocument(doc.copy(blocks = mutable))
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        is TableBlock -> {
                            val headerBg = if (isDark) {
                                Color(0xFF2B2E33)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                            }
                            val gridBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .border(1.dp, gridBorderColor, RoundedCornerShape(6.dp))
                                    ) {
                                        block.rows.forEachIndexed { rowIdx, row ->
                                            val isHeaderRow = row.isHeader || rowIdx == 0
                                            Row(
                                                modifier = Modifier
                                                    .height(IntrinsicSize.Min)
                                                    .background(if (isHeaderRow) headerBg else Color.Transparent)
                                            ) {
                                                row.cells.forEachIndexed { colIdx, cell ->
                                                    val cellStyle = bodyTextStyle.copy(
                                                        fontSize = (bodyTextStyle.fontSize.value - 1.5f).coerceAtLeast(13f).sp,
                                                        fontWeight = if (isHeaderRow) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .width(126.dp)
                                                            .fillMaxHeight()
                                                            .padding(horizontal = 9.dp, vertical = 8.dp),
                                                        contentAlignment = Alignment.CenterStart
                                                    ) {
                                                        RunsTextBlockField(
                                                            unitId = cell.id,
                                                            target = BlockFocusTarget.TableCell(block.id, row.id, cell.id),
                                                            runs = cell.runs,
                                                            controller = controller,
                                                            textStyle = cellStyle,
                                                            accentColor = accentColor,
                                                            linkColor = linkColor,
                                                            mutedColor = mutedColor,
                                                            isDark = isDark,
                                                            readOnly = readOnly,
                                                            placeholder = if (isHeaderRow && colIdx == 0) "…" else null,
                                                            searchQuery = searchQuery,
                                                            activeMatchIndex = activeMatchIndex,
                                                            context = context,
                                                            onSmartPasteDetected = onSmartPasteDetected,
                                                            onRunsChanged = { nextRuns ->
                                                                val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                                                if (bIdx >= 0) {
                                                                    val mutable = doc.blocks.toMutableList()
                                                                    val nextRows = block.rows.map { r ->
                                                                        if (r.id == row.id) {
                                                                            r.copy(
                                                                                cells = r.cells.map { c ->
                                                                                    if (c.id == cell.id) c.copy(runs = nextRuns) else c
                                                                                }
                                                                            )
                                                                        } else r
                                                                    }
                                                                    mutable[bIdx] = block.copy(rows = nextRows)
                                                                    controller.updateDocument(doc.copy(blocks = mutable))
                                                                }
                                                            },
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                    if (colIdx < row.cells.lastIndex) {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(1.dp)
                                                                .fillMaxHeight()
                                                                .background(gridBorderColor)
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowIdx < block.rows.lastIndex) {
                                                HorizontalDivider(color = gridBorderColor, thickness = 1.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is QuoteBlock -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (block.indent.coerceIn(0, 4) * 20).dp)
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(accentColor)
                                )
                                RunsTextBlockField(
                                    unitId = block.id,
                                    target = BlockFocusTarget.BlockText(block.id),
                                    runs = block.runs,
                                    controller = controller,
                                    textStyle = bodyTextStyle.copy(
                                        color = mutedColor,
                                        fontStyle = FontStyle.Italic
                                    ),
                                    accentColor = accentColor,
                                    linkColor = linkColor,
                                    mutedColor = mutedColor,
                                    isDark = isDark,
                                    readOnly = readOnly,
                                    placeholder = "Citation…",
                                    searchQuery = searchQuery,
                                    activeMatchIndex = activeMatchIndex,
                                    context = context,
                                    onSmartPasteDetected = onSmartPasteDetected,
                                    onRunsChanged = { nextRuns ->
                                        val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                        if (bIdx >= 0) {
                                            val mutable = doc.blocks.toMutableList()
                                            mutable[bIdx] = block.copy(runs = nextRuns)
                                            controller.updateDocument(doc.copy(blocks = mutable))
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        is CalloutBlock -> {
                            val (toneColor, toneIcon, toneLabel) = when (block.tone) {
                                CalloutTone.INFO -> Triple(MaterialTheme.colorScheme.primary, Icons.Default.Info, strings.calloutInfoLabel)
                                CalloutTone.WARNING -> Triple(MaterialTheme.colorScheme.error, Icons.Default.WarningAmber, strings.calloutWarningLabel)
                                CalloutTone.TIP -> Triple(MaterialTheme.colorScheme.tertiary, Icons.Default.Lightbulb, strings.calloutTipLabel)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = toneColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                                border = BorderStroke(1.dp, toneColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (!readOnly) {
                                                val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                                if (bIdx >= 0) {
                                                    val nextTone = when (block.tone) {
                                                        CalloutTone.INFO -> CalloutTone.TIP
                                                        CalloutTone.TIP -> CalloutTone.WARNING
                                                        CalloutTone.WARNING -> CalloutTone.INFO
                                                    }
                                                    val mutable = doc.blocks.toMutableList()
                                                    mutable[bIdx] = block.copy(tone = nextTone)
                                                    controller.updateDocument(doc.copy(blocks = mutable))
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = toneIcon,
                                            contentDescription = toneLabel,
                                            tint = toneColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    RunsTextBlockField(
                                        unitId = block.id,
                                        target = BlockFocusTarget.BlockText(block.id),
                                        runs = block.runs,
                                        controller = controller,
                                        textStyle = bodyTextStyle,
                                        accentColor = accentColor,
                                        linkColor = linkColor,
                                        mutedColor = mutedColor,
                                        isDark = isDark,
                                        readOnly = readOnly,
                                        placeholder = "$toneLabel…",
                                        searchQuery = searchQuery,
                                        activeMatchIndex = activeMatchIndex,
                                        context = context,
                                        onSmartPasteDetected = onSmartPasteDetected,
                                        onRunsChanged = { nextRuns ->
                                            val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                            if (bIdx >= 0) {
                                                val mutable = doc.blocks.toMutableList()
                                                mutable[bIdx] = block.copy(runs = nextRuns)
                                                controller.updateDocument(doc.copy(blocks = mutable))
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(top = 8.dp, end = 4.dp)
                                    )
                                }
                            }
                        }

                        is CodeBlock -> {
                            var lang by remember(block.id, block.language) { mutableStateOf(block.language) }
                            var codeVal by remember(block.id, block.code) { mutableStateOf(block.code) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .onFocusChanged {
                                        if (it.hasFocus) {
                                            controller.clearTextHandlersForNonText(BlockFocusTarget.MediaOrAtomic(block.id))
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    BasicTextField(
                                        value = lang,
                                        onValueChange = { next ->
                                            if (!readOnly) {
                                                lang = next
                                                val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                                if (bIdx >= 0) {
                                                    val mutable = doc.blocks.toMutableList()
                                                    mutable[bIdx] = block.copy(language = next)
                                                    controller.updateDocument(doc.copy(blocks = mutable))
                                                }
                                            }
                                        },
                                        readOnly = readOnly,
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = mutedColor
                                        ),
                                        cursorBrush = SolidColor(accentColor),
                                        decorationBox = { inner ->
                                            if (lang.isEmpty()) {
                                                Text(
                                                    text = strings.codeBlockLabel,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 11.sp,
                                                    color = mutedColor.copy(alpha = 0.6f)
                                                )
                                            }
                                            inner()
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!readOnly) {
                                        IconButton(
                                            onClick = { controller.deleteBlock(block.id) },
                                            modifier = Modifier.testTag("code_delete_${block.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = strings.deleteBlock,
                                                tint = mutedColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                BasicTextField(
                                    value = codeVal,
                                    onValueChange = { next ->
                                        if (!readOnly) {
                                            codeVal = next
                                            val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                            if (bIdx >= 0) {
                                                val mutable = doc.blocks.toMutableList()
                                                mutable[bIdx] = block.copy(code = next)
                                                controller.updateDocument(doc.copy(blocks = mutable))
                                            }
                                        }
                                    },
                                    readOnly = readOnly,
                                    textStyle = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(accentColor),
                                    decorationBox = { inner ->
                                        if (codeVal.isEmpty()) {
                                            Text(
                                                text = "// code…",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 13.sp,
                                                color = mutedColor.copy(alpha = 0.5f)
                                            )
                                        }
                                        inner()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                        .heightIn(min = 38.dp)
                                )
                            }
                        }

                        is DividerBlock -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable(enabled = !readOnly) {
                                        controller.clearTextHandlersForNonText(BlockFocusTarget.MediaOrAtomic(block.id))
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(
                                    color = if (isBlockFocused) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    thickness = if (isBlockFocused) 2.dp else 1.dp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isBlockFocused && !readOnly) {
                                    IconButton(
                                        onClick = { controller.deleteBlock(block.id) },
                                        modifier = Modifier.testTag("divider_delete_${block.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = strings.deleteBlock,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        is ImageBlock -> {
                            val att = attachments.firstOrNull {
                                it.id == block.attachmentId || it.filename == block.filename || it.storageFilename() == block.filename
                            }
                            if (att != null) {
                                val effectiveAtt = att.copy(displayWidthPercent = block.displayWidthPercent.coerceIn(25, 100))
                                InlineNoteImageBlock(
                                    attachment = effectiveAtt,
                                    imageAttachmentManager = imageAttachmentManager,
                                    vaultKey = vaultKey,
                                    readOnly = readOnly,
                                    isSelected = selectedImageId == effectiveAtt.id,
                                    onSelect = {
                                        onSelectImage(effectiveAtt.id)
                                        controller.clearTextHandlersForNonText(BlockFocusTarget.MediaOrAtomic(block.id))
                                    },
                                    onOpenViewer = { onOpenImageViewer(effectiveAtt) },
                                    onResize = { pct ->
                                        val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                        if (bIdx >= 0) {
                                            val mutable = doc.blocks.toMutableList()
                                            mutable[bIdx] = block.copy(displayWidthPercent = pct)
                                            controller.updateDocument(doc.copy(blocks = mutable))
                                        }
                                        onResizeImage(effectiveAtt.id, pct)
                                    },
                                    onShiftDown = {
                                        val p = ParagraphBlock()
                                        controller.insertBlockAfterFocus(p, focusId = p.id)
                                    },
                                    onDelete = {
                                        onSelectImage(null)
                                        onRemoveAttachment(effectiveAtt.id)
                                    },
                                    onCopy = { onCopyImage(effectiveAtt) },
                                    onCut = { onCutImage(effectiveAtt) },
                                    onPasteClipboard = onPasteImage
                                )
                            }
                        }

                        is AudioBlock -> {
                            val att = attachments.firstOrNull {
                                it.id == block.attachmentId || it.filename == block.filename || it.storageFilename() == block.filename
                            }
                            AudioBlockCard(
                                audioBlock = block,
                                attachment = att,
                                imageAttachmentManager = imageAttachmentManager,
                                vaultKey = vaultKey,
                                readOnly = readOnly,
                                isFocused = isBlockFocused,
                                onFocus = {
                                    controller.clearTextHandlersForNonText(BlockFocusTarget.MediaOrAtomic(block.id))
                                },
                                onTitleChange = { nextTitle ->
                                    val bIdx = doc.blocks.indexOfFirst { it.id == block.id }
                                    if (bIdx >= 0) {
                                        val mutable = doc.blocks.toMutableList()
                                        mutable[bIdx] = block.copy(title = nextTitle)
                                        controller.updateDocument(doc.copy(blocks = mutable))
                                    }
                                },
                                onShare = att?.let { a -> onShareAudio?.let { cb -> { cb(a) } } },
                                onDelete = if (!readOnly) {
                                    {
                                        if (att != null) {
                                            onRemoveAttachment(att.id)
                                        } else {
                                            controller.deleteBlock(block.id)
                                        }
                                    }
                                } else null
                            )
                        }

                        is DrawingBlock -> {
                            val att = attachments.firstOrNull {
                                it.id == block.attachmentId ||
                                    it.filename == block.previewFilename ||
                                    it.storageFilename() == block.previewFilename ||
                                    (block.drawingFilename.isNotBlank() &&
                                        (it.companionFilename == block.drawingFilename ||
                                            it.companionStorageFilename() == block.drawingFilename))
                            }
                            DrawingBlockCard(
                                drawingBlock = block,
                                attachment = att,
                                imageAttachmentManager = imageAttachmentManager,
                                vaultKey = vaultKey,
                                readOnly = readOnly,
                                isFocused = isBlockFocused,
                                onEdit = if (!readOnly && onEditDrawing != null) {
                                    {
                                        controller.clearTextHandlersForNonText(BlockFocusTarget.MediaOrAtomic(block.id))
                                        onEditDrawing(block, att)
                                    }
                                } else null,
                                onOpenViewer = att?.let { a -> onOpenDrawingViewer?.let { cb -> { cb(a) } } },
                                onDelete = if (!readOnly) {
                                    {
                                        if (att != null) {
                                            onRemoveAttachment(att.id)
                                        } else {
                                            controller.deleteBlock(block.id)
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunsTextBlockField(
    unitId: String,
    target: BlockFocusTarget,
    runs: List<TextRun>,
    controller: BlockEditorController,
    textStyle: TextStyle,
    accentColor: Color,
    linkColor: Color,
    mutedColor: Color,
    isDark: Boolean,
    readOnly: Boolean,
    placeholder: String?,
    searchQuery: String,
    activeMatchIndex: Int,
    context: Context,
    singleParagraphSplitOnEnter: Boolean = false,
    onSmartPasteDetected: (SmartPasteResult) -> Unit,
    onRunsChanged: (List<TextRun>) -> Unit,
    onSplitBlockAt: ((List<TextRun>, List<TextRun>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val initialPair = remember(unitId) { BlockDocumentCodec.runsToRichSpans(runs) }
    var fieldValue by remember(unitId) { mutableStateOf(TextFieldValue(initialPair.first)) }
    var spans by remember(unitId) { mutableStateOf(initialPair.second) }
    var isFocused by remember(unitId) { mutableStateOf(false) }
    var lastLocalText by remember(unitId) { mutableStateOf(initialPair.first) }
    var lastLocalRuns by remember(unitId) { mutableStateOf(runs) }
    val focusRequester = remember(unitId) { FocusRequester() }

    LaunchedEffect(controller.pendingFocusId, unitId) {
        if (controller.pendingFocusId == unitId) {
            controller.pendingFocusId = null
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Sync external edits (Undo/Redo/Markdown toggle/Sync) without clobbering active typing
    LaunchedEffect(runs) {
        if (runs != lastLocalRuns) {
            val (nextText, nextSpans) = BlockDocumentCodec.runsToRichSpans(runs)
            lastLocalRuns = runs
            lastLocalText = nextText
            spans = nextSpans
            val clampedStart = fieldValue.selection.start.coerceIn(0, nextText.length)
            val clampedEnd = fieldValue.selection.end.coerceIn(clampedStart, nextText.length)
            fieldValue = TextFieldValue(nextText, TextRange(clampedStart, clampedEnd))
            if (isFocused) {
                controller.registerFocusedTextHandlers(
                    target = target,
                    text = nextText,
                    selection = fieldValue.selection,
                    spans = nextSpans,
                    applyMutation = { mutate, fallback ->
                        val s = fieldValue.selection.min
                        val e = fieldValue.selection.max
                        if (e > s) {
                            val updatedSpans = mutate(spans, s, e)
                            spans = updatedSpans
                            val nextRuns = BlockDocumentCodec.richSpansToRuns(fieldValue.text, updatedSpans)
                            lastLocalRuns = nextRuns
                            onRunsChanged(nextRuns)
                            controller.activeStyle = RichSpanEngine.styleAt(updatedSpans, s, e)
                        } else {
                            controller.activeStyle = fallback(controller.activeStyle)
                        }
                    },
                    applyLink = { lbl, url ->
                        val linkDraft = controller.buildLinkDraft()
                        val res = LinkDetectorHelper.applyLinkEdit(
                            text = fieldValue.text,
                            spans = spans,
                            isMarkdown = false,
                            selectionStart = linkDraft.selectionStart,
                            selectionEnd = linkDraft.selectionEnd,
                            existingLink = linkDraft.existingLink,
                            labelInput = lbl,
                            urlInput = url
                        ) ?: return@registerFocusedTextHandlers
                        val (t, sp) = res
                        spans = sp
                        lastLocalText = t
                        val cursor = (linkDraft.selectionStart + lbl.trim().length).coerceIn(0, t.length)
                        fieldValue = TextFieldValue(t, TextRange(cursor))
                        val nr = BlockDocumentCodec.richSpansToRuns(t, sp)
                        lastLocalRuns = nr
                        onRunsChanged(nr)
                    },
                    removeLink = {
                        val existing = controller.activeLink ?: return@registerFocusedTextHandlers
                        val (t, sp) = LinkDetectorHelper.removeLink(fieldValue.text, spans, false, existing)
                        spans = sp
                        lastLocalText = t
                        fieldValue = fieldValue.copy(text = t)
                        val nr = BlockDocumentCodec.richSpansToRuns(t, sp)
                        lastLocalRuns = nr
                        onRunsChanged(nr)
                    },
                    applySmartPaste = { smart ->
                        if (smart is SmartPasteResult.SimpleRichPaste) {
                            val old = fieldValue.text
                            val s = fieldValue.selection.min
                            val e = fieldValue.selection.max
                            val nt = old.substring(0, s) + smart.plainText + old.substring(e)
                            val nsp = RichSpanEngine.replaceRangeWithFormatted(oldLength = old.length, existingSpans = spans, replaceStart = s, replaceEnd = e, insertedLength = smart.plainText.length, insertedSpans = smart.spans)
                            spans = nsp
                            lastLocalText = nt
                            fieldValue = TextFieldValue(nt, TextRange((s + smart.plainText.length).coerceIn(0, nt.length)))
                            val nr = BlockDocumentCodec.richSpansToRuns(nt, nsp)
                            lastLocalRuns = nr
                            onRunsChanged(nr)
                        }
                    },
                    insertSnippet = { snippet ->
                        val old = fieldValue.text
                        val s = fieldValue.selection.min
                        val e = fieldValue.selection.max
                        val nt = old.substring(0, s) + snippet + old.substring(e)
                        val nsp = RichSpanEngine.adjustSpansForTextChange(spans, old, nt, controller.activeStyle)
                        spans = nsp
                        lastLocalText = nt
                        fieldValue = TextFieldValue(nt, TextRange((s + snippet.length).coerceIn(0, nt.length)))
                        val nr = BlockDocumentCodec.richSpansToRuns(nt, nsp)
                        lastLocalRuns = nr
                        onRunsChanged(nr)
                    }
                )
            }
        }
    }

    fun pushHandlers(currentValue: TextFieldValue, currentSpans: List<RichSpan>) {
        controller.registerFocusedTextHandlers(
            target = target,
            text = currentValue.text,
            selection = currentValue.selection,
            spans = currentSpans,
            applyMutation = { mutate, fallback ->
                val s = currentValue.selection.min
                val e = currentValue.selection.max
                if (e > s) {
                    val updatedSpans = mutate(spans, s, e)
                    spans = updatedSpans
                    val nextRuns = BlockDocumentCodec.richSpansToRuns(fieldValue.text, updatedSpans)
                    lastLocalRuns = nextRuns
                    onRunsChanged(nextRuns)
                    controller.activeStyle = RichSpanEngine.styleAt(updatedSpans, s, e)
                } else {
                    controller.activeStyle = fallback(controller.activeStyle)
                }
            },
            applyLink = { lbl, url ->
                val linkDraft = controller.buildLinkDraft()
                val res = LinkDetectorHelper.applyLinkEdit(
                    text = fieldValue.text,
                    spans = spans,
                    isMarkdown = false,
                    selectionStart = linkDraft.selectionStart,
                    selectionEnd = linkDraft.selectionEnd,
                    existingLink = linkDraft.existingLink,
                    labelInput = lbl,
                    urlInput = url
                ) ?: return@registerFocusedTextHandlers
                val (t, sp) = res
                spans = sp
                lastLocalText = t
                val cursor = (linkDraft.selectionStart + lbl.trim().length).coerceIn(0, t.length)
                val nextVal = TextFieldValue(t, TextRange(cursor))
                fieldValue = nextVal
                val nr = BlockDocumentCodec.richSpansToRuns(t, sp)
                lastLocalRuns = nr
                onRunsChanged(nr)
                pushHandlers(nextVal, sp)
            },
            removeLink = {
                val existing = controller.activeLink ?: return@registerFocusedTextHandlers
                val (t, sp) = LinkDetectorHelper.removeLink(fieldValue.text, spans, false, existing)
                spans = sp
                lastLocalText = t
                val nextVal = fieldValue.copy(text = t)
                fieldValue = nextVal
                val nr = BlockDocumentCodec.richSpansToRuns(t, sp)
                lastLocalRuns = nr
                onRunsChanged(nr)
                pushHandlers(nextVal, sp)
            },
            applySmartPaste = { smart ->
                if (smart is SmartPasteResult.SimpleRichPaste) {
                    val old = fieldValue.text
                    val s = fieldValue.selection.min
                    val e = fieldValue.selection.max
                    val nt = old.substring(0, s) + smart.plainText + old.substring(e)
                    val nsp = RichSpanEngine.replaceRangeWithFormatted(
                        existingSpans = spans,
                        oldLength = old.length,
                        replaceStart = s,
                        replaceEnd = e,
                        insertedLength = smart.plainText.length,
                        insertedSpans = smart.spans
                    )
                    spans = nsp
                    lastLocalText = nt
                    val nextVal = TextFieldValue(nt, TextRange((s + smart.plainText.length).coerceIn(0, nt.length)))
                    fieldValue = nextVal
                    val nr = BlockDocumentCodec.richSpansToRuns(nt, nsp)
                    lastLocalRuns = nr
                    onRunsChanged(nr)
                    pushHandlers(nextVal, nsp)
                }
            },
            insertSnippet = { snippet ->
                val old = fieldValue.text
                val s = fieldValue.selection.min
                val e = fieldValue.selection.max
                val nt = old.substring(0, s) + snippet + old.substring(e)
                val nsp = RichSpanEngine.adjustSpansForTextChange(spans, old, nt, controller.activeStyle)
                spans = nsp
                lastLocalText = nt
                val nextVal = TextFieldValue(nt, TextRange((s + snippet.length).coerceIn(0, nt.length)))
                fieldValue = nextVal
                val nr = BlockDocumentCodec.richSpansToRuns(nt, nsp)
                lastLocalRuns = nr
                onRunsChanged(nr)
                pushHandlers(nextVal, nsp)
            }
        )
    }

    val visualTransformation = remember(spans, textStyle.fontSize, isDark, accentColor, linkColor, mutedColor, searchQuery, activeMatchIndex) {
        SimpleRichTextVisualTransformation(
            spans = spans,
            baseFontSize = textStyle.fontSize,
            isDark = isDark,
            accentColor = accentColor,
            linkColor = linkColor,
            mutedColor = mutedColor,
            searchQuery = searchQuery,
            activeMatchIndex = activeMatchIndex
        )
    }

    BasicTextField(
        value = fieldValue,
        onValueChange = { updated ->
            if (readOnly) return@BasicTextField
            val oldText = fieldValue.text
            val newText = updated.text

            // Handle Enter split for headings and list items cleanly
            if (singleParagraphSplitOnEnter && onSplitBlockAt != null && newText.length == oldText.length + 1) {
                val nlPos = updated.selection.start - 1
                if (nlPos in newText.indices && newText[nlPos] == '\n') {
                    val beforeText = newText.substring(0, nlPos)
                    val afterText = newText.substring(nlPos + 1)
                    val beforeSpans = spans.mapNotNull { sp ->
                        val s = sp.start.coerceIn(0, beforeText.length)
                        val e = sp.end.coerceIn(0, beforeText.length)
                        if (e > s) sp.copy(start = s, end = e) else null
                    }
                    val afterSpans = spans.mapNotNull { sp ->
                        val s = (sp.start - nlPos).coerceIn(0, afterText.length)
                        val e = (sp.end - nlPos).coerceIn(0, afterText.length)
                        if (e > s) sp.copy(start = s, end = e) else null
                    }
                    val beforeRuns = BlockDocumentCodec.richSpansToRuns(beforeText, beforeSpans)
                    val afterRuns = BlockDocumentCodec.richSpansToRuns(afterText, afterSpans)
                    lastLocalText = beforeText
                    lastLocalRuns = beforeRuns
                    spans = beforeSpans
                    fieldValue = TextFieldValue(beforeText, TextRange(beforeText.length))
                    onSplitBlockAt(beforeRuns, afterRuns)
                    return@BasicTextField
                }
            }

            // Detect native paste with multiple lines or smart formatted clipboard content
            if (oldText != newText) {
                val minLen = minOf(oldText.length, newText.length)
                var prefix = 0
                while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
                var suffix = 0
                while (suffix < (minLen - prefix) && oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]) {
                    suffix++
                }
                val editStart = prefix
                val editEnd = oldText.length - suffix
                val inserted = newText.substring(editStart, newText.length - suffix)
                if (inserted.length >= 2) {
                    val smart = SmartPasteHelper.tryMatchNativePaste(context, inserted, com.example.data.model.NoteType.MARKDOWN)
                    if (smart != null) {
                        if (smart is SmartPasteResult.SimpleRichPaste) {
                            val nextSpans = RichSpanEngine.replaceRangeWithFormatted(spans, oldText.length, editStart, editEnd, smart.plainText.length, smart.spans)
                            val nt = oldText.substring(0, editStart) + smart.plainText + oldText.substring(editEnd)
                            spans = nextSpans
                            lastLocalText = nt
                            val nv = TextFieldValue(nt, TextRange(editStart + smart.plainText.length))
                            fieldValue = nv
                            val nr = BlockDocumentCodec.richSpansToRuns(nt, nextSpans)
                            lastLocalRuns = nr
                            onRunsChanged(nr)
                            pushHandlers(nv, nextSpans)
                            onSmartPasteDetected(smart)
                            return@BasicTextField
                        }
                    }
                }
            }

            val nextSpans = if (oldText != newText) {
                RichSpanEngine.adjustSpansForTextChange(spans, oldText, newText, controller.activeStyle)
            } else {
                spans
            }
            spans = nextSpans
            fieldValue = updated
            if (oldText != newText) {
                lastLocalText = newText
                val nextRuns = BlockDocumentCodec.richSpansToRuns(newText, nextSpans)
                lastLocalRuns = nextRuns
                onRunsChanged(nextRuns)
            }
            if (isFocused) {
                pushHandlers(updated, nextSpans)
            }
        },
        readOnly = readOnly,
        textStyle = textStyle,
        visualTransformation = visualTransformation,
        cursorBrush = SolidColor(accentColor),
        decorationBox = { inner ->
            if (fieldValue.text.isEmpty() && !placeholder.isNullOrBlank()) {
                Text(
                    text = placeholder,
                    style = textStyle.copy(color = mutedColor.copy(alpha = 0.45f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            inner()
        },
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) {
                    pushHandlers(fieldValue, spans)
                }
            }
            .testTag("block_field_$unitId")
    )
}

@Composable
fun AudioBlockCard(
    audioBlock: AudioBlock,
    attachment: NoteAttachment?,
    imageAttachmentManager: ImageAttachmentManager?,
    vaultKey: SecretKey?,
    readOnly: Boolean,
    isFocused: Boolean = false,
    onFocus: (() -> Unit)? = null,
    onTitleChange: ((String) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    VoicePlayerCard(
        audioBlock = audioBlock,
        attachment = attachment,
        imageAttachmentManager = imageAttachmentManager,
        vaultKey = vaultKey,
        readOnly = readOnly,
        isFocused = isFocused,
        onFocus = onFocus,
        onTitleChange = onTitleChange,
        onShare = onShare,
        onDelete = onDelete,
        modifier = modifier
    )
}
