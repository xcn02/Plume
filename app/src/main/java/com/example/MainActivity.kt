package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.AppUiPreferences
import com.example.data.model.NoteType
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesHomeScreen
import com.example.ui.screens.SyncSettingsScreen
import com.example.ui.screens.StickyNoteScreen
import com.example.ui.screens.StickyNotesPanel
import com.example.ui.screens.rememberLinkedStickyNotes
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.PlumeTheme
import com.example.ui.theme.ProvidePlumeStrings
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.NotesViewModel
import com.example.ui.viewmodel.SyncSettingsViewModel
import com.example.ui.viewmodel.VaultViewModel
import com.example.widget.PlumeWidgetKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object NotesRoute

@Serializable
object VaultRoute

@Serializable
data class StickyNoteRoute(val id: Long)

@Serializable
object SyncRoute

@Serializable
object ArchivesRoute

@Serializable
data class EditorRoute(
    val noteId: String? = null,
    val initialType: String = NoteType.SIMPLE.name,
    val initialVaulted: Boolean = false,
    val externalUri: String? = null,
    val initialChecklist: Boolean = false,
    val templateId: String? = null,
    val requestNonce: Long = 0L,
    val sectionSlug: String? = null,
    val startInDrawing: Boolean = false,
    val startInVoice: Boolean = false
)

class MainActivity : FragmentActivity() {

    private var pendingWidgetIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingWidgetIntent = intent

        val app = application as PlumeApplication

        setContent {
            val uiPrefs by app.preferencesRepository.uiPreferences.collectAsStateWithLifecycle(
                initialValue = AppUiPreferences()
            )

            val lifecycleOwner = LocalLifecycleOwner.current
            LaunchedEffect(lifecycleOwner) {
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    val syncSettings = app.preferencesRepository.syncSettings.first()
                    if (syncSettings.syncOnLaunch) app.syncOrchestrator.syncAll()
                }
            }

