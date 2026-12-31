package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.AppLanguage
import com.example.data.model.AudioBlock
import com.example.data.model.BlockListStyle
import com.example.data.model.BuiltInTemplates
import com.example.data.model.CalloutBlock
import com.example.data.model.CodeBlock
import com.example.data.model.DrawingBlock
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.HeadingBlock
import com.example.data.model.ImageBlock
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.Note
import com.example.data.model.NoteAttachment
import com.example.data.model.NoteColor
import com.example.data.model.NoteRevision
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.model.PLUME_DOCUMENT_SCHEMA_VERSION
import com.example.data.model.ParagraphBlock
import com.example.data.model.PinnedExternalFile
import com.example.data.model.PlumeBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.QuoteBlock
import com.example.data.model.SyncStatus
import com.example.data.model.TableBlock
import com.example.data.model.TextRun
import com.example.data.repository.NotesRepository
import com.example.data.sync.BackupManager
import com.example.data.sync.NoteExportFormat
import com.example.features.drawing.DrawingCodec
import com.example.features.drawing.DrawingDocument
import com.example.ui.components.BlockDocumentCodec
import com.example.ui.components.ChecklistHelper
import com.example.ui.components.InternalLinkHelper
import com.example.ui.components.SmartColorAdvisor
import com.example.widget.PlumeWidgetUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface EditorUiState {
    data object Loading : EditorUiState
    data class Ready(
        val note: Note,
        val isPreviewMode: Boolean = false,
        val isMarkdownSourceMode: Boolean = false,
        val markdownSourceDraft: String = "",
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
        val isExternalKeptOpen: Boolean = false,
        val targetBlockId: String? = null,
        val targetBlockNonce: Long = 0L,
        val sectionNotFoundNotice: Boolean = false
    ) : EditorUiState {
        val isExternalFile: Boolean get() = externalFileUri != null
    }
    data class Error(val message: String) : EditorUiState
}

