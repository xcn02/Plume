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
import androidx.compose.ui.platform.testTag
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
                if (note.content.isNotBlank()) {
                    Text(
                        text = note.content.replace("\n", " ").trim(),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerticalTabsWorkspace(
    pinnedNotes: List<Note>,
    otherNotes: List<Note>,
    externalOpenFiles: List<ExternalWorkspaceFile>,
    uiPrefs: AppUiPreferences,
    selectedTabKey: String?,
    onSelectTabKey: (String?) -> Unit,
    onActiveEntryChanged: (TabEntry?) -> Unit,
    onInlineNoteContentChange: (String, String) -> Unit,
    onFlushInlineNoteContent: (String, String) -> Unit,
    onInlineExternalContentChange: (String, String) -> Unit,
    onFlushInlineExternalContent: (String, String) -> Unit,
    onLongPressDbTab: (Note) -> Unit,
    onOpenDbNote: (String) -> Unit,
    onOpenExternalFile: (String) -> Unit,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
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

        // Full-screen directly editable note canvas below the tabs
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
            val latestText by rememberUpdatedState(fieldValue.text)
            val latestEntry by rememberUpdatedState(activeEntry)

            // Sync if underlying note changes externally (e.g., from Sync or EditorRoute)
            LaunchedEffect(activeEntry.tabKey, sourceContent) {
                if (fieldValue.text != sourceContent) {
                    fieldValue = TextFieldValue(sourceContent)
                }
            }

            // Flush unsaved edits immediately when switching away from this tab or leaving screen
            DisposableEffect(activeEntry.tabKey) {
                onDispose {
                    val entry = latestEntry
                    val currentText = latestText
                    when (entry) {
                        is TabEntry.DbNote -> if (currentText != entry.note.content) {
                            onFlushInlineNoteContent(entry.note.id, currentText)
                        }
                        is TabEntry.ExtFile -> if (currentText != entry.file.content) {
                            onFlushInlineExternalContent(entry.file.uriString, currentText)
                        }
                    }
                }
            }

            val richSpans = remember(activeEntry) {
                if (activeEntry is TabEntry.DbNote && activeEntry.note.type == NoteType.SIMPLE) {
                    RichTextCodec.decodeSpans(activeEntry.note.formattingJson)
                } else {
                    emptyList()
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

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(contentBg)
                    .imePadding()
                    .testTag("tab_fullscreen_pane")
            ) {
                if (isReadOnly) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = bottomContentPadding + 24.dp)
                    ) {
                        if (sourceContent.isBlank()) {
                            Text(
                                text = strings.simpleBodyPlaceholder,
                                style = bodyTextStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                )
                            )
                        } else {
                            MarkdownRenderer(
                                markdown = sourceContent,
                                onToggleCheckbox = {
                                    when (activeEntry) {
                                        is TabEntry.DbNote -> onOpenDbNote(activeEntry.note.id)
                                        is TabEntry.ExtFile -> onOpenExternalFile(activeEntry.file.uriString)
                                    }
                                },
                                richSpans = richSpans,
                                baseFontSizeSp = effectiveFontSize.bodySp.toFloat(),
                                isDark = isDark,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { updated ->
                            val textChanged = updated.text != fieldValue.text
                            fieldValue = updated
                            if (textChanged) {
                                when (activeEntry) {
                                    is TabEntry.DbNote -> onInlineNoteContentChange(activeEntry.note.id, updated.text)
                                    is TabEntry.ExtFile -> onInlineExternalContentChange(activeEntry.file.uriString, updated.text)
                                }
                            }
                        },
                        textStyle = bodyTextStyle,
                        visualTransformation = visualTransformation,
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = bottomContentPadding + 24.dp)
                            .defaultMinSize(minHeight = 360.dp)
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
                }
            }
        }
    }
}