            // Respect configured VaultAutoLock delay when app goes into background
            DisposableEffect(lifecycleOwner, uiPrefs.vaultAutoLock) {
                var delayedLockJob: kotlinx.coroutines.Job? = null
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            when (uiPrefs.vaultAutoLock) {
                                com.example.data.model.VaultAutoLock.IMMEDIATE -> app.notesRepository.lockVault()
                                com.example.data.model.VaultAutoLock.AFTER_1_MIN -> {
                                    delayedLockJob?.cancel()
                                    delayedLockJob = kotlinx.coroutines.CoroutineScope(
                                        kotlinx.coroutines.Dispatchers.Main
                                    ).launch {
                                        kotlinx.coroutines.delay(60_000L)
                                        app.notesRepository.lockVault()
                                    }
                                }
                                com.example.data.model.VaultAutoLock.MANUAL -> Unit
                            }
                        }
                        Lifecycle.Event.ON_START -> {
                            delayedLockJob?.cancel()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    delayedLockJob?.cancel()
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            PlumeTheme(
                themeMode = uiPrefs.themeMode,
                useDynamicColor = uiPrefs.useDynamicColor
            ) {
                ProvidePlumeStrings(language = uiPrefs.language) {
                    PlumeRootNavigation(
                        app = app,
                        uiPrefs = uiPrefs,
                        widgetIntent = pendingWidgetIntent,
                        onConsumedWidgetIntent = { pendingWidgetIntent = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingWidgetIntent = intent
    }
}

@Composable
private fun PlumeRootNavigation(
    app: PlumeApplication,
    uiPrefs: AppUiPreferences,
    widgetIntent: Intent?,
    onConsumedWidgetIntent: () -> Unit
) {
    val navController = rememberNavController()
    val linkedStickyNotes = rememberLinkedStickyNotes()

    LaunchedEffect(widgetIntent) {
        val intent = widgetIntent ?: return@LaunchedEffect
        val action = intent.getStringExtra(PlumeWidgetKeys.EXTRA_ACTION.name)
        val noteId = intent.getStringExtra(PlumeWidgetKeys.EXTRA_NOTE_ID.name)
        var handled = false
        val nonce = System.currentTimeMillis()
        when (action) {
            PlumeWidgetKeys.ACTION_OPEN_NOTE -> if (!noteId.isNullOrBlank()) {
                navController.popBackStack(NotesRoute, inclusive = false)
                navController.navigate(EditorRoute(noteId = noteId, requestNonce = nonce))
                handled = true
            }
            PlumeWidgetKeys.ACTION_OPEN_EXTERNAL -> {
                val extUri = intent.getStringExtra(PlumeWidgetKeys.EXTRA_EXTERNAL_URI.name)
                if (!extUri.isNullOrBlank()) {
                    navController.popBackStack(NotesRoute, inclusive = false)
                    navController.navigate(EditorRoute(externalUri = extUri, requestNonce = nonce))
                    handled = true
                }
            }
            PlumeWidgetKeys.ACTION_NEW_SIMPLE -> {
                navController.popBackStack(NotesRoute, inclusive = false)
                navController.navigate(
                    EditorRoute(noteId = null, initialType = NoteType.SIMPLE.name, requestNonce = nonce)
                )
                handled = true
            }
            PlumeWidgetKeys.ACTION_NEW_MARKDOWN -> {
                navController.popBackStack(NotesRoute, inclusive = false)
                navController.navigate(
                    EditorRoute(noteId = null, initialType = NoteType.MARKDOWN.name, requestNonce = nonce)
                )
                handled = true
            }
            PlumeWidgetKeys.ACTION_NEW_CHECKLIST -> {
                navController.popBackStack(NotesRoute, inclusive = false)
                navController.navigate(
                    EditorRoute(
                        noteId = null,
                        initialType = NoteType.MARKDOWN.name,
                        initialChecklist = true,
                        requestNonce = nonce
                    )
                )
                handled = true
            }
        }
        if (!handled && (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_EDIT)) {
            val fileUri = intent.data
            if (fileUri != null) {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(
                        fileUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }.onFailure {
                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            fileUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
                navController.navigate(EditorRoute(externalUri = fileUri.toString()))
                handled = true
            }
        }
        if (handled) {
            onConsumedWidgetIntent()
        }
    }

    val notesVm: NotesViewModel = viewModel(
        factory = NotesViewModel.factory(
            context = app,
            notesRepository = app.notesRepository,
            prefsRepository = app.preferencesRepository,
            syncOrchestrator = app.syncOrchestrator,
            backupManager = app.backupManager
        )
    )
    val vaultVm: VaultViewModel = viewModel(
        factory = VaultViewModel.factory(
            notesRepository = app.notesRepository,
            prefsRepository = app.preferencesRepository
        )
    )
    val syncVm: SyncSettingsViewModel = viewModel(
        factory = SyncSettingsViewModel.factory(
            context = app,
            notesRepository = app.notesRepository,
            prefsRepository = app.preferencesRepository,
            syncOrchestrator = app.syncOrchestrator,
            backupManager = app.backupManager
        )
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = NotesRoute
            ) {
                        composable<NotesRoute> {
                            val homeState by notesVm.uiState.collectAsStateWithLifecycle()
                            val homeStrings = com.example.ui.theme.LocalPlumeStrings.current
                            NotesHomeScreen(
                                uiState = homeState,
                                linkedStickyNotes = linkedStickyNotes,
                                onOpenStickyNote = { id -> navController.navigate(StickyNoteRoute(id)) },
                                onSearchChange = notesVm::setSearchQuery,
                                onSelectFilterType = notesVm::setTypeFilter,
                                onToggleColorFilter = notesVm::toggleColorFilter,
                                onToggleTagFilter = notesVm::toggleTagFilter,
                                onSelectViewMode = notesVm::setViewMode,
                                onSelectSortOrder = notesVm::setSortOrder,
                                onSetAlwaysPinFirst = notesVm::setAlwaysPinFirst,
                                onOpenNote = { noteId ->
                                    navController.navigate(EditorRoute(noteId = noteId))
                                },
                                onCreateNote = { type ->
                                    navController.navigate(
                                        EditorRoute(noteId = null, initialType = type.name, initialVaulted = false)
                                    )
                                },
                                onCreateChecklist = {
                                    navController.navigate(
                                        EditorRoute(
                                            noteId = null,
                                            initialType = NoteType.SIMPLE.name,
                                            initialVaulted = false,
                                            initialChecklist = true
                                        )
                                    )
                                },
                                onCreateDrawing = {
                                    navController.navigate(
                                        EditorRoute(
                                            noteId = null,
                                            initialType = NoteType.SIMPLE.name,
                                            initialVaulted = false,
                                            startInDrawing = true,
                                            requestNonce = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onCreateVoiceNote = {
                                    navController.navigate(
                                        EditorRoute(
                                            noteId = null,
                                            initialType = NoteType.SIMPLE.name,
                                            initialVaulted = false,
                                            startInVoice = true,
                                            requestNonce = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onCreateFromTemplate = { templateId ->
                                    navController.navigate(
                                        EditorRoute(
                                            noteId = null,
                                            templateId = templateId,
                                            requestNonce = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onSaveCustomTemplate = notesVm::saveCustomTemplate,
                                onDeleteCustomTemplate = notesVm::deleteCustomTemplate,
                                onTogglePin = notesVm::togglePin,
                                onToggleArchive = notesVm::setNoteArchived,
                                onDeleteNote = notesVm::deleteNote,
                                onSetIncludeArchivesInSearch = notesVm::setIncludeArchivesInSearch,
                                onSyncNow = { notesVm.triggerSync() },
                                onOpenSettings = {
                                    navController.navigate(SyncRoute) { launchSingleTop = true }
                                },
                                onOpenArchives = {
                                    navController.navigate(ArchivesRoute) { launchSingleTop = true }
                                },
                                onOpenPrivateNotes = {
                                    navController.navigate(VaultRoute) { launchSingleTop = true }
                                },
                                onOpenExternalFile = { uriStr ->
                                    navController.navigate(EditorRoute(externalUri = uriStr))
                                },
                                onLinkWorkspaceFolder = notesVm::linkWorkspaceFolder,
                                onUnlinkWorkspaceFolder = notesVm::unlinkWorkspaceFolder,
                                onCreateFileInWorkspace = { title ->
                                    notesVm.createFileInWorkspace(title) { createdUri ->
                                        navController.navigate(EditorRoute(externalUri = createdUri))
                                    }
                                },
                                onUnpinExternalFile = notesVm::unpinExternalFile,
                                onRefreshExternalWorkspace = notesVm::refreshExternalWorkspace,
                                onInlineNoteContentChange = notesVm::updateInlineNoteContent,
                                onInlineNoteDocumentChange = notesVm::updateInlineNoteDocument,
                                onFlushInlineNoteContent = notesVm::flushInlineNoteContent,
                                onFlushInlineNoteDocument = notesVm::flushInlineNoteDocument,
                                onRenameInlineNote = notesVm::renameInlineNote,
                                onSetInlineNoteType = notesVm::setInlineNoteType,
                                onSetInlineNoteColor = notesVm::setInlineNoteColor,
                                onSetInlineNoteFontStyle = notesVm::setInlineNoteFontStyle,
                                onSetInlineNoteFontSize = notesVm::setInlineNoteFontSize,
                                onToggleInlineNoteReadOnly = notesVm::toggleInlineNoteReadOnly,
                                onAddInlineNoteTag = notesVm::addInlineNoteTag,
                                onRemoveInlineNoteTag = notesVm::removeInlineNoteTag,
                                onShareExportNote = notesVm::prepareShareExportIntent,
                                onExportNoteToUri = notesVm::exportNoteToUri,
                                onInlineExternalContentChange = notesVm::updateInlineExternalContent,
                                onFlushInlineExternalContent = notesVm::flushInlineExternalContent,
                                onUndoDelete = notesVm::undoDelete,
                                onClearDeleted = notesVm::clearLastDeleted,
                                onAddTask = { text, targetNoteId, dueAt ->
                                    notesVm.addTask(text, targetNoteId, homeStrings.features.tasksDefaultNoteTitle, dueAt)
                                },
                                onToggleTask = notesVm::toggleTask,
                                onRenameTask = notesVm::renameTask,
                                onUpdateTaskMeta = notesVm::updateTaskMeta,
                                onMoveTask = { task, targetNoteId ->
                                    notesVm.moveTask(task, targetNoteId, homeStrings.features.tasksDefaultNoteTitle)
                                },
                                onDeleteTask = notesVm::deleteTask,
                                onUndoDeleteTask = notesVm::undoDeleteTask,
                                onClearDeletedTask = notesVm::clearLastDeletedTask,
                                onClearNoteReminder = notesVm::clearNoteReminder
                            )
                        }

                        composable<VaultRoute> {
                            val vaultState by vaultVm.uiState.collectAsStateWithLifecycle()
                            val activeVaultKey by app.notesRepository.activeVaultKeyFlow.collectAsStateWithLifecycle()
                            VaultScreen(
                                uiState = vaultState,
                                onSetupPassword = vaultVm::setupPassword,
                                onUnlock = vaultVm::unlock,
                                onUnlockBiometric = vaultVm::unlockWithBiometric,
                                onLockVault = vaultVm::lock,
                                onOpenNote = { noteId ->
                                    navController.navigate(EditorRoute(noteId = noteId, initialVaulted = true))
                                },
                                onCreateVaultNote = { type ->
                                    navController.navigate(
                                        EditorRoute(noteId = null, initialType = type.name, initialVaulted = true)
                                    )
                                },
                                onClearError = vaultVm::clearError,
                                onBack = { navController.popBackStack() },
                                vaultKey = activeVaultKey
                            )
                        }

                        composable<ArchivesRoute> {
                            val homeState by notesVm.uiState.collectAsStateWithLifecycle()
                            val isFr = uiPrefs.language == com.example.data.model.AppLanguage.FR
                            ArchivesScreen(
                                archivedNotes = homeState.archivedNotes,
                                isFrench = isFr,
                                onOpenNote = { noteId ->
                                    navController.navigate(EditorRoute(noteId = noteId))
                                },
                                onUnarchive = { noteId ->
                                    notesVm.setNoteArchived(noteId, false)
                                },
                                onDelete = notesVm::deleteNote,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<SyncRoute> {
                            val syncState by syncVm.uiState.collectAsStateWithLifecycle()
                            val homeState by notesVm.uiState.collectAsStateWithLifecycle()
                            val conflictPreview by syncVm.safConflictPreview.collectAsStateWithLifecycle()
                            val conflictBusy by syncVm.safConflictBusy.collectAsStateWithLifecycle()
                            val strings = com.example.ui.theme.LocalPlumeStrings.current
                            SyncSettingsScreen(
                                uiState = syncState,
                                stickyNotesSettings = { StickyNotesPanel(linkedStickyNotes, uiPrefs.language) },
                                safConflictPreview = conflictPreview,
                                safConflictBusy = conflictBusy,
                                archivedCount = homeState.archivedNotes.size,
                                onOpenArchives = {
                                    navController.navigate(ArchivesRoute) { launchSingleTop = true }
                                },
                                onOpenSafConflict = syncVm::openSafConflict,
                                onCloseSafConflict = syncVm::closeSafConflict,
                                onResolveSafConflict = syncVm::resolveSafConflict,
                                onSaveWebDav = syncVm::saveWebDav,
                                onTestWebDav = syncVm::testWebDav,
                                onSaveCalDav = syncVm::saveCalDav,
                                onTestCalDav = syncVm::testCalDav,
                                onSelectSafFolder = syncVm::saveSafFolder,
                                onDisableSaf = syncVm::disableSaf,
                                onGoogleDriveConnected = syncVm::saveGoogleDriveConnected,
                                onSaveGoogleDriveFolder = syncVm::saveGoogleDriveFolder,
                                onToggleGoogleDriveEnabled = syncVm::toggleGoogleDriveEnabled,
                                onDisconnectGoogleDrive = syncVm::disconnectGoogleDrive,
                                onSetAutoSync = syncVm::setAutoSync,
                                onSetSyncInterval = syncVm::setSyncIntervalMinutes,
                                onSetWifiOnlySync = syncVm::setWifiOnlySync,
                                onSetSyncOnLaunch = syncVm::setSyncOnLaunch,
                                onSetConflictStrategy = syncVm::setConflictStrategy,
                                onSetSyncVaultEncrypted = syncVm::setSyncVaultEncrypted,
                                onSyncNow = syncVm::syncNow,
                                onExportZip = syncVm::exportZip,
                                onImportZip = syncVm::importZip,
                                onImportFiles = syncVm::importFiles,
                                onSetThemeMode = syncVm::setThemeMode,
                                onSetDynamicColor = syncVm::setUseDynamicColor,
                                onSetLanguage = syncVm::setLanguage,
                                onSetSortOrder = syncVm::setSortOrder,
                                onSetAlwaysPinFirst = syncVm::setAlwaysPinFirst,
                                onSetCustomColorLabel = syncVm::setCustomColorLabel,
                                onResetCustomColorLabels = {
                                    syncVm.resetCustomColorLabels(strings.colorLabelsResetDone)
                                },
                                onSetEditorFontSize = syncVm::setEditorFontSize,
                                onSetEditorFontStyle = syncVm::setEditorFontStyle,
                                onSetShowWordCount = syncVm::setShowWordCount,
                                onSetDefaultNoteType = syncVm::setDefaultNoteType,
                                onSetSmartPaste = syncVm::setSmartPasteEnabled,
                                onSetSmartAutoColor = syncVm::setSmartAutoColorEnabled,
                                onSetDrawingEnabled = syncVm::setDrawingEnabled,
                                onSetVoiceEnabled = syncVm::setVoiceEnabled,
                                onSetTasksEnabled = syncVm::setTasksEnabled,
                                onSetVaultAutoLock = syncVm::setVaultAutoLock,
                                onSetVaultSecretTrigger = syncVm::setVaultSecretTrigger,
                                onChangeVaultPassword = syncVm::changeVaultPassword,
                                onRestoreFromTrash = syncVm::restoreFromTrash,
                                onDeleteForever = syncVm::deleteForever,
                                onEmptyTrash = syncVm::emptyTrash,
                                onClearFeedback = syncVm::clearFeedback,
                                onBack = {
                                    syncVm.closeSafConflict()
                                    navController.popBackStack()
                                },
                                onOpenVault = {
                                    navController.navigate(VaultRoute) { launchSingleTop = true }
                                }
                            )
                        }

                        composable<StickyNoteRoute> { entry ->
                            val route = entry.toRoute<StickyNoteRoute>()
                            StickyNoteScreen(
                                note = linkedStickyNotes.notes.find { it.id == route.id },
                                source = linkedStickyNotes.uri,
                                loading = linkedStickyNotes.loading,
                                language = uiPrefs.language,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<EditorRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<EditorRoute>()
                            val editorVm: EditorViewModel = viewModel(
                                factory = EditorViewModel.factory(
                                    context = app,
                                    notesRepository = app.notesRepository,
                                    backupManager = app.backupManager,
                                    prefsRepository = app.preferencesRepository,
                                    imageAttachmentManager = app.imageAttachmentManager
                                )
                            )
                            LaunchedEffect(route) {
                                if (!route.externalUri.isNullOrBlank()) {
                                    editorVm.loadExternalFile(route.externalUri)
                                } else {
                                    val type = runCatching { NoteType.valueOf(route.initialType) }
                                        .getOrDefault(NoteType.SIMPLE)
                                    editorVm.loadNote(
                                        noteId = route.noteId,
                                        initialType = type,
                                        initialVaulted = route.initialVaulted,
                                        initialChecklist = route.initialChecklist,
                                        templateId = route.templateId,
                                        initialSectionSlug = route.sectionSlug
                                    )
                                }
                            }
                            val editorState by editorVm.uiState.collectAsStateWithLifecycle()
                            val homeState by notesVm.uiState.collectAsStateWithLifecycle()
                            val activeVaultKey by app.notesRepository.activeVaultKeyFlow.collectAsStateWithLifecycle()
                            val strings = com.example.ui.theme.LocalPlumeStrings.current
                            val isFr = uiPrefs.language == com.example.data.model.AppLanguage.FR
                            val linkableNotes = (homeState.pinnedNotes + homeState.otherNotes + homeState.archivedNotes)
                                .distinctBy { it.id }

                            NoteEditorScreen(
                                uiState = editorState,
                                uiPrefs = uiPrefs,
                                onBack = {
                                    editorVm.saveNowOnExit()
                                    navController.popBackStack()
                                },
                                onTitleChange = editorVm::updateTitle,
                                onContentChange = editorVm::updateContent,
                                onDocumentChange = { doc -> editorVm.updateDocument(doc) },
                                onToggleMarkdownSourceMode = editorVm::toggleMarkdownSourceMode,
                                onMarkdownSourceDraftChange = editorVm::updateMarkdownSourceDraft,
                                onClearSectionNotFound = editorVm::clearSectionNotFoundNotice,
                                onUndo = editorVm::undo,
                                onRedo = editorVm::redo,
                                onAutoColorCheck = {
                                    editorVm.applySmartAutoColorIfEligible(uiPrefs.smartAutoColorEnabled)
                                },
                                onSetType = editorVm::setType,
                                onSelectColor = editorVm::setColor,
                                onSetFontStyleOverride = editorVm::setFontStyleOverride,
                                onSetFontSizeOverride = editorVm::setFontSizeOverride,
                                onToggleReadOnly = editorVm::toggleReadOnly,
                                onTogglePin = editorVm::togglePin,
                                onTogglePreview = editorVm::togglePreviewMode,
                                onToggleChecklistMode = editorVm::toggleChecklistMode,
                                onToggleChecklistItem = editorVm::toggleChecklistItem,
                                onAddTag = editorVm::addTag,
                                onRemoveTag = editorVm::removeTag,
                                onMoveVault = { moveToVault ->
                                    editorVm.moveToOrFromVault(moveToVault) {
                                        navController.navigate(VaultRoute)
                                    }
                                },
                                onShareNote = editorVm::prepareShareIntent,
                                onShareExport = editorVm::prepareShareExportIntent,
                                onExportToUri = { uri, format ->
                                    editorVm.exportNoteToUri(
                                        destUri = uri,
                                        format = format,
                                        successMsg = strings.exportSavedToast,
                                        errorMsg = strings.exportErrorToast
                                    )
                                },
                                onDeleteNote = {
                                    editorVm.deleteNote { navController.popBackStack() }
                                },
                                onSaveCopyToPlume = {
                                    editorVm.saveExternalFileCopyToPlume(strings.savedToPlumeToast)
                                },
                                onSaveExternalAs = { destUri ->
                                    editorVm.saveExternalFileAs(
                                        destUri = destUri,
                                        successMsg = strings.savedExternalFileToast,
                                        errorMsg = strings.externalFileWriteError
                                    )
                                },
                                onToggleKeepExternalOpen = {
                                    editorVm.toggleKeepExternalFileOpen(
                                        keptToast = strings.keptOpenBadge,
                                        removedToast = strings.unkeepFileOpenAction
                                    )
                                },
                                onSaveAsTemplate = { tpl ->
                                    editorVm.saveAsCustomTemplate(tpl, strings.templateSavedToast)
                                },
                                onClearStatus = editorVm::clearStatusMessage,
                                imageAttachmentManager = app.imageAttachmentManager,
                                vaultKey = activeVaultKey,
                                onAddImagesFromUris = { uris, insertAfterBlockId, insertCursorOffset ->
                                    editorVm.addImagesFromUris(
                                        uris = uris,
                                        addedMsg = strings.imageAddedToast,
                                        errorMsg = strings.imageImportError,
                                        insertAfterBlockId = insertAfterBlockId,
                                        insertCursorOffset = insertCursorOffset
                                    )
                                },
                                onCreateCameraCaptureTarget = editorVm::createCameraCaptureTarget,
                                onAddCapturedPhotoFile = { file, insertAfterBlockId, insertCursorOffset ->
                                    editorVm.addCapturedPhotoFile(
                                        file = file,
                                        addedMsg = strings.imageAddedToast,
                                        errorMsg = strings.imageImportError,
                                        insertAfterBlockId = insertAfterBlockId,
                                        insertCursorOffset = insertCursorOffset
                                    )
                                },
                                onAddAudioFromUri = { uri, insertAfterBlockId, insertCursorOffset ->
                                    editorVm.addAudioFromUri(
                                        uri = uri,
                                        addedMsg = strings.audioAddedToast,
                                        errorMsg = strings.audioImportError,
                                        insertAfterBlockId = insertAfterBlockId,
                                        insertCursorOffset = insertCursorOffset
                                    )
                                },
                                onAddRecordedAudioFile = { file, durationMs, insertAfterBlockId, insertCursorOffset ->
                                    editorVm.addRecordedAudioFile(
                                        file = file,
                                        durationMs = durationMs,
                                        addedMsg = strings.audioAddedToast,
                                        errorMsg = strings.features.voiceRecordingError,
                                        insertAfterBlockId = insertAfterBlockId,
                                        insertCursorOffset = insertCursorOffset
                                    )
                                },
                                onAddOrUpdateDrawing = { existingBlockId, existingAttId, doc, pngBytes, insertAfterBlockId, insertCursorOffset ->
                                    editorVm.addOrUpdateDrawing(
                                        existingBlockId = existingBlockId,
                                        existingAttachmentId = existingAttId,
                                        drawingDocument = doc,
                                        previewPngBytes = pngBytes,
                                        addedMsg = strings.features.drawingAddedToast,
                                        savedMsg = strings.features.drawingSavedToast,
                                        errorMsg = strings.features.drawingErrorToast,
                                        insertAfterBlockId = insertAfterBlockId,
                                        insertCursorOffset = insertCursorOffset
                                    )
                                },
                                onLoadDrawingDocument = editorVm::loadDrawingDocument,
                                onRemoveAttachment = { attId ->
                                    editorVm.removeAttachment(attId, strings.imageRemovedToast)
                                },
                                onResizeAttachment = editorVm::resizeAttachment,
                                onShareAttachment = editorVm::prepareShareAttachmentIntent,
                                onToggleArchive = {
                                    editorVm.toggleArchive(
                                        archivedMsg = if (isFr) "Note archivée" else "Note archived",
                                        unarchivedMsg = if (isFr) "Note désarchivée" else "Note unarchived"
                                    ) {
                                        navController.popBackStack()
                                    }
                                },
                                linkableNotes = linkableNotes,
                                onJumpToSection = { target ->
                                    editorVm.jumpToSection(target, strings.sectionNotFoundNotice)
                                },
                                onOpenInternalNote = { targetId, targetSlug ->
                                    val exists = linkableNotes.any { it.id == targetId }
                                    if (exists) {
                                        navController.navigate(
                                            EditorRoute(
                                                noteId = targetId,
                                                sectionSlug = targetSlug,
                                                requestNonce = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                    exists
                                },
                                startInDrawing = route.startInDrawing,
                                startInVoice = route.startInVoice,
                                onSetNoteReminder = { ts ->
                                    editorVm.setNoteReminder(
                                        timestamp = ts,
                                        setMsg = if (isFr) "Rappel enregistré" else "Reminder saved",
                                        clearedMsg = if (isFr) "Rappel supprimé" else "Reminder removed"
                                    )
                                }
                            )
                        }
            }
        }
    }
}
