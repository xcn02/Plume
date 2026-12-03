package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteType
import com.example.data.sync.SyncState
import com.example.ui.components.NoteCard
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.viewmodel.NoteFilterType
import com.example.ui.viewmodel.NotesHomeUiState
import com.example.ui.viewmodel.NotesViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesHomeScreen(
    uiState: NotesHomeUiState,
    onSearchChange: (String) -> Unit,
    onSelectFilterType: (NoteFilterType) -> Unit,
    onToggleColorFilter: (NoteColor) -> Unit,
    onToggleTagFilter: (String) -> Unit,
    onToggleGridView: () -> Unit,
    onOpenNote: (String) -> Unit,
    onCreateNote: (NoteType) -> Unit,
    onTogglePin: (String) -> Unit,
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenPrivateNotes: () -> Unit = {},
    onOpenExternalFile: (String) -> Unit = {},
    onUndoDelete: () -> Unit,
    onClearDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = LocalHapticFeedback.current
    var fabMenuExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val openExternalFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            onOpenExternalFile(uri.toString())
        }
    }

    LaunchedEffect(uiState.lastDeletedNote?.id) {
        val deleted = uiState.lastDeletedNote ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "${strings.deletedSnackbar}: ${deleted.title.ifBlank { strings.untitledNote }}",
            actionLabel = strings.undo,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            onUndoDelete()
        } else {
            onClearDeleted()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp)
                .align(Alignment.TopCenter)
        ) {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {},
                                onDoubleClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPrivateNotes()
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenPrivateNotes()
                                }
                            )
                            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("home_title_discrete_vault")
                    ) {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val hasAnySync = uiState.syncSettings.webDav.enabled ||
                            uiState.syncSettings.saf.enabled ||
                            uiState.syncSettings.calDav.enabled ||
                            uiState.syncSettings.googleDrive.enabled
                        if (hasAnySync) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSyncNow,
                        enabled = uiState.syncState !is SyncState.Syncing,
                        modifier = Modifier.testTag("sync_now_top_button")
                    ) {
                        if (uiState.syncState is SyncState.Syncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = strings.syncNow
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            openExternalFileLauncher.launch(
                                arrayOf("text/markdown", "text/x-markdown", "text/plain", "*/*")
                            )
                        },
                        modifier = Modifier.testTag("home_open_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = strings.openExternalFile
                        )
                    }
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.testTag("toggle_layout_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.uiPreferences.isGridView) {
                                Icons.AutoMirrored.Filled.ViewList
                            } else {
                                Icons.Default.GridView
                            },
                            contentDescription = if (uiState.uiPreferences.isGridView) {
                                strings.listView
                            } else {
                                strings.gridView
                            }
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = strings.settingsTitle
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )

            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { next ->
                    if (NotesViewModel.matchesSecretTrigger(next, uiState.uiPreferences.vaultSecretTrigger)) {
                        onSearchChange("")
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenPrivateNotes()
                    } else {
                        onSearchChange(next)
                    }
                },
                placeholder = { Text(strings.searchHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = strings.cancel)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("search_notes_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Filters row (Type + Color dots + Tags)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = uiState.typeFilter == NoteFilterType.ALL,
                    onClick = { onSelectFilterType(NoteFilterType.ALL) },
                    label = { Text(strings.allNotes) },
                    modifier = Modifier.testTag("filter_all")
                )
                FilterChip(
                    selected = uiState.typeFilter == NoteFilterType.SIMPLE,
                    onClick = { onSelectFilterType(NoteFilterType.SIMPLE) },
                    label = { Text(strings.simpleNote) },
                    modifier = Modifier.testTag("filter_simple")
                )
                FilterChip(
                    selected = uiState.typeFilter == NoteFilterType.MARKDOWN,
                    onClick = { onSelectFilterType(NoteFilterType.MARKDOWN) },
                    label = { Text(strings.markdownNote) },
                    modifier = Modifier.testTag("filter_markdown")
                )

                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                NoteColor.entries.filter { it != NoteColor.PAPER }.forEach { color ->
                    val selected = uiState.colorFilter == color
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(color.containerColor(isDark))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) color.accent else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onToggleColorFilter(color) }
                            .testTag("filter_color_${color.name}")
                    )
                }

                uiState.availableTags.forEach { tag ->
                    FilterChip(
                        selected = uiState.tagFilter == tag,
                        onClick = { onToggleTagFilter(tag) },
                        label = { Text("#$tag") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val allEmpty = uiState.pinnedNotes.isEmpty() && uiState.otherNotes.isEmpty()
            if (allEmpty && !uiState.isLoading) {
                EmptyNotesState(
                    onCreateSimple = { onCreateNote(NoteType.SIMPLE) },
                    onCreateMarkdown = { onCreateNote(NoteType.MARKDOWN) }
                )
            } else if (uiState.uiPreferences.isGridView) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 165.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 110.dp + navBottomInset
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.pinnedNotes.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            SectionHeader(strings.pinnedSection)
                        }
                        items(uiState.pinnedNotes, key = { "pin_${it.id}" }) { note ->
                            NoteCard(
                                note = note,
                                onClick = { onOpenNote(note.id) },
                                onTogglePin = { onTogglePin(note.id) }
                            )
                        }
                    }
                    if (uiState.otherNotes.isNotEmpty()) {
                        if (uiState.pinnedNotes.isNotEmpty()) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                SectionHeader(strings.otherSection)
                            }
                        }
                        items(uiState.otherNotes, key = { it.id }) { note ->
                            NoteCard(
                                note = note,
                                onClick = { onOpenNote(note.id) },
                                onTogglePin = { onTogglePin(note.id) }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 110.dp + navBottomInset
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.pinnedNotes.isNotEmpty()) {
                        item { SectionHeader(strings.pinnedSection) }
                        items(uiState.pinnedNotes, key = { "pin_${it.id}" }) { note ->
                            NoteCard(
                                note = note,
                                onClick = { onOpenNote(note.id) },
                                onTogglePin = { onTogglePin(note.id) }
                            )
                        }
                    }
                    if (uiState.otherNotes.isNotEmpty()) {
                        if (uiState.pinnedNotes.isNotEmpty()) {
                            item { SectionHeader(strings.otherSection) }
                        }
                        items(uiState.otherNotes, key = { it.id }) { note ->
                            NoteCard(
                                note = note,
                                onClick = { onOpenNote(note.id) },
                                onTogglePin = { onTogglePin(note.id) }
                            )
                        }
                    }
                }
            }
        }

        // Snackbar + Dual-mode FAB menu at bottom end
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SnackbarHost(hostState = snackbarHostState)

            AnimatedVisibility(
                visible = fabMenuExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabMenuExpanded = false
                            onCreateNote(NoteType.SIMPLE)
                        },
                        icon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
                        text = { Text(strings.newSimpleNote) },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.testTag("fab_new_simple")
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabMenuExpanded = false
                            onCreateNote(NoteType.MARKDOWN)
                        },
                        icon = { Icon(Icons.Default.Code, contentDescription = null) },
                        text = { Text(strings.newMarkdownNote) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("fab_new_markdown")
                    )
                }
            }

            FloatingActionButton(
                onClick = {
                    val defType = uiState.uiPreferences.defaultNoteType
                    if (defType != null) {
                        onCreateNote(defType)
                    } else {
                        fabMenuExpanded = !fabMenuExpanded
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_create_note")
            ) {
                Icon(
                    imageVector = if (fabMenuExpanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = strings.newSimpleNote
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun EmptyNotesState(
    onCreateSimple: () -> Unit,
    onCreateMarkdown: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = strings.emptyNotesTitle,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.emptyNotesSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallFloatingActionButton(
                onClick = onCreateSimple,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.testTag("empty_create_simple")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.simpleNote, style = MaterialTheme.typography.labelLarge)
                }
            }
            SmallFloatingActionButton(
                onClick = onCreateMarkdown,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.testTag("empty_create_markdown")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Code, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.markdownNote, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
