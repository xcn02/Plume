package com.example.ui.components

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.animation.animateColorAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.NoteAttachment
import javax.crypto.SecretKey
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.delay
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.QuoteBlock
import com.example.data.model.TableBlock
import com.example.data.model.TextRun
import com.example.features.drawing.DrawingBlockCard
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Surface

@Composable
fun PlumeDocumentRenderer(
    document: PlumeDocument,
    onToggleChecklistItem: (blockId: String, itemId: String) -> Unit,
    modifier: Modifier = Modifier,
    baseFontSizeSp: Float = 16f,
    isDark: Boolean = false,
    searchQuery: String = "",
    attachments: List<NoteAttachment> = emptyList(),
    imageAttachmentManager: ImageAttachmentManager? = null,
    vaultKey: SecretKey? = null,
    onClickAttachment: ((Int) -> Unit)? = null,
    knownNoteIds: Set<String>? = null,
    onOpenInternalLink: ((ParsedInternalLink) -> Unit)? = null,
    highlightedBlockId: String? = null,
    onHeadingPositioned: ((blockId: String, yInRenderer: Float) -> Unit)? = null,
    onCopySectionLink: ((HeadingAnchor) -> Unit)? = null
) {
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val bodyColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val handleUrl: (String) -> Unit = { url ->
        val internal = InternalLinkHelper.parseLink(url)
        if (internal != null && onOpenInternalLink != null) {
            onOpenInternalLink(internal)
        } else {
            runCatching { uriHandler.openUri(url) }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        document.blocks.forEachIndexed { idx, block ->
            when (block) {
                is ParagraphBlock -> {
                    val text = BlockDocumentCodec.runsPlainText(block.runs)
                    if (text.isNotBlank()) {
                        val (plain, spans) = BlockDocumentCodec.runsToRichSpans(block.runs)
                        InlineRichSimpleText(
                            line = plain,
                            spans = spans,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                lineHeight = (baseFontSizeSp + 8f).sp,
                                color = bodyColor
                            ),
                            baseFontSizeSp = baseFontSizeSp,
                            isDark = isDark,
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            knownNoteIds = knownNoteIds,
                            searchQuery = searchQuery,
                            onOpenUrl = handleUrl
                        )
                    }
                }

                is HeadingBlock -> {
                    val text = BlockDocumentCodec.runsPlainText(block.runs)
                    val (plain, spans) = BlockDocumentCodec.runsToRichSpans(block.runs)
                    val lvl = block.level.coerceIn(1, 6)
                    val style = when (lvl) {
                        1 -> MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily, fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.headlineSmall.copy(fontFamily = FrauncesFontFamily, fontWeight = FontWeight.Bold)
                        3 -> MaterialTheme.typography.titleLarge.copy(fontFamily = FrauncesFontFamily, fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.titleMedium.copy(fontFamily = FrauncesFontFamily, fontWeight = FontWeight.SemiBold)
                    }
                    val isTarget = highlightedBlockId == block.id
                    val sectionBg by animateColorAsState(
                        targetValue = if (isTarget) primaryColor.copy(alpha = 0.16f) else Color.Transparent,
                        label = "doc_heading_flash_${block.id}"
                    )
                    val anchor = HeadingAnchor(
                        blockId = block.id,
                        level = lvl,
                        text = text,
                        slug = InternalLinkHelper.slugify(text),
                        blockIndex = idx
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(sectionBg)
                            .onGloballyPositioned { coords ->
                                onHeadingPositioned?.invoke(block.id, coords.positionInParent().y)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InlineRichSimpleText(
                            line = plain,
                            spans = spans,
                            style = style.copy(color = bodyColor),
                            baseFontSizeSp = style.fontSize.value.takeIf { it > 0f } ?: baseFontSizeSp,
                            isDark = isDark,
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            knownNoteIds = knownNoteIds,
                            searchQuery = searchQuery,
                            onOpenUrl = handleUrl,
                            modifier = Modifier.weight(1f)
                        )
                        if (onCopySectionLink != null) {
                            IconButton(onClick = { onCopySectionLink(anchor) }) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = "Copier le lien de section",
                                    tint = mutedColor.copy(alpha = 0.55f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                is ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val (plain, spans) = BlockDocumentCodec.runsToRichSpans(item.runs)
                            val indentDp = (item.indent.coerceIn(0, 4) * 18).dp
                            when (block.style) {
                                BlockListStyle.CHECKLIST -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = indentDp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onToggleChecklistItem(block.id, item.id) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (item.checked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                            contentDescription = if (item.checked) "Coché" else "À faire",
                                            tint = if (item.checked) primaryColor else mutedColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        InlineRichSimpleText(
                                            line = plain,
                                            spans = spans,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = baseFontSizeSp.sp,
                                                color = if (item.checked) mutedColor else bodyColor,
                                                textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            baseFontSizeSp = baseFontSizeSp,
                                            isDark = isDark,
                                            linkColor = primaryColor,
                                            brokenLinkColor = errorColor,
                                            knownNoteIds = knownNoteIds,
                                            searchQuery = searchQuery,
                                            onOpenUrl = handleUrl
                                        )
                                    }
                                }
                                BlockListStyle.ORDERED -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = (6 + indentDp.value.toInt()).dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "${itemIdx + 1}.",
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = baseFontSizeSp.sp,
                                                color = primaryColor,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                        InlineRichSimpleText(
                                            line = plain,
                                            spans = spans,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = baseFontSizeSp.sp,
                                                color = bodyColor
                                            ),
                                            baseFontSizeSp = baseFontSizeSp,
                                            isDark = isDark,
                                            linkColor = primaryColor,
                                            brokenLinkColor = errorColor,
                                            knownNoteIds = knownNoteIds,
                                            searchQuery = searchQuery,
                                            onOpenUrl = handleUrl
                                        )
                                    }
                                }
                                BlockListStyle.BULLET -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = (6 + indentDp.value.toInt()).dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = if (item.indent > 0) "◦" else "•",
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = baseFontSizeSp.sp,
                                                color = primaryColor,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.padding(end = 10.dp)
                                        )
                                        InlineRichSimpleText(
                                            line = plain,
                                            spans = spans,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = baseFontSizeSp.sp,
                                                color = bodyColor
                                            ),
                                            baseFontSizeSp = baseFontSizeSp,
                                            isDark = isDark,
                                            linkColor = primaryColor,
                                            brokenLinkColor = errorColor,
                                            knownNoteIds = knownNoteIds,
                                            searchQuery = searchQuery,
                                            onOpenUrl = handleUrl
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is TableBlock -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    ) {
                        block.rows.forEachIndexed { rowIndex, row ->
                            val isHeader = row.isHeader || rowIndex == 0
                            Row(
                                modifier = Modifier
                                    .height(IntrinsicSize.Min)
                                    .background(
                                        if (isHeader) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                        else Color.Transparent
                                    )
                            ) {
                                row.cells.forEachIndexed { cellIdx, cell ->
                                    val (plain, spans) = BlockDocumentCodec.runsToRichSpans(cell.runs)
                                    Box(
                                        modifier = Modifier
                                            .width(128.dp)
                                            .fillMaxHeight()
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        InlineRichSimpleText(
                                            line = plain,
                                            spans = spans,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                                color = bodyColor
                                            ),
                                            baseFontSizeSp = (baseFontSizeSp - 2f).coerceAtLeast(12f),
                                            isDark = isDark,
                                            linkColor = primaryColor,
                                            brokenLinkColor = errorColor,
                                            knownNoteIds = knownNoteIds,
                                            searchQuery = searchQuery,
                                            onOpenUrl = handleUrl
                                        )
                                    }
                                    if (cellIdx < row.cells.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .fillMaxHeight()
                                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                        )
                                    }
                                }
                            }
                            if (rowIndex < block.rows.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            }
                        }
                    }
                }

                is QuoteBlock -> {
                    val (plain, spans) = BlockDocumentCodec.runsToRichSpans(block.runs)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .background(primaryColor)
                        )
                        InlineRichSimpleText(
                            line = plain,
                            spans = spans,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = mutedColor,
                                fontStyle = FontStyle.Italic
                            ),
                            baseFontSizeSp = baseFontSizeSp,
                            isDark = isDark,
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            knownNoteIds = knownNoteIds,
                            searchQuery = searchQuery,
                            onOpenUrl = handleUrl,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                is CalloutBlock -> {
                    val (plain, spans) = BlockDocumentCodec.runsToRichSpans(block.runs)
                    val (toneColor, toneIcon) = when (block.tone) {
                        CalloutTone.INFO -> MaterialTheme.colorScheme.primary to Icons.Default.Info
                        CalloutTone.WARNING -> MaterialTheme.colorScheme.error to Icons.Default.WarningAmber
                        CalloutTone.TIP -> MaterialTheme.colorScheme.tertiary to Icons.Default.Lightbulb
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = toneColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, toneColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = toneIcon,
                                contentDescription = null,
                                tint = toneColor,
                                modifier = Modifier.size(20.dp)
                            )
                            InlineRichSimpleText(
                                line = plain,
                                spans = spans,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = baseFontSizeSp.sp,
                                    color = bodyColor
                                ),
                                baseFontSizeSp = baseFontSizeSp,
                                isDark = isDark,
                                linkColor = primaryColor,
                                brokenLinkColor = errorColor,
                                knownNoteIds = knownNoteIds,
                                searchQuery = searchQuery,
                                onOpenUrl = handleUrl,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is CodeBlock -> {
                    var copied by remember(block.code) { mutableStateOf(false) }
                    LaunchedEffect(copied) {
                        if (copied) {
                            delay(1500)
                            copied = false
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = block.language.ifBlank { "code" },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = mutedColor
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(block.code))
                                    copied = true
                                }
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = if (copied) "Code copié" else "Copier le code",
                                    tint = if (copied) primaryColor else mutedColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = highlightSearchInPlainText(block.code, searchQuery, isDark),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = bodyColor
                            )
                        }
                    }
                }

                is DividerBlock -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                }

                is ImageBlock -> {
                    val matchIdx = attachments.indexOfFirst {
                        it.id == block.attachmentId || it.filename == block.filename || it.storageFilename() == block.filename
                    }
                    if (matchIdx >= 0 && imageAttachmentManager != null) {
                        val att = attachments[matchIdx]
                        val widthFrac = (block.displayWidthPercent.coerceIn(25, 100) / 100f)
                        val aspect = if (att.width > 0 && att.height > 0) {
                            (att.width.toFloat() / att.height.toFloat()).coerceIn(0.55f, 2.4f)
                        } else 1.33f
                        AttachmentThumbnailImage(
                            attachment = att,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            maxDecodePx = 1400,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(widthFrac)
                                .heightIn(min = 64.dp, max = 400.dp)
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = onClickAttachment != null) {
                                    onClickAttachment?.invoke(matchIdx)
                                }
                        )
                    } else if (block.caption.isNotBlank()) {
                        Text(
                            text = "[${block.caption}]",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedColor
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
                        readOnly = true
                    )
                }

                is DrawingBlock -> {
                    val matchIdx = attachments.indexOfFirst {
                        it.id == block.attachmentId ||
                            it.filename == block.previewFilename ||
                            it.storageFilename() == block.previewFilename ||
                            (block.drawingFilename.isNotBlank() &&
                                (it.companionFilename == block.drawingFilename ||
                                    it.companionStorageFilename() == block.drawingFilename))
                    }
                    val att = if (matchIdx >= 0) attachments[matchIdx] else null
                    DrawingBlockCard(
                        drawingBlock = block,
                        attachment = att,
                        imageAttachmentManager = imageAttachmentManager,
                        vaultKey = vaultKey,
                        readOnly = true,
                        onOpenViewer = if (matchIdx >= 0 && onClickAttachment != null) {
                            { onClickAttachment.invoke(matchIdx) }
                        } else null
                    )
                }
            }
        }
    }
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class BlockQuote(val text: String) : MdBlock
    data class CheckItem(val lineIndex: Int, val checked: Boolean, val text: String, val indentLevel: Int = 0) : MdBlock
    data class BulletItem(val text: String, val indentLevel: Int = 0) : MdBlock
    data class NumberedItem(val number: String, val text: String, val indentLevel: Int = 0) : MdBlock
    data class TableBlock(val rows: List<List<String>>) : MdBlock
    data class ImageRef(val alt: String, val path: String) : MdBlock
    data object Divider : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

