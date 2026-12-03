package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppUiPreferences
import com.example.data.local.PreferencesRepository
import com.example.data.model.Note
import com.example.data.repository.NotesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VaultUiState(
    val hasVaultPassword: Boolean = false,
    val isUnlocked: Boolean = false,
    val biometricEnabled: Boolean = false,
    val notes: List<Note> = emptyList(),
    val errorMessage: String? = null
)

class VaultViewModel(
    private val notesRepository: NotesRepository,
    private val prefsRepository: PreferencesRepository
) : ViewModel() {

    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<VaultUiState> = combine(
        prefsRepository.uiPreferences,
        notesRepository.vaultUnlocked,
        notesRepository.observeVaultNotes(),
        errorMessage
    ) { prefs: AppUiPreferences, unlocked: Boolean, notes: List<Note>, error: String? ->
        VaultUiState(
            hasVaultPassword = prefs.hasVaultPassword,
            isUnlocked = unlocked,
            biometricEnabled = prefs.biometricVaultEnabled,
            notes = notes,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultUiState()
    )

    fun setupPassword(password: String, confirm: String, enableBiometric: Boolean, mismatchMsg: String, shortMsg: String) {
        if (password.length < 6) {
            errorMessage.value = shortMsg
            return
        }
        if (password != confirm) {
            errorMessage.value = mismatchMsg
            return
        }
        viewModelScope.launch {
            val ok = notesRepository.setupVaultPassword(password, enableBiometric)
            errorMessage.value = if (ok) null else shortMsg
        }
    }

    fun unlock(password: String, wrongMsg: String) {
        viewModelScope.launch {
            val ok = notesRepository.unlockVault(password)
            errorMessage.value = if (ok) null else wrongMsg
        }
    }

    fun unlockWithBiometric(errorMsg: String) {
        viewModelScope.launch {
            val ok = notesRepository.unlockVaultWithBiometric()
            errorMessage.value = if (ok) null else errorMsg
        }
    }

    fun lock() {
        notesRepository.lockVault()
        errorMessage.value = null
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun deleteVaultNote(noteId: String) {
        viewModelScope.launch {
            notesRepository.softDeleteNote(noteId)
        }
    }

    companion object {
        fun factory(
            notesRepository: NotesRepository,
            prefsRepository: PreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return VaultViewModel(notesRepository, prefsRepository) as T
            }
        }
    }
}
