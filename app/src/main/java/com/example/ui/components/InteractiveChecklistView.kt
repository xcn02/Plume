package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.NoteType
import com.example.ui.theme.LocalPlumeStrings

@Composable
fun InteractiveChecklistEditor(
    content: String,
    noteType: NoteType,
    accentColor: Color,
    bodyTextStyle: TextStyle,
    readOnly: Boolean,
    onContentChange: (String) -> Unit,
    onSwitchToTextMode: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val items = remember(content, noteType) {
        ChecklistHelper.parseAllLines(content, noteType)
    }
    val uncheckedItems = remember(items) { items.filter { !it.checked } }
    val checkedItems = remember(items) { items.filter { it.checked } }
    var pendingFocusLine by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("interactive_checklist_editor"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Progress + quick actions row
        if (items.isNotEmpty() || onSwitchToTextMode != null) {
            val total = items.size.coerceAtLeast(1)
            val checkedCount = checkedItems.size
            val progress = if (items.isEmpty()) 0f else checkedCount.toFloat() / total.toFloat()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "$checkedCount / ${items.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (items.isNotEmpty()) {
                    LinearProgressIndicator(
                        progress = { progress },
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (!readOnly && checkedCount > 0) {
                    IconButton(
                        onClick = { onContentChange(ChecklistHelper.uncheckAll(content)) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = strings.uncheckAllAction,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onContentChange(ChecklistHelper.deleteChecked(content)) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = strings.deleteCheckedAction,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (onSwitchToTextMode != null) {
                    TextButton(
                        onClick = onSwitchToTextMode,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("switch_to_text_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.textModeLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Unchecked tasks
        uncheckedItems.forEach { item ->
            ChecklistItemRow(
                item = item,
                accentColor = accentColor,
                bodyTextStyle = bodyTextStyle,
                readOnly = readOnly,
                shouldRequestFocus = pendingFocusLine == item.lineIndex,
                onFocusConsumed = { pendingFocusLine = null },
                onToggleChecked = {
                    onContentChange(ChecklistHelper.toggleItemAtLine(content, item.lineIndex))
                },
                onTextChange = { updatedText ->
                    onContentChange(ChecklistHelper.updateItemTextAtLine(content, item.lineIndex, updatedText))
                },
                onNextItem = {
                    val (updated, insertedLine) = ChecklistHelper.insertItemAfterLine(
                        content = content,
                        afterLineIndex = item.lineIndex,
                        noteType = noteType
                    )
                    pendingFocusLine = insertedLine
                    onContentChange(updated)
                },
                onDelete = {
                    onContentChange(ChecklistHelper.removeItemAtLine(content, item.lineIndex))
                }
            )
        }

        // "+ Add item" row
        if (!readOnly) {
            TextButton(
                onClick = {
                    val afterIdx = uncheckedItems.lastOrNull()?.lineIndex
                    val (updated, insertedLine) = ChecklistHelper.insertItemAfterLine(
                        content = content,
                        afterLineIndex = afterIdx,
                        noteType = noteType
                    )
                    pendingFocusLine = insertedLine
                    onContentChange(updated)
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                modifier = Modifier.testTag("checklist_add_item_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.addChecklistItem,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accentColor
                )
            }
        }

        // Checked tasks section
        if (checkedItems.isNotEmpty()) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            )
            Text(
                text = "${strings.checkedItemsSection} (${checkedItems.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
            )
            checkedItems.forEach { item ->
                ChecklistItemRow(
                    item = item,
                    accentColor = accentColor,
                    bodyTextStyle = bodyTextStyle,
                    readOnly = readOnly,
                    shouldRequestFocus = false,
                    onFocusConsumed = {},
                    onToggleChecked = {
                        onContentChange(ChecklistHelper.toggleItemAtLine(content, item.lineIndex))
                    },
                    onTextChange = { updatedText ->
                        onContentChange(ChecklistHelper.updateItemTextAtLine(content, item.lineIndex, updatedText))
                    },
                    onNextItem = {
                        val (updated, insertedLine) = ChecklistHelper.insertItemAfterLine(
                            content = content,
                            afterLineIndex = item.lineIndex,
                            noteType = noteType
                        )
                        pendingFocusLine = insertedLine
                        onContentChange(updated)
                    },
                    onDelete = {
                        onContentChange(ChecklistHelper.removeItemAtLine(content, item.lineIndex))
                    }
                )
            }
        }
    }
}

@Composable
private fun ChecklistItemRow(
    item: ChecklistLine,
    accentColor: Color,
    bodyTextStyle: TextStyle,
    readOnly: Boolean,
    shouldRequestFocus: Boolean,
    onFocusConsumed: () -> Unit,
    onToggleChecked: () -> Unit,
    onTextChange: (String) -> Unit,
    onNextItem: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(shouldRequestFocus) {
        if (shouldRequestFocus) {
            runCatching { focusRequester.requestFocus() }
            onFocusConsumed()
        }
    }

    val effectiveStyle = bodyTextStyle.copy(
        color = if (item.checked) {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
        } else {
            bodyTextStyle.color
        },
        textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("checklist_row_${item.lineIndex}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = item.checked,
            onCheckedChange = if (readOnly) null else { _ -> onToggleChecked() },
            colors = CheckboxDefaults.colors(
                checkedColor = accentColor,
                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.testTag("checklist_checkbox_${item.lineIndex}")
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (readOnly) {
                Text(
                    text = item.text.ifBlank { strings.checklistItemHint },
                    style = effectiveStyle
                )
            } else {
                BasicTextField(
                    value = item.text,
                    onValueChange = { raw ->
                        if (raw.contains('\n')) {
                            val beforeNewline = raw.substringBefore('\n')
                            onTextChange(beforeNewline)
                            onNextItem()
                        } else {
                            onTextChange(raw)
                        }
                    },
                    textStyle = effectiveStyle,
                    cursorBrush = SolidColor(accentColor),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { onNextItem() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("checklist_input_${item.lineIndex}"),
                    decorationBox = { inner ->
                        if (item.text.isEmpty()) {
                            Text(
                                text = strings.checklistItemHint,
                                style = effectiveStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                )
                            )
                        }
                        inner()
                    }
                )
            }
        }

        if (!readOnly) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("checklist_delete_${item.lineIndex}")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = strings.deleteNote,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
