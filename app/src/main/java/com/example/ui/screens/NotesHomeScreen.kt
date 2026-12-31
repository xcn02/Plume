package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Card
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.stickynotes.StickyNote
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewHeadline
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.HomeViewMode
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteSortOrder
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.model.PlumeDocument
import com.example.data.sync.NoteExportFormat
import com.example.data.sync.NoteExportFormatter
import com.example.data.sync.SyncState
import com.example.features.tasks.PlumeTaskItem
import com.example.features.tasks.TasksTabContent
import com.example.ui.components.ChecklistHelper
import com.example.ui.components.CompactNoteRow
import com.example.ui.components.ExternalFileRowCard
import com.example.ui.components.NoteCard
import com.example.ui.components.NoteExportDialog
import com.example.ui.components.NotePropertiesSheet
import com.example.ui.components.SortNotesSheet
import com.example.ui.components.TabEntry
import com.example.ui.components.TemplatesLibrarySheet
import com.example.ui.components.VerticalTabsWorkspace
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.viewmodel.NoteFilterType
import com.example.ui.viewmodel.NotesHomeUiState
import com.example.ui.viewmodel.NotesViewModel
import kotlinx.coroutines.launch

private enum class HomeTab {
    NOTES,
    TASKS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun NotesHomeScreen(
    uiState: NotesHomeUiState,
    onSearchChange: (String) -> Unit,
    onSelectFilterType: (NoteFilterType) -> Unit,
    onToggleColorFilter: (NoteColor) -> Unit,
    onToggleTagFilter: (String) -> Unit,
    onSelectViewMode: (HomeViewMode) -> Unit,
    onSelectSortOrder: (NoteSortOrder) -> Unit = {},
    onSetAlwaysPinFirst: (Boolean) -> Unit = {},
    onOpenNote: (String) -> Unit,
    onCreateNote: (NoteType) -> Unit,
    onCreateChecklist: () -> Unit = {},
    onCreateDrawing: () -> Unit = {},
    onCreateVoiceNote: () -> Unit = {},
    onCreateFromTemplate: (String) -> Unit = {},
    onSaveCustomTemplate: (NoteTemplate) -> Unit = {},
    onDeleteCustomTemplate: (String) -> Unit = {},
    onTogglePin: (String) -> Unit,
    onToggleArchive: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteNote: (Note) -> Unit = {},
    onSetIncludeArchivesInSearch: (Boolean) -> Unit = {},
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenArchives: () -> Unit = {},
    onOpenPrivateNotes: () -> Unit = {},
    onOpenExternalFile: (String) -> Unit = {},
    linkedStickyNotes: LinkedStickyNotes? = null,
    onOpenStickyNote: (Long) -> Unit = {},
    onLinkWorkspaceFolder: (Uri) -> Unit = {},
    onUnlinkWorkspaceFolder: () -> Unit = {},
    onCreateFileInWorkspace: (String) -> Unit = {},
    onUnpinExternalFile: (String) -> Unit = {},
    onRefreshExternalWorkspace: () -> Unit = {},
    onInlineNoteContentChange: (String, String) -> Unit = { _, _ -> },
    onInlineNoteDocumentChange: (String, PlumeDocument) -> Unit = { _, _ -> },
    onFlushInlineNoteContent: (String, String) -> Unit = { _, _ -> },
    onFlushInlineNoteDocument: (String, PlumeDocument) -> Unit = { _, _ -> },
    onRenameInlineNote: (String, String) -> Unit = { _, _ -> },
    onSetInlineNoteType: (String, NoteType) -> Unit = { _, _ -> },
    onSetInlineNoteColor: (String, NoteColor) -> Unit = { _, _ -> },
    onSetInlineNoteFontStyle: (String, EditorFontStyle?) -> Unit = { _, _ -> },
    onSetInlineNoteFontSize: (String, EditorFontSize?) -> Unit = { _, _ -> },
    onToggleInlineNoteReadOnly: (String) -> Unit = {},
    onAddInlineNoteTag: (String, String) -> Unit = { _, _ -> },
    onRemoveInlineNoteTag: (String, String) -> Unit = { _, _ -> },
    onShareExportNote: suspend (Note, NoteExportFormat) -> Intent? = { _, _ -> null },
    onExportNoteToUri: suspend (Note, Uri, NoteExportFormat) -> Result<Unit> = { _, _, _ -> Result.failure(IllegalStateException()) },
    onInlineExternalContentChange: (String, String) -> Unit = { _, _ -> },
    onFlushInlineExternalContent: (String, String) -> Unit = { _, _ -> },
    onUndoDelete: () -> Unit,
    onClearDeleted: () -> Unit,
    onAddTask: (String, String?, Long?) -> Unit = { _, _, _ -> },
    onToggleTask: (PlumeTaskItem) -> Unit = {},
    onRenameTask: (PlumeTaskItem, String) -> Unit = { _, _ -> },
    onUpdateTaskMeta: (PlumeTaskItem, com.example.features.tasks.TaskMetaPatch) -> Unit = { _, _ -> },
    onMoveTask: (PlumeTaskItem, String?) -> Unit = { _, _ -> },
    onDeleteTask: (PlumeTaskItem) -> Unit = {},
    onUndoDeleteTask: () -> Unit = {},
    onClearDeletedTask: () -> Unit = {},
    onClearNoteReminder: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var fabMenuExpanded by remember { mutableStateOf(false) }
    var viewModeMenuExpanded by remember { mutableStateOf(false) }
    var filesMenuExpanded by remember { mutableStateOf(false) }
    var topAddMenuExpanded by remember { mutableStateOf(false) }
    var topOverflowExpanded by remember { mutableStateOf(false) }
    var tabsSearchExpanded by remember { mutableStateOf(false) }
    var tabsPreviewMode by remember { mutableStateOf(false) }
    var tabsChecklistMode by remember { mutableStateOf(false) }
    var showTabPropertiesSheet by remember { mutableStateOf(false) }
    var showTabExportDialog by remember { mutableStateOf(false) }
    var showTabAddTagDialog by remember { mutableStateOf(false) }
    var tabNewTagInput by remember { mutableStateOf("") }
    var selectedTabKey by remember { mutableStateOf<String?>(null) }
    var activeTabEntry by remember { mutableStateOf<TabEntry?>(null) }
    var renameDialogNote by remember { mutableStateOf<Note?>(null) }
    var renameTitleDraft by remember { mutableStateOf("") }
    var showNewWorkspaceFileDialog by remember { mutableStateOf(false) }
    var newWorkspaceFilename by remember { mutableStateOf("") }
    var showSortSheet by remember { mutableStateOf(false) }
    var showTemplatesSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingTabExportNote by remember { mutableStateOf<Note?>(null) }
    var pendingTabExportFormat by remember { mutableStateOf(NoteExportFormat.MARKDOWN) }
    val handleTabExportUri: (Uri?) -> Unit = { uri ->
        val noteToSave = pendingTabExportNote
        val fmt = pendingTabExportFormat
        if (uri != null && noteToSave != null) {
            scope.launch {
                val res = onExportNoteToUri(noteToSave, uri, fmt)
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) strings.exportSavedToast else strings.exportErrorToast
                )
            }
        }
    }
    val tabExportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
        onResult = handleTabExportUri
    )
    val tabExportRtfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/rtf"),
        onResult = handleTabExportUri
    )
    val tabExportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html"),
        onResult = handleTabExportUri
    )
    val tabExportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
        onResult = handleTabExportUri
    )
    val tabExportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
        onResult = handleTabExportUri
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshExternalWorkspace()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openExternalFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            onOpenExternalFile(uri.toString())
        }
    }

    val linkFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            onLinkWorkspaceFolder(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(uiState.lastDeletedNote?.id) {
        val deleted = uiState.lastDeletedNote ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "${strings.deletedSnackbar}: ${deleted.title.ifBlank { strings.untitledNote }}",
            actionLabel = strings.undo,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            onUndoDelete()
        } else {
            onClearDeleted()
        }
    }

    LaunchedEffect(uiState.lastDeletedTask?.itemId) {
        val deleted = uiState.lastDeletedTask ?: return@LaunchedEffect
        val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
        val msg = if (isFr) "Tâche supprimée : ${deleted.text}" else "Task deleted: ${deleted.text}"
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = strings.undo,
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            onUndoDeleteTask()
        } else {
            onClearDeletedTask()
        }
    }

    val hasLinkedFolder = uiState.uiPreferences.workspaceFolderUri.isNotBlank()
    val isTabsMode = uiState.uiPreferences.viewMode == HomeViewMode.VERTICAL_TABS
    val showTasksBottomBar = uiState.uiPreferences.tasksEnabled
    var selectedHomeTab by rememberSaveable { mutableStateOf(HomeTab.NOTES) }
    LaunchedEffect(uiState.uiPreferences.tasksEnabled) {
        if (!uiState.uiPreferences.tasksEnabled && selectedHomeTab != HomeTab.NOTES) {
            selectedHomeTab = HomeTab.NOTES
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
    ) {
        if (selectedHomeTab == HomeTab.TASKS && showTasksBottomBar) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 960.dp)
                    .align(Alignment.TopCenter)
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = strings.features.homeTabTasks,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily)
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = onSyncNow,
                            enabled = uiState.syncState !is SyncState.Syncing,
                            modifier = Modifier.testTag("sync_now_top_button")
                        ) {
                            if (uiState.syncState is SyncState.Syncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = strings.syncNow
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = strings.settingsTitle
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                TasksTabContent(
                    tasks = uiState.tasks,
                    noteReminders = uiState.noteReminders,
                    targetNotes = uiState.taskTargetNotes,
                    onAddTask = onAddTask,
                    onToggleTask = onToggleTask,
                    onRenameTask = onRenameTask,
                    onUpdateTaskMeta = onUpdateTaskMeta,
                    onMoveTask = onMoveTask,
                    onDeleteTask = onDeleteTask,
                    onClearNoteReminder = onClearNoteReminder,
                    onOpenNote = onOpenNote,
                    onRequestNotificationPermission = {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                            !com.example.features.tasks.ReminderScheduler.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .align(Alignment.TopCenter)
        ) {
            if (isTabsMode) {
                // Minimal clean top action bar matching the reference screenshot: [Search, Folder, +, More]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .combinedClickable(
                                onClick = {},
                                onDoubleClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPrivateNotes()
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPrivateNotes()
                                }
                            )
                            .testTag("home_title_discrete_vault")
                    )

                    IconButton(
                        onClick = {
                            if (tabsSearchExpanded && uiState.searchQuery.isNotEmpty()) {
                                onSearchChange("")
                            }
                            tabsSearchExpanded = !tabsSearchExpanded
                        },
                        modifier = Modifier.testTag("tabs_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (tabsSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = strings.searchHint
                        )
                    }

                    IconButton(
                        onClick = { showSortSheet = true },
                        modifier = Modifier.testTag("home_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = strings.sortSheetTitle
                        )
                    }

                    // Folder / Workspace menu
                    Box {
                        IconButton(
                            onClick = { filesMenuExpanded = true },
                            modifier = Modifier.testTag("home_open_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = strings.openExternalFile,
                                tint = if (hasLinkedFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = filesMenuExpanded,
                            onDismissRequest = { filesMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.openExternalFile) },
                                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                onClick = {
                                    filesMenuExpanded = false
                                    openExternalFileLauncher.launch(
                                        arrayOf("text/markdown", "text/x-markdown", "text/plain", "*/*")
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (hasLinkedFolder) {
                                            "${strings.workspaceFolderSection} : ${uiState.uiPreferences.workspaceFolderName}"
                                        } else {
                                            strings.linkMarkdownFolderAction
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    filesMenuExpanded = false
                                    linkFolderLauncher.launch(null)
                                }
                            )
                            if (hasLinkedFolder) {
                                DropdownMenuItem(
                                    text = { Text(strings.newFileInFolderAction) },
                                    leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null) },
                                    onClick = {
                                        filesMenuExpanded = false
                                        showNewWorkspaceFileDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.unlinkFolderAction) },
                                    leadingIcon = { Icon(Icons.Default.FolderOff, contentDescription = null) },
                                    onClick = {
                                        filesMenuExpanded = false
                                        onUnlinkWorkspaceFolder()
                                    }
                                )
                            }
                        }
                    }

                    // + Create new note menu
                    Box {
                        IconButton(
                            onClick = {
                                val defType = uiState.uiPreferences.defaultNoteType
                                if (defType != null && !hasLinkedFolder) {
                                    onCreateNote(defType)
                                } else {
                                    topAddMenuExpanded = true
                                }
                            },
                            modifier = Modifier.testTag("tabs_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = strings.newSimpleNote
                            )
                        }
                        DropdownMenu(
                            expanded = topAddMenuExpanded,
                            onDismissRequest = { topAddMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.newSimpleNote) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                                onClick = {
                                    topAddMenuExpanded = false
                                    onCreateNote(NoteType.SIMPLE)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.newMarkdownNote) },
                                leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                                onClick = {
                                    topAddMenuExpanded = false
                                    onCreateNote(NoteType.MARKDOWN)
                                }
                            )
                            if (uiState.uiPreferences.tasksEnabled) {
                                DropdownMenuItem(
                                    text = { Text(strings.newChecklistNote) },
                                    leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                                    onClick = {
                                        topAddMenuExpanded = false
                                        onCreateChecklist()
                                    },
                                    modifier = Modifier.testTag("tabs_new_checklist")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(strings.fromTemplateAction) },
                                leadingIcon = { Icon(Icons.Default.LibraryBooks, contentDescription = null) },
                                onClick = {
                                    topAddMenuExpanded = false
                                    showTemplatesSheet = true
                                },
                                modifier = Modifier.testTag("tabs_new_from_template")
                            )
                            if (hasLinkedFolder) {
                                DropdownMenuItem(
                                    text = { Text(strings.newFileInFolderAction) },
                                    leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null) },
                                    onClick = {
                                        topAddMenuExpanded = false
                                        showNewWorkspaceFileDialog = true
                                    }
                                )
                            }
                        }
                    }

                    // Quick properties button when an active DB note is selected
                    val currentEntryForBar = activeTabEntry
                    if (currentEntryForBar is TabEntry.DbNote) {
                        IconButton(
                            onClick = { showTabPropertiesSheet = true },
                            modifier = Modifier.testTag("tabs_properties_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = strings.propertiesTitle
                            )
                        }
                    }

                    // More menu: View modes + active note actions + sync / vault / settings
                    Box {
                        IconButton(
                            onClick = { topOverflowExpanded = true },
                            modifier = Modifier.testTag("toggle_layout_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = strings.viewModeLabel
                            )
                        }
                        DropdownMenu(
                            expanded = topOverflowExpanded,
                            onDismissRequest = { topOverflowExpanded = false }
                        ) {
                            val currentMode = uiState.uiPreferences.viewMode
                            val modes = listOf(
                                Triple(HomeViewMode.GRID, strings.gridView, Icons.Default.GridView),
                                Triple(HomeViewMode.LIST, strings.listView, Icons.AutoMirrored.Filled.ViewList),
                                Triple(HomeViewMode.COMPACT, strings.compactView, Icons.Default.ViewHeadline),
                                Triple(HomeViewMode.VERTICAL_TABS, strings.verticalTabsView, Icons.Default.ViewSidebar)
                            )
                            modes.forEach { (mode, label, icon) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = { Icon(icon, contentDescription = null) },
                                    trailingIcon = if (currentMode == mode) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        topOverflowExpanded = false
                                        onSelectViewMode(mode)
                                    },
                                    modifier = Modifier.testTag("view_mode_${mode.name}")
                                )
                            }

                            val currentEntry = activeTabEntry
                            if (currentEntry != null) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text(if (tabsPreviewMode) strings.editMode else strings.previewMode) },
                                    leadingIcon = {
                                        Icon(
                                            if (tabsPreviewMode) Icons.Default.Edit else Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        topOverflowExpanded = false
                                        tabsPreviewMode = !tabsPreviewMode
                                    }
                                )
                                if (uiState.uiPreferences.tasksEnabled) {
                                    DropdownMenuItem(
                                        text = { Text(if (tabsChecklistMode) strings.textModeLabel else strings.checklistModeLabel) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Checklist,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            topOverflowExpanded = false
                                            val nextChecklist = !tabsChecklistMode
                                            if (nextChecklist) {
                                                tabsPreviewMode = false
                                                when (currentEntry) {
                                                    is TabEntry.DbNote -> {
                                                        val converted = ChecklistHelper.ensureChecklistContent(
                                                            currentEntry.note.content,
                                                            currentEntry.note.type
                                                        )
                                                        if (converted != currentEntry.note.content) {
                                                            onFlushInlineNoteContent(currentEntry.note.id, converted)
                                                        }
                                                    }
                                                    is TabEntry.ExtFile -> {
                                                        val converted = ChecklistHelper.ensureChecklistContent(
                                                            currentEntry.file.content,
                                                            currentEntry.file.noteType
                                                        )
                                                        if (converted != currentEntry.file.content) {
                                                            onFlushInlineExternalContent(currentEntry.file.uriString, converted)
                                                        }
                                                    }
                                                }
                                            }
                                            tabsChecklistMode = nextChecklist
                                        }
                                    )
                                }
                                if (currentEntry is TabEntry.DbNote) {
                                    DropdownMenuItem(
                                        text = { Text(strings.propertiesTitle) },
                                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                        onClick = {
                                            topOverflowExpanded = false
                                            showTabPropertiesSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.renameTabAction) },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                        onClick = {
                                            topOverflowExpanded = false
                                            renameDialogNote = currentEntry.note
                                            renameTitleDraft = currentEntry.note.title
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (currentEntry.note.isPinned) strings.unpinAction else strings.pinAction) },
                                        leadingIcon = {
                                            Icon(
                                                if (currentEntry.note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            topOverflowExpanded = false
                                            onTogglePin(currentEntry.note.id)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.exportShare) },
                                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                        onClick = {
                                            topOverflowExpanded = false
                                            showTabExportDialog = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(strings.openFullEditorAction) },
                                    leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                    onClick = {
                                        topOverflowExpanded = false
                                        when (currentEntry) {
                                            is TabEntry.DbNote -> onOpenNote(currentEntry.note.id)
                                            is TabEntry.ExtFile -> onOpenExternalFile(currentEntry.file.uriString)
                                        }
                                    }
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text(strings.syncNow) },
                                leadingIcon = { Icon(Icons.Default.CloudSync, contentDescription = null) },
                                onClick = {
                                    topOverflowExpanded = false
                                    onSyncNow()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
                                    Text(if (isFr) "Archives (${uiState.archivedNotes.size})" else "Archive (${uiState.archivedNotes.size})")
                                },
                                leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                onClick = {
                                    topOverflowExpanded = false
                                    onOpenArchives()
                                },
                                modifier = Modifier.testTag("home_archives_menu_item")
                            )
                            DropdownMenuItem(
                                text = { Text(strings.openPrivateNotesAction) },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                onClick = {
                                    topOverflowExpanded = false
                                    onOpenPrivateNotes()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.settingsTitle) },
                                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                                onClick = {
                                    topOverflowExpanded = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.testTag("home_settings_button")
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = tabsSearchExpanded || uiState.searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { next ->
                            if (NotesViewModel.matchesSecretTrigger(next, uiState.uiPreferences.vaultSecretTrigger)) {
                                onSearchChange("")
                                tabsSearchExpanded = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenPrivateNotes()
                            } else {
                                onSearchChange(next)
                            }
                        },
                        placeholder = { Text(strings.searchHint) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = strings.cancel)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("search_notes_input")
                    )
                }
            } else {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {},
                                onDoubleClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPrivateNotes()
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPrivateNotes()
                                }
                            )
                            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("home_title_discrete_vault")
                    ) {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val hasAnySync = uiState.syncSettings.webDav.enabled ||
                            uiState.syncSettings.saf.enabled ||
                            uiState.syncSettings.calDav.enabled ||
                            uiState.syncSettings.googleDrive.enabled
                        if (hasAnySync) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSyncNow,
                        enabled = uiState.syncState !is SyncState.Syncing,
                        modifier = Modifier.testTag("sync_now_top_button")
                    ) {
                        if (uiState.syncState is SyncState.Syncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = strings.syncNow
                            )
                        }
                    }

                    // Open local external file or link workspace folder
                    Box {
                        IconButton(
                            onClick = { filesMenuExpanded = true },
                            modifier = Modifier.testTag("home_open_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = strings.openExternalFile,
                                tint = if (hasLinkedFolder) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        DropdownMenu(
                            expanded = filesMenuExpanded,
                            onDismissRequest = { filesMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.openExternalFile) },
                                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                onClick = {
                                    filesMenuExpanded = false
                                    openExternalFileLauncher.launch(
                                        arrayOf("text/markdown", "text/x-markdown", "text/plain", "*/*")
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (hasLinkedFolder) {
                                            "${strings.workspaceFolderSection} : ${uiState.uiPreferences.workspaceFolderName}"
                                        } else {
                                            strings.linkMarkdownFolderAction
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    filesMenuExpanded = false
                                    linkFolderLauncher.launch(null)
                                }
                            )
                            if (hasLinkedFolder) {
                                DropdownMenuItem(
                                    text = { Text(strings.newFileInFolderAction) },
                                    leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null) },
                                    onClick = {
                                        filesMenuExpanded = false
                                        showNewWorkspaceFileDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.unlinkFolderAction) },
                                    leadingIcon = { Icon(Icons.Default.FolderOff, contentDescription = null) },
                                    onClick = {
                                        filesMenuExpanded = false
                                        onUnlinkWorkspaceFolder()
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showSortSheet = true },
                        modifier = Modifier.testTag("home_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = strings.sortSheetTitle
                        )
                    }

                    // View mode switcher (Grid, List, Compact, Vertical Tabs)
                    Box {
                        IconButton(
                            onClick = { viewModeMenuExpanded = true },
                            modifier = Modifier.testTag("toggle_layout_button")
                        ) {
                            Icon(
                                imageVector = when (uiState.uiPreferences.viewMode) {
                                    HomeViewMode.GRID -> Icons.Default.GridView
                                    HomeViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                                    HomeViewMode.COMPACT -> Icons.Default.ViewHeadline
                                    HomeViewMode.VERTICAL_TABS -> Icons.Default.ViewSidebar
                                },
                                contentDescription = strings.viewModeLabel
                            )
                        }
                        DropdownMenu(
                            expanded = viewModeMenuExpanded,
                            onDismissRequest = { viewModeMenuExpanded = false }
                        ) {
                            val currentMode = uiState.uiPreferences.viewMode
                            val modes = listOf(
                                Triple(HomeViewMode.GRID, strings.gridView, Icons.Default.GridView),
                                Triple(HomeViewMode.LIST, strings.listView, Icons.AutoMirrored.Filled.ViewList),
                                Triple(HomeViewMode.COMPACT, strings.compactView, Icons.Default.ViewHeadline),
                                Triple(HomeViewMode.VERTICAL_TABS, strings.verticalTabsView, Icons.Default.ViewSidebar)
                            )
                            modes.forEach { (mode, label, icon) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = { Icon(icon, contentDescription = null) },
                                    trailingIcon = if (currentMode == mode) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        viewModeMenuExpanded = false
                                        onSelectViewMode(mode)
                                    },
                                    modifier = Modifier.testTag("view_mode_${mode.name}")
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenArchives,
                        modifier = Modifier.testTag("home_archives_button")
                    ) {
                        val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = if (isFr) "Archives" else "Archive"
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = strings.settingsTitle
                        )
                    }
                },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )

    // Search bar
    OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = { next ->
            if (NotesViewModel.matchesSecretTrigger(next, uiState.uiPreferences.vaultSecretTrigger)) {
                onSearchChange("")
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpenPrivateNotes()
            } else {
                onSearchChange(next)
            }
        },
        placeholder = { Text(strings.searchHint) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (uiState.searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = strings.cancel)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("search_notes_input")
    )

    Spacer(modifier = Modifier.height(10.dp))

    // Filters row (Type + Color dots + Tags)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = uiState.typeFilter == NoteFilterType.ALL,
            onClick = { onSelectFilterType(NoteFilterType.ALL) },
            label = { Text(strings.allNotes) },
            modifier = Modifier.testTag("filter_all")
        )
        FilterChip(
            selected = uiState.typeFilter == NoteFilterType.SIMPLE,
            onClick = { onSelectFilterType(NoteFilterType.SIMPLE) },
            label = { Text(strings.simpleNote) },
            modifier = Modifier.testTag("filter_simple")
        )
        FilterChip(
            selected = uiState.typeFilter == NoteFilterType.MARKDOWN,
            onClick = { onSelectFilterType(NoteFilterType.MARKDOWN) },
            label = { Text(strings.markdownNote) },
            modifier = Modifier.testTag("filter_markdown")
        )

        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        NoteColor.entries.filter { it != NoteColor.PAPER }.forEach { color ->
            val selected = uiState.colorFilter == color
            val colorLabel = uiState.uiPreferences.colorLabel(color)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(color.containerColor(isDark))
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) color.accent else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .semantics { contentDescription = colorLabel }
                    .combinedClickable(
                        onClick = { onToggleColorFilter(color) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(colorLabel)
                            }
                        }
                    )
                    .testTag("filter_color_${color.name}")
            )
        }

        uiState.availableTags.forEach { tag ->
            val count = uiState.tagCounts[tag] ?: 0
            FilterChip(
                selected = uiState.tagFilter == tag,
                onClick = { onToggleTagFilter(tag) },
                label = { Text(if (count > 0) "#$tag ($count)" else "#$tag") }
            )
        }
        if (uiState.searchQuery.isNotBlank() && uiState.archivedNotes.isNotEmpty()) {
            val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
            FilterChip(
                selected = uiState.includeArchivesInSearch,
                onClick = { onSetIncludeArchivesInSearch(!uiState.includeArchivesInSearch) },
                label = { Text(if (isFr) "Inclure les archives" else "Include archive") },
                modifier = Modifier.testTag("filter_include_archives")
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
}

            val navBottomInset = if (showTasksBottomBar) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val hasStickySource = linkedStickyNotes?.uri != null
            val stickyQuery = com.example.ui.components.InNoteSearchHelper.normalize(uiState.searchQuery.trim())
            val stickyCards = linkedStickyNotes?.notes.orEmpty().filter {
                stickyQuery.isEmpty() ||
                    com.example.ui.components.InNoteSearchHelper.normalize(it.title).contains(stickyQuery) ||
                    com.example.ui.components.InNoteSearchHelper.normalize(it.text).contains(stickyQuery)
            }
            val allEmpty = uiState.pinnedNotes.isEmpty() &&
                uiState.otherNotes.isEmpty() &&
                uiState.externalOpenFiles.isEmpty() &&
                !hasLinkedFolder && !hasStickySource

            val hasActiveFilters = uiState.colorFilter != null ||
                uiState.tagFilter != null ||
                uiState.searchQuery.isNotBlank() ||
                uiState.typeFilter != NoteFilterType.ALL

            if (allEmpty && !uiState.isLoading) {
                if (hasActiveFilters) {
                    FilteredEmptyState(
                        onResetFilters = {
                            onSelectFilterType(NoteFilterType.ALL)
                            val colorF = uiState.colorFilter
                            if (colorF != null) onToggleColorFilter(colorF)
                            val tagF = uiState.tagFilter
                            if (tagF != null) onToggleTagFilter(tagF)
                            onSearchChange("")
                        }
                    )
                } else {
                    EmptyNotesState(
                        tasksEnabled = uiState.uiPreferences.tasksEnabled,
                        onCreateSimple = { onCreateNote(NoteType.SIMPLE) },
                        onCreateMarkdown = { onCreateNote(NoteType.MARKDOWN) },
                        onCreateChecklist = onCreateChecklist,
                        onCreateFromTemplate = { showTemplatesSheet = true }
                    )
                }
            } else {
                when (uiState.uiPreferences.viewMode) {
                    HomeViewMode.VERTICAL_TABS -> {
                        LaunchedEffect(activeTabEntry?.tabKey) {
                            val content = when (val entry = activeTabEntry) {
                                is TabEntry.DbNote -> entry.note.content
                                is TabEntry.ExtFile -> entry.file.content
                                null -> ""
                            }
                            val nonBlank = content.lines().filter { it.isNotBlank() }
                            tabsChecklistMode = nonBlank.isNotEmpty() &&
                                nonBlank.all { ChecklistHelper.isChecklistLine(it) }
                        }
                        Column(Modifier.fillMaxSize()) {
                            if (hasStickySource) {
                                SectionHeader("Simple Sticky Notes")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(stickyCards, key = { it.id }) { note ->
                                        StickySourceCard(note, strings, { onOpenStickyNote(note.id) }, Modifier.width(190.dp))
                                    }
                                }
                            }
                            Box(Modifier.weight(1f)) {
                                VerticalTabsWorkspace(
                                    pinnedNotes = uiState.pinnedNotes,
                                    otherNotes = uiState.otherNotes,
                                    externalOpenFiles = uiState.externalOpenFiles,
                                    uiPrefs = uiState.uiPreferences,
                                    selectedTabKey = selectedTabKey,
                                    isPreviewMode = tabsPreviewMode,
                                    isChecklistMode = tabsChecklistMode,
                                    onToggleChecklistMode = {
                                        val nextChecklist = !tabsChecklistMode
                                        if (nextChecklist) {
                                            when (val entry = activeTabEntry) {
                                                is TabEntry.DbNote -> {
                                                    val converted = ChecklistHelper.ensureChecklistContent(
                                                        entry.note.content,
                                                        entry.note.type
                                                    )
                                                    if (converted != entry.note.content) {
                                                        onFlushInlineNoteContent(entry.note.id, converted)
                                                    }
                                                }
                                                is TabEntry.ExtFile -> {
                                                    val converted = ChecklistHelper.ensureChecklistContent(
                                                        entry.file.content,
                                                        entry.file.noteType
                                                    )
                                                    if (converted != entry.file.content) {
                                                        onFlushInlineExternalContent(entry.file.uriString, converted)
                                                    }
                                                }
                                                null -> Unit
                                            }
                                        }
                                        tabsChecklistMode = nextChecklist
                                    },
                                    onSelectTabKey = { selectedTabKey = it },
                                    onActiveEntryChanged = { activeTabEntry = it },
                                    onInlineNoteDocumentChange = onInlineNoteDocumentChange,
                                    onFlushInlineNoteDocument = onFlushInlineNoteDocument,
                                    onInlineExternalContentChange = onInlineExternalContentChange,
                                    onFlushInlineExternalContent = onFlushInlineExternalContent,
                                    onLongPressDbTab = { note ->
                                        renameDialogNote = note
                                        renameTitleDraft = note.title
                                    },
                                    onOpenDbNote = onOpenNote,
                                    onOpenExternalFile = onOpenExternalFile,
                                    onSmartPasteMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    bottomContentPadding = navBottomInset
                                )
                            }
                        }
                    }

                    HomeViewMode.GRID -> {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Adaptive(minSize = 165.dp),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = 110.dp + navBottomInset
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (uiState.externalOpenFiles.isNotEmpty() || hasLinkedFolder) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    WorkspaceHeaderRow(
                                        hasLinkedFolder = hasLinkedFolder,
                                        folderName = uiState.uiPreferences.workspaceFolderName,
                                        onNewFile = { showNewWorkspaceFileDialog = true }
                                    )
                                }
                                if (uiState.externalOpenFiles.isEmpty()) {
                                    item(span = StaggeredGridItemSpan.FullLine) {
                                        Text(
                                            text = strings.workspaceEmptyFolder,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    items(uiState.externalOpenFiles, key = { "ext_${it.uriString}" }) { extFile ->
                                        ExternalFileRowCard(
                                            file = extFile,
                                            isCompact = false,
                                            onOpen = { onOpenExternalFile(extFile.uriString) },
                                            onUnpin = if (!extFile.isFromFolder) {
                                                { onUnpinExternalFile(extFile.uriString) }
                                            } else null
                                        )
                                    }
                                }
                            }
                            if (hasStickySource) {
                                item(span = StaggeredGridItemSpan.FullLine) { SectionHeader("Simple Sticky Notes") }
                                items(stickyCards, key = { "sticky_${it.id}" }) { note ->
                                    StickySourceCard(note, strings, { onOpenStickyNote(note.id) })
                                }
                            }
                            if (uiState.pinnedNotes.isNotEmpty()) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    SectionHeader(strings.pinnedSection)
                                }
                                val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
                                items(uiState.pinnedNotes, key = { "pin_${it.id}" }) { note ->
                                    NoteCard(
                                        note = note,
                                        onClick = { onOpenNote(note.id) },
                                        onTogglePin = { onTogglePin(note.id) },
                                        onToggleArchive = { onToggleArchive(note.id, !note.isArchived) },
                                        onDelete = { onDeleteNote(note) },
                                        isFrench = isFr
                                    )
                                }
                            }
                            if (uiState.otherNotes.isNotEmpty()) {
                                if (uiState.pinnedNotes.isNotEmpty() || uiState.externalOpenFiles.isNotEmpty() || hasStickySource) {
                                    item(span = StaggeredGridItemSpan.FullLine) {
                                        SectionHeader(strings.otherSection)
                                    }
                                }
                                val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
                                items(uiState.otherNotes, key = { it.id }) { note ->
                                    NoteCard(
                                        note = note,
                                        onClick = { onOpenNote(note.id) },
                                        onTogglePin = { onTogglePin(note.id) },
                                        onToggleArchive = { onToggleArchive(note.id, !note.isArchived) },
                                        onDelete = { onDeleteNote(note) },
                                        isFrench = isFr
                                    )
                                }
                            }
                        }
                    }

                    HomeViewMode.LIST, HomeViewMode.COMPACT -> {
                        val isCompact = uiState.uiPreferences.viewMode == HomeViewMode.COMPACT
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = 110.dp + navBottomInset
                            ),
                            verticalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (uiState.externalOpenFiles.isNotEmpty() || hasLinkedFolder) {
                                item {
                                    WorkspaceHeaderRow(
                                        hasLinkedFolder = hasLinkedFolder,
                                        folderName = uiState.uiPreferences.workspaceFolderName,
                                        onNewFile = { showNewWorkspaceFileDialog = true }
                                    )
                                }
                                if (uiState.externalOpenFiles.isEmpty()) {
                                    item {
                                        Text(
                                            text = strings.workspaceEmptyFolder,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    items(uiState.externalOpenFiles, key = { "ext_${it.uriString}" }) { extFile ->
                                        ExternalFileRowCard(
                                            file = extFile,
                                            isCompact = isCompact,
                                            onOpen = { onOpenExternalFile(extFile.uriString) },
                                            onUnpin = if (!extFile.isFromFolder) {
                                                { onUnpinExternalFile(extFile.uriString) }
                                            } else null
                                        )
                                    }
                                }
                            }
                            if (hasStickySource) {
                                item { SectionHeader("Simple Sticky Notes") }
                                items(stickyCards, key = { "sticky_${it.id}" }) { note ->
                                    StickySourceCard(note, strings, { onOpenStickyNote(note.id) })
                                }
                            }
                            if (uiState.pinnedNotes.isNotEmpty()) {
                                item { SectionHeader(strings.pinnedSection) }
                                val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
                                items(uiState.pinnedNotes, key = { "pin_${it.id}" }) { note ->
                                    if (isCompact) {
                                        CompactNoteRow(
                                            note = note,
                                            onClick = { onOpenNote(note.id) },
                                            onTogglePin = { onTogglePin(note.id) }
                                        )
                                    } else {
                                        NoteCard(
                                            note = note,
                                            onClick = { onOpenNote(note.id) },
                                            onTogglePin = { onTogglePin(note.id) },
                                            onToggleArchive = { onToggleArchive(note.id, !note.isArchived) },
                                            onDelete = { onDeleteNote(note) },
                                            isFrench = isFr
                                        )
                                    }
                                }
                            }
                            if (uiState.otherNotes.isNotEmpty()) {
                                if (uiState.pinnedNotes.isNotEmpty() || uiState.externalOpenFiles.isNotEmpty() || hasStickySource) {
                                    item { SectionHeader(strings.otherSection) }
                                }
                                val isFr = uiState.uiPreferences.language == com.example.data.model.AppLanguage.FR
                                items(uiState.otherNotes, key = { it.id }) { note ->
                                    if (isCompact) {
                                        CompactNoteRow(
                                            note = note,
                                            onClick = { onOpenNote(note.id) },
                                            onTogglePin = { onTogglePin(note.id) }
                                        )
                                    } else {
                                        NoteCard(
                                            note = note,
                                            onClick = { onOpenNote(note.id) },
                                            onTogglePin = { onTogglePin(note.id) },
                                            onToggleArchive = { onToggleArchive(note.id, !note.isArchived) },
                                            onDelete = { onDeleteNote(note) },
                                            isFrench = isFr
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Snackbar + Dual-mode FAB menu at bottom end (FAB hidden in full-screen tabs mode where + is in top bar)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .imePadding()
                .then(if (showTasksBottomBar) Modifier else Modifier.navigationBarsPadding())
                .padding(end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SnackbarHost(hostState = snackbarHostState)

            if (!isTabsMode) {
                AnimatedVisibility(
                    visible = fabMenuExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabMenuExpanded = false
                                onCreateNote(NoteType.SIMPLE)
                            },
                            icon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                            text = { Text(strings.newSimpleNote) },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("fab_new_simple")
                        )
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabMenuExpanded = false
                                onCreateNote(NoteType.MARKDOWN)
                            },
                            icon = { Icon(Icons.Default.Code, contentDescription = null) },
                            text = { Text(strings.newMarkdownNote) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("fab_new_markdown")
                        )
                        if (uiState.uiPreferences.tasksEnabled) {
                            ExtendedFloatingActionButton(
                                onClick = {
                                    fabMenuExpanded = false
                                    onCreateChecklist()
                                },
                                icon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                                text = { Text(strings.newChecklistNote) },
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.testTag("fab_new_checklist")
                            )
                        }
                        ExtendedFloatingActionButton(
                            onClick = {
                                fabMenuExpanded = false
                                showTemplatesSheet = true
                            },
                            icon = { Icon(Icons.Default.LibraryBooks, contentDescription = null) },
                            text = { Text(strings.fromTemplateAction) },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("fab_new_from_template")
                        )
                    }
                }

                FloatingActionButton(
                    onClick = {
                        val defType = uiState.uiPreferences.defaultNoteType
                        if (defType != null) {
                            onCreateNote(defType)
                        } else {
                            fabMenuExpanded = !fabMenuExpanded
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_create_note")
                ) {
                    Icon(
                        imageVector = if (fabMenuExpanded) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = strings.newSimpleNote
                    )
                }
            }
        }
        }
    }

    if (showTasksBottomBar) {
        val activeTaskCount = remember(uiState.tasks) { uiState.tasks.count { !it.checked } }
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            NavigationBarItem(
                selected = selectedHomeTab == HomeTab.NOTES,
                onClick = { selectedHomeTab = HomeTab.NOTES },
                icon = {
                    Icon(
                        imageVector = if (selectedHomeTab == HomeTab.NOTES) Icons.Filled.Description else Icons.Outlined.Description,
                        contentDescription = strings.features.homeTabNotes
                    )
                },
                label = { Text(strings.features.homeTabNotes) },
                modifier = Modifier.testTag("home_tab_notes")
            )
            NavigationBarItem(
                selected = selectedHomeTab == HomeTab.TASKS,
                onClick = { selectedHomeTab = HomeTab.TASKS },
                icon = {
                    BadgedBox(
                        badge = {
                            if (activeTaskCount > 0) {
                                Badge {
                                    Text(if (activeTaskCount > 99) "99+" else activeTaskCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (selectedHomeTab == HomeTab.TASKS) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                            contentDescription = strings.features.homeTabTasks
                        )
                    }
                },
                label = { Text(strings.features.homeTabTasks) },
                modifier = Modifier.testTag("home_tab_tasks")
            )
        }
    }
    }

    val noteToRename = renameDialogNote
    if (noteToRename != null) {
        AlertDialog(
            onDismissRequest = { renameDialogNote = null },
            title = { Text(strings.renameTabAction) },
            text = {
                OutlinedTextField(
                    value = renameTitleDraft,
                    onValueChange = { renameTitleDraft = it },
                    placeholder = { Text(strings.tabTitleLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = renameTitleDraft.trim()
                        renameDialogNote = null
                        onRenameInlineNote(noteToRename.id, cleaned)
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { renameDialogNote = null }) { Text(strings.cancel) }
            }
        )
    }

    if (showNewWorkspaceFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewWorkspaceFileDialog = false },
            title = { Text(strings.newFileInFolderAction) },
            text = {
                OutlinedTextField(
                    value = newWorkspaceFilename,
                    onValueChange = { newWorkspaceFilename = it },
                    placeholder = { Text("notes.md") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val title = newWorkspaceFilename.trim()
                        newWorkspaceFilename = ""
                        showNewWorkspaceFileDialog = false
                        onCreateFileInWorkspace(title)
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showNewWorkspaceFileDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    val activeDbTabNote = (activeTabEntry as? TabEntry.DbNote)?.note
    if (showTabPropertiesSheet && activeDbTabNote != null) {
        NotePropertiesSheet(
            note = activeDbTabNote,
            language = uiState.uiPreferences.language,
            customColorLabels = uiState.uiPreferences.customColorLabels,
            onSetType = { type -> onSetInlineNoteType(activeDbTabNote.id, type) },
            onSelectColor = { color -> onSetInlineNoteColor(activeDbTabNote.id, color) },
            onSetFontStyle = { style -> onSetInlineNoteFontStyle(activeDbTabNote.id, style) },
            onSetFontSize = { size -> onSetInlineNoteFontSize(activeDbTabNote.id, size) },
            onToggleReadOnly = { onToggleInlineNoteReadOnly(activeDbTabNote.id) },
            onTogglePin = { onTogglePin(activeDbTabNote.id) },
            onToggleVault = {
                showTabPropertiesSheet = false
                onOpenPrivateNotes()
            },
            onOpenAddTag = { showTabAddTagDialog = true },
            onRemoveTag = { tag -> onRemoveInlineNoteTag(activeDbTabNote.id, tag) },
            onDismiss = { showTabPropertiesSheet = false }
        )
    }

    if (showTabAddTagDialog && activeDbTabNote != null) {
        AlertDialog(
            onDismissRequest = { showTabAddTagDialog = false },
            title = { Text(strings.tagsLabel) },
            text = {
                OutlinedTextField(
                    value = tabNewTagInput,
                    onValueChange = { tabNewTagInput = it },
                    placeholder = { Text(strings.addTagHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddInlineNoteTag(activeDbTabNote.id, tabNewTagInput)
                        tabNewTagInput = ""
                        showTabAddTagDialog = false
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showTabAddTagDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showTabExportDialog && activeDbTabNote != null) {
        NoteExportDialog(
            noteTitle = activeDbTabNote.title.ifBlank { strings.untitledNote },
            onSaveToFile = { format ->
                pendingTabExportNote = activeDbTabNote
                pendingTabExportFormat = format
                val suggestedName = NoteExportFormatter.buildExportFilename(activeDbTabNote, format)
                when (format) {
                    NoteExportFormat.MARKDOWN -> tabExportMdLauncher.launch(suggestedName)
                    NoteExportFormat.RTF -> tabExportRtfLauncher.launch(suggestedName)
                    NoteExportFormat.HTML -> tabExportHtmlLauncher.launch(suggestedName)
                    NoteExportFormat.PDF -> tabExportPdfLauncher.launch(suggestedName)
                    NoteExportFormat.TEXT -> tabExportTxtLauncher.launch(suggestedName)
                }
            },
            onShare = { format ->
                scope.launch {
                    val intent = onShareExportNote(activeDbTabNote, format)
                    if (intent != null) {
                        context.startActivity(Intent.createChooser(intent, strings.exportShare))
                    }
                }
            },
            onDismiss = { showTabExportDialog = false }
        )
    }

    if (showSortSheet) {
        SortNotesSheet(
            selectedOrder = uiState.uiPreferences.sortOrder,
            alwaysPinFirst = uiState.uiPreferences.alwaysPinFirst,
            onSelectOrder = onSelectSortOrder,
            onSetAlwaysPinFirst = onSetAlwaysPinFirst,
            onDismiss = { showSortSheet = false }
        )
    }

    if (showTemplatesSheet) {
        TemplatesLibrarySheet(
            uiPrefs = uiState.uiPreferences,
            onSelectTemplate = { tpl ->
                showTemplatesSheet = false
                onCreateFromTemplate(tpl.id)
            },
            onSaveCustomTemplate = { tpl ->
                onSaveCustomTemplate(tpl)
                scope.launch { snackbarHostState.showSnackbar(strings.templateSavedToast) }
            },
            onDeleteCustomTemplate = { id ->
                onDeleteCustomTemplate(id)
                scope.launch { snackbarHostState.showSnackbar(strings.templateDeletedToast) }
            },
            onDismiss = { showTemplatesSheet = false }
        )
    }
}

@Composable
private fun WorkspaceHeaderRow(
    hasLinkedFolder: Boolean,
    folderName: String,
    onNewFile: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val header = if (hasLinkedFolder && folderName.isNotBlank()) {
            "${strings.openFilesSection} • $folderName"
        } else {
            strings.openFilesSection
        }
        Text(
            text = header.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        if (hasLinkedFolder) {
            TextButton(
                onClick = onNewFile,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(strings.newFileInFolderAction, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun StickySourceCard(
    note: StickyNote,
    strings: com.example.ui.theme.PlumeStrings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(note.title.ifBlank { strings.untitledNote }, style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.text.isNotBlank()) {
                Text(note.text, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun EmptyNotesState(
    tasksEnabled: Boolean,
    onCreateSimple: () -> Unit,
    onCreateMarkdown: () -> Unit,
    onCreateChecklist: () -> Unit,
    onCreateFromTemplate: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = strings.emptyNotesTitle,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.emptyNotesSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFloatingActionButton(
                    onClick = onCreateSimple,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.testTag("empty_create_simple")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.simpleNote, style = MaterialTheme.typography.labelLarge)
                    }
                }
                SmallFloatingActionButton(
                    onClick = onCreateMarkdown,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("empty_create_markdown")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.markdownNote, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (tasksEnabled) {
                    SmallFloatingActionButton(
                        onClick = onCreateChecklist,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.testTag("empty_create_checklist")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Checklist, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.newChecklistNote, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                SmallFloatingActionButton(
                    onClick = onCreateFromTemplate,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("empty_create_from_template")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.LibraryBooks, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.fromTemplateAction, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilteredEmptyState(onResetFilters: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Aucune note ne correspond",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Aucune note ne correspond aux filtres ou à la recherche active.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onResetFilters,
            modifier = Modifier.testTag("reset_filters_button")
        ) {
            Text("Réinitialiser les filtres")
        }
    }
}

