package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.model.AppLanguage

@Immutable
data class GeneralStrings(
    val appName: String,
    val notesTitle: String,
    val searchHint: String,
    val allNotes: String,
    val simpleNote: String,
    val markdownNote: String,
    val newSimpleNote: String,
    val newMarkdownNote: String,
    val emptyNotesTitle: String,
    val emptyNotesSubtitle: String,
    val pinnedSection: String,
    val otherSection: String,
    val vaultTitle: String,
    val syncTitle: String,
    val settingsTitle: String,
    val untitledNote: String,
    val titlePlaceholder: String,
    val simpleBodyPlaceholder: String,
    val markdownBodyPlaceholder: String,
    val previewMode: String,
    val editMode: String,
    val colorLabel: String,
    val tagsLabel: String,
    val addTagHint: String,
    val pinAction: String,
    val unpinAction: String,
    val moveToVault: String,
    val removeFromVault: String,
    val exportShare: String,
    val deleteNote: String,
    val deletedSnackbar: String,
    val undo: String,
    val save: String,
    val cancel: String,
    val confirm: String,
    val switchModeLabel: String,
    val wordsCount: String,
    val gridView: String,
    val listView: String,
    val encryptedBadge: String,
    val backLabel: String,
    val aboutTitle: String,
    val aboutDescription: String,
    val aboutAuthorLabel: String,
    val aboutVersionLabel: String
)

@Immutable
data class VaultSecurityStrings(
    val vaultLockedTitle: String,
    val vaultSetupTitle: String,
    val vaultSetupSubtitle: String,
    val vaultUnlockSubtitle: String,
    val masterPasswordHint: String,
    val confirmPasswordHint: String,
    val passwordMismatch: String,
    val passwordTooShort: String,
    val wrongPassword: String,
    val unlockAction: String,
    val createVaultAction: String,
    val unlockBiometric: String,
    val biometricEnabledLabel: String,
    val lockVaultNow: String,
    val vaultEmptyTitle: String,
    val vaultEmptySubtitle: String,
    val vaultSecurityTitle: String,
    val vaultAutoLockLabel: String,
    val lockImmediate: String,
    val lockAfter1Min: String,
    val lockManual: String,
    val changeVaultPasswordAction: String,
    val currentPasswordHint: String,
    val newPasswordHint: String,
    val appBiometricLockLabel: String,
    val appLockedTitle: String,
    val appLockedSubtitle: String,
    val openPrivateNotesAction: String,
    val privateNotesHint: String,
    val secretSearchCodeLabel: String,
    val secretSearchCodeHint: String
)

@Immutable
data class SyncStorageStrings(
    val syncNow: String,
    val syncingNow: String,
    val lastSyncLabel: String,
    val neverSynced: String,
    val webDavTitle: String,
    val webDavSubtitle: String,
    val serverUrl: String,
    val remoteFolder: String,
    val username: String,
    val appPassword: String,
    val testConnection: String,
    val safTitle: String,
    val safSubtitle: String,
    val chooseFolder: String,
    val calDavTitle: String,
    val calDavSubtitle: String,
    val calDavUrl: String,
    val googleDriveTitle: String,
    val googleDriveSubtitle: String,
    val googleDriveFolderLabel: String,
    val connectGoogleDrive: String,
    val disconnectGoogleDrive: String,
    val backupTitle: String,
    val exportZipAction: String,
    val importZipAction: String,
    val importFilesAction: String,
    val syncLogsTitle: String,
    val autoSyncLabel: String,
    val syncVaultEncryptedLabel: String,
    val syncPolicyTitle: String,
    val syncIntervalLabel: String,
    val wifiOnlyLabel: String,
    val syncOnLaunchLabel: String,
    val conflictStrategyLabel: String,
    val conflictKeepBoth: String,
    val conflictPreferRemote: String,
    val conflictPreferLocal: String,
    val conflictKeepBothDesc: String,
    val conflictPreferRemoteDesc: String,
    val conflictPreferLocalDesc: String
)

@Immutable
data class AppearanceOrgStrings(
    val appearanceTitle: String,
    val themeModeLabel: String,
    val themeSystem: String,
    val themeWarmPaper: String,
    val themeCharcoalInk: String,
    val dynamicColorsLabel: String,
    val languageLabel: String,
    val editorSettingsTitle: String,
    val sortOrderLabel: String,
    val sortUpdated: String,
    val sortCreated: String,
    val sortAlpha: String,
    val fontSizeLabel: String,
    val fontSmall: String,
    val fontMedium: String,
    val fontLarge: String,
    val fontStyleLabel: String,
    val fontSans: String,
    val fontSerif: String,
    val fontMono: String,
    val showWordCountLabel: String,
    val defaultNoteModeLabel: String,
    val askEveryTime: String,
    val trashTitle: String,
    val trashEmpty: String,
    val restoreAction: String,
    val emptyTrashAction: String,
    val deleteForeverAction: String,
    val lineSpacingLabel: String,
    val spacingCompact: String,
    val spacingComfortable: String,
    val spacingRelaxed: String,
    val cardPreviewLinesLabel: String,
    val linesSuffix: String,
    val viewModeLabel: String,
    val compactView: String,
    val verticalTabsView: String,
    val sortUpdatedDesc: String,
    val sortUpdatedAsc: String,
    val sortCreatedDesc: String,
    val sortCreatedAsc: String,
    val sortTitleAsc: String,
    val sortTitleDesc: String,
    val sortColor: String,
    val sortSheetTitle: String,
    val sortGeneralSection: String,
    val sortChronologySection: String,
    val alwaysPinFirstLabel: String,
    val colorLabelsTitle: String,
    val colorLabelsSubtitle: String,
    val colorLabelsResetAction: String,
    val colorLabelsResetDone: String
)

@Immutable
data class EditorRichStrings(
    val propertiesTitle: String,
    val noteFontLabel: String,
    val noteSizeLabel: String,
    val defaultSettingLabel: String,
    val readOnlyLabel: String,
    val readOnlyActiveBadge: String,
    val statsLabel: String,
    val linesCount: String,
    val charsCount: String,
    val createdAtLabel: String,
    val modifiedAtLabel: String,
    val fileNameLabel: String,
    val syncStatusLabel: String,
    val textColorLabel: String,
    val highlightColorLabel: String,
    val textSizeLabel: String,
    val sizeSmallLabel: String,
    val sizeNormalLabel: String,
    val sizeSubtitleLabel: String,
    val sizeTitleLabel: String,
    val clearFormattingLabel: String,
    val undoAction: String,
    val redoAction: String,
    val findInNoteLabel: String,
    val findPlaceholder: String,
    val findPrevLabel: String,
    val findNextLabel: String,
    val findNoMatches: String,
    val selectedCountSuffix: String,
    val versionHistoryTitle: String,
    val noRevisionsYet: String,
    val restoreVersionAction: String,
    val versionRestoredToast: String,
    val exportPdfAction: String,
    val smartPasteLabel: String,
    val smartAutoColorLabel: String,
    val smartColorSuggestionLabel: String,
    val smartPasteActionLabel: String,
    val smartPasteAppliedSnackbar: String,
    val newChecklistNote: String,
    val checklistModeLabel: String,
    val textModeLabel: String,
    val addChecklistItem: String,
    val checklistItemHint: String,
    val checkedItemsSection: String,
    val uncheckAllAction: String,
    val deleteCheckedAction: String,
    val addImageAction: String,
    val pickFromGalleryAction: String,
    val takePhotoAction: String,
    val cameraPermissionDenied: String,
    val imageAddedToast: String,
    val imageRemovedToast: String,
    val imageImportError: String,
    val attachmentsLabel: String,
    val insertInMarkdownAction: String,
    val shareImageAction: String,
    val deleteImageAction: String,
    val vaultLockedImageNotice: String,
    val shiftImageDownAction: String,
    val fullscreenImageAction: String,
    val pasteImageFromClipboardAction: String = "Coller depuis le presse-papiers",
    val downloadImageAction: String = "Télécharger l'image",
    val imageDownloadedToast: String = "Image enregistrée dans Téléchargements",
    val imageDownloadError: String = "Impossible de télécharger l'image",
    val copyImageAction: String = "Copier l'image",
    val imageCopiedToast: String = "Image copiée dans le presse-papiers",
    val copyShortAction: String = "Copier",
    val cutShortAction: String = "Couper",
    val pasteShortAction: String = "Coller",
    val openLinkAction: String = "Ouvrir",
    val copyLinkAction: String = "Copier le lien",
    val linkCopiedToast: String = "Lien copié",
    val insertLinkAction: String = "Insérer un lien",
    val editLinkAction: String = "Modifier le lien",
    val removeLinkAction: String = "Retirer le lien",
    val linkLabelHint: String = "Texte affiché",
    val linkUrlHint: String = "Adresse (ex. google.com)",
    val applyAction: String = "Appliquer",
    val markdownSourceModeLabel: String = "Convertir en source Markdown",
    val visualEditorModeLabel: String = "Revenir à l'éditeur visuel",
    val addAudioAction: String = "Ajouter un audio",
    val audioAddedToast: String = "Audio ajouté",
    val audioRemovedToast: String = "Audio supprimé",
    val audioImportError: String = "Impossible d'importer l'audio",
    val audioBlockLabel: String = "Audio",
    val calloutInfoLabel: String = "Info",
    val calloutWarningLabel: String = "Attention",
    val calloutTipLabel: String = "Astuce",
    val codeBlockLabel: String = "Bloc de code",
    val dividerLabel: String = "Séparateur",
    val moveBlockUp: String = "Monter le bloc",
    val moveBlockDown: String = "Descendre le bloc",
    val deleteBlock: String = "Supprimer le bloc",
    val sectionNotFoundNotice: String = "Section cible introuvable ou supprimée"
)

