package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppUiPreferences
import com.example.data.local.PreferencesRepository
import com.example.data.model.AppLanguage
import com.example.data.model.AppThemeMode
import com.example.data.model.CalDavConfig
import com.example.data.model.ConflictStrategy
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.GoogleDriveConfig
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteSortOrder
import com.example.data.model.NoteType
import com.example.data.model.SafConfig
import com.example.data.model.SyncLogEntry
import com.example.data.model.SyncSettings
import com.example.data.model.VaultAutoLock
import com.example.data.model.WebDavConfig
import com.example.data.repository.NotesRepository
import com.example.data.sync.BackupManager
import com.example.data.sync.SafConflictChoice
import com.example.data.sync.SafConflictLabel
import com.example.data.sync.SafConflictPreview
import com.example.data.sync.SyncOrchestrator
import com.example.data.sync.SyncState
import com.example.data.sync.SyncWorker
import com.example.widget.PlumeWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SyncSettingsUiState(
    val syncSettings: SyncSettings = SyncSettings(),
    val uiPreferences: AppUiPreferences = AppUiPreferences(),
    val syncState: SyncState = SyncState.Idle,
    val syncLogs: List<SyncLogEntry> = emptyList(),
    val trashNotes: List<Note> = emptyList(),
    val feedbackMessage: String? = null,
    val safConflicts: List<SafConflictLabel> = emptyList()
)

