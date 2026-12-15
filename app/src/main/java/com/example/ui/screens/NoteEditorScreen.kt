package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.NoteColor
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.sync.NoteExportFormat
import com.example.data.sync.NoteExportFormatter
import com.example.ui.components.ChecklistHelper
import com.example.ui.components.ColorPickerSheet
import com.example.ui.components.InNoteSearchHelper
import com.example.ui.components.InteractiveChecklistEditor
import com.example.ui.components.MarkdownLiveVisualTransformation
import com.example.ui.components.MarkdownRenderer
import com.example.ui.components.MarkdownToolbar
import com.example.ui.components.NoteExportDialog
import com.example.ui.components.NotePropertiesSheet
import com.example.ui.components.RichSpan
import com.example.ui.components.RichSpanEngine
import com.example.ui.components.RichTextCodec
import com.example.ui.components.RichTextStyleState
import com.example.ui.components.SimpleRichTextVisualTransformation
import com.example.ui.components.SmartColorAdvisor
import com.example.ui.components.SmartPasteHelper
import com.example.ui.components.SmartPasteResult
import com.example.ui.components.TemplateEditorDialog
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.viewmodel.EditorUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
    uiState: EditorUiState,
    uiPrefs: com.example.data.local.AppUiPreferences,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onContentAndFormattingChange: (String, String) -> Unit,
    onFormattingChange: (String) -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onAutoColorCheck: () -> Unit = {},
    onSetType: (NoteType) -> Unit,
    onSelectColor: (NoteColor) -> Unit,
    onSetFontStyleOverride: (EditorFontStyle?) -> Unit,
    onSetFontSizeOverride: (EditorFontSize?) -> Unit,
    onToggleReadOnly: () -> Unit,
    onTogglePin: () -> Unit,
    onTogglePreview: () -> Unit,
    onToggleChecklistMode: () -> Unit = {},
    onToggleCheckbox: (Int) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onMoveVault: (Boolean) -> Unit,
    onShareNote: suspend () -> Intent?,
    onShareExport: suspend (NoteExportFormat) -> Intent? = { null },
    onExportToUri: (Uri, NoteExportFormat) -> Unit = { _, _ -> },
    onDeleteNote: () -> Unit,
    onSaveCopyToPlume: () -> Unit = {},
    onSaveExternalAs: (Uri) -> Unit = {},
    onToggleKeepExternalOpen: () -> Unit = {},
    onSaveAsTemplate: (NoteTemplate) -> Unit = {},
    onClearStatus: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) onSaveExternalAs(uri)
    }
    var pendingExportFormat by remember { mutableStateOf(NoteExportFormat.MARKDOWN) }
    val exportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) onExportToUri(uri, pendingExportFormat)
    }
    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) onExportToUri(uri, pendingExportFormat)
    }
    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) onExportToUri(uri, pendingExportFormat)
    }
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) onExportToUri(uri, pendingExportFormat)
    }

    var showColorSheet by remember { mutableStateOf(false) }
    var showPropertiesSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var newTagInput by remember { mutableStateOf("") }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }

    BackHandler {
        onBack()
    }

    when (uiState) {
        EditorUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is EditorUiState.Error -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(uiState.message, style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = onBack) { Text(strings.cancel) }
                }
            }
        }

        is EditorUiState.Ready -> {
            val note = uiState.note
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val surfaceColor = note.color.containerColor(isDark)

            var bodyFieldValue by remember(note.id) {
                mutableStateOf(TextFieldValue(note.content))
            }
            var richSpans by remember(note.id) {
                mutableStateOf(RichTextCodec.decodeSpans(note.formattingJson))
            }
            var activeSimpleStyle by remember(note.id) {
                mutableStateOf(RichTextStyleState())
            }
            var showFindBar by remember(note.id) { mutableStateOf(false) }
            var findQuery by remember(note.id) { mutableStateOf("") }
            var activeMatchIdx by remember(note.id) { mutableIntStateOf(0) }
            val editorScrollState = rememberScrollState()
            var bodyTextLayout by remember(note.id) { mutableStateOf<TextLayoutResult?>(null) }
            var bodyTopY by remember(note.id) { mutableFloatStateOf(0f) }

            val searchMatches = remember(note.content, findQuery, showFindBar) {
                if (showFindBar) InNoteSearchHelper.findMatches(note.content, findQuery) else emptyList()
            }
            LaunchedEffect(searchMatches.size) {
                activeMatchIdx = if (searchMatches.isEmpty()) 0 else activeMatchIdx.coerceIn(0, searchMatches.lastIndex)
            }
            fun jumpToMatch(targetIndex: Int) {
                if (searchMatches.isEmpty()) return
                val wrapped = ((targetIndex % searchMatches.size) + searchMatches.size) % searchMatches.size
                activeMatchIdx = wrapped
                val layout = bodyTextLayout
                if (layout != null && !uiState.isPreviewMode && !uiState.isChecklistMode) {
                    val charOffset = searchMatches[wrapped].first.coerceIn(0, layout.layoutInput.text.length)
                    val rect = layout.getCursorRect(charOffset)
                    val targetScroll = (bodyTopY + rect.top - 120f).toInt().coerceAtLeast(0)
                    scope.launch { editorScrollState.animateScrollTo(targetScroll) }
                }
            }

            // Keep TextFieldValue and rich spans synced when checkboxes, mode conversion or external updates modify content
            LaunchedEffect(note.content, note.formattingJson) {
                if (bodyFieldValue.text != note.content) {
                    val maxLen = note.content.length
                    bodyFieldValue = bodyFieldValue.copy(
                        text = note.content,
                        selection = TextRange(
                            bodyFieldValue.selection.start.coerceIn(0, maxLen),
                            bodyFieldValue.selection.end.coerceIn(0, maxLen)
                        )
                    )
                }
                val decoded = RichTextCodec.decodeSpans(note.formattingJson)
                if (decoded != richSpans) {
                    richSpans = decoded
                }
            }

            // Update active typing style indicator whenever cursor/selection moves
            LaunchedEffect(bodyFieldValue.selection, richSpans, note.type) {
                if (note.type == NoteType.SIMPLE) {
                    activeSimpleStyle = RichSpanEngine.styleAt(
                        richSpans,
                        bodyFieldValue.selection.min,
                        bodyFieldValue.selection.max
                    )
                }
            }

            LaunchedEffect(uiState.statusMessage) {
                val msg = uiState.statusMessage ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                onClearStatus()
            }

            val effectiveFontStyle = note.fontStyleOverride ?: uiPrefs.editorFontStyle
            val effectiveFontSize = note.fontSizeOverride ?: uiPrefs.editorFontSize
            val chosenFont = when (effectiveFontStyle) {
                EditorFontStyle.SANS -> PlusJakartaFontFamily
                EditorFontStyle.SERIF -> FrauncesFontFamily
                EditorFontStyle.MONO -> JetBrainsMonoFontFamily
            }
            val effectiveFont = if (
                note.type == NoteType.MARKDOWN &&
                note.fontStyleOverride == null &&
                uiPrefs.editorFontStyle == EditorFontStyle.SANS
            ) {
                PlusJakartaFontFamily
            } else {
                chosenFont
            }
            val fontSp = effectiveFontSize.bodySp.sp
            val bodyTextStyle = TextStyle(
                fontFamily = effectiveFont,
                fontSize = fontSp,
                lineHeight = (effectiveFontSize.bodySp + 8).sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            fun applySimpleSpanMutation(
                mutate: (List<RichSpan>, Int, Int) -> List<RichSpan>,
                fallbackTypingToggle: (RichTextStyleState) -> RichTextStyleState
            ) {
                val selStart = bodyFieldValue.selection.min
                val selEnd = bodyFieldValue.selection.max
                if (selEnd > selStart) {
                    val updated = mutate(richSpans, selStart, selEnd)
                    richSpans = updated
                    onFormattingChange(RichTextCodec.encodeSpans(updated))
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
                val oldText = bodyFieldValue.text
                val s = replaceStart.coerceIn(0, oldText.length)
                val e = replaceEnd.coerceIn(s, oldText.length)
                when (result) {
                    is SmartPasteResult.MarkdownPaste -> {
                        val pasted = result.markdownText
                        val finalText = oldText.substring(0, s) + pasted + oldText.substring(e)
                        bodyFieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        onContentChange(finalText)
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
                        bodyFieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        if (note.type == NoteType.SIMPLE) {
                            onContentAndFormattingChange(finalText, RichTextCodec.encodeSpans(updatedSpans))
                        } else {
                            onContentChange(finalText)
                        }
                    }
                }
                if (uiPrefs.smartAutoColorEnabled) {
                    onAutoColorCheck()
                }
            }

            fun handleBodyValueChange(updated: TextFieldValue, checkNativePaste: Boolean) {
                val oldText = bodyFieldValue.text
                val newText = updated.text
                if (checkNativePaste && oldText != newText) {
                    val autoContinued = ChecklistHelper.applyListAutoContinuation(bodyFieldValue, updated)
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
                        val smartResult = SmartPasteHelper.tryMatchNativePaste(context, insertedPlain, note.type)
                        if (smartResult != null) {
                            applySmartPasteResult(editStart, oldEditEnd, smartResult)
                            scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                            return
                        }
                    }
                }
                bodyFieldValue = updated
                if (note.type == NoteType.SIMPLE && oldText != newText) {
                    val adjusted = RichSpanEngine.adjustSpansForTextChange(
                        spans = richSpans,
                        oldText = oldText,
                        newText = newText,
                        activeStyle = activeSimpleStyle
                    )
                    if (adjusted != richSpans) {
                        richSpans = adjusted
                        onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(adjusted))
                    } else {
                        onContentChange(newText)
                    }
                } else if (oldText != newText) {
                    onContentChange(newText)
                }
                if (oldText != newText && uiPrefs.smartAutoColorEnabled) {
                    onAutoColorCheck()
                }
            }

            Scaffold(
                containerColor = surfaceColor,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = surfaceColor),
                        navigationIcon = {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("editor_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.save)
                            }
                        },
                        title = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = note.type == NoteType.SIMPLE,
                                    onClick = { onSetType(NoteType.SIMPLE) },
                                    label = {
                                        Text(
                                            text = strings.simpleNote,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier.testTag("editor_mode_simple")
                                )
                                FilterChip(
                                    selected = note.type == NoteType.MARKDOWN,
                                    onClick = { onSetType(NoteType.MARKDOWN) },
                                    label = {
                                        Text(
                                            text = "MD",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier.testTag("editor_mode_markdown")
                                )
                            }
                        },
                        actions = {
                            if (!note.isReadOnly) {
                                IconButton(
                                    onClick = onToggleChecklistMode,
                                    modifier = Modifier.testTag("editor_checklist_toggle")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Checklist,
                                        contentDescription = strings.checklistModeLabel,
                                        tint = if (uiState.isChecklistMode) note.color.accent else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            IconButton(
                                onClick = onTogglePreview,
                                modifier = Modifier.testTag("editor_preview_toggle")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isPreviewMode) Icons.Default.Edit else Icons.Default.Visibility,
                                    contentDescription = if (uiState.isPreviewMode) strings.editMode else strings.previewMode,
                                    tint = if (uiState.isPreviewMode) note.color.accent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("editor_more_button")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(strings.findInNoteLabel) },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            if (showFindBar) {
                                                showFindBar = false
                                                findQuery = ""
                                            } else {
                                                showFindBar = true
                                            }
                                        },
                                        modifier = Modifier.testTag("editor_find_menu")
                                    )
                                    if (uiState.isExternalFile) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (uiState.isExternalKeptOpen) {
                                                        strings.unkeepFileOpenAction
                                                    } else {
                                                        strings.keepFileOpenAction
                                                    }
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (uiState.isExternalKeptOpen) {
                                                        Icons.Filled.PushPin
                                                    } else {
                                                        Icons.Outlined.PushPin
                                                    },
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onToggleKeepExternalOpen()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.saveAsAction) },
                                            leadingIcon = { Icon(Icons.Default.SaveAs, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                saveAsLauncher.launch(uiState.externalFileName ?: "note.md")
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.saveCopyToPlumeAction) },
                                            leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onSaveCopyToPlume()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.exportShare) },
                                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showExportDialog = true
                                            }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("${strings.colorLabel} : ${uiPrefs.colorLabel(note.color)}") },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(note.color.accent)
                                                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Palette,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.surface,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                showColorSheet = true
                                            },
                                            modifier = Modifier.testTag("editor_color_menu")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.propertiesTitle) },
                                            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showPropertiesSheet = true
                                            },
                                            modifier = Modifier.testTag("editor_properties_menu")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (note.isPinned) strings.unpinAction else strings.pinAction) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onTogglePin()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(if (note.isVaulted) strings.removeFromVault else strings.moveToVault)
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (note.isVaulted) Icons.Default.LockOpen else Icons.Default.Lock,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onMoveVault(!note.isVaulted)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.saveAsTemplateAction) },
                                            leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showSaveTemplateDialog = true
                                            },
                                            modifier = Modifier.testTag("editor_save_as_template_menu")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.exportShare) },
                                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showExportDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.deleteNote, color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onDeleteNote()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!uiState.isPreviewMode && !uiState.isChecklistMode && !note.isReadOnly) {
                        MarkdownToolbar(
                            noteType = note.type,
                            value = bodyFieldValue,
                            onValueChange = { updated -> handleBodyValueChange(updated, checkNativePaste = false) },
                            canUndo = uiState.canUndo,
                            canRedo = uiState.canRedo,
                            onUndo = onUndo,
                            onRedo = onRedo,
                            activeSimpleStyle = activeSimpleStyle,
                            onToggleSimpleBold = {
                                applySimpleSpanMutation(
                                    mutate = { list, s, e ->
                                        RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.bold }) { sp, v ->
                                            sp.copy(bold = v)
                                        }
                                    },
                                    fallbackTypingToggle = { it.copy(bold = !it.bold) }
                                )
                            },
                            onToggleSimpleItalic = {
                                applySimpleSpanMutation(
                                    mutate = { list, s, e ->
                                        RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.italic }) { sp, v ->
                                            sp.copy(italic = v)
                                        }
                                    },
                                    fallbackTypingToggle = { it.copy(italic = !it.italic) }
                                )
                            },
                            onToggleSimpleUnderline = {
                                applySimpleSpanMutation(
                                    mutate = { list, s, e ->
                                        RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.underline }) { sp, v ->
                                            sp.copy(underline = v)
                                        }
                                    },
                                    fallbackTypingToggle = { it.copy(underline = !it.underline) }
                                )
                            },
                            onToggleSimpleStrike = {
                                applySimpleSpanMutation(
                                    mutate = { list, s, e ->
                                        RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.strikethrough }) { sp, v ->
                                            sp.copy(strikethrough = v)
                                        }
                                    },
                                    fallbackTypingToggle = { it.copy(strikethrough = !it.strikethrough) }
                                )
                            },
                            onSetSimpleTextColor = { hex ->
                                applySimpleSpanMutation(
                                    mutate = { list, s, e ->
                                        RichSpanEngine.applyStyleValue(list, s, e) { sp ->
                                            sp.copy(textColorHex = hex)
                                        }
                                    },
                                    fallbackTypingToggle = { it.copy(textColorHex = hex) }
                                )
                            },
                            onSetSimpleHighlight = { hex ->
                                applySimpleSpanMutation(
                                    mutate = { list, s, e ->
                                        RichSpanEngine.applyStyleValue(list, s, e) { sp ->
                                            sp.copy(highlightHex = hex)
                                        }
                                    },
                                    fallbackTypingToggle = { it.copy(highlightHex = hex) }
                                )
                            },
                            onSetSimpleFontScale = { scale ->
                                val selStart = bodyFieldValue.selection.min
                                val selEnd = bodyFieldValue.selection.max
                                if (selEnd > selStart) {
                                    val updated = RichSpanEngine.applyStyleValue(richSpans, selStart, selEnd) { sp ->
                                        sp.copy(fontScale = scale)
                                    }
                                    richSpans = updated
                                    onFormattingChange(RichTextCodec.encodeSpans(updated))
                                    activeSimpleStyle = activeSimpleStyle.copy(fontScale = scale)
                                } else {
                                    // Also resize current line if cursor is on a non-empty line
                                    val text = bodyFieldValue.text
                                    val cursor = selStart.coerceIn(0, text.length)
                                    val lineStart = text.lastIndexOf('\n', cursor - 1).let { if (it < 0) 0 else it + 1 }
                                    val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
                                    if (lineEnd > lineStart) {
                                        val updated = RichSpanEngine.applyStyleValue(richSpans, lineStart, lineEnd) { sp ->
                                            sp.copy(fontScale = scale)
                                        }
                                        richSpans = updated
                                        onFormattingChange(RichTextCodec.encodeSpans(updated))
                                    }
                                    activeSimpleStyle = activeSimpleStyle.copy(fontScale = scale)
                                }
                            },
                            onClearSimpleFormatting = {
                                val selStart = bodyFieldValue.selection.min
                                val selEnd = bodyFieldValue.selection.max
                                if (selEnd > selStart) {
                                    val updated = RichSpanEngine.clearAllFormatting(richSpans, selStart, selEnd)
                                    richSpans = updated
                                    onFormattingChange(RichTextCodec.encodeSpans(updated))
                                }
                                activeSimpleStyle = RichTextStyleState()
                            },
                            onSmartPaste = {
                                val result = SmartPasteHelper.readSmartClipboard(context, note.type)
                                if (result != null) {
                                    applySmartPasteResult(
                                        replaceStart = bodyFieldValue.selection.min,
                                        replaceEnd = bodyFieldValue.selection.max,
                                        result = result
                                    )
                                    scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                                }
                            },
                            modifier = Modifier
                                .imePadding()
                                .navigationBarsPadding()
                        )
                    }
                }
            ) { innerPadding ->
                val hideToolbar = uiState.isPreviewMode || uiState.isChecklistMode || note.isReadOnly
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(
                            if (uiState.isChecklistMode && !uiState.isPreviewMode && !note.isReadOnly) {
                                Modifier.imePadding().navigationBarsPadding()
                            } else if (hideToolbar) {
                                Modifier.navigationBarsPadding()
                            } else {
                                Modifier
                            }
                        )
                ) {
                    AnimatedVisibility(visible = showFindBar) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedTextField(
                                    value = findQuery,
                                    onValueChange = { findQuery = it },
                                    placeholder = { Text(strings.findPlaceholder) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { jumpToMatch(activeMatchIdx + 1) }),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_find_input")
                                )
                                val countText = when {
                                    findQuery.isBlank() -> ""
                                    searchMatches.isEmpty() -> strings.findNoMatches
                                    else -> "${activeMatchIdx + 1}/${searchMatches.size}"
                                }
                                if (countText.isNotEmpty()) {
                                    Text(
                                        text = countText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { jumpToMatch(activeMatchIdx - 1) },
                                    enabled = searchMatches.isNotEmpty(),
                                    modifier = Modifier.testTag("editor_find_prev")
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = strings.findPrevLabel)
                                }
                                IconButton(
                                    onClick = { jumpToMatch(activeMatchIdx + 1) },
                                    enabled = searchMatches.isNotEmpty(),
                                    modifier = Modifier.testTag("editor_find_next")
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = strings.findNextLabel)
                                }
                                IconButton(
                                    onClick = {
                                        showFindBar = false
                                        findQuery = ""
                                    },
                                    modifier = Modifier.testTag("editor_find_close")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = strings.cancel)
                                }
                            }
                        }
                    }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 780.dp)
                        .align(Alignment.CenterHorizontally)
                        .verticalScroll(editorScrollState)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    if (uiState.isExternalFile) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (uiState.isExternalWriteProtected) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            modifier = Modifier
                                .padding(bottom = 10.dp)
                                .testTag("external_file_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = if (uiState.isExternalWriteProtected) {
                                        "${uiState.externalFileName ?: strings.externalFileBadge} • ${strings.externalFileReadOnlyBadge}"
                                    } else {
                                        "${strings.externalFileBadge} : ${uiState.externalFileName ?: ""}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                IconButton(
                                    onClick = onToggleKeepExternalOpen,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .testTag("editor_keep_open_button")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isExternalKeptOpen) {
                                            Icons.Filled.PushPin
                                        } else {
                                            Icons.Outlined.PushPin
                                        },
                                        contentDescription = if (uiState.isExternalKeptOpen) {
                                            strings.unkeepFileOpenAction
                                        } else {
                                            strings.keepFileOpenAction
                                        },
                                        tint = if (uiState.isExternalKeptOpen) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (uiState.isExternalWriteProtected) {
                                    TextButton(
                                        onClick = { saveAsLauncher.launch(uiState.externalFileName ?: "note.md") }
                                    ) {
                                        Text(strings.saveAsAction)
                                    }
                                }
                            }
                        }
                    }

                    if (note.isReadOnly) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = strings.readOnlyActiveBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    // Title input (filename display when editing an external file)
                    if (uiState.isExternalFile) {
                        Text(
                            text = uiState.externalFileName ?: note.title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = FrauncesFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_external_filename")
                        )
                    } else {
                        BasicTextField(
                            value = note.title,
                            onValueChange = {
                                if (!note.isReadOnly) {
                                    onTitleChange(it)
                                    if (uiPrefs.smartAutoColorEnabled) onAutoColorCheck()
                                }
                            },
                            readOnly = note.isReadOnly,
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = FrauncesFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(note.color.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_title_input"),
                            decorationBox = { inner ->
                                if (note.title.isEmpty()) {
                                    Text(
                                        text = strings.titlePlaceholder,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = FrauncesFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Tags strip (hidden for direct external files since plain .md/.txt has no Plume tag header)
                    if (!uiState.isExternalFile) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            note.tags.forEach { tag ->
                                InputChip(
                                    selected = false,
                                    onClick = { if (!note.isReadOnly) onRemoveTag(tag) },
                                    label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = if (!note.isReadOnly) {
                                        {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = strings.deleteNote,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                            if (!note.isReadOnly) {
                                InputChip(
                                    selected = false,
                                    onClick = { showAddTagDialog = true },
                                    label = { Text("+ tag", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                    modifier = Modifier.testTag("editor_add_tag_button")
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )

                    if (uiState.isPreviewMode || note.isReadOnly) {
                        MarkdownRenderer(
                            markdown = note.content,
                            onToggleCheckbox = onToggleCheckbox,
                            richSpans = if (note.type == NoteType.SIMPLE) richSpans else emptyList(),
                            baseFontSizeSp = effectiveFontSize.bodySp.toFloat(),
                            isDark = isDark,
                            searchQuery = if (showFindBar) findQuery else "",
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 220.dp)
                                .padding(bottom = 16.dp)
                        )
                    } else if (uiState.isChecklistMode) {
                        InteractiveChecklistEditor(
                            content = note.content,
                            noteType = note.type,
                            accentColor = note.color.accent,
                            bodyTextStyle = bodyTextStyle,
                            readOnly = note.isReadOnly,
                            onContentChange = { updatedText ->
                                bodyFieldValue = TextFieldValue(updatedText, TextRange(updatedText.length))
                                onContentChange(updatedText)
                            },
                            onSwitchToTextMode = onToggleChecklistMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 260.dp)
                                .padding(bottom = 16.dp)
                        )
                    } else {
                        val activeSearch = if (showFindBar) findQuery else ""
                        val visualTransformation = remember(
                            note.type,
                            richSpans,
                            effectiveFontSize,
                            isDark,
                            note.color.accent,
                            effectiveFont,
                            activeSearch,
                            activeMatchIdx
                        ) {
                            if (note.type == NoteType.MARKDOWN) {
                                MarkdownLiveVisualTransformation(
                                    baseFontSize = fontSp,
                                    isDark = isDark,
                                    accentColor = note.color.accent,
                                    linkColor = note.color.accent,
                                    codeBg = if (isDark) androidx.compose.ui.graphics.Color(0xFF33302B) else androidx.compose.ui.graphics.Color(0xFFECE6DC),
                                    highlightBg = if (isDark) androidx.compose.ui.graphics.Color(0xFF5E4A16) else androidx.compose.ui.graphics.Color(0xFFFFF176).copy(alpha = 0.55f),
                                    mutedSyntaxColor = if (isDark) androidx.compose.ui.graphics.Color(0xFF8C8479) else androidx.compose.ui.graphics.Color(0xFF938B80),
                                    bodyFontFamily = effectiveFont,
                                    searchQuery = activeSearch,
                                    activeMatchIndex = activeMatchIdx
                                )
                            } else {
                                SimpleRichTextVisualTransformation(
                                    spans = richSpans,
                                    baseFontSize = fontSp,
                                    isDark = isDark,
                                    accentColor = note.color.accent,
                                    linkColor = note.color.accent,
                                    mutedColor = if (isDark) androidx.compose.ui.graphics.Color(0xFF8C8479) else androidx.compose.ui.graphics.Color(0xFF8C857B),
                                    searchQuery = activeSearch,
                                    activeMatchIndex = activeMatchIdx
                                )
                            }
                        }

                        BasicTextField(
                            value = bodyFieldValue,
                            onValueChange = { updated -> handleBodyValueChange(updated, checkNativePaste = true) },
                            textStyle = bodyTextStyle,
                            visualTransformation = visualTransformation,
                            cursorBrush = SolidColor(note.color.accent),
                            onTextLayout = { bodyTextLayout = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 320.dp)
                                .onGloballyPositioned { bodyTopY = it.positionInParent().y }
                                .testTag("editor_body_input"),
                            decorationBox = { inner ->
                                if (bodyFieldValue.text.isEmpty()) {
                                    Text(
                                        text = if (note.type == NoteType.MARKDOWN) {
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

                    Spacer(modifier = Modifier.height(16.dp))
                    val modifiedStr = remember(note.updatedAt) {
                        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
                    }
                    val wordCount = remember(note.content) {
                        note.content.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                    }
                    val footerLine = if (uiPrefs.showWordCount) {
                        "${strings.modifiedAtLabel} $modifiedStr • $wordCount ${strings.wordsCount} • ${note.content.length} ${strings.charsCount}"
                    } else {
                        "${strings.modifiedAtLabel} $modifiedStr"
                    }
                    Text(
                        text = footerLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.padding(bottom = 28.dp)
                    )
                }
                }
            }

            if (showColorSheet) {
                val suggestedColor = remember(note.title, note.content, note.tags) {
                    SmartColorAdvisor.suggestColor(note)
                }
                ColorPickerSheet(
                    selectedColor = note.color,
                    suggestedColor = suggestedColor,
                    language = uiPrefs.language,
                    customColorLabels = uiPrefs.customColorLabels,
                    onSelectColor = onSelectColor,
                    onDismiss = { showColorSheet = false }
                )
            }

            if (showPropertiesSheet) {
                NotePropertiesSheet(
                    note = note,
                    language = uiPrefs.language,
                    customColorLabels = uiPrefs.customColorLabels,
                    onSetType = onSetType,
                    onSelectColor = onSelectColor,
                    onSetFontStyle = onSetFontStyleOverride,
                    onSetFontSize = onSetFontSizeOverride,
                    onToggleReadOnly = onToggleReadOnly,
                    onTogglePin = onTogglePin,
                    onToggleVault = { onMoveVault(!note.isVaulted) },
                    onOpenAddTag = { showAddTagDialog = true },
                    onRemoveTag = onRemoveTag,
                    onDismiss = { showPropertiesSheet = false }
                )
            }

            if (showExportDialog) {
                NoteExportDialog(
                    noteTitle = note.title.ifBlank { uiState.externalFileName ?: strings.untitledNote },
                    onSaveToFile = { format ->
                        pendingExportFormat = format
                        val suggestedName = NoteExportFormatter.buildExportFilename(note, format)
                        when (format) {
                            NoteExportFormat.MARKDOWN -> exportMdLauncher.launch(suggestedName)
                            NoteExportFormat.HTML -> exportHtmlLauncher.launch(suggestedName)
                            NoteExportFormat.PDF -> exportPdfLauncher.launch(suggestedName)
                            NoteExportFormat.TEXT -> exportTxtLauncher.launch(suggestedName)
                        }
                    },
                    onShare = { format ->
                        scope.launch {
                            val intent = onShareExport(format) ?: onShareNote()
                            if (intent != null) {
                                context.startActivity(Intent.createChooser(intent, strings.exportShare))
                            }
                        }
                    },
                    onDismiss = { showExportDialog = false }
                )
            }

            if (showAddTagDialog) {
                AlertDialog(
                    onDismissRequest = { showAddTagDialog = false },
                    title = { Text(strings.tagsLabel) },
                    text = {
                        OutlinedTextField(
                            value = newTagInput,
                            onValueChange = { newTagInput = it },
                            placeholder = { Text(strings.addTagHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                onAddTag(newTagInput)
                                if (uiPrefs.smartAutoColorEnabled) onAutoColorCheck()
                                newTagInput = ""
                                showAddTagDialog = false
                            }
                        ) { Text(strings.confirm) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAddTagDialog = false }) { Text(strings.cancel) }
                    }
                )
            }

            if (showSaveTemplateDialog) {
                TemplateEditorDialog(
                    initial = NoteTemplate(
                        id = "custom_${UUID.randomUUID()}",
                        name = note.title.ifBlank { strings.untitledNote },
                        description = "",
                        titlePattern = note.title,
                        content = note.content,
                        formattingJson = note.formattingJson,
                        type = note.type,
                        color = note.color,
                        tags = note.tags,
                        isBuiltIn = false
                    ),
                    uiPrefs = uiPrefs,
                    onSave = { tpl ->
                        onSaveAsTemplate(tpl)
                        showSaveTemplateDialog = false
                    },
                    onDismiss = { showSaveTemplateDialog = false }
                )
            }
        }
    }
}