@Immutable
data class WorkspaceExportStrings(
    val openExternalFile: String,
    val externalFileBadge: String,
    val externalFileReadOnlyBadge: String,
    val saveCopyToPlumeAction: String,
    val saveAsAction: String,
    val savedToPlumeToast: String,
    val savedExternalFileToast: String,
    val externalFileWriteError: String,
    val openFilesSection: String,
    val workspaceFolderSection: String,
    val linkMarkdownFolderAction: String,
    val unlinkFolderAction: String,
    val keepFileOpenAction: String,
    val unkeepFileOpenAction: String,
    val keptOpenBadge: String,
    val newFileInFolderAction: String,
    val openInEditorAction: String,
    val selectTabPrompt: String,
    val workspaceEmptyFolder: String,
    val renameTabAction: String,
    val openFullEditorAction: String,
    val tabTitleLabel: String,
    val exportFormatTitle: String,
    val exportFormatMd: String,
    val exportFormatMdDesc: String,
    val exportFormatRtf: String,
    val exportFormatRtfDesc: String,
    val exportFormatHtml: String,
    val exportFormatHtmlDesc: String,
    val exportFormatPdf: String,
    val exportFormatPdfDesc: String,
    val exportFormatTxt: String,
    val exportFormatTxtDesc: String,
    val saveFileAction: String,
    val shareAction: String,
    val exportSavedToast: String,
    val exportErrorToast: String
)

@Immutable
data class WidgetTemplateStrings(
    val widgetConfigTitle: String,
    val widgetConfigPickNote: String,
    val widgetConfigStyle: String,
    val widgetStylePaper: String,
    val widgetStyleColor: String,
    val widgetConfigNoNotes: String,
    val widgetConfigFilterAll: String,
    val widgetConfigFilterChecklists: String,
    val widgetHideCheckedLabel: String,
    val widgetShowProgressLabel: String,
    val fromTemplateAction: String,
    val templatesLibraryTitle: String,
    val templatesBuiltInSection: String,
    val templatesCustomSection: String,
    val templatesCustomEmpty: String,
    val newCustomTemplateAction: String,
    val editTemplateAction: String,
    val duplicateTemplateAction: String,
    val deleteTemplateAction: String,
    val saveAsTemplateAction: String,
    val templateNameLabel: String,
    val templateDescLabel: String,
    val templateTitlePatternLabel: String,
    val templateContentLabel: String,
    val templatePlaceholderHint: String,
    val templateSavedToast: String,
    val templateDeletedToast: String
)

@Immutable
data class FeaturesStrings(
    val featuresTitle: String,
    val featuresSubtitle: String,
    val featureDrawingTitle: String,
    val featureDrawingDesc: String,
    val featureVoiceTitle: String,
    val featureVoiceDesc: String,
    val featureTasksTitle: String,
    val featureTasksDesc: String,
    val insertMenuAction: String,
    val addDrawingAction: String,
    val editDrawingAction: String,
    val deleteDrawingAction: String,
    val drawingEditorTitle: String,
    val drawingPenLabel: String,
    val drawingPencilLabel: String,
    val drawingHighlighterLabel: String,
    val drawingEraserLabel: String,
    val drawingGridLabel: String,
    val drawingClearAction: String,
    val drawingClearConfirmTitle: String,
    val drawingClearConfirmMessage: String,
    val drawingDoneAction: String,
    val drawingColorLabel: String,
    val drawingStrokeLabel: String,
    val drawingAddedToast: String,
    val drawingSavedToast: String,
    val drawingRemovedToast: String,
    val drawingErrorToast: String,
    val drawingLabel: String,
    val recordVoiceNoteAction: String,
    val addAudioFileInsteadAction: String,
    val voiceRecordingLabel: String,
    val voicePausedLabel: String,
    val voicePauseAction: String,
    val voiceResumeAction: String,
    val voiceDiscardAction: String,
    val voiceStopAndSaveAction: String,
    val voiceMicPermissionDenied: String,
    val voiceRecordingError: String,
    val voiceOfflineHint: String,
    val voiceRenameAction: String,
    val voiceTitleHint: String,
    val voiceSpeedLabel: String,
    val homeTabNotes: String,
    val homeTabTasks: String,
    val addTaskHint: String,
    val tasksEmptyTitle: String,
    val tasksEmptySubtitle: String,
    val tasksAllTab: String,
    val tasksActiveTab: String,
    val tasksCompletedTab: String,
    val tasksByNoteToggle: String,
    val tasksTargetNoteLabel: String,
    val tasksDefaultNoteTitle: String,
    val tasksOpenNoteAction: String,
    val tasksRenameAction: String,
    val tasksDeleteAction: String,
    val tasksDoneSection: String
)