@Suppress("DEPRECATION")
@Composable
fun MarkdownRenderer(
    markdown: String,
    onToggleCheckbox: (Int) -> Unit,
    modifier: Modifier = Modifier,
    richSpans: List<RichSpan> = emptyList(),
    baseFontSizeSp: Float = 16f,
    isDark: Boolean = false,
    searchQuery: String = "",
    attachments: List<NoteAttachment> = emptyList(),
    imageAttachmentManager: ImageAttachmentManager? = null,
    vaultKey: SecretKey? = null,
    onClickAttachment: ((Int) -> Unit)? = null,
    knownNoteIds: Set<String>? = null,
    onOpenInternalLink: ((ParsedInternalLink) -> Unit)? = null,
    highlightedSectionSlug: String? = null,
    onHeadingPositioned: ((slug: String, yInRenderer: Float) -> Unit)? = null,
    onCopySectionLink: ((HeadingAnchor) -> Unit)? = null
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val markdownHeadings = remember(markdown) { InternalLinkHelper.extractHeadings(markdown) }
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val highlightBg = MaterialTheme.colorScheme.tertiaryContainer
    val bodyColor = MaterialTheme.colorScheme.onSurface

    val handleUrl: (String) -> Unit = { url ->
        val internal = InternalLinkHelper.parseLink(url)
        if (internal != null && onOpenInternalLink != null) {
            onOpenInternalLink(internal)
        } else {
            runCatching { uriHandler.openUri(url) }
        }
    }

    // If the note has Simple-mode RichSpans, render line-by-line preserving exact character offsets for spans
    if (richSpans.isNotEmpty()) {
        val lines = remember(markdown) { markdown.lines() }
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            var charOffset = 0
            lines.forEachIndexed { lineIdx, line ->
                val lineStart = charOffset
                val lineEnd = charOffset + line.length
                val lineSpans = richSpans.mapNotNull { span ->
                    val s = maxOf(span.start, lineStart) - lineStart
                    val e = minOf(span.end, lineEnd) - lineStart
                    if (e > s) span.copy(start = s, end = e) else null
                }
                val trimmed = line.trimStart()
                val imgMatch = InlineNoteMediaHelper.imageMarkerLineRegex.matchEntire(trimmed.trim())
                val matchedAttIdx = if (imgMatch != null && imageAttachmentManager != null) {
                    val targetName = imgMatch.groupValues[3]
                    attachments.indexOfFirst {
                        it.filename == targetName || it.storageFilename() == targetName
                    }
                } else -1
                when {
                    matchedAttIdx >= 0 && imageAttachmentManager != null -> {
                        val att = attachments[matchedAttIdx]
                        val widthFrac = (att.displayWidthPercent.coerceIn(25, 100) / 100f)
                        val aspect = if (att.width > 0 && att.height > 0) {
                            (att.width.toFloat() / att.height.toFloat()).coerceIn(0.55f, 2.4f)
                        } else 1.33f
                        AttachmentThumbnailImage(
                            attachment = att,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            maxDecodePx = 1400,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(widthFrac)
                                .heightIn(min = 64.dp, max = 400.dp)
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = onClickAttachment != null) {
                                    onClickAttachment?.invoke(matchedAttIdx)
                                }
                        )
                    }
                    trimmed == "──────────" || trimmed == "---" -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    }
                    trimmed.startsWith("☐ ") || trimmed.startsWith("☑ ") -> {
                        val checked = trimmed.startsWith("☑ ")
                        val prefixLen = line.indexOf(trimmed.first()) + 2
                        val itemSpans = lineSpans.mapNotNull { sp ->
                            val s = (sp.start - prefixLen).coerceAtLeast(0)
                            val e = (sp.end - prefixLen).coerceAtLeast(0)
                            if (e > s) sp.copy(start = s, end = e) else null
                        }
                        val itemText = line.drop(prefixLen)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleCheckbox(lineIdx) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (checked) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            InlineRichSimpleText(
                                line = itemText,
                                spans = itemSpans,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = baseFontSizeSp.sp,
                                    color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else bodyColor,
                                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                baseFontSizeSp = baseFontSizeSp,
                                isDark = isDark,
                                linkColor = primaryColor,
                                brokenLinkColor = errorColor,
                                knownNoteIds = knownNoteIds,
                                searchQuery = searchQuery,
                                onOpenUrl = handleUrl
                            )
                        }
                    }
                    else -> {
                        InlineRichSimpleText(
                            line = line,
                            spans = lineSpans,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                lineHeight = (baseFontSizeSp + 8f).sp,
                                color = bodyColor
                            ),
                            baseFontSizeSp = baseFontSizeSp,
                            isDark = isDark,
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            knownNoteIds = knownNoteIds,
                            searchQuery = searchQuery,
                            onOpenUrl = handleUrl
                        )
                    }
                }
                charOffset = lineEnd + 1
            }
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        var headingCursor = 0
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val headingAnchor = markdownHeadings.getOrNull(headingCursor++)
                        ?: HeadingAnchor(
                            blockId = InternalLinkHelper.slugify(block.text),
                            level = block.level,
                            text = block.text,
                            slug = InternalLinkHelper.slugify(block.text),
                            blockIndex = headingCursor
                        )
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily)
                        2 -> MaterialTheme.typography.headlineSmall.copy(fontFamily = FrauncesFontFamily)
                        else -> MaterialTheme.typography.titleLarge
                    }
                    val isTarget = highlightedSectionSlug == headingAnchor.slug
                    val sectionBg by animateColorAsState(
                        targetValue = if (isTarget) primaryColor.copy(alpha = 0.16f) else Color.Transparent,
                        label = "md_section_flash"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(sectionBg)
                            .onGloballyPositioned { coords ->
                                onHeadingPositioned?.invoke(headingAnchor.slug, coords.positionInParent().y)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InlineMarkdownText(
                            raw = block.text,
                            style = style.copy(color = bodyColor),
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            codeBg = codeBg,
                            highlightBg = highlightBg,
                            isDark = isDark,
                            baseFontSizeSp = style.fontSize.value.takeIf { it > 0f } ?: baseFontSizeSp,
                            searchQuery = searchQuery,
                            knownNoteIds = knownNoteIds,
                            onOpenUrl = handleUrl,
                            modifier = Modifier.weight(1f)
                        )
                        if (onCopySectionLink != null) {
                            IconButton(onClick = { onCopySectionLink(headingAnchor) }) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = "Copier le lien de section",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                is MdBlock.CodeBlock -> {
                    var copied by remember(block.code) { mutableStateOf(false) }
                    LaunchedEffect(copied) {
                        if (copied) {
                            delay(1500)
                            copied = false
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                RoundedCornerShape(12.dp)
                            )
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = block.language.ifBlank { "code" },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(block.code))
                                    copied = true
                                }
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = if (copied) "Code copié" else "Copier le code",
                                    tint = if (copied) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = highlightSearchInPlainText(block.code, searchQuery, isDark),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is MdBlock.TableBlock -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        block.rows.forEachIndexed { rowIndex, cells ->
                            val isHeader = rowIndex == 0
                            Row(
                                modifier = Modifier
                                    .background(
                                        if (isHeader) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                        else Color.Transparent
                                    )
                            ) {
                                cells.forEach { cell ->
                                    InlineMarkdownText(
                                        raw = cell.trim().replace("\\|", "|"),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                            color = bodyColor
                                        ),
                                        linkColor = primaryColor,
                                        brokenLinkColor = errorColor,
                                        codeBg = codeBg,
                                        highlightBg = highlightBg,
                                        isDark = isDark,
                                        baseFontSizeSp = (baseFontSizeSp - 2f).coerceAtLeast(12f),
                                        searchQuery = searchQuery,
                                        knownNoteIds = knownNoteIds,
                                        onOpenUrl = handleUrl,
                                        modifier = Modifier
                                            .width(136.dp)
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            if (rowIndex < block.rows.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            }
                        }
                    }
                }

                is MdBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .background(primaryColor)
                        )
                        InlineMarkdownText(
                            raw = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontStyle = FontStyle.Italic
                            ),
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            codeBg = codeBg,
                            highlightBg = highlightBg,
                            isDark = isDark,
                            baseFontSizeSp = baseFontSizeSp,
                            searchQuery = searchQuery,
                            knownNoteIds = knownNoteIds,
                            onOpenUrl = handleUrl,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                is MdBlock.CheckItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 18).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleCheckbox(block.lineIndex) }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (block.checked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = if (block.checked) "Coché" else "À faire",
                            tint = if (block.checked) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        InlineMarkdownText(
                            raw = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = if (block.checked) MaterialTheme.colorScheme.onSurfaceVariant else bodyColor,
                                textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            codeBg = codeBg,
                            highlightBg = highlightBg,
                            isDark = isDark,
                            baseFontSizeSp = baseFontSizeSp,
                            searchQuery = searchQuery,
                            knownNoteIds = knownNoteIds,
                            onOpenUrl = handleUrl
                        )
                    }
                }

                is MdBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = (6 + block.indentLevel * 18).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (block.indentLevel > 0) "◦" else "•",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = primaryColor,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(end = 10.dp)
                        )
                        InlineMarkdownText(
                            raw = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = bodyColor
                            ),
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            codeBg = codeBg,
                            highlightBg = highlightBg,
                            isDark = isDark,
                            baseFontSizeSp = baseFontSizeSp,
                            searchQuery = searchQuery,
                            knownNoteIds = knownNoteIds,
                            onOpenUrl = handleUrl
                        )
                    }
                }

                is MdBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = (6 + block.indentLevel * 18).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = primaryColor,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        InlineMarkdownText(
                            raw = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                color = bodyColor
                            ),
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            codeBg = codeBg,
                            highlightBg = highlightBg,
                            isDark = isDark,
                            baseFontSizeSp = baseFontSizeSp,
                            searchQuery = searchQuery,
                            knownNoteIds = knownNoteIds,
                            onOpenUrl = handleUrl
                        )
                    }
                }

                is MdBlock.ImageRef -> {
                    val targetFilename = block.path.substringAfterLast('/')
                    val matchIndex = attachments.indexOfFirst {
                        it.filename == targetFilename || it.storageFilename() == targetFilename
                    }
                    if (matchIndex >= 0 && imageAttachmentManager != null) {
                        val att = attachments[matchIndex]
                        val widthFrac = (att.displayWidthPercent.coerceIn(25, 100) / 100f)
                        val aspect = if (att.width > 0 && att.height > 0) {
                            (att.width.toFloat() / att.height.toFloat()).coerceIn(0.55f, 2.4f)
                        } else 1.33f
                        AttachmentThumbnailImage(
                            attachment = att,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            maxDecodePx = 1400,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(widthFrac)
                                .heightIn(min = 64.dp, max = 400.dp)
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = onClickAttachment != null) {
                                    onClickAttachment?.invoke(matchIndex)
                                }
                        )
                    } else if (block.alt.isNotBlank()) {
                        Text(
                            text = "[${block.alt}]",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                }

                is MdBlock.Paragraph -> {
                    if (block.text.isNotBlank()) {
                        InlineMarkdownText(
                            raw = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = baseFontSizeSp.sp,
                                lineHeight = (baseFontSizeSp + 8f).sp,
                                color = bodyColor
                            ),
                            linkColor = primaryColor,
                            brokenLinkColor = errorColor,
                            codeBg = codeBg,
                            highlightBg = highlightBg,
                            isDark = isDark,
                            baseFontSizeSp = baseFontSizeSp,
                            searchQuery = searchQuery,
                            knownNoteIds = knownNoteIds,
                            onOpenUrl = handleUrl
                        )
                    }
                }
            }
        }
    }
}