private data class EditorSnapshot(
    val content: String,
    val documentJson: String,
    val schemaVersion: Int,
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
    private var parsedMarkdownSourceDraft: String? = null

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
                val doc = BlockDocumentCodec.fromMarkdown(payload.content)
                val docJson = BlockDocumentCodec.encode(doc)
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
                    syncStatus = SyncStatus.SYNCED,
                    documentJson = docJson,
                    schemaVersion = doc.schemaVersion
                )
                val isKept = prefsRepository.uiPreferences.first()
                    .pinnedExternalFiles
                    .any { it.uriString == payload.uriString }
                _uiState.value = EditorUiState.Ready(
                    note = note,
                    isPreviewMode = false,
                    isMarkdownSourceMode = payload.noteType == NoteType.MARKDOWN,
                    markdownSourceDraft = payload.content,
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
        templateId: String? = null,
        initialSectionSlug: String? = null
    ) {
        viewModelScope.launch {
            val hasPwd = notesRepository.hasVaultPassword()
            val unlocked = notesRepository.vaultUnlocked.value
            val prefs = prefsRepository.uiPreferences.first()

            val loadedNote = if (noteId != null) {
                notesRepository.getNoteById(noteId)?.let { existing ->
                    val doc = BlockDocumentCodec.decodeOrFromMarkdown(existing.documentJson, existing.content)
                    if (existing.documentJson.isBlank()) {
                        existing.copy(
                            documentJson = BlockDocumentCodec.encode(doc),
                            schemaVersion = doc.schemaVersion
                        )
                    } else {
                        existing
                    }
                }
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
                    val doc = if (tpl.documentJson.isNotBlank()) {
                        resolveDocumentPlaceholders(
                            BlockDocumentCodec.decode(tpl.documentJson),
                            now,
                            prefs.language
                        )
                    } else {
                        val resolvedContent = BuiltInTemplates.resolvePlaceholders(tpl.content, now, prefs.language)
                        BlockDocumentCodec.fromMarkdown(resolvedContent)
                    }
                    val docJson = BlockDocumentCodec.encode(doc)
                    val resolvedContent = BlockDocumentCodec.toPlainText(doc)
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
                        documentJson = docJson,
                        schemaVersion = doc.schemaVersion
                    )
                } else {
                    val doc = if (initialChecklist) {
                        PlumeDocument(
                            schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION,
                            blocks = listOf(
                                ListBlock(
                                    style = BlockListStyle.CHECKLIST,
                                    items = listOf(ListItemData())
                                )
                            )
                        )
                    } else {
                        PlumeDocument(
                            schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION,
                            blocks = listOf(ParagraphBlock())
                        )
                    }
                    val seedContent = if (initialChecklist) "- [ ] " else ""
                    val docJson = BlockDocumentCodec.encode(doc)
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
                        syncStatus = SyncStatus.PENDING,
                        documentJson = docJson,
                        schemaVersion = doc.schemaVersion
                    )
                }
            }

            if (loadedNote == null) {
                _uiState.value = EditorUiState.Error("Note introuvable ou coffre verrouillé")
            } else {
                undoStack.clear()
                redoStack.clear()
                lastSnapshotTimeMs = 0L
                hasManualColorOverride = loadedNote.color != NoteColor.PAPER

                val doc = BlockDocumentCodec.decodeOrFromMarkdown(loadedNote.documentJson, loadedNote.content)
                val hasTargetSection = !initialSectionSlug.isNullOrBlank()
                val resolvedTargetBlockId = InternalLinkHelper.resolveTargetBlockId(doc, initialSectionSlug)
                val targetMissing = hasTargetSection && resolvedTargetBlockId == null

                val isPureChecklist = !hasTargetSection && (
                    initialChecklist || (
                        doc.blocks.isNotEmpty() &&
                            doc.blocks.all { it is ListBlock && it.style == BlockListStyle.CHECKLIST }
                        )
                    )

                _uiState.value = EditorUiState.Ready(
                    note = loadedNote,
                    isPreviewMode = false,
                    isMarkdownSourceMode = loadedNote.type == NoteType.MARKDOWN && !isPureChecklist && !hasTargetSection,
                    markdownSourceDraft = BlockDocumentCodec.toMarkdown(doc),
                    isChecklistMode = isPureChecklist,
                    hasVaultPassword = hasPwd,
                    isVaultUnlocked = unlocked,
                    canUndo = false,
                    canRedo = false,
                    targetBlockId = resolvedTargetBlockId,
                    targetBlockNonce = if (resolvedTargetBlockId != null) System.currentTimeMillis() else 0L,
                    sectionNotFoundNotice = targetMissing
                )
                observeNoteRevisions(loadedNote.id, loadedNote.isVaulted)
            }
        }
    }

    private fun resolveDocumentPlaceholders(
        doc: PlumeDocument,
        now: Long,
        lang: AppLanguage
    ): PlumeDocument {
        fun resolveRuns(runs: List<TextRun>): List<TextRun> = runs.map { run ->
            run.copy(text = BuiltInTemplates.resolvePlaceholders(run.text, now, lang))
        }
        val nextBlocks = doc.blocks.map { blk ->
            when (blk) {
                is ParagraphBlock -> blk.copy(runs = resolveRuns(blk.runs))
                is HeadingBlock -> blk.copy(runs = resolveRuns(blk.runs))
                is QuoteBlock -> blk.copy(runs = resolveRuns(blk.runs))
                is CalloutBlock -> blk.copy(runs = resolveRuns(blk.runs))
                is CodeBlock -> blk.copy(code = BuiltInTemplates.resolvePlaceholders(blk.code, now, lang))
                is ListBlock -> blk.copy(items = blk.items.map { it.copy(runs = resolveRuns(it.runs)) })
                is TableBlock -> blk.copy(
                    rows = blk.rows.map { row ->
                        row.copy(cells = row.cells.map { cell -> cell.copy(runs = resolveRuns(cell.runs)) })
                    }
                )
                else -> blk
            }
        }
        return doc.copy(blocks = nextBlocks)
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

    fun updateDocument(doc: PlumeDocument, forceSnapshot: Boolean = false) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val nextJson = BlockDocumentCodec.encode(doc)
        val nextPlain = BlockDocumentCodec.toPlainText(doc)
        if (nextJson == current.note.documentJson && nextPlain == current.note.content) return
        recordUndoSnapshotIfNeeded(current.note, force = forceSnapshot, nextContent = nextPlain)
        updateCurrentNote {
            it.copy(
                content = nextPlain,
                documentJson = nextJson,
                schemaVersion = doc.schemaVersion
            )
        }
    }

    fun updateContent(newContent: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val existingDoc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val parsed = BlockDocumentCodec.fromMarkdown(newContent, existingDoc = existingDoc)
        val nextJson = BlockDocumentCodec.encode(parsed)
        val nextPlain = BlockDocumentCodec.toPlainText(parsed)
        recordUndoSnapshotIfNeeded(current.note, force = false, nextContent = nextPlain)
        updateCurrentNote {
            it.copy(
                content = nextPlain,
                documentJson = nextJson,
                schemaVersion = parsed.schemaVersion
            )
        }
    }

    fun toggleMarkdownSourceMode() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val existingDoc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        if (!current.isMarkdownSourceMode) {
            val md = BlockDocumentCodec.toMarkdown(existingDoc)
            parsedMarkdownSourceDraft = md
            _uiState.value = current.copy(
                isMarkdownSourceMode = true,
                isPreviewMode = false,
                isChecklistMode = false,
                markdownSourceDraft = md
            )
        } else {
            if (current.markdownSourceDraft == parsedMarkdownSourceDraft) {
                _uiState.value = current.copy(
                    isMarkdownSourceMode = false,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
                return
            }
            val reparsed = BlockDocumentCodec.fromMarkdown(
                markdown = current.markdownSourceDraft,
                existingDoc = existingDoc,
                attachments = current.note.attachments
            )
            val nextJson = BlockDocumentCodec.encode(reparsed)
            val nextPlain = BlockDocumentCodec.toPlainText(reparsed)
            if (nextPlain != current.note.content) {
                recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = nextPlain)
            }
            parsedMarkdownSourceDraft = current.markdownSourceDraft
            _uiState.value = current.copy(
                note = current.note.copy(
                    content = nextPlain,
                    documentJson = nextJson,
                    schemaVersion = reparsed.schemaVersion
                ),
                isMarkdownSourceMode = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
            scheduleAutosave()
        }
    }

    fun updateMarkdownSourceDraft(draft: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val existingDoc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val reparsed = BlockDocumentCodec.fromMarkdown(
            markdown = draft,
            existingDoc = existingDoc,
            attachments = current.note.attachments
        )
        val nextJson = BlockDocumentCodec.encode(reparsed)
        val nextPlain = BlockDocumentCodec.toPlainText(reparsed)
        recordUndoSnapshotIfNeeded(current.note, force = false, nextContent = nextPlain)
        parsedMarkdownSourceDraft = draft
        _uiState.value = current.copy(
            note = current.note.copy(
                content = nextPlain,
                documentJson = nextJson,
                schemaVersion = reparsed.schemaVersion
            ),
            markdownSourceDraft = draft,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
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
            val snap = EditorSnapshot(note.content, note.documentJson, note.schemaVersion, note.type)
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
        redoStack.addLast(
            EditorSnapshot(current.note.content, current.note.documentJson, current.note.schemaVersion, current.note.type)
        )
        if (redoStack.size > 35) redoStack.removeFirst()
        val restoredNote = current.note.copy(
            content = prev.content,
            documentJson = prev.documentJson,
            schemaVersion = prev.schemaVersion,
            type = prev.type ?: current.note.type
        )
        val draft = if (current.isMarkdownSourceMode) {
            BlockDocumentCodec.toMarkdown(BlockDocumentCodec.decodeOrFromMarkdown(prev.documentJson, prev.content))
        } else current.markdownSourceDraft
        _uiState.value = current.copy(
            note = restoredNote,
            markdownSourceDraft = draft,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    fun redo() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(
            EditorSnapshot(current.note.content, current.note.documentJson, current.note.schemaVersion, current.note.type)
        )
        if (undoStack.size > 35) undoStack.removeFirst()
        val restoredNote = current.note.copy(
            content = next.content,
            documentJson = next.documentJson,
            schemaVersion = next.schemaVersion,
            type = next.type ?: current.note.type
        )
        val draft = if (current.isMarkdownSourceMode) {
            BlockDocumentCodec.toMarkdown(BlockDocumentCodec.decodeOrFromMarkdown(next.documentJson, next.content))
        } else current.markdownSourceDraft
        _uiState.value = current.copy(
            note = restoredNote,
            markdownSourceDraft = draft,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        scheduleAutosave()
    }

    fun restoreRevision(revision: NoteRevision, statusMessage: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val restoredDoc = BlockDocumentCodec.decodeOrFromMarkdown(revision.documentJson, revision.content)
        val restoredJson = BlockDocumentCodec.encode(restoredDoc)
        val restoredContent = BlockDocumentCodec.toPlainText(restoredDoc)
        recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = restoredContent)
        _uiState.value = current.copy(
            note = current.note.copy(
                title = revision.title,
                content = restoredContent,
                documentJson = restoredJson,
                schemaVersion = restoredDoc.schemaVersion
            ),
            markdownSourceDraft = if (current.isMarkdownSourceMode) {
                BlockDocumentCodec.toMarkdown(restoredDoc)
            } else current.markdownSourceDraft,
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
        _uiState.value = current.copy(
            note = note.copy(type = newType),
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
        val suggested = SmartColorAdvisor.suggestColor(current.note) ?: return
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
        _uiState.value = current.copy(
            isPreviewMode = !current.isPreviewMode
        )
    }

    fun jumpToSection(targetIdOrSlug: String, missingMsg: String? = null) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (targetIdOrSlug.isBlank()) return
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val resolved = InternalLinkHelper.resolveTargetBlockId(doc, targetIdOrSlug)
        if (resolved == null) {
            _uiState.value = current.copy(
                statusMessage = missingMsg ?: current.statusMessage,
                sectionNotFoundNotice = missingMsg == null
            )
            return
        }
        _uiState.value = current.copy(
            isChecklistMode = false,
            isMarkdownSourceMode = false,
            targetBlockId = resolved,
            targetBlockNonce = System.currentTimeMillis(),
            sectionNotFoundNotice = false
        )
    }

    fun clearSectionNotFoundNotice() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.sectionNotFoundNotice) {
            _uiState.value = current.copy(sectionNotFoundNotice = false)
        }
    }

    fun toggleChecklistMode() {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val nextChecklistMode = !current.isChecklistMode
        if (nextChecklistMode) {
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
            val hasChecklist = doc.blocks.any { it is ListBlock && it.style == BlockListStyle.CHECKLIST }
            if (!hasChecklist) {
                val md = BlockDocumentCodec.toMarkdown(doc)
                val converted = ChecklistHelper.ensureChecklistContent(md, NoteType.MARKDOWN)
                val nextDoc = BlockDocumentCodec.fromMarkdown(converted, existingDoc = doc)
                val nextJson = BlockDocumentCodec.encode(nextDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(nextDoc)
                recordUndoSnapshotIfNeeded(current.note, force = true, nextContent = nextPlain)
                _uiState.value = current.copy(
                    note = current.note.copy(
                        content = nextPlain,
                        documentJson = nextJson,
                        schemaVersion = nextDoc.schemaVersion
                    ),
                    isChecklistMode = true,
                    isPreviewMode = false,
                    isMarkdownSourceMode = false,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
                scheduleAutosave()
                return
            }
            _uiState.value = current.copy(
                isChecklistMode = true,
                isPreviewMode = false,
                isMarkdownSourceMode = false
            )
        } else {
            _uiState.value = current.copy(isChecklistMode = false)
        }
    }

    fun toggleChecklistItem(blockId: String, itemId: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val nextBlocks = doc.blocks.map { blk ->
            if (blk is ListBlock && blk.id == blockId) {
                blk.copy(items = blk.items.map { item ->
                    if (item.id == itemId) item.copy(checked = !item.checked) else item
                })
            } else blk
        }
        updateDocument(doc.copy(blocks = nextBlocks), forceSnapshot = true)
    }

    fun toggleCheckboxAtLine(lineIndex: Int) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val md = BlockDocumentCodec.toMarkdown(doc)
        val lines = md.lines().toMutableList()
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
        val nextDoc = BlockDocumentCodec.fromMarkdown(lines.joinToString("\n"), existingDoc = doc)
        updateDocument(nextDoc, forceSnapshot = true)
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
        insertAfterBlockId: String? = null,
        insertCursorOffset: Int? = null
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
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(latest.note.documentJson, latest.note.content)
                val newBlocks = imported.map { att ->
                    ImageBlock(
                        attachmentId = att.id,
                        filename = att.filename,
                        displayWidthPercent = att.displayWidthPercent
                    )
                }
                val updatedDoc = insertBlocksInDoc(doc, newBlocks, insertAfterBlockId, insertCursorOffset)
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                val updatedNote = latest.note.copy(
                    content = nextPlain,
                    documentJson = nextJson,
                    schemaVersion = updatedDoc.schemaVersion,
                    attachments = latest.note.attachments + imported,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(
                    note = updatedNote,
                    markdownSourceDraft = if (latest.isMarkdownSourceMode) {
                        BlockDocumentCodec.toMarkdown(updatedDoc)
                    } else latest.markdownSourceDraft,
                    statusMessage = addedMsg
                )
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
        insertAfterBlockId: String? = null,
        insertCursorOffset: Int? = null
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
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(latest.note.documentJson, latest.note.content)
                val imgBlock = ImageBlock(
                    attachmentId = att.id,
                    filename = att.filename,
                    displayWidthPercent = att.displayWidthPercent
                )
                val updatedDoc = insertBlocksInDoc(doc, listOf(imgBlock), insertAfterBlockId, insertCursorOffset)
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                val updatedNote = latest.note.copy(
                    content = nextPlain,
                    documentJson = nextJson,
                    schemaVersion = updatedDoc.schemaVersion,
                    attachments = latest.note.attachments + att,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(
                    note = updatedNote,
                    markdownSourceDraft = if (latest.isMarkdownSourceMode) {
                        BlockDocumentCodec.toMarkdown(updatedDoc)
                    } else latest.markdownSourceDraft,
                    statusMessage = addedMsg
                )
                runCatching {
                    notesRepository.saveNote(updatedNote)
                    PlumeWidgetUpdater.refreshAll(appContext)
                }
            }.onFailure {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            }
        }
    }

    fun addAudioFromUri(
        uri: Uri,
        addedMsg: String,
        errorMsg: String,
        insertAfterBlockId: String? = null,
        insertCursorOffset: Int? = null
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
            val res = imageAttachmentManager.importAudioFromUri(uri, vaultKey)
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            res.onSuccess { att ->
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(latest.note.documentJson, latest.note.content)
                val audioBlock = AudioBlock(
                    attachmentId = att.id,
                    filename = att.filename,
                    title = att.filename.substringBeforeLast('.').ifBlank { att.filename },
                    durationMs = att.durationMs
                )
                val updatedDoc = insertBlocksInDoc(doc, listOf(audioBlock), insertAfterBlockId, insertCursorOffset)
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                val updatedNote = latest.note.copy(
                    content = nextPlain,
                    documentJson = nextJson,
                    schemaVersion = updatedDoc.schemaVersion,
                    attachments = latest.note.attachments + att,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(
                    note = updatedNote,
                    markdownSourceDraft = if (latest.isMarkdownSourceMode) {
                        BlockDocumentCodec.toMarkdown(updatedDoc)
                    } else latest.markdownSourceDraft,
                    statusMessage = addedMsg
                )
                runCatching {
                    notesRepository.saveNote(updatedNote)
                    PlumeWidgetUpdater.refreshAll(appContext)
                }
            }.onFailure {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            }
        }
    }

    fun addRecordedAudioFile(
        file: File,
        durationMs: Long,
        addedMsg: String,
        errorMsg: String,
        insertAfterBlockId: String? = null,
        insertCursorOffset: Int? = null
    ) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.isExternalFile || current.note.isReadOnly) {
            runCatching { file.delete() }
            return
        }
        viewModelScope.launch {
            val vaultKey = if (current.note.isVaulted) notesRepository.getActiveVaultKey() else null
            if (current.note.isVaulted && vaultKey == null) {
                runCatching { file.delete() }
                val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
                _uiState.value = latest.copy(statusMessage = errorMsg)
                return@launch
            }
            val res = imageAttachmentManager.importRecordedAudioFile(file, durationMs, vaultKey)
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            res.onSuccess { att ->
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(latest.note.documentJson, latest.note.content)
                val audioBlock = AudioBlock(
                    attachmentId = att.id,
                    filename = att.filename,
                    title = att.filename.substringBeforeLast('.').ifBlank { att.filename },
                    durationMs = att.durationMs
                )
                val updatedDoc = insertBlocksInDoc(doc, listOf(audioBlock), insertAfterBlockId, insertCursorOffset)
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                val updatedNote = latest.note.copy(
                    content = nextPlain,
                    documentJson = nextJson,
                    schemaVersion = updatedDoc.schemaVersion,
                    attachments = latest.note.attachments + att,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(
                    note = updatedNote,
                    markdownSourceDraft = if (latest.isMarkdownSourceMode) {
                        BlockDocumentCodec.toMarkdown(updatedDoc)
                    } else latest.markdownSourceDraft,
                    statusMessage = addedMsg
                )
                runCatching {
                    notesRepository.saveNote(updatedNote)
                    PlumeWidgetUpdater.refreshAll(appContext)
                }
            }.onFailure {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            }
        }
    }

    suspend fun loadDrawingDocument(attachmentId: String): DrawingDocument? {
        val current = _uiState.value as? EditorUiState.Ready ?: return null
        val att = current.note.attachments.firstOrNull { it.id == attachmentId } ?: return null
        val vaultKey = if (att.isEncrypted || current.note.isVaulted) {
            notesRepository.getActiveVaultKey()
        } else {
            null
        }
        val raw = imageAttachmentManager.loadDrawingJson(att, vaultKey) ?: return null
        return DrawingCodec.decode(raw)
    }

    fun addOrUpdateDrawing(
        existingBlockId: String?,
        existingAttachmentId: String?,
        drawingDocument: DrawingDocument,
        previewPngBytes: ByteArray,
        addedMsg: String,
        savedMsg: String,
        errorMsg: String,
        insertAfterBlockId: String? = null,
        insertCursorOffset: Int? = null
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
            val existingAtt = existingAttachmentId?.let { id ->
                current.note.attachments.firstOrNull { it.id == id }
            }
            val drawingJson = DrawingCodec.encode(drawingDocument)
            val res = imageAttachmentManager.saveDrawing(
                drawingJson = drawingJson,
                previewPngBytes = previewPngBytes,
                width = drawingDocument.width,
                height = drawingDocument.height,
                existingAttachment = existingAtt,
                vaultKey = vaultKey
            )
            val latest = _uiState.value as? EditorUiState.Ready ?: return@launch
            res.onSuccess { att ->
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(latest.note.documentJson, latest.note.content)
                val updatedDoc = if (existingBlockId != null && doc.blocks.any { it.id == existingBlockId && it is DrawingBlock }) {
                    val nextBlocks = doc.blocks.map { blk ->
                        if (blk is DrawingBlock && blk.id == existingBlockId) {
                            blk.copy(
                                attachmentId = att.id,
                                previewFilename = att.filename,
                                drawingFilename = att.companionFilename,
                                width = att.width,
                                height = att.height
                            )
                        } else {
                            blk
                        }
                    }
                    doc.copy(blocks = nextBlocks)
                } else {
                    val drawBlock = DrawingBlock(
                        attachmentId = att.id,
                        previewFilename = att.filename,
                        drawingFilename = att.companionFilename,
                        width = att.width,
                        height = att.height
                    )
                    insertBlocksInDoc(doc, listOf(drawBlock), insertAfterBlockId, insertCursorOffset)
                }
                val updatedAttachments = if (existingAtt != null) {
                    latest.note.attachments.map { if (it.id == existingAtt.id) att else it }
                } else {
                    latest.note.attachments + att
                }
                val nextJson = BlockDocumentCodec.encode(updatedDoc)
                val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)
                val updatedNote = latest.note.copy(
                    content = nextPlain,
                    documentJson = nextJson,
                    schemaVersion = updatedDoc.schemaVersion,
                    attachments = updatedAttachments,
                    updatedAt = System.currentTimeMillis()
                )
                _uiState.value = latest.copy(
                    note = updatedNote,
                    markdownSourceDraft = if (latest.isMarkdownSourceMode) {
                        BlockDocumentCodec.toMarkdown(updatedDoc)
                    } else latest.markdownSourceDraft,
                    statusMessage = if (existingAtt != null || existingBlockId != null) savedMsg else addedMsg
                )
                runCatching {
                    notesRepository.saveNote(updatedNote)
                    PlumeWidgetUpdater.refreshAll(appContext)
                }
            }.onFailure {
                _uiState.value = latest.copy(statusMessage = errorMsg)
            }
        }
    }

    private fun insertBlocksInDoc(
        doc: PlumeDocument,
        newBlocks: List<PlumeBlock>,
        insertAfterBlockId: String?,
        insertCursorOffset: Int? = null
    ): PlumeDocument {
        val mutable = doc.blocks.toMutableList()
        val idx = if (insertAfterBlockId != null) mutable.indexOfFirst { it.id == insertAfterBlockId } else -1
        if (idx >= 0) {
            val cur = mutable[idx]
            if (cur is ParagraphBlock) {
                val plain = BlockDocumentCodec.runsPlainText(cur.runs)
                if (plain.isBlank()) {
                    mutable.removeAt(idx)
                    mutable.addAll(idx, newBlocks)
                } else if (insertCursorOffset != null && insertCursorOffset in 0..plain.length) {
                    val (beforeRaw, afterRaw) = BlockDocumentCodec.splitRunsAtOffset(cur.runs, insertCursorOffset)
                    val beforeTrim = if (insertCursorOffset > 0 && BlockDocumentCodec.runsPlainText(beforeRaw).endsWith('\n')) {
                        BlockDocumentCodec.splitRunsAtOffset(beforeRaw, BlockDocumentCodec.runsPlainText(beforeRaw).length - 1).first
                    } else {
                        beforeRaw
                    }
                    val afterTrim = if (BlockDocumentCodec.runsPlainText(afterRaw).startsWith('\n')) {
                        BlockDocumentCodec.splitRunsAtOffset(afterRaw, 1).second
                    } else {
                        afterRaw
                    }
                    val replacements = mutableListOf<PlumeBlock>()
                    if (BlockDocumentCodec.runsPlainText(beforeTrim).isNotEmpty()) {
                        replacements.add(ParagraphBlock(id = cur.id, runs = beforeTrim, indent = cur.indent))
                    }
                    replacements.addAll(newBlocks)
                    if (BlockDocumentCodec.runsPlainText(afterTrim).isNotEmpty()) {
                        replacements.add(ParagraphBlock(runs = afterTrim, indent = cur.indent))
                    }
                    mutable.removeAt(idx)
                    mutable.addAll(idx, replacements)
                } else {
                    mutable.addAll(idx + 1, newBlocks)
                }
            } else {
                mutable.addAll(idx + 1, newBlocks)
            }
        } else {
            mutable.addAll(newBlocks)
        }
        return doc.copy(blocks = mutable)
    }

    fun removeAttachment(attachmentId: String, removedMsg: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.note.isReadOnly) return
        val target = current.note.attachments.firstOrNull { it.id == attachmentId } ?: return
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val filteredBlocks = doc.blocks.filterNot { blk ->
            (blk is ImageBlock && (blk.attachmentId == target.id || blk.filename == target.filename)) ||
                (blk is AudioBlock && (blk.attachmentId == target.id || blk.filename == target.filename)) ||
                (blk is DrawingBlock && (blk.attachmentId == target.id || blk.previewFilename == target.filename))
        }.ifEmpty { listOf(ParagraphBlock()) }
        val updatedDoc = doc.copy(blocks = filteredBlocks)
        val nextJson = BlockDocumentCodec.encode(updatedDoc)
        val nextPlain = BlockDocumentCodec.toPlainText(updatedDoc)

        val updatedNote = current.note.copy(
            content = nextPlain,
            documentJson = nextJson,
            schemaVersion = updatedDoc.schemaVersion,
            attachments = current.note.attachments.filterNot { it.id == attachmentId },
            updatedAt = System.currentTimeMillis()
        )
        _uiState.value = current.copy(
            note = updatedNote,
            markdownSourceDraft = if (current.isMarkdownSourceMode) {
                BlockDocumentCodec.toMarkdown(updatedDoc)
            } else current.markdownSourceDraft,
            statusMessage = removedMsg
        )
        viewModelScope.launch {
            imageAttachmentManager.deleteAttachmentFile(target)
            runCatching {
                notesRepository.saveNote(updatedNote)
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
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
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(current.note.documentJson, current.note.content)
        val updatedBlocks = doc.blocks.map { blk ->
            if (blk is ImageBlock && blk.attachmentId == attachmentId && blk.displayWidthPercent != clamped) {
                changed = true
                blk.copy(displayWidthPercent = clamped)
            } else blk
        }
        if (!changed) return
        val nextDoc = doc.copy(blocks = updatedBlocks)
        updateCurrentNote {
            it.copy(
                attachments = updatedList,
                documentJson = BlockDocumentCodec.encode(nextDoc),
                schemaVersion = nextDoc.schemaVersion
            )
        }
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

    fun setNoteReminder(timestamp: Long?, setMsg: String = "", clearedMsg: String = "") {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        if (current.isExternalFile || current.note.isVaulted) return
        val updated = current.note.copy(
            reminderAt = timestamp,
            reminderNotifiedAt = null,
            updatedAt = System.currentTimeMillis()
        )
        _uiState.value = current.copy(
            note = updated,
            statusMessage = if (timestamp != null) setMsg.ifBlank { null } else clearedMsg.ifBlank { null }
        )
        viewModelScope.launch {
            if (timestamp != null) {
                com.example.features.tasks.ReminderScheduler.scheduleNoteReminder(
                    appContext,
                    updated.id,
                    updated.title,
                    timestamp
                )
            } else {
                com.example.features.tasks.ReminderScheduler.cancelNoteReminder(appContext, updated.id)
            }
            runCatching {
                notesRepository.saveNote(updated)
                PlumeWidgetUpdater.refreshAll(appContext)
            }
        }
    }

    fun saveNowOnExit() {
        autosaveJob?.cancel()
        val current = _uiState.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            if (!current.isExternalFile && !current.note.isVaulted) {
                val note = current.note
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
                val hasStructuredContent = doc.blocks.any { blk ->
                    when (blk) {
                        is ParagraphBlock -> BlockDocumentCodec.runsPlainText(blk.runs).isNotBlank()
                        is HeadingBlock -> BlockDocumentCodec.runsPlainText(blk.runs).isNotBlank()
                        is ListBlock -> blk.items.any { BlockDocumentCodec.runsPlainText(it.runs).isNotBlank() }
                        else -> true
                    }
                }
                val isEmpty = note.title.isBlank() &&
                    note.content.isBlank() &&
                    !hasStructuredContent &&
                    note.attachments.isEmpty() &&
                    note.reminderAt == null
                if (isEmpty) {
                    runCatching { notesRepository.hardDeleteNote(note.id) }
                    return@launch
                }
            }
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

    private fun serializeExternalNoteText(state: EditorUiState.Ready): String {
        if (state.isMarkdownSourceMode) return state.markdownSourceDraft
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(state.note.documentJson, state.note.content)
        return if (state.note.type == NoteType.MARKDOWN) {
            BlockDocumentCodec.toMarkdown(doc)
        } else {
            BlockDocumentCodec.toPlainText(doc)
        }
    }

    fun saveExternalFileAs(destUri: Uri, successMsg: String, errorMsg: String) {
        val current = _uiState.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            val text = serializeExternalNoteText(current)
            val res = backupManager.writeExternalTextFile(destUri, text)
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
            val text = serializeExternalNoteText(current)
            val res = backupManager.writeExternalTextFile(Uri.parse(uriStr), text)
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
        val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
        val hasStructuredContent = doc.blocks.any { blk ->
            when (blk) {
                is ParagraphBlock -> BlockDocumentCodec.runsPlainText(blk.runs).isNotBlank()
                is HeadingBlock -> BlockDocumentCodec.runsPlainText(blk.runs).isNotBlank()
                is ListBlock -> blk.items.any { BlockDocumentCodec.runsPlainText(it.runs).isNotBlank() }
                else -> true
            }
        }
        if (note.title.isBlank() && note.content.isBlank() && !hasStructuredContent && note.attachments.isEmpty()) return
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