@Immutable
class PlumeStrings(
    val general: GeneralStrings,
    val vault: VaultSecurityStrings,
    val sync: SyncStorageStrings,
    val appearance: AppearanceOrgStrings,
    val editor: EditorRichStrings,
    val workspace: WorkspaceExportStrings,
    val extras: WidgetTemplateStrings,
    val features: FeaturesStrings
) {
    val appName: String get() = general.appName
    val notesTitle: String get() = general.notesTitle
    val searchHint: String get() = general.searchHint
    val allNotes: String get() = general.allNotes
    val simpleNote: String get() = general.simpleNote
    val markdownNote: String get() = general.markdownNote
    val newSimpleNote: String get() = general.newSimpleNote
    val newMarkdownNote: String get() = general.newMarkdownNote
    val emptyNotesTitle: String get() = general.emptyNotesTitle
    val emptyNotesSubtitle: String get() = general.emptyNotesSubtitle
    val pinnedSection: String get() = general.pinnedSection
    val otherSection: String get() = general.otherSection
    val vaultTitle: String get() = general.vaultTitle
    val syncTitle: String get() = general.syncTitle
    val settingsTitle: String get() = general.settingsTitle
    val untitledNote: String get() = general.untitledNote
    val titlePlaceholder: String get() = general.titlePlaceholder
    val simpleBodyPlaceholder: String get() = general.simpleBodyPlaceholder
    val markdownBodyPlaceholder: String get() = general.markdownBodyPlaceholder
    val previewMode: String get() = general.previewMode
    val editMode: String get() = general.editMode
    val colorLabel: String get() = general.colorLabel
    val tagsLabel: String get() = general.tagsLabel
    val addTagHint: String get() = general.addTagHint
    val pinAction: String get() = general.pinAction
    val unpinAction: String get() = general.unpinAction
    val moveToVault: String get() = general.moveToVault
    val removeFromVault: String get() = general.removeFromVault
    val exportShare: String get() = general.exportShare
    val deleteNote: String get() = general.deleteNote
    val deletedSnackbar: String get() = general.deletedSnackbar
    val undo: String get() = general.undo
    val save: String get() = general.save
    val cancel: String get() = general.cancel
    val confirm: String get() = general.confirm
    val switchModeLabel: String get() = general.switchModeLabel
    val vaultLockedTitle: String get() = vault.vaultLockedTitle
    val vaultSetupTitle: String get() = vault.vaultSetupTitle
    val vaultSetupSubtitle: String get() = vault.vaultSetupSubtitle
    val vaultUnlockSubtitle: String get() = vault.vaultUnlockSubtitle
    val masterPasswordHint: String get() = vault.masterPasswordHint
    val confirmPasswordHint: String get() = vault.confirmPasswordHint
    val passwordMismatch: String get() = vault.passwordMismatch
    val passwordTooShort: String get() = vault.passwordTooShort
    val wrongPassword: String get() = vault.wrongPassword
    val unlockAction: String get() = vault.unlockAction
    val createVaultAction: String get() = vault.createVaultAction
    val unlockBiometric: String get() = vault.unlockBiometric
    val biometricEnabledLabel: String get() = vault.biometricEnabledLabel
    val lockVaultNow: String get() = vault.lockVaultNow
    val vaultEmptyTitle: String get() = vault.vaultEmptyTitle
    val vaultEmptySubtitle: String get() = vault.vaultEmptySubtitle
    val syncNow: String get() = sync.syncNow
    val syncingNow: String get() = sync.syncingNow
    val lastSyncLabel: String get() = sync.lastSyncLabel
    val neverSynced: String get() = sync.neverSynced
    val webDavTitle: String get() = sync.webDavTitle
    val webDavSubtitle: String get() = sync.webDavSubtitle
    val serverUrl: String get() = sync.serverUrl
    val remoteFolder: String get() = sync.remoteFolder
    val username: String get() = sync.username
    val appPassword: String get() = sync.appPassword
    val testConnection: String get() = sync.testConnection
    val safTitle: String get() = sync.safTitle
    val safSubtitle: String get() = sync.safSubtitle
    val chooseFolder: String get() = sync.chooseFolder
    val calDavTitle: String get() = sync.calDavTitle
    val calDavSubtitle: String get() = sync.calDavSubtitle
    val calDavUrl: String get() = sync.calDavUrl
    val googleDriveTitle: String get() = sync.googleDriveTitle
    val googleDriveSubtitle: String get() = sync.googleDriveSubtitle
    val googleDriveFolderLabel: String get() = sync.googleDriveFolderLabel
    val connectGoogleDrive: String get() = sync.connectGoogleDrive
    val disconnectGoogleDrive: String get() = sync.disconnectGoogleDrive
    val backupTitle: String get() = sync.backupTitle
    val exportZipAction: String get() = sync.exportZipAction
    val importZipAction: String get() = sync.importZipAction
    val importFilesAction: String get() = sync.importFilesAction
    val appearanceTitle: String get() = appearance.appearanceTitle
    val themeModeLabel: String get() = appearance.themeModeLabel
    val themeSystem: String get() = appearance.themeSystem
    val themeWarmPaper: String get() = appearance.themeWarmPaper
    val themeCharcoalInk: String get() = appearance.themeCharcoalInk
    val dynamicColorsLabel: String get() = appearance.dynamicColorsLabel
    val languageLabel: String get() = appearance.languageLabel
    val syncLogsTitle: String get() = sync.syncLogsTitle
    val autoSyncLabel: String get() = sync.autoSyncLabel
    val syncVaultEncryptedLabel: String get() = sync.syncVaultEncryptedLabel
    val wordsCount: String get() = general.wordsCount
    val gridView: String get() = general.gridView
    val listView: String get() = general.listView
    val encryptedBadge: String get() = general.encryptedBadge
    val editorSettingsTitle: String get() = appearance.editorSettingsTitle
    val sortOrderLabel: String get() = appearance.sortOrderLabel
    val sortUpdated: String get() = appearance.sortUpdated
    val sortCreated: String get() = appearance.sortCreated
    val sortAlpha: String get() = appearance.sortAlpha
    val fontSizeLabel: String get() = appearance.fontSizeLabel
    val fontSmall: String get() = appearance.fontSmall
    val fontMedium: String get() = appearance.fontMedium
    val fontLarge: String get() = appearance.fontLarge
    val fontStyleLabel: String get() = appearance.fontStyleLabel
    val fontSans: String get() = appearance.fontSans
    val fontSerif: String get() = appearance.fontSerif
    val fontMono: String get() = appearance.fontMono
    val showWordCountLabel: String get() = appearance.showWordCountLabel
    val defaultNoteModeLabel: String get() = appearance.defaultNoteModeLabel
    val askEveryTime: String get() = appearance.askEveryTime
    val syncPolicyTitle: String get() = sync.syncPolicyTitle
    val syncIntervalLabel: String get() = sync.syncIntervalLabel
    val wifiOnlyLabel: String get() = sync.wifiOnlyLabel
    val syncOnLaunchLabel: String get() = sync.syncOnLaunchLabel
    val conflictStrategyLabel: String get() = sync.conflictStrategyLabel
    val conflictKeepBoth: String get() = sync.conflictKeepBoth
    val conflictPreferRemote: String get() = sync.conflictPreferRemote
    val conflictPreferLocal: String get() = sync.conflictPreferLocal
    val conflictKeepBothDesc: String get() = sync.conflictKeepBothDesc
    val conflictPreferRemoteDesc: String get() = sync.conflictPreferRemoteDesc
    val conflictPreferLocalDesc: String get() = sync.conflictPreferLocalDesc
    val vaultSecurityTitle: String get() = vault.vaultSecurityTitle
    val vaultAutoLockLabel: String get() = vault.vaultAutoLockLabel
    val lockImmediate: String get() = vault.lockImmediate
    val lockAfter1Min: String get() = vault.lockAfter1Min
    val lockManual: String get() = vault.lockManual
    val changeVaultPasswordAction: String get() = vault.changeVaultPasswordAction
    val currentPasswordHint: String get() = vault.currentPasswordHint
    val newPasswordHint: String get() = vault.newPasswordHint
    val trashTitle: String get() = appearance.trashTitle
    val trashEmpty: String get() = appearance.trashEmpty
    val restoreAction: String get() = appearance.restoreAction
    val emptyTrashAction: String get() = appearance.emptyTrashAction
    val deleteForeverAction: String get() = appearance.deleteForeverAction
    val propertiesTitle: String get() = editor.propertiesTitle
    val noteFontLabel: String get() = editor.noteFontLabel
    val noteSizeLabel: String get() = editor.noteSizeLabel
    val defaultSettingLabel: String get() = editor.defaultSettingLabel
    val readOnlyLabel: String get() = editor.readOnlyLabel
    val readOnlyActiveBadge: String get() = editor.readOnlyActiveBadge
    val statsLabel: String get() = editor.statsLabel
    val linesCount: String get() = editor.linesCount
    val charsCount: String get() = editor.charsCount
    val createdAtLabel: String get() = editor.createdAtLabel
    val modifiedAtLabel: String get() = editor.modifiedAtLabel
    val fileNameLabel: String get() = editor.fileNameLabel
    val syncStatusLabel: String get() = editor.syncStatusLabel
    val textColorLabel: String get() = editor.textColorLabel
    val highlightColorLabel: String get() = editor.highlightColorLabel
    val textSizeLabel: String get() = editor.textSizeLabel
    val sizeSmallLabel: String get() = editor.sizeSmallLabel
    val sizeNormalLabel: String get() = editor.sizeNormalLabel
    val sizeSubtitleLabel: String get() = editor.sizeSubtitleLabel
    val sizeTitleLabel: String get() = editor.sizeTitleLabel
    val clearFormattingLabel: String get() = editor.clearFormattingLabel
    val undoAction: String get() = editor.undoAction
    val redoAction: String get() = editor.redoAction
    val findInNoteLabel: String get() = editor.findInNoteLabel
    val findPlaceholder: String get() = editor.findPlaceholder
    val selectedCountSuffix: String get() = editor.selectedCountSuffix
    val versionHistoryTitle: String get() = editor.versionHistoryTitle
    val noRevisionsYet: String get() = editor.noRevisionsYet
    val restoreVersionAction: String get() = editor.restoreVersionAction
    val versionRestoredToast: String get() = editor.versionRestoredToast
    val exportPdfAction: String get() = editor.exportPdfAction
    val lineSpacingLabel: String get() = appearance.lineSpacingLabel
    val spacingCompact: String get() = appearance.spacingCompact
    val spacingComfortable: String get() = appearance.spacingComfortable
    val spacingRelaxed: String get() = appearance.spacingRelaxed
    val cardPreviewLinesLabel: String get() = appearance.cardPreviewLinesLabel
    val linesSuffix: String get() = appearance.linesSuffix
    val appBiometricLockLabel: String get() = vault.appBiometricLockLabel
    val appLockedTitle: String get() = vault.appLockedTitle
    val appLockedSubtitle: String get() = vault.appLockedSubtitle
    val smartPasteLabel: String get() = editor.smartPasteLabel
    val smartAutoColorLabel: String get() = editor.smartAutoColorLabel
    val smartColorSuggestionLabel: String get() = editor.smartColorSuggestionLabel
    val smartPasteActionLabel: String get() = editor.smartPasteActionLabel
    val smartPasteAppliedSnackbar: String get() = editor.smartPasteAppliedSnackbar
    val openPrivateNotesAction: String get() = vault.openPrivateNotesAction
    val privateNotesHint: String get() = vault.privateNotesHint
    val secretSearchCodeLabel: String get() = vault.secretSearchCodeLabel
    val secretSearchCodeHint: String get() = vault.secretSearchCodeHint
    val backLabel: String get() = general.backLabel
    val openExternalFile: String get() = workspace.openExternalFile
    val externalFileBadge: String get() = workspace.externalFileBadge
    val externalFileReadOnlyBadge: String get() = workspace.externalFileReadOnlyBadge
    val saveCopyToPlumeAction: String get() = workspace.saveCopyToPlumeAction
    val saveAsAction: String get() = workspace.saveAsAction
    val savedToPlumeToast: String get() = workspace.savedToPlumeToast
    val savedExternalFileToast: String get() = workspace.savedExternalFileToast
    val externalFileWriteError: String get() = workspace.externalFileWriteError
    val viewModeLabel: String get() = appearance.viewModeLabel
    val compactView: String get() = appearance.compactView
    val verticalTabsView: String get() = appearance.verticalTabsView
    val openFilesSection: String get() = workspace.openFilesSection
    val workspaceFolderSection: String get() = workspace.workspaceFolderSection
    val linkMarkdownFolderAction: String get() = workspace.linkMarkdownFolderAction
    val unlinkFolderAction: String get() = workspace.unlinkFolderAction
    val keepFileOpenAction: String get() = workspace.keepFileOpenAction
    val unkeepFileOpenAction: String get() = workspace.unkeepFileOpenAction
    val keptOpenBadge: String get() = workspace.keptOpenBadge
    val newFileInFolderAction: String get() = workspace.newFileInFolderAction
    val openInEditorAction: String get() = workspace.openInEditorAction
    val selectTabPrompt: String get() = workspace.selectTabPrompt
    val workspaceEmptyFolder: String get() = workspace.workspaceEmptyFolder
    val widgetConfigTitle: String get() = extras.widgetConfigTitle
    val widgetConfigPickNote: String get() = extras.widgetConfigPickNote
    val widgetConfigStyle: String get() = extras.widgetConfigStyle
    val widgetStylePaper: String get() = extras.widgetStylePaper
    val widgetStyleColor: String get() = extras.widgetStyleColor
    val widgetConfigNoNotes: String get() = extras.widgetConfigNoNotes
    val renameTabAction: String get() = workspace.renameTabAction
    val openFullEditorAction: String get() = workspace.openFullEditorAction
    val tabTitleLabel: String get() = workspace.tabTitleLabel
    val exportFormatTitle: String get() = workspace.exportFormatTitle
    val exportFormatMd: String get() = workspace.exportFormatMd
    val exportFormatMdDesc: String get() = workspace.exportFormatMdDesc
    val exportFormatRtf: String get() = workspace.exportFormatRtf
    val exportFormatRtfDesc: String get() = workspace.exportFormatRtfDesc
    val exportFormatHtml: String get() = workspace.exportFormatHtml
    val exportFormatHtmlDesc: String get() = workspace.exportFormatHtmlDesc
    val exportFormatPdf: String get() = workspace.exportFormatPdf
    val exportFormatPdfDesc: String get() = workspace.exportFormatPdfDesc
    val exportFormatTxt: String get() = workspace.exportFormatTxt
    val exportFormatTxtDesc: String get() = workspace.exportFormatTxtDesc
    val saveFileAction: String get() = workspace.saveFileAction
    val shareAction: String get() = workspace.shareAction
    val exportSavedToast: String get() = workspace.exportSavedToast
    val exportErrorToast: String get() = workspace.exportErrorToast
    val aboutTitle: String get() = general.aboutTitle
    val aboutDescription: String get() = general.aboutDescription
    val aboutAuthorLabel: String get() = general.aboutAuthorLabel
    val aboutVersionLabel: String get() = general.aboutVersionLabel
    val newChecklistNote: String get() = editor.newChecklistNote
    val checklistModeLabel: String get() = editor.checklistModeLabel
    val textModeLabel: String get() = editor.textModeLabel
    val addChecklistItem: String get() = editor.addChecklistItem
    val checklistItemHint: String get() = editor.checklistItemHint
    val checkedItemsSection: String get() = editor.checkedItemsSection
    val uncheckAllAction: String get() = editor.uncheckAllAction
    val deleteCheckedAction: String get() = editor.deleteCheckedAction
    val widgetConfigFilterAll: String get() = extras.widgetConfigFilterAll
    val widgetConfigFilterChecklists: String get() = extras.widgetConfigFilterChecklists
    val widgetHideCheckedLabel: String get() = extras.widgetHideCheckedLabel
    val widgetShowProgressLabel: String get() = extras.widgetShowProgressLabel
    val sortUpdatedDesc: String get() = appearance.sortUpdatedDesc
    val sortUpdatedAsc: String get() = appearance.sortUpdatedAsc
    val sortCreatedDesc: String get() = appearance.sortCreatedDesc
    val sortCreatedAsc: String get() = appearance.sortCreatedAsc
    val sortTitleAsc: String get() = appearance.sortTitleAsc
    val sortTitleDesc: String get() = appearance.sortTitleDesc
    val sortColor: String get() = appearance.sortColor
    val sortSheetTitle: String get() = appearance.sortSheetTitle
    val sortGeneralSection: String get() = appearance.sortGeneralSection
    val sortChronologySection: String get() = appearance.sortChronologySection
    val alwaysPinFirstLabel: String get() = appearance.alwaysPinFirstLabel
    val colorLabelsTitle: String get() = appearance.colorLabelsTitle
    val colorLabelsSubtitle: String get() = appearance.colorLabelsSubtitle
    val colorLabelsResetAction: String get() = appearance.colorLabelsResetAction
    val colorLabelsResetDone: String get() = appearance.colorLabelsResetDone
    val fromTemplateAction: String get() = extras.fromTemplateAction
    val templatesLibraryTitle: String get() = extras.templatesLibraryTitle
    val templatesBuiltInSection: String get() = extras.templatesBuiltInSection
    val templatesCustomSection: String get() = extras.templatesCustomSection
    val templatesCustomEmpty: String get() = extras.templatesCustomEmpty
    val newCustomTemplateAction: String get() = extras.newCustomTemplateAction
    val editTemplateAction: String get() = extras.editTemplateAction
    val duplicateTemplateAction: String get() = extras.duplicateTemplateAction
    val deleteTemplateAction: String get() = extras.deleteTemplateAction
    val saveAsTemplateAction: String get() = extras.saveAsTemplateAction
    val templateNameLabel: String get() = extras.templateNameLabel
    val templateDescLabel: String get() = extras.templateDescLabel
    val templateTitlePatternLabel: String get() = extras.templateTitlePatternLabel
    val templateContentLabel: String get() = extras.templateContentLabel
    val templatePlaceholderHint: String get() = extras.templatePlaceholderHint
    val templateSavedToast: String get() = extras.templateSavedToast
    val templateDeletedToast: String get() = extras.templateDeletedToast
    val findPrevLabel: String get() = editor.findPrevLabel
    val findNextLabel: String get() = editor.findNextLabel
    val findNoMatches: String get() = editor.findNoMatches
    val addImageAction: String get() = editor.addImageAction
    val pickFromGalleryAction: String get() = editor.pickFromGalleryAction
    val takePhotoAction: String get() = editor.takePhotoAction
    val cameraPermissionDenied: String get() = editor.cameraPermissionDenied
    val imageAddedToast: String get() = editor.imageAddedToast
    val imageRemovedToast: String get() = editor.imageRemovedToast
    val imageImportError: String get() = editor.imageImportError
    val attachmentsLabel: String get() = editor.attachmentsLabel
    val insertInMarkdownAction: String get() = editor.insertInMarkdownAction
    val shareImageAction: String get() = editor.shareImageAction
    val deleteImageAction: String get() = editor.deleteImageAction
    val vaultLockedImageNotice: String get() = editor.vaultLockedImageNotice
    val shiftImageDownAction: String get() = editor.shiftImageDownAction
    val fullscreenImageAction: String get() = editor.fullscreenImageAction
    val pasteImageFromClipboardAction: String get() = editor.pasteImageFromClipboardAction
    val downloadImageAction: String get() = editor.downloadImageAction
    val imageDownloadedToast: String get() = editor.imageDownloadedToast
    val imageDownloadError: String get() = editor.imageDownloadError
    val copyImageAction: String get() = editor.copyImageAction
    val imageCopiedToast: String get() = editor.imageCopiedToast
    val copyShortAction: String get() = editor.copyShortAction
    val cutShortAction: String get() = editor.cutShortAction
    val pasteShortAction: String get() = editor.pasteShortAction
    val openLinkAction: String get() = editor.openLinkAction
    val copyLinkAction: String get() = editor.copyLinkAction
    val linkCopiedToast: String get() = editor.linkCopiedToast
    val insertLinkAction: String get() = editor.insertLinkAction
    val editLinkAction: String get() = editor.editLinkAction
    val removeLinkAction: String get() = editor.removeLinkAction
    val linkLabelHint: String get() = editor.linkLabelHint
    val linkUrlHint: String get() = editor.linkUrlHint
    val applyAction: String get() = editor.applyAction
    val markdownSourceModeLabel: String get() = editor.markdownSourceModeLabel
    val visualEditorModeLabel: String get() = editor.visualEditorModeLabel
    val addAudioAction: String get() = editor.addAudioAction
    val audioAddedToast: String get() = editor.audioAddedToast
    val audioRemovedToast: String get() = editor.audioRemovedToast
    val audioImportError: String get() = editor.audioImportError
    val audioBlockLabel: String get() = editor.audioBlockLabel
    val calloutInfoLabel: String get() = editor.calloutInfoLabel
    val calloutWarningLabel: String get() = editor.calloutWarningLabel
    val calloutTipLabel: String get() = editor.calloutTipLabel
    val codeBlockLabel: String get() = editor.codeBlockLabel
    val dividerLabel: String get() = editor.dividerLabel
    val moveBlockUp: String get() = editor.moveBlockUp
    val moveBlockDown: String get() = editor.moveBlockDown
    val deleteBlock: String get() = editor.deleteBlock
    val sectionNotFoundNotice: String get() = editor.sectionNotFoundNotice

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlumeStrings) return false
        return general == other.general &&
            vault == other.vault &&
            sync == other.sync &&
            appearance == other.appearance &&
            editor == other.editor &&
            workspace == other.workspace &&
            extras == other.extras &&
            features == other.features
    }

    override fun hashCode(): Int {
        var result = general.hashCode()
        result = 31 * result + vault.hashCode()
        result = 31 * result + sync.hashCode()
        result = 31 * result + appearance.hashCode()
        result = 31 * result + editor.hashCode()
        result = 31 * result + workspace.hashCode()
        result = 31 * result + extras.hashCode()
        result = 31 * result + features.hashCode()
        return result
    }
}

