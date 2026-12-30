package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.NoteType
import com.example.ui.theme.LocalPlumeStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotePropertiesSheet(
    note: Note,
    language: AppLanguage,
    onSetType: (NoteType) -> Unit,
    onSelectColor: (NoteColor) -> Unit,
    onSetFontStyle: (EditorFontStyle?) -> Unit,
    onSetFontSize: (EditorFontSize?) -> Unit,
    onToggleReadOnly: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleVault: () -> Unit,
    onOpenAddTag: () -> Unit,
    onRemoveTag: (String) -> Unit,
    onDismiss: () -> Unit,
    customColorLabels: Map<NoteColor, String> = emptyMap()
) {
    val strings = LocalPlumeStrings.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.propertiesTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            // Export / sync format metadata
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (language == AppLanguage.FR) "Format d'export / synchronisation" else "Export / sync format",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = note.type == NoteType.SIMPLE,
                        onClick = { onSetType(NoteType.SIMPLE) },
                        label = { Text("Texte (.txt)") },
                        modifier = Modifier.testTag("editor_mode_simple")
                    )
                    FilterChip(
                        selected = note.type == NoteType.MARKDOWN,
                        onClick = { onSetType(NoteType.MARKDOWN) },
                        label = { Text("Markdown (.md)") },
                        modifier = Modifier.testTag("editor_mode_markdown")
                    )
                }
            }

            // Note background color
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val activeColorLabel = customColorLabels[note.color]?.takeIf { it.isNotBlank() }
                    ?: if (language == AppLanguage.FR) note.color.labelFr else note.color.labelEn
                Text(
                    text = "${strings.colorLabel} • $activeColorLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NoteColor.entries.forEach { color ->
                        val selected = note.color == color
                        val colorDisplayName = customColorLabels[color]?.takeIf { it.isNotBlank() }
                            ?: if (language == AppLanguage.FR) color.labelFr else color.labelEn
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(color.containerColor(isDark))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) color.accent else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { onSelectColor(color) }
                                .testTag("prop_color_${color.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = colorDisplayName,
                                    tint = color.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Per-note Font style
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.noteFontLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = note.fontStyleOverride == null,
                        onClick = { onSetFontStyle(null) },
                        label = { Text(strings.defaultSettingLabel) }
                    )
                    FilterChip(
                        selected = note.fontStyleOverride == EditorFontStyle.SANS,
                        onClick = { onSetFontStyle(EditorFontStyle.SANS) },
                        label = { Text(strings.fontSans) }
                    )
                    FilterChip(
                        selected = note.fontStyleOverride == EditorFontStyle.SERIF,
                        onClick = { onSetFontStyle(EditorFontStyle.SERIF) },
                        label = { Text(strings.fontSerif) }
                    )
                    FilterChip(
                        selected = note.fontStyleOverride == EditorFontStyle.MONO,
                        onClick = { onSetFontStyle(EditorFontStyle.MONO) },
                        label = { Text(strings.fontMono) }
                    )
                }
            }

            // Per-note Font size
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.noteSizeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = note.fontSizeOverride == null,
                        onClick = { onSetFontSize(null) },
                        label = { Text(strings.defaultSettingLabel) }
                    )
                    FilterChip(
                        selected = note.fontSizeOverride == EditorFontSize.SMALL,
                        onClick = { onSetFontSize(EditorFontSize.SMALL) },
                        label = { Text(strings.fontSmall) }
                    )
                    FilterChip(
                        selected = note.fontSizeOverride == EditorFontSize.MEDIUM,
                        onClick = { onSetFontSize(EditorFontSize.MEDIUM) },
                        label = { Text(strings.fontMedium) }
                    )
                    FilterChip(
                        selected = note.fontSizeOverride == EditorFontSize.LARGE,
                        onClick = { onSetFontSize(EditorFontSize.LARGE) },
                        label = { Text(strings.fontLarge) }
                    )
                }
            }

            // Quick behavior toggles
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.readOnlyLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = note.isReadOnly,
                            onCheckedChange = { onToggleReadOnly() },
                            modifier = Modifier.testTag("prop_readonly_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (note.isPinned) strings.unpinAction else strings.pinAction,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = note.isPinned,
                            onCheckedChange = { onTogglePin() }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onDismiss()
                                onToggleVault()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (note.isVaulted) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (note.isVaulted) strings.removeFromVault else strings.moveToVault,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Tags
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.tagsLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    note.tags.forEach { tag ->
                        InputChip(
                            selected = false,
                            onClick = { onRemoveTag(tag) },
                            label = { Text("#$tag") },
                            trailingIcon = {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        )
                    }
                    InputChip(
                        selected = false,
                        onClick = {
                            onDismiss()
                            onOpenAddTag()
                        },
                        label = { Text("+ tag") },
                        leadingIcon = {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    )
                }
            }

            // Stats & Metadata
            val statsText = if (note.documentJson.isNotBlank()) {
                BlockDocumentCodec.toPlainText(BlockDocumentCodec.decode(note.documentJson))
            } else {
                InlineNoteMediaHelper.stripInlineImageMarkers(note.content)
            }
            val wordCount = statsText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            val lineCount = if (statsText.isEmpty()) 0 else statsText.lines().size
            val dateFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = strings.statsLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val attSuffix = if (note.attachments.isNotEmpty()) {
                        " • ${note.attachments.size} ${strings.attachmentsLabel.lowercase()}"
                    } else {
                        ""
                    }
                    Text(
                        text = "$wordCount ${strings.wordsCount} • ${statsText.length} ${strings.charsCount} • $lineCount ${strings.linesCount}$attSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${strings.createdAtLabel} : ${dateFmt.format(Date(note.createdAt))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${strings.modifiedAtLabel} : ${dateFmt.format(Date(note.updatedAt))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${strings.fileNameLabel} : ${note.remoteFilename}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${strings.syncStatusLabel} : ${note.syncStatus.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
