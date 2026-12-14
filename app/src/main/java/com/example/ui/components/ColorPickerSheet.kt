package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.NoteColor
import com.example.ui.theme.LocalPlumeStrings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ColorPickerSheet(
    selectedColor: NoteColor,
    language: AppLanguage,
    onSelectColor: (NoteColor) -> Unit,
    onDismiss: () -> Unit,
    suggestedColor: NoteColor? = null,
    customColorLabels: Map<NoteColor, String> = emptyMap()
) {
    val strings = LocalPlumeStrings.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = strings.colorLabel,
                style = MaterialTheme.typography.titleLarge
            )
            if (suggestedColor != null && suggestedColor != selectedColor) {
                Spacer(modifier = Modifier.height(10.dp))
                androidx.compose.material3.AssistChip(
                    onClick = {
                        onSelectColor(suggestedColor)
                        onDismiss()
                    },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(suggestedColor.accent)
                        )
                    },
                    label = {
                        val colorLabel = customColorLabels[suggestedColor]?.takeIf { it.isNotBlank() }
                            ?: if (language == AppLanguage.FR) suggestedColor.labelFr else suggestedColor.labelEn
                        Text("${strings.smartColorSuggestionLabel} : $colorLabel")
                    },
                    modifier = Modifier.testTag("smart_color_suggestion_chip")
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                NoteColor.entries.forEach { color ->
                    val swatch = color.containerColor(isDark)
                    val isSelected = color == selectedColor
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable {
                                onSelectColor(color)
                                onDismiss()
                            }
                            .testTag("color_swatch_${color.name}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) color.accent else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = color.accent
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val displayLabel = customColorLabels[color]?.takeIf { it.isNotBlank() }
                            ?: if (language == AppLanguage.FR) color.labelFr else color.labelEn
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