val FrenchStrings = PlumeStrings(
    general = GeneralStrings(
        appName = "Plume",
        notesTitle = "Mes notes",
        searchHint = "Rechercher une note, un #tag…",
        allNotes = "Toutes",
        simpleNote = "Simple",
        markdownNote = "Markdown",
        newSimpleNote = "Note simple",
        newMarkdownNote = "Note Markdown",
        emptyNotesTitle = "Votre carnet est vierge",
        emptyNotesSubtitle = "Créez une note simple façon Simplenote ou un document Markdown (.md) synchronisable via dossier local, WebDAV ou Google Drive.",
        pinnedSection = "Épinglées",
        otherSection = "Notes",
        vaultTitle = "Coffre privé",
        syncTitle = "Synchro & Paramètres",
        settingsTitle = "Paramètres",
        untitledNote = "Note sans titre",
        titlePlaceholder = "Titre de la note…",
        simpleBodyPlaceholder = "Écrivez librement votre note…",
        markdownBodyPlaceholder = "# Titre\n\nÉcrivez en **Markdown**…\n- [ ] Tâche à faire",
        previewMode = "Aperçu",
        editMode = "Éditer",
        colorLabel = "Couleur",
        tagsLabel = "Étiquettes",
        addTagHint = "Ajouter un tag…",
        pinAction = "Épingler",
        unpinAction = "Désépingler",
        moveToVault = "Masquer dans le coffre",
        removeFromVault = "Sortir du coffre",
        exportShare = "Exporter / Partager",
        deleteNote = "Supprimer",
        deletedSnackbar = "Note mise à la corbeille",
        undo = "Annuler",
        save = "Enregistrer",
        cancel = "Annuler",
        confirm = "Confirmer",
        switchModeLabel = "Format",
        wordsCount = "mots",
        gridView = "Grille",
        listView = "Liste",
        encryptedBadge = "AES-256",
        backLabel = "Retour",
        aboutTitle = "À propos",
        aboutDescription = "Carnet de notes hors ligne minimaliste : texte enrichi, Markdown, coffre-fort chiffré AES-256 et synchronisation libre.",
        aboutAuthorLabel = "Créé par",
        aboutVersionLabel = "Version"
    ),
    vault = VaultSecurityStrings(
        vaultLockedTitle = "Coffre masqué verrouillé",
        vaultSetupTitle = "Protéger le coffre privé",
        vaultSetupSubtitle = "Vos notes masquées sont chiffrées en AES-256-GCM. Ce mot de passe ne peut pas être récupéré en cas d'oubli.",
        vaultUnlockSubtitle = "Entrez votre mot de passe maître pour déchiffrer vos notes masquées.",
        masterPasswordHint = "Mot de passe maître",
        confirmPasswordHint = "Confirmer le mot de passe",
        passwordMismatch = "Les mots de passe ne correspondent pas.",
        passwordTooShort = "Utilisez au moins 6 caractères.",
        wrongPassword = "Mot de passe incorrect.",
        unlockAction = "Déverrouiller",
        createVaultAction = "Créer le coffre chiffré",
        unlockBiometric = "Déverrouiller par biométrie",
        biometricEnabledLabel = "Déverrouillage biométrique rapide",
        lockVaultNow = "Verrouiller le coffre",
        vaultEmptyTitle = "Aucune note dans le coffre",
        vaultEmptySubtitle = "Ajoutez une note secrète ici ou masquez une note existante depuis son éditeur.",
        vaultSecurityTitle = "Sécurité du coffre",
        vaultAutoLockLabel = "Verrouillage automatique",
        lockImmediate = "Immédiat",
        lockAfter1Min = "1 minute",
        lockManual = "Manuel",
        changeVaultPasswordAction = "Changer le mot de passe maître",
        currentPasswordHint = "Mot de passe actuel",
        newPasswordHint = "Nouveau mot de passe",
        appBiometricLockLabel = "Verrouiller l'app par biométrie",
        appLockedTitle = "Plume est verrouillée",
        appLockedSubtitle = "Authentifiez-vous pour accéder à vos notes.",
        openPrivateNotesAction = "Accéder aux notes privées",
        privateNotesHint = "Astuce : double-tap ou appui long sur « Plume » en haut de l'accueil, ou saisissez ce code dans la barre de recherche.",
        secretSearchCodeLabel = "Mot-clé ou code secret (recherche)",
        secretSearchCodeHint = "Ex. /pv ou 0407 (vide = désactivé)"
    ),
    sync = SyncStorageStrings(
        syncNow = "Synchroniser maintenant",
        syncingNow = "Synchronisation en cours…",
        lastSyncLabel = "Dernière synchro :",
        neverSynced = "Jamais synchronisé",
        webDavTitle = "WebDAV / Nextcloud",
        webDavSubtitle = "Synchronise vos fichiers .md et .txt directement sur votre Drive pour les ouvrir sur ordinateur.",
        serverUrl = "URL du serveur WebDAV",
        remoteFolder = "Dossier distant",
        username = "Identifiant / E-mail",
        appPassword = "Mot de passe d'application",
        testConnection = "Tester la connexion",
        safTitle = "Dossier synchronisé (SAF)",
        safSubtitle = "Sélectionnez un dossier local ou un dossier partagé exposé par Android (SAF / DAVx5).",
        chooseFolder = "Choisir un dossier",
        calDavTitle = "CalDAV (VJOURNAL)",
        calDavSubtitle = "Synchronisation optionnelle des notes au format standard iCalendar VJOURNAL.",
        calDavUrl = "URL de collection CalDAV",
        googleDriveTitle = "Google Drive (Optionnel)",
        googleDriveSubtitle = "Sauvegarde et synchronise un dossier dédié sur votre Google Drive.",
        googleDriveFolderLabel = "Dossier Google Drive",
        connectGoogleDrive = "Connecter Google Drive",
        disconnectGoogleDrive = "Déconnecter",
        backupTitle = "Sauvegarde & Exportation locale",
        exportZipAction = "Exporter .ZIP",
        importZipAction = "Restaurer .ZIP",
        importFilesAction = "Importer .md / .txt",
        syncLogsTitle = "Journal de synchronisation",
        autoSyncLabel = "Synchronisation automatique en arrière-plan",
        syncVaultEncryptedLabel = "Inclure le coffre chiffré (.enc) dans la synchro",
        syncPolicyTitle = "Politique de synchronisation",
        syncIntervalLabel = "Fréquence automatique",
        wifiOnlyLabel = "Synchroniser uniquement en Wi-Fi",
        syncOnLaunchLabel = "Synchroniser à l’ouverture et au retour dans Plume",
        conflictStrategyLabel = "En cas de conflit d'édition",
        conflictKeepBoth = "Garder les deux",
        conflictPreferRemote = "Priorité serveur",
        conflictPreferLocal = "Priorité locale",
        conflictKeepBothDesc = "Si une note a été modifiée des deux côtés, conserve les deux versions du texte (copie de conflit). Les métadonnées les plus récentes sont fusionnées note par note.",
        conflictPreferRemoteDesc = "En cas de conflit, remplace la copie locale par celle du dossier/serveur.",
        conflictPreferLocalDesc = "En cas de conflit, écrase le dossier/serveur avec la version de cet appareil."
    ),
    appearance = AppearanceOrgStrings(
        appearanceTitle = "Apparence & Langue",
        themeModeLabel = "Thème",
        themeSystem = "Système",
        themeWarmPaper = "Papier",
        themeCharcoalInk = "Nocturne",
        dynamicColorsLabel = "Couleurs dynamiques (Material You)",
        languageLabel = "Langue de l'interface",
        editorSettingsTitle = "Éditeur & Organisation",
        sortOrderLabel = "Tri des notes",
        sortUpdated = "Modification",
        sortCreated = "Création",
        sortAlpha = "A → Z",
        fontSizeLabel = "Taille du texte",
        fontSmall = "Petite",
        fontMedium = "Normale",
        fontLarge = "Grande",
        fontStyleLabel = "Police de l'éditeur",
        fontSans = "Moderne",
        fontSerif = "Éditorial",
        fontMono = "Monospace",
        showWordCountLabel = "Afficher le compteur de mots",
        defaultNoteModeLabel = "Mode par défaut au bouton +",
        askEveryTime = "Choisir",
        trashTitle = "Corbeille",
        trashEmpty = "La corbeille est vide",
        restoreAction = "Restaurer",
        emptyTrashAction = "Vider la corbeille",
        deleteForeverAction = "Supprimer",
        lineSpacingLabel = "Interligne",
        spacingCompact = "Compact",
        spacingComfortable = "Confort",
        spacingRelaxed = "Aéré",
        cardPreviewLinesLabel = "Aperçu des cartes (lignes)",
        linesSuffix = "lignes",
        viewModeLabel = "Mode d'affichage",
        compactView = "Condensé",
        verticalTabsView = "Onglets verticaux",
        sortUpdatedDesc = "Modification récente",
        sortUpdatedAsc = "Modification ancienne",
        sortCreatedDesc = "Création récente",
        sortCreatedAsc = "Création ancienne",
        sortTitleAsc = "Titre A → Z",
        sortTitleDesc = "Titre Z → A",
        sortColor = "Par couleur",
        sortSheetTitle = "Trier les notes",
        sortGeneralSection = "Général",
        sortChronologySection = "Chronologie",
        alwaysPinFirstLabel = "Toujours afficher les notes épinglées en premier",
        colorLabelsTitle = "Libellés des couleurs",
        colorLabelsSubtitle = "Associez facultativement un nom personnalisé à chaque couleur.",
        colorLabelsResetAction = "Réinitialiser les libellés",
        colorLabelsResetDone = "Libellés des couleurs réinitialisés"
    ),
    editor = EditorRichStrings(
        propertiesTitle = "Propriétés de la note",
        noteFontLabel = "Police de cette note",
        noteSizeLabel = "Taille du texte (note)",
        defaultSettingLabel = "Défaut",
        readOnlyLabel = "Verrouiller en lecture seule",
        readOnlyActiveBadge = "Lecture seule",
        statsLabel = "Statistiques & Infos",
        linesCount = "lignes",
        charsCount = "car.",
        createdAtLabel = "Créée le",
        modifiedAtLabel = "Modifiée le",
        fileNameLabel = "Fichier",
        syncStatusLabel = "Synchronisation",
        textColorLabel = "Couleur du texte",
        highlightColorLabel = "Surlignage",
        textSizeLabel = "Taille du texte",
        sizeSmallLabel = "Petit",
        sizeNormalLabel = "Texte normal",
        sizeSubtitleLabel = "Sous-titre",
        sizeTitleLabel = "Titre",
        clearFormattingLabel = "Effacer le style",
        undoAction = "Annuler",
        redoAction = "Rétablir",
        findInNoteLabel = "Rechercher dans la note",
        findPlaceholder = "Chercher un mot…",
        findPrevLabel = "Occurrence précédente",
        findNextLabel = "Occurrence suivante",
        findNoMatches = "0 résultat",
        selectedCountSuffix = "sélectionnée(s)",
        versionHistoryTitle = "Historique des versions",
        noRevisionsYet = "Aucune version archivée pour le moment.",
        restoreVersionAction = "Restaurer",
        versionRestoredToast = "Version restaurée",
        exportPdfAction = "Exporter en PDF",
        smartPasteLabel = "Collage intelligent (garder la mise en forme)",
        smartAutoColorLabel = "Coloriage intelligent des notes (selon #tags / contenu)",
        smartColorSuggestionLabel = "Suggestion intelligente",
        smartPasteActionLabel = "Collage intelligent",
        smartPasteAppliedSnackbar = "Mise en forme collée proprement",
        newChecklistNote = "Checklist",
        checklistModeLabel = "Mode checklist",
        textModeLabel = "Mode texte",
        addChecklistItem = "Ajouter un élément",
        checklistItemHint = "Nouvel élément…",
        checkedItemsSection = "Cochés",
        uncheckAllAction = "Tout décocher",
        deleteCheckedAction = "Supprimer les cochés",
        addImageAction = "Ajouter une image",
        pickFromGalleryAction = "Choisir dans la galerie",
        takePhotoAction = "Prendre une photo",
        cameraPermissionDenied = "Autorisation caméra refusée",
        imageAddedToast = "Image ajoutée",
        imageRemovedToast = "Image supprimée",
        imageImportError = "Impossible d'importer l'image",
        attachmentsLabel = "Images jointes",
        insertInMarkdownAction = "Insérer dans la note",
        shareImageAction = "Partager l'image",
        deleteImageAction = "Supprimer l'image",
        vaultLockedImageNotice = "Déverrouillez le coffre pour afficher cette image",
        shiftImageDownAction = "Ligne avant",
        fullscreenImageAction = "Plein écran",
        pasteImageFromClipboardAction = "Coller depuis le presse-papiers",
        downloadImageAction = "Télécharger l'image",
        imageDownloadedToast = "Image enregistrée dans Téléchargements",
        imageDownloadError = "Impossible de télécharger l'image",
        copyImageAction = "Copier l'image",
        imageCopiedToast = "Image copiée dans le presse-papiers",
        copyShortAction = "Copier",
        cutShortAction = "Couper",
        pasteShortAction = "Coller",
        openLinkAction = "Ouvrir",
        copyLinkAction = "Copier le lien",
        linkCopiedToast = "Lien copié",
        insertLinkAction = "Insérer un lien",
        editLinkAction = "Modifier le lien",
        removeLinkAction = "Retirer le lien",
        linkLabelHint = "Texte affiché",
        linkUrlHint = "Adresse (ex. google.com)",
        applyAction = "Appliquer",
        markdownSourceModeLabel = "Convertir en source Markdown",
        visualEditorModeLabel = "Revenir à l'éditeur visuel",
        addAudioAction = "Ajouter un audio",
        audioAddedToast = "Audio ajouté",
        audioRemovedToast = "Audio supprimé",
        audioImportError = "Impossible d'importer l'audio",
        audioBlockLabel = "Audio",
        calloutInfoLabel = "Info",
        calloutWarningLabel = "Attention",
        calloutTipLabel = "Astuce",
        codeBlockLabel = "Bloc de code",
        dividerLabel = "Séparateur",
        moveBlockUp = "Monter le bloc",
        moveBlockDown = "Descendre le bloc",
        deleteBlock = "Supprimer le bloc",
        sectionNotFoundNotice = "Section cible introuvable ou supprimée"
    ),
    workspace = WorkspaceExportStrings(
        openExternalFile = "Ouvrir un fichier .md / .txt",
        externalFileBadge = "Fichier externe",
        externalFileReadOnlyBadge = "Lecture seule — enregistrer une copie",
        saveCopyToPlumeAction = "Enregistrer dans Plume",
        saveAsAction = "Enregistrer sous…",
        savedToPlumeToast = "Copie enregistrée dans Plume",
        savedExternalFileToast = "Fichier enregistré",
        externalFileWriteError = "Fichier protégé en écriture : utilisez Enregistrer sous ou Enregistrer dans Plume",
        openFilesSection = "Fichiers ouverts",
        workspaceFolderSection = "Dossier lié",
        linkMarkdownFolderAction = "Lier un dossier .md",
        unlinkFolderAction = "Délier",
        keepFileOpenAction = "Garder ouvert à l'accueil",
        unkeepFileOpenAction = "Retirer de l'accueil",
        keptOpenBadge = "Gardé ouvert",
        newFileInFolderAction = "Nouveau .md",
        openInEditorAction = "Éditer",
        selectTabPrompt = "Sélectionnez un onglet pour lire ou modifier la note.",
        workspaceEmptyFolder = "Aucun fichier .md ou .txt dans ce dossier.",
        renameTabAction = "Renommer l'onglet",
        openFullEditorAction = "Ouvrir l'éditeur complet",
        tabTitleLabel = "Titre de la note",
        exportFormatTitle = "Exporter la note",
        exportFormatMd = "Markdown (.md)",
        exportFormatMdDesc = "Conserve titres, gras, italique, surlignage et listes",
        exportFormatRtf = "Document RTF (.rtf)",
        exportFormatRtfDesc = "Éditable avec mise en forme et images intégrées",
        exportFormatHtml = "Page Web HTML (.html)",
        exportFormatHtmlDesc = "Conserve toute la mise en page, couleurs et polices",
        exportFormatPdf = "Document PDF (.pdf)",
        exportFormatPdfDesc = "Mise en page figée prête à imprimer ou partager",
        exportFormatTxt = "Texte brut (.txt)",
        exportFormatTxtDesc = "Texte simple sans mise en forme",
        saveFileAction = "Enregistrer",
        shareAction = "Partager",
        exportSavedToast = "Note exportée",
        exportErrorToast = "Impossible d'exporter le fichier"
    ),
    extras = WidgetTemplateStrings(
        widgetConfigTitle = "Configurer le widget",
        widgetConfigPickNote = "Note à afficher en plein écran",
        widgetConfigStyle = "Apparence du widget",
        widgetStylePaper = "Feuille claire / sombre",
        widgetStyleColor = "Couleur pleine (Post-it)",
        widgetConfigNoNotes = "Aucune note disponible. Créez d'abord une note dans Plume.",
        widgetConfigFilterAll = "Toutes",
        widgetConfigFilterChecklists = "Checklists",
        widgetHideCheckedLabel = "Masquer cochés",
        widgetShowProgressLabel = "Compteur X/Y",
        fromTemplateAction = "Depuis un modèle",
        templatesLibraryTitle = "Modèles de notes",
        templatesBuiltInSection = "Modèles intégrés",
        templatesCustomSection = "Mes modèles",
        templatesCustomEmpty = "Aucun modèle personnalisé. Créez-en un ou enregistrez une note comme modèle.",
        newCustomTemplateAction = "Nouveau modèle",
        editTemplateAction = "Modifier",
        duplicateTemplateAction = "Dupliquer",
        deleteTemplateAction = "Supprimer",
        saveAsTemplateAction = "Enregistrer comme modèle",
        templateNameLabel = "Nom du modèle",
        templateDescLabel = "Description (optionnel)",
        templateTitlePatternLabel = "Modèle de titre",
        templateContentLabel = "Contenu du modèle",
        templatePlaceholderHint = "Astuce : {{date}} et {{time}} sont remplis automatiquement.",
        templateSavedToast = "Modèle enregistré",
        templateDeletedToast = "Modèle supprimé"
    ),
    features = FeaturesStrings(
        featuresTitle = "Fonctionnalités",
        featuresSubtitle = "Masquez ou affichez ces modules sans jamais supprimer vos données existantes.",
        featureDrawingTitle = "Dessin",
        featureDrawingDesc = "Toile de dessin et croquis dans les notes",
        featureVoiceTitle = "Notes vocales",
        featureVoiceDesc = "Enregistreur audio hors ligne et lecteur enrichi",
        featureTasksTitle = "Tâches",
        featureTasksDesc = "Onglet Tâches dédié et listes à cocher",
        insertMenuAction = "Insérer",
        addDrawingAction = "Dessin",
        editDrawingAction = "Modifier le dessin",
        deleteDrawingAction = "Supprimer le dessin",
        drawingEditorTitle = "Dessin",
        drawingPenLabel = "Stylo",
        drawingPencilLabel = "Crayon",
        drawingHighlighterLabel = "Surligneur",
        drawingEraserLabel = "Gomme",
        drawingGridLabel = "Grille",
        drawingClearAction = "Tout effacer",
        drawingClearConfirmTitle = "Effacer le dessin ?",
        drawingClearConfirmMessage = "Tous les traits seront effacés de cette toile.",
        drawingDoneAction = "Terminer",
        drawingColorLabel = "Couleur",
        drawingStrokeLabel = "Épaisseur",
        drawingAddedToast = "Dessin ajouté",
        drawingSavedToast = "Dessin mis à jour",
        drawingRemovedToast = "Dessin supprimé",
        drawingErrorToast = "Impossible d'enregistrer le dessin",
        drawingLabel = "Dessin",
        recordVoiceNoteAction = "Enregistrer une note vocale",
        addAudioFileInsteadAction = "Ajouter un fichier audio",
        voiceRecordingLabel = "Enregistrement",
        voicePausedLabel = "En pause",
        voicePauseAction = "Pause",
        voiceResumeAction = "Reprendre",
        voiceDiscardAction = "Annuler",
        voiceStopAndSaveAction = "Arrêter et enregistrer",
        voiceMicPermissionDenied = "Autorisation microphone refusée",
        voiceRecordingError = "Impossible de démarrer l'enregistrement audio",
        voiceOfflineHint = "Enregistrement local hors ligne (M4A)",
        voiceRenameAction = "Renommer l'audio",
        voiceTitleHint = "Titre de la note vocale",
        voiceSpeedLabel = "Vitesse",
        homeTabNotes = "Notes",
        homeTabTasks = "Tâches",
        addTaskHint = "Ajouter une tâche…",
        tasksEmptyTitle = "Rien à faire",
        tasksEmptySubtitle = "Ajoutez une tâche ci-dessus ou utilisez des cases à cocher dans n'importe quelle note.",
        tasksAllTab = "Toutes",
        tasksActiveTab = "À faire",
        tasksCompletedTab = "Terminées",
        tasksByNoteToggle = "Par note",
        tasksTargetNoteLabel = "Note cible",
        tasksDefaultNoteTitle = "Tâches",
        tasksOpenNoteAction = "Ouvrir la note",
        tasksRenameAction = "Modifier la tâche",
        tasksDeleteAction = "Supprimer la tâche",
        tasksDoneSection = "Terminées"
    )
)

