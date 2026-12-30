package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import com.example.data.model.PlumeDocument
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
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                val compactPreview = MarkdownExcerptHelper.clean(note.content)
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
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
            IconButton(onClick = onTogglePin) {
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
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = if (isCompact) 6.dp else 9.dp, bottom = if (isCompact) 6.dp else 9.dp),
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
                IconButton(onClick = onUnpin) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.unkeepFileOpenAction,
                        modifier = Modifier.size(16.dp)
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

data class EditorLinkDraft(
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
    onInlineNoteDocumentChange: (String, PlumeDocument) -> Unit = { _, _ -> },
    onFlushInlineNoteDocument: (String, PlumeDocument) -> Unit = { _, _ -> },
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
    val uriHandler = LocalUriHandler.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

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

            fun openUrlSafe(rawUrl: String) {
                val parsed = InternalLinkHelper.parseLink(rawUrl)
                if (parsed != null) {
                    onOpenDbNote(parsed.noteId)
                    return
                }
                val target = LinkDetectorHelper.normalizeUrl(rawUrl) ?: rawUrl
                runCatching { uriHandler.openUri(target) }.onFailure {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                }
            }

            val showPreview = isPreviewMode || isReadOnly

            when (activeEntry) {
                is TabEntry.DbNote -> {
                    val note = activeEntry.note
                    val initialDoc = remember(activeEntry.tabKey) {
                        BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
                    }
                    val docUndoStack = remember(activeEntry.tabKey) { mutableStateListOf<PlumeDocument>() }
                    val docRedoStack = remember(activeEntry.tabKey) { mutableStateListOf<PlumeDocument>() }
                    val latestNoteId by rememberUpdatedState(note.id)
                    val latestOnChange by rememberUpdatedState(onInlineNoteDocumentChange)
                    val latestOnFlush by rememberUpdatedState(onFlushInlineNoteDocument)

                    lateinit var blockController: BlockEditorController
                    blockController = remember(activeEntry.tabKey) {
                        BlockEditorController(
                            initialDocument = initialDoc,
                            onDocumentChanged = { nextDoc ->
                                docUndoStack.add(blockController.document)
                                if (docUndoStack.size > 35) docUndoStack.removeAt(0)
                                docRedoStack.clear()
                                latestOnChange(latestNoteId, nextDoc)
                            }
                        )
                    }

                    LaunchedEffect(activeEntry.tabKey, note.documentJson, note.content) {
                        val decoded = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
                        blockController.syncExternalDocument(decoded)
                    }

                    DisposableEffect(activeEntry.tabKey) {
                        onDispose {
                            latestOnFlush(latestNoteId, blockController.document)
                        }
                    }

                    var tabLinkEditorState by remember(activeEntry.tabKey) { mutableStateOf<EditorLinkDraft?>(null) }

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
                                PlumeDocumentRenderer(
                                    document = blockController.document,
                                    onToggleChecklistItem = { blockId, itemId ->
                                        if (!isReadOnly) {
                                            val curDoc = blockController.document
                                            val nextBlocks = curDoc.blocks.map { blk ->
                                                if (blk is com.example.data.model.ListBlock && blk.id == blockId) {
                                                    blk.copy(items = blk.items.map { item ->
                                                        if (item.id == itemId) item.copy(checked = !item.checked) else item
                                                    })
                                                } else blk
                                            }
                                            val nextDoc = curDoc.copy(blocks = nextBlocks)
                                            blockController.syncExternalDocument(nextDoc)
                                            onFlushInlineNoteDocument(note.id, nextDoc)
                                        } else {
                                            onOpenDbNote(note.id)
                                        }
                                    },
                                    baseFontSizeSp = effectiveFontSize.bodySp.toFloat(),
                                    isDark = isDark,
                                    attachments = note.attachments,
                                    imageAttachmentManager = rememberImageAttachmentManager(),
                                    onOpenInternalLink = { parsed -> onOpenDbNote(parsed.noteId) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else if (isChecklistMode) {
                            val checklistMd = remember(blockController.document) {
                                BlockDocumentCodec.toMarkdown(blockController.document)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp)
                            ) {
                                InteractiveChecklistEditor(
                                    content = checklistMd,
                                    noteType = NoteType.MARKDOWN,
                                    accentColor = accentColor,
                                    bodyTextStyle = bodyTextStyle,
                                    readOnly = isReadOnly,
                                    onContentChange = { updatedText ->
                                        val nextDoc = BlockDocumentCodec.fromMarkdown(
                                            markdown = updatedText,
                                            existingDoc = blockController.document,
                                            attachments = note.attachments
                                        )
                                        docUndoStack.add(blockController.document)
                                        if (docUndoStack.size > 35) docUndoStack.removeAt(0)
                                        docRedoStack.clear()
                                        blockController.syncExternalDocument(nextDoc)
                                        onInlineNoteDocumentChange(note.id, nextDoc)
                                    },
                                    onSwitchToTextMode = onToggleChecklistMode
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp)
                            ) {
                                VisualBlockEditor(
                                    controller = blockController,
                                    attachments = note.attachments,
                                    imageAttachmentManager = rememberImageAttachmentManager(),
                                    vaultKey = null,
                                    readOnly = isReadOnly,
                                    bodyTextStyle = bodyTextStyle,
                                    accentColor = accentColor,
                                    isDark = isDark,
                                    onOpenUrl = { url -> openUrlSafe(url) },
                                    onSmartPasteDetected = {
                                        onSmartPasteMessage(strings.smartPasteAppliedSnackbar)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 200.dp)
                                        .testTag("tab_fullscreen_editor_input")
                                )
                            }

                            val detectedLink = blockController.activeLink
                            DetectedLinkBar(
                                link = detectedLink,
                                onOpenUrl = { url -> openUrlSafe(url) },
                                onCopyUrl = { url ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", url))
                                    Toast.makeText(context, strings.linkCopiedToast, Toast.LENGTH_SHORT).show()
                                },
                                onEditLink = { existing ->
                                    tabLinkEditorState = EditorLinkDraft(
                                        initialLabel = existing.label,
                                        initialUrl = existing.url,
                                        selectionStart = existing.start,
                                        selectionEnd = existing.end,
                                        existingLink = existing
                                    )
                                }
                            )

                            BlockToolbar(
                                controller = blockController,
                                canUndo = docUndoStack.isNotEmpty(),
                                canRedo = docRedoStack.isNotEmpty(),
                                onUndo = {
                                    val prev = docUndoStack.removeLastOrNull()
                                    if (prev != null) {
                                        docRedoStack.add(blockController.document)
                                        blockController.syncExternalDocument(prev)
                                        onInlineNoteDocumentChange(note.id, prev)
                                    }
                                },
                                onRedo = {
                                    val next = docRedoStack.removeLastOrNull()
                                    if (next != null) {
                                        docUndoStack.add(blockController.document)
                                        blockController.syncExternalDocument(next)
                                        onInlineNoteDocumentChange(note.id, next)
                                    }
                                },
                                onSmartPaste = {
                                    val result = SmartPasteHelper.readSmartClipboard(context, NoteType.SIMPLE)
                                    if (result != null && result !is SmartPasteResult.ImagePaste) {
                                        blockController.applySmartPaste(result)
                                        onSmartPasteMessage(strings.smartPasteAppliedSnackbar)
                                    }
                                },
                                onOpenLinkEditor = {
                                    tabLinkEditorState = blockController.buildLinkDraft()
                                }
                            )

                            val draft = tabLinkEditorState
                            if (draft != null) {
                                InsertEditLinkDialog(
                                    initialLabel = draft.initialLabel,
                                    initialUrl = draft.initialUrl,
                                    isEditingExisting = draft.existingLink != null,
                                    onDismiss = { tabLinkEditorState = null },
                                    onConfirm = { labelInput, urlInput ->
                                        blockController.applyLinkEdit(labelInput, urlInput)
                                        tabLinkEditorState = null
                                    },
                                    onRemove = if (draft.existingLink != null) {
                                        {
                                            blockController.removeActiveLink()
                                            tabLinkEditorState = null
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                }

                is TabEntry.ExtFile -> {
                    val sourceContent = activeEntry.file.content
                    var fieldValue by remember(activeEntry.tabKey) {
                        mutableStateOf(TextFieldValue(sourceContent))
                    }
                    val undoStack = remember(activeEntry.tabKey) { mutableStateListOf<String>() }
                    val redoStack = remember(activeEntry.tabKey) { mutableStateListOf<String>() }
                    val latestText by rememberUpdatedState(fieldValue.text)
                    val latestUri by rememberUpdatedState(activeEntry.file.uriString)
                    val latestOriginal by rememberUpdatedState(activeEntry.file.content)

                    LaunchedEffect(activeEntry.tabKey, sourceContent) {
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
                    }

                    DisposableEffect(activeEntry.tabKey) {
                        onDispose {
                            if (latestText != latestOriginal) {
                                onFlushInlineExternalContent(latestUri, latestText)
                            }
                        }
                    }

                    fun pushUndo() {
                        if (undoStack.lastOrNull() != fieldValue.text) {
                            undoStack.add(fieldValue.text)
                            if (undoStack.size > 35) undoStack.removeAt(0)
                        }
                        redoStack.clear()
                    }

                    fun handleExtChange(updated: TextFieldValue, checkNativePaste: Boolean) {
                        val oldText = fieldValue.text
                        val newText = updated.text
                        if (checkNativePaste && oldText != newText) {
                            val autoContinued = ChecklistHelper.applyListAutoContinuation(fieldValue, updated)
                            if (autoContinued != null) {
                                handleExtChange(autoContinued, checkNativePaste = false)
                                return
                            }
                        }
                        if (oldText != newText) pushUndo()
                        fieldValue = updated
                        if (oldText != newText) {
                            onInlineExternalContentChange(activeEntry.file.uriString, newText)
                        }
                    }

                    val visualTransformation = remember(effectiveFontSize, isDark, accentColor, chosenFont) {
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
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(contentBg)
                            .imePadding()
                            .navigationBarsPadding()
                            .testTag("tab_fullscreen_pane")
                    ) {
                        if (showPreview) {
                            val extDoc = remember(fieldValue.text) {
                                BlockDocumentCodec.fromMarkdown(fieldValue.text)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = bottomContentPadding + 24.dp)
                            ) {
                                PlumeDocumentRenderer(
                                    document = extDoc,
                                    onToggleChecklistItem = { blockId, itemId ->
                                        val nextBlocks = extDoc.blocks.map { blk ->
                                            if (blk is com.example.data.model.ListBlock && blk.id == blockId) {
                                                blk.copy(items = blk.items.map { item ->
                                                    if (item.id == itemId) item.copy(checked = !item.checked) else item
                                                })
                                            } else blk
                                        }
                                        val nextText = BlockDocumentCodec.toMarkdown(extDoc.copy(blocks = nextBlocks))
                                        pushUndo()
                                        fieldValue = fieldValue.copy(text = nextText)
                                        onInlineExternalContentChange(activeEntry.file.uriString, nextText)
                                    },
                                    baseFontSizeSp = effectiveFontSize.bodySp.toFloat(),
                                    isDark = isDark,
                                    modifier = Modifier.fillMaxWidth()
                                )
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
                                    readOnly = false,
                                    onContentChange = { updatedText ->
                                        pushUndo()
                                        fieldValue = TextFieldValue(updatedText, TextRange(updatedText.length))
                                        onInlineExternalContentChange(activeEntry.file.uriString, updatedText)
                                    },
                                    onSwitchToTextMode = onToggleChecklistMode
                                )
                            }
                        } else {
                            BasicTextField(
                                value = fieldValue,
                                onValueChange = { updated -> handleExtChange(updated, checkNativePaste = true) },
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
                                            text = strings.markdownBodyPlaceholder,
                                            style = bodyTextStyle.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            )
                                        )
                                    }
                                    inner()
                                }
                            )

                            val cursorDetectedLink = remember(fieldValue.text, fieldValue.selection) {
                                LinkDetectorHelper.findLinkAtOffset(
                                    text = fieldValue.text,
                                    offset = fieldValue.selection.start,
                                    isMarkdown = true,
                                    richSpans = emptyList()
                                )
                            }
                            var tabLinkEditorState by remember(activeEntry.tabKey) { mutableStateOf<EditorLinkDraft?>(null) }
                            fun openExtLinkDialog(explicitExisting: DetectedLink? = cursorDetectedLink) {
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
                                tabLinkEditorState = if (selMax > selMin) {
                                    val selectedText = fieldValue.text.substring(selMin, selMax)
                                    EditorLinkDraft(
                                        initialLabel = selectedText,
                                        initialUrl = LinkDetectorHelper.normalizeUserLinkInput(selectedText) ?: "",
                                        selectionStart = selMin,
                                        selectionEnd = selMax,
                                        existingLink = null
                                    )
                                } else {
                                    EditorLinkDraft("", "", selMin, selMax, null)
                                }
                            }

                            DetectedLinkBar(
                                link = cursorDetectedLink,
                                onOpenUrl = { url -> openUrlSafe(url) },
                                onCopyUrl = { url ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", url))
                                    Toast.makeText(context, strings.linkCopiedToast, Toast.LENGTH_SHORT).show()
                                },
                                onEditLink = { existing -> openExtLinkDialog(existing) }
                            )

                            MarkdownToolbar(
                                noteType = NoteType.MARKDOWN,
                                value = fieldValue,
                                onValueChange = { updated -> handleExtChange(updated, checkNativePaste = false) },
                                canUndo = undoStack.isNotEmpty(),
                                canRedo = redoStack.isNotEmpty(),
                                onUndo = {
                                    val prev = undoStack.removeLastOrNull()
                                    if (prev != null) {
                                        redoStack.add(fieldValue.text)
                                        fieldValue = TextFieldValue(prev, TextRange(prev.length))
                                        onInlineExternalContentChange(activeEntry.file.uriString, prev)
                                    }
                                },
                                onRedo = {
                                    val next = redoStack.removeLastOrNull()
                                    if (next != null) {
                                        undoStack.add(fieldValue.text)
                                        fieldValue = TextFieldValue(next, TextRange(next.length))
                                        onInlineExternalContentChange(activeEntry.file.uriString, next)
                                    }
                                },
                                hasActiveLink = cursorDetectedLink != null,
                                onOpenLinkEditor = { openExtLinkDialog(cursorDetectedLink) }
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
                                            spans = emptyList(),
                                            isMarkdown = true,
                                            selectionStart = draft.selectionStart,
                                            selectionEnd = draft.selectionEnd,
                                            existingLink = draft.existingLink,
                                            labelInput = labelInput,
                                            urlInput = urlInput
                                        )
                                        if (result != null) {
                                            pushUndo()
                                            val (newText, _) = result
                                            fieldValue = TextFieldValue(newText, TextRange(newText.length))
                                            onInlineExternalContentChange(activeEntry.file.uriString, newText)
                                        }
                                        tabLinkEditorState = null
                                    },
                                    onRemove = if (draft.existingLink != null) {
                                        {
                                            pushUndo()
                                            val (newText, _) = LinkDetectorHelper.removeLink(
                                                text = fieldValue.text,
                                                spans = emptyList(),
                                                isMarkdown = true,
                                                existingLink = draft.existingLink
                                            )
                                            fieldValue = TextFieldValue(newText, TextRange(fieldValue.selection.start.coerceIn(0, newText.length)))
                                            onInlineExternalContentChange(activeEntry.file.uriString, newText)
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
    }
}


