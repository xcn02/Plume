package com.example.features.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlumeStrings

enum class TasksFilter {
    ALL,
    ACTIVE,
    COMPLETED
}

@Composable
fun TasksTabContent(
    tasks: List<PlumeTaskItem>,
    targetNotes: List<TaskTargetNote>,
    onAddTask: (text: String, targetNoteId: String?) -> Unit,
    onToggleTask: (PlumeTaskItem) -> Unit,
    onRenameTask: (PlumeTaskItem, String) -> Unit,
    onDeleteTask: (PlumeTaskItem) -> Unit,
    onOpenNote: (noteId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    var draftText by remember { mutableStateOf("") }
    var selectedTargetNoteId by remember(targetNotes) {
        mutableStateOf(
            targetNotes.firstOrNull {
                it.title.equals(strings.features.tasksDefaultNoteTitle, ignoreCase = true) || it.hasChecklist
            }?.id
        )
    }
    var targetMenuExpanded by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(TasksFilter.ALL) }
    var groupByNote by remember { mutableStateOf(false) }
    var renamingTask by remember { mutableStateOf<PlumeTaskItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val selectedTargetLabel = remember(selectedTargetNoteId, targetNotes, strings.features.tasksDefaultNoteTitle) {
        val found = targetNotes.firstOrNull { it.id == selectedTargetNoteId }
        found?.title?.ifBlank { strings.untitledNote } ?: strings.features.tasksDefaultNoteTitle
    }

    val filteredTasks = remember(tasks, activeFilter) {
        when (activeFilter) {
            TasksFilter.ALL -> tasks
            TasksFilter.ACTIVE -> tasks.filter { !it.checked }
            TasksFilter.COMPLETED -> tasks.filter { it.checked }
        }
    }

    fun submitQuickAdd() {
        val clean = draftText.trim()
        if (clean.isEmpty()) return
        onAddTask(clean, selectedTargetNoteId)
        draftText = ""
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Quick-add card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AddTask,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draftText.isEmpty()) {
                        Text(
                            text = strings.features.addTaskHint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitQuickAdd() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_quick_add_input")
                    )
                }

                // Target note selector
                Box {
                    Surface(
                        onClick = { targetMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_target_note_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = strings.features.tasksTargetNoteLabel,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = selectedTargetLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 88.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = targetMenuExpanded,
                        onDismissRequest = { targetMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.features.tasksDefaultNoteTitle) },
                            trailingIcon = if (selectedTargetNoteId == null) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = {
                                selectedTargetNoteId = null
                                targetMenuExpanded = false
                            }
                        )
                        targetNotes.take(12).forEach { note ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = note.title.ifBlank { strings.untitledNote },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = if (selectedTargetNoteId == note.id) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = {
                                    selectedTargetNoteId = note.id
                                    targetMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = ::submitQuickAdd,
                    enabled = draftText.isNotBlank(),
                    modifier = Modifier.testTag("task_quick_add_submit")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = strings.addChecklistItem,
                        tint = if (draftText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Filter row + By note toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = activeFilter == TasksFilter.ALL,
                onClick = { activeFilter = TasksFilter.ALL },
                label = { Text(strings.features.tasksAllTab) },
                modifier = Modifier.testTag("tasks_filter_all")
            )
            FilterChip(
                selected = activeFilter == TasksFilter.ACTIVE,
                onClick = { activeFilter = TasksFilter.ACTIVE },
                label = { Text(strings.features.tasksActiveTab) },
                modifier = Modifier.testTag("tasks_filter_active")
            )
            FilterChip(
                selected = activeFilter == TasksFilter.COMPLETED,
                onClick = { activeFilter = TasksFilter.COMPLETED },
                label = { Text(strings.features.tasksCompletedTab) },
                modifier = Modifier.testTag("tasks_filter_completed")
            )
            FilterChip(
                selected = groupByNote,
                onClick = { groupByNote = !groupByNote },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(strings.features.tasksByNoteToggle) },
                modifier = Modifier.testTag("tasks_group_toggle")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredTasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                    Text(
                        text = strings.features.tasksEmptyTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = strings.features.tasksEmptySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 300.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (groupByNote) {
                    val grouped = filteredTasks.groupBy { it.noteId }
                    grouped.forEach { (noteId, groupItems) ->
                        val first = groupItems.first()
                        val groupTitle = first.noteTitle.ifBlank { strings.untitledNote }
                        item(key = "group_header_$noteId") {
                            Surface(
                                onClick = { onOpenNote(noteId) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .testTag("tasks_group_header_$noteId")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(first.noteColor.accent)
                                    )
                                    Text(
                                        text = groupTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${groupItems.count { !it.checked }}/${groupItems.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        items(
                            items = groupItems,
                            key = { "task_${it.noteId}_${it.blockId}_${it.itemId}" }
                        ) { task ->
                            TaskRowCard(
                                task = task,
                                showNoteBadge = false,
                                onToggle = { onToggleTask(task) },
                                onEdit = {
                                    renamingTask = task
                                    renameDraft = task.text
                                },
                                onDelete = { onDeleteTask(task) },
                                onOpenNote = { onOpenNote(task.noteId) }
                            )
                        }
                    }
                } else {
                    val active = filteredTasks.filter { !it.checked }
                    val completed = filteredTasks.filter { it.checked }

                    items(
                        items = active,
                        key = { "task_${it.noteId}_${it.blockId}_${it.itemId}" }
                    ) { task ->
                        TaskRowCard(
                            task = task,
                            showNoteBadge = true,
                            onToggle = { onToggleTask(task) },
                            onEdit = {
                                renamingTask = task
                                renameDraft = task.text
                            },
                            onDelete = { onDeleteTask(task) },
                            onOpenNote = { onOpenNote(task.noteId) }
                        )
                    }

                    if (completed.isNotEmpty()) {
                        item(key = "tasks_done_header") {
                            Text(
                                text = "${strings.features.tasksDoneSection} (${completed.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(
                            items = completed,
                            key = { "task_done_${it.noteId}_${it.blockId}_${it.itemId}" }
                        ) { task ->
                            TaskRowCard(
                                task = task,
                                showNoteBadge = true,
                                onToggle = { onToggleTask(task) },
                                onEdit = {
                                    renamingTask = task
                                    renameDraft = task.text
                                },
                                onDelete = { onDeleteTask(task) },
                                onOpenNote = { onOpenNote(task.noteId) }
                            )
                        }
                    }
                }
            }
        }
    }

    val editing = renamingTask
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { renamingTask = null },
            title = { Text(strings.features.tasksRenameAction) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = renameDraft.trim()
                        if (cleaned.isNotEmpty()) {
                            onRenameTask(editing, cleaned)
                        }
                        renamingTask = null
                    }
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTask = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun TaskRowCard(
    task: PlumeTaskItem,
    showNoteBadge: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenNote: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val noteTitle = task.noteTitle.ifBlank { strings.untitledNote }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = if (task.checked) 0.16f else 0.28f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_row_${task.itemId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.checked,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("task_checkbox_${task.itemId}")
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onEdit)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = task.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (task.checked) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.checked) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (showNoteBadge) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenNote)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = strings.features.tasksOpenNoteAction,
                            tint = task.noteColor.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = noteTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("task_edit_${task.itemId}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = strings.features.tasksRenameAction,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("task_delete_${task.itemId}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = strings.features.tasksDeleteAction,
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
