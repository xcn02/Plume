package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppUiPreferences
import com.example.data.model.EditorFontStyle
import com.example.data.model.Note
import com.example.data.model.NoteType
import com.example.data.sync.ExternalWorkspaceFile
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.theme.PlusJakartaFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CompactNoteRow(
    note: Note,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val rowBg = note.color.containerColor(isDark)
    val accent = note.color.accent
    val dateStr = remember(note.updatedAt) {
        SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(note.updatedAt))
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = rowBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_note_${note.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title.ifBlank { strings.untitledNote },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val compactPreview = InlineNoteMediaHelper.stripInlineImageMarkers(note.content)
                if (compactPreview.isNotBlank()) {
                    Text(
                        text = compactPreview.replace("\n", " ").trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (note.attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = strings.attachmentsLabel,
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = note.attachments.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (note.type == NoteType.MARKDOWN) "MD" else "TXT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (note.isPinned) strings.unpinAction else strings.pinAction,
                    tint = if (note.isPinned) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun ExternalFileRowCard(
    file: ExternalWorkspaceFile,
    isCompact: Boolean,
    onOpen: () -> Unit,
    onUnpin: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(if (isCompact) 12.dp else 16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("external_file_item_${file.uriString.hashCode()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (isCompact) 8.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (file.isFromFolder) Icons.Outlined.FolderOpen else Icons.Outlined.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isCompact && file.content.isNotBlank()) {
                    Text(
                        text = file.content.replace("\n", " ").trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (file.noteType == NoteType.MARKDOWN) "MD" else "TXT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (onUnpin != null) {
                IconButton(
                    onClick = onUnpin,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.unkeepFileOpenAction,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

sealed interface TabEntry {
    val tabKey: String
    val noteType: NoteType
    val isPinned: Boolean

    fun cleanLabel(untitledFallback: String): String

    data class DbNote(val note: Note) : TabEntry {
        override val tabKey: String = "db_${note.id}"
        override val noteType: NoteType = note.type
        override val isPinned: Boolean = note.isPinned
        override fun cleanLabel(untitledFallback: String): String =
            note.title.replace("\n", " ").trim().ifBlank { untitledFallback }
    }

    data class ExtFile(val file: ExternalWorkspaceFile) : TabEntry {
        override val tabKey: String = "ext_${file.uriString}"
        override val noteType: NoteType = file.noteType
        override val isPinned: Boolean = !file.isFromFolder
        override fun cleanLabel(untitledFallback: String): String =
            file.displayName.substringBeforeLast('.').ifBlank { file.displayName }.ifBlank { untitledFallback }
    }
}

private data class TabEditSnapshot(
    val content: String,
    val formattingJson: String
)

internal data class EditorLinkDraft(
    val initialLabel: String,
    val initialUrl: String,
    val selectionStart: Int,
    val selectionEnd: Int,
    val existingLink: DetectedLink?
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerticalTabsWorkspace(
    pinnedNotes: List<Note>,
    otherNotes: List<Note>,
    externalOpenFiles: List<ExternalWorkspaceFile>,
    uiPrefs: AppUiPreferences,
    selectedTabKey: String?,
    isPreviewMode: Boolean = false,
    isChecklistMode: Boolean = false,
    onToggleChecklistMode: () -> Unit = {},
    onSelectTabKey: (String?) -> Unit,
    onActiveEntryChanged: (TabEntry?) -> Unit,
    onInlineNoteContentChange: (String, String) -> Unit,
    onInlineNoteContentAndFormattingChange: (String, String, String) -> Unit = { _, _, _ -> },
    onInlineNoteFormattingChange: (String, String) -> Unit = { _, _ -> },
    onFlushInlineNoteContent: (String, String) -> Unit,
    onFlushInlineNoteContentAndFormatting: (String, String, String) -> Unit = { _, _, _ -> },
    onInlineExternalContentChange: (String, String) -> Unit,
    onFlushInlineExternalContent: (String, String) -> Unit,
    onLongPressDbTab: (Note) -> Unit,
    onOpenDbNote: (String) -> Unit,
    onOpenExternalFile: (String) -> Unit,
    onSmartPasteMessage: (String) -> Unit = {},
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Keep tab order stable while typing (pinned first, then external files, then notes by createdAt)
    val entries = remember(pinnedNotes, otherNotes, externalOpenFiles) {
        pinnedNotes.sortedBy { it.createdAt }.map { TabEntry.DbNote(it) } +
            externalOpenFiles.map { TabEntry.ExtFile(it) } +
            otherNotes.sortedBy { it.createdAt }.map { TabEntry.DbNote(it) }
    }

    LaunchedEffect(entries, selectedTabKey) {
        if (entries.isEmpty()) {
            if (selectedTabKey != null) onSelectTabKey(null)
        } else if (selectedTabKey == null || entries.none { it.tabKey == selectedTabKey }) {
            onSelectTabKey(entries.first().tabKey)
        }
    }

    val activeEntry = entries.firstOrNull { it.tabKey == selectedTabKey } ?: entries.firstOrNull()

    LaunchedEffect(activeEntry) {
        onActiveEntryChanged(activeEntry)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Horizontal scrollable note-title tabs matching the reference UI
        if (entries.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                entries.forEach { entry ->
                    val isSelected = activeEntry?.tabKey == entry.tabKey
                    val accent = when (entry) {
                        is TabEntry.DbNote -> entry.note.color.accent
                        is TabEntry.ExtFile -> MaterialTheme.colorScheme.primary
                    }
                    val label = entry.cleanLabel(strings.untitledNote)
                    Column(
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .combinedClickable(
                                onClick = { onSelectTabKey(entry.tabKey) },
                                onLongClick = {
                                    when (entry) {
                                        is TabEntry.DbNote -> onLongPressDbTab(entry.note)
                                        is TabEntry.ExtFile -> onOpenExternalFile(entry.file.uriString)
                                    }
                                }
                            )
                            .padding(top = 8.dp)
                            .testTag("tab_pill_${entry.tabKey}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) accent else accent.copy(alpha = 0.45f),
                            softWrap = false,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .height(2.5.dp)
                                .fillMaxWidth()
                                .background(if (isSelected) accent else Color.Transparent)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        }

        // Full-screen directly editable note canvas + docked formatting toolbar below the tabs
        if (activeEntry == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.selectTabPrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val contentBg = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.color.containerColor(isDark)
                is TabEntry.ExtFile -> MaterialTheme.colorScheme.background
            }
            val accentColor = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.color.accent
                is TabEntry.ExtFile -> MaterialTheme.colorScheme.primary
            }
            val sourceContent = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.content
                is TabEntry.ExtFile -> activeEntry.file.content
            }
            val sourceFormattingJson = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.formattingJson
                is TabEntry.ExtFile -> ""
            }
            val isReadOnly = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.isReadOnly
                is TabEntry.ExtFile -> false
            }
            val effectiveFontStyle = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.fontStyleOverride ?: uiPrefs.editorFontStyle
                is TabEntry.ExtFile -> uiPrefs.editorFontStyle
            }
            val effectiveFontSize = when (activeEntry) {
                is TabEntry.DbNote -> activeEntry.note.fontSizeOverride ?: uiPrefs.editorFontSize
                is TabEntry.ExtFile -> uiPrefs.editorFontSize
            }
            val chosenFont = when (effectiveFontStyle) {
                EditorFontStyle.SANS -> PlusJakartaFontFamily
                EditorFontStyle.SERIF -> FrauncesFontFamily
                EditorFontStyle.MONO -> JetBrainsMonoFontFamily
            }
            val fontSp = effectiveFontSize.bodySp.sp
            val bodyTextStyle = TextStyle(
                fontFamily = chosenFont,
                fontSize = fontSp,
                lineHeight = (effectiveFontSize.bodySp * 1.48f).sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            var fieldValue by remember(activeEntry.tabKey) {
                mutableStateOf(TextFieldValue(sourceContent))
            }
            var richSpans by remember(activeEntry.tabKey) {
                mutableStateOf(RichTextCodec.decodeSpans(sourceFormattingJson))
            }
            var activeSimpleStyle by remember(activeEntry.tabKey) {
                mutableStateOf(RichTextStyleState())
            }
            val undoStack = remember(activeEntry.tabKey) { mutableStateListOf<TabEditSnapshot>() }
            val redoStack = remember(activeEntry.tabKey) { mutableStateListOf<TabEditSnapshot>() }

            val latestText by rememberUpdatedState(fieldValue.text)
            val latestSpans by rememberUpdatedState(richSpans)
            val latestEntry by rememberUpdatedState(activeEntry)

            // Sync if underlying note changes externally (e.g., from Sync, Properties or EditorRoute)
            LaunchedEffect(activeEntry.tabKey, sourceContent, sourceFormattingJson) {
                if (fieldValue.text != sourceContent) {
                    val maxLen = sourceContent.length
                    fieldValue = fieldValue.copy(
                        text = sourceContent,
                        selection = TextRange(
                            fieldValue.selection.start.coerceIn(0, maxLen),
                            fieldValue.selection.end.coerceIn(0, maxLen)
                        )
                    )
                }
                val decoded = RichTextCodec.decodeSpans(sourceFormattingJson)
                if (decoded != richSpans) {
                    richSpans = decoded
                }
            }

            // Update active style indicator whenever cursor/selection moves in Simple note
            LaunchedEffect(fieldValue.selection, richSpans, activeEntry.noteType) {
                if (activeEntry.noteType == NoteType.SIMPLE) {
                    activeSimpleStyle = RichSpanEngine.styleAt(
                        richSpans,
                        fieldValue.selection.min,
                        fieldValue.selection.max
                    )
                }
            }

            // Flush unsaved edits immediately when switching away from this tab or leaving screen
            DisposableEffect(activeEntry.tabKey) {
                onDispose {
                    val entry = latestEntry
                    val currentText = latestText
                    val currentFmt = RichTextCodec.encodeSpans(latestSpans)
                    when (entry) {
                        is TabEntry.DbNote -> {
                            if (currentText != entry.note.content || currentFmt != entry.note.formattingJson) {
                                if (currentFmt != entry.note.formattingJson) {
                                    onFlushInlineNoteContentAndFormatting(entry.note.id, currentText, currentFmt)
                                } else {
                                    onFlushInlineNoteContent(entry.note.id, currentText)
                                }
                            }
                        }
                        is TabEntry.ExtFile -> if (currentText != entry.file.content) {
                            onFlushInlineExternalContent(entry.file.uriString, currentText)
                        }
                    }
                }
            }

            fun pushUndoSnapshot() {
                val snap = TabEditSnapshot(fieldValue.text, RichTextCodec.encodeSpans(richSpans))
                if (undoStack.lastOrNull() != snap) {
                    undoStack.add(snap)
                    if (undoStack.size > 35) undoStack.removeAt(0)
                }
                redoStack.clear()
            }

            fun persistChange(newText: String, newSpans: List<RichSpan>) {
                val encoded = RichTextCodec.encodeSpans(newSpans)
                when (activeEntry) {
                    is TabEntry.DbNote -> {
                        if (encoded != activeEntry.note.formattingJson) {
                            onInlineNoteContentAndFormattingChange(activeEntry.note.id, newText, encoded)
                        } else {
                            onInlineNoteContentChange(activeEntry.note.id, newText)
                        }
                    }
                    is TabEntry.ExtFile -> {
                        onInlineExternalContentChange(activeEntry.file.uriString, newText)
                    }
                }
            }

            fun applySimpleSpanMutation(
                mutate: (List<RichSpan>, Int, Int) -> List<RichSpan>,
                fallbackTypingToggle: (RichTextStyleState) -> RichTextStyleState
            ) {
                val selStart = fieldValue.selection.min
                val selEnd = fieldValue.selection.max
                if (selEnd > selStart) {
                    pushUndoSnapshot()
                    val updated = mutate(richSpans, selStart, selEnd)
                    richSpans = updated
                    if (activeEntry is TabEntry.DbNote) {
                        onInlineNoteFormattingChange(activeEntry.note.id, RichTextCodec.encodeSpans(updated))
                    }
                    activeSimpleStyle = RichSpanEngine.styleAt(updated, selStart, selEnd)
                } else {
                    activeSimpleStyle = fallbackTypingToggle(activeSimpleStyle)
                }
            }

            fun applySmartPasteResult(
                replaceStart: Int,
                replaceEnd: Int,
                result: SmartPasteResult
            ) {
                pushUndoSnapshot()
                val oldText = fieldValue.text
                val s = replaceStart.coerceIn(0, oldText.length)
                val e = replaceEnd.coerceIn(s, oldText.length)
                when (result) {
                    is SmartPasteResult.MarkdownPaste -> {
                        val pasted = result.markdownText
                        val finalText = oldText.substring(0, s) + pasted + oldText.substring(e)
                        fieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        persistChange(finalText, richSpans)
                    }
                    is SmartPasteResult.SimpleRichPaste -> {
                        val pasted = result.plainText
                        val finalText = oldText.substring(0, s) + pasted + oldText.substring(e)
                        val updatedSpans = RichSpanEngine.replaceRangeWithFormatted(
                            existingSpans = richSpans,
                            oldLength = oldText.length,
                            replaceStart = s,
                            replaceEnd = e,
                            insertedLength = pasted.length,
                            insertedSpans = result.spans
                        )
                        richSpans = updatedSpans
                        fieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        persistChange(finalText, if (activeEntry.noteType == NoteType.SIMPLE) updatedSpans else richSpans)
                    }
                    is SmartPasteResult.ImagePaste -> {
                        // Image attachments are inserted in the full note editor
                    }
                }
            }

            fun handleBodyValueChange(updated: TextFieldValue, checkNativePaste: Boolean) {
                val oldText = fieldValue.text
                val newText = updated.text
                if (checkNativePaste && oldText != newText) {
                    val autoContinued = ChecklistHelper.applyListAutoContinuation(fieldValue, updated)
                    if (autoContinued != null) {
                        handleBodyValueChange(autoContinued, checkNativePaste = false)
                        return
                    }
                }
                if (checkNativePaste && uiPrefs.smartPasteEnabled && oldText != newText) {
                    val minLen = minOf(oldText.length, newText.length)
                    var prefix = 0
                    while (prefix < minLen && oldText[prefix] == newText[prefix]) {
                        prefix++
                    }
                    var suffix = 0
                    while (
                        suffix < (minLen - prefix) &&
                        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
                    ) {
                        suffix++
                    }
                    val editStart = prefix
                    val oldEditEnd = oldText.length - suffix
                    val insertedPlain = newText.substring(editStart, newText.length - suffix)
                    if (insertedPlain.length >= 2) {
                        val smartResult = SmartPasteHelper.tryMatchNativePaste(context, insertedPlain, activeEntry.noteType)
                        if (smartResult != null) {
                            applySmartPasteResult(editStart, oldEditEnd, smartResult)
                            onSmartPasteMessage(strings.smartPasteAppliedSnackbar)
                            return
                        }
                    }
                }
                if (oldText != newText) {
                    pushUndoSnapshot()
                }
                fieldValue = updated
                if (activeEntry.noteType == NoteType.SIMPLE && oldText != newText) {
                    val adjusted = RichSpanEngine.adjustSpansForTextChange(
                        spans = richSpans,
                        oldText = oldText,
                        newText = newText,
                        activeStyle = activeSimpleStyle
                    )
                    richSpans = adjusted
                    persistChange(newText, adjusted)
                } else if (oldText != newText) {
                    persistChange(newText, richSpans)
                }
            }

            val visualTransformation = remember(
                activeEntry.noteType,
                richSpans,
                effectiveFontSize,
                isDark,
                accentColor,
                chosenFont
            ) {
                if (activeEntry.noteType == NoteType.MARKDOWN) {
                    MarkdownLiveVisualTransformation(
                        baseFontSize = fontSp,
                        isDark = isDark,
                        accentColor = accentColor,
                        linkColor = accentColor,
                        codeBg = if (isDark) Color(0xFF33302B) else Color(0xFFECE6DC),
                        highlightBg = if (isDark) Color(0xFF5E4A16) else Color(0xFFFFF176).copy(alpha = 0.55f),
                        mutedSyntaxColor = if (isDark) Color(0xFF8C8479) else Color(0xFF938B80),
                        bodyFontFamily = chosenFont
                    )
                } else {
                    SimpleRichTextVisualTransformation(
                        spans = richSpans,
                        baseFontSize = fontSp,
                        isDark = isDark,
                        accentColor = accentColor,
                        linkColor = accentColor,
                        mutedColor = if (isDark) Color(0xFF8C8479) else Color(0xFF8C857B)
                    )
                }
            }

            val showPreview = isPreviewMode || isReadOnly

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(contentBg)
                    .imePadding()
                    .navigationBarsPadding()
                    .testTag("tab_fullscreen_pane")
            ) {
                if (showPreview) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = bottomContentPadding + 24.dp)
                    ) {
                        if (fieldValue.text.isBlank()) {
                            Text(
                                text = strings.simpleBodyPlaceholder,
                                style = bodyTextStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                )
                            )
                        } else {
                            MarkdownRenderer(
                                markdown = fieldValue.text,
                                onToggleCheckbox = { lineIndex ->
                                    if (!isReadOnly) {
                                        val lines = fieldValue.text.lines().toMutableList()
                                        if (lineIndex in lines.indices) {
                                            val line = lines[lineIndex]
                                            lines[lineIndex] = when {
                                                line.trimStart().startsWith("- [ ] ") -> line.replaceFirst("- [ ] ", "- [x] ")
                                                line.trimStart().startsWith("- [x] ", ignoreCase = true) ->
                                                    line.replaceFirst("- [x] ", "- [ ] ", ignoreCase = true)
                                                line.trimStart().startsWith("☐ ") -> line.replaceFirst("☐ ", "☑ ")
                                                line.trimStart().startsWith("☑ ") -> line.replaceFirst("☑ ", "☐ ")
                                                else -> line
                                            }
                                            val nextText = lines.joinToString("\n")
                                            pushUndoSnapshot()
                                            fieldValue = fieldValue.copy(text = nextText)
                                            persistChange(nextText, richSpans)
                                        }
                                    } else {
                                        when (activeEntry) {
                                            is TabEntry.DbNote -> onOpenDbNote(activeEntry.note.id)
                                            is TabEntry.ExtFile -> onOpenExternalFile(activeEntry.file.uriString)
                                        }
                                    }
                                },
                                richSpans = if (activeEntry.noteType == NoteType.SIMPLE) richSpans else emptyList(),
                                baseFontSizeSp = effectiveFontSize.bodySp.toFloat(),
                                isDark = isDark,
                                attachments = (activeEntry as? TabEntry.DbNote)?.note?.attachments.orEmpty(),
                                imageAttachmentManager = rememberImageAttachmentManager(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else if (isChecklistMode) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp)
                    ) {
                        InteractiveChecklistEditor(
                            content = fieldValue.text,
                            noteType = activeEntry.noteType,
                            accentColor = accentColor,
                            bodyTextStyle = bodyTextStyle,
                            readOnly = isReadOnly,
                            onContentChange = { updatedText ->
                                pushUndoSnapshot()
                                fieldValue = TextFieldValue(updatedText, TextRange(updatedText.length))
                                persistChange(updatedText, richSpans)
                            },
                            onSwitchToTextMode = onToggleChecklistMode
                        )
                    }
                } else {
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { updated -> handleBodyValueChange(updated, checkNativePaste = true) },
                        textStyle = bodyTextStyle,
                        visualTransformation = visualTransformation,
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp)
                            .defaultMinSize(minHeight = 200.dp)
                            .testTag("tab_fullscreen_editor_input"),
                        decorationBox = { inner ->
                            if (fieldValue.text.isEmpty()) {
                                Text(
                                    text = if (activeEntry.noteType == NoteType.MARKDOWN) {
                                        strings.markdownBodyPlaceholder
                                    } else {
                                        strings.simpleBodyPlaceholder
                                    },
                                    style = bodyTextStyle.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    )
                                )
                            }
                            inner()
                        }
                    )

                    val uriHandler = LocalUriHandler.current
                    val cursorDetectedLink = remember(
                        fieldValue.text,
                        fieldValue.selection,
                        activeEntry.noteType,
                        richSpans
                    ) {
                        LinkDetectorHelper.findLinkAtOffset(
                            text = fieldValue.text,
                            offset = fieldValue.selection.start,
                            isMarkdown = activeEntry.noteType == NoteType.MARKDOWN,
                            richSpans = if (activeEntry.noteType == NoteType.SIMPLE) richSpans else emptyList()
                        )
                    }
                    var tabLinkEditorState by remember(activeEntry.tabKey) { mutableStateOf<EditorLinkDraft?>(null) }
                    fun openTabLinkDialog(explicitExisting: DetectedLink? = cursorDetectedLink) {
                        if (explicitExisting != null) {
                            tabLinkEditorState = EditorLinkDraft(
                                initialLabel = explicitExisting.label,
                                initialUrl = explicitExisting.url,
                                selectionStart = explicitExisting.start,
                                selectionEnd = explicitExisting.end,
                                existingLink = explicitExisting
                            )
                            return
                        }
                        val selMin = fieldValue.selection.min
                        val selMax = fieldValue.selection.max
                        if (selMax > selMin) {
                            val selectedText = fieldValue.text.substring(selMin, selMax)
                            tabLinkEditorState = EditorLinkDraft(
                                initialLabel = selectedText,
                                initialUrl = LinkDetectorHelper.normalizeUserLinkInput(selectedText) ?: "",
                                selectionStart = selMin,
                                selectionEnd = selMax,
                                existingLink = null
                            )
                        } else {
                            val bareToken = LinkDetectorHelper.findBareDomainTokenAt(fieldValue.text, selMin)
                            tabLinkEditorState = if (bareToken != null) {
                                EditorLinkDraft(
                                    initialLabel = bareToken.label,
                                    initialUrl = bareToken.url,
                                    selectionStart = bareToken.start,
                                    selectionEnd = bareToken.end,
                                    existingLink = null
                                )
                            } else {
                                EditorLinkDraft(
                                    initialLabel = "",
                                    initialUrl = "",
                                    selectionStart = selMin,
                                    selectionEnd = selMax,
                                    existingLink = null
                                )
                            }
                        }
                    }

                    DetectedLinkBar(
                        link = cursorDetectedLink,
                        onOpenUrl = { url ->
                            val target = LinkDetectorHelper.normalizeUrl(url) ?: url
                            runCatching { uriHandler.openUri(target) }.onFailure {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                            }
                        },
                        onCopyUrl = { url ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("URL", url))
                            Toast.makeText(context, strings.linkCopiedToast, Toast.LENGTH_SHORT).show()
                        },
                        onEditLink = { existing -> openTabLinkDialog(existing) }
                    )

                    MarkdownToolbar(
                        noteType = activeEntry.noteType,
                        value = fieldValue,
                        onValueChange = { updated -> handleBodyValueChange(updated, checkNativePaste = false) },
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        onUndo = {
                            val prev = undoStack.removeLastOrNull()
                            if (prev != null) {
                                redoStack.add(TabEditSnapshot(fieldValue.text, RichTextCodec.encodeSpans(richSpans)))
                                val decoded = RichTextCodec.decodeSpans(prev.formattingJson)
                                richSpans = decoded
                                fieldValue = TextFieldValue(prev.content, TextRange(prev.content.length))
                                persistChange(prev.content, decoded)
                            }
                        },
                        onRedo = {
                            val next = redoStack.removeLastOrNull()
                            if (next != null) {
                                undoStack.add(TabEditSnapshot(fieldValue.text, RichTextCodec.encodeSpans(richSpans)))
                                val decoded = RichTextCodec.decodeSpans(next.formattingJson)
                                richSpans = decoded
                                fieldValue = TextFieldValue(next.content, TextRange(next.content.length))
                                persistChange(next.content, decoded)
                            }
                        },
                        activeSimpleStyle = activeSimpleStyle,
                        onToggleSimpleBold = {
                            applySimpleSpanMutation(
                                mutate = { list, s, e ->
                                    RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.bold }) { sp, v -> sp.copy(bold = v) }
                                },
                                fallbackTypingToggle = { it.copy(bold = !it.bold) }
                            )
                        },
                        onToggleSimpleItalic = {
                            applySimpleSpanMutation(
                                mutate = { list, s, e ->
                                    RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.italic }) { sp, v -> sp.copy(italic = v) }
                                },
                                fallbackTypingToggle = { it.copy(italic = !it.italic) }
                            )
                        },
                        onToggleSimpleUnderline = {
                            applySimpleSpanMutation(
                                mutate = { list, s, e ->
                                    RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.underline }) { sp, v -> sp.copy(underline = v) }
                                },
                                fallbackTypingToggle = { it.copy(underline = !it.underline) }
                            )
                        },
                        onToggleSimpleStrike = {
                            applySimpleSpanMutation(
                                mutate = { list, s, e ->
                                    RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.strikethrough }) { sp, v -> sp.copy(strikethrough = v) }
                                },
                                fallbackTypingToggle = { it.copy(strikethrough = !it.strikethrough) }
                            )
                        },
                        onSetSimpleTextColor = { hex ->
                            applySimpleSpanMutation(
                                mutate = { list, s, e ->
                                    RichSpanEngine.applyStyleValue(list, s, e) { sp -> sp.copy(textColorHex = hex) }
                                },
                                fallbackTypingToggle = { it.copy(textColorHex = hex) }
                            )
                        },
                        onSetSimpleHighlight = { hex ->
                            applySimpleSpanMutation(
                                mutate = { list, s, e ->
                                    RichSpanEngine.applyStyleValue(list, s, e) { sp -> sp.copy(highlightHex = hex) }
                                },
                                fallbackTypingToggle = { it.copy(highlightHex = hex) }
                            )
                        },
                        onSetSimpleFontScale = { scale ->
                            val selStart = fieldValue.selection.min
                            val selEnd = fieldValue.selection.max
                            if (selEnd > selStart) {
                                pushUndoSnapshot()
                                val updated = RichSpanEngine.applyStyleValue(richSpans, selStart, selEnd) { sp ->
                                    sp.copy(fontScale = scale)
                                }
                                richSpans = updated
                                if (activeEntry is TabEntry.DbNote) {
                                    onInlineNoteFormattingChange(activeEntry.note.id, RichTextCodec.encodeSpans(updated))
                                }
                                activeSimpleStyle = activeSimpleStyle.copy(fontScale = scale)
                            } else {
                                val text = fieldValue.text
                                val cursor = selStart.coerceIn(0, text.length)
                                val lineStart = text.lastIndexOf('\n', cursor - 1).let { if (it < 0) 0 else it + 1 }
                                val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
                                if (lineEnd > lineStart) {
                                    pushUndoSnapshot()
                                    val updated = RichSpanEngine.applyStyleValue(richSpans, lineStart, lineEnd) { sp ->
                                        sp.copy(fontScale = scale)
                                    }
                                    richSpans = updated
                                    if (activeEntry is TabEntry.DbNote) {
                                        onInlineNoteFormattingChange(activeEntry.note.id, RichTextCodec.encodeSpans(updated))
                                    }
                                }
                                activeSimpleStyle = activeSimpleStyle.copy(fontScale = scale)
                            }
                        },
                        onClearSimpleFormatting = {
                            val selStart = fieldValue.selection.min
                            val selEnd = fieldValue.selection.max
                            if (selEnd > selStart) {
                                pushUndoSnapshot()
                                val updated = RichSpanEngine.clearAllFormatting(richSpans, selStart, selEnd)
                                richSpans = updated
                                if (activeEntry is TabEntry.DbNote) {
                                    onInlineNoteFormattingChange(activeEntry.note.id, RichTextCodec.encodeSpans(updated))
                                }
                            }
                            activeSimpleStyle = RichTextStyleState()
                        },
                        onSmartPaste = {
                            val result = SmartPasteHelper.readSmartClipboard(context, activeEntry.noteType)
                            if (result != null) {
                                applySmartPasteResult(
                                    replaceStart = fieldValue.selection.min,
                                    replaceEnd = fieldValue.selection.max,
                                    result = result
                                )
                                onSmartPasteMessage(strings.smartPasteAppliedSnackbar)
                            }
                        },
                        hasActiveLink = cursorDetectedLink != null,
                        onOpenLinkEditor = { openTabLinkDialog(cursorDetectedLink) }
                    )

                    val draft = tabLinkEditorState
                    if (draft != null) {
                        InsertEditLinkDialog(
                            initialLabel = draft.initialLabel,
                            initialUrl = draft.initialUrl,
                            isEditingExisting = draft.existingLink != null,
                            onDismiss = { tabLinkEditorState = null },
                            onConfirm = { labelInput, urlInput ->
                                val result = LinkDetectorHelper.applyLinkEdit(
                                    text = fieldValue.text,
                                    spans = richSpans,
                                    isMarkdown = activeEntry.noteType == NoteType.MARKDOWN,
                                    selectionStart = draft.selectionStart,
                                    selectionEnd = draft.selectionEnd,
                                    existingLink = draft.existingLink,
                                    labelInput = labelInput,
                                    urlInput = urlInput
                                )
                                if (result != null) {
                                    pushUndoSnapshot()
                                    val (newText, newSpans) = result
                                    val oldLen = fieldValue.text.length
                                    val replaceEnd = (draft.existingLink?.end ?: draft.selectionEnd).coerceIn(0, oldLen)
                                    val newCursor = (newText.length - (oldLen - replaceEnd)).coerceIn(0, newText.length)
                                    richSpans = newSpans
                                    fieldValue = TextFieldValue(newText, TextRange(newCursor))
                                    persistChange(newText, newSpans)
                                }
                                tabLinkEditorState = null
                            },
                            onRemove = if (draft.existingLink != null) {
                                {
                                    pushUndoSnapshot()
                                    val (newText, newSpans) = LinkDetectorHelper.removeLink(
                                        text = fieldValue.text,
                                        spans = richSpans,
                                        isMarkdown = activeEntry.noteType == NoteType.MARKDOWN,
                                        existingLink = draft.existingLink
                                    )
                                    richSpans = newSpans
                                    val safeSel = fieldValue.selection.start.coerceIn(0, newText.length)
                                    fieldValue = TextFieldValue(newText, TextRange(safeSel))
                                    persistChange(newText, newSpans)
                                    tabLinkEditorState = null
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

