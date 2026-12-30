package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.crypto.CryptoManager
import com.example.data.model.AppLanguage
import com.example.data.model.AppThemeMode
import com.example.data.model.CalDavConfig
import com.example.data.model.ConflictStrategy
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.EditorLineSpacing
import com.example.data.model.GoogleDriveConfig
import com.example.data.model.HomeViewMode
import com.example.data.model.NoteColor
import com.example.data.model.NoteSortOrder
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.data.model.PinnedExternalFile
import com.example.data.model.SafConfig
import com.example.data.model.SyncLogEntry
import com.example.data.model.SyncSettings
import com.example.data.model.VaultAutoLock
import com.example.data.model.WebDavConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.plumeDataStore: DataStore<Preferences> by preferencesDataStore(name = "plume_preferences")

data class AppUiPreferences(
    val themeMode: AppThemeMode = AppThemeMode.WARM_PAPER,
    val useDynamicColor: Boolean = false,
    val language: AppLanguage = AppLanguage.FR,
    val viewMode: HomeViewMode = HomeViewMode.GRID,
    val sortOrder: NoteSortOrder = NoteSortOrder.UPDATED_DESC,
    val alwaysPinFirst: Boolean = true,
    val customColorLabels: Map<NoteColor, String> = emptyMap(),
    val customTemplates: List<NoteTemplate> = emptyList(),
    val editorFontSize: EditorFontSize = EditorFontSize.MEDIUM,
    val editorFontStyle: EditorFontStyle = EditorFontStyle.SANS,
    val editorLineSpacing: EditorLineSpacing = EditorLineSpacing.COMFORTABLE,
    val cardPreviewLines: Int = 5,
    val showWordCount: Boolean = true,
    val defaultNoteType: NoteType? = null,
    val vaultAutoLock: VaultAutoLock = VaultAutoLock.IMMEDIATE,
    val biometricVaultEnabled: Boolean = false,
    val appBiometricLockEnabled: Boolean = false,
    val hasVaultPassword: Boolean = false,
    val smartPasteEnabled: Boolean = true,
    val smartAutoColorEnabled: Boolean = false,
    val vaultSecretTrigger: String = "/pv",
    val pinnedExternalFiles: List<PinnedExternalFile> = emptyList(),
    val workspaceFolderUri: String = "",
    val workspaceFolderName: String = "",
    val drawingEnabled: Boolean = true,
    val voiceEnabled: Boolean = true,
    val tasksEnabled: Boolean = true
) {
    val isGridView: Boolean get() = viewMode == HomeViewMode.GRID

    fun colorLabel(color: NoteColor, targetLanguage: AppLanguage = language): String {
        val custom = customColorLabels[color]?.trim()
        if (!custom.isNullOrEmpty()) return custom
        return if (targetLanguage == AppLanguage.FR) color.labelFr else color.labelEn
    }
}

class PreferencesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val LANGUAGE = stringPreferencesKey("language")
        val IS_GRID_VIEW = booleanPreferencesKey("is_grid_view")
        val VIEW_MODE = stringPreferencesKey("home_view_mode")
        val PINNED_EXTERNAL_FILES_JSON = stringPreferencesKey("pinned_external_files_json")
        val WORKSPACE_FOLDER_URI = stringPreferencesKey("workspace_folder_uri")
        val WORKSPACE_FOLDER_NAME = stringPreferencesKey("workspace_folder_name")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val ALWAYS_PIN_FIRST = booleanPreferencesKey("always_pin_first")
        val CUSTOM_COLOR_LABELS_JSON = stringPreferencesKey("custom_color_labels_json")
        val CUSTOM_TEMPLATES_JSON = stringPreferencesKey("custom_templates_json")
        val EDITOR_FONT_SIZE = stringPreferencesKey("editor_font_size")
        val EDITOR_FONT_STYLE = stringPreferencesKey("editor_font_style")
        val EDITOR_LINE_SPACING = stringPreferencesKey("editor_line_spacing")
        val CARD_PREVIEW_LINES = intPreferencesKey("card_preview_lines")
        val SHOW_WORD_COUNT = booleanPreferencesKey("show_word_count")
        val DEFAULT_NOTE_TYPE = stringPreferencesKey("default_note_type")
        val VAULT_AUTO_LOCK = stringPreferencesKey("vault_auto_lock")
        val SMART_PASTE_ENABLED = booleanPreferencesKey("smart_paste_enabled")
        val SMART_AUTO_COLOR_ENABLED = booleanPreferencesKey("smart_auto_color_enabled")
        val VAULT_SECRET_TRIGGER = stringPreferencesKey("vault_secret_trigger")
        val APP_BIOMETRIC_LOCK = booleanPreferencesKey("app_biometric_lock")
        val FEATURE_DRAWING_ENABLED = booleanPreferencesKey("feature_drawing_enabled")
        val FEATURE_VOICE_ENABLED = booleanPreferencesKey("feature_voice_enabled")
        val FEATURE_TASKS_ENABLED = booleanPreferencesKey("feature_tasks_enabled")

        val VAULT_VERIFICATION_TOKEN = stringPreferencesKey("vault_verification_token")
        val VAULT_BIOMETRIC_ENABLED = booleanPreferencesKey("vault_biometric_enabled")
        val VAULT_BIOMETRIC_SECRET = stringPreferencesKey("vault_biometric_secret")

        val WEBDAV_ENABLED = booleanPreferencesKey("webdav_enabled")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_FOLDER = stringPreferencesKey("webdav_folder")
        val WEBDAV_USER = stringPreferencesKey("webdav_user")
        val WEBDAV_PASS_ENC = stringPreferencesKey("webdav_pass_enc")

        val CALDAV_ENABLED = booleanPreferencesKey("caldav_enabled")
        val CALDAV_URL = stringPreferencesKey("caldav_url")
        val CALDAV_USER = stringPreferencesKey("caldav_user")
        val CALDAV_PASS_ENC = stringPreferencesKey("caldav_pass_enc")

        val SAF_ENABLED = booleanPreferencesKey("saf_enabled")
        val SAF_URI = stringPreferencesKey("saf_uri")
        val SAF_NAME = stringPreferencesKey("saf_name")

        val GDRIVE_ENABLED = booleanPreferencesKey("gdrive_enabled")
        val GDRIVE_EMAIL = stringPreferencesKey("gdrive_email")
        val GDRIVE_FOLDER = stringPreferencesKey("gdrive_folder")

        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val SYNC_INTERVAL_MIN = intPreferencesKey("sync_interval_min")
        val WIFI_ONLY_SYNC = booleanPreferencesKey("wifi_only_sync")
        val SYNC_ON_LAUNCH = booleanPreferencesKey("sync_on_launch")
        val CONFLICT_STRATEGY = stringPreferencesKey("conflict_strategy")
        val SYNC_VAULT_ENCRYPTED = booleanPreferencesKey("sync_vault_encrypted")
        val LAST_SYNC_TS = longPreferencesKey("last_sync_ts")
        val SYNC_LOGS_JSON = stringPreferencesKey("sync_logs_json")
    }

    val uiPreferences: Flow<AppUiPreferences> = context.plumeDataStore.data.map { prefs ->
        AppUiPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.WARM_PAPER,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            language = prefs[Keys.LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.FR,
            viewMode = prefs[Keys.VIEW_MODE]?.let {
                runCatching { HomeViewMode.valueOf(it) }.getOrNull()
            } ?: if (prefs[Keys.IS_GRID_VIEW] != false) HomeViewMode.GRID else HomeViewMode.LIST,
            sortOrder = prefs[Keys.SORT_ORDER]?.let {
                runCatching { NoteSortOrder.valueOf(it) }.getOrNull()
            } ?: NoteSortOrder.UPDATED_DESC,
            alwaysPinFirst = prefs[Keys.ALWAYS_PIN_FIRST] ?: true,
            customColorLabels = prefs[Keys.CUSTOM_COLOR_LABELS_JSON]?.let { raw ->
                runCatching {
                    json.decodeFromString<Map<String, String>>(raw).mapNotNull { (k, v) ->
                        val color = runCatching { NoteColor.valueOf(k) }.getOrNull()
                        val trimmed = v.trim()
                        if (color != null && trimmed.isNotEmpty()) color to trimmed else null
                    }.toMap()
                }.getOrNull()
            } ?: emptyMap(),
            customTemplates = prefs[Keys.CUSTOM_TEMPLATES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<NoteTemplate>>(raw) }.getOrNull()
            } ?: emptyList(),
            editorFontSize = prefs[Keys.EDITOR_FONT_SIZE]?.let {
                runCatching { EditorFontSize.valueOf(it) }.getOrNull()
            } ?: EditorFontSize.MEDIUM,
            editorFontStyle = prefs[Keys.EDITOR_FONT_STYLE]?.let {
                runCatching { EditorFontStyle.valueOf(it) }.getOrNull()
            } ?: EditorFontStyle.SANS,
            editorLineSpacing = prefs[Keys.EDITOR_LINE_SPACING]?.let {
                runCatching { EditorLineSpacing.valueOf(it) }.getOrNull()
            } ?: EditorLineSpacing.COMFORTABLE,
            cardPreviewLines = prefs[Keys.CARD_PREVIEW_LINES] ?: 5,
            showWordCount = prefs[Keys.SHOW_WORD_COUNT] ?: true,
            defaultNoteType = prefs[Keys.DEFAULT_NOTE_TYPE]?.let {
                runCatching { NoteType.valueOf(it) }.getOrNull()
            },
            vaultAutoLock = prefs[Keys.VAULT_AUTO_LOCK]?.let {
                runCatching { VaultAutoLock.valueOf(it) }.getOrNull()
            } ?: VaultAutoLock.IMMEDIATE,
            biometricVaultEnabled = prefs[Keys.VAULT_BIOMETRIC_ENABLED] ?: false,
            appBiometricLockEnabled = prefs[Keys.APP_BIOMETRIC_LOCK] ?: false,
            hasVaultPassword = !prefs[Keys.VAULT_VERIFICATION_TOKEN].isNullOrBlank(),
            smartPasteEnabled = prefs[Keys.SMART_PASTE_ENABLED] ?: true,
            smartAutoColorEnabled = prefs[Keys.SMART_AUTO_COLOR_ENABLED] ?: false,
            vaultSecretTrigger = prefs[Keys.VAULT_SECRET_TRIGGER] ?: "/pv",
            pinnedExternalFiles = prefs[Keys.PINNED_EXTERNAL_FILES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<PinnedExternalFile>>(raw) }.getOrNull()
            } ?: emptyList(),
            workspaceFolderUri = prefs[Keys.WORKSPACE_FOLDER_URI] ?: "",
            workspaceFolderName = prefs[Keys.WORKSPACE_FOLDER_NAME] ?: "",
            drawingEnabled = prefs[Keys.FEATURE_DRAWING_ENABLED] ?: true,
            voiceEnabled = prefs[Keys.FEATURE_VOICE_ENABLED] ?: true,
            tasksEnabled = prefs[Keys.FEATURE_TASKS_ENABLED] ?: true
        )
    }

    val syncSettings: Flow<SyncSettings> = context.plumeDataStore.data.map { prefs ->
        SyncSettings(
            webDav = WebDavConfig(
                enabled = prefs[Keys.WEBDAV_ENABLED] ?: false,
                serverUrl = prefs[Keys.WEBDAV_URL] ?: "",
                remoteFolder = prefs[Keys.WEBDAV_FOLDER] ?: "Notes",
                username = prefs[Keys.WEBDAV_USER] ?: "",
                password = CryptoManager.decryptSecretFromStorage(prefs[Keys.WEBDAV_PASS_ENC] ?: "")
            ),
            calDav = CalDavConfig(
                enabled = prefs[Keys.CALDAV_ENABLED] ?: false,
                collectionUrl = prefs[Keys.CALDAV_URL] ?: "",
                username = prefs[Keys.CALDAV_USER] ?: "",
                password = CryptoManager.decryptSecretFromStorage(prefs[Keys.CALDAV_PASS_ENC] ?: "")
            ),
            saf = SafConfig(
                enabled = prefs[Keys.SAF_ENABLED] ?: false,
                folderUri = prefs[Keys.SAF_URI] ?: "",
                folderDisplayName = prefs[Keys.SAF_NAME] ?: ""
            ),
            googleDrive = GoogleDriveConfig(
                enabled = prefs[Keys.GDRIVE_ENABLED] ?: false,
                accountEmail = prefs[Keys.GDRIVE_EMAIL] ?: "",
                folderName = prefs[Keys.GDRIVE_FOLDER] ?: "Plume"
            ),
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: false,
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MIN] ?: 30,
            wifiOnlySync = prefs[Keys.WIFI_ONLY_SYNC] ?: false,
            syncOnLaunch = prefs[Keys.SYNC_ON_LAUNCH] ?: false,
            conflictStrategy = prefs[Keys.CONFLICT_STRATEGY]?.let {
                runCatching { ConflictStrategy.valueOf(it) }.getOrNull()
            } ?: ConflictStrategy.KEEP_BOTH,
            syncVaultEncryptedFiles = prefs[Keys.SYNC_VAULT_ENCRYPTED] ?: false,
            lastSyncTimestamp = prefs[Keys.LAST_SYNC_TS] ?: 0L
        )
    }

    val syncLogs: Flow<List<SyncLogEntry>> = context.plumeDataStore.data.map { prefs ->
        val raw = prefs[Keys.SYNC_LOGS_JSON] ?: return@map emptyList()
        runCatching { json.decodeFromString<List<SyncLogEntry>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.plumeDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.plumeDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setGridView(isGrid: Boolean) {
        setViewMode(if (isGrid) HomeViewMode.GRID else HomeViewMode.LIST)
    }

    suspend fun setViewMode(mode: HomeViewMode) {
        context.plumeDataStore.edit {
            it[Keys.VIEW_MODE] = mode.name
            it[Keys.IS_GRID_VIEW] = (mode == HomeViewMode.GRID)
        }
    }

    suspend fun pinExternalFile(file: PinnedExternalFile) {
        context.plumeDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_EXTERNAL_FILES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<PinnedExternalFile>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(file) + current.filterNot { it.uriString == file.uriString }).take(30)
            prefs[Keys.PINNED_EXTERNAL_FILES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun unpinExternalFile(uriString: String) {
        context.plumeDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_EXTERNAL_FILES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<PinnedExternalFile>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = current.filterNot { it.uriString == uriString }
            prefs[Keys.PINNED_EXTERNAL_FILES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun setWorkspaceFolder(uriString: String, displayName: String) {
        context.plumeDataStore.edit { prefs ->
            prefs[Keys.WORKSPACE_FOLDER_URI] = uriString
            prefs[Keys.WORKSPACE_FOLDER_NAME] = displayName
        }
    }

    suspend fun clearWorkspaceFolder() {
        context.plumeDataStore.edit { prefs ->
            prefs.remove(Keys.WORKSPACE_FOLDER_URI)
            prefs.remove(Keys.WORKSPACE_FOLDER_NAME)
        }
    }

    suspend fun setSortOrder(order: NoteSortOrder) {
        context.plumeDataStore.edit { it[Keys.SORT_ORDER] = order.name }
    }

    suspend fun setAlwaysPinFirst(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.ALWAYS_PIN_FIRST] = enabled }
    }

    suspend fun setCustomColorLabel(color: NoteColor, label: String) {
        context.plumeDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_COLOR_LABELS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            val cleaned = label.trim().take(28)
            if (cleaned.isEmpty()) {
                current.remove(color.name)
            } else {
                current[color.name] = cleaned
            }
            if (current.isEmpty()) {
                prefs.remove(Keys.CUSTOM_COLOR_LABELS_JSON)
            } else {
                prefs[Keys.CUSTOM_COLOR_LABELS_JSON] = json.encodeToString(current)
            }
        }
    }

    suspend fun resetCustomColorLabels() {
        context.plumeDataStore.edit { prefs ->
            prefs.remove(Keys.CUSTOM_COLOR_LABELS_JSON)
        }
    }

    suspend fun saveCustomTemplate(template: NoteTemplate) {
        context.plumeDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TEMPLATES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<NoteTemplate>>(raw) }.getOrNull()
            } ?: emptyList()
            val normalized = template.copy(isBuiltIn = false)
            val idx = current.indexOfFirst { it.id == normalized.id }
            val updated = if (idx >= 0) {
                current.toMutableList().apply { set(idx, normalized) }
            } else {
                listOf(normalized) + current
            }
            prefs[Keys.CUSTOM_TEMPLATES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun deleteCustomTemplate(templateId: String) {
        context.plumeDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TEMPLATES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<NoteTemplate>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = current.filterNot { it.id == templateId }
            if (updated.isEmpty()) {
                prefs.remove(Keys.CUSTOM_TEMPLATES_JSON)
            } else {
                prefs[Keys.CUSTOM_TEMPLATES_JSON] = json.encodeToString(updated)
            }
        }
    }

    suspend fun setEditorFontSize(size: EditorFontSize) {
        context.plumeDataStore.edit { it[Keys.EDITOR_FONT_SIZE] = size.name }
    }

    suspend fun setEditorFontStyle(style: EditorFontStyle) {
        context.plumeDataStore.edit { it[Keys.EDITOR_FONT_STYLE] = style.name }
    }

    suspend fun setEditorLineSpacing(spacing: EditorLineSpacing) {
        context.plumeDataStore.edit { it[Keys.EDITOR_LINE_SPACING] = spacing.name }
    }

    suspend fun setCardPreviewLines(lines: Int) {
        context.plumeDataStore.edit { it[Keys.CARD_PREVIEW_LINES] = lines }
    }

    suspend fun setShowWordCount(show: Boolean) {
        context.plumeDataStore.edit { it[Keys.SHOW_WORD_COUNT] = show }
    }

    suspend fun setDefaultNoteType(type: NoteType?) {
        context.plumeDataStore.edit { prefs ->
            if (type == null) prefs.remove(Keys.DEFAULT_NOTE_TYPE)
            else prefs[Keys.DEFAULT_NOTE_TYPE] = type.name
        }
    }

    suspend fun setVaultAutoLock(lock: VaultAutoLock) {
        context.plumeDataStore.edit { it[Keys.VAULT_AUTO_LOCK] = lock.name }
    }

    suspend fun setSmartPasteEnabled(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.SMART_PASTE_ENABLED] = enabled }
    }

    suspend fun setSmartAutoColorEnabled(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.SMART_AUTO_COLOR_ENABLED] = enabled }
    }

    suspend fun setVaultSecretTrigger(trigger: String) {
        context.plumeDataStore.edit { it[Keys.VAULT_SECRET_TRIGGER] = trigger.trim() }
    }

    suspend fun setAppBiometricLock(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.APP_BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setDrawingEnabled(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.FEATURE_DRAWING_ENABLED] = enabled }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.FEATURE_VOICE_ENABLED] = enabled }
    }

    suspend fun setTasksEnabled(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.FEATURE_TASKS_ENABLED] = enabled }
    }

    suspend fun getVaultVerificationToken(): String? {
        return context.plumeDataStore.data.first()[Keys.VAULT_VERIFICATION_TOKEN]
    }

    suspend fun setVaultVerificationToken(token: String) {
        context.plumeDataStore.edit { it[Keys.VAULT_VERIFICATION_TOKEN] = token }
    }

    suspend fun setVaultBiometric(enabled: Boolean, masterPasswordToWrap: String? = null) {
        context.plumeDataStore.edit { prefs ->
            prefs[Keys.VAULT_BIOMETRIC_ENABLED] = enabled
            if (enabled && masterPasswordToWrap != null) {
                prefs[Keys.VAULT_BIOMETRIC_SECRET] = CryptoManager.encryptSecretForStorage(masterPasswordToWrap)
            } else if (!enabled) {
                prefs.remove(Keys.VAULT_BIOMETRIC_SECRET)
            }
        }
    }

    suspend fun getBiometricWrappedPassword(): String? {
        val raw = context.plumeDataStore.data.first()[Keys.VAULT_BIOMETRIC_SECRET] ?: return null
        return CryptoManager.decryptSecretFromStorage(raw).takeIf { it.isNotEmpty() }
    }

    suspend fun saveWebDavConfig(config: WebDavConfig) {
        context.plumeDataStore.edit { prefs ->
            prefs[Keys.WEBDAV_ENABLED] = config.enabled
            prefs[Keys.WEBDAV_URL] = config.serverUrl.trim()
            prefs[Keys.WEBDAV_FOLDER] = config.remoteFolder.trim().trim('/')
            prefs[Keys.WEBDAV_USER] = config.username.trim()
            prefs[Keys.WEBDAV_PASS_ENC] = CryptoManager.encryptSecretForStorage(config.password)
        }
    }

    suspend fun saveCalDavConfig(config: CalDavConfig) {
        context.plumeDataStore.edit { prefs ->
            prefs[Keys.CALDAV_ENABLED] = config.enabled
            prefs[Keys.CALDAV_URL] = config.collectionUrl.trim()
            prefs[Keys.CALDAV_USER] = config.username.trim()
            prefs[Keys.CALDAV_PASS_ENC] = CryptoManager.encryptSecretForStorage(config.password)
        }
    }

    suspend fun saveSafConfig(config: SafConfig) {
        context.plumeDataStore.edit { prefs ->
            prefs[Keys.SAF_ENABLED] = config.enabled
            prefs[Keys.SAF_URI] = config.folderUri
            prefs[Keys.SAF_NAME] = config.folderDisplayName
        }
    }

    suspend fun saveGoogleDriveConfig(config: GoogleDriveConfig) {
        context.plumeDataStore.edit { prefs ->
            prefs[Keys.GDRIVE_ENABLED] = config.enabled
            prefs[Keys.GDRIVE_EMAIL] = config.accountEmail
            prefs[Keys.GDRIVE_FOLDER] = config.folderName.ifBlank { "Plume" }
        }
    }

    suspend fun setAutoSync(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setSyncIntervalMinutes(minutes: Int) {
        context.plumeDataStore.edit { it[Keys.SYNC_INTERVAL_MIN] = minutes }
    }

    suspend fun setWifiOnlySync(wifiOnly: Boolean) {
        context.plumeDataStore.edit { it[Keys.WIFI_ONLY_SYNC] = wifiOnly }
    }

    suspend fun setSyncOnLaunch(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.SYNC_ON_LAUNCH] = enabled }
    }

    suspend fun setConflictStrategy(strategy: ConflictStrategy) {
        context.plumeDataStore.edit { it[Keys.CONFLICT_STRATEGY] = strategy.name }
    }

    suspend fun setSyncVaultEncryptedFiles(enabled: Boolean) {
        context.plumeDataStore.edit { it[Keys.SYNC_VAULT_ENCRYPTED] = enabled }
    }

    suspend fun updateLastSyncTimestamp(ts: Long) {
        context.plumeDataStore.edit { it[Keys.LAST_SYNC_TS] = ts }
    }

    suspend fun appendSyncLog(entry: SyncLogEntry) {
        context.plumeDataStore.edit { prefs ->
            val current = prefs[Keys.SYNC_LOGS_JSON]?.let {
                runCatching { json.decodeFromString<List<SyncLogEntry>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = (listOf(entry) + current).take(40)
            prefs[Keys.SYNC_LOGS_JSON] = json.encodeToString(updated)
        }
    }
}
