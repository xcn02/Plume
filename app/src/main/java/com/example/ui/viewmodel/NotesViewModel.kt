package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppUiPreferences
import com.example.data.local.PreferencesRepository
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.HomeViewMode
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteSortOrder
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.model.PLUME_DOCUMENT_SCHEMA_VERSION
import com.example.data.model.PinnedExternalFile
import com.example.data.model.PlumeDocument
import com.example.data.model.SyncSettings
import com.example.data.model.SyncStatus
import com.example.data.repository.NotesRepository
import com.example.data.sync.BackupManager
import com.example.data.sync.ExternalWorkspaceFile
import com.example.data.sync.NoteExportFormat
import com.example.data.sync.SyncOrchestrator
import com.example.data.sync.SyncState
import com.example.features.tasks.PlumeReminderItem
import com.example.features.tasks.PlumeTaskItem
import com.example.features.tasks.ReminderScheduler
import com.example.features.tasks.TaskMetaPatch
import com.example.features.tasks.TaskTargetNote
import com.example.features.tasks.TasksManager
import com.example.ui.components.BlockDocumentCodec
import com.example.ui.components.InNoteSearchHelper
import com.example.widget.PlumeWidgetUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class NoteFilterType { ALL, SIMPLE, MARKDOWN }

data class NotesHomeUiState(
    val isLoading: Boolean = true,
    val pinnedNotes: List<Note> = emptyList(),
    val otherNotes: List<Note> = emptyList(),
    val archivedNotes: List<Note> = emptyList(),
    val includeArchivesInSearch: Boolean = false,
    val externalOpenFiles: List<ExternalWorkspaceFile> = emptyList(),
    val searchQuery: String = "",
    val typeFilter: NoteFilterType = NoteFilterType.ALL,
    val colorFilter: NoteColor? = null,
    val tagFilter: String? = null,
    val availableTags: List<String> = emptyList(),
    val tagCounts: Map<String, Int> = emptyMap(),
    val uiPreferences: AppUiPreferences = AppUiPreferences(),
    val syncState: SyncState = SyncState.Idle,
    val syncSettings: SyncSettings = SyncSettings(),
    val lastDeletedNote: Note? = null,
    val lastDeletedTask: PlumeTaskItem? = null,
    val tasks: List<PlumeTaskItem> = emptyList(),
    val noteReminders: List<PlumeReminderItem> = emptyList(),
    val taskTargetNotes: List<TaskTargetNote> = emptyList()
)

