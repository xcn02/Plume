package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.media.decodeScaledBitmap
import com.example.data.stickynotes.DirectStickyNotesAccessUnavailable
import com.example.data.stickynotes.StickyNote
import com.example.data.stickynotes.StickyNotesReader
import com.example.data.stickynotes.StickyNotesWalMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

@Composable
internal fun StickyNotesPanel(french: Boolean) {
    fun label(fr: String, en: String) = if (french) fr else en

    val context = LocalContext.current
    var source by rememberSaveable { mutableStateOf<Uri?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var useTemporaryFile by remember { mutableStateOf(false) }
    var result by remember(source, attempt) { mutableStateOf<Result<List<StickyNote>>?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            useTemporaryFile = false
            source = uri
            attempt++
        }
    }
    OutlinedButton(
        onClick = { picker.launch(arrayOf("*/*")) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label("Ouvrir Notes.db (Simple Sticky Notes)", "Open Notes.db (Simple Sticky Notes)"))
    }

    val uri = source ?: return
    var expandedImage by remember(uri, attempt) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(uri, attempt) {
        val copy = useTemporaryFile
        coroutineScope {
            result = suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                val worker: Job = launch(Dispatchers.IO) {
                    val read = try {
                        Result.success(
                            if (copy) {
                                StickyNotesReader.readTemporary(context.contentResolver, uri, context.cacheDir, cancellation)
                            } else {
                                StickyNotesReader.readDirect(context.contentResolver, uri, cancellation)
                            }
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                    continuation.resume(read)
                }
                continuation.invokeOnCancellation {
                    worker.cancel()
                    cancellation.cancel()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { source = null },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Simple Sticky Notes", style = MaterialTheme.typography.headlineSmall)
                Text(label("Lecture seule", "Read only"))
                TextButton(onClick = { source = null }) { Text(label("Fermer", "Close")) }
                val loaded = result
                val error = loaded?.exceptionOrNull()
                when {
                    loaded == null -> CircularProgressIndicator()
                    error is DirectStickyNotesAccessUnavailable -> {
                        Text(label(
                            "Ce montage ne permet pas la lecture directe de SQLite. Une copie privée temporaire peut servir à la lecture. Elle est supprimée après ouverture.",
                            "This mount cannot open SQLite directly. Reading can use a private temporary copy, deleted after opening."
                        ))
                        OutlinedButton(onClick = { useTemporaryFile = true; attempt++ }) {
                            Text(label("Lire avec une copie temporaire", "Read using a temporary copy"))
                        }
                    }
                    error is StickyNotesWalMode -> Text(label(
                        "Cette base utilise un journal WAL. Choisis une sauvegarde SQLite autonome pour cet essai.",
                        "This database uses a WAL journal. Choose a standalone SQLite backup for this test."
                    ))
                    error != null -> Text(label(
                        "Impossible de lire ce fichier. Vérifie que le montage est accessible et que le fichier est une base Notes.db complète (64 Mio maximum en copie temporaire).",
                        "Could not read this file. Check that the mount is accessible and the file is a complete Notes.db database (64 MiB limit for temporary copies)."
                    ))
                    else -> {
                        val notes = loaded.getOrThrow()
                        OutlinedButton(onClick = { attempt++ }) { Text(label("Actualiser", "Refresh")) }
                        if (notes.isEmpty()) Text(label("Aucune note active.", "No active notes."))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(notes) { note ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    SelectionContainer {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                note.title.ifBlank { label("Sans titre", "Untitled") },
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            if (note.text.isNotBlank()) Text(note.text)
                                        }
                                    }
                                    note.images.forEach { bytes ->
                                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                                            StickyNoteImage(
                                                bytes = bytes,
                                                maxDecodePx = 480,
                                                description = label("Agrandir l’image", "Enlarge image"),
                                                modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                                                onClick = { expandedImage = bytes }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    expandedImage?.let { bytes ->
        Dialog(
            onDismissRequest = { expandedImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    TextButton(onClick = { expandedImage = null }) {
                        Text(label("Fermer l’image", "Close image"))
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        StickyNoteImage(
                            bytes = bytes,
                            maxDecodePx = 1800,
                            description = label("Image de la note", "Note image"),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickyNoteImage(
    bytes: ByteArray,
    maxDecodePx: Int,
    description: String,
    modifier: Modifier,
    onClick: (() -> Unit)? = null
) {
    val bitmap by produceState<Bitmap?>(null, bytes, maxDecodePx) {
        value = withContext(Dispatchers.IO) { decodeScaledBitmap(bytes, maxDecodePx) }
    }
    val image = bitmap ?: return
    Image(
        bitmap = image.asImageBitmap(),
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = if (onClick == null) modifier else modifier.clickable(onClick = onClick)
    )
}
