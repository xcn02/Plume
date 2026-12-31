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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.model.BlockListStyle
import com.example.data.model.DrawingBlock
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.ImageBlock
import com.example.data.model.MediaKind
import com.example.data.model.Note
import com.example.data.model.NoteAttachment
import com.example.data.model.NoteColor
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.model.PlumeDocument
import com.example.data.sync.NoteExportFormat
import com.example.data.sync.NoteExportFormatter
import com.example.features.drawing.DrawingDocument
import com.example.features.drawing.DrawingEditorDialog
import com.example.features.voice.VoiceRecorderManager
import com.example.features.voice.VoiceRecorderState
import com.example.features.voice.VoiceRecordingSheet
import com.example.ui.components.BlockDocumentCodec
import com.example.ui.components.BlockEditorController
import com.example.ui.components.BlockToolbar
import com.example.ui.components.ChecklistHelper
import com.example.ui.components.ColorPickerSheet
import com.example.ui.components.DetectedLink
import com.example.ui.components.DetectedLinkBar
import com.example.ui.components.RichTextStyleState
import com.example.ui.components.EditorLinkDraft
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.ImageSourcePickerSheet
import com.example.ui.components.InNoteSearchHelper
import com.example.ui.components.InsertEditLinkDialog
import com.example.ui.components.InteractiveChecklistEditor
import com.example.ui.components.InternalLinkHelper
import com.example.ui.components.LinkDetectorHelper
import com.example.ui.components.MarkdownLiveVisualTransformation
import com.example.ui.components.MarkdownTableHelper
import com.example.ui.components.MarkdownToolbar
import com.example.ui.components.NoteAttachmentsStrip
import com.example.ui.components.NoteExportDialog
import com.example.ui.components.NotePropertiesSheet
import com.example.ui.components.PlumeDocumentRenderer
import com.example.ui.components.RichImageClipboardScope
import com.example.ui.components.SmartColorAdvisor
import com.example.ui.components.SmartPasteHelper
import com.example.ui.components.SmartPasteResult
import com.example.ui.components.TemplateEditorDialog
import com.example.ui.components.VisualBlockEditor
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

