package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.NoteAttachment
import com.example.ui.theme.LocalPlumeStrings
import javax.crypto.SecretKey

@Composable
fun rememberImageAttachmentManager(): ImageAttachmentManager {
    val context = LocalContext.current
    return remember(context.applicationContext) {
        ImageAttachmentManager(context.applicationContext)
    }
}

sealed interface NoteContentSegment {
    data class Text(
        val id: String,
        val startOffset: Int,
        val endOffset: Int,
        val text: String
    ) : NoteContentSegment

    data class Image(
        val id: String,
        val lineStartOffset: Int,
        val lineEndOffset: Int,
        val alt: String,
        val filename: String,
        val attachment: NoteAttachment,
        val attachmentIndex: Int
    ) : NoteContentSegment
}

object InlineNoteMediaHelper {
    val imageMarkerLineRegex = Regex("""^!\[([^\]]*)\]\((\.?plume-assets/([^)\s]+))\)$""")

    fun isImageMarkerLine(line: String): Boolean =
        imageMarkerLineRegex.matches(line.trim())

    fun splitContentSegments(
        content: String,
        attachments: List<NoteAttachment>
    ): List<NoteContentSegment> {
        if (attachments.isEmpty() || content.isEmpty()) {
            return listOf(NoteContentSegment.Text("seg_0", 0, content.length, content))
        }

        data class MatchedLine(
            val start: Int,
            val end: Int,
            val alt: String,
            val filename: String,
            val attachment: NoteAttachment,
            val attachmentIndex: Int
        )

        val matchedLines = mutableListOf<MatchedLine>()
        var pos = 0
        while (pos <= content.length) {
            val nlIdx = content.indexOf('\n', pos)
            val lineEnd = if (nlIdx < 0) content.length else nlIdx
            val lineText = content.substring(pos, lineEnd)
            val m = imageMarkerLineRegex.matchEntire(lineText.trim())
            if (m != null) {
                val targetName = m.groupValues[3]
                val attIdx = attachments.indexOfFirst {
                    it.filename == targetName || it.storageFilename() == targetName
                }
                if (attIdx >= 0) {
                    matchedLines += MatchedLine(
                        start = pos,
                        end = lineEnd,
                        alt = m.groupValues[1],
                        filename = targetName,
                        attachment = attachments[attIdx],
                        attachmentIndex = attIdx
                    )
                }
            }
            if (nlIdx < 0) break
            pos = nlIdx + 1
        }

        if (matchedLines.isEmpty()) {
            return listOf(NoteContentSegment.Text("seg_0", 0, content.length, content))
        }

        val segments = mutableListOf<NoteContentSegment>()
        var textCursor = 0
        var textCounter = 0

        for (imgLine in matchedLines) {
            if (imgLine.start > textCursor) {
                val segEnd = if (content[imgLine.start - 1] == '\n') imgLine.start - 1 else imgLine.start
                if (segEnd >= textCursor) {
                    segments += NoteContentSegment.Text(
                        id = "txt_${textCounter++}",
                        startOffset = textCursor,
                        endOffset = segEnd,
                        text = content.substring(textCursor, segEnd)
                    )
                }
            }
            segments += NoteContentSegment.Image(
                id = "img_${imgLine.attachment.id}_${imgLine.start}",
                lineStartOffset = imgLine.start,
                lineEndOffset = imgLine.end,
                alt = imgLine.alt,
                filename = imgLine.filename,
                attachment = imgLine.attachment,
                attachmentIndex = imgLine.attachmentIndex
            )
            textCursor = if (imgLine.end < content.length && content[imgLine.end] == '\n') {
                imgLine.end + 1
            } else {
                imgLine.end
            }
        }

        if (textCursor < content.length) {
            segments += NoteContentSegment.Text(
                id = "txt_${textCounter++}",
                startOffset = textCursor,
                endOffset = content.length,
                text = content.substring(textCursor)
            )
        } else {
            segments += NoteContentSegment.Text(
                id = "txt_${textCounter++}",
                startOffset = content.length,
                endOffset = content.length,
                text = ""
            )
        }

        return segments
    }

    fun insertImageMarkersAtCursor(
        content: String,
        cursorOffset: Int,
        filenames: List<String>
    ): Pair<String, Int> {
        if (filenames.isEmpty()) return content to cursorOffset.coerceIn(0, content.length)
        val pos = cursorOffset.coerceIn(0, content.length)
        val markersBlock = filenames.joinToString("\n") { "![Image](.plume-assets/$it)" }
        val leadingNl = if (pos > 0 && content[pos - 1] != '\n') "\n" else ""
        val trailingNl = if (pos >= content.length || content[pos] != '\n') "\n" else ""
        val inserted = "$leadingNl$markersBlock$trailingNl"
        val newContent = content.substring(0, pos) + inserted + content.substring(pos)
        var newCursor = (pos + inserted.length).coerceIn(0, newContent.length)
        if (trailingNl.isEmpty() && newCursor < newContent.length && newContent[newCursor] == '\n') {
            newCursor++
        }
        return newContent to newCursor
    }