private fun highlightSearchInPlainText(
    text: String,
    searchQuery: String,
    isDark: Boolean
): AnnotatedString = buildAnnotatedString {
    append(text)
    val matchBg = if (isDark) Color(0xFFD85C1A) else Color(0xFFFFD54F)
    val matchFg = if (isDark) Color.White else Color(0xFF1E1D1B)
    InNoteSearchHelper.findMatches(text, searchQuery).forEach { range ->
        addStyle(
            SpanStyle(background = matchBg, color = matchFg, fontWeight = FontWeight.SemiBold),
            range.first,
            range.last + 1
        )
    }
}

private fun buildRichSimpleAnnotated(
    line: String,
    spans: List<RichSpan>,
    baseFontSizeSp: Float,
    isDark: Boolean,
    linkColor: Color,
    brokenLinkColor: Color,
    knownNoteIds: Set<String>? = null,
    searchQuery: String = ""
): AnnotatedString = buildAnnotatedString {
    append(line)
    val trimmedStart = line.indexOfFirst { !it.isWhitespace() }
    if (trimmedStart >= 0 && line.substring(trimmedStart).startsWith("• ")) {
        addStyle(
            SpanStyle(color = linkColor, fontWeight = FontWeight.Bold),
            trimmedStart,
            (trimmedStart + 1).coerceAtMost(line.length)
        )
    }
    LinkDetectorHelper.findRawUrls(line).forEach { link ->
        addStyle(
            SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
            link.start,
            link.end
        )
        addStringAnnotation("URL", link.url, link.start, link.end)
    }
    spans.forEach { span ->
        val s = span.start.coerceIn(0, line.length)
        val e = span.end.coerceIn(0, line.length)
        if (e > s) {
            val linkHref = span.linkUrl?.let(LinkDetectorHelper::normalizeUrl)
            val internal = linkHref?.let(InternalLinkHelper::parseLink)
            val isBroken = internal != null && knownNoteIds != null && !knownNoteIds.contains(internal.noteId)
            val decorations = buildList {
                if (span.underline || (linkHref != null && !isBroken)) add(TextDecoration.Underline)
                if (span.strikethrough || isBroken) add(TextDecoration.LineThrough)
            }
            val scale = span.fontScale
            val family = if (span.bold && scale != null && scale >= 1.15f) {
                FrauncesFontFamily
            } else {
                null
            }
            addStyle(
                SpanStyle(
                    fontFamily = family,
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
                    color = RichTextCodec.parseHexColor(span.textColorHex, isDark)
                        ?: if (isBroken) brokenLinkColor else if (linkHref != null) linkColor else Color.Unspecified,
                    background = RichTextCodec.parseHighlightColor(span.highlightHex, isDark) ?: Color.Unspecified,
                    fontSize = scale?.takeIf { it != 1.0f }?.let { (baseFontSizeSp * it).sp }
                        ?: androidx.compose.ui.unit.TextUnit.Unspecified
                ),
                s,
                e
            )
            if (linkHref != null) {
                addStringAnnotation("URL", linkHref, s, e)
            }
        }
    }
    val matchBg = if (isDark) Color(0xFFD85C1A) else Color(0xFFFFD54F)
    val matchFg = if (isDark) Color.White else Color(0xFF1E1D1B)
    InNoteSearchHelper.findMatches(line, searchQuery).forEach { range ->
        addStyle(
            SpanStyle(background = matchBg, color = matchFg, fontWeight = FontWeight.SemiBold),
            range.first,
            range.last + 1
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun InlineRichSimpleText(
    line: String,
    spans: List<RichSpan>,
    style: TextStyle,
    baseFontSizeSp: Float,
    isDark: Boolean,
    linkColor: Color,
    brokenLinkColor: Color,
    knownNoteIds: Set<String>? = null,
    searchQuery: String = "",
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val annotated = remember(line, spans, linkColor, brokenLinkColor, knownNoteIds, isDark, baseFontSizeSp, searchQuery) {
        buildRichSimpleAnnotated(line, spans, baseFontSizeSp, isDark, linkColor, brokenLinkColor, knownNoteIds, searchQuery)
    }
    ClickableText(
        text = annotated,
        style = style,
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { onOpenUrl(it.item) }
        }
    )
}

@Suppress("DEPRECATION")
@Composable
private fun InlineMarkdownText(
    raw: String,
    style: TextStyle,
    linkColor: Color,
    brokenLinkColor: Color,
    codeBg: Color,
    highlightBg: Color,
    isDark: Boolean,
    baseFontSizeSp: Float,
    searchQuery: String = "",
    knownNoteIds: Set<String>? = null,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val annotated = remember(raw, linkColor, brokenLinkColor, codeBg, highlightBg, isDark, baseFontSizeSp, searchQuery, knownNoteIds) {
        buildInlineMarkdown(raw, linkColor, brokenLinkColor, codeBg, highlightBg, isDark, baseFontSizeSp, searchQuery, knownNoteIds)
    }
    ClickableText(
        text = annotated,
        style = style,
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { onOpenUrl(it.item) }
        }
    )
}

private fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.lines()
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            i++
            continue
        }

        if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
            val tableRows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                val rowTrimmed = lines[i].trim()
                val cells = rowTrimmed.trim('|').split("|")
                val isSeparator = cells.all { it.trim().matches(Regex("^:?-{2,}:?$")) }
                if (!isSeparator) {
                    tableRows.add(cells)
                }
                i++
            }
            if (tableRows.isNotEmpty()) {
                blocks.add(MdBlock.TableBlock(tableRows))
            }
            continue
        }

        val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') 4 else 1 }
        val indentLevel = (leadingSpaces / 2).coerceIn(0, 4)

        when {
            trimmed == "---" || trimmed == "***" || trimmed == "──────────" -> blocks.add(MdBlock.Divider)
            trimmed.startsWith("### ") -> blocks.add(MdBlock.Heading(3, trimmed.removePrefix("### ")))
            trimmed.startsWith("## ") -> blocks.add(MdBlock.Heading(2, trimmed.removePrefix("## ")))
            trimmed.startsWith("# ") -> blocks.add(MdBlock.Heading(1, trimmed.removePrefix("# ")))
            trimmed.startsWith("> ") -> blocks.add(MdBlock.BlockQuote(trimmed.removePrefix("> ")))
            trimmed.startsWith("- [ ] ") -> blocks.add(MdBlock.CheckItem(i, false, trimmed.removePrefix("- [ ] "), indentLevel))
            trimmed.startsWith("- [x] ", ignoreCase = true) ->
                blocks.add(MdBlock.CheckItem(i, true, trimmed.substring(6), indentLevel))
            trimmed.startsWith("☐ ") -> blocks.add(MdBlock.CheckItem(i, false, trimmed.removePrefix("☐ "), indentLevel))
            trimmed.startsWith("☑ ") -> blocks.add(MdBlock.CheckItem(i, true, trimmed.removePrefix("☑ "), indentLevel))
            trimmed.startsWith("- ") -> blocks.add(MdBlock.BulletItem(trimmed.removePrefix("- "), indentLevel))
            trimmed.startsWith("* ") -> blocks.add(MdBlock.BulletItem(trimmed.removePrefix("* "), indentLevel))
            trimmed.startsWith("• ") -> blocks.add(MdBlock.BulletItem(trimmed.removePrefix("• "), indentLevel))
            Regex("""^!\[([^\]]*)\]\(([^)]+)\)$""").matches(trimmed) -> {
                val m = Regex("""^!\[([^\]]*)\]\(([^)]+)\)$""").matchEntire(trimmed)!!
                blocks.add(MdBlock.ImageRef(m.groupValues[1], m.groupValues[2]))
            }
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                val num = trimmed.substringBefore(".")
                val body = trimmed.substringAfter(". ").trimStart()
                blocks.add(MdBlock.NumberedItem(num, body, indentLevel))
            }
            else -> blocks.add(MdBlock.Paragraph(line))
        }
        i++
    }
    return blocks
}