class NotesViewModel(
    private val appContext: Context,
    private val notesRepository: NotesRepository,
    private val prefsRepository: PreferencesRepository,
    private val syncOrchestrator: SyncOrchestrator,
    private val backupManager: BackupManager
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val typeFilter = MutableStateFlow(NoteFilterType.ALL)
    private val colorFilter = MutableStateFlow<NoteColor?>(null)
    private val tagFilter = MutableStateFlow<String?>(null)
    private val includeArchivesInSearch = MutableStateFlow(false)
    private val lastDeletedNote = MutableStateFlow<Note?>(null)
    private val lastDeletedTask = MutableStateFlow<PlumeTaskItem?>(null)
    private val rawExternalFiles = MutableStateFlow<List<ExternalWorkspaceFile>>(emptyList())
    private val externalRefreshTick = MutableStateFlow(0)
    private var inlineDbSaveJob: Job? = null
    private var inlineExtSaveJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                prefsRepository.uiPreferences
                    .map { it.pinnedExternalFiles to it.workspaceFolderUri }
                    .distinctUntilChanged(),
                externalRefreshTick
            ) { (pinned, folderUri), _ ->
                pinned to folderUri
            }.collect { (pinned, folderUri) ->
                val pinnedLoaded = backupManager.loadPinnedExternalFiles(pinned)
                val folderLoaded = if (folderUri.isNotBlank()) {
                    backupManager.listWorkspaceFolderFiles(Uri.parse(folderUri))
                } else {
                    emptyList()
                }
                val merged = (pinnedLoaded + folderLoaded).distinctBy { it.uriString }
                rawExternalFiles.value = merged
            }
        }
    }

    private data class FilterCriteria(
        val query: String,
        val type: NoteFilterType,
        val color: NoteColor?,
        val tag: String?,
        val deleted: Note?,
        val deletedTask: PlumeTaskItem?
    )

    private val deletedBundleFlow = combine(lastDeletedNote, lastDeletedTask) { note, task -> note to task }

    private val criteriaFlow = combine(
        searchQuery,
        typeFilter,
        colorFilter,
        tagFilter,
        deletedBundleFlow
    ) { q, t, c, tag, (del, delTask) ->
        FilterCriteria(q, t, c, tag, del, delTask)
    }

    private val notesBundleFlow = combine(
        notesRepository.observePublicNotes(),
        notesRepository.observeArchivedNotes(),
        includeArchivesInSearch
    ) { activeNotes, archivedNotes, includeArch ->
        Triple(activeNotes, archivedNotes, includeArch)
    }

    private val baseFlow = combine(
        notesBundleFlow,
        criteriaFlow,
        prefsRepository.uiPreferences,
        syncOrchestrator.syncState,
        prefsRepository.syncSettings
    ) { (notes, archivedAll, includeArch), criteria, uiPrefs, syncState, syncSettings ->
        val countsMap = mutableMapOf<String, Int>()
        notes.forEach { n -> n.tags.forEach { tag -> countsMap[tag] = (countsMap[tag] ?: 0) + 1 } }
        val tags = countsMap.keys.sorted()
        val normQuery = InNoteSearchHelper.normalize(criteria.query.trim())
        val normTagQuery = InNoteSearchHelper.normalize(criteria.query.trim().removePrefix("#"))
        fun matchesCriteria(note: Note): Boolean {
            val matchesQuery = normQuery.isEmpty() ||
                InNoteSearchHelper.normalize(note.title).contains(normQuery) ||
                InNoteSearchHelper.normalize(note.content).contains(normQuery) ||
                note.tags.any { InNoteSearchHelper.normalize(it).contains(normTagQuery) }

            val matchesType = when (criteria.type) {
                NoteFilterType.ALL -> true
                NoteFilterType.SIMPLE -> note.type == NoteType.SIMPLE
                NoteFilterType.MARKDOWN -> note.type == NoteType.MARKDOWN
            }

            val matchesColor = criteria.color == null || note.color == criteria.color
            val matchesTag = criteria.tag == null || note.tags.contains(criteria.tag)
            return matchesQuery && matchesType && matchesColor && matchesTag
        }

        val filtered = notes.filter(::matchesCriteria)
        val comparator = comparatorFor(uiPrefs.sortOrder)
        val archivedSorted = archivedAll.sortedWith(comparator)
        val extraArchivedMatches = if (includeArch && criteria.query.isNotBlank()) {
            archivedAll.filter(::matchesCriteria)
        } else {
            emptyList()
        }

        val pinnedList = if (uiPrefs.alwaysPinFirst) {
            filtered.filter { it.isPinned }.sortedWith(comparator)
        } else {
            emptyList()
        }
        val otherList = if (uiPrefs.alwaysPinFirst) {
            (filtered.filter { !it.isPinned } + extraArchivedMatches).sortedWith(comparator)
        } else {
            (filtered + extraArchivedMatches).sortedWith(comparator)
        }

        val extractedTasks = if (uiPrefs.tasksEnabled) {
            TasksManager.extractTasks(notes)
        } else {
            emptyList()
        }
        val extractedReminders = if (uiPrefs.tasksEnabled) {
            TasksManager.extractNoteReminders(notes)
        } else {
            emptyList()
        }
        val targetNotesForTasks = if (uiPrefs.tasksEnabled) {
            TasksManager.extractTargetNotes(notes)
        } else {
            emptyList()
        }

        NotesHomeUiState(
            isLoading = false,
            pinnedNotes = pinnedList,
            otherNotes = otherList,
            archivedNotes = archivedSorted,
            includeArchivesInSearch = includeArch,
            searchQuery = criteria.query,
            typeFilter = criteria.type,
            colorFilter = criteria.color,
            tagFilter = criteria.tag,
            availableTags = tags,
            tagCounts = countsMap,
            uiPreferences = uiPrefs,
            syncState = syncState,
            syncSettings = syncSettings,
            lastDeletedNote = criteria.deleted,
            lastDeletedTask = criteria.deletedTask,
            tasks = extractedTasks,
            noteReminders = extractedReminders,
            taskTargetNotes = targetNotesForTasks
        )
    }

    val uiState: StateFlow<NotesHomeUiState> = combine(
        baseFlow,
        rawExternalFiles
    ) { state, extFiles ->
        val filteredExt = if (state.colorFilter != null || state.tagFilter != null) {
            emptyList()
        } else {
            val extNormQuery = InNoteSearchHelper.normalize(state.searchQuery.trim())
            extFiles.filter { file ->
                val matchesQuery = extNormQuery.isEmpty() ||
                    InNoteSearchHelper.normalize(file.displayName).contains(extNormQuery) ||
                    InNoteSearchHelper.normalize(file.content).contains(extNormQuery)
                val matchesType = when (state.typeFilter) {
                    NoteFilterType.ALL -> true
                    NoteFilterType.SIMPLE -> file.noteType == NoteType.SIMPLE
                    NoteFilterType.MARKDOWN -> file.noteType == NoteType.MARKDOWN
                }
                matchesQuery && matchesType
            }
        }
        state.copy(externalOpenFiles = filteredExt)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NotesHomeUiState()
    )

    fun setIncludeArchivesInSearch(enabled: Boolean) {
        includeArchivesInSearch.value = enabled
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setTypeFilter(filter: NoteFilterType) {
        typeFilter.value = filter
    }

    fun toggleColorFilter(color: NoteColor) {
        colorFilter.value = if (colorFilter.value == color) null else color
    }

    fun toggleTagFilter(tag: String) {
        tagFilter.value = if (tagFilter.value == tag) null else tag
    }

    fun setViewMode(mode: HomeViewMode) {
        viewModelScope.launch {
            prefsRepository.setViewMode(mode)
        }
    }

    fun setSortOrder(order: NoteSortOrder) {
        viewModelScope.launch {
            prefsRepository.setSortOrder(order)
        }
    }

    fun setAlwaysPinFirst(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setAlwaysPinFirst(enabled)
        }
    }

    fun saveCustomTemplate(template: NoteTemplate) {
        viewModelScope.launch {
            prefsRepository.saveCustomTemplate(template)
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        viewModelScope.launch {
            prefsRepository.deleteCustomTemplate(templateId)
        }
    }

    fun toggleGridView() {
        val current = uiState.value.uiPreferences.viewMode
        val next = when (current) {
            HomeViewMode.GRID -> HomeViewMode.LIST
            HomeViewMode.LIST -> HomeViewMode.COMPACT
            HomeViewMode.COMPACT -> HomeViewMode.VERTICAL_TABS
            HomeViewMode.VERTICAL_TABS -> HomeViewMode.GRID
        }
        setViewMode(next)
    }

    fun linkWorkspaceFolder(folderUri: Uri) {
        viewModelScope.launch {
            val name = backupManager.resolveFolderDisplayName(folderUri)
            prefsRepository.setWorkspaceFolder(folderUri.toString(), name)
            externalRefreshTick.value += 1
        }
    }

    fun unlinkWorkspaceFolder() {
        viewModelScope.launch {
            prefsRepository.clearWorkspaceFolder()
            externalRefreshTick.value += 1
        }
    }

    fun pinExternalFile(uriString: String, displayName: String, noteType: NoteType) {
        viewModelScope.launch {
            prefsRepository.pinExternalFile(
                PinnedExternalFile(
                    uriString = uriString,
                    displayName = displayName,
                    noteType = noteType,
                    pinnedAt = System.currentTimeMillis()
                )
            )
            externalRefreshTick.value += 1
        }
    }

    fun unpinExternalFile(uriString: String) {
        viewModelScope.launch {
            prefsRepository.unpinExternalFile(uriString)
            externalRefreshTick.value += 1
        }
    }

    fun refreshExternalWorkspace() {
        externalRefreshTick.value += 1
    }

    fun createFileInWorkspace(title: String, onCreated: (String) -> Unit) {
        val folderUri = uiState.value.uiPreferences.workspaceFolderUri
        if (folderUri.isBlank()) return
        viewModelScope.launch {
            backupManager.createFileInWorkspaceFolder(Uri.parse(folderUri), title)
                .onSuccess { createdUri ->
                    externalRefreshTick.value += 1
                    onCreated(createdUri.toString())
                }
        }
    }

    fun togglePin(noteId: String) {
        viewModelScope.launch {
            notesRepository.togglePin(noteId)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun setNoteArchived(noteId: String, archived: Boolean) {
        viewModelScope.launch {
            notesRepository.setNoteArchived(noteId, archived)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun updateInlineNoteContent(noteId: String, newContent: String) {
        inlineDbSaveJob?.cancel()
        inlineDbSaveJob = viewModelScope.launch {
            delay(350L)
            val current = notesRepository.getNoteById(noteId) ?: return@launch
            if (current.content != newContent) {
                val existingDoc = BlockDocumentCodec.decodeOrFromMarkdown(current.documentJson, current.content)
                val nextDoc = BlockDocumentCodec.fromMarkdown(newContent, existingDoc = existingDoc)
                notesRepository.saveNote(
                    current.copy(
                        content = newContent,
                        documentJson = BlockDocumentCodec.encode(nextDoc),
                        schemaVersion = nextDoc.schemaVersion
                    )
                )
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun updateInlineNoteDocument(noteId: String, doc: PlumeDocument) {
        inlineDbSaveJob?.cancel()
        inlineDbSaveJob = viewModelScope.launch {
            delay(350L)
            val current = notesRepository.getNoteById(noteId) ?: return@launch
            val nextJson = BlockDocumentCodec.encode(doc)
            val nextPlain = BlockDocumentCodec.toPlainText(doc)
            if (current.documentJson != nextJson || current.content != nextPlain) {
                notesRepository.saveNote(
                    current.copy(
                        content = nextPlain,
                        documentJson = nextJson,
                        schemaVersion = doc.schemaVersion
                    )
                )
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun flushInlineNoteDocument(noteId: String, doc: PlumeDocument) {
        inlineDbSaveJob?.cancel()
        viewModelScope.launch {
            val current = notesRepository.getNoteById(noteId) ?: return@launch
            val nextJson = BlockDocumentCodec.encode(doc)
            val nextPlain = BlockDocumentCodec.toPlainText(doc)
            if (current.documentJson != nextJson || current.content != nextPlain) {
                notesRepository.saveNote(
                    current.copy(
                        content = nextPlain,
                        documentJson = nextJson,
                        schemaVersion = doc.schemaVersion
                    )
                )
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun flushInlineNoteContent(noteId: String, newContent: String) {
        inlineDbSaveJob?.cancel()
        viewModelScope.launch {
            val current = notesRepository.getNoteById(noteId) ?: return@launch
            if (current.content != newContent) {
                val existingDoc = BlockDocumentCodec.decodeOrFromMarkdown(current.documentJson, current.content)
                val nextDoc = BlockDocumentCodec.fromMarkdown(newContent, existingDoc = existingDoc)
                notesRepository.saveNote(
                    current.copy(
                        content = newContent,
                        documentJson = BlockDocumentCodec.encode(nextDoc),
                        schemaVersion = nextDoc.schemaVersion
                    )
                )
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun renameInlineNote(noteId: String, newTitle: String) {
        viewModelScope.launch {
            val current = notesRepository.getNoteById(noteId) ?: return@launch
            if (current.title != newTitle) {
                notesRepository.saveNote(current.copy(title = newTitle))
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun setInlineNoteType(noteId: String, type: NoteType) {
        updateInlineNoteProperty(noteId) { note ->
            if (note.type == type) note else note.copy(type = type)
        }
    }

    fun setInlineNoteColor(noteId: String, color: NoteColor) {
        updateInlineNoteProperty(noteId) { it.copy(color = color) }
    }

    fun setInlineNoteFontStyle(noteId: String, style: EditorFontStyle?) {
        updateInlineNoteProperty(noteId) { it.copy(fontStyleOverride = style) }
    }

    fun setInlineNoteFontSize(noteId: String, size: EditorFontSize?) {
        updateInlineNoteProperty(noteId) { it.copy(fontSizeOverride = size) }
    }

    fun toggleInlineNoteReadOnly(noteId: String) {
        updateInlineNoteProperty(noteId) { it.copy(isReadOnly = !it.isReadOnly) }
    }

    fun addInlineNoteTag(noteId: String, rawTag: String) {
        val cleaned = rawTag.trim().removePrefix("#").replace(",", "")
        if (cleaned.isEmpty()) return
        updateInlineNoteProperty(noteId) { note ->
            if (note.tags.contains(cleaned)) note else note.copy(tags = note.tags + cleaned)
        }
    }

    fun removeInlineNoteTag(noteId: String, tag: String) {
        updateInlineNoteProperty(noteId) { note ->
            note.copy(tags = note.tags.filterNot { it == tag })
        }
    }

    private fun updateInlineNoteProperty(noteId: String, transform: (Note) -> Note) {
        viewModelScope.launch {
            val current = notesRepository.getNoteById(noteId) ?: return@launch
            notesRepository.saveNote(transform(current))
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    suspend fun prepareShareExportIntent(note: Note, format: NoteExportFormat): Intent {
        val latest = notesRepository.getNoteById(note.id) ?: note
        val vaultKey = if (latest.isVaulted) notesRepository.getActiveVaultKey() else null
        return backupManager.createShareExportIntent(latest, format, vaultKey)
    }

    suspend fun exportNoteToUri(note: Note, destUri: Uri, format: NoteExportFormat): Result<Unit> {
        val latest = notesRepository.getNoteById(note.id) ?: note
        val vaultKey = if (latest.isVaulted) notesRepository.getActiveVaultKey() else null
        return backupManager.exportNoteToUri(latest, destUri, format, vaultKey)
    }

    fun updateInlineExternalContent(uriString: String, newContent: String) {
        rawExternalFiles.value = rawExternalFiles.value.map {
            if (it.uriString == uriString) it.copy(content = newContent) else it
        }
        inlineExtSaveJob?.cancel()
        inlineExtSaveJob = viewModelScope.launch {
            delay(400L)
            backupManager.writeExternalTextFile(Uri.parse(uriString), newContent)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun flushInlineExternalContent(uriString: String, newContent: String) {
        rawExternalFiles.value = rawExternalFiles.value.map {
            if (it.uriString == uriString) it.copy(content = newContent) else it
        }
        inlineExtSaveJob?.cancel()
        viewModelScope.launch {
            backupManager.writeExternalTextFile(Uri.parse(uriString), newContent)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch {
            notesRepository.softDeleteNote(note.id)
            lastDeletedNote.value = note
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun undoDelete() {
        val deleted = lastDeletedNote.value ?: return
        viewModelScope.launch {
            notesRepository.restoreNote(deleted)
            lastDeletedNote.value = null
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun clearLastDeleted() {
        lastDeletedNote.value = null
    }

    fun triggerSync(googleAccessToken: String? = null) {
        viewModelScope.launch {
            syncOrchestrator.syncAll(googleAccessToken)
        }
    }

    fun addTask(text: String, targetNoteId: String?, defaultTasksTitle: String, dueAt: Long? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val target = if (targetNoteId != null) {
                notesRepository.getNoteById(targetNoteId)
            } else {
                val allNotes = uiState.value.pinnedNotes + uiState.value.otherNotes
                allNotes.firstOrNull {
                    it.title.equals(defaultTasksTitle, ignoreCase = true)
                }
            }
            if (target != null && !target.isReadOnly) {
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(target.documentJson, target.content)
                val updatedDoc = TasksManager.addTaskToDocument(doc, clean, dueAt = dueAt)
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                notesRepository.saveNote(
                    target.copy(
                        content = nextPlain,
                        documentJson = nextJson,
                        schemaVersion = updatedDoc.schemaVersion
                    )
                )
            } else {
                val emptyDoc = PlumeDocument(schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION, blocks = emptyList())
                val updatedDoc = TasksManager.addTaskToDocument(emptyDoc, clean, dueAt = dueAt)
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                val now = System.currentTimeMillis()
                val newId = java.util.UUID.randomUUID().toString()
                val newNote = Note(
                    id = newId,
                    title = defaultTasksTitle,
                    content = nextPlain,
                    type = NoteType.MARKDOWN,
                    color = NoteColor.SAGE,
                    tags = emptyList(),
                    isPinned = false,
                    isVaulted = false,
                    isDeleted = false,
                    createdAt = now,
                    updatedAt = now,
                    remoteFilename = NotesRepository.buildRemoteFilename(defaultTasksTitle, newId, NoteType.MARKDOWN, false),
                    remoteEtag = null,
                    syncStatus = SyncStatus.PENDING,
                    documentJson = nextJson,
                    schemaVersion = updatedDoc.schemaVersion
                )
                notesRepository.saveNote(newNote)
            }
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun toggleTask(task: PlumeTaskItem) {
        viewModelScope.launch {
            val note = notesRepository.getNoteById(task.noteId) ?: return@launch
            if (note.isReadOnly) return@launch
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            val (updatedDoc, nextDue) = TasksManager.toggleTaskWithRecurrence(doc, task.blockId, task.itemId)
            notesRepository.saveNote(
                note.copy(
                    content = BlockDocumentCodec.toPlainText(updatedDoc),
                    documentJson = BlockDocumentCodec.encode(updatedDoc),
                    schemaVersion = updatedDoc.schemaVersion
                )
            )
            val updatedReminder = updatedDoc.blocks
                .filterIsInstance<com.example.data.model.ListBlock>()
                .flatMap { it.items }
                .firstOrNull { it.id == task.itemId }
                ?.reminderAt
            if (nextDue != null && updatedReminder != null) {
                ReminderScheduler.scheduleTaskReminder(appContext, note.id, task.itemId, task.text, note.title, updatedReminder)
            } else if (!task.checked && task.recurrence == null) {
                ReminderScheduler.cancelTaskReminder(appContext, note.id, task.itemId)
            }
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun updateTaskMeta(task: PlumeTaskItem, patch: TaskMetaPatch) {
        viewModelScope.launch {
            val note = notesRepository.getNoteById(task.noteId) ?: return@launch
            if (note.isReadOnly) return@launch
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            val updatedDoc = TasksManager.updateTaskMetaInDocument(doc, task.blockId, task.itemId, patch)
            notesRepository.saveNote(
                note.copy(
                    content = BlockDocumentCodec.toPlainText(updatedDoc),
                    documentJson = BlockDocumentCodec.encode(updatedDoc),
                    schemaVersion = updatedDoc.schemaVersion
                )
            )
            if (patch.updateReminderAt) {
                val rem = patch.reminderAt
                if (rem != null) {
                    ReminderScheduler.scheduleTaskReminder(appContext, note.id, task.itemId, task.text, note.title, rem)
                } else {
                    ReminderScheduler.cancelTaskReminder(appContext, note.id, task.itemId)
                }
            }
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun moveTask(task: PlumeTaskItem, targetNoteId: String?, defaultTasksTitle: String) {
        if (targetNoteId == task.noteId) return
        viewModelScope.launch {
            val sourceNote = notesRepository.getNoteById(task.noteId) ?: return@launch
            if (sourceNote.isReadOnly) return@launch
            val sourceDoc = BlockDocumentCodec.decodeOrFromMarkdown(sourceNote.documentJson, sourceNote.content)
            val existingTarget = if (targetNoteId != null) notesRepository.getNoteById(targetNoteId) else null
            val targetDoc = existingTarget?.let {
                BlockDocumentCodec.decodeOrFromMarkdown(it.documentJson, it.content)
            } ?: PlumeDocument(schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION, blocks = emptyList())
            val moved = TasksManager.moveTaskBetweenDocuments(sourceDoc, targetDoc, task.blockId, task.itemId) ?: return@launch
            val (nextSourceDoc, nextTargetDoc) = moved
            notesRepository.saveNote(
                sourceNote.copy(
                    content = BlockDocumentCodec.toPlainText(nextSourceDoc),
                    documentJson = BlockDocumentCodec.encode(nextSourceDoc),
                    schemaVersion = nextSourceDoc.schemaVersion
                )
            )
            if (existingTarget != null && !existingTarget.isReadOnly) {
                notesRepository.saveNote(
                    existingTarget.copy(
                        content = BlockDocumentCodec.toPlainText(nextTargetDoc),
                        documentJson = BlockDocumentCodec.encode(nextTargetDoc),
                        schemaVersion = nextTargetDoc.schemaVersion
                    )
                )
            } else {
                val now = System.currentTimeMillis()
                val newId = java.util.UUID.randomUUID().toString()
                notesRepository.saveNote(
                    Note(
                        id = newId,
                        title = defaultTasksTitle,
                        content = BlockDocumentCodec.toPlainText(nextTargetDoc),
                        type = NoteType.MARKDOWN,
                        color = NoteColor.SAGE,
                        tags = emptyList(),
                        isPinned = false,
                        isVaulted = false,
                        isDeleted = false,
                        createdAt = now,
                        updatedAt = now,
                        remoteFilename = NotesRepository.buildRemoteFilename(defaultTasksTitle, newId, NoteType.MARKDOWN, false),
                        remoteEtag = null,
                        syncStatus = SyncStatus.PENDING,
                        documentJson = BlockDocumentCodec.encode(nextTargetDoc),
                        schemaVersion = nextTargetDoc.schemaVersion
                    )
                )
            }
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun renameTask(task: PlumeTaskItem, newText: String) {
        val clean = newText.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val note = notesRepository.getNoteById(task.noteId) ?: return@launch
            if (note.isReadOnly) return@launch
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            val updatedDoc = TasksManager.renameTaskInDocument(doc, task.blockId, task.itemId, clean)
            notesRepository.saveNote(
                note.copy(
                    content = BlockDocumentCodec.toPlainText(updatedDoc),
                    documentJson = BlockDocumentCodec.encode(updatedDoc),
                    schemaVersion = updatedDoc.schemaVersion
                )
            )
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun deleteTask(task: PlumeTaskItem) {
        viewModelScope.launch {
            val note = notesRepository.getNoteById(task.noteId) ?: return@launch
            if (note.isReadOnly) return@launch
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            val updatedDoc = TasksManager.deleteTaskFromDocument(doc, task.blockId, task.itemId)
            notesRepository.saveNote(
                note.copy(
                    content = BlockDocumentCodec.toPlainText(updatedDoc),
                    documentJson = BlockDocumentCodec.encode(updatedDoc),
                    schemaVersion = updatedDoc.schemaVersion
                )
            )
            ReminderScheduler.cancelTaskReminder(appContext, note.id, task.itemId)
            lastDeletedTask.value = task
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun undoDeleteTask() {
        val task = lastDeletedTask.value ?: return
        lastDeletedTask.value = null
        viewModelScope.launch {
            val note = notesRepository.getNoteById(task.noteId) ?: return@launch
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            val updatedDoc = TasksManager.addTaskToDocument(
                doc,
                task.text,
                dueAt = task.dueAt,
                reminderAt = task.reminderAt,
                recurrence = task.recurrence
            )
            notesRepository.saveNote(
                note.copy(
                    content = BlockDocumentCodec.toPlainText(updatedDoc),
                    documentJson = BlockDocumentCodec.encode(updatedDoc),
                    schemaVersion = updatedDoc.schemaVersion
                )
            )
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun clearLastDeletedTask() {
        lastDeletedTask.value = null
    }

    fun clearNoteReminder(noteId: String) {
        viewModelScope.launch {
            val note = notesRepository.getNoteById(noteId) ?: return@launch
            notesRepository.saveNote(note.copy(reminderAt = null, reminderNotifiedAt = null))
            ReminderScheduler.cancelNoteReminder(appContext, noteId)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    companion object {
        fun comparatorFor(order: NoteSortOrder): Comparator<Note> = when (order) {
            NoteSortOrder.UPDATED_DESC -> compareByDescending<Note> { it.updatedAt }
            NoteSortOrder.UPDATED_ASC -> compareBy<Note> { it.updatedAt }
            NoteSortOrder.CREATED_DESC -> compareByDescending<Note> { it.createdAt }
            NoteSortOrder.CREATED_ASC -> compareBy<Note> { it.createdAt }
            NoteSortOrder.TITLE_ASC -> compareBy<Note, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
            NoteSortOrder.TITLE_DESC -> compareByDescending<Note, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
            NoteSortOrder.COLOR -> compareBy<Note> { it.color.ordinal }.thenByDescending { it.updatedAt }
        }

        fun matchesSecretTrigger(query: String, configuredTrigger: String): Boolean {
            val cleanTrigger = configuredTrigger.trim()
            if (cleanTrigger.isEmpty()) return false
            return query.trim().equals(cleanTrigger, ignoreCase = true)
        }

        fun factory(
            context: Context,
            notesRepository: NotesRepository,
            prefsRepository: PreferencesRepository,
            syncOrchestrator: SyncOrchestrator,
            backupManager: BackupManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NotesViewModel(
                    context.applicationContext,
                    notesRepository,
                    prefsRepository,
                    syncOrchestrator,
                    backupManager
                ) as T
            }
        }
    }
}
