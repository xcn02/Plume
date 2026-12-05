package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.sync.NoteExportFormat
import com.example.ui.theme.LocalPlumeStrings

@Composable
fun NoteExportDialog(
    noteTitle: String,
    onSaveToFile: (NoteExportFormat) -> Unit,
    onShare: (NoteExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val items = listOf(
        Triple(NoteExportFormat.MARKDOWN, strings.exportFormatMd to strings.exportFormatMdDesc, Icons.Default.Code),
        Triple(NoteExportFormat.HTML, strings.exportFormatHtml to strings.exportFormatHtmlDesc, Icons.Outlined.Language),
        Triple(NoteExportFormat.PDF, strings.exportFormatPdf to strings.exportFormatPdfDesc, Icons.Default.PictureAsPdf),
        Triple(NoteExportFormat.TEXT, strings.exportFormatTxt to strings.exportFormatTxtDesc, Icons.Outlined.Description)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(strings.exportFormatTitle, style = MaterialTheme.typography.titleLarge)
                if (noteTitle.isNotBlank()) {
                    Text(
                        text = noteTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { (format, labels, icon) ->
                    val (title, desc) = labels
                    ExportFormatCard(
                        title = title,
                        description = desc,
                        icon = icon,
                        onSave = {
                            onDismiss()
                            onSaveToFile(format)
                        },
                        onShare = {
                            onDismiss()
                            onShare(format)
                        },
                        testTagPrefix = "export_${format.extension}"
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
private fun ExportFormatCard(
    title: String,
    description: String,
    icon: ImageVector,
    onSave: () -> Unit,
    onShare: () -> Unit,
    testTagPrefix: String
) {
    val strings = LocalPlumeStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSave,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_save")
                ) {
                    Icon(Icons.Default.SaveAs, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.saveFileAction, style = MaterialTheme.typography.labelMedium)
                }
                FilledTonalButton(
                    onClick = onShare,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_share")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.shareAction, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
