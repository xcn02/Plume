package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppUiPreferences
import com.example.data.model.BuiltInTemplates
import com.example.data.model.NoteColor
import com.example.data.model.NoteTemplate
import com.example.data.model.NoteType
import com.example.ui.theme.LocalPlumeStrings
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesLibrarySheet(
    uiPrefs: AppUiPreferences,
    onSelectTemplate: (NoteTemplate) -> Unit,
    onSaveCustomTemplate: (NoteTemplate) -> Unit,
    onDeleteCustomTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val builtInTemplates = remember(uiPrefs.language) {
        BuiltInTemplates.listForLanguage(uiPrefs.language)
    }

    var editingTemplate by remember { mutableStateOf<NoteTemplate?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.templatesLibraryTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        editingTemplate = NoteTemplate(
                            id = "custom_${UUID.randomUUID()}",
                            name = "",
                            description = "",
                            titlePattern = "",
                            content = "",
                            type = NoteType.MARKDOWN,
                            color = NoteColor.PAPER,
                            tags = emptyList(),
                            isBuiltIn = false
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("create_custom_template_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.newCustomTemplateAction)
                }
            }

            // Custom templates
            Text(
                text = strings.templatesCustomSection.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
            if (uiPrefs.customTemplates.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.templatesCustomEmpty,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiPrefs.customTemplates.forEach { tpl ->
                        TemplateItemCard(
                            template = tpl,
                            uiPrefs = uiPrefs,
                            isDark = isDark,
                            onApply = {
                                onSelectTemplate(tpl)
                                onDismiss()
                            },
                            onEdit = { editingTemplate = tpl },
                            onDuplicate = {
                                editingTemplate = tpl.copy(
                                    id = "custom_${UUID.randomUUID()}",
                                    name = "${tpl.name} (${strings.duplicateTemplateAction})",
                                    isBuiltIn = false
                                )
                            },
                            onDelete = { onDeleteCustomTemplate(tpl.id) }
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )

            // Built-in templates
            Text(
                text = strings.templatesBuiltInSection.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                builtInTemplates.forEach { tpl ->
                    TemplateItemCard(
                        template = tpl,
                        uiPrefs = uiPrefs,
                        isDark = isDark,
                        onApply = {
                            onSelectTemplate(tpl)
                            onDismiss()
                        },
                        onEdit = null,
                        onDuplicate = {
                            editingTemplate = tpl.copy(
                                id = "custom_${UUID.randomUUID()}",
                                name = tpl.name,
                                isBuiltIn = false
                            )
                        },
                        onDelete = null
                    )
                }
            }
        }
    }

    val target = editingTemplate
    if (target != null) {
        TemplateEditorDialog(
            initial = target,
            uiPrefs = uiPrefs,
            onSave = { saved ->
                onSaveCustomTemplate(saved)
                editingTemplate = null
            },
            onDismiss = { editingTemplate = null }
        )
    }
}

@Composable
private fun TemplateItemCard(
    template: NoteTemplate,
    uiPrefs: AppUiPreferences,
    isDark: Boolean,
    onApply: () -> Unit,
    onEdit: (() -> Unit)?,
    onDuplicate: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val strings = LocalPlumeStrings.current
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = template.color.containerColor(isDark)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onApply)
            .testTag("template_card_${template.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(template.color.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = template.color.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = template.name.ifBlank { strings.untitledNote },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (template.description.isNotBlank()) {
                    Text(
                        text = template.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    val snippet = template.content.lineSequence()
                        .firstOrNull { it.isNotBlank() }
                        ?.trim()
                        .orEmpty()
                    if (snippet.isNotEmpty()) {
                        Text(
                            text = snippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (template.type == NoteType.MARKDOWN) ".md" else ".txt",
                        style = MaterialTheme.typography.labelSmall,
                        color = template.color.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "• ${uiPrefs.colorLabel(template.color)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("template_menu_${template.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = strings.editTemplateAction
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (onEdit != null) {
                        DropdownMenuItem(
                            text = { Text(strings.editTemplateAction) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(strings.duplicateTemplateAction) },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        }
                    )
                    if (onDelete != null) {
                        DropdownMenuItem(
                            text = { Text(strings.deleteTemplateAction, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TemplateEditorDialog(
    initial: NoteTemplate,
    uiPrefs: AppUiPreferences,
    onSave: (NoteTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var description by remember(initial.id) { mutableStateOf(initial.description) }
    var titlePattern by remember(initial.id) { mutableStateOf(initial.titlePattern) }
    var content by remember(initial.id) { mutableStateOf(initial.content) }
    var formattingJson by remember(initial.id) { mutableStateOf(initial.formattingJson) }
    var type by remember(initial.id) { mutableStateOf(initial.type) }
    var color by remember(initial.id) { mutableStateOf(initial.color) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial.name.isBlank()) strings.newCustomTemplateAction else strings.editTemplateAction
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.templateNameLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.templateDescLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_desc_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == NoteType.SIMPLE,
                        onClick = {
                            if (type == NoteType.MARKDOWN) {
                                val (plain, spans) = RichTextCodec.markdownToSimpleRich(content)
                                content = plain
                                formattingJson = RichTextCodec.encodeSpans(spans)
                            }
                            type = NoteType.SIMPLE
                        },
                        label = { Text(strings.simpleNote) }
                    )
                    FilterChip(
                        selected = type == NoteType.MARKDOWN,
                        onClick = {
                            if (type == NoteType.SIMPLE) {
                                val spans = RichTextCodec.decodeSpans(formattingJson)
                                content = RichTextCodec.simpleRichToMarkdown(content, spans)
                                formattingJson = ""
                            }
                            type = NoteType.MARKDOWN
                        },
                        label = { Text(strings.markdownNote) }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoteColor.entries.forEach { candidate ->
                        val selected = color == candidate
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(candidate.containerColor(isDark))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) candidate.accent else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { color = candidate }
                                .testTag("template_color_${candidate.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = uiPrefs.colorLabel(candidate),
                                    tint = candidate.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = titlePattern,
                    onValueChange = { titlePattern = it },
                    label = { Text(strings.templateTitlePatternLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_title_pattern_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(strings.templateContentLabel) },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_content_input")
                )
                Text(
                    text = strings.templatePlaceholderHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            description = description.trim(),
                            titlePattern = titlePattern,
                            content = content,
                            formattingJson = if (type == NoteType.SIMPLE) formattingJson else "",
                            type = type,
                            color = color,
                            isBuiltIn = false
                        )
                    )
                },
                modifier = Modifier.testTag("template_save_confirm_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
