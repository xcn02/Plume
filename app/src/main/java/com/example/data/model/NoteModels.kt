package com.example.data.model

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

enum class NoteType(val extension: String) {
    SIMPLE("txt"),
    MARKDOWN("md")
}

enum class SyncStatus {
    SYNCED,
    PENDING,
    CONFLICT,
    ERROR
}

enum class AppThemeMode {
    SYSTEM,
    WARM_PAPER,
    CHARCOAL_INK
}

enum class AppLanguage(val code: String) {
    FR("fr"),
    EN("en")
}

enum class NoteSortOrder {
    UPDATED_DESC,
    CREATED_DESC,
    TITLE_ASC
}

enum class EditorFontSize(val bodySp: Int) {
    SMALL(14),
    MEDIUM(16),
    LARGE(19)
}

enum class EditorFontStyle {
    SANS,
    SERIF,
    MONO
}

enum class EditorLineSpacing(val multiplier: Float) {
    COMPACT(1.3f),
    COMFORTABLE(1.55f),
    RELAXED(1.85f)
}

enum class ConflictStrategy {
    KEEP_BOTH,
    PREFER_REMOTE,
    PREFER_LOCAL
}

enum class VaultAutoLock {
    IMMEDIATE,
    AFTER_1_MIN,
    MANUAL
}

enum class HomeViewMode {
    GRID,
    LIST,
    COMPACT,
    VERTICAL_TABS
}

@Serializable
data class PinnedExternalFile(
    val uriString: String,
    val displayName: String,
    val noteType: NoteType = NoteType.MARKDOWN,
    val pinnedAt: Long = 0L
)

data class NoteRevision(
    val id: Long,
    val noteId: String,
    val title: String,
    val content: String,
    val formattingJson: String,
    val createdAt: Long
)

enum class NoteColor(
    val lightBg: Color,
    val darkBg: Color,
    val accent: Color,
    val labelFr: String,
    val labelEn: String
) {
    PAPER(
        lightBg = Color(0xFFFFFFFF),
        darkBg = Color(0xFF21201E),
        accent = Color(0xFFC14E22),
        labelFr = "Papier",
        labelEn = "Paper"
    ),
    SAGE(
        lightBg = Color(0xFFEAF4EC),
        darkBg = Color(0xFF1F3025),
        accent = Color(0xFF3E6B4F),
        labelFr = "Sauge",
        labelEn = "Sage"
    ),
    TERRACOTTA(
        lightBg = Color(0xFFFCEBE4),
        darkBg = Color(0xFF36211B),
        accent = Color(0xFFC14E22),
        labelFr = "Terracotta",
        labelEn = "Terracotta"
    ),
    OCHRE(
        lightBg = Color(0xFFFAF1D8),
        darkBg = Color(0xFF332B19),
        accent = Color(0xFF9E6B1E),
        labelFr = "Ocre miel",
        labelEn = "Honey Ochre"
    ),
    MIST_BLUE(
        lightBg = Color(0xFFE8F1F7),
        darkBg = Color(0xFF1D2933),
        accent = Color(0xFF386485),
        labelFr = "Bleu brume",
        labelEn = "Mist Blue"
    ),
    LAVENDER(
        lightBg = Color(0xFFF1ECF8),
        darkBg = Color(0xFF292336),
        accent = Color(0xFF6B5394),
        labelFr = "Lavande",
        labelEn = "Lavender"
    ),
    ROSE_CLAY(
        lightBg = Color(0xFFF9E9EE),
        darkBg = Color(0xFF352128),
        accent = Color(0xFF9E4761),
        labelFr = "Argile rosée",
        labelEn = "Rose Clay"
    ),
    SLATE(
        lightBg = Color(0xFFECEEF0),
        darkBg = Color(0xFF25282B),
        accent = Color(0xFF535E68),
        labelFr = "Ardoise",
        labelEn = "Slate"
    );

    fun containerColor(isDark: Boolean): Color = if (isDark) darkBg else lightBg
}

data class Note(
    val id: String,
    val title: String,
    val content: String,
    val type: NoteType,
    val color: NoteColor,
    val tags: List<String>,
    val isPinned: Boolean,
    val isVaulted: Boolean,
    val isDeleted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val remoteFilename: String,
    val remoteEtag: String?,
    val syncStatus: SyncStatus,
    val formattingJson: String = "",
    val fontStyleOverride: EditorFontStyle? = null,
    val fontSizeOverride: EditorFontSize? = null,
    val isReadOnly: Boolean = false
)

@Serializable
data class SyncLogEntry(
    val timestamp: Long,
    val provider: String,
    val message: String,
    val isError: Boolean = false
)

enum class WebDavPreset(
    val labelFr: String,
    val labelEn: String,
    val defaultUrl: String,
    val helperFr: String,
    val helperEn: String
) {
    INFOMANIAK_KDRIVE(
        labelFr = "Infomaniak kDrive",
        labelEn = "Infomaniak kDrive",
        defaultUrl = "https://connect.drive.infomaniak.com/",
        helperFr = "Utilisez l'URL WebDAV kDrive (connect.drive.infomaniak.com) avec votre e-mail Infomaniak et un mot de passe d'application.",
        helperEn = "Use the kDrive WebDAV URL (connect.drive.infomaniak.com) with your Infomaniak email and an app password."
    ),
    NEXTCLOUD_GENERIC(
        labelFr = "WebDAV / Nextcloud / OwnCloud",
        labelEn = "WebDAV / Nextcloud / OwnCloud",
        defaultUrl = "https://",
        helperFr = "Compatible avec tout serveur WebDAV standard (Nextcloud, Synology, Apache, Caddy).",
        helperEn = "Compatible with any standard WebDAV server (Nextcloud, Synology, Apache, Caddy)."
    )
}

data class WebDavConfig(
    val enabled: Boolean = false,
    val serverUrl: String = "https://connect.drive.infomaniak.com/",
    val remoteFolder: String = "Notes",
    val username: String = "",
    val password: String = ""
)

data class CalDavConfig(
    val enabled: Boolean = false,
    val collectionUrl: String = "",
    val username: String = "",
    val password: String = ""
)

data class SafConfig(
    val enabled: Boolean = false,
    val folderUri: String = "",
    val folderDisplayName: String = ""
)

data class GoogleDriveConfig(
    val enabled: Boolean = false,
    val accountEmail: String = "",
    val folderName: String = "Plume"
)

data class SyncSettings(
    val webDav: WebDavConfig = WebDavConfig(),
    val calDav: CalDavConfig = CalDavConfig(),
    val saf: SafConfig = SafConfig(),
    val googleDrive: GoogleDriveConfig = GoogleDriveConfig(),
    val autoSyncEnabled: Boolean = false,
    val syncIntervalMinutes: Int = 30,
    val wifiOnlySync: Boolean = false,
    val syncOnLaunch: Boolean = false,
    val conflictStrategy: ConflictStrategy = ConflictStrategy.KEEP_BOTH,
    val syncVaultEncryptedFiles: Boolean = false,
    val lastSyncTimestamp: Long = 0L
)