private fun buildInlineMarkdown(
    text: String,
    linkColor: Color,
    brokenLinkColor: Color,
    codeBg: Color,
    highlightBg: Color,
    isDark: Boolean,
    baseFontSizeSp: Float,
    searchQuery: String = "",
    knownNoteIds: Set<String>? = null
): AnnotatedString {
    val tokenRegex = Regex(
        """(<span style="color:(#[0-9A-Fa-f]{6});?">([^<]+)</span>|<mark style="background-color:(#[0-9A-Fa-f]{6});?">([^<]+)</mark>|<u>([^<]+)</u>|<small>([^<]+)</small>|<big>([^<]+)</big>|\[([^\]]+)\]\(([^)]+)\)|`([^`]+)`|\*\*\*([^*]+)\*\*\*|\*\*([^*]+)\*\*|==([^=]+)==|~~([^~]+)~~|\*([^*]+)\*)"""
    )
    return buildAnnotatedString {
        fun appendPlainWithRawUrls(chunk: String) {
            if (chunk.isEmpty()) return
            var chunkPos = 0
            for (urlLink in LinkDetectorHelper.findRawUrls(chunk)) {
                if (urlLink.start > chunkPos) {
                    append(chunk.substring(chunkPos, urlLink.start))
                }
                val start = length
                pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                append(chunk.substring(urlLink.start, urlLink.end))
                pop()
                addStringAnnotation("URL", urlLink.url, start, length)
                chunkPos = urlLink.end
            }
            if (chunkPos < chunk.length) {
                append(chunk.substring(chunkPos))
            }
        }

        var lastIndex = 0
        for (match in tokenRegex.findAll(text)) {
            if (match.range.first > lastIndex) {
                appendPlainWithRawUrls(text.substring(lastIndex, match.range.first))
            }
            val colorHex = match.groups[2]?.value
            val colorBody = match.groups[3]?.value
            val markHex = match.groups[4]?.value
            val markBody = match.groups[5]?.value
            val underlineBody = match.groups[6]?.value
            val smallBody = match.groups[7]?.value
            val bigBody = match.groups[8]?.value
            val linkText = match.groups[9]?.value
            val linkUrl = match.groups[10]?.value
            val inlineCode = match.groups[11]?.value
            val boldItalic = match.groups[12]?.value
            val bold = match.groups[13]?.value
            val highlight = match.groups[14]?.value
            val strike = match.groups[15]?.value
            val italic = match.groups[16]?.value

            when {
                colorHex != null && colorBody != null -> {
                    val fg = RichTextCodec.parseHexColor(colorHex, isDark) ?: Color.Unspecified
                    pushStyle(SpanStyle(color = fg))
                    append(colorBody)
                    pop()
                }
                markHex != null && markBody != null -> {
                    val bg = RichTextCodec.parseHighlightColor(markHex, isDark) ?: highlightBg
                    pushStyle(SpanStyle(background = bg))
                    append(markBody)
                    pop()
                }
                underlineBody != null -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                    append(underlineBody)
                    pop()
                }
                smallBody != null -> {
                    pushStyle(SpanStyle(fontSize = (baseFontSizeSp * 0.84f).sp))
                    append(smallBody)
                    pop()
                }
                bigBody != null -> {
                    pushStyle(SpanStyle(fontSize = (baseFontSizeSp * 1.28f).sp))
                    append(bigBody)
                    pop()
                }
                linkText != null && linkUrl != null -> {
                    val normalized = LinkDetectorHelper.normalizeUrl(linkUrl) ?: linkUrl.trim()
                    val internal = InternalLinkHelper.parseLink(normalized)
                    val isBroken = internal != null && knownNoteIds != null && !knownNoteIds.contains(internal.noteId)
                    val start = length
                    pushStyle(
                        SpanStyle(
                            color = if (isBroken) brokenLinkColor else linkColor,
                            textDecoration = if (isBroken) TextDecoration.LineThrough else TextDecoration.Underline
                        )
                    )
                    append(linkText)
                    pop()
                    addStringAnnotation("URL", normalized, start, length)
                }
                inlineCode != null -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            background = codeBg,
                            fontSize = 14.sp
                        )
                    )
                    append(" $inlineCode ")
                    pop()
                }
                boldItalic != null -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                    append(boldItalic)
                    pop()
                }
                bold != null -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(bold)
                    pop()
                }
                highlight != null -> {
                    pushStyle(SpanStyle(background = highlightBg))
                    append(" $highlight ")
                    pop()
                }
                strike != null -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(strike)
                    pop()
                }
                italic != null -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(italic)
                    pop()
                }
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < text.length) {
            appendPlainWithRawUrls(text.substring(lastIndex))
        }

        if (searchQuery.isNotBlank()) {
            val rendered = toAnnotatedString().text
            val matchBg = if (isDark) Color(0xFFD85C1A) else Color(0xFFFFD54F)
            val matchFg = if (isDark) Color.White else Color(0xFF1E1D1B)
            InNoteSearchHelper.findMatches(rendered, searchQuery).forEach { range ->
                addStyle(
                    SpanStyle(background = matchBg, color = matchFg, fontWeight = FontWeight.SemiBold),
                    range.first,
                    range.last + 1
                )
            }
        }
    }
}
