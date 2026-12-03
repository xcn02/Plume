package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppUiPreferences
import com.example.data.local.PreferencesRepository
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteType
import com.example.data.model.SyncSettings
import com.example.data.repository.NotesRepository
import com.example.data.sync.SyncOrchestrator
import com.example.data.sync.SyncState
import com.example.widget.PlumeWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class NoteFilterType { ALL, SIMPLE, MARKDOWN }

data class NotesHomeUiState(
    val isLoading: Boolean = true,
    val pinnedNotes: List<Note> = emptyList(),
    val otherNotes: List<Note> = emptyList(),
    val searchQuery: String = "",
    val typeFilter: NoteFilterType = NoteFilterType.ALL,
    val colorFilter: NoteColor? = null,
    val tagFilter: String? = null,
    val availableTags: List<String> = emptyList(),
    val uiPreferences: AppUiPreferences = AppUiPreferences(),
    val syncState: SyncState = SyncState.Idle,
    val syncSettings: SyncSettings = SyncSettings(),
    val lastDeletedNote: Note? = null
)

class NotesViewModel(
    private val appContext: Context,
    private val notesRepository: NotesRepository,
    private val prefsRepository: PreferencesRepository,
    private val syncOrchestrator: SyncOrchestrator
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val typeFilter = MutableStateFlow(NoteFilterType.ALL)
    private val colorFilter = MutableStateFlow<NoteColor?>(null)
    private val tagFilter = MutableStateFlow<String?>(null)
    private val lastDeletedNote = MutableStateFlow<Note?>(null)

    private data class FilterCriteria(
        val query: String,
        val type: NoteFilterType,
        val color: NoteColor?,
        val tag: String?,
        val deleted: Note?
    )

    private val criteriaFlow = combine(
        searchQuery,
        typeFilter,
        colorFilter,
        tagFilter,
        lastDeletedNote
    ) { q, t, c, tag, del ->
        FilterCriteria(q, t, c, tag, del)
    }

    val uiState: StateFlow<NotesHomeUiState> = combine(
        notesRepository.observePublicNotes(),
        criteriaFlow,
        prefsRepository.uiPreferences,
        syncOrchestrator.syncState,
        prefsRepository.syncSettings
    ) { notes, criteria, uiPrefs, syncState, syncSettings ->
        val tags = notes.flatMap { it.tags }.distinct().sorted()
        val filtered = notes.filter { note ->
            val matchesQuery = criteria.query.isBlank() ||
                note.title.contains(criteria.query, ignoreCase = true) ||
                note.content.contains(criteria.query, ignoreCase = true) ||
                note.tags.any { it.contains(criteria.query.removePrefix("#"), ignoreCase = true) }

            val matchesType = when (criteria.type) {
                NoteFilterType.ALL -> true
                NoteFilterType.SIMPLE -> note.type == NoteType.SIMPLE
                NoteFilterType.MARKDOWN -> note.type == NoteType.MARKDOWN
            }

            val matchesColor = criteria.color == null || note.color == criteria.color
            val matchesTag = criteria.tag == null || note.tags.contains(criteria.tag)
            matchesQuery && matchesType && matchesColor && matchesTag
        }

        val comparator: Comparator<Note> = when (uiPrefs.sortOrder) {
            com.example.data.model.NoteSortOrder.UPDATED_DESC -> compareByDescending { it.updatedAt }
            com.example.data.model.NoteSortOrder.CREATED_DESC -> compareByDescending { it.createdAt }
            com.example.data.model.NoteSortOrder.TITLE_ASC -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        }

        NotesHomeUiState(
            isLoading = false,
            pinnedNotes = filtered.filter { it.isPinned }.sortedWith(comparator),
            otherNotes = filtered.filter { !it.isPinned }.sortedWith(comparator),
            searchQuery = criteria.query,
            typeFilter = criteria.type,
            colorFilter = criteria.color,
            tagFilter = criteria.tag,
            availableTags = tags,
            uiPreferences = uiPrefs,
            syncState = syncState,
            syncSettings = syncSettings,
            lastDeletedNote = criteria.deleted
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NotesHomeUiState()
    )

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

    fun toggleGridView() {
        viewModelScope.launch {
            prefsRepository.setGridView(!uiState.value.uiPreferences.isGridView)
        }
    }

    fun togglePin(noteId: String) {
        viewModelScope.launch {
            notesRepository.togglePin(noteId)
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

    companion object {
        fun matchesSecretTrigger(query: String, configuredTrigger: String): Boolean {
            val cleanTrigger = configuredTrigger.trim()
            if (cleanTrigger.isEmpty()) return false
            return query.trim().equals(cleanTrigger, ignoreCase = true)
        }

        fun factory(
            context: Context,
            notesRepository: NotesRepository,
            prefsRepository: PreferencesRepository,
            syncOrchestrator: SyncOrchestrator
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NotesViewModel(
                    context.applicationContext,
                    notesRepository,
                    prefsRepository,
                    syncOrchestrator
                ) as T
            }
        }
    }
}
