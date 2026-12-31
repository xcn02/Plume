package com.example.features.tasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.TaskRecurrence
import com.example.ui.theme.LocalPlumeStrings
import java.util.Calendar

enum class TasksFilter {
    ALL,
    ACTIVE,
    COMPLETED
}

@Composable
fun TasksTabContent(
    tasks: List<PlumeTaskItem>,
    noteReminders: List<PlumeReminderItem> = emptyList(),
    targetNotes: List<TaskTargetNote>,
    onAddTask: (text: String, targetNoteId: String?, dueAt: Long?) -> Unit,
    onToggleTask: (PlumeTaskItem) -> Unit,
    onRenameTask: (PlumeTaskItem, String) -> Unit,
    onUpdateTaskMeta: (PlumeTaskItem, TaskMetaPatch) -> Unit = { _, _ -> },
    onMoveTask: (PlumeTaskItem, targetNoteId: String?) -> Unit = { _, _ -> },
    onDeleteTask: (PlumeTaskItem) -> Unit,
    onClearNoteReminder: (noteId: String) -> Unit = {},
    onOpenNote: (noteId: String) -> Unit,
    onRequestNotificationPermission: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val context = LocalContext.current
    val isFr = strings.backLabel == "Retour"
    var draftText by remember { mutableStateOf("") }
    var draftDueAt by remember { mutableStateOf<Long?>(null) }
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
    var metaTask by remember { mutableStateOf<PlumeTaskItem?>(null) }
    var movingTask by remember { mutableStateOf<PlumeTaskItem?>(null) }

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

    val visibleReminders = remember(noteReminders, activeFilter) {
        if (activeFilter == TasksFilter.COMPLETED) emptyList() else noteReminders
    }

    fun pickDateTime(initialTs: Long?, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = initialTs ?: TasksManager.presetTomorrowMorning()
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        val result = Calendar.getInstance().apply {
                            set(year, month, day, hour, minute, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        onPicked(result.timeInMillis)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun submitQuickAdd() {
        val clean = draftText.trim()
        if (clean.isEmpty()) return
        onAddTask(clean, selectedTargetNoteId, draftDueAt)
        draftText = ""
        draftDueAt = null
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
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                            .padding(vertical = 8.dp, horizontal = 4.dp),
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Target note selector
                    Box {
                        Surface(
                            onClick = { targetMenuExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("task_target_note_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                    modifier = Modifier.widthIn(max = 128.dp)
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
                            targetNotes.take(15).forEach { note ->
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

                    // Due date pill
                    Surface(
                        onClick = { pickDateTime(draftDueAt) { picked -> draftDueAt = picked } },
                        shape = RoundedCornerShape(10.dp),
                        color = if (draftDueAt != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_quick_add_due")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (draftDueAt != null) Icons.Default.Schedule else Icons.Default.CalendarToday,
                                contentDescription = if (isFr) "Échéance" else "Due date",
                                tint = if (draftDueAt != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (draftDueAt != null) {
                                    TasksManager.formatLocalDateTimeShort(draftDueAt!!, isFrench = isFr)
                                } else {
                                    if (isFr) "Échéance" else "Due date"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (draftDueAt != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (draftDueAt != null) {
                        IconButton(
                            onClick = { draftDueAt = null },
                            modifier = Modifier.minimumInteractiveComponentSize().size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.cancel,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // View switcher: By Due Date vs By List/Note
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !groupByNote,
                onClick = { groupByNote = false },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("tasks_view_by_due")
            ) {
                Text(if (isFr) "Par échéance" else "By due date", maxLines = 1)
            }
            SegmentedButton(
                selected = groupByNote,
                onClick = { groupByNote = true },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("tasks_view_by_note")
            ) {
                Text(if (isFr) "Par liste" else "By list", maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Status filter chips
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
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredTasks.isEmpty() && visibleReminders.isEmpty()) {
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
            val now = System.currentTimeMillis()
            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (groupByNote) {
                    if (visibleReminders.isNotEmpty()) {
                        item(key = "reminders_section_header") {
                            SectionHeaderLabel(
                                text = if (isFr) "Rappels de notes (${visibleReminders.size})" else "Note reminders (${visibleReminders.size})",
                                isAlert = false
                            )
                        }
                        items(visibleReminders, key = { "rem_${it.noteId}" }) { rem ->
                            NoteReminderRow(
                                reminder = rem,
                                now = now,
                                isFr = isFr,
                                onOpenNote = { onOpenNote(rem.noteId) },
                                onClear = { onClearNoteReminder(rem.noteId) }
                            )
                        }
                    }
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
                                now = now,
                                isFr = isFr,
                                showNoteBadge = false,
                                onToggle = { onToggleTask(task) },
                                onEdit = {
                                    renamingTask = task
                                    renameDraft = task.text
                                },
                                onEditMeta = { metaTask = task },
                                onMove = { movingTask = task },
                                onDelete = { onDeleteTask(task) },
                                onOpenNote = { onOpenNote(task.noteId) }
                            )
                        }
                    }
                } else {
                    val activeTasks = filteredTasks.filter { !it.checked }
                    val completedTasks = filteredTasks.filter { it.checked }

                    for (bucket in DUE_BUCKET_ORDER) {
                        val bTasks = activeTasks.filter { TasksManager.bucketForTimestamp(it.dueAt, now) == bucket }
                        val bReminders = visibleReminders.filter { TasksManager.bucketForTimestamp(it.reminderAt, now) == bucket }
                        if (bTasks.isEmpty() && bReminders.isEmpty()) continue

                        item(key = "bucket_${bucket.name}") {
                            SectionHeaderLabel(
                                text = "${TasksManager.bucketLabel(bucket, isFr)} (${bTasks.size + bReminders.size})",
                                isAlert = bucket == DueBucket.OVERDUE
                            )
                        }
                        items(bReminders, key = { "b_rem_${bucket.name}_${it.noteId}" }) { rem ->
                            NoteReminderRow(
                                reminder = rem,
                                now = now,
                                isFr = isFr,
                                onOpenNote = { onOpenNote(rem.noteId) },
                                onClear = { onClearNoteReminder(rem.noteId) }
                            )
                        }
                        items(
                            items = bTasks,
                            key = { "b_task_${it.noteId}_${it.blockId}_${it.itemId}" }
                        ) { task ->
                            TaskRowCard(
                                task = task,
                                now = now,
                                isFr = isFr,
                                showNoteBadge = true,
                                onToggle = { onToggleTask(task) },
                                onEdit = {
                                    renamingTask = task
                                    renameDraft = task.text
                                },
                                onEditMeta = { metaTask = task },
                                onMove = { movingTask = task },
                                onDelete = { onDeleteTask(task) },
                                onOpenNote = { onOpenNote(task.noteId) }
                            )
                        }
                    }

                    if (completedTasks.isNotEmpty()) {
                        item(key = "tasks_done_header") {
                            SectionHeaderLabel(
                                text = "${strings.features.tasksDoneSection} (${completedTasks.size})",
                                isAlert = false
                            )
                        }
                        items(
                            items = completedTasks,
                            key = { "task_done_${it.noteId}_${it.blockId}_${it.itemId}" }
                        ) { task ->
                            TaskRowCard(
                                task = task,
                                now = now,
                                isFr = isFr,
                                showNoteBadge = true,
                                onToggle = { onToggleTask(task) },
                                onEdit = {
                                    renamingTask = task
                                    renameDraft = task.text
                                },
                                onEditMeta = { metaTask = task },
                                onMove = { movingTask = task },
                                onDelete = { onDeleteTask(task) },
                                onOpenNote = { onOpenNote(task.noteId) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Rename dialog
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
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
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renamingTask = null }) { Text(strings.cancel) }
            }
        )
    }

    // Due date / reminder / recurrence dialog
    val mTask = metaTask
    if (mTask != null) {
        TaskMetaDialog(
            task = mTask,
            isFr = isFr,
            onPickDateTime = ::pickDateTime,
            onSave = { patch ->
                if (patch.updateReminderAt && patch.reminderAt != null) {
                    onRequestNotificationPermission?.invoke()
                }
                onUpdateTaskMeta(mTask, patch)
                metaTask = null
            },
            onDismiss = { metaTask = null }
        )
    }

    // Move task to another note/list dialog
    val mvTask = movingTask
    if (mvTask != null) {
        AlertDialog(
            onDismissRequest = { movingTask = null },
            title = { Text(if (isFr) "Déplacer vers une liste" else "Move to list") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    targetNotes.filter { it.id != mvTask.noteId }.forEach { target ->
                        Surface(
                            onClick = {
                                onMoveTask(mvTask, target.id)
                                movingTask = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(target.color.accent)
                                )
                                Text(
                                    text = target.title.ifBlank { strings.untitledNote },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onMoveTask(mvTask, null)
                            movingTask = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Text(if (isFr) "Nouvelle note « Tâches »" else "New Tasks note")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movingTask = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun SectionHeaderLabel(text: String, isAlert: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun NoteReminderRow(
    reminder: PlumeReminderItem,
    now: Long,
    isFr: Boolean,
    onOpenNote: () -> Unit,
    onClear: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val isOverdue = reminder.reminderAt < now
    Surface(
        onClick = onOpenNote,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (isOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_reminder_row_${reminder.noteId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = if (isFr) "Rappel de note" else "Note reminder",
                tint = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = reminder.noteTitle.ifBlank { strings.untitledNote },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = TasksManager.formatLocalDateTimeShort(reminder.reminderAt, now, isFr),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onClear,
                modifier = Modifier.testTag("note_reminder_clear_${reminder.noteId}")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = if (isFr) "Supprimer le rappel" else "Remove reminder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TaskRowCard(
    task: PlumeTaskItem,
    now: Long,
    isFr: Boolean,
    showNoteBadge: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onEditMeta: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onOpenNote: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val noteTitle = task.noteTitle.ifBlank { strings.untitledNote }
    var menuOpen by remember { mutableStateOf(false) }
    val isOverdue = !task.checked && task.dueAt != null && task.dueAt < now

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outline.copy(alpha = if (task.checked) 0.16f else 0.28f)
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
                    .clickable(onClick = onEditMeta)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (task.dueAt != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = TasksManager.formatLocalDateTimeShort(task.dueAt, now, isFr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (task.reminderAt != null) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = if (isFr) "Rappel actif" else "Reminder active",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (task.recurrence != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Repeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = TasksManager.recurrenceLabel(task.recurrence, isFr),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (showNoteBadge) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenNote)
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = strings.features.tasksOpenNoteAction,
                                tint = task.noteColor.accent,
                                modifier = Modifier.size(12.dp)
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
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("task_menu_${task.itemId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = if (isFr) "Options de la tâche" else "Task options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isFr) "Modifier" else "Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isFr) "Échéance et répétition" else "Due & repeat") },
                        leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEditMeta()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isFr) "Déplacer vers une liste" else "Move to list") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onMove()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.features.tasksOpenNoteAction) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenNote()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.features.tasksDeleteAction, color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TaskMetaDialog(
    task: PlumeTaskItem,
    isFr: Boolean,
    onPickDateTime: (Long?, (Long) -> Unit) -> Unit,
    onSave: (TaskMetaPatch) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    var dueAt by remember(task.itemId) { mutableStateOf(task.dueAt) }
    var reminderAt by remember(task.itemId) { mutableStateOf(task.reminderAt) }
    var recurrence by remember(task.itemId) { mutableStateOf(task.recurrence) }

    val shortRecurrence: (TaskRecurrence?) -> String = { rec ->
        when (rec) {
            null -> if (isFr) "Aucune" else "None"
            TaskRecurrence.DAILY -> if (isFr) "Quotidienne" else "Daily"
            TaskRecurrence.WEEKDAYS -> if (isFr) "Jours ouvrés" else "Weekdays"
            TaskRecurrence.WEEKLY -> if (isFr) "Hebdomadaire" else "Weekly"
            TaskRecurrence.MONTHLY -> if (isFr) "Mensuelle" else "Monthly"
            TaskRecurrence.YEARLY -> if (isFr) "Annuelle" else "Yearly"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isFr) "Échéance et répétition" else "Due date & repeat",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Section 1: Échéance
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isFr) "Échéance" else "Due date",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (dueAt != null) {
                            Text(
                                text = if (isFr) "Retirer" else "Clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { dueAt = null }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    dueAt?.let { ts ->
                        Text(
                            text = TasksManager.formatLocalDateTimeShort(ts, isFrench = isFr),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetaChoiceButton(
                            label = if (isFr) "Aujourd’hui" else "Today",
                            selected = false,
                            onClick = { dueAt = TasksManager.presetLaterToday() },
                            modifier = Modifier.weight(1f)
                        )
                        MetaChoiceButton(
                            label = if (isFr) "Demain 8h" else "Tomorrow",
                            selected = false,
                            onClick = { dueAt = TasksManager.presetTomorrowMorning() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetaChoiceButton(
                            label = if (isFr) "Sem. prochaine" else "Next week",
                            selected = false,
                            onClick = { dueAt = TasksManager.presetNextWeekMorning() },
                            modifier = Modifier.weight(1f)
                        )
                        MetaChoiceButton(
                            label = if (isFr) "Choisir date…" else "Pick date…",
                            selected = false,
                            onClick = { onPickDateTime(dueAt) { dueAt = it } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // Section 2: Rappel
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isFr) "Rappel" else "Reminder",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (reminderAt != null) {
                            Text(
                                text = if (isFr) "Retirer" else "Clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { reminderAt = null }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    reminderAt?.let { ts ->
                        Text(
                            text = "🔔 ${TasksManager.formatLocalDateTimeShort(ts, isFrench = isFr)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (dueAt != null) {
                            MetaChoiceButton(
                                label = if (isFr) "À l’échéance" else "At due time",
                                selected = reminderAt == dueAt,
                                onClick = { reminderAt = dueAt },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        MetaChoiceButton(
                            label = if (isFr) "Choisir heure…" else "Pick time…",
                            selected = reminderAt != null && reminderAt != dueAt,
                            onClick = { onPickDateTime(reminderAt ?: dueAt) { reminderAt = it } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // Section 3: Répétition
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isFr) "Répétition" else "Repeat",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val recPairs = listOf(
                        null to TaskRecurrence.DAILY,
                        TaskRecurrence.WEEKDAYS to TaskRecurrence.WEEKLY,
                        TaskRecurrence.MONTHLY to TaskRecurrence.YEARLY
                    )
                    recPairs.forEach { (left, right) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetaChoiceButton(
                                label = shortRecurrence(left),
                                selected = recurrence == left,
                                onClick = { recurrence = left },
                                modifier = Modifier.weight(1f)
                            )
                            MetaChoiceButton(
                                label = shortRecurrence(right),
                                selected = recurrence == right,
                                onClick = { recurrence = right },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = strings.cancel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                TextButton(
                    onClick = {
                        onSave(
                            TaskMetaPatch(
                                updateDueAt = true,
                                dueAt = dueAt,
                                updateReminderAt = true,
                                reminderAt = reminderAt,
                                updateRecurrence = true,
                                recurrence = recurrence
                            )
                        )
                    }
                ) {
                    Text(
                        text = strings.save,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    )
}

