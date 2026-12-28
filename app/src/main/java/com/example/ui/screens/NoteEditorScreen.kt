package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Unarchive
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.AppLanguage
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.Note
import com.example.data.model.NoteAttachment
import com.example.data.model.NoteColor
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.sync.NoteExportFormat
import com.example.data.sync.NoteExportFormatter
import com.example.ui.components.ChecklistHelper
import com.example.ui.components.ColorPickerSheet
import com.example.ui.components.DetectedLink
import com.example.ui.components.DetectedLinkBar
import com.example.ui.components.EditorLinkDraft
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.GfmTableBlock
import com.example.ui.components.ImageSourcePickerSheet
import com.example.ui.components.InNoteSearchHelper
import com.example.ui.components.InlineGfmTableCard
import com.example.ui.components.InlineNoteImageBlock
import com.example.ui.components.InlineNoteMediaHelper
import com.example.ui.components.InsertEditLinkDialog
import com.example.ui.components.InteractiveChecklistEditor
import com.example.ui.components.InternalLinkHelper
import com.example.ui.components.LinkDetectorHelper
import com.example.ui.components.MarkdownLiveVisualTransformation
import com.example.ui.components.MarkdownRenderer
import com.example.ui.components.MarkdownTableHelper
import com.example.ui.components.MarkdownToolbar
import com.example.ui.components.NoteAttachmentsStrip
import com.example.ui.components.NoteContentSegment
import com.example.ui.components.NoteExportDialog
import com.example.ui.components.NotePropertiesSheet
import com.example.ui.components.RichSpan
import com.example.ui.components.RichSpanEngine
import com.example.ui.components.RichTextCodec
import com.example.ui.components.RichTextStyleState
import com.example.ui.components.SimpleRichTextVisualTransformation
import com.example.ui.components.SmartColorAdvisor
import com.example.ui.components.RichImageClipboardScope
import com.example.ui.components.SmartPasteHelper
import com.example.ui.components.SmartPasteResult
import com.example.ui.components.TableEditorDialog
import com.example.ui.components.TemplateEditorDialog
import com.example.ui.components.rememberImageAttachmentManager
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.viewmodel.EditorUiState
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.SecretKey

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
    onClearStatus: () -> Unit,
    imageAttachmentManager: ImageAttachmentManager = rememberImageAttachmentManager(),
    vaultKey: SecretKey? = null,
    onAddImagesFromUris: (List<Uri>, Int?) -> Unit = { _, _ -> },
    onCreateCameraCaptureTarget: (() -> Pair<File, Uri>)? = null,
    onAddCapturedPhotoFile: (File, Int?) -> Unit = { _, _ -> },
    onRemoveAttachment: (String) -> Unit = {},
    onResizeAttachment: (String, Int) -> Unit = { _, _ -> },
    onInsertNewlineBeforeOffset: (Int) -> Unit = {},
    onShareAttachment: suspend (NoteAttachment) -> Intent? = { null },
    onToggleArchive: (() -> Unit)? = null,
    linkableNotes: List<Note> = emptyList(),
    onOpenInternalNote: ((String) -> Boolean)? = null
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isFrench = uiPrefs.language == AppLanguage.FR
    val knownNoteIds = remember(linkableNotes) { linkableNotes.map { it.id }.toSet() }

    fun openUrlSafe(rawUrl: String) {
        val internal = InternalLinkHelper.parseLink(rawUrl)
        if (internal != null) {
            val currentReady = uiState as? EditorUiState.Ready
            if (currentReady?.note?.id == internal.noteId) {
                if (!currentReady.isPreviewMode) onTogglePreview()
                return
            }
            val opened = onOpenInternalNote?.invoke(internal.noteId) == true
            if (!opened) {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (isFrench) "Note cible introuvable." else "Target note not found."
                    )
                }
            }
            return
        }
        val target = LinkDetectorHelper.normalizeUrl(rawUrl) ?: rawUrl
        runCatching { uriHandler.openUri(target) }.onFailure {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
            }
        }
    }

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
    val exportRtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/rtf")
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
    var showImageSourceSheet by remember { mutableStateOf(false) }
    var viewerAttachmentIndex by remember { mutableStateOf<Int?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingInsertCursorOffset by remember { mutableStateOf<Int?>(null) }
    var pendingDownloadAttachment by remember { mutableStateOf<NoteAttachment?>(null) }

    val downloadImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/*")
    ) { uri ->
        val att = pendingDownloadAttachment
        pendingDownloadAttachment = null
        if (uri != null && att != null) {
            scope.launch {
                val res = imageAttachmentManager.writeAttachmentToUri(uri, att, vaultKey)
                val msg = if (res.isSuccess) strings.imageDownloadedToast else strings.imageDownloadError
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(5)
    ) { uris ->
        val cursorOffset = pendingInsertCursorOffset
        pendingInsertCursorOffset = null
        if (uris.isNotEmpty()) {
            onAddImagesFromUris(uris, cursorOffset)
        }
    }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val captured = pendingCameraFile
        val cursorOffset = pendingInsertCursorOffset
        pendingCameraFile = null
        pendingInsertCursorOffset = null
        if (saved && captured != null) {
            onAddCapturedPhotoFile(captured, cursorOffset)
        }
    }
    fun launchCameraCapture() {
        val target = onCreateCameraCaptureTarget?.invoke() ?: imageAttachmentManager.createCameraCaptureTempUri()
        pendingCameraFile = target.first
        takePictureLauncher.launch(target.second)
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            scope.launch { snackbarHostState.showSnackbar(strings.cameraPermissionDenied) }
        }
    }
    fun requestCameraWithPermission() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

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
            var externalSyncVersion by remember(note.id) { mutableIntStateOf(0) }
            var lastLocalEditedText by remember(note.id) { mutableStateOf(note.content) }
            var richSpans by remember(note.id) {
                mutableStateOf(RichTextCodec.decodeSpans(note.formattingJson))
            }
            var activeSimpleStyle by remember(note.id) {
                mutableStateOf(RichTextStyleState())
            }
            var showFindBar by remember(note.id) { mutableStateOf(false) }
            var findQuery by remember(note.id) { mutableStateOf("") }
            var activeMatchIdx by remember(note.id) { mutableIntStateOf(0) }
            var selectedAttachmentId by remember(note.id) { mutableStateOf<String?>(null) }
            var linkEditorState by remember(note.id) { mutableStateOf<EditorLinkDraft?>(null) }
            var activeInlineTableFocus by remember(note.id) { mutableStateOf<Triple<Int, Int, Int>?>(null) }
            var pendingTableFocusStart by remember(note.id) { mutableIntStateOf(-1) }
            var pendingTableFocusCell by remember(note.id) { mutableStateOf<Pair<Int, Int>?>(null) }
            var tableFocusTrigger by remember(note.id) { mutableIntStateOf(0) }
            val editorScrollState = rememberScrollState()
            var bodyTextLayout by remember(note.id) { mutableStateOf<TextLayoutResult?>(null) }
            var bodyTopY by remember(note.id) { mutableFloatStateOf(0f) }
            val segmentLayouts = remember(note.id) { mutableMapOf<String, TextLayoutResult>() }
            val segmentTopYs = remember(note.id) { mutableMapOf<String, Float>() }

            val segments = remember(note.content, note.attachments) {
                InlineNoteMediaHelper.splitContentSegments(note.content, note.attachments)
            }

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
                val globalOffset = searchMatches[wrapped].first
                if (!uiState.isPreviewMode && !uiState.isChecklistMode) {
                    val segMatch = segments.filterIsInstance<NoteContentSegment.Text>()
                        .firstOrNull { globalOffset in it.startOffset..it.endOffset }
                    val segLayout = segMatch?.let { segmentLayouts[it.id] }
                    val segTop = segMatch?.let { segmentTopYs[it.id] }
                    if (segMatch != null && segLayout != null && segTop != null && segments.size > 1) {
                        val localOffset = (globalOffset - segMatch.startOffset).coerceIn(0, segLayout.layoutInput.text.length)
                        val rect = segLayout.getCursorRect(localOffset)
                        val targetScroll = (bodyTopY + segTop + rect.top - 120f).toInt().coerceAtLeast(0)
                        scope.launch { editorScrollState.animateScrollTo(targetScroll) }
                    } else {
                        val layout = bodyTextLayout
                        if (layout != null) {
                            val charOffset = globalOffset.coerceIn(0, layout.layoutInput.text.length)
                            val rect = layout.getCursorRect(charOffset)
                            val targetScroll = (bodyTopY + rect.top - 120f).toInt().coerceAtLeast(0)
                            scope.launch { editorScrollState.animateScrollTo(targetScroll) }
                        }
                    }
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
                    if (note.content != lastLocalEditedText) {
                        externalSyncVersion++
                    }
                    lastLocalEditedText = note.content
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
                        lastLocalEditedText = finalText
                        bodyFieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        externalSyncVersion++
                        if (note.type == NoteType.SIMPLE) {
                            onContentAndFormattingChange(finalText, RichTextCodec.encodeSpans(updatedSpans))
                        } else {
                            onContentChange(finalText)
                        }
                    }
                    is SmartPasteResult.ImagePaste -> {
                        onAddImagesFromUris(result.uris, s)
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
                        externalSyncVersion++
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
                lastLocalEditedText = newText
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
                                        if (!note.isReadOnly) {
                                            DropdownMenuItem(
                                                text = { Text(strings.addImageAction) },
                                                leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    pendingInsertCursorOffset = bodyFieldValue.selection.max
                                                    showImageSourceSheet = true
                                                },
                                                modifier = Modifier.testTag("editor_add_image_menu")
                                            )
                                        }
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
                                        if (onToggleArchive != null && !uiState.isExternalFile) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        if (note.isArchived) {
                                                            if (isFrench) "Désarchiver" else "Unarchive"
                                                        } else {
                                                            if (isFrench) "Archiver" else "Archive"
                                                        }
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (note.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                                        contentDescription = null
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    onToggleArchive()
                                                },
                                                modifier = Modifier.testTag("editor_archive_menu_item")
                                            )
                                        }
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
                        val cursorDetectedLink = remember(
                            bodyFieldValue.text,
                            bodyFieldValue.selection,
                            note.type,
                            richSpans
                        ) {
                            LinkDetectorHelper.findLinkAtOffset(
                                text = bodyFieldValue.text,
                                offset = bodyFieldValue.selection.start,
                                isMarkdown = note.type == NoteType.MARKDOWN,
                                richSpans = if (note.type == NoteType.SIMPLE) richSpans else emptyList()
                            )
                        }
                        Column(
                            modifier = Modifier
                                .imePadding()
                                .navigationBarsPadding()
                        ) {
                            fun openLinkDialogForSelectionOrLink(explicitExisting: DetectedLink? = cursorDetectedLink) {
                                if (explicitExisting != null) {
                                    linkEditorState = EditorLinkDraft(
                                        initialLabel = explicitExisting.label,
                                        initialUrl = explicitExisting.url,
                                        selectionStart = explicitExisting.start,
                                        selectionEnd = explicitExisting.end,
                                        existingLink = explicitExisting
                                    )
                                    return
                                }
                                val selMin = bodyFieldValue.selection.min
                                val selMax = bodyFieldValue.selection.max
                                if (selMax > selMin) {
                                    val selectedText = bodyFieldValue.text.substring(selMin, selMax)
                                    linkEditorState = EditorLinkDraft(
                                        initialLabel = selectedText,
                                        initialUrl = LinkDetectorHelper.normalizeUserLinkInput(selectedText) ?: "",
                                        selectionStart = selMin,
                                        selectionEnd = selMax,
                                        existingLink = null
                                    )
                                } else {
                                    val bareToken = LinkDetectorHelper.findBareDomainTokenAt(
                                        bodyFieldValue.text,
                                        selMin
                                    )
                                    linkEditorState = if (bareToken != null) {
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
                                onOpenUrl = { url -> openUrlSafe(url) },
                                onCopyUrl = { url ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", url))
                                    Toast.makeText(context, strings.linkCopiedToast, Toast.LENGTH_SHORT).show()
                                },
                                onEditLink = { existing -> openLinkDialogForSelectionOrLink(existing) }
                            )
                            val activeTableBlock = remember(
                                note.type,
                                bodyFieldValue.text,
                                bodyFieldValue.selection,
                                activeInlineTableFocus
                            ) {
                                if (note.type == NoteType.SIMPLE) {
                                    val focused = activeInlineTableFocus
                                    if (focused != null) {
                                        val all = MarkdownTableHelper.parseAllTables(bodyFieldValue.text)
                                        all.firstOrNull { it.start == focused.first }
                                            ?: all.firstOrNull { focused.first in it.start..it.end }
                                    } else null
                                } else {
                                    MarkdownTableHelper.parseTableAtOffset(
                                        bodyFieldValue.text,
                                        bodyFieldValue.selection.start
                                    )
                                }
                            }

                            fun currentTableCellCoords(block: GfmTableBlock): Pair<Int, Int> {
                                if (note.type == NoteType.SIMPLE) {
                                    val focused = activeInlineTableFocus
                                    val r = (focused?.second ?: 0).coerceIn(0, (block.rows.size - 1).coerceAtLeast(0))
                                    val cols = block.rows.firstOrNull()?.size ?: 1
                                    val c = (focused?.third ?: 0).coerceIn(0, (cols - 1).coerceAtLeast(0))
                                    return r to c
                                }
                                val text = bodyFieldValue.text
                                val caret = bodyFieldValue.selection.start.coerceIn(block.start, block.end)
                                val rel = text.substring(block.start, caret)
                                val linesBefore = rel.split("\n")
                                val lineIdx = (linesBefore.size - 1).coerceAtLeast(0)
                                val r = if (lineIdx <= 1) 0 else (lineIdx - 1).coerceIn(0, (block.rows.size - 1).coerceAtLeast(0))
                                val curLinePrefix = linesBefore.lastOrNull().orEmpty()
                                val pipes = curLinePrefix.count { it == '|' }
                                val cols = block.rows.firstOrNull()?.size ?: 1
                                val c = (pipes - 1).coerceIn(0, (cols - 1).coerceAtLeast(0))
                                return r to c
                            }

                            fun applyTableRowsMutation(
                                block: GfmTableBlock,
                                newRows: List<List<String>>,
                                nextFocusRow: Int,
                                nextFocusCol: Int
                            ) {
                                val serialized = MarkdownTableHelper.serialize(newRows)
                                val oldText = bodyFieldValue.text
                                val s = block.start.coerceIn(0, oldText.length)
                                val e = block.end.coerceIn(s, oldText.length)
                                val newText = oldText.substring(0, s) + serialized + oldText.substring(e)
                                val colCount = newRows.firstOrNull()?.size ?: 1
                                val clampedR = nextFocusRow.coerceIn(0, (newRows.size - 1).coerceAtLeast(0))
                                val clampedC = nextFocusCol.coerceIn(0, (colCount - 1).coerceAtLeast(0))
                                lastLocalEditedText = newText
                                externalSyncVersion++
                                if (note.type == NoteType.SIMPLE) {
                                    bodyFieldValue = TextFieldValue(newText, TextRange((s + serialized.length).coerceIn(0, newText.length)))
                                    activeInlineTableFocus = Triple(s, clampedR, clampedC)
                                    pendingTableFocusStart = s
                                    pendingTableFocusCell = clampedR to clampedC
                                    tableFocusTrigger++
                                    val adjusted = RichSpanEngine.adjustSpansForTextChange(
                                        richSpans, oldText, newText, RichTextStyleState()
                                    )
                                    richSpans = adjusted
                                    onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(adjusted))
                                } else {
                                    bodyFieldValue = TextFieldValue(newText, TextRange((s + 2).coerceIn(0, newText.length)))
                                    onContentChange(newText)
                                }
                            }

                            fun insertNewEmptyTable() {
                                val emptyRows = List(3) { List(3) { "" } }
                                val serialized = MarkdownTableHelper.serialize(emptyRows)
                                val oldText = bodyFieldValue.text
                                val pos = bodyFieldValue.selection.start.coerceIn(0, oldText.length)
                                val leading = if (pos > 0 && oldText[pos - 1] != '\n') "\n" else ""
                                val trailing = if (pos < oldText.length && oldText[pos] != '\n') "\n" else "\n"
                                val tableStart = pos + leading.length
                                val insertion = "$leading$serialized$trailing"
                                val newText = oldText.substring(0, pos) + insertion + oldText.substring(pos)
                                lastLocalEditedText = newText
                                externalSyncVersion++
                                if (note.type == NoteType.SIMPLE) {
                                    bodyFieldValue = TextFieldValue(newText, TextRange(tableStart))
                                    activeInlineTableFocus = Triple(tableStart, 0, 0)
                                    pendingTableFocusStart = tableStart
                                    pendingTableFocusCell = 0 to 0
                                    tableFocusTrigger++
                                    val adjusted = RichSpanEngine.adjustSpansForTextChange(
                                        richSpans, oldText, newText, RichTextStyleState()
                                    )
                                    richSpans = adjusted
                                    onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(adjusted))
                                } else {
                                    bodyFieldValue = TextFieldValue(newText, TextRange((tableStart + 2).coerceIn(0, newText.length)))
                                    onContentChange(newText)
                                }
                            }

                            fun deleteTableBlock(block: GfmTableBlock) {
                                val oldText = bodyFieldValue.text
                                val s = block.start.coerceIn(0, oldText.length)
                                val e = block.end.coerceIn(s, oldText.length)
                                val removeEnd = if (e < oldText.length && oldText[e] == '\n') e + 1 else e
                                val newText = oldText.removeRange(s, removeEnd)
                                lastLocalEditedText = newText
                                activeInlineTableFocus = null
                                pendingTableFocusStart = -1
                                pendingTableFocusCell = null
                                bodyFieldValue = TextFieldValue(newText, TextRange(s.coerceIn(0, newText.length)))
                                externalSyncVersion++
                                if (note.type == NoteType.SIMPLE) {
                                    val adjusted = RichSpanEngine.adjustSpansForTextChange(
                                        richSpans, oldText, newText, RichTextStyleState()
                                    )
                                    richSpans = adjusted
                                    onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(adjusted))
                                } else {
                                    onContentChange(newText)
                                }
                            }

                            MarkdownToolbar(
                                noteType = note.type,
                                value = bodyFieldValue,
                                onValueChange = { updated ->
                                    handleBodyValueChange(updated, checkNativePaste = false)
                                    externalSyncVersion++
                                },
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
                                onToggleSimpleCode = {
                                    applySimpleSpanMutation(
                                        mutate = { list, s, e ->
                                            RichSpanEngine.toggleBooleanAttribute(list, s, e, { it.code }) { sp, v ->
                                                sp.copy(code = v)
                                            }
                                        },
                                        fallbackTypingToggle = { it.copy(code = !it.code) }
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
                                    if (result is SmartPasteResult.ImagePaste) {
                                        if (!uiState.isExternalFile && !note.isReadOnly) {
                                            onAddImagesFromUris(result.uris, bodyFieldValue.selection.max)
                                        }
                                    } else if (result != null) {
                                        applySmartPasteResult(
                                            replaceStart = bodyFieldValue.selection.min,
                                            replaceEnd = bodyFieldValue.selection.max,
                                            result = result
                                        )
                                        scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                                    }
                                },
                                onAddImage = if (!uiState.isExternalFile && !note.isReadOnly) {
                                    {
                                        pendingInsertCursorOffset = bodyFieldValue.selection.max
                                        showImageSourceSheet = true
                                    }
                                } else null,
                                hasActiveLink = cursorDetectedLink != null,
                                onOpenLinkEditor = { openLinkDialogForSelectionOrLink(cursorDetectedLink) },
                                isInTable = activeTableBlock != null,
                                canRemoveTableRow = (activeTableBlock?.rows?.size ?: 0) > 1,
                                canRemoveTableCol = (activeTableBlock?.rows?.firstOrNull()?.size ?: 0) > 1,
                                onOpenTableEditor = {
                                    if (activeTableBlock == null) {
                                        insertNewEmptyTable()
                                    }
                                },
                                onTableAddRow = activeTableBlock?.let { blk ->
                                    {
                                        val (r, c) = currentTableCellCoords(blk)
                                        val colCount = blk.rows.firstOrNull()?.size ?: 1
                                        val insertIdx = (r + 1).coerceIn(1, blk.rows.size)
                                        val nextRows = blk.rows.toMutableList().apply {
                                            add(insertIdx, List(colCount) { "" })
                                        }
                                        applyTableRowsMutation(blk, nextRows, insertIdx, c)
                                    }
                                },
                                onTableAddCol = activeTableBlock?.let { blk ->
                                    {
                                        val (r, c) = currentTableCellCoords(blk)
                                        val colCount = blk.rows.firstOrNull()?.size ?: 1
                                        val insertCol = (c + 1).coerceIn(0, colCount)
                                        val nextRows = blk.rows.map { row ->
                                            val padded = MutableList(colCount) { idx -> row.getOrElse(idx) { "" } }
                                            padded.add(insertCol, "")
                                            padded
                                        }
                                        applyTableRowsMutation(blk, nextRows, r, insertCol)
                                    }
                                },
                                onTableRemoveRow = activeTableBlock?.let { blk ->
                                    {
                                        if (blk.rows.size > 1) {
                                            val (r, c) = currentTableCellCoords(blk)
                                            val removeIdx = r.coerceIn(0, blk.rows.lastIndex)
                                            val nextRows = blk.rows.toMutableList().apply { removeAt(removeIdx) }
                                            val nextFocusR = removeIdx.coerceIn(0, nextRows.lastIndex)
                                            applyTableRowsMutation(blk, nextRows, nextFocusR, c)
                                        }
                                    }
                                },
                                onTableRemoveCol = activeTableBlock?.let { blk ->
                                    {
                                        val colCount = blk.rows.firstOrNull()?.size ?: 1
                                        if (colCount > 1) {
                                            val (r, c) = currentTableCellCoords(blk)
                                            val removeCol = c.coerceIn(0, colCount - 1)
                                            val nextRows = blk.rows.map { row ->
                                                row.filterIndexed { idx, _ -> idx != removeCol }
                                            }
                                            val nextFocusC = removeCol.coerceIn(0, colCount - 2)
                                            applyTableRowsMutation(blk, nextRows, r, nextFocusC)
                                        }
                                    }
                                },
                                onTableDelete = activeTableBlock?.let { blk ->
                                    { deleteTableBlock(blk) }
                                }
                            )
                        }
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
                            attachments = note.attachments,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            onClickAttachment = { idx -> viewerAttachmentIndex = idx },
                            knownNoteIds = if (linkableNotes.isNotEmpty()) knownNoteIds else null,
                            onOpenInternalLink = { parsed ->
                                openUrlSafe(InternalLinkHelper.buildLink(parsed.noteId, parsed.slug))
                            },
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
                        val hasInlineImages = segments.any { it is NoteContentSegment.Image }
                        val hasSimpleTables = remember(note.type, note.content) {
                            note.type == NoteType.SIMPLE && MarkdownTableHelper.parseAllTables(note.content).isNotEmpty()
                        }
                        if (!hasInlineImages && !hasSimpleTables) {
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

                            val bodyContentReceiver = remember(uiState.isExternalFile, note.isReadOnly) {
                                ReceiveContentListener { transferableContent ->
                                    val uris = SmartPasteHelper.extractImageUris(context, transferableContent.clipEntry.clipData)
                                    if (uris.isNotEmpty() && !uiState.isExternalFile && !note.isReadOnly) {
                                        onAddImagesFromUris(uris, bodyFieldValue.selection.max)
                                        transferableContent.consume { item -> item.uri != null && uris.contains(item.uri) }
                                    } else {
                                        transferableContent
                                    }
                                }
                            }

                            RichImageClipboardScope(
                                enabled = !uiState.isExternalFile && !note.isReadOnly,
                                onPasteImages = { uris ->
                                    onAddImagesFromUris(uris, bodyFieldValue.selection.max)
                                }
                            ) {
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
                                        .contentReceiver(bodyContentReceiver)
                                        .onPreviewKeyEvent { keyEvent ->
                                            if (keyEvent.type == KeyEventType.KeyDown &&
                                                keyEvent.isCtrlPressed &&
                                                keyEvent.key == Key.V &&
                                                !uiState.isExternalFile &&
                                                !note.isReadOnly
                                            ) {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val clipUris = SmartPasteHelper.extractImageUris(context, cm?.primaryClip)
                                                if (clipUris.isNotEmpty()) {
                                                    onAddImagesFromUris(clipUris, bodyFieldValue.selection.max)
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                            false
                                        }
                                        .onFocusChanged { if (it.isFocused) activeInlineTableFocus = null }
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
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 320.dp)
                                    .onGloballyPositioned { bodyTopY = it.positionInParent().y }
                                    .testTag("editor_body_input")
                            ) {
                                segments.forEachIndexed { segIdx, seg ->
                                    when (seg) {
                                        is NoteContentSegment.Image -> {
                                            InlineNoteImageBlock(
                                                attachment = seg.attachment,
                                                imageAttachmentManager = imageAttachmentManager,
                                                vaultKey = vaultKey,
                                                readOnly = note.isReadOnly,
                                                isSelected = selectedAttachmentId == seg.attachment.id,
                                                onSelect = { selectedAttachmentId = seg.attachment.id },
                                                onOpenViewer = { viewerAttachmentIndex = seg.attachmentIndex },
                                                onResize = { pct -> onResizeAttachment(seg.attachment.id, pct) },
                                                onShiftDown = { onInsertNewlineBeforeOffset(seg.lineStartOffset) },
                                                onCopy = {
                                                    scope.launch {
                                                        val uri = imageAttachmentManager.createClipboardImageUri(seg.attachment, vaultKey)
                                                        if (uri != null) {
                                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                            cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Plume Image", uri))
                                                            Toast.makeText(context, strings.imageCopiedToast, Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, strings.imageImportError, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                onCut = {
                                                    scope.launch {
                                                        val uri = imageAttachmentManager.createClipboardImageUri(seg.attachment, vaultKey)
                                                        if (uri != null) {
                                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                            cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Plume Image", uri))
                                                            Toast.makeText(context, strings.imageCopiedToast, Toast.LENGTH_SHORT).show()
                                                            if (selectedAttachmentId == seg.attachment.id) {
                                                                selectedAttachmentId = null
                                                            }
                                                            onRemoveAttachment(seg.attachment.id)
                                                        } else {
                                                            Toast.makeText(context, strings.imageImportError, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                onPasteClipboard = {
                                                    if (!uiState.isExternalFile && !note.isReadOnly) {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        val clipUris = SmartPasteHelper.extractImageUris(context, cm?.primaryClip)
                                                        if (clipUris.isNotEmpty()) {
                                                            onAddImagesFromUris(clipUris, seg.lineEndOffset)
                                                        }
                                                    }
                                                },
                                                onDelete = {
                                                    if (selectedAttachmentId == seg.attachment.id) {
                                                        selectedAttachmentId = null
                                                    }
                                                    onRemoveAttachment(seg.attachment.id)
                                                }
                                            )
                                        }
                                        is NoteContentSegment.Text -> {
                                            val isLastSeg = segIdx == segments.lastIndex
                                            val subTables = remember(note.type, seg.text) {
                                                if (note.type == NoteType.SIMPLE) MarkdownTableHelper.parseAllTables(seg.text)
                                                else emptyList()
                                            }
                                            // Split text segment into editable text chunks and interactive visual table cards for Simple notes
                                            val subBlocks = remember(seg.id, seg.startOffset, seg.endOffset, seg.text, subTables) {
                                                if (subTables.isEmpty()) {
                                                    listOf<Pair<GfmTableBlock?, NoteContentSegment.Text?>>(null to seg)
                                                } else {
                                                    val out = mutableListOf<Pair<GfmTableBlock?, NoteContentSegment.Text?>>()
                                                    var cursor = 0
                                                    var partIdx = 0
                                                    for (tbl in subTables) {
                                                        if (tbl.start > cursor) {
                                                            val endOff = if (seg.text[tbl.start - 1] == '\n') tbl.start - 1 else tbl.start
                                                            if (endOff >= cursor) {
                                                                out += null to NoteContentSegment.Text(
                                                                    id = "${seg.id}_p${partIdx++}",
                                                                    startOffset = seg.startOffset + cursor,
                                                                    endOffset = seg.startOffset + endOff,
                                                                    text = seg.text.substring(cursor, endOff)
                                                                )
                                                            }
                                                        }
                                                        val globalTbl = GfmTableBlock(
                                                            start = seg.startOffset + tbl.start,
                                                            end = seg.startOffset + tbl.end,
                                                            rows = tbl.rows
                                                        )
                                                        out += globalTbl to null
                                                        cursor = if (tbl.end < seg.text.length && seg.text[tbl.end] == '\n') tbl.end + 1 else tbl.end
                                                    }
                                                    if (cursor < seg.text.length) {
                                                        out += null to NoteContentSegment.Text(
                                                            id = "${seg.id}_p${partIdx++}",
                                                            startOffset = seg.startOffset + cursor,
                                                            endOffset = seg.endOffset,
                                                            text = seg.text.substring(cursor)
                                                        )
                                                    } else {
                                                        out += null to NoteContentSegment.Text(
                                                            id = "${seg.id}_p${partIdx++}",
                                                            startOffset = seg.endOffset,
                                                            endOffset = seg.endOffset,
                                                            text = ""
                                                        )
                                                    }
                                                    out
                                                }
                                            }
                                            subBlocks.forEachIndexed { subIdx, (tblBlock, textPart) ->
                                                if (tblBlock != null) {
                                                    InlineGfmTableCard(
                                                        tableKey = "${seg.id}_tbl_${tblBlock.start}",
                                                        rows = tblBlock.rows,
                                                        isDark = isDark,
                                                        readOnly = note.isReadOnly,
                                                        accentColor = note.color.accent,
                                                        pendingFocusCell = if (pendingTableFocusStart == tblBlock.start) pendingTableFocusCell else null,
                                                        focusTrigger = if (pendingTableFocusStart == tblBlock.start) tableFocusTrigger else 0,
                                                        onCellFocusChanged = { rIdx, cIdx, focused ->
                                                            if (focused) {
                                                                selectedAttachmentId = null
                                                                activeInlineTableFocus = Triple(tblBlock.start, rIdx, cIdx)
                                                            }
                                                        },
                                                        onRowsChanged = { newRows ->
                                                            if (!note.isReadOnly) {
                                                                val serialized = MarkdownTableHelper.serialize(newRows)
                                                                val oldText = bodyFieldValue.text
                                                                val s = tblBlock.start.coerceIn(0, oldText.length)
                                                                val e = tblBlock.end.coerceIn(s, oldText.length)
                                                                val newText = oldText.substring(0, s) + serialized + oldText.substring(e)
                                                                lastLocalEditedText = newText
                                                                bodyFieldValue = TextFieldValue(newText, TextRange((s + serialized.length).coerceIn(0, newText.length)))
                                                                externalSyncVersion++
                                                                if (note.type == NoteType.SIMPLE) {
                                                                    val adjusted = RichSpanEngine.adjustSpansForTextChange(
                                                                        richSpans,
                                                                        oldText,
                                                                        newText,
                                                                        RichTextStyleState()
                                                                    )
                                                                    richSpans = adjusted
                                                                    onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(adjusted))
                                                                } else {
                                                                    onContentChange(newText)
                                                                }
                                                            }
                                                        }
                                                    )
                                                } else if (textPart != null) {
                                                    val isLastPart = isLastSeg && subIdx == subBlocks.lastIndex
                                                    var localField by remember(textPart.id) {
                                                        mutableStateOf(TextFieldValue(textPart.text))
                                                    }
                                                    LaunchedEffect(textPart.text, textPart.startOffset, textPart.endOffset, externalSyncVersion) {
                                                        val sel = bodyFieldValue.selection
                                                        val selInSeg = sel.min >= textPart.startOffset && sel.max <= textPart.endOffset
                                                        val targetSel = if (selInSeg) {
                                                            TextRange(
                                                                (sel.start - textPart.startOffset).coerceIn(0, textPart.text.length),
                                                                (sel.end - textPart.startOffset).coerceIn(0, textPart.text.length)
                                                            )
                                                        } else {
                                                            TextRange(
                                                                localField.selection.start.coerceIn(0, textPart.text.length),
                                                                localField.selection.end.coerceIn(0, textPart.text.length)
                                                            )
                                                        }
                                                        if (localField.text != textPart.text || (selInSeg && localField.selection != targetSel)) {
                                                            localField = localField.copy(
                                                                text = textPart.text,
                                                                selection = targetSel
                                                            )
                                                        }
                                                    }

                                                    val segSpans = remember(richSpans, textPart.startOffset, textPart.endOffset) {
                                                        richSpans.mapNotNull { span ->
                                                            val s = (span.start - textPart.startOffset).coerceIn(0, textPart.text.length)
                                                            val e = (span.end - textPart.startOffset).coerceIn(0, textPart.text.length)
                                                            if (e > s) span.copy(start = s, end = e) else null
                                                        }
                                                    }

                                                    val segVisual = remember(
                                                        note.type,
                                                        segSpans,
                                                        effectiveFontSize,
                                                        isDark,
                                                        note.color.accent,
                                                        effectiveFont,
                                                        activeSearch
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
                                                                activeMatchIndex = 0
                                                            )
                                                        } else {
                                                            SimpleRichTextVisualTransformation(
                                                                spans = segSpans,
                                                                baseFontSize = fontSp,
                                                                isDark = isDark,
                                                                accentColor = note.color.accent,
                                                                linkColor = note.color.accent,
                                                                mutedColor = if (isDark) androidx.compose.ui.graphics.Color(0xFF8C8479) else androidx.compose.ui.graphics.Color(0xFF8C857B),
                                                                searchQuery = activeSearch,
                                                                activeMatchIndex = 0
                                                            )
                                                        }
                                                    }

                                                    val segContentReceiver = remember(textPart.id, textPart.startOffset, uiState.isExternalFile, note.isReadOnly) {
                                                        ReceiveContentListener { transferableContent ->
                                                            val uris = SmartPasteHelper.extractImageUris(context, transferableContent.clipEntry.clipData)
                                                            if (uris.isNotEmpty() && !uiState.isExternalFile && !note.isReadOnly) {
                                                                val offset = (textPart.startOffset + localField.selection.max).coerceIn(0, note.content.length)
                                                                onAddImagesFromUris(uris, offset)
                                                                transferableContent.consume { item -> item.uri != null && uris.contains(item.uri) }
                                                            } else {
                                                                transferableContent
                                                            }
                                                        }
                                                    }

                                                    RichImageClipboardScope(
                                                        enabled = !uiState.isExternalFile && !note.isReadOnly,
                                                        onPasteImages = { uris ->
                                                            val offset = (textPart.startOffset + localField.selection.max)
                                                                .coerceIn(0, note.content.length)
                                                            onAddImagesFromUris(uris, offset)
                                                        }
                                                    ) {
                                                        BasicTextField(
                                                            value = localField,
                                                            onValueChange = { updatedLocal ->
                                                                val currentFull = note.content
                                                                val safeStart = textPart.startOffset.coerceIn(0, currentFull.length)
                                                                val safeEnd = textPart.endOffset.coerceIn(safeStart, currentFull.length)
                                                                val needsLeadingNl = safeStart == currentFull.length &&
                                                                    safeStart > 0 &&
                                                                    currentFull[safeStart - 1] != '\n' &&
                                                                    updatedLocal.text.isNotEmpty()
                                                                val prefix = if (needsLeadingNl) "\n" else ""
                                                                val newFullText = currentFull.substring(0, safeStart) +
                                                                    prefix + updatedLocal.text +
                                                                    currentFull.substring(safeEnd)
                                                                val baseOff = safeStart + prefix.length
                                                                val globalSel = TextRange(
                                                                    (baseOff + updatedLocal.selection.start).coerceIn(0, newFullText.length),
                                                                    (baseOff + updatedLocal.selection.end).coerceIn(0, newFullText.length)
                                                                )
                                                                val prevText = localField.text
                                                                localField = updatedLocal
                                                                if (updatedLocal.text == prevText) {
                                                                    bodyFieldValue = bodyFieldValue.copy(selection = globalSel)
                                                                } else {
                                                                    handleBodyValueChange(
                                                                        TextFieldValue(newFullText, globalSel),
                                                                        checkNativePaste = true
                                                                    )
                                                                }
                                                            },
                                                            textStyle = bodyTextStyle,
                                                            visualTransformation = segVisual,
                                                            cursorBrush = SolidColor(note.color.accent),
                                                            onTextLayout = { segmentLayouts[textPart.id] = it },
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .defaultMinSize(minHeight = if (isLastPart) 140.dp else 28.dp)
                                                                .contentReceiver(segContentReceiver)
                                                                .onPreviewKeyEvent { keyEvent ->
                                                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                                                        keyEvent.isCtrlPressed &&
                                                                        keyEvent.key == Key.V &&
                                                                        !uiState.isExternalFile &&
                                                                        !note.isReadOnly
                                                                    ) {
                                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                                        val clipUris = SmartPasteHelper.extractImageUris(context, cm?.primaryClip)
                                                                        if (clipUris.isNotEmpty()) {
                                                                            val offset = (textPart.startOffset + localField.selection.max).coerceIn(0, note.content.length)
                                                                            onAddImagesFromUris(clipUris, offset)
                                                                            return@onPreviewKeyEvent true
                                                                        }
                                                                    }
                                                                    false
                                                                }
                                                                .onFocusChanged {
                                                                    if (it.isFocused) {
                                                                        selectedAttachmentId = null
                                                                        activeInlineTableFocus = null
                                                                    }
                                                                }
                                                                .onGloballyPositioned { segmentTopYs[textPart.id] = it.positionInParent().y }
                                                                .testTag("editor_segment_${textPart.id}")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val unplacedAttachments = remember(note.content, note.attachments) {
                        InlineNoteMediaHelper.unreferencedAttachments(note.content, note.attachments)
                    }
                    if (!uiState.isExternalFile && unplacedAttachments.isNotEmpty()) {
                        NoteAttachmentsStrip(
                            attachments = unplacedAttachments,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            readOnly = note.isReadOnly,
                            onOpenViewer = { unplacedIdx ->
                                val targetId = unplacedAttachments.getOrNull(unplacedIdx)?.id
                                val fullIdx = note.attachments.indexOfFirst { it.id == targetId }
                                if (fullIdx >= 0) viewerAttachmentIndex = fullIdx
                            },
                            onDeleteAttachment = onRemoveAttachment
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    val modifiedStr = remember(note.updatedAt) {
                        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
                    }
                    val statsContent = remember(note.content) {
                        InlineNoteMediaHelper.stripInlineImageMarkers(note.content)
                    }
                    val wordCount = remember(statsContent) {
                        statsContent.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                    }
                    val footerLine = if (uiPrefs.showWordCount) {
                        "${strings.modifiedAtLabel} $modifiedStr • $wordCount ${strings.wordsCount} • ${statsContent.length} ${strings.charsCount}"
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
                            NoteExportFormat.RTF -> exportRtfLauncher.launch(suggestedName)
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

            if (showImageSourceSheet) {
                val cm = remember(showImageSourceSheet) {
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                }
                val clipImageUris = remember(showImageSourceSheet) {
                    SmartPasteHelper.extractImageUris(context, cm?.primaryClip)
                }
                ImageSourcePickerSheet(
                    onPickGallery = {
                        galleryPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTakePhoto = { requestCameraWithPermission() },
                    onPasteClipboard = if (clipImageUris.isNotEmpty()) {
                        {
                            val cursorOffset = pendingInsertCursorOffset ?: bodyFieldValue.selection.max
                            pendingInsertCursorOffset = null
                            onAddImagesFromUris(clipImageUris, cursorOffset)
                        }
                    } else null,
                    onDismiss = { showImageSourceSheet = false }
                )
            }

            val activeLinkDraft = linkEditorState
            if (activeLinkDraft != null) {
                InsertEditLinkDialog(
                    initialLabel = activeLinkDraft.initialLabel,
                    initialUrl = activeLinkDraft.initialUrl,
                    isEditingExisting = activeLinkDraft.existingLink != null,
                    onDismiss = { linkEditorState = null },
                    onConfirm = { labelInput, urlInput ->
                        val result = LinkDetectorHelper.applyLinkEdit(
                            text = bodyFieldValue.text,
                            spans = richSpans,
                            isMarkdown = note.type == NoteType.MARKDOWN,
                            selectionStart = activeLinkDraft.selectionStart,
                            selectionEnd = activeLinkDraft.selectionEnd,
                            existingLink = activeLinkDraft.existingLink,
                            labelInput = labelInput,
                            urlInput = urlInput
                        )
                        if (result != null) {
                            val (newText, newSpans) = result
                            val oldLen = bodyFieldValue.text.length
                            val replaceEnd = (activeLinkDraft.existingLink?.end ?: activeLinkDraft.selectionEnd)
                                .coerceIn(0, oldLen)
                            val newCursor = (newText.length - (oldLen - replaceEnd)).coerceIn(0, newText.length)
                            richSpans = newSpans
                            lastLocalEditedText = newText
                            bodyFieldValue = TextFieldValue(newText, TextRange(newCursor))
                            externalSyncVersion++
                            if (note.type == NoteType.SIMPLE) {
                                onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(newSpans))
                            } else {
                                onContentChange(newText)
                            }
                            if (uiPrefs.smartAutoColorEnabled) onAutoColorCheck()
                        }
                        linkEditorState = null
                    },
                    onRemove = if (activeLinkDraft.existingLink != null) {
                        {
                            val (newText, newSpans) = LinkDetectorHelper.removeLink(
                                text = bodyFieldValue.text,
                                spans = richSpans,
                                isMarkdown = note.type == NoteType.MARKDOWN,
                                existingLink = activeLinkDraft.existingLink
                            )
                            richSpans = newSpans
                            lastLocalEditedText = newText
                            val safeSel = bodyFieldValue.selection.start.coerceIn(0, newText.length)
                            bodyFieldValue = TextFieldValue(newText, TextRange(safeSel))
                            externalSyncVersion++
                            if (note.type == NoteType.SIMPLE) {
                                onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(newSpans))
                            } else {
                                onContentChange(newText)
                            }
                            linkEditorState = null
                        }
                    } else null,
                    linkableNotes = linkableNotes,
                    currentNoteId = note.id,
                    isFrench = isFrench
                )
            }

            val openViewerIdx = viewerAttachmentIndex
            if (openViewerIdx != null && note.attachments.isNotEmpty()) {
                FullscreenImageViewerDialog(
                    attachments = note.attachments,
                    initialIndex = openViewerIdx,
                    imageAttachmentManager = imageAttachmentManager,
                    vaultKey = vaultKey,
                    canInsertInText = !uiState.isExternalFile && !note.isReadOnly,
                    isReadOnly = note.isReadOnly,
                    onShare = { att ->
                        scope.launch {
                            val shareIntent = onShareAttachment(att)
                            if (shareIntent != null) {
                                context.startActivity(Intent.createChooser(shareIntent, strings.shareImageAction))
                            }
                        }
                    },
                    onDownload = { att ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            scope.launch {
                                val res = imageAttachmentManager.saveImageToDownloads(att, vaultKey)
                                val msg = if (res.isSuccess) strings.imageDownloadedToast else strings.imageDownloadError
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            pendingDownloadAttachment = att
                            downloadImageLauncher.launch(att.filename)
                        }
                    },
                    onInsertInText = { att ->
                        val text = bodyFieldValue.text
                        val pos = bodyFieldValue.selection.max.coerceIn(0, text.length)
                        val (newText, newCursor) = InlineNoteMediaHelper.insertImageMarkersAtCursor(
                            content = text,
                            cursorOffset = pos,
                            filenames = listOf(att.filename)
                        )
                        if (note.type == NoteType.SIMPLE && richSpans.isNotEmpty()) {
                            val updatedSpans = RichSpanEngine.adjustSpansForTextChange(
                                spans = richSpans,
                                oldText = text,
                                newText = newText,
                                activeStyle = RichTextStyleState()
                            )
                            richSpans = updatedSpans
                            lastLocalEditedText = newText
                            bodyFieldValue = TextFieldValue(newText, TextRange(newCursor))
                            externalSyncVersion++
                            onContentAndFormattingChange(newText, RichTextCodec.encodeSpans(updatedSpans))
                        } else {
                            lastLocalEditedText = newText
                            bodyFieldValue = TextFieldValue(newText, TextRange(newCursor))
                            externalSyncVersion++
                            onContentChange(newText)
                        }
                    },
                    onDelete = { att ->
                        onRemoveAttachment(att.id)
                    },
                    onDismiss = { viewerAttachmentIndex = null }
                )
            }
        }
    }
}