class SyncSettingsViewModel(
    private val appContext: Context,
    private val notesRepository: NotesRepository,
    private val prefsRepository: PreferencesRepository,
    private val syncOrchestrator: SyncOrchestrator,
    private val backupManager: BackupManager
) : ViewModel() {

    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val _safConflictPreview = MutableStateFlow<SafConflictPreview?>(null)
    val safConflictPreview: StateFlow<SafConflictPreview?> = _safConflictPreview
    private val _safConflictBusy = MutableStateFlow(false)
    val safConflictBusy: StateFlow<Boolean> = _safConflictBusy

    private data class SyncMetaBundle(
        val syncSettings: SyncSettings,
        val uiPrefs: AppUiPreferences,
        val syncState: SyncState,
        val logs: List<SyncLogEntry>
    )

    private val metaFlow = combine(
        prefsRepository.syncSettings,
        prefsRepository.uiPreferences,
        syncOrchestrator.syncState,
        prefsRepository.syncLogs
    ) { syncSettings, uiPrefs, syncState, logs ->
        SyncMetaBundle(syncSettings, uiPrefs, syncState, logs)
    }

    val uiState: StateFlow<SyncSettingsUiState> = combine(
        metaFlow,
        notesRepository.observeTrashNotes(),
        feedbackMessage
    ) { meta, trash, feedback ->
        SyncSettingsUiState(
            syncSettings = meta.syncSettings,
            uiPreferences = meta.uiPrefs,
            syncState = meta.syncState,
            syncLogs = meta.logs,
            trashNotes = trash,
            feedbackMessage = feedback,
            safConflicts = syncOrchestrator.safConflicts(meta.syncSettings)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SyncSettingsUiState()
    )

    fun saveWebDav(config: WebDavConfig) {
        viewModelScope.launch {
            prefsRepository.saveWebDavConfig(config)
            feedbackMessage.value = "Configuration WebDAV enregistrée"
        }
    }

    fun testWebDav(config: WebDavConfig) {
        viewModelScope.launch {
            prefsRepository.saveWebDavConfig(config)
            val res = syncOrchestrator.testWebDav()
            feedbackMessage.value = res.fold(
                onSuccess = { "Connexion réussie ($it)" },
                onFailure = { "Échec WebDAV : ${it.message}" }
            )
        }
    }

    fun saveCalDav(config: CalDavConfig) {
        viewModelScope.launch {
            prefsRepository.saveCalDavConfig(config)
            feedbackMessage.value = "Configuration CalDAV enregistrée"
        }
    }

    fun testCalDav(config: CalDavConfig) {
        viewModelScope.launch {
            prefsRepository.saveCalDavConfig(config)
            val res = syncOrchestrator.testCalDav()
            feedbackMessage.value = res.fold(
                onSuccess = { "Connexion réussie ($it)" },
                onFailure = { "Échec CalDAV : ${it.message}" }
            )
        }
    }

    fun saveSafFolder(uri: Uri, displayName: String) {
        viewModelScope.launch {
            prefsRepository.saveSafConfig(
                SafConfig(enabled = true, folderUri = uri.toString(), folderDisplayName = displayName)
            )
            feedbackMessage.value = "Dossier sélectionné : $displayName"
        }
    }

    fun disableSaf() {
        viewModelScope.launch {
            prefsRepository.saveSafConfig(SafConfig(enabled = false))
        }
    }

    fun saveGoogleDriveConnected(email: String, folderName: String) {
        viewModelScope.launch {
            prefsRepository.saveGoogleDriveConfig(
                GoogleDriveConfig(
                    enabled = true,
                    accountEmail = email,
                    folderName = folderName.ifBlank { "Plume" }
                )
            )
            feedbackMessage.value = "Google Drive connecté ($email)"
        }
    }

    fun saveGoogleDriveFolder(folderName: String) {
        viewModelScope.launch {
            val current = prefsRepository.syncSettings.first().googleDrive
            prefsRepository.saveGoogleDriveConfig(
                current.copy(folderName = folderName.ifBlank { "Plume" })
            )
            feedbackMessage.value = "Dossier Google Drive mis à jour"
        }
    }

    fun toggleGoogleDriveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val current = prefsRepository.syncSettings.first().googleDrive
            prefsRepository.saveGoogleDriveConfig(current.copy(enabled = enabled))
        }
    }

    fun disconnectGoogleDrive() {
        viewModelScope.launch {
            prefsRepository.saveGoogleDriveConfig(GoogleDriveConfig(enabled = false))
            feedbackMessage.value = "Google Drive déconnecté"
        }
    }

    fun setAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setAutoSync(enabled)
            val s = prefsRepository.syncSettings.first()
            SyncWorker.schedule(appContext, enabled, s.syncIntervalMinutes, s.wifiOnlySync)
        }
    }

    fun setSyncIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepository.setSyncIntervalMinutes(minutes)
            val s = prefsRepository.syncSettings.first()
            if (s.autoSyncEnabled) {
                SyncWorker.schedule(appContext, true, minutes, s.wifiOnlySync)
            }
        }
    }

    fun setWifiOnlySync(wifiOnly: Boolean) {
        viewModelScope.launch {
            prefsRepository.setWifiOnlySync(wifiOnly)
            val s = prefsRepository.syncSettings.first()
            if (s.autoSyncEnabled) {
                SyncWorker.schedule(appContext, true, s.syncIntervalMinutes, wifiOnly)
            }
        }
    }

    fun setSyncOnLaunch(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setSyncOnLaunch(enabled) }
    }

    fun setConflictStrategy(strategy: ConflictStrategy) {
        viewModelScope.launch { prefsRepository.setConflictStrategy(strategy) }
    }

    fun setSyncVaultEncrypted(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setSyncVaultEncryptedFiles(enabled) }
    }

    fun syncNow(googleAccessToken: String? = null) {
        viewModelScope.launch {
            val result = syncOrchestrator.syncAll(googleAccessToken)
            feedbackMessage.value = when (result) {
                is SyncState.Success -> result.message
                is SyncState.Error -> result.message
                else -> null
            }
        }
    }

    fun openSafConflict(id: String) = runSafConflictOperation {
        _safConflictPreview.value = syncOrchestrator.previewSafConflict(id)
    }

    fun closeSafConflict() {
        if (!_safConflictBusy.value) _safConflictPreview.value = null
    }

    fun resolveSafConflict(choice: SafConflictChoice, mergedContent: String) = runSafConflictOperation {
        val preview = _safConflictPreview.value ?: return@runSafConflictOperation
        feedbackMessage.value = syncOrchestrator.resolveSafConflict(preview, choice, mergedContent)
        _safConflictPreview.value = null
    }

    private fun runSafConflictOperation(operation: suspend () -> Unit) {
        if (!_safConflictBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _safConflictPreview.value = null
                feedbackMessage.value = error.message ?: "Le conflit SAF n’a pas pu être traité."
            } finally {
                _safConflictBusy.value = false
            }
        }
    }

    fun exportZip(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.exportAllToZip(uri)
            feedbackMessage.value = res.fold(
                onSuccess = { "$it note(s) exportée(s) dans l'archive ZIP" },
                onFailure = { "Erreur d'export ZIP : ${it.message}" }
            )
        }
    }

    fun importZip(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.importFromZip(uri)
            PlumeWidgetUpdater.refreshAll(appContext)
            feedbackMessage.value = res.fold(
                onSuccess = { "$it note(s) restaurée(s) depuis le ZIP" },
                onFailure = { "Erreur d'import ZIP : ${it.message}" }
            )
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val res = backupManager.importSingleFiles(uris)
            PlumeWidgetUpdater.refreshAll(appContext)
            feedbackMessage.value = res.fold(
                onSuccess = { "$it fichier(s) importé(s)" },
                onFailure = { "Erreur d'import : ${it.message}" }
            )
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setUseDynamicColor(enabled) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepository.setLanguage(language) }
    }

    fun setSortOrder(order: NoteSortOrder) {
        viewModelScope.launch { prefsRepository.setSortOrder(order) }
    }

    fun setAlwaysPinFirst(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAlwaysPinFirst(enabled) }
    }

    fun setCustomColorLabel(color: NoteColor, label: String) {
        viewModelScope.launch { prefsRepository.setCustomColorLabel(color, label) }
    }

    fun resetCustomColorLabels(doneMessage: String) {
        viewModelScope.launch {
            prefsRepository.resetCustomColorLabels()
            feedbackMessage.value = doneMessage
        }
    }

    fun setEditorFontSize(size: EditorFontSize) {
        viewModelScope.launch { prefsRepository.setEditorFontSize(size) }
    }

    fun setEditorFontStyle(style: EditorFontStyle) {
        viewModelScope.launch { prefsRepository.setEditorFontStyle(style) }
    }

    fun setShowWordCount(show: Boolean) {
        viewModelScope.launch { prefsRepository.setShowWordCount(show) }
    }

    fun setDefaultNoteType(type: NoteType?) {
        viewModelScope.launch { prefsRepository.setDefaultNoteType(type) }
    }

    fun setVaultAutoLock(lock: VaultAutoLock) {
        viewModelScope.launch { prefsRepository.setVaultAutoLock(lock) }
    }

    fun setSmartPasteEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setSmartPasteEnabled(enabled) }
    }

    fun setSmartAutoColorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setSmartAutoColorEnabled(enabled) }
    }

    fun setDrawingEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setDrawingEnabled(enabled) }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setVoiceEnabled(enabled) }
    }

    fun setTasksEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setTasksEnabled(enabled) }
    }

    fun setVaultSecretTrigger(trigger: String) {
        viewModelScope.launch {
            prefsRepository.setVaultSecretTrigger(trigger)
            feedbackMessage.value = if (trigger.isBlank()) {
                "Mot-clé secret désactivé"
            } else {
                "Mot-clé secret mis à jour"
            }
        }
    }

    fun changeVaultPassword(currentPwd: String, newPwd: String) {
        viewModelScope.launch {
            val ok = notesRepository.changeMasterPassword(currentPwd, newPwd)
            feedbackMessage.value = if (ok) {
                "Mot de passe du coffre mis à jour"
            } else {
                "Mot de passe actuel invalide ou nouveau mot de passe trop court (min. 6)"
            }
        }
    }

    fun restoreFromTrash(noteId: String) {
        viewModelScope.launch {
            notesRepository.restoreFromTrash(noteId)
            PlumeWidgetUpdater.refreshAll(appContext)
        }
    }

    fun deleteForever(noteId: String) {
        viewModelScope.launch {
            if (notesRepository.hardDeleteNote(noteId) == 0) {
                feedbackMessage.value = "La suppression SAF doit être confirmée par une synchronisation."
            }
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            notesRepository.emptyTrash()
            if (notesRepository.observeTrashNotes().first().isNotEmpty()) {
                feedbackMessage.value = "Les notes en attente de suppression SAF sont restées dans la corbeille."
            }
        }
    }

    fun clearFeedback() {
        feedbackMessage.value = null
    }

    companion object {
        fun factory(
            context: Context,
            notesRepository: NotesRepository,
            prefsRepository: PreferencesRepository,
            syncOrchestrator: SyncOrchestrator,
            backupManager: BackupManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SyncSettingsViewModel(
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