    fun removeAttachmentMarkers(content: String, filename: String): String {
        val linePattern = Regex("""(?m)^!\[[^\]]*]\(\.?plume-assets/${Regex.escape(filename)}\)(?:\r?\n)?""")
        var cleaned = linePattern.replace(content, "")
        if (cleaned != content && cleaned.endsWith("\n") && !content.endsWith("\n")) {
            cleaned = cleaned.dropLast(1)
        }
        return cleaned
    }

    fun stripInlineImageMarkers(content: String): String {
        if (content.isBlank()) return ""
        return content.lines()
            .filterNot { imageMarkerLineRegex.matches(it.trim()) }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun unreferencedAttachments(
        content: String,
        attachments: List<NoteAttachment>
    ): List<NoteAttachment> {
        if (attachments.isEmpty()) return emptyList()
        val referencedNames = content.lines()
            .mapNotNull { line -> imageMarkerLineRegex.matchEntire(line.trim())?.groupValues?.getOrNull(3) }
            .toSet()
        return attachments.filter { att ->
            att.filename !in referencedNames && att.storageFilename() !in referencedNames
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InlineNoteImageBlock(
    attachment: NoteAttachment,
    imageAttachmentManager: ImageAttachmentManager,
    vaultKey: SecretKey?,
    readOnly: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onOpenViewer: () -> Unit,
    onResize: (Int) -> Unit,
    onShiftDown: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit = {},
    onCut: () -> Unit = {},
    onPasteClipboard: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focusRequester = remember(attachment.id) { FocusRequester() }
    val aspect = if (attachment.width > 0 && attachment.height > 0) {
        (attachment.width.toFloat() / attachment.height.toFloat()).coerceIn(0.55f, 2.4f)
    } else {
        1.33f
    }

    var widthPercent by remember(attachment.id, attachment.displayWidthPercent) {
        mutableFloatStateOf(attachment.displayWidthPercent.coerceIn(25, 100).toFloat())
    }
    var isDragging by remember(attachment.id) { mutableStateOf(false) }
    var showContextMenu by remember(attachment.id) { mutableStateOf(false) }
    var hasClipboardImage by remember(attachment.id) { mutableStateOf(false) }

    LaunchedEffect(isSelected) {
        if (isSelected && !readOnly) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        val maxContainerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val clampedFraction = (widthPercent / 100f).coerceIn(0.25f, 1f)
        val targetImageWidthDp = (maxWidth * clampedFraction).coerceAtLeast(72.dp)
        val targetImageHeightDp = (targetImageWidthDp / aspect).coerceIn(64.dp, 420.dp)
        val framePadding = if (isSelected && !readOnly) 6.dp else 0.dp
        val borderColor = MaterialTheme.colorScheme.primary

        fun applyResizeDelta(dxPx: Float, dyPx: Float, horizontalSign: Float, verticalSign: Float) {
            val currentPx = (widthPercent / 100f) * maxContainerWidthPx
            val effectiveDelta = when {
                horizontalSign != 0f && verticalSign != 0f -> {
                    val hx = dxPx * horizontalSign
                    val hy = dyPx * verticalSign * aspect
                    if (kotlin.math.abs(hx) >= kotlin.math.abs(hy)) hx else hy
                }
                horizontalSign != 0f -> dxPx * horizontalSign
                else -> dyPx * verticalSign * aspect
            }
            val nextPercent = (((currentPx + effectiveDelta) / maxContainerWidthPx) * 100f)
                .coerceIn(25f, 100f)
            widthPercent = nextPercent
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .width(targetImageWidthDp + framePadding * 2)
                    .height(targetImageHeightDp + framePadding * 2)
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { keyEvent ->
                        if (isSelected && keyEvent.type == KeyEventType.KeyDown) {
                            when {
                                keyEvent.isCtrlPressed && keyEvent.key == Key.C -> {
                                    onCopy()
                                    true
                                }
                                !readOnly && keyEvent.isCtrlPressed && keyEvent.key == Key.X -> {
                                    onCut()
                                    true
                                }
                                !readOnly && keyEvent.isCtrlPressed && keyEvent.key == Key.V -> {
                                    onPasteClipboard()
                                    true
                                }
                                !readOnly && (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) -> {
                                    onShiftDown()
                                    true
                                }
                                !readOnly && (keyEvent.key == Key.Backspace || keyEvent.key == Key.Delete) -> {
                                    onDelete()
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .padding(framePadding)
                        .fillMaxSize()
                        .then(
                            if (isSelected && !readOnly) {
                                Modifier.border(1.5.dp, borderColor, RectangleShape)
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                        RoundedCornerShape(12.dp)
                                    )
                            }
                        )
                        .combinedClickable(
                            onClick = {
                                showContextMenu = false
                                if (readOnly || isSelected) {
                                    onOpenViewer()
                                } else {
                                    onSelect()
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!isSelected && !readOnly) {
                                    onSelect()
                                }
                                hasClipboardImage = !readOnly && SmartPasteHelper.hasClipboardImage(context)
                                showContextMenu = true
                            }
                        )
                        .testTag("inline_image_${attachment.id}")
                ) {
                    AttachmentThumbnailImage(
                        attachment = attachment,
                        imageAttachmentManager = imageAttachmentManager,
                        vaultKey = vaultKey,
                        maxDecodePx = 1400,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isDragging) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.Center)
                        ) {
                            Text(
                                text = "${widthPercent.roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (isSelected && !readOnly) {
                    val handleSpecs = listOf(
                        Triple(Alignment.TopStart, -1f, -1f),
                        Triple(Alignment.TopCenter, 0f, -1f),
                        Triple(Alignment.TopEnd, 1f, -1f),
                        Triple(Alignment.CenterStart, -1f, 0f),
                        Triple(Alignment.CenterEnd, 1f, 0f),
                        Triple(Alignment.BottomStart, -1f, 1f),
                        Triple(Alignment.BottomCenter, 0f, 1f),
                        Triple(Alignment.BottomEnd, 1f, 1f)
                    )
                    handleSpecs.forEach { (align, hSign, vSign) ->
                        Box(
                            modifier = Modifier
                                .align(align)
                                .size(36.dp)
                                .pointerInput(attachment.id, align) {
                                    detectDragGestures(
                                        onDragStart = { isDragging = true },
                                        onDragEnd = {
                                            isDragging = false
                                            onResize(widthPercent.roundToInt().coerceIn(25, 100))
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                            onResize(widthPercent.roundToInt().coerceIn(25, 100))
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            applyResizeDelta(dragAmount.x, dragAmount.y, hSign, vSign)
                                        }
                                    )
                                },
                            contentAlignment = align
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(Color.White, RectangleShape)
                                    .border(1.5.dp, borderColor, RectangleShape)
                            )
                        }
                    }
                }

                if (showContextMenu) {
                    Popup(
                        alignment = Alignment.TopStart,
                        offset = IntOffset(0, with(density) { (-54).dp.roundToPx() }),
                        onDismissRequest = { showContextMenu = false },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                            modifier = Modifier.testTag("inline_image_context_menu_${attachment.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        showContextMenu = false
                                        onCopy()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("inline_image_menu_copy_${attachment.id}")
                                ) {
                                    Text(
                                        text = strings.copyShortAction,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                if (!readOnly) {
                                    TextButton(
                                        onClick = {
                                            showContextMenu = false
                                            onCut()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("inline_image_menu_cut_${attachment.id}")
                                    ) {
                                        Text(
                                            text = strings.cutShortAction,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                                if (!readOnly && hasClipboardImage) {
                                    TextButton(
                                        onClick = {
                                            showContextMenu = false
                                            onPasteClipboard()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("inline_image_menu_paste_${attachment.id}")
                                    ) {
                                        Text(
                                            text = strings.pasteShortAction,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isSelected && !readOnly) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 2.dp,
                    shadowElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("inline_image_actions_${attachment.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = onShiftDown,
                            modifier = Modifier.testTag("inline_image_shift_${attachment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                contentDescription = strings.shiftImageDownAction,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.testTag("inline_image_copy_${attachment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = strings.copyImageAction,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenViewer,
                            modifier = Modifier.testTag("inline_image_fullscreen_${attachment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = strings.fullscreenImageAction,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("inline_image_delete_${attachment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = strings.deleteImageAction,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttachmentThumbnailImage(
    attachment: NoteAttachment,
    imageAttachmentManager: ImageAttachmentManager,
    vaultKey: SecretKey?,
    maxDecodePx: Int = 480,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    var bitmap by remember(attachment.id, attachment.isEncrypted, vaultKey) {
        mutableStateOf<Bitmap?>(null)
    }
    var loadAttempted by remember(attachment.id, attachment.isEncrypted, vaultKey) {
        mutableStateOf(false)
    }

    LaunchedEffect(attachment.id, attachment.isEncrypted, vaultKey, maxDecodePx) {
        loadAttempted = false
        bitmap = imageAttachmentManager.loadBitmap(attachment, vaultKey, maxDecodePx)
        loadAttempted = true
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        when {
            loaded != null -> {
                Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = strings.attachmentsLabel,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
            attachment.isEncrypted && vaultKey == null -> {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = strings.vaultLockedImageNotice,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = if (loadAttempted) strings.attachmentsLabel else null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun NoteAttachmentsStrip(
    attachments: List<NoteAttachment>,
    imageAttachmentManager: ImageAttachmentManager,
    vaultKey: SecretKey?,
    readOnly: Boolean,
    onOpenViewer: (Int) -> Unit,
    onDeleteAttachment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (attachments.isEmpty()) return
    val strings = LocalPlumeStrings.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "${strings.attachmentsLabel} (${attachments.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(attachments, key = { _, att -> att.id }) { index, attachment ->
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onOpenViewer(index) }
                        .testTag("attachment_thumb_${attachment.id}")
                ) {
                    AttachmentThumbnailImage(
                        attachment = attachment,
                        imageAttachmentManager = imageAttachmentManager,
                        vaultKey = vaultKey,
                        maxDecodePx = 420,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (!readOnly) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .clickable { onDeleteAttachment(attachment.id) }
                                .testTag("attachment_delete_${attachment.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.deleteImageAction,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageSourcePickerSheet(
    onPickGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onPasteClipboard: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.addImageAction,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Surface(
                onClick = {
                    onDismiss()
                    onPickGallery()
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_picker_gallery")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.pickFromGalleryAction,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            Surface(
                onClick = {
                    onDismiss()
                    onTakePhoto()
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_picker_camera")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.takePhotoAction,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            if (onPasteClipboard != null) {
                Surface(
                    onClick = {
                        onDismiss()
                        onPasteClipboard()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("image_picker_clipboard")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.pasteImageFromClipboardAction,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenImageViewerDialog(
    attachments: List<NoteAttachment>,
    initialIndex: Int,
    imageAttachmentManager: ImageAttachmentManager,
    vaultKey: SecretKey?,
    canInsertInText: Boolean,
    isReadOnly: Boolean,
    onShare: (NoteAttachment) -> Unit,
    onDownload: ((NoteAttachment) -> Unit)? = null,
    onInsertInText: (NoteAttachment) -> Unit,
    onDelete: (NoteAttachment) -> Unit,
    onDismiss: () -> Unit
) {
    if (attachments.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val strings = LocalPlumeStrings.current
    val safeInitial = initialIndex.coerceIn(0, attachments.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { attachments.size })
    var activeScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(pagerState.currentPage) {
        activeScale = 1f
    }

    val currentAttachment = attachments.getOrNull(pagerState.currentPage) ?: attachments.first()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = activeScale <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val attachment = attachments[page]
                var scale by remember(attachment.id, page) { mutableFloatStateOf(1f) }
                var offset by remember(attachment.id, page) { mutableStateOf(Offset.Zero) }
                var fullBitmap by remember(attachment.id, attachment.isEncrypted, vaultKey) {
                    mutableStateOf<Bitmap?>(null)
                }
                LaunchedEffect(attachment.id, attachment.isEncrypted, vaultKey) {
                    fullBitmap = imageAttachmentManager.loadBitmap(attachment, vaultKey, 1800)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(attachment.id) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                    if (page == pagerState.currentPage) activeScale = scale
                                }
                            )
                        }
                        .pointerInput(attachment.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1.02f) offset + pan else Offset.Zero
                                if (page == pagerState.currentPage) activeScale = nextScale
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = fullBitmap
                    when {
                        bmp != null -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = strings.attachmentsLabel,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    }
                            )
                        }
                        attachment.isEncrypted && vaultKey == null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = strings.vaultLockedImageNotice,
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                }
            }

            // Top bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("viewer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.cancel,
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${attachments.size}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    if (currentAttachment.width > 0 && currentAttachment.height > 0) {
                        val kb = (currentAttachment.byteSize / 1024L).coerceAtLeast(1L)
                        Text(
                            text = "${currentAttachment.width}×${currentAttachment.height} • ${kb} Ko",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                if (onDownload != null) {
                    IconButton(
                        onClick = { onDownload(currentAttachment) },
                        modifier = Modifier.testTag("viewer_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = strings.downloadImageAction,
                            tint = Color.White
                        )
                    }
                }
                IconButton(
                    onClick = { onShare(currentAttachment) },
                    modifier = Modifier.testTag("viewer_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = strings.shareImageAction,
                        tint = Color.White
                    )
                }
            }

            // Bottom action bar
            if (!isReadOnly) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canInsertInText) {
                        FilledTonalButton(
                            onClick = {
                                onInsertInText(currentAttachment)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("viewer_insert_md_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.insertInMarkdownAction)
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            onDelete(currentAttachment)
                            if (attachments.size <= 1) onDismiss()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.testTag("viewer_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.deleteImageAction)
                    }
                }
            }
        }
    }
}
