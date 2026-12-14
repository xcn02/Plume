package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.NoteSortOrder
import com.example.ui.theme.LocalPlumeStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortNotesSheet(
    selectedOrder: NoteSortOrder,
    alwaysPinFirst: Boolean,
    onSelectOrder: (NoteSortOrder) -> Unit,
    onSetAlwaysPinFirst: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current

    val generalOptions = listOf(
        Triple(NoteSortOrder.TITLE_ASC, strings.sortTitleAsc, Icons.Default.SortByAlpha),
        Triple(NoteSortOrder.TITLE_DESC, strings.sortTitleDesc, Icons.Default.SortByAlpha),
        Triple(NoteSortOrder.COLOR, strings.sortColor, Icons.Default.Palette)
    )

    val chronologyOptions = listOf(
        Triple(NoteSortOrder.UPDATED_DESC, strings.sortUpdatedDesc, Icons.AutoMirrored.Filled.Sort),
        Triple(NoteSortOrder.UPDATED_ASC, strings.sortUpdatedAsc, Icons.AutoMirrored.Filled.Sort),
        Triple(NoteSortOrder.CREATED_DESC, strings.sortCreatedDesc, Icons.Default.Schedule),
        Triple(NoteSortOrder.CREATED_ASC, strings.sortCreatedAsc, Icons.Default.Schedule)
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.sortSheetTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clickable { onSetAlwaysPinFirst(!alwaysPinFirst) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = strings.alwaysPinFirstLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = alwaysPinFirst,
                        onCheckedChange = onSetAlwaysPinFirst,
                        modifier = Modifier.testTag("sort_always_pin_first_switch")
                    )
                }
            }

            Text(
                text = strings.sortChronologySection.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                chronologyOptions.forEach { (order, label, icon) ->
                    SortOptionRow(
                        label = label,
                        icon = icon,
                        selected = selectedOrder == order,
                        onClick = {
                            onSelectOrder(order)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("sort_option_${order.name}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Text(
                text = strings.sortGeneralSection.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                generalOptions.forEach { (order, label, icon) ->
                    SortOptionRow(
                        label = label,
                        icon = icon,
                        selected = selectedOrder == order,
                        onClick = {
                            onSelectOrder(order)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("sort_option_${order.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SortOptionRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
