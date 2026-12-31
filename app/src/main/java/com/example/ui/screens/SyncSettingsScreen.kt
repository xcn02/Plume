package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.documentfile.provider.DocumentFile
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.AppThemeMode
import com.example.data.model.CalDavConfig
import com.example.data.model.ConflictStrategy
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.NoteColor
import com.example.data.model.NoteSortOrder
import com.example.data.model.NoteType
import com.example.data.model.VaultAutoLock
import com.example.data.model.WebDavConfig
import com.example.data.sync.SafConflictChoice
import com.example.data.sync.SafConflictPreview
import com.example.data.sync.SyncState
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.viewmodel.SyncSettingsUiState
import com.example.data.sync.driveAuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.compose.runtime.saveable.rememberSaveable
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SyncSettingsScreen(
    uiState: SyncSettingsUiState,
    onSaveWebDav: (WebDavConfig) -> Unit,
    onTestWebDav: (WebDavConfig) -> Unit,
    onSaveCalDav: (CalDavConfig) -> Unit,
    onTestCalDav: (CalDavConfig) -> Unit,
    onSelectSafFolder: (android.net.Uri, String) -> Unit,
    onDisableSaf: () -> Unit,
    onGoogleDriveConnected: (String, String) -> Unit,
    onSaveGoogleDriveFolder: (String) -> Unit,
    onToggleGoogleDriveEnabled: (Boolean) -> Unit,
    onDisconnectGoogleDrive: () -> Unit,
    onSetAutoSync: (Boolean) -> Unit,
    onSetSyncInterval: (Int) -> Unit,
    onSetWifiOnlySync: (Boolean) -> Unit,
    onSetSyncOnLaunch: (Boolean) -> Unit,
    onSetConflictStrategy: (ConflictStrategy) -> Unit,
    onSetSyncVaultEncrypted: (Boolean) -> Unit,
    onSyncNow: (String?) -> Unit,
    onExportZip: (android.net.Uri) -> Unit,
    onImportZip: (android.net.Uri) -> Unit,
    onImportFiles: (List<android.net.Uri>) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetSortOrder: (NoteSortOrder) -> Unit,
    onSetAlwaysPinFirst: (Boolean) -> Unit = {},
    onSetCustomColorLabel: (NoteColor, String) -> Unit = { _, _ -> },
    onResetCustomColorLabels: () -> Unit = {},
    onSetEditorFontSize: (EditorFontSize) -> Unit,
    onSetEditorFontStyle: (EditorFontStyle) -> Unit,
    onSetShowWordCount: (Boolean) -> Unit,
    onSetDefaultNoteType: (NoteType?) -> Unit,
    onSetSmartPaste: (Boolean) -> Unit = {},
    onSetSmartAutoColor: (Boolean) -> Unit = {},
    onSetDrawingEnabled: (Boolean) -> Unit = {},
    onSetVoiceEnabled: (Boolean) -> Unit = {},
    onSetTasksEnabled: (Boolean) -> Unit = {},
    onSetVaultAutoLock: (VaultAutoLock) -> Unit,
    onSetVaultSecretTrigger: (String) -> Unit = {},
    onChangeVaultPassword: (String, String) -> Unit,
    onRestoreFromTrash: (String) -> Unit,
    onDeleteForever: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    onClearFeedback: () -> Unit,
    onBack: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    archivedCount: Int = 0,
    onOpenArchives: (() -> Unit)? = null,
    stickyNotesSettings: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    safConflictPreview: SafConflictPreview? = null,
    safConflictBusy: Boolean = false,
    onOpenSafConflict: (String) -> Unit = {},
    onCloseSafConflict: () -> Unit = {},
    onResolveSafConflict: (SafConflictChoice, String) -> Unit = { _, _ -> }
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingGoogleSync by rememberSaveable { mutableStateOf(false) }
    var pendingGoogleEmail by rememberSaveable { mutableStateOf<String?>(null) }
    var driveFolderInput by remember(uiState.syncSettings.googleDrive.folderName) {
        mutableStateOf(uiState.syncSettings.googleDrive.folderName)
    }
    var secretTriggerInput by remember(uiState.uiPreferences.vaultSecretTrigger) {
        mutableStateOf(uiState.uiPreferences.vaultSecretTrigger)
    }
    val isFr = uiState.uiPreferences.language == AppLanguage.FR
    var showChangePwdDialog by remember { mutableStateOf(false) }
    var showTrashSection by remember { mutableStateOf(false) }
    var pendingDeleteForeverId by remember { mutableStateOf<String?>(null) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    fun driveAuthMessage(error: Throwable): String = when {
        error is GetCredentialCancellationException -> "Sélection du compte Google annulée."
        error is NoCredentialException -> "Aucun compte Google éligible. Vérifiez le compte et la configuration OAuth."
        error is ApiException && error.statusCode == CommonStatusCodes.CANCELED -> "Autorisation Google Drive annulée."
        error is ApiException && error.statusCode == CommonStatusCodes.NETWORK_ERROR -> "Réseau indisponible pour Google Drive."
        error is ApiException && error.statusCode == CommonStatusCodes.DEVELOPER_ERROR -> "Configuration OAuth Android invalide."
        else -> "Google Drive : ${error.message ?: "autorisation indisponible"}"
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val email = pendingGoogleEmail
        val sync = pendingGoogleSync
        pendingGoogleEmail = null
        pendingGoogleSync = false
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken?.takeIf { it.isNotBlank() }
                    ?: error("Jeton d’autorisation absent")
                if (email != null) onGoogleDriveConnected(email, driveFolderInput)
                if (sync) onSyncNow(token)
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar(driveAuthMessage(err)) }
            }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Autorisation Google Drive interrompue.") }
        }
    }

    fun requestDriveTokenAndSync(runSyncAfter: Boolean, email: String) {
        val activity = context as? Activity ?: return
        if (email.isBlank()) {
            scope.launch { snackbarHostState.showSnackbar("Connectez un compte Google Drive dans les paramètres.") }
            return
        }
        Identity.getAuthorizationClient(activity)
            .authorize(driveAuthorizationRequest(email))
            .addOnSuccessListener { authResult ->
                val intentSender = authResult.pendingIntent?.intentSender
                val token = authResult.accessToken
                when {
                    authResult.hasResolution() && intentSender != null -> {
                        pendingGoogleSync = runSyncAfter
                        pendingGoogleEmail = email.takeUnless { runSyncAfter }
                        driveAuthLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }
                    !token.isNullOrBlank() -> {
                        if (runSyncAfter) onSyncNow(token) else onGoogleDriveConnected(email, driveFolderInput)
                    }
                    else -> scope.launch { snackbarHostState.showSnackbar("Jeton Google Drive indisponible.") }
                }
            }
            .addOnFailureListener { err ->
                scope.launch { snackbarHostState.showSnackbar(driveAuthMessage(err)) }
            }
    }

    fun signInAndConnectDrive() {
        val activity = context as? Activity ?: return
        scope.launch {
            runCatching {
                val credentialManager = CredentialManager.create(context)
                val googleIdOption = GetSignInWithGoogleOption.Builder(
                    context.getString(R.string.google_web_client_id)
                ).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(activity, request)
                val googleCred = GoogleIdTokenCredential.createFrom(result.credential.data)
                requestDriveTokenAndSync(runSyncAfter = false, email = googleCred.id)
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                snackbarHostState.showSnackbar(driveAuthMessage(err))
            }
        }
    }

    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val permission = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            if (permission.isSuccess) {
                val display = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: "Dossier"
                onSelectSafFolder(uri, display)
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar("Impossible de conserver l’accès en lecture et écriture au dossier.")
                }
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportZip(uri)
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportZip(uri)
    }

    val importFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        onImportFiles(uris)
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearFeedback()
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel
                        )
                    }
                },
                title = {
                    Text(
                        text = strings.syncTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Sync & Policy Card
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val lastSyncText = if (uiState.syncSettings.lastSyncTimestamp == 0L) {
                            strings.neverSynced
                        } else {
                            SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                                .format(Date(uiState.syncSettings.lastSyncTimestamp))
                        }
                        Text(
                            text = "${strings.lastSyncLabel} $lastSyncText",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = {
                                if (uiState.syncSettings.googleDrive.enabled) {
                                    requestDriveTokenAndSync(runSyncAfter = true, email = uiState.syncSettings.googleDrive.accountEmail)
                                } else {
                                    onSyncNow(null)
                                }
                            },
                            enabled = uiState.syncState !is SyncState.Syncing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_sync_now_button")
                        ) {
                            if (uiState.syncState is SyncState.Syncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.syncingNow)
                            } else {
                                Icon(Icons.Default.CloudSync, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.syncNow)
                            }
                        }

                        SwitchRow(
                            label = strings.autoSyncLabel,
                            checked = uiState.syncSettings.autoSyncEnabled,
                            onCheckedChange = onSetAutoSync,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )

                        if (uiState.syncSettings.autoSyncEnabled) {
                            Text(
                                text = strings.syncIntervalLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 60).forEach { min ->
                                    FilterChip(
                                        selected = uiState.syncSettings.syncIntervalMinutes == min,
                                        onClick = { onSetSyncInterval(min) },
                                        label = { Text("${min}m") }
                                    )
                                }
                            }
                        }

                        SwitchRow(
                            label = strings.wifiOnlyLabel,
                            checked = uiState.syncSettings.wifiOnlySync,
                            onCheckedChange = onSetWifiOnlySync,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        SwitchRow(
                            label = strings.syncOnLaunchLabel,
                            checked = uiState.syncSettings.syncOnLaunch,
                            onCheckedChange = onSetSyncOnLaunch,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        SwitchRow(
                            label = strings.syncVaultEncryptedLabel,
                            checked = uiState.syncSettings.syncVaultEncryptedFiles,
                            onCheckedChange = onSetSyncVaultEncrypted,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )

                        Text(
                            text = strings.conflictStrategyLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.syncSettings.conflictStrategy == ConflictStrategy.KEEP_BOTH,
                                onClick = { onSetConflictStrategy(ConflictStrategy.KEEP_BOTH) },
                                label = { Text(strings.conflictKeepBoth) }
                            )
                            FilterChip(
                                selected = uiState.syncSettings.conflictStrategy == ConflictStrategy.PREFER_REMOTE,
                                onClick = { onSetConflictStrategy(ConflictStrategy.PREFER_REMOTE) },
                                label = { Text(strings.conflictPreferRemote) }
                            )
                            FilterChip(
                                selected = uiState.syncSettings.conflictStrategy == ConflictStrategy.PREFER_LOCAL,
                                onClick = { onSetConflictStrategy(ConflictStrategy.PREFER_LOCAL) },
                                label = { Text(strings.conflictPreferLocal) }
                            )
                        }
                        Text(
                            text = when (uiState.syncSettings.conflictStrategy) {
                                ConflictStrategy.KEEP_BOTH -> strings.conflictKeepBothDesc
                                ConflictStrategy.PREFER_REMOTE -> strings.conflictPreferRemoteDesc
                                ConflictStrategy.PREFER_LOCAL -> strings.conflictPreferLocalDesc
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                SafConflictCard(
                    uiState.safConflicts,
                    safConflictBusy,
                    uiState.uiPreferences.language,
                    onOpenSafConflict
                )

                // WebDAV
                WebDavConfigCard(
                    initial = uiState.syncSettings.webDav,
                    onSave = onSaveWebDav,
                    onTest = onTestWebDav
                )

                // 2. DAVx5 / SAF Shared Folder
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.safTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = uiState.syncSettings.saf.enabled,
                                onCheckedChange = { checked ->
                                    if (checked) safPickerLauncher.launch(null) else onDisableSaf()
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.safSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.syncSettings.saf.folderDisplayName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "📁 ${uiState.syncSettings.saf.folderDisplayName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { safPickerLauncher.launch(null) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("choose_saf_folder_button")
                        ) {
                            Text(strings.chooseFolder)
                        }
                    }
                }

                // 3. CalDAV VJOURNAL
                CalDavConfigCard(
                    initial = uiState.syncSettings.calDav,
                    onSave = onSaveCalDav,
                    onTest = onTestCalDav
                )

                // 4. Google Drive (Optional & Configurable)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.googleDriveTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (uiState.syncSettings.googleDrive.accountEmail.isNotBlank()) {
                                Switch(
                                    checked = uiState.syncSettings.googleDrive.enabled,
                                    onCheckedChange = onToggleGoogleDriveEnabled
                                )
                            }
                        }
                        Text(
                            text = strings.googleDriveSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = driveFolderInput,
                            onValueChange = { driveFolderInput = it },
                            label = { Text(strings.googleDriveFolderLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("gdrive_folder_input")
                        )
                        if (uiState.syncSettings.googleDrive.accountEmail.isNotBlank()) {
                            Text(
                                text = "✓ ${uiState.syncSettings.googleDrive.accountEmail}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { onSaveGoogleDriveFolder(driveFolderInput) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(strings.save)
                                }
                                OutlinedButton(
                                    onClick = onDisconnectGoogleDrive,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(strings.disconnectGoogleDrive)
                                }
                            }
                        } else {
                            Button(
                                onClick = { signInAndConnectDrive() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("connect_gdrive_button")
                            ) {
                                Text(strings.connectGoogleDrive)
                            }
                        }
                    }
                }

                // 4b. Fonctionnalités (Drawing, Voice, Tasks)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.features.featuresTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = strings.features.featuresSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FeatureToggleRow(
                            title = strings.features.featureDrawingTitle,
                            subtitle = strings.features.featureDrawingDesc,
                            checked = uiState.uiPreferences.drawingEnabled,
                            onCheckedChange = onSetDrawingEnabled,
                            switchTag = "feature_toggle_drawing"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        FeatureToggleRow(
                            title = strings.features.featureVoiceTitle,
                            subtitle = strings.features.featureVoiceDesc,
                            checked = uiState.uiPreferences.voiceEnabled,
                            onCheckedChange = onSetVoiceEnabled,
                            switchTag = "feature_toggle_voice"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        FeatureToggleRow(
                            title = strings.features.featureTasksTitle,
                            subtitle = strings.features.featureTasksDesc,
                            checked = uiState.uiPreferences.tasksEnabled,
                            onCheckedChange = onSetTasksEnabled,
                            switchTag = "feature_toggle_tasks"
                        )
                    }
                }

                // 5. Editor & Organization Settings
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.editorSettingsTitle, style = MaterialTheme.typography.titleMedium)
                        }

                        Text(strings.sortOrderLabel, style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val sortItems = listOf(
                                NoteSortOrder.UPDATED_DESC to strings.sortUpdatedDesc,
                                NoteSortOrder.UPDATED_ASC to strings.sortUpdatedAsc,
                                NoteSortOrder.CREATED_DESC to strings.sortCreatedDesc,
                                NoteSortOrder.CREATED_ASC to strings.sortCreatedAsc,
                                NoteSortOrder.TITLE_ASC to strings.sortTitleAsc,
                                NoteSortOrder.TITLE_DESC to strings.sortTitleDesc,
                                NoteSortOrder.COLOR to strings.sortColor
                            )
                            sortItems.forEach { (order, label) ->
                                FilterChip(
                                    selected = uiState.uiPreferences.sortOrder == order,
                                    onClick = { onSetSortOrder(order) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("settings_sort_${order.name}")
                                )
                            }
                        }
                        SwitchRow(
                            label = strings.alwaysPinFirstLabel,
                            checked = uiState.uiPreferences.alwaysPinFirst,
                            onCheckedChange = onSetAlwaysPinFirst
                        )

                        Text(strings.defaultNoteModeLabel, style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.uiPreferences.defaultNoteType == null,
                                onClick = { onSetDefaultNoteType(null) },
                                label = { Text(strings.askEveryTime) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.defaultNoteType == NoteType.SIMPLE,
                                onClick = { onSetDefaultNoteType(NoteType.SIMPLE) },
                                label = { Text(strings.simpleNote) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.defaultNoteType == NoteType.MARKDOWN,
                                onClick = { onSetDefaultNoteType(NoteType.MARKDOWN) },
                                label = { Text(strings.markdownNote) }
                            )
                        }

                        Text(strings.fontSizeLabel, style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.uiPreferences.editorFontSize == EditorFontSize.SMALL,
                                onClick = { onSetEditorFontSize(EditorFontSize.SMALL) },
                                label = { Text(strings.fontSmall) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.editorFontSize == EditorFontSize.MEDIUM,
                                onClick = { onSetEditorFontSize(EditorFontSize.MEDIUM) },
                                label = { Text(strings.fontMedium) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.editorFontSize == EditorFontSize.LARGE,
                                onClick = { onSetEditorFontSize(EditorFontSize.LARGE) },
                                label = { Text(strings.fontLarge) }
                            )
                        }

                        Text(strings.fontStyleLabel, style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.uiPreferences.editorFontStyle == EditorFontStyle.SANS,
                                onClick = { onSetEditorFontStyle(EditorFontStyle.SANS) },
                                label = { Text(strings.fontSans) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.editorFontStyle == EditorFontStyle.SERIF,
                                onClick = { onSetEditorFontStyle(EditorFontStyle.SERIF) },
                                label = { Text(strings.fontSerif) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.editorFontStyle == EditorFontStyle.MONO,
                                onClick = { onSetEditorFontStyle(EditorFontStyle.MONO) },
                                label = { Text(strings.fontMono) }
                            )
                        }

                        SwitchRow(
                            label = strings.showWordCountLabel,
                            checked = uiState.uiPreferences.showWordCount,
                            onCheckedChange = onSetShowWordCount
                        )
                        SwitchRow(
                            label = strings.smartPasteLabel,
                            checked = uiState.uiPreferences.smartPasteEnabled,
                            onCheckedChange = onSetSmartPaste
                        )
                        SwitchRow(
                            label = strings.smartAutoColorLabel,
                            checked = uiState.uiPreferences.smartAutoColorEnabled,
                            onCheckedChange = onSetSmartAutoColor
                        )
                    }
                }

                // 6. Vault Security Settings
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.vaultSecurityTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(strings.vaultAutoLockLabel, style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.uiPreferences.vaultAutoLock == VaultAutoLock.IMMEDIATE,
                                onClick = { onSetVaultAutoLock(VaultAutoLock.IMMEDIATE) },
                                label = { Text(strings.lockImmediate) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.vaultAutoLock == VaultAutoLock.AFTER_1_MIN,
                                onClick = { onSetVaultAutoLock(VaultAutoLock.AFTER_1_MIN) },
                                label = { Text(strings.lockAfter1Min) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.vaultAutoLock == VaultAutoLock.MANUAL,
                                onClick = { onSetVaultAutoLock(VaultAutoLock.MANUAL) },
                                label = { Text(strings.lockManual) }
                            )
                        }
                        if (uiState.uiPreferences.hasVaultPassword) {
                            OutlinedButton(
                                onClick = { showChangePwdDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.changeVaultPasswordAction)
                            }
                        }
                        Text(
                            text = strings.secretSearchCodeLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = secretTriggerInput,
                                onValueChange = { secretTriggerInput = it },
                                placeholder = { Text(strings.secretSearchCodeHint) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_secret_trigger_input")
                            )
                            TextButton(
                                onClick = { onSetVaultSecretTrigger(secretTriggerInput) },
                                modifier = Modifier.testTag("settings_secret_trigger_save")
                            ) {
                                Text(strings.save)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenVault,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_vault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.openPrivateNotesAction)
                        }
                        Text(
                            text = strings.privateNotesHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 6b. Archives (distinct from Trash)
                if (onOpenArchives != null) {
                    val isFr = uiState.uiPreferences.language == AppLanguage.FR
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isFr) "Archives ($archivedCount)" else "Archive ($archivedCount)",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onOpenArchives,
                                modifier = Modifier.testTag("settings_open_archives_btn")
                            ) {
                                Text(if (isFr) "Ouvrir" else "Open")
                            }
                        }
                    }
                }

                // 7. Trash (Corbeille)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${strings.trashTitle} (${uiState.trashNotes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showTrashSection = !showTrashSection }) {
                                Text(if (showTrashSection) "−" else "+")
                            }
                        }
                        if (showTrashSection) {
                            if (uiState.trashNotes.isEmpty()) {
                                Text(
                                    text = strings.trashEmpty,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                uiState.trashNotes.forEach { note ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = note.title.ifBlank { strings.untitledNote },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { onRestoreFromTrash(note.id) }) {
                                            Icon(Icons.Default.RestoreFromTrash, contentDescription = strings.restoreAction)
                                        }
                                        IconButton(onClick = { pendingDeleteForeverId = note.id }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = strings.deleteForeverAction,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showEmptyTrashConfirm = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.emptyTrashAction, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                // 8. Local ZIP Backup & Import
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.backupTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportZipLauncher.launch("plume-backup.zip") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("export_zip_button")
                            ) {
                                Text(strings.exportZipAction, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("import_zip_button")
                            ) {
                                Text(strings.importZipAction, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { importFilesLauncher.launch(arrayOf("text/plain", "text/markdown", "*/*")) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("import_md_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.importFilesAction)
                        }
                    }
                }

                stickyNotesSettings()

                // 9. Appearance & Language
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.appearanceTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(strings.themeModeLabel, style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.uiPreferences.themeMode == AppThemeMode.WARM_PAPER,
                                onClick = { onSetThemeMode(AppThemeMode.WARM_PAPER) },
                                label = { Text(strings.themeWarmPaper) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.themeMode == AppThemeMode.CHARCOAL_INK,
                                onClick = { onSetThemeMode(AppThemeMode.CHARCOAL_INK) },
                                label = { Text(strings.themeCharcoalInk) }
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.themeMode == AppThemeMode.SYSTEM,
                                onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                                label = { Text(strings.themeSystem) }
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SwitchRow(
                                label = strings.dynamicColorsLabel,
                                checked = uiState.uiPreferences.useDynamicColor,
                                onCheckedChange = onSetDynamicColor
                            )
                        }

                        Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.uiPreferences.language == AppLanguage.FR,
                                onClick = { onSetLanguage(AppLanguage.FR) },
                                label = { Text("Français") },
                                modifier = Modifier.testTag("lang_fr_chip")
                            )
                            FilterChip(
                                selected = uiState.uiPreferences.language == AppLanguage.EN,
                                onClick = { onSetLanguage(AppLanguage.EN) },
                                label = { Text("English") },
                                modifier = Modifier.testTag("lang_en_chip")
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        var colorLabelsExpanded by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { colorLabelsExpanded = !colorLabelsExpanded }
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                .testTag("color_labels_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(strings.colorLabelsTitle, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = strings.colorLabelsSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    NoteColor.entries.forEach { color ->
                                        Box(
                                            modifier = Modifier
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(color.containerColor(isDark))
                                                .border(1.dp, color.accent, CircleShape)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (colorLabelsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = strings.colorLabelsTitle,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        AnimatedVisibility(visible = colorLabelsExpanded) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NoteColor.entries.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { color ->
                                            val storedCustom = uiState.uiPreferences.customColorLabels[color].orEmpty()
                                            var draft by remember(color, storedCustom) { mutableStateOf(storedCustom) }
                                            OutlinedTextField(
                                                value = draft,
                                                onValueChange = { next ->
                                                    draft = next
                                                    onSetCustomColorLabel(color, next)
                                                },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(18.dp)
                                                            .clip(CircleShape)
                                                            .background(color.containerColor(isDark))
                                                            .border(1.5.dp, color.accent, CircleShape)
                                                    )
                                                },
                                                placeholder = {
                                                    Text(
                                                        text = if (uiState.uiPreferences.language == AppLanguage.FR) {
                                                            color.labelFr
                                                        } else {
                                                            color.labelEn
                                                        },
                                                        maxLines = 1
                                                    )
                                                },
                                                singleLine = true,
                                                trailingIcon = if (draft.isNotEmpty()) {
                                                    {
                                                        IconButton(
                                                            onClick = {
                                                                draft = ""
                                                                onSetCustomColorLabel(color, "")
                                                            }
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Close,
                                                                contentDescription = strings.cancel,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                } else null,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("color_label_input_${color.name}")
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                if (uiState.uiPreferences.customColorLabels.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onResetCustomColorLabels,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("reset_color_labels_button")
                                    ) {
                                        Text(strings.colorLabelsResetAction)
                                    }
                                }
                            }
                        }
                    }
                }

                // 10. Sync Logs
                if (uiState.syncLogs.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(strings.syncLogsTitle, style = MaterialTheme.typography.titleMedium)
                            uiState.syncLogs.take(8).forEach { log ->
                                val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                                Text(
                                    text = "[$time] ${log.provider}: ${log.message}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (log.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            }
                        }
                    }
                }

                // 11. About
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(18.dp)
                            .testTag("about_settings_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.aboutTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FrauncesFontFamily)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "${strings.aboutVersionLabel} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = strings.aboutDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        val uriHandler = LocalUriHandler.current
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.aboutAuthorLabel} xcn (xcn02)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { runCatching { uriHandler.openUri("https://github.com/xcn02/Plume") } },
                                modifier = Modifier.testTag("about_github_link")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("GitHub")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    safConflictPreview?.let {
        SafConflictDialog(it, safConflictBusy, uiState.uiPreferences.language, onCloseSafConflict, onResolveSafConflict)
    }

    if (showChangePwdDialog) {
        var currentPwd by remember { mutableStateOf("") }
        var newPwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePwdDialog = false },
            title = { Text(strings.changeVaultPasswordAction) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPwd,
                        onValueChange = { currentPwd = it },
                        label = { Text(strings.currentPasswordHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPwd,
                        onValueChange = { newPwd = it },
                        label = { Text(strings.newPasswordHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChangeVaultPassword(currentPwd, newPwd)
                        showChangePwdDialog = false
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showChangePwdDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    pendingDeleteForeverId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteForeverId = null },
            title = { Text(strings.deleteForeverAction) },
            text = {
                Text(
                    if (isFr) "Cette note sera définitivement supprimée et ne pourra plus être restaurée."
                    else "This note will be permanently deleted and cannot be restored."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteForever(targetId)
                        pendingDeleteForeverId = null
                    }
                ) {
                    Text(strings.deleteForeverAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteForeverId = null }) { Text(strings.cancel) }
            }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text(strings.emptyTrashAction) },
            text = {
                Text(
                    if (isFr) "Vider définitivement les ${uiState.trashNotes.size} notes de la corbeille ?"
                    else "Permanently delete all ${uiState.trashNotes.size} notes in Trash?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEmptyTrash()
                        showEmptyTrashConfirm = false
                    }
                ) {
                    Text(strings.emptyTrashAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun FeatureToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    textColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WebDavConfigCard(
    initial: WebDavConfig,
    onSave: (WebDavConfig) -> Unit,
    onTest: (WebDavConfig) -> Unit
) {
    val strings = LocalPlumeStrings.current
    var enabled by remember(initial.enabled) { mutableStateOf(initial.enabled) }
    var serverUrl by remember(initial.serverUrl) { mutableStateOf(initial.serverUrl) }
    var remoteFolder by remember(initial.remoteFolder) { mutableStateOf(initial.remoteFolder) }
    var username by remember(initial.username) { mutableStateOf(initial.username) }
    var password by remember(initial.password) { mutableStateOf(initial.password) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(10.dp))
                Text(strings.webDavTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onSave(WebDavConfig(enabled, serverUrl, remoteFolder, username, password))
                    }
                )
            }
            Text(
                text = strings.webDavSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text(strings.serverUrl) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("webdav_url_input")
            )
            OutlinedTextField(
                value = remoteFolder,
                onValueChange = { remoteFolder = it },
                label = { Text(strings.remoteFolder) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("webdav_folder_input")
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(strings.username) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("webdav_user_input")
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(strings.appPassword) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("webdav_pass_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onTest(WebDavConfig(enabled, serverUrl, remoteFolder, username, password)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("webdav_test_button")
                ) {
                    Text(strings.testConnection)
                }
                Button(
                    onClick = { onSave(WebDavConfig(true, serverUrl, remoteFolder, username, password)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("webdav_save_button")
                ) {
                    Text(strings.save)
                }
            }
        }
    }
}

@Composable
private fun CalDavConfigCard(
    initial: CalDavConfig,
    onSave: (CalDavConfig) -> Unit,
    onTest: (CalDavConfig) -> Unit
) {
    val strings = LocalPlumeStrings.current
    var enabled by remember(initial.enabled) { mutableStateOf(initial.enabled) }
    var collectionUrl by remember(initial.collectionUrl) { mutableStateOf(initial.collectionUrl) }
    var username by remember(initial.username) { mutableStateOf(initial.username) }
    var password by remember(initial.password) { mutableStateOf(initial.password) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(modifier = Modifier.width(10.dp))
                Text(strings.calDavTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onSave(CalDavConfig(enabled, collectionUrl, username, password))
                    }
                )
            }
            Text(
                text = strings.calDavSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = collectionUrl,
                onValueChange = { collectionUrl = it },
                label = { Text(strings.calDavUrl) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("caldav_url_input")
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(strings.username) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(strings.appPassword) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onTest(CalDavConfig(enabled, collectionUrl, username, password)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.testConnection)
                }
                Button(
                    onClick = { onSave(CalDavConfig(true, collectionUrl, username, password)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.save)
                }
            }
        }
    }
}