val EnglishStrings = PlumeStrings(
    general = GeneralStrings(
        appName = "Plume",
        notesTitle = "My Notes",
        searchHint = "Search notes, #tags…",
        allNotes = "All",
        simpleNote = "Simple",
        markdownNote = "Markdown",
        newSimpleNote = "Simple note",
        newMarkdownNote = "Markdown note",
        emptyNotesTitle = "Your notebook is empty",
        emptyNotesSubtitle = "Create a fast plain note or a Markdown (.md) document ready to sync with your Drive.",
        pinnedSection = "Pinned",
        otherSection = "Notes",
        vaultTitle = "Hidden Vault",
        syncTitle = "Sync & Settings",
        settingsTitle = "Settings",
        untitledNote = "Untitled note",
        titlePlaceholder = "Note title…",
        simpleBodyPlaceholder = "Write your note freely…",
        markdownBodyPlaceholder = "# Heading\n\nWrite in **Markdown**…\n- [ ] Task item",
        previewMode = "Preview",
        editMode = "Edit",
        colorLabel = "Color",
        tagsLabel = "Tags",
        addTagHint = "Add tag…",
        pinAction = "Pin",
        unpinAction = "Unpin",
        moveToVault = "Hide in vault",
        removeFromVault = "Move out of vault",
        exportShare = "Export / Share",
        deleteNote = "Delete",
        deletedSnackbar = "Moved to trash",
        undo = "Undo",
        save = "Save",
        cancel = "Cancel",
        confirm = "Confirm",
        switchModeLabel = "Format",
        wordsCount = "words",
        gridView = "Grid",
        listView = "List",
        encryptedBadge = "AES-256",
        backLabel = "Back",
        aboutTitle = "About",
        aboutDescription = "Minimalist offline-first notebook: rich text, Markdown, AES-256 encrypted vault, and flexible sync.",
        aboutAuthorLabel = "Created by",
        aboutVersionLabel = "Version"
    ),
    vault = VaultSecurityStrings(
        vaultLockedTitle = "Hidden Vault Locked",
        vaultSetupTitle = "Protect Hidden Vault",
        vaultSetupSubtitle = "Hidden notes are encrypted using AES-256-GCM. If you forget this password, vault notes cannot be recovered.",
        vaultUnlockSubtitle = "Enter your master password to decrypt your hidden notes.",
        masterPasswordHint = "Master password",
        confirmPasswordHint = "Confirm password",
        passwordMismatch = "Passwords do not match.",
        passwordTooShort = "Use at least 6 characters.",
        wrongPassword = "Incorrect password.",
        unlockAction = "Unlock",
        createVaultAction = "Create Encrypted Vault",
        unlockBiometric = "Unlock with Biometrics",
        biometricEnabledLabel = "Quick biometric unlock",
        lockVaultNow = "Lock Vault",
        vaultEmptyTitle = "No notes in vault",
        vaultEmptySubtitle = "Create a private note here or hide an existing note from its editor.",
        vaultSecurityTitle = "Vault Security",
        vaultAutoLockLabel = "Auto-lock vault",
        lockImmediate = "Immediate",
        lockAfter1Min = "1 minute",
        lockManual = "Manual",
        changeVaultPasswordAction = "Change master password",
        currentPasswordHint = "Current password",
        newPasswordHint = "New password",
        appBiometricLockLabel = "Biometric app lock",
        appLockedTitle = "Plume is locked",
        appLockedSubtitle = "Authenticate to access your notes.",
        openPrivateNotesAction = "Open private notes",
        privateNotesHint = "Tip: double-tap or long-press \"Plume\" at the top of the home screen, or type this code in the search bar.",
        secretSearchCodeLabel = "Secret search keyword / code",
        secretSearchCodeHint = "e.g. /pv or 0407 (empty = disabled)"
    ),
    sync = SyncStorageStrings(
        syncNow = "Sync now",
        syncingNow = "Syncing…",
        lastSyncLabel = "Last sync:",
        neverSynced = "Never synced",
        webDavTitle = "WebDAV / Nextcloud",
        webDavSubtitle = "Syncs .md and .txt files directly to your Drive so you can open them on your PC.",
        serverUrl = "WebDAV Server URL",
        remoteFolder = "Remote folder",
        username = "Username / Email",
        appPassword = "App password",
        testConnection = "Test connection",
        safTitle = "Synced Folder (SAF)",
        safSubtitle = "Pick a local folder or a shared folder exposed by Android (SAF / DAVx5).",
        chooseFolder = "Choose folder",
        calDavTitle = "CalDAV (VJOURNAL)",
        calDavSubtitle = "Optional note sync using standard iCalendar VJOURNAL entries.",
        calDavUrl = "CalDAV collection URL",
        googleDriveTitle = "Google Drive (Optional)",
        googleDriveSubtitle = "Back up and sync a dedicated folder on your Google Drive.",
        googleDriveFolderLabel = "Google Drive folder",
        connectGoogleDrive = "Connect Google Drive",
        disconnectGoogleDrive = "Disconnect",
        backupTitle = "Local Backup & Export",
        exportZipAction = "Export .ZIP",
        importZipAction = "Restore .ZIP",
        importFilesAction = "Import .md / .txt",
        syncLogsTitle = "Sync log",
        autoSyncLabel = "Automatic background sync",
        syncVaultEncryptedLabel = "Include encrypted vault (.enc) in sync",
        syncPolicyTitle = "Sync Policy",
        syncIntervalLabel = "Auto-sync interval",
        wifiOnlyLabel = "Sync over Wi-Fi only",
        syncOnLaunchLabel = "Sync on launch and return to Plume",
        conflictStrategyLabel = "On edit conflict",
        conflictKeepBoth = "Keep both",
        conflictPreferRemote = "Prefer server",
        conflictPreferLocal = "Prefer local",
        conflictKeepBothDesc = "If a note changed on both sides, keeps both text versions (conflict copy). Newest metadata is merged per note.",
        conflictPreferRemoteDesc = "On conflict, replaces the local copy with the remote folder/server version.",
        conflictPreferLocalDesc = "On conflict, overwrites the remote folder/server with this device's version."
    ),
    appearance = AppearanceOrgStrings(
        appearanceTitle = "Appearance & Language",
        themeModeLabel = "Theme",
        themeSystem = "System",
        themeWarmPaper = "Warm Paper",
        themeCharcoalInk = "Charcoal Ink",
        dynamicColorsLabel = "Dynamic Colors (Material You)",
        languageLabel = "Interface language",
        editorSettingsTitle = "Editor & Organization",
        sortOrderLabel = "Sort notes by",
        sortUpdated = "Modified",
        sortCreated = "Created",
        sortAlpha = "A → Z",
        fontSizeLabel = "Text size",
        fontSmall = "Small",
        fontMedium = "Normal",
        fontLarge = "Large",
        fontStyleLabel = "Editor font",
        fontSans = "Sans",
        fontSerif = "Serif",
        fontMono = "Mono",
        showWordCountLabel = "Show word count",
        defaultNoteModeLabel = "Default + button mode",
        askEveryTime = "Ask",
        trashTitle = "Trash",
        trashEmpty = "Trash is empty",
        restoreAction = "Restore",
        emptyTrashAction = "Empty trash",
        deleteForeverAction = "Delete",
        lineSpacingLabel = "Line spacing",
        spacingCompact = "Compact",
        spacingComfortable = "Normal",
        spacingRelaxed = "Relaxed",
        cardPreviewLinesLabel = "Card preview lines",
        linesSuffix = "lines",
        viewModeLabel = "View mode",
        compactView = "Compact",
        verticalTabsView = "Vertical tabs",
        sortUpdatedDesc = "Recently modified",
        sortUpdatedAsc = "Oldest modified",
        sortCreatedDesc = "Recently created",
        sortCreatedAsc = "Oldest created",
        sortTitleAsc = "Title A → Z",
        sortTitleDesc = "Title Z → A",
        sortColor = "By color",
        sortSheetTitle = "Sort notes",
        sortGeneralSection = "General",
        sortChronologySection = "Chronology",
        alwaysPinFirstLabel = "Always show pinned notes first",
        colorLabelsTitle = "Color labels",
        colorLabelsSubtitle = "Optionally give each color a custom name across the app.",
        colorLabelsResetAction = "Reset labels",
        colorLabelsResetDone = "Color labels reset"
    ),
    editor = EditorRichStrings(
        propertiesTitle = "Note Properties",
        noteFontLabel = "Note font",
        noteSizeLabel = "Note text size",
        defaultSettingLabel = "Default",
        readOnlyLabel = "Read-only lock",
        readOnlyActiveBadge = "Read-only",
        statsLabel = "Stats & Info",
        linesCount = "lines",
        charsCount = "chars",
        createdAtLabel = "Created",
        modifiedAtLabel = "Modified",
        fileNameLabel = "File",
        syncStatusLabel = "Sync status",
        textColorLabel = "Text color",
        highlightColorLabel = "Highlight",
        textSizeLabel = "Text size",
        sizeSmallLabel = "Small",
        sizeNormalLabel = "Normal text",
        sizeSubtitleLabel = "Subtitle",
        sizeTitleLabel = "Heading",
        clearFormattingLabel = "Clear formatting",
        undoAction = "Undo",
        redoAction = "Redo",
        findInNoteLabel = "Find in note",
        findPlaceholder = "Find text…",
        findPrevLabel = "Previous match",
        findNextLabel = "Next match",
        findNoMatches = "0 matches",
        selectedCountSuffix = "selected",
        versionHistoryTitle = "Version history",
        noRevisionsYet = "No saved versions yet.",
        restoreVersionAction = "Restore",
        versionRestoredToast = "Version restored",
        exportPdfAction = "Export as PDF",
        smartPasteLabel = "Smart Paste (preserve formatting)",
        smartAutoColorLabel = "Smart note coloring (by #tags / content)",
        smartColorSuggestionLabel = "Smart suggestion",
        smartPasteActionLabel = "Smart paste",
        smartPasteAppliedSnackbar = "Formatted paste applied",
        newChecklistNote = "Checklist",
        checklistModeLabel = "Checklist mode",
        textModeLabel = "Text mode",
        addChecklistItem = "Add item",
        checklistItemHint = "New item…",
        checkedItemsSection = "Checked",
        uncheckAllAction = "Uncheck all",
        deleteCheckedAction = "Delete checked",
        addImageAction = "Add image",
        pickFromGalleryAction = "Choose from gallery",
        takePhotoAction = "Take photo",
        cameraPermissionDenied = "Camera permission denied",
        imageAddedToast = "Image added",
        imageRemovedToast = "Image removed",
        imageImportError = "Failed to import image",
        attachmentsLabel = "Attached images",
        insertInMarkdownAction = "Insert in note",
        shareImageAction = "Share image",
        deleteImageAction = "Delete image",
        vaultLockedImageNotice = "Unlock the vault to view this image",
        shiftImageDownAction = "Line before",
        fullscreenImageAction = "Fullscreen",
        pasteImageFromClipboardAction = "Paste from clipboard",
        downloadImageAction = "Download image",
        imageDownloadedToast = "Image saved to Downloads",
        imageDownloadError = "Could not download image",
        copyImageAction = "Copy image",
        imageCopiedToast = "Image copied to clipboard",
        copyShortAction = "Copy",
        cutShortAction = "Cut",
        pasteShortAction = "Paste",
        openLinkAction = "Open",
        copyLinkAction = "Copy link",
        linkCopiedToast = "Link copied",
        insertLinkAction = "Insert link",
        editLinkAction = "Edit link",
        removeLinkAction = "Remove link",
        linkLabelHint = "Display text",
        linkUrlHint = "Address (e.g. google.com)",
        applyAction = "Apply",
        markdownSourceModeLabel = "Convert to Markdown source",
        visualEditorModeLabel = "Return to visual editor",
        addAudioAction = "Add audio",
        audioAddedToast = "Audio added",
        audioRemovedToast = "Audio removed",
        audioImportError = "Failed to import audio",
        audioBlockLabel = "Audio",
        calloutInfoLabel = "Info",
        calloutWarningLabel = "Warning",
        calloutTipLabel = "Tip",
        codeBlockLabel = "Code block",
        dividerLabel = "Divider",
        moveBlockUp = "Move block up",
        moveBlockDown = "Move block down",
        deleteBlock = "Delete block",
        sectionNotFoundNotice = "Target section not found or deleted"
    ),
    workspace = WorkspaceExportStrings(
        openExternalFile = "Open .md / .txt file",
        externalFileBadge = "External file",
        externalFileReadOnlyBadge = "Read-only — save a copy",
        saveCopyToPlumeAction = "Save copy to Plume",
        saveAsAction = "Save as…",
        savedToPlumeToast = "Saved copy to Plume",
        savedExternalFileToast = "File saved",
        externalFileWriteError = "File is read-only: use Save as or Save copy to Plume",
        openFilesSection = "Open files",
        workspaceFolderSection = "Linked folder",
        linkMarkdownFolderAction = "Link .md folder",
        unlinkFolderAction = "Unlink",
        keepFileOpenAction = "Keep open on home",
        unkeepFileOpenAction = "Remove from home",
        keptOpenBadge = "Kept open",
        newFileInFolderAction = "New .md",
        openInEditorAction = "Edit",
        selectTabPrompt = "Select a tab to view or edit the note.",
        workspaceEmptyFolder = "No .md or .txt files found in this folder.",
        renameTabAction = "Rename tab",
        openFullEditorAction = "Open full editor",
        tabTitleLabel = "Note title",
        exportFormatTitle = "Export note",
        exportFormatMd = "Markdown (.md)",
        exportFormatMdDesc = "Preserves headings, bold, italic, highlights & lists",
        exportFormatRtf = "RTF Document (.rtf)",
        exportFormatRtfDesc = "Editable document with formatting and embedded images",
        exportFormatHtml = "HTML Web Page (.html)",
        exportFormatHtmlDesc = "Preserves full layout, colors, and fonts",
        exportFormatPdf = "PDF Document (.pdf)",
        exportFormatPdfDesc = "Print-ready formatted document",
        exportFormatTxt = "Plain Text (.txt)",
        exportFormatTxtDesc = "Plain text without formatting",
        saveFileAction = "Save file",
        shareAction = "Share",
        exportSavedToast = "Note exported",
        exportErrorToast = "Failed to export file"
    ),
    extras = WidgetTemplateStrings(
        widgetConfigTitle = "Configure widget",
        widgetConfigPickNote = "Pick note to display full-screen",
        widgetConfigStyle = "Widget style",
        widgetStylePaper = "Translucent paper",
        widgetStyleColor = "Full color sticky",
        widgetConfigNoNotes = "No notes available yet. Create a note in Plume first.",
        widgetConfigFilterAll = "All",
        widgetConfigFilterChecklists = "Checklists",
        widgetHideCheckedLabel = "Hide checked",
        widgetShowProgressLabel = "Progress X/Y",
        fromTemplateAction = "From template",
        templatesLibraryTitle = "Note templates",
        templatesBuiltInSection = "Built-in templates",
        templatesCustomSection = "My templates",
        templatesCustomEmpty = "No custom templates yet. Create one or save any note as a template.",
        newCustomTemplateAction = "New template",
        editTemplateAction = "Edit",
        duplicateTemplateAction = "Duplicate",
        deleteTemplateAction = "Delete",
        saveAsTemplateAction = "Save as template",
        templateNameLabel = "Template name",
        templateDescLabel = "Description (optional)",
        templateTitlePatternLabel = "Title pattern",
        templateContentLabel = "Template content",
        templatePlaceholderHint = "Tip: {{date}} and {{time}} are filled automatically.",
        templateSavedToast = "Template saved",
        templateDeletedToast = "Template deleted"
    ),
    features = FeaturesStrings(
        featuresTitle = "Features",
        featuresSubtitle = "Show or hide these modules anytime without deleting any existing notes, drawings, audio, or tasks.",
        featureDrawingTitle = "Drawing",
        featureDrawingDesc = "Freehand drawing canvas and sketches inside notes",
        featureVoiceTitle = "Voice Notes",
        featureVoiceDesc = "Offline audio recorder and rich inline audio player",
        featureTasksTitle = "Tasks",
        featureTasksDesc = "Dedicated Tasks tab and checklist creation",
        insertMenuAction = "Insert",
        addDrawingAction = "Drawing",
        editDrawingAction = "Edit drawing",
        deleteDrawingAction = "Delete drawing",
        drawingEditorTitle = "Drawing",
        drawingPenLabel = "Pen",
        drawingPencilLabel = "Pencil",
        drawingHighlighterLabel = "Highlighter",
        drawingEraserLabel = "Eraser",
        drawingGridLabel = "Grid",
        drawingClearAction = "Clear",
        drawingClearConfirmTitle = "Clear drawing?",
        drawingClearConfirmMessage = "All strokes will be cleared from this canvas.",
        drawingDoneAction = "Done",
        drawingColorLabel = "Color",
        drawingStrokeLabel = "Stroke width",
        drawingAddedToast = "Drawing added",
        drawingSavedToast = "Drawing updated",
        drawingRemovedToast = "Drawing removed",
        drawingErrorToast = "Could not save drawing",
        drawingLabel = "Drawing",
        recordVoiceNoteAction = "Record voice note",
        addAudioFileInsteadAction = "Add an audio file",
        voiceRecordingLabel = "Recording",
        voicePausedLabel = "Paused",
        voicePauseAction = "Pause",
        voiceResumeAction = "Resume",
        voiceDiscardAction = "Discard",
        voiceStopAndSaveAction = "Stop and Save",
        voiceMicPermissionDenied = "Microphone permission denied",
        voiceRecordingError = "Could not start audio recording",
        voiceOfflineHint = "Recorded locally offline (M4A)",
        voiceRenameAction = "Rename audio",
        voiceTitleHint = "Voice note title",
        voiceSpeedLabel = "Speed",
        homeTabNotes = "Notes",
        homeTabTasks = "Tasks",
        addTaskHint = "Add a task…",
        tasksEmptyTitle = "Nothing to do",
        tasksEmptySubtitle = "Add a task above or add checklist items inside any note.",
        tasksAllTab = "All",
        tasksActiveTab = "Active",
        tasksCompletedTab = "Completed",
        tasksByNoteToggle = "By note",
        tasksTargetNoteLabel = "Target note",
        tasksDefaultNoteTitle = "Tasks",
        tasksOpenNoteAction = "Open note",
        tasksRenameAction = "Edit task",
        tasksDeleteAction = "Delete task",
        tasksDoneSection = "Completed"
    )
)

val LocalPlumeStrings = staticCompositionLocalOf { FrenchStrings }

@Composable
fun ProvidePlumeStrings(language: AppLanguage, content: @Composable () -> Unit) {
    val strings = when (language) {
        AppLanguage.FR -> FrenchStrings
        AppLanguage.EN -> EnglishStrings
    }
    CompositionLocalProvider(LocalPlumeStrings provides strings, content = content)
}
