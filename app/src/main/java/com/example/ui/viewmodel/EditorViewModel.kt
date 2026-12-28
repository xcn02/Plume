package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.BuiltInTemplates
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.Note
import com.example.data.model.NoteAttachment
import com.example.data.model.NoteColor
import com.example.data.model.NoteRevision
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.model.PinnedExternalFile
import com.example.data.model.SyncStatus
import com.example.data.repository.NotesRepository
import com.example.data.sync.BackupManager
import com.example.data.sync.NoteExportFormat
import com.example.ui.components.InlineNoteMediaHelper
import com.example.ui.components.RichSpanEngine
import com.example.ui.components.RichTextCodec
import com.example.ui.components.RichTextStyleState
import com.example.widget.PlumeWidgetUpdater
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface EditorUiState {
    data object Loading : EditorUiState
    data class Ready(
        val note: Note,
        val isPreviewMode: Boolean = false,
        val isChecklistMode: Boolean = false,
        val hasVaultPassword: Boolean = false,
        val isVaultUnlocked: Boolean = false,
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
        val revisions: List<NoteRevision> = emptyList(),
        val statusMessage: String? = null,
        val externalFileUri: String? = null,
        val externalFileName: String? = null,
        val isExternalWriteProtected: Boolean = false,
        val isExternalKeptOpen: Boolean = false
    ) : EditorUiState {
        val isExternalFile: Boolean get() = externalFileUri != null
    }
    data class Error(val message: String) : EditorUiState
}

private data class EditorSnapshot(
    val content: String,
    val formattingJson: String,
    val type: NoteType? = null
)