private data class EditingDrawingState(
    val blockId: String?,
    val attachmentId: String?,
    val initialDoc: DrawingDocument?
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun NoteEditorScreen(
    uiState: EditorUiState,
    uiPrefs: com.example.data.local.AppUiPreferences,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onDocumentChange: (PlumeDocument) -> Unit = {},
    onToggleMarkdownSourceMode: () -> Unit = {},
    onMarkdownSourceDraftChange: (String) -> Unit = {},
    onClearSectionNotFound: () -> Unit = {},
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
    onToggleChecklistItem: (String, String) -> Unit = { _, _ -> },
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
    onAddImagesFromUris: (List<Uri>, String?, Int?) -> Unit = { _, _, _ -> },
    onCreateCameraCaptureTarget: (() -> Pair<File, Uri>)? = null,
    onAddCapturedPhotoFile: (File, String?, Int?) -> Unit = { _, _, _ -> },
    onAddAudioFromUri: (Uri, String?, Int?) -> Unit = { _, _, _ -> },
    onAddRecordedAudioFile: (File, Long, String?, Int?) -> Unit = { _, _, _, _ -> },
    onAddOrUpdateDrawing: (String?, String?, DrawingDocument, ByteArray, String?, Int?) -> Unit = { _, _, _, _, _, _ -> },
    onLoadDrawingDocument: suspend (String) -> DrawingDocument? = { null },
    onRemoveAttachment: (String) -> Unit = {},
    onResizeAttachment: (String, Int) -> Unit = { _, _ -> },
    onShareAttachment: suspend (NoteAttachment) -> Intent? = { null },
    onToggleArchive: (() -> Unit)? = null,
    linkableNotes: List<Note> = emptyList(),
    onJumpToSection: (String) -> Unit = {},
    onOpenInternalNote: ((String, String?) -> Boolean)? = null,
    startInDrawing: Boolean = false,
    startInVoice: Boolean = false,
    onSetNoteReminder: (Long?) -> Unit = {}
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
                if (!internal.targetId.isNullOrBlank()) {
                    onJumpToSection(internal.targetId)
                } else if (!currentReady.isPreviewMode) {
                    onTogglePreview()
                }
                return
            }
            val opened = onOpenInternalNote?.invoke(internal.noteId, internal.targetId) == true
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
    var showInsertSheet by remember { mutableStateOf(false) }
    var editingDrawingState by remember { mutableStateOf<EditingDrawingState?>(null) }
    var viewerAttachmentId by remember { mutableStateOf<String?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingInsertAfterBlockId by remember { mutableStateOf<String?>(null) }
    var pendingInsertCursorOffset by remember { mutableStateOf<Int?>(null) }
    var pendingDownloadAttachment by remember { mutableStateOf<NoteAttachment?>(null) }
    var showReminderMenu by remember { mutableStateOf(false) }
    var autoLaunchedAction by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Scheduled alarm will fire if granted */ }

    fun ensureNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            !com.example.features.tasks.ReminderScheduler.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val voiceRecorderManager = remember(context) { VoiceRecorderManager(context.applicationContext) }
    val voiceState by voiceRecorderManager.state.collectAsState()
    DisposableEffect(voiceRecorderManager) {
        onDispose { voiceRecorderManager.release() }
    }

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

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val afterId = pendingInsertAfterBlockId
        val cursorOffset = pendingInsertCursorOffset
        pendingInsertAfterBlockId = null
        pendingInsertCursorOffset = null
        if (uri != null) {
            onAddAudioFromUri(uri, afterId, cursorOffset)
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(5)
    ) { uris ->
        val afterId = pendingInsertAfterBlockId
        val cursorOffset = pendingInsertCursorOffset
        pendingInsertAfterBlockId = null
        pendingInsertCursorOffset = null
        if (uris.isNotEmpty()) {
            onAddImagesFromUris(uris, afterId, cursorOffset)
        }
    }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val captured = pendingCameraFile
        val afterId = pendingInsertAfterBlockId
        val cursorOffset = pendingInsertCursorOffset
        pendingCameraFile = null
        pendingInsertAfterBlockId = null
        pendingInsertCursorOffset = null
        if (saved && captured != null) {
            onAddCapturedPhotoFile(captured, afterId, cursorOffset)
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

    fun startVoiceRecordingInternal() {
        voiceRecorderManager.start().onFailure {
            scope.launch { snackbarHostState.showSnackbar(strings.features.voiceRecordingError) }
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecordingInternal()
        } else {
            scope.launch { snackbarHostState.showSnackbar(strings.features.voiceMicPermissionDenied) }
        }
    }
    fun requestVoiceRecordingWithPermission(afterBlockId: String?, cursorOffset: Int? = null) {
        pendingInsertAfterBlockId = afterBlockId
        pendingInsertCursorOffset = cursorOffset
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceRecordingInternal()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(uiState is EditorUiState.Ready, startInDrawing, startInVoice) {
        if (!autoLaunchedAction && uiState is EditorUiState.Ready && !uiState.note.isReadOnly) {
            if (startInDrawing && uiPrefs.drawingEnabled) {
                autoLaunchedAction = true
                editingDrawingState = EditingDrawingState(null, null, null)
            } else if (startInVoice && uiPrefs.voiceEnabled) {
                autoLaunchedAction = true
                requestVoiceRecordingWithPermission(null, null)
            }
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

            val initialDocument = remember(note.id) {
                BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            }
            val latestDocumentChange = rememberUpdatedState(onDocumentChange)
            val blockController = remember(note.id) {
                BlockEditorController(
                    initialDocument = initialDocument,
                    onDocumentChanged = { updatedDoc ->
                        latestDocumentChange.value(updatedDoc)
                        if (uiPrefs.smartAutoColorEnabled) onAutoColorCheck()
                    }
                )
            }
            LaunchedEffect(note.documentJson, note.content) {
                val decoded = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
                blockController.syncExternalDocument(decoded)
            }

            var sourceFieldValue by remember(note.id) {
                mutableStateOf(TextFieldValue(uiState.markdownSourceDraft))
            }
            LaunchedEffect(uiState.markdownSourceDraft, uiState.isMarkdownSourceMode) {
                if (sourceFieldValue.text != uiState.markdownSourceDraft) {
                    val maxLen = uiState.markdownSourceDraft.length
                    sourceFieldValue = sourceFieldValue.copy(
                        text = uiState.markdownSourceDraft,
                        selection = TextRange(
                            sourceFieldValue.selection.start.coerceIn(0, maxLen),
                            sourceFieldValue.selection.end.coerceIn(0, maxLen)
                        )
                    )
                }
            }

            var showFindBar by remember(note.id) { mutableStateOf(false) }
            var findQuery by remember(note.id) { mutableStateOf("") }
            var activeMatchIdx by remember(note.id) { mutableIntStateOf(0) }
            var selectedAttachmentId by remember(note.id) { mutableStateOf<String?>(null) }
            var linkEditorState by remember(note.id) { mutableStateOf<EditorLinkDraft?>(null) }
            val editorScrollState = rememberScrollState()
            var sourceTextLayout by remember(note.id) { mutableStateOf<TextLayoutResult?>(null) }
            var bodyTopY by remember(note.id) { mutableFloatStateOf(0f) }
            var docContainerTopY by remember(note.id) { mutableFloatStateOf(0f) }
            val blockYOffsets = remember(note.id) { mutableStateMapOf<String, Float>() }
            var highlightedBlockId by remember(note.id) { mutableStateOf<String?>(null) }

            LaunchedEffect(
                uiState.targetBlockId,
                uiState.targetBlockNonce,
                uiState.isPreviewMode,
                uiState.isMarkdownSourceMode,
                note.isReadOnly,
                blockYOffsets.size
            ) {
                val targetId = uiState.targetBlockId ?: return@LaunchedEffect
                if (uiState.isMarkdownSourceMode) return@LaunchedEffect
                var offset = blockYOffsets[targetId]
                if (offset == null) {
                    delay(80)
                    offset = blockYOffsets[targetId]
                }
                if (offset != null) {
                    val targetY = (docContainerTopY + offset - 28f).toInt().coerceAtLeast(0)
                    editorScrollState.animateScrollTo(targetY.coerceAtMost(editorScrollState.maxValue))
                    highlightedBlockId = targetId
                    delay(1800)
                    if (highlightedBlockId == targetId) {
                        highlightedBlockId = null
                    }
                }
            }

            LaunchedEffect(uiState.sectionNotFoundNotice) {
                if (uiState.sectionNotFoundNotice) {
                    snackbarHostState.showSnackbar(strings.sectionNotFoundNotice)
                    onClearSectionNotFound()
                }
            }

            val searchableText = remember(uiState.isMarkdownSourceMode, sourceFieldValue.text, blockController.document) {
                if (uiState.isMarkdownSourceMode) {
                    sourceFieldValue.text
                } else {
                    BlockDocumentCodec.toPlainText(blockController.document)
                }
            }
            val searchMatches = remember(searchableText, findQuery, showFindBar) {
                if (showFindBar) InNoteSearchHelper.findMatches(searchableText, findQuery) else emptyList()
            }
            LaunchedEffect(searchMatches.size) {
                activeMatchIdx = if (searchMatches.isEmpty()) 0 else activeMatchIdx.coerceIn(0, searchMatches.lastIndex)
            }
            fun jumpToMatch(targetIndex: Int) {
                if (searchMatches.isEmpty()) return
                val wrapped = ((targetIndex % searchMatches.size) + searchMatches.size) % searchMatches.size
                activeMatchIdx = wrapped
                val globalOffset = searchMatches[wrapped].first
                if (uiState.isMarkdownSourceMode) {
                    val layout = sourceTextLayout
                    if (layout != null) {
                        val charOffset = globalOffset.coerceIn(0, layout.layoutInput.text.length)
                        val rect = layout.getCursorRect(charOffset)
                        val targetScroll = (bodyTopY + rect.top - 120f).toInt().coerceAtLeast(0)
                        scope.launch { editorScrollState.animateScrollTo(targetScroll) }
                    }
                } else if (findQuery.isNotBlank()) {
                    val matchingBlock = blockController.document.blocks.firstOrNull { blk ->
                        BlockDocumentCodec.toPlainText(PlumeDocument(blocks = listOf(blk)))
                            .contains(findQuery, ignoreCase = true)
                    }
                    val y = matchingBlock?.let { blockYOffsets[it.id] }
                    if (y != null) {
                        val targetY = (docContainerTopY + y - 60f).toInt().coerceAtLeast(0)
                        scope.launch { editorScrollState.animateScrollTo(targetY.coerceAtMost(editorScrollState.maxValue)) }
                    }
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
            val fontSp = effectiveFontSize.bodySp.sp
            val bodyTextStyle = TextStyle(
                fontFamily = chosenFont,
                fontSize = fontSp,
                lineHeight = (effectiveFontSize.bodySp + 8).sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            fun applySourceSmartPaste(replaceStart: Int, replaceEnd: Int, result: SmartPasteResult) {
                val oldText = sourceFieldValue.text
                val s = replaceStart.coerceIn(0, oldText.length)
                val e = replaceEnd.coerceIn(s, oldText.length)
                when (result) {
                    is SmartPasteResult.MarkdownPaste -> {
                        val pasted = result.markdownText
                        val finalText = oldText.substring(0, s) + pasted + oldText.substring(e)
                        sourceFieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        onMarkdownSourceDraftChange(finalText)
                    }
                    is SmartPasteResult.SimpleRichPaste -> {
                        val pasted = BlockDocumentCodec.toMarkdown(
                            PlumeDocument(
                                blocks = listOf(
                                    com.example.data.model.ParagraphBlock(
                                        runs = BlockDocumentCodec.richSpansToRuns(result.plainText, result.spans)
                                    )
                                )
                            )
                        )
                        val finalText = oldText.substring(0, s) + pasted + oldText.substring(e)
                        sourceFieldValue = TextFieldValue(finalText, TextRange(s + pasted.length))
                        onMarkdownSourceDraftChange(finalText)
                    }
                    is SmartPasteResult.ImagePaste -> {
                        onAddImagesFromUris(result.uris, null, null)
                    }
                }
                if (uiPrefs.smartAutoColorEnabled) {
                    onAutoColorCheck()
                }
            }

            fun handleSourceValueChange(updated: TextFieldValue, checkNativePaste: Boolean) {
                val oldText = sourceFieldValue.text
                val newText = updated.text
                if (checkNativePaste && oldText != newText) {
                    val autoContinued = ChecklistHelper.applyListAutoContinuation(sourceFieldValue, updated)
                    if (autoContinued != null) {
                        handleSourceValueChange(autoContinued, checkNativePaste = false)
                        return
                    }
                }
                if (checkNativePaste && uiPrefs.smartPasteEnabled && oldText != newText) {
                    val minLen = minOf(oldText.length, newText.length)
                    var prefix = 0
                    while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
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
                        val smartResult = SmartPasteHelper.tryMatchNativePaste(context, insertedPlain, NoteType.MARKDOWN)
                        if (smartResult != null) {
                            applySourceSmartPaste(editStart, oldEditEnd, smartResult)
                            scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                            return
                        }
                    }
                }
                sourceFieldValue = updated
                if (oldText != newText) {
                    onMarkdownSourceDraftChange(newText)
                    if (uiPrefs.smartAutoColorEnabled) onAutoColorCheck()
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
                            if (uiState.isExternalFile) {
                                Text(
                                    text = uiState.externalFileName ?: note.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = FrauncesFontFamily,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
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
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = FrauncesFontFamily,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                ),
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                        },
                        actions = {
                            if (!note.isReadOnly && !uiState.isPreviewMode) {
                                IconButton(
                                    onClick = onUndo,
                                    enabled = uiState.canUndo,
                                    modifier = Modifier.testTag("editor_topbar_undo")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = strings.undo,
                                        tint = if (uiState.canUndo) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                        }
                                    )
                                }
                            }
                            if (!uiState.isExternalFile) {
                                IconButton(
                                    onClick = onTogglePin,
                                    modifier = Modifier.testTag("editor_topbar_pin")
                                ) {
                                    Icon(
                                        imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = if (note.isPinned) strings.unpinAction else strings.pinAction,
                                        tint = if (note.isPinned) note.color.accent else MaterialTheme.colorScheme.onSurface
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
                                    if (!uiState.isExternalFile && !note.isVaulted) {
                                        DropdownMenuItem(
                                            text = {
                                                val activeRem = note.reminderAt
                                                Text(
                                                    if (activeRem != null) {
                                                        val formatted = com.example.features.tasks.TasksManager.formatLocalDateTimeShort(
                                                            activeRem,
                                                            isFrench = isFrench
                                                        )
                                                        if (isFrench) "Rappel · $formatted" else "Reminder · $formatted"
                                                    } else {
                                                        if (isFrench) "Rappel" else "Reminder"
                                                    }
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (note.reminderAt != null) Icons.Filled.Notifications else Icons.Filled.NotificationsNone,
                                                    contentDescription = null,
                                                    tint = if (note.reminderAt != null) note.color.accent else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                showReminderMenu = true
                                            },
                                            modifier = Modifier.testTag("editor_reminder_menu")
                                        )
                                    }
                                    if (!uiState.isExternalFile && !note.isReadOnly) {
                                        DropdownMenuItem(
                                            text = { Text("${strings.features.insertMenuAction}…") },
                                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                val (bid, off) = blockController.captureInsertionPoint()
                                                pendingInsertAfterBlockId = bid
                                                pendingInsertCursorOffset = off
                                                showInsertSheet = true
                                            },
                                            modifier = Modifier.testTag("editor_insert_menu")
                                        )
                                    }
                                    if (!note.isReadOnly && uiPrefs.tasksEnabled) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (uiState.isChecklistMode) {
                                                        if (isFrench) "Quitter le mode liste" else "Exit checklist mode"
                                                    } else {
                                                        strings.checklistModeLabel
                                                    }
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Checklist,
                                                    contentDescription = null,
                                                    tint = if (uiState.isChecklistMode) note.color.accent else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onToggleChecklistMode()
                                            },
                                            modifier = Modifier.testTag("editor_checklist_toggle")
                                        )
                                    }
                                    if (!note.isReadOnly) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (uiState.isMarkdownSourceMode) {
                                                        strings.visualEditorModeLabel
                                                    } else {
                                                        strings.markdownSourceModeLabel
                                                    }
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (uiState.isMarkdownSourceMode) {
                                                        Icons.Default.Edit
                                                    } else {
                                                        Icons.Default.Code
                                                    },
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onToggleMarkdownSourceMode()
                                            },
                                            modifier = Modifier.testTag("editor_source_mode_toggle")
                                        )
                                    }
                                    if (uiState.isExternalFile) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                        )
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
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                        )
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
                                            text = { Text(strings.saveAsTemplateAction) },
                                            leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showSaveTemplateDialog = true
                                            },
                                            modifier = Modifier.testTag("editor_save_as_template_menu")
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.exportShare) },
                                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showExportDialog = true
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
                        val cursorDetectedLink = if (uiState.isMarkdownSourceMode) {
                            LinkDetectorHelper.findLinkAtOffset(
                                text = sourceFieldValue.text,
                                offset = sourceFieldValue.selection.start,
                                isMarkdown = true,
                                richSpans = emptyList()
                            )
                        } else {
                            blockController.activeLink
                        }
                        fun openLinkDialogForSelectionOrLink(explicitExisting: DetectedLink? = cursorDetectedLink) {
                            if (!uiState.isMarkdownSourceMode) {
                                linkEditorState = if (explicitExisting != null) {
                                    EditorLinkDraft(
                                        initialLabel = explicitExisting.label,
                                        initialUrl = explicitExisting.url,
                                        selectionStart = explicitExisting.start,
                                        selectionEnd = explicitExisting.end,
                                        existingLink = explicitExisting
                                    )
                                } else {
                                    blockController.buildLinkDraft()
                                }
                                return
                            }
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
                            val selMin = sourceFieldValue.selection.min
                            val selMax = sourceFieldValue.selection.max
                            if (selMax > selMin) {
                                val selectedText = sourceFieldValue.text.substring(selMin, selMax)
                                linkEditorState = EditorLinkDraft(
                                    initialLabel = selectedText,
                                    initialUrl = LinkDetectorHelper.normalizeUserLinkInput(selectedText) ?: "",
                                    selectionStart = selMin,
                                    selectionEnd = selMax,
                                    existingLink = null
                                )
                            } else {
                                val bareToken = LinkDetectorHelper.findBareDomainTokenAt(sourceFieldValue.text, selMin)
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
                        Column(
                            modifier = Modifier
                                .imePadding()
                                .navigationBarsPadding()
                        ) {
                            DetectedLinkBar(
                                link = cursorDetectedLink,
                                onOpenUrl = { url -> openUrlSafe(url) },
                                onCopyUrl = { url ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("URL", url))
                                    Toast.makeText(context, strings.linkCopiedToast, Toast.LENGTH_SHORT).show()
                                },
                                onEditLink = { existing -> openLinkDialogForSelectionOrLink(existing) },
                                resolveLinkDisplay = { rawUrl ->
                                    val parsed = InternalLinkHelper.parseLink(rawUrl) ?: return@DetectedLinkBar null
                                    val target = if (parsed.noteId == note.id) note else linkableNotes.firstOrNull { it.id == parsed.noteId }
                                    val noteTitle = target?.title?.ifBlank {
                                        if (isFrench) "Sans titre" else "Untitled"
                                    } ?: if (isFrench) "Note introuvable" else "Note not found"
                                    val sec = parsed.targetId?.let { tid ->
                                        target?.let { InternalLinkHelper.extractHeadings(it) }
                                            ?.firstOrNull { it.blockId == tid || it.slug == tid }?.text ?: tid
                                    }
                                    if (sec != null) "$noteTitle › $sec" else noteTitle
                                }
                            )
                            if (!uiState.isMarkdownSourceMode) {
                                AnimatedVisibility(visible = blockController.hasTextSelection) {
                                    SelectionQuickFormatBar(
                                        style = blockController.activeStyle,
                                        accentColor = note.color.accent,
                                        onBold = { blockController.toggleBold() },
                                        onItalic = { blockController.toggleItalic() },
                                        onUnderline = { blockController.toggleUnderline() },
                                        onStrike = { blockController.toggleStrike() },
                                        onHighlight = {
                                            val cur = blockController.activeStyle.highlightHex
                                            blockController.setHighlightColor(if (cur.isNullOrBlank()) "#FFF176" else null)
                                        },
                                        onLink = { openLinkDialogForSelectionOrLink(cursorDetectedLink) },
                                        onClear = { blockController.clearFormatting() }
                                    )
                                }
                                BlockToolbar(
                                    controller = blockController,
                                    canUndo = uiState.canUndo,
                                    canRedo = uiState.canRedo,
                                    onUndo = onUndo,
                                    onRedo = onRedo,
                                    onSmartPaste = {
                                        val result = SmartPasteHelper.readSmartClipboard(context, NoteType.SIMPLE)
                                        if (result is SmartPasteResult.ImagePaste) {
                                            if (!uiState.isExternalFile && !note.isReadOnly) {
                                                val (bid, off) = blockController.captureInsertionPoint()
                                                onAddImagesFromUris(result.uris, bid, off)
                                            }
                                        } else if (result != null) {
                                            blockController.applySmartPaste(result)
                                            scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                                        }
                                    },
                                    onOpenInsertMenu = if (!uiState.isExternalFile && !note.isReadOnly) {
                                        {
                                            val (bid, off) = blockController.captureInsertionPoint()
                                            pendingInsertAfterBlockId = bid
                                            pendingInsertCursorOffset = off
                                            showInsertSheet = true
                                        }
                                    } else null,
                                    onAddImage = if (!uiState.isExternalFile && !note.isReadOnly) {
                                        {
                                            val (bid, off) = blockController.captureInsertionPoint()
                                            pendingInsertAfterBlockId = bid
                                            pendingInsertCursorOffset = off
                                            showImageSourceSheet = true
                                        }
                                    } else null,
                                    onAddDrawing = if (!uiState.isExternalFile && !note.isReadOnly && uiPrefs.drawingEnabled) {
                                        {
                                            val (bid, off) = blockController.captureInsertionPoint()
                                            pendingInsertAfterBlockId = bid
                                            pendingInsertCursorOffset = off
                                            editingDrawingState = EditingDrawingState(null, null, null)
                                        }
                                    } else null,
                                    onRecordVoice = if (!uiState.isExternalFile && !note.isReadOnly && uiPrefs.voiceEnabled) {
                                        {
                                            val (bid, off) = blockController.captureInsertionPoint()
                                            requestVoiceRecordingWithPermission(bid, off)
                                        }
                                    } else null,
                                    onAddAudio = if (!uiState.isExternalFile && !note.isReadOnly && uiPrefs.voiceEnabled) {
                                        {
                                            val (bid, off) = blockController.captureInsertionPoint()
                                            pendingInsertAfterBlockId = bid
                                            pendingInsertCursorOffset = off
                                            audioPickerLauncher.launch(arrayOf("audio/*"))
                                        }
                                    } else null,
                                    tasksEnabled = uiPrefs.tasksEnabled,
                                    onOpenLinkEditor = { openLinkDialogForSelectionOrLink(cursorDetectedLink) }
                                )
                            } else {
                                MarkdownToolbar(
                                    noteType = NoteType.MARKDOWN,
                                    value = sourceFieldValue,
                                    onValueChange = { updated -> handleSourceValueChange(updated, checkNativePaste = false) },
                                    canUndo = uiState.canUndo,
                                    canRedo = uiState.canRedo,
                                    onUndo = onUndo,
                                    onRedo = onRedo,
                                    onSmartPaste = {
                                        val result = SmartPasteHelper.readSmartClipboard(context, NoteType.MARKDOWN)
                                        if (result is SmartPasteResult.ImagePaste) {
                                            if (!uiState.isExternalFile && !note.isReadOnly) {
                                                onAddImagesFromUris(result.uris, null, null)
                                            }
                                        } else if (result != null) {
                                            applySourceSmartPaste(
                                                replaceStart = sourceFieldValue.selection.min,
                                                replaceEnd = sourceFieldValue.selection.max,
                                                result = result
                                            )
                                            scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                                        }
                                    },
                                    onAddImage = if (!uiState.isExternalFile && !note.isReadOnly) {
                                        {
                                            pendingInsertAfterBlockId = null
                                            pendingInsertCursorOffset = null
                                            showImageSourceSheet = true
                                        }
                                    } else null,
                                    hasActiveLink = cursorDetectedLink != null,
                                    onOpenLinkEditor = { openLinkDialogForSelectionOrLink(cursorDetectedLink) },
                                    tasksEnabled = uiPrefs.tasksEnabled
                                )
                            }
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
                        .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp)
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

                    // Title is pinned in the sticky TopAppBar so it stays visible while scrolling.

                    // Tags strip (hidden for direct external files since plain .md/.txt has no Plume tag header)
                    if (!uiState.isExternalFile) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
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
                                    label = { Text("tag", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                    modifier = Modifier.testTag("editor_add_tag_button")
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )

                    if (uiState.isPreviewMode || note.isReadOnly) {
                        PlumeDocumentRenderer(
                            document = blockController.document,
                            onToggleChecklistItem = onToggleChecklistItem,
                            baseFontSizeSp = effectiveFontSize.bodySp.toFloat(),
                            isDark = isDark,
                            searchQuery = if (showFindBar) findQuery else "",
                            attachments = note.attachments,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            onClickAttachment = { idx ->
                                val clicked = note.attachments.getOrNull(idx)
                                if (clicked != null && clicked.mediaType != MediaKind.AUDIO) {
                                    viewerAttachmentId = clicked.id
                                }
                            },
                            knownNoteIds = if (linkableNotes.isNotEmpty()) knownNoteIds else null,
                            onOpenInternalLink = { parsed ->
                                openUrlSafe(InternalLinkHelper.buildLink(parsed.noteId, parsed.targetId))
                            },
                            highlightedBlockId = highlightedBlockId,
                            onHeadingPositioned = { blockId, yInRenderer ->
                                blockYOffsets[blockId] = yInRenderer
                            },
                            onCopySectionLink = if (!uiState.isExternalFile) {
                                { anchor ->
                                    val sectionUrl = InternalLinkHelper.buildLink(note.id, anchor.blockId)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Plume Section", sectionUrl))
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (isFrench) "Lien vers « ${anchor.text} » copié"
                                            else "Link to “${anchor.text}” copied"
                                        )
                                    }
                                }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 220.dp)
                                .onGloballyPositioned { coords ->
                                    docContainerTopY = coords.positionInParent().y
                                }
                                .padding(bottom = 16.dp)
                        )
                    } else if (uiState.isChecklistMode) {
                        val checklistMd = remember(blockController.document) {
                            BlockDocumentCodec.toMarkdown(blockController.document)
                        }
                        InteractiveChecklistEditor(
                            content = checklistMd,
                            noteType = NoteType.MARKDOWN,
                            accentColor = note.color.accent,
                            bodyTextStyle = bodyTextStyle,
                            readOnly = note.isReadOnly,
                            onContentChange = { updatedText ->
                                val nextDoc = BlockDocumentCodec.fromMarkdown(
                                    markdown = updatedText,
                                    existingDoc = blockController.document,
                                    attachments = note.attachments
                                )
                                onDocumentChange(nextDoc)
                            },
                            onSwitchToTextMode = onToggleChecklistMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 260.dp)
                                .padding(bottom = 16.dp)
                        )
                    } else if (uiState.isMarkdownSourceMode) {
                        val activeSearch = if (showFindBar) findQuery else ""
                        val visualTransformation = remember(
                            effectiveFontSize,
                            isDark,
                            note.color.accent,
                            chosenFont,
                            activeSearch,
                            activeMatchIdx
                        ) {
                            MarkdownLiveVisualTransformation(
                                baseFontSize = fontSp,
                                isDark = isDark,
                                accentColor = note.color.accent,
                                linkColor = note.color.accent,
                                codeBg = if (isDark) androidx.compose.ui.graphics.Color(0xFF33302B) else androidx.compose.ui.graphics.Color(0xFFECE6DC),
                                highlightBg = if (isDark) androidx.compose.ui.graphics.Color(0xFF5E4A16) else androidx.compose.ui.graphics.Color(0xFFFFF176).copy(alpha = 0.55f),
                                mutedSyntaxColor = if (isDark) androidx.compose.ui.graphics.Color(0xFF8C8479) else androidx.compose.ui.graphics.Color(0xFF938B80),
                                bodyFontFamily = chosenFont,
                                searchQuery = activeSearch,
                                activeMatchIndex = activeMatchIdx
                            )
                        }
                        val sourceContentReceiver = remember(uiState.isExternalFile, note.isReadOnly) {
                            ReceiveContentListener { transferableContent ->
                                val uris = SmartPasteHelper.extractImageUris(context, transferableContent.clipEntry.clipData)
                                if (uris.isNotEmpty() && !uiState.isExternalFile && !note.isReadOnly) {
                                    onAddImagesFromUris(uris, null, null)
                                    transferableContent.consume { item -> item.uri != null && uris.contains(item.uri) }
                                } else {
                                    transferableContent
                                }
                            }
                        }
                        RichImageClipboardScope(
                            enabled = !uiState.isExternalFile && !note.isReadOnly,
                            onPasteImages = { uris -> onAddImagesFromUris(uris, null, null) }
                        ) {
                            BasicTextField(
                                value = sourceFieldValue,
                                onValueChange = { updated -> handleSourceValueChange(updated, checkNativePaste = true) },
                                textStyle = bodyTextStyle,
                                visualTransformation = visualTransformation,
                                cursorBrush = SolidColor(note.color.accent),
                                onTextLayout = { sourceTextLayout = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 320.dp)
                                    .contentReceiver(sourceContentReceiver)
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
                                                onAddImagesFromUris(clipUris, null, null)
                                                return@onPreviewKeyEvent true
                                            }
                                        }
                                        false
                                    }
                                    .onGloballyPositioned { bodyTopY = it.positionInParent().y }
                                    .testTag("editor_source_input"),
                                decorationBox = { inner ->
                                    if (sourceFieldValue.text.isEmpty()) {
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
                        }
                    } else {
                        val activeSearch = if (showFindBar) findQuery else ""
                        VisualBlockEditor(
                            controller = blockController,
                            attachments = note.attachments,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            readOnly = note.isReadOnly,
                            bodyTextStyle = bodyTextStyle,
                            accentColor = note.color.accent,
                            isDark = isDark,
                            searchQuery = activeSearch,
                            activeMatchIndex = activeMatchIdx,
                            highlightedBlockId = highlightedBlockId,
                            selectedImageId = selectedAttachmentId,
                            onSelectImage = { selectedAttachmentId = it },
                            onOpenImageViewer = { att ->
                                if (att.mediaType != MediaKind.AUDIO) {
                                    viewerAttachmentId = att.id
                                }
                            },
                            onResizeImage = onResizeAttachment,
                            onRemoveAttachment = onRemoveAttachment,
                            onCopyImage = { att ->
                                scope.launch {
                                    val uri = imageAttachmentManager.createClipboardImageUri(att, vaultKey)
                                    if (uri != null) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Plume Image", uri))
                                        Toast.makeText(context, strings.imageCopiedToast, Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, strings.imageImportError, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onCutImage = { att ->
                                scope.launch {
                                    val uri = imageAttachmentManager.createClipboardImageUri(att, vaultKey)
                                    if (uri != null) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Plume Image", uri))
                                        Toast.makeText(context, strings.imageCopiedToast, Toast.LENGTH_SHORT).show()
                                        if (selectedAttachmentId == att.id) selectedAttachmentId = null
                                        onRemoveAttachment(att.id)
                                    } else {
                                        Toast.makeText(context, strings.imageImportError, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onPasteImage = {
                                if (!uiState.isExternalFile && !note.isReadOnly) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipUris = SmartPasteHelper.extractImageUris(context, cm?.primaryClip)
                                    if (clipUris.isNotEmpty()) {
                                        val (bid, off) = blockController.captureInsertionPoint()
                                        onAddImagesFromUris(clipUris, bid, off)
                                    }
                                }
                            },
                            onShareAudio = { att ->
                                scope.launch {
                                    val shareIntent = onShareAttachment(att)
                                    if (shareIntent != null) {
                                        context.startActivity(Intent.createChooser(shareIntent, strings.shareAction))
                                    }
                                }
                            },
                            onEditDrawing = if (!uiState.isExternalFile && !note.isReadOnly && uiPrefs.drawingEnabled) {
                                { drawingBlock, att ->
                                    scope.launch {
                                        val loaded = att?.let { onLoadDrawingDocument(it.id) }
                                        editingDrawingState = EditingDrawingState(
                                            blockId = drawingBlock.id,
                                            attachmentId = att?.id,
                                            initialDoc = loaded
                                        )
                                    }
                                }
                            } else null,
                            onOpenDrawingViewer = { att -> viewerAttachmentId = att.id },
                            onOpenUrl = { url -> openUrlSafe(url) },
                            onCopySectionLink = if (!uiState.isExternalFile) {
                                { anchor ->
                                    val sectionUrl = InternalLinkHelper.buildLink(note.id, anchor.blockId)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Plume Section", sectionUrl))
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (isFrench) "Lien vers « ${anchor.text} » copié"
                                            else "Link to “${anchor.text}” copied"
                                        )
                                    }
                                }
                            } else null,
                            onBlockPositioned = { blockId, yInEditor ->
                                blockYOffsets[blockId] = yInEditor
                            },
                            onSmartPasteDetected = {
                                scope.launch { snackbarHostState.showSnackbar(strings.smartPasteAppliedSnackbar) }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 320.dp)
                                .onGloballyPositioned { coords ->
                                    docContainerTopY = coords.positionInParent().y
                                }
                                .testTag("editor_body_input")
                        )
                    }

                    val unplacedAttachments = remember(note.attachments, blockController.document) {
                        val refIds = blockController.document.referencedAttachmentIds()
                        val refNames = blockController.document.referencedFilenames()
                        note.attachments.filter { att ->
                            att.id !in refIds &&
                                att.filename !in refNames &&
                                att.storageFilename() !in refNames &&
                                (att.companionFilename.isBlank() ||
                                    (att.companionFilename !in refNames &&
                                        att.companionStorageFilename() !in refNames))
                        }
                    }
                    if (!uiState.isExternalFile && unplacedAttachments.isNotEmpty()) {
                        NoteAttachmentsStrip(
                            attachments = unplacedAttachments,
                            imageAttachmentManager = imageAttachmentManager,
                            vaultKey = vaultKey,
                            readOnly = note.isReadOnly,
                            onOpenViewer = { unplacedIdx ->
                                val att = unplacedAttachments.getOrNull(unplacedIdx)
                                if (att != null && att.mediaType != MediaKind.AUDIO) {
                                    viewerAttachmentId = att.id
                                }
                            },
                            onDeleteAttachment = onRemoveAttachment
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    val modifiedStr = remember(note.updatedAt) {
                        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
                    }
                    val statsContent = remember(blockController.document) {
                        BlockDocumentCodec.toPlainText(blockController.document)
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

            if (showReminderMenu) {
                AlertDialog(
                    onDismissRequest = { showReminderMenu = false },
                    title = { Text(if (isFrench) "Rappel de la note" else "Note reminder") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            note.reminderAt?.let { existingTs ->
                                Text(
                                    text = com.example.features.tasks.TasksManager.formatLocalDateTimeShort(
                                        existingTs,
                                        isFrench = isFrench
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showReminderMenu = false
                                        ensureNotificationPermission()
                                        onSetNoteReminder(com.example.features.tasks.TasksManager.presetLaterToday())
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (isFrench) "Aujourd’hui" else "Today", maxLines = 1) }
                                OutlinedButton(
                                    onClick = {
                                        showReminderMenu = false
                                        ensureNotificationPermission()
                                        onSetNoteReminder(com.example.features.tasks.TasksManager.presetTomorrowMorning())
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (isFrench) "Demain 8h" else "Tomorrow", maxLines = 1) }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showReminderMenu = false
                                        ensureNotificationPermission()
                                        onSetNoteReminder(com.example.features.tasks.TasksManager.presetNextWeekMorning())
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (isFrench) "Sem. proch." else "Next week", maxLines = 1) }
                                OutlinedButton(
                                    onClick = {
                                        showReminderMenu = false
                                        val baseCal = java.util.Calendar.getInstance().apply {
                                            timeInMillis = note.reminderAt ?: com.example.features.tasks.TasksManager.presetTomorrowMorning()
                                        }
                                        android.app.DatePickerDialog(
                                            context,
                                            { _, y, m, d ->
                                                android.app.TimePickerDialog(
                                                    context,
                                                    { _, hh, mm ->
                                                        val chosen = java.util.Calendar.getInstance().apply {
                                                            set(y, m, d, hh, mm, 0)
                                                            set(java.util.Calendar.MILLISECOND, 0)
                                                        }
                                                        ensureNotificationPermission()
                                                        onSetNoteReminder(chosen.timeInMillis)
                                                    },
                                                    baseCal.get(java.util.Calendar.HOUR_OF_DAY),
                                                    baseCal.get(java.util.Calendar.MINUTE),
                                                    true
                                                ).show()
                                            },
                                            baseCal.get(java.util.Calendar.YEAR),
                                            baseCal.get(java.util.Calendar.MONTH),
                                            baseCal.get(java.util.Calendar.DAY_OF_MONTH)
                                        ).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (isFrench) "Choisir…" else "Pick…", maxLines = 1) }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showReminderMenu = false }) {
                            Text(if (isFrench) "Fermer" else "Close", maxLines = 1, softWrap = false)
                        }
                    },
                    dismissButton = if (note.reminderAt != null) {
                        {
                            TextButton(
                                onClick = {
                                    showReminderMenu = false
                                    onSetNoteReminder(null)
                                }
                            ) {
                                Text(
                                    if (isFrench) "Retirer" else "Remove",
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else null
                )
            }

            if (showSaveTemplateDialog) {
                TemplateEditorDialog(
                    initial = NoteTemplate(
                        id = "custom_${UUID.randomUUID()}",
                        name = note.title.ifBlank { strings.untitledNote },
                        description = "",
                        titlePattern = note.title,
                        content = BlockDocumentCodec.toMarkdown(blockController.document),
                        documentJson = BlockDocumentCodec.encode(blockController.document),
                        schemaVersion = blockController.document.schemaVersion,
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
                            val (curBid, curOff) = blockController.captureInsertionPoint()
                            val afterId = pendingInsertAfterBlockId ?: curBid
                            val cursorOff = pendingInsertCursorOffset ?: curOff
                            pendingInsertAfterBlockId = null
                            pendingInsertCursorOffset = null
                            onAddImagesFromUris(clipImageUris, afterId, cursorOff)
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
                        if (uiState.isMarkdownSourceMode) {
                            val result = LinkDetectorHelper.applyLinkEdit(
                                text = sourceFieldValue.text,
                                spans = emptyList(),
                                isMarkdown = true,
                                selectionStart = activeLinkDraft.selectionStart,
                                selectionEnd = activeLinkDraft.selectionEnd,
                                existingLink = activeLinkDraft.existingLink,
                                labelInput = labelInput,
                                urlInput = urlInput
                            )
                            if (result != null) {
                                val (newText, _) = result
                                val oldLen = sourceFieldValue.text.length
                                val replaceEnd = (activeLinkDraft.existingLink?.end ?: activeLinkDraft.selectionEnd)
                                    .coerceIn(0, oldLen)
                                val newCursor = (newText.length - (oldLen - replaceEnd)).coerceIn(0, newText.length)
                                sourceFieldValue = TextFieldValue(newText, TextRange(newCursor))
                                onMarkdownSourceDraftChange(newText)
                                if (uiPrefs.smartAutoColorEnabled) onAutoColorCheck()
                            }
                        } else {
                            blockController.applyLinkEdit(labelInput, urlInput)
                        }
                        linkEditorState = null
                    },
                    onRemove = if (activeLinkDraft.existingLink != null) {
                        {
                            if (uiState.isMarkdownSourceMode) {
                                val (newText, _) = LinkDetectorHelper.removeLink(
                                    text = sourceFieldValue.text,
                                    spans = emptyList(),
                                    isMarkdown = true,
                                    existingLink = activeLinkDraft.existingLink
                                )
                                val safeSel = sourceFieldValue.selection.start.coerceIn(0, newText.length)
                                sourceFieldValue = TextFieldValue(newText, TextRange(safeSel))
                                onMarkdownSourceDraftChange(newText)
                            } else {
                                blockController.removeActiveLink()
                            }
                            linkEditorState = null
                        }
                    } else null,
                    linkableNotes = linkableNotes,
                    currentNote = note,
                    currentNoteId = note.id,
                    isFrench = isFrench
                )
            }

            if (showInsertSheet) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { showInsertSheet = false },
                    sheetState = sheetState,
                    modifier = Modifier.testTag("editor_insert_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InsertSheetRow(
                            icon = Icons.Default.AddPhotoAlternate,
                            label = strings.addImageAction,
                            tag = "insert_sheet_image",
                            onClick = {
                                showInsertSheet = false
                                showImageSourceSheet = true
                            }
                        )
                        if (uiPrefs.drawingEnabled) {
                            InsertSheetRow(
                                icon = Icons.Default.Brush,
                                label = strings.features.addDrawingAction,
                                tag = "insert_sheet_drawing",
                                onClick = {
                                    showInsertSheet = false
                                    editingDrawingState = EditingDrawingState(null, null, null)
                                }
                            )
                        }
                        if (uiPrefs.voiceEnabled) {
                            InsertSheetRow(
                                icon = Icons.Default.Mic,
                                label = strings.features.recordVoiceNoteAction,
                                tag = "insert_sheet_record_voice",
                                onClick = {
                                    showInsertSheet = false
                                    requestVoiceRecordingWithPermission(pendingInsertAfterBlockId, pendingInsertCursorOffset)
                                }
                            )
                            InsertSheetRow(
                                icon = Icons.Default.AudioFile,
                                label = strings.addAudioAction,
                                tag = "insert_sheet_add_audio",
                                onClick = {
                                    showInsertSheet = false
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                }
                            )
                        }
                        if (uiPrefs.tasksEnabled) {
                            InsertSheetRow(
                                icon = Icons.Default.Checklist,
                                label = strings.checklistModeLabel,
                                tag = "insert_sheet_checkboxes",
                                onClick = {
                                    showInsertSheet = false
                                    if (!uiState.isMarkdownSourceMode) {
                                        blockController.toggleListBlock(BlockListStyle.CHECKLIST)
                                    } else {
                                        onToggleChecklistMode()
                                    }
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }

            val activeDrawingState = editingDrawingState
            if (activeDrawingState != null) {
                DrawingEditorDialog(
                    initialDocument = activeDrawingState.initialDoc,
                    onSave = { doc, pngBytes ->
                        val (curBid, curOff) = blockController.captureInsertionPoint()
                        val afterId = pendingInsertAfterBlockId ?: curBid
                        val cursorOff = pendingInsertCursorOffset ?: curOff
                        pendingInsertAfterBlockId = null
                        pendingInsertCursorOffset = null
                        onAddOrUpdateDrawing(
                            activeDrawingState.blockId,
                            activeDrawingState.attachmentId,
                            doc,
                            pngBytes,
                            afterId,
                            cursorOff
                        )
                        editingDrawingState = null
                    },
                    onDismiss = { editingDrawingState = null }
                )
            }

            if (voiceState !is VoiceRecorderState.Idle) {
                VoiceRecordingSheet(
                    state = voiceState,
                    onPauseOrResume = {
                        if (voiceState is VoiceRecorderState.Paused) {
                            voiceRecorderManager.resume()
                        } else {
                            voiceRecorderManager.pause()
                        }
                    },
                    onDiscard = {
                        pendingInsertAfterBlockId = null
                        pendingInsertCursorOffset = null
                        voiceRecorderManager.discard()
                    },
                    onStopAndSave = {
                        val (curBid, curOff) = blockController.captureInsertionPoint()
                        val afterId = pendingInsertAfterBlockId ?: curBid
                        val cursorOff = pendingInsertCursorOffset ?: curOff
                        pendingInsertAfterBlockId = null
                        pendingInsertCursorOffset = null
                        voiceRecorderManager.stopAndSave().onSuccess { (file, durationMs) ->
                            onAddRecordedAudioFile(file, durationMs, afterId, cursorOff)
                        }.onFailure {
                            scope.launch { snackbarHostState.showSnackbar(strings.features.voiceRecordingError) }
                        }
                    },
                    onAddAudioFileInstead = {
                        voiceRecorderManager.discard()
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    }
                )
            }

            val openViewerId = viewerAttachmentId
            val visualAttachments = remember(note.attachments) {
                note.attachments.filter { it.mediaType != MediaKind.AUDIO }
            }
            val openViewerIdx = if (openViewerId != null) {
                visualAttachments.indexOfFirst { it.id == openViewerId }
            } else -1
            if (openViewerId != null && openViewerIdx >= 0 && visualAttachments.isNotEmpty()) {
                FullscreenImageViewerDialog(
                    attachments = visualAttachments,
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
                        val imgBlock = ImageBlock(
                            attachmentId = att.id,
                            filename = att.filename,
                            displayWidthPercent = att.displayWidthPercent
                        )
                        blockController.insertBlockAfterFocus(imgBlock, focusId = imgBlock.id)
                    },
                    onDelete = { att ->
                        onRemoveAttachment(att.id)
                    },
                    onDismiss = { viewerAttachmentId = null }
                )
            }
        }
    }
}

@Composable
private fun InsertSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SelectionQuickFormatBar(
    style: RichTextStyleState,
    accentColor: Color,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onUnderline: () -> Unit,
    onStrike: () -> Unit,
    onHighlight: () -> Unit,
    onLink: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("selection_quick_format_bar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            QuickFormatIcon(Icons.Default.FormatBold, "Gras", style.bold, accentColor, "quick_bold", onBold)
            QuickFormatIcon(Icons.Default.FormatItalic, "Italique", style.italic, accentColor, "quick_italic", onItalic)
            QuickFormatIcon(Icons.Default.FormatUnderlined, "Souligné", style.underline, accentColor, "quick_underline", onUnderline)
            QuickFormatIcon(Icons.Default.FormatStrikethrough, "Barré", style.strikethrough, accentColor, "quick_strike", onStrike)
            QuickFormatIcon(Icons.Default.Highlight, "Surligner", !style.highlightHex.isNullOrBlank(), accentColor, "quick_highlight", onHighlight)
            QuickFormatIcon(Icons.Default.Link, "Lien", !style.linkUrl.isNullOrBlank(), accentColor, "quick_link", onLink)
            QuickFormatIcon(Icons.Default.FormatClear, "Effacer le style", false, accentColor, "quick_clear", onClear)
        }
    }
}

@Composable
private fun QuickFormatIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) accentColor.copy(alpha = 0.22f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) accentColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
