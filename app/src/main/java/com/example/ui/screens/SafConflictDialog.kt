package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.sync.SafConflictChoice
import com.example.data.sync.SafConflictLabel
import com.example.data.sync.SafConflictPreview

@Composable
internal fun SafConflictCard(
    conflicts: List<SafConflictLabel>,
    busy: Boolean,
    language: AppLanguage,
    onOpen: (String) -> Unit
) {
    if (conflicts.isEmpty()) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val label = if (language == AppLanguage.FR) "Conflits à résoudre" else "Conflicts to resolve"
            Text("$label (${conflicts.size})", style = MaterialTheme.typography.titleMedium)
            conflicts.forEach { conflict ->
                TextButton(onClick = { onOpen(conflict.id) }, enabled = !busy) {
                    Text(conflict.title)
                }
            }
        }
    }
}

@Composable
internal fun SafConflictDialog(
    preview: SafConflictPreview,
    busy: Boolean,
    language: AppLanguage,
    onClose: () -> Unit,
    onResolve: (SafConflictChoice, String) -> Unit
) {
    val french = language == AppLanguage.FR
    if (preview.remoteMissing) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(if (french) "Fichier SAF introuvable" else "SAF file missing") },
            text = {
                Text(if (french)
                    "Le fichier « ${preview.filename} » n’apparaît plus dans le dossier. Vérifie sa suppression avant de placer la note dans la corbeille."
                else "The file “${preview.filename}” is missing from the folder. Confirm it was deleted before moving the note to trash.")
            },
            confirmButton = {
                TextButton(onClick = { onResolve(SafConflictChoice.REMOTE, "") }, enabled = !busy) {
                    Text(if (french) "Placer dans la corbeille" else "Move to trash")
                }
            },
            dismissButton = {
                TextButton(onClick = onClose, enabled = !busy) { Text(if (french) "Annuler" else "Cancel") }
            }
        )
        return
    }
    var choice by remember(preview) { mutableStateOf<SafConflictChoice?>(null) }
    var merged by remember(preview) { mutableStateOf(preview.localContent) }
    val choices = if (preview.localTrashed) {
        if (french) listOf("Supprimer le fichier du dossier", "Restaurer depuis le dossier")
        else listOf("Delete this remote version", "Restore the remote version")
    } else if (french) listOf("Garder la version Plume", "Garder la version du dossier",
        "Fusionner manuellement", "Garder les deux (créer une copie)")
    else listOf("Keep Plume version", "Keep folder version", "Merge manually", "Keep both (create a copy)")

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(preview.title.ifBlank { preview.filename }) },
        text = {
            Column(
                Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (french) "Dans Plume" else "In Plume", style = MaterialTheme.typography.titleSmall)
                Text(preview.localContent)
                Text(if (french) "Dans le dossier synchronisé" else "In the synced folder", style = MaterialTheme.typography.titleSmall)
                Text(preview.remoteContent)
                SafConflictChoice.entries.take(choices.size).forEachIndexed { index, option ->
                    FilterChip(
                        selected = choice == option,
                        onClick = { choice = option },
                        enabled = !busy,
                        label = { Text(choices[index]) }
                    )
                }
                if (choice == SafConflictChoice.MERGE) {
                    OutlinedTextField(
                        value = merged,
                        onValueChange = { merged = it },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        label = { Text(if (french) "Texte fusionné" else "Merged text") }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { choice?.let { onResolve(it, merged) } },
                enabled = choice != null && !busy
            ) { Text(if (french) "Appliquer" else "Apply") }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = !busy) { Text(if (french) "Annuler" else "Cancel") }
        }
    )
}