class EditorViewModel(
    private val appContext: Context,
    private val notesRepository: NotesRepository,
    private val backupManager: BackupManager,
    private val prefsRepository: PreferencesRepository,
    private val imageAttachmentManager: ImageAttachmentManager = ImageAttachmentManager(appContext)
) : ViewModel() {

    private val _uiState = MutableStateFlow<EditorUiState>(EditorUiState.Loading)
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var autosaveJob: Job? = null
    private var revisionsJob: Job? = null

    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()
    private var lastSnapshotTimeMs: Long = 0L
    private var hasManualColorOverride: Boolean = false
    private var externalWriteWarningShown: Boolean = false

    fun loadExternalFile(uriString: String) {
        viewModelScope.launch {
            _uiState.value = EditorUiState.Loading
            externalWriteWarningShown = false
            val res = backupManager.readExternalTextFile(Uri.parse(uriString))
            res.onSuccess { payload ->
                undoStack.clear()
                redoStack.clear()
                lastSnapshotTimeMs = 0L
                hasManualColorOverride = true
                val now = System.currentTimeMillis()
                val note = Note(
                    id = "ext_${uriString.hashCode()}",
                    title = payload.displayName.substringBeforeLast('.').ifBlank { payload.displayName },
                    content = payload.content,
                    type = payload.noteType,
                    color = NoteColor.PAPER,
                    tags = emptyList(),
                    isPinned = false,
                    isVaulted = false,
                    isDeleted = false,
                    createdAt = now,
                    updatedAt = now,
                    remoteFilename = payload.displayName,
                    remoteEtag = null,
                    syncStatus = SyncStatus.SYNCED
                )
                val isKept = prefsRepository.uiPreferences.first()
                    .pinnedExternalFiles
                    .any { it.uriString == payload.uriString }
                _uiState.value = EditorUiState.Ready(
                    note = note,
                    isPreviewMode = false,
                    hasVaultPassword = false,
                    isVaultUnlocked = false,
                    externalFileUri = payload.uriString,
                    externalFileName = payload.displayName,
                    isExternalWriteProtected = !payload.isWritable,
                    isExternalKeptOpen = isKept
                )
            }.onFailure { err ->
                _uiState.value = EditorUiState.Error(err.message ?: "Impossible d'ouvrir ce fichier")
            }
        }
    }

    fun loadNote(
        noteId: String?,
        initialType: NoteType,
        initialVaulted: Boolean,
        initialChecklist: Boolean = false,
        templateId: String? = null
    ) {
        viewModelScope.launch {
            val hasPwd = notesRepository.hasVaultPassword()
            val unlocked = notesRepository.vaultUnlocked.value
            val prefs = prefsRepository.uiPreferences.first()

            val note = if (noteId != null) {
                notesRepository.getNoteById(noteId)
            } else {
                val now = System.currentTimeMillis()
                val newId = UUID.randomUUID().toString()
                val tpl = templateId?.takeIf { it.isNotBlank() }?.let { id ->
                    BuiltInTemplates.findById(id, prefs.language, prefs.customTemplates)
                }
                if (tpl != null) {
                    val resolvedTitle = BuiltInTemplates.resolvePlaceholders(
                        tpl.titlePattern,
                        now,
                        prefs.language
                    )
                    val resolvedContent = BuiltInTemplates.resolvePlaceholders(
                        tpl.content,
                        now,
                        prefs.language
                    )
                    val resolvedFormatting = if (tpl.type == NoteType.SIMPLE && tpl.formattingJson.isNotBlank()) {
                        val initialSpans = RichTextCodec.decodeSpans(tpl.formattingJson)
                        val adjusted = com.example.ui.components.RichSpanEngine.adjustSpansForTextChange(
                            spans = initialSpans,
                            oldText = tpl.content,
                            newText = resolvedContent,
                            activeStyle = com.example.ui.components.RichTextStyleState()
                        )
                        RichTextCodec.encodeSpans(adjusted)
                    } else {
                        ""
                    }
                    val isVault = initialVaulted && unlocked
                    Note(
                        id = newId,
                        title = resolvedTitle,
                        content = resolvedContent,
                        type = tpl.type,
                        color = tpl.color,
                        tags = tpl.tags,
                        isPinned = false,
                        isVaulted = isVault,
                        isDeleted = false,
                        createdAt = now,
                        updatedAt = now,
                        remoteFilename = NotesRepository.buildRemoteFilename(resolvedTitle, newId, tpl.type, isVault),
                        remoteEtag = null,
                        syncStatus = SyncStatus.PENDING,
                        formattingJson = resolvedFormatting
                    )
                } else {
                    val seedContent = if (initialChecklist) {
                        if (initialType == NoteType.MARKDOWN) "- [ ] " else "☐ "
                    } else {
                        ""
                    }
                    Note(
                        id = newId,
                        title = "",
                        content = seedContent,
                        type = initialType,
                        color = if (initialChecklist) NoteColor.SAGE else NoteColor.PAPER,
                        tags = emptyList(),
                        isPinned = false,
                        isVaulted = initialVaulted && unlocked,
                        isDeleted = false,
                        createdAt = now,
                        updatedAt = now,
                        remoteFilename = NotesRepository.buildRemoteFilename("", newId, initialType, initialVaulted && unlocked),
                        remoteEtag = null,
                        syncStatus = SyncStatus.PENDING
                    )
                }
            }

            if (note == null) {
                _uiState.value = EditorUiState.Error("Note introuvable ou coffre verrouillé")
            } else {
                undoStack.clear()
                redoStack.clear()
                lastSnapshotTimeMs = 0L
                hasManualColorOverride = note.color != NoteColor.PAPER
                val nonBlankLines = note.content.lines().filter { it.isNotBlank() }
                val isPureChecklist = initialChecklist || (
                    nonBlankLines.isNotEmpty() &&
                        nonBlankLines.all { com.example.ui.components.ChecklistHelper.isChecklistLine(it) }
                    )
                _uiState.value = EditorUiState.Ready(
                    note = note,
                    isPreviewMode = false,
                    isChecklistMode = isPureChecklist,
                    hasVaultPassword = hasPwd,
                    isVaultUnlocked = unlocked,
                    canUndo = false,
                    canRedo = false
                )
                observeNoteRevisions(note.id, note.isVaulted)
            }
        }
    }

    private fun observeNoteRevisions(noteId: String, isVaulted: Boolean) {
        revisionsJob?.cancel()
        revisionsJob = viewModelScope.launch {
            notesRepository.observeRevisions(noteId, isVaulted).collect { revs ->
                val current = _uiState.value as? EditorUiState.Ready ?: return@collect
                if (current.note.id == noteId) {
                    _uiState.value = current.copy(revisions = revs)
                }
            }
        }
    }

    fun updateTitle(newTitle: String) {
        updateCurrentNote { it.copy(title = newTitle) }
    }

    fun updateContent(newContent: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        recordUndoSnapshotIfNeeded(current.note, force = false, nextContent = newContent)
        updateCurrentNote { it.copy(content = newContent) }
    }

    fun updateContentAndFormatting(newContent: String, newFormattingJson: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        recordUndoSnapshotIfNeeded(current.note, force = false, nextContent = newContent)
        updateCurrentNote { it.copy(content = newContent, formattingJson = newFormattingJson) }
    }

    fun updateFormattingJson(newFormattingJson: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = current.note.content)
        updateCurrentNote { it.copy(formattingJson = newFormattingJson) }
    }

    private fun recordUndoSnapshotIfNeeded(note: Note, force: Boolean, nextContent: String) {
        val now = System.currentTimeMillis()
        val delta = kotlin.math.abs(nextContent.length - note.content.length)
        val shouldPush = force ||
            undoStack.isEmpty() ||
            (now - lastSnapshotTimeMs >= 900L) ||
            delta >= 8 ||
            nextContent.endsWith('\n') ||
            nextContent.endsWith(' ')
        if (shouldPush) {
            val snap = EditorSnapshot(note.content, note.formattingJson, note.type)
            if (undoStack.lastOrNull() != snap) {
                undoStack.addLast(snap)
                if (undoStack.size > 35) undoStack.removeFirst()
            }
            redoStack.clear()
            lastSnapshotTimeMs = now
        }
    }

    fun undo() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(EditorSnapshot(current.note.content, current.note.formattingJson, current.note.type))
        if (redoStack.size > 35) redoStack.removeFirst()
        _uiState.value = current.copy(
            note = current.note.copy(
                content = prev.content,
                formattingJson = prev.formattingJson,
                type = prev.type ?: current.note.type
            ),
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    fun redo() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(EditorSnapshot(current.note.content, current.note.formattingJson, current.note.type))
        if (undoStack.size > 35) undoStack.removeFirst()
        _uiState.value = current.copy(
            note = current.note.copy(
                content = next.content,
                formattingJson = next.formattingJson,
                type = next.type ?: current.note.type
            ),
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    fun restoreRevision(revision: NoteRevision, statusMessage: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = revision.content)
        _uiState.value = current.copy(
            note = current.note.copy(
                title = revision.title,
                content = revision.content,
                formattingJson = revision.formattingJson
            ),
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            statusMessage = statusMessage
        )
        scheduleAutosave()
    }

    fun setType(newType: NoteType) {
        val current = (_uiState.value as? EditorUiState.Ready) ?: return
        val note = current.note
        if (note.type == newType) return

        recordUndoSnapshotIfNeeded(note, force = true, nextContent = note.content)
        val updatedNote = when {
            note.type == NoteType.MARKDOWN && newType == NoteType.SIMPLE -> {
                val (cleanText, richSpans) = RichTextCodec.markdownToSimpleRich(note.content)
                note.copy(
                    type = NoteType.SIMPLE,
                    content = cleanText,
                    formattingJson = RichTextCodec.encodeSpans(richSpans)
                )
            }
            note.type == NoteType.SIMPLE && newType == NoteType.MARKDOWN -> {
                val spans = RichTextCodec.decodeSpans(note.formattingJson)
                val mdText = RichTextCodec.simpleRichToMarkdown(note.content, spans)
                note.copy(
                    type = NoteType.MARKDOWN,
                    content = mdText,
                    formattingJson = ""
                )
            }
            else -> note.copy(type = newType)
        }
        _uiState.value = current.copy(
            note = updatedNote,
            isPreviewMode = if (newType == NoteType.SIMPLE) false else current.isPreviewMode,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    fun setColor(color: NoteColor) {
        hasManualColorOverride = true
        updateCurrentNote { it.copy(color = color) }
    }

    fun applySmartAutoColorIfEligible(enabled: Boolean) {
        if (!enabled || hasManualColorOverride) return
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.note.color != NoteColor.PAPER) return
        val suggested = com.example.ui.components.SmartColorAdvisor.suggestColor(current.note) ?: return
        updateCurrentNote { it.copy(color = suggested) }
    }

    fun setFontStyleOverride(style: EditorFontStyle?) {
        updateCurrentNote { it.copy(fontStyleOverride = style) }
    }

    fun setFontSizeOverride(size: EditorFontSize?) {
        updateCurrentNote { it.copy(fontSizeOverride = size) }
    }

    fun toggleReadOnly() {
        updateCurrentNote { it.copy(isReadOnly = !it.isReadOnly) }
    }

    fun togglePin() {
        updateCurrentNote { it.copy(isPinned = !it.isPinned) }
    }

    fun toggleArchive(archivedMsg: String, unarchivedMsg: String, onDone: () -> Unit = {}) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.isExternalFile) return
        val nextArchived = !current.note.isArchived
        viewModelScope.launch {
            saveImmediately()
            notesRepository.setNoteArchived(current.note.id, nextArchived)
            val updated = current.note.copy(
                isArchived = nextArchived,
                isPinned = if (nextArchived) false else current.note.isPinned,
                updatedAt = System.currentTimeMillis()
            )
            _uiState.value = current.copy(
                note = updated,
                statusMessage = if (nextArchived) archivedMsg else unarchivedMsg
            )
            PlumeWidgetUpdater.refreshAll(appContext)
            onDone()
        }
    }

    fun addTag(rawTag: String) {
        val cleaned = rawTag.trim().removePrefix("#").replace(",", "")
        if (cleaned.isEmpty()) return
        updateCurrentNote { note ->
            if (note.tags.contains(cleaned)) note else note.copy(tags = note.tags + cleaned)
        }
    }

    fun removeTag(tag: String) {
        updateCurrentNote { note ->
            note.copy(tags = note.tags.filterNot { it == tag })
        }
    }

    fun togglePreviewMode() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        _uiState.value = current.copy(isPreviewMode = !current.isPreviewMode)
    }

    fun toggleChecklistMode() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val nextChecklistMode = !current.isChecklistMode
        if (nextChecklistMode) {
            val converted = com.example.ui.components.ChecklistHelper.ensureChecklistContent(
                content = current.note.content,
                noteType = current.note.type
            )
            if (converted != current.note.content) {
                recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = converted)
            }
            val updatedNote = if (converted != current.note.content) {
                current.note.copy(content = converted)
            } else {
                current.note
            }
            _uiState.value = current.copy(
                note = updatedNote,
                isChecklistMode = true,
                isPreviewMode = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
            if (converted != current.note.content) {
                scheduleAutosave()
            }
        } else {
            _uiState.value = current.copy(isChecklistMode = false)
        }
    }

    fun toggleCheckboxAtLine(lineIndex: Int) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val lines = current.note.content.lines().toMutableList()
        if (lineIndex !in lines.indices) return
        val line = lines[lineIndex]
        lines[lineIndex] = when {
            line.trimStart().startsWith("- [ ] ") -> line.replaceFirst("- [ ] ", "- [x] ")
            line.trimStart().startsWith("- [x] ", ignoreCase = true) ->
                line.replaceFirst("- [x] ", "- [ ] ", ignoreCase = true)
            line.trimStart().startsWith("☐ ") -> line.replaceFirst("☐ ", "☑ ")
            line.trimStart().startsWith("☑ ") -> line.replaceFirst("☑ ", "☐ ")
            else -> line
        }
        updateContent(lines.joinToString("\n"))
    }

    fun moveToOrFromVault(moveToVault: Boolean, onRequiresUnlock: () -> Unit) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (!notesRepository.vaultUnlocked.value) {
            onRequiresUnlock()
            return
        }
        viewModelScope.launch {
            saveImmediately()
            val ok = notesRepository.moveNoteVaultState(current.note.id, moveToVault)
            if (ok) {
                val refreshed = notesRepository.getNoteById(current.note.id) ?: current.note.copy(isVaulted = moveToVault)
                _uiState.value = current.copy(
                    note = refreshed,
                    statusMessage = if (moveToVault) "Déplacée dans le coffre" else "Sortie du coffre"
                )
                observeNoteRevisions(refreshed.id, refreshed.isVaulted)
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun deleteNote(onDeleted: () -> Unit) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            autosaveJob?.cancel()
            notesRepository.softDeleteNote(current.note.id)
            PlumeWidgetUpdater.refreshAll(appContext)
            onDeleted()
        }
    }

    fun createCameraCaptureTarget(): Pair<File, Uri> =
        imageAttachmentManager.createCameraCaptureTempUri()

    fun addImagesFromUris(
        uris: List<Uri>,
        addedMsg: String,
        errorMsg: String,
        insertAtCursor: Int? = null
    ) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.isExternalFile || current.note.isReadOnly || uris.isEmpty()) return
        viewModelScope.launch {
            val vaultKey = if (current.note.isVaulted) notesRepository.getActiveVaultKey() else null
            if (current.note.isVaulted && vaultKey == null) {
                val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
                _uiState.value = latest.copy(statusMessage = errorMsg)
                return@launch
            }
            val imported = mutableListOf<NoteAttachment>()
            for (uri in uris) {
                imageAttachmentManager.importImageFromUri(uri, vaultKey).onSuccess { att ->
                    imported += att
                }
            }
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            if (imported.isEmpty()) {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            } else {
                val cursor = (insertAtCursor ?: latest.note.content.length).coerceIn(0, latest.note.content.length)
                val (newContent, _) = InlineNoteMediaHelper.insertImageMarkersAtCursor(
                    content = latest.note.content,
                    cursorOffset = cursor,
                    filenames = imported.map { it.filename }
                )
                val newFormattingJson = adjustSimpleFormattingIfNeeded(
                    noteType = latest.note.type,
                    oldContent = latest.note.content,
                    newContent = newContent,
                    formattingJson = latest.note.formattingJson
                )
                val updatedNote = latest.note.copy(
                    content = newContent,
                    formattingJson = newFormattingJson,
                    attachments = latest.note.attachments + imported,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(note = updatedNote, statusMessage = addedMsg)
                runCatching {
                    notesRepository.saveNote(updatedNote)
                    PlumeWidgetUpdater.refreshAll(appContext)
                }
            }
        }
    }

    fun addCapturedPhotoFile(
        file: File,
        addedMsg: String,
        errorMsg: String,
        insertAtCursor: Int? = null
    ) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.isExternalFile || current.note.isReadOnly) return
        viewModelScope.launch {
            val vaultKey = if (current.note.isVaulted) notesRepository.getActiveVaultKey() else null
            if (current.note.isVaulted && vaultKey == null) {
                val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
                _uiState.value = latest.copy(statusMessage = errorMsg)
                return@launch
            }
            val res = imageAttachmentManager.importImageFromFile(file, vaultKey)
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            res.onSuccess { att ->
                val cursor = (insertAtCursor ?: latest.note.content.length).coerceIn(0, latest.note.content.length)
                val (newContent, _) = InlineNoteMediaHelper.insertImageMarkersAtCursor(
                    content = latest.note.content,
                    cursorOffset = cursor,
                    filenames = listOf(att.filename)
                )
                val newFormattingJson = adjustSimpleFormattingIfNeeded(
                    noteType = latest.note.type,
                    oldContent = latest.note.content,
                    newContent = newContent,
                    formattingJson = latest.note.formattingJson
                )
                val updatedNote = latest.note.copy(
                    content = newContent,
                    formattingJson = newFormattingJson,
                    attachments = latest.note.attachments + att,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(note = updatedNote, statusMessage = addedMsg)
                runCatching {
                    notesRepository.saveNote(updatedNote)
                    PlumeWidgetUpdater.refreshAll(appContext)
                }
            }.onFailure {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            }
        }
    }

    fun removeAttachment(attachmentId: String, removedMsg: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.note.isReadOnly) return
        val target = current.note.attachments.firstOrNull { it.id == attachmentId } ?: return
        val cleanedContent = InlineNoteMediaHelper.removeAttachmentMarkers(
            content = current.note.content,
            filename = target.filename
        )
        val newFormattingJson = adjustSimpleFormattingIfNeeded(
            noteType = current.note.type,
            oldContent = current.note.content,
            newContent = cleanedContent,
            formattingJson = current.note.formattingJson
        )
        val updatedNote = current.note.copy(
            content = cleanedContent,
            formattingJson = newFormattingJson,
            attachments = current.note.attachments.filterNot { it.id == attachmentId },
            updatedAt = System.currentTimeMillis()
        )
        _uiState.value = current.copy(note = updatedNote, statusMessage = removedMsg)
        viewModelScope.launch {
            imageAttachmentManager.deleteAttachmentFile(target)
            runCatching {
                notesRepository.saveNote(updatedNote)
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    private fun adjustSimpleFormattingIfNeeded(
        noteType: NoteType,
        oldContent: String,
        newContent: String,
        formattingJson: String
    ): String {
        if (noteType != NoteType.SIMPLE || formattingJson.isBlank() || oldContent == newContent) {
            return formattingJson
        }
        val adjusted = RichSpanEngine.adjustSpansForTextChange(
            spans = RichTextCodec.decodeSpans(formattingJson),
            oldText = oldContent,
            newText = newContent,
            activeStyle = RichTextStyleState()
        )
        return RichTextCodec.encodeSpans(adjusted)
    }

    fun resizeAttachment(attachmentId: String, widthPercent: Int) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.note.isReadOnly) return
        val clamped = widthPercent.coerceIn(25, 100)
        var changed = false
        val updatedList = current.note.attachments.map { att ->
            if (att.id == attachmentId && att.displayWidthPercent != clamped) {
                changed = true
                att.copy(displayWidthPercent = clamped)
            } else {
                att
            }
        }
        if (!changed) return
        updateCurrentNote { it.copy(attachments = updatedList) }
    }

    fun insertNewlineAtOffset(offset: Int) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.note.isReadOnly) return
        val pos = offset.coerceIn(0, current.note.content.length)
        val newContent = current.note.content.substring(0, pos) + "\n" + current.note.content.substring(pos)
        val newFmt = adjustSimpleFormattingIfNeeded(
            noteType = current.note.type,
            oldContent = current.note.content,
            newContent = newContent,
            formattingJson = current.note.formattingJson
        )
        recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = newContent)
        _uiState.value = current.copy(
            note = current.note.copy(
                content = newContent,
                formattingJson = newFmt,
                updatedAt = System.currentTimeMillis()
            ),
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    suspend fun prepareShareAttachmentIntent(attachment: NoteAttachment): Intent? {
        val current = _uiState.value as? EditorUiState.Ready ?: return null
        val vaultKey = if (attachment.isEncrypted || current.note.isVaulted) {
            notesRepository.getActiveVaultKey()
        } else {
            null
        }
        return imageAttachmentManager.createShareImageIntent(attachment, vaultKey)
    }

    suspend fun prepareShareNoteIntent(): Intent? = prepareShareExportIntent(NoteExportFormat.MARKDOWN)

    suspend fun prepareShareIntent(): Intent? {
        val current = _uiState.value as? EditorUiState.Ready ?: return null
        saveImmediately()
        return backupManager.createShareNoteIntent(current.note)
    }

    suspend fun prepareSharePdfIntent(): Intent? {
        val current = _uiState.value as? EditorUiState.Ready ?: return null
        saveImmediately()
        return backupManager.createSharePdfIntent(current.note)
    }

    suspend fun prepareShareExportIntent(format: NoteExportFormat): Intent? {
        val current = _uiState.value as? EditorUiState.Ready ?: return null
        saveImmediately()
        val vaultKey = if (current.note.isVaulted) notesRepository.getActiveVaultKey() else null
        return backupManager.createShareExportIntent(current.note, format, vaultKey)
    }

    fun exportNoteToUri(
        destUri: Uri,
        format: NoteExportFormat,
        successMsg: String,
        errorMsg: String
    ) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            saveImmediately()
            val vaultKey = if (current.note.isVaulted) notesRepository.getActiveVaultKey() else null
            val res = backupManager.exportNoteToUri(current.note, destUri, format, vaultKey)
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            _uiState.value = latest.copy(
                statusMessage = if (res.isSuccess) successMsg else errorMsg
            )
        }
    }

    fun saveAsCustomTemplate(template: NoteTemplate, successMsg: String) {
        viewModelScope.launch {
            prefsRepository.saveCustomTemplate(template.copy(isBuiltIn = false))
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            _uiState.value = latest.copy(statusMessage = successMsg)
        }
    }

    fun clearStatusMessage() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        _uiState.value = current.copy(statusMessage = null)
    }

    fun saveNowOnExit() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            saveImmediately()
        }
    }

    private fun updateCurrentNote(transform: (Note) -> Note) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val updated = transform(current.note)
        _uiState.value = current.copy(
            note = updated,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(350)
            saveImmediately()
        }
    }

    fun saveExternalFileCopyToPlume(successMsg: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val newId = UUID.randomUUID().toString()
            val titleGuess = current.note.title.ifBlank {
                current.externalFileName?.substringBeforeLast('.') ?: "Note"
            }
            val copied = current.note.copy(
                id = newId,
                title = titleGuess,
                isVaulted = false,
                isDeleted = false,
                createdAt = now,
                updatedAt = now,
                remoteFilename = NotesRepository.buildRemoteFilename(titleGuess, newId, current.note.type, false),
                syncStatus = SyncStatus.PENDING
            )
            notesRepository.saveNote(copied)
            PlumeWidgetUpdater.refreshAll(appContext)
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            _uiState.value = latest.copy(statusMessage = successMsg)
        }
    }

    fun saveExternalFileAs(destUri: Uri, successMsg: String, errorMsg: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            val res = backupManager.writeExternalTextFile(destUri, current.note.content)
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            if (res.isSuccess) {
                externalWriteWarningShown = false
                val newName = destUri.lastPathSegment?.substringAfterLast('/') ?: latest.externalFileName
                _uiState.value = latest.copy(
                    externalFileUri = destUri.toString(),
                    externalFileName = newName,
                    isExternalWriteProtected = false,
                    statusMessage = successMsg
                )
            } else {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            }
        }
    }

    private suspend fun saveImmediately() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val note = current.note
        if (current.isExternalFile) {
            val uriStr = current.externalFileUri ?: return
            val res = backupManager.writeExternalTextFile(Uri.parse(uriStr), note.content)
            val latest = _uiState.value as? EditorUiState.Ready ?: return
            if (res.isFailure) {
                val warnMsg = if (!externalWriteWarningShown) {
                    externalWriteWarningShown = true
                    "Lecture seule : utilisez Enregistrer sous ou Enregistrer dans Plume"
                } else {
                    latest.statusMessage
                }
                _uiState.value = latest.copy(
                    isExternalWriteProtected = true,
                    statusMessage = warnMsg
                )
            } else if (latest.isExternalWriteProtected) {
                _uiState.value = latest.copy(isExternalWriteProtected = false)
            }
            return
        }
        if (note.title.isBlank() && note.content.isBlank() && note.attachments.isEmpty()) return
        runCatching {
            notesRepository.saveNote(note)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun toggleKeepExternalFileOpen(keptToast: String, removedToast: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val uriStr = current.externalFileUri ?: return
        val name = current.externalFileName ?: current.note.remoteFilename
        viewModelScope.launch {
            if (current.isExternalKeptOpen) {
                prefsRepository.unpinExternalFile(uriStr)
                val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
                _uiState.value = latest.copy(isExternalKeptOpen = false, statusMessage = removedToast)
            } else {
                prefsRepository.pinExternalFile(
                    PinnedExternalFile(
                        uriString = uriStr,
                        displayName = name,
                        noteType = current.note.type,
                        pinnedAt = System.currentTimeMillis()
                    )
                )
                val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
                _uiState.value = latest.copy(isExternalKeptOpen = true, statusMessage = keptToast)
            }
        }
    }

    companion object {
        fun factory(
            context: Context,
            notesRepository: NotesRepository,
            backupManager: BackupManager,
            prefsRepository: PreferencesRepository,
            imageAttachmentManager: ImageAttachmentManager = ImageAttachmentManager(context.applicationContext)
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return EditorViewModel(
                    context.applicationContext,
                    notesRepository,
                    backupManager,
                    prefsRepository,
                    imageAttachmentManager
                ) as T
            }
        }
    }
}
