package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.media.decodeScaledBitmap
import com.example.data.model.AppLanguage
import com.example.data.stickynotes.DirectStickyNotesAccessUnavailable
import com.example.data.stickynotes.StickyNote
import com.example.data.stickynotes.StickyNotesReader
import com.example.data.stickynotes.StickyNotesWalMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

internal class LinkedStickyNotes {
    var uri by mutableStateOf<Uri?>(null)
    var notes by mutableStateOf<List<StickyNote>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<Throwable?>(null)
    var link: () -> Unit = {}
    var refresh: () -> Unit = {}
    var unlink: () -> Unit = {}
    var allowTemporaryCopy: () -> Unit = {}
}

@Composable
internal fun rememberLinkedStickyNotes(): LinkedStickyNotes {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("sticky_notes_source", 0) }
    val linked = remember(prefs) { LinkedStickyNotes().apply { uri = prefs.getString("uri", null)?.let(Uri::parse) } }
    var attempt by remember { mutableIntStateOf(0) }
    var temporary by remember { mutableStateOf(prefs.getBoolean("temporary", false)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            temporary = false
            val persisted = runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            prefs.edit().remove("uri").remove("temporary").apply {
                if (persisted) putString("uri", uri.toString())
            }.apply()
            linked.notes = emptyList()
            linked.error = null
            linked.uri = uri
            attempt++
        }
    }
    linked.link = { picker.launch(arrayOf("*/*")) }
    linked.refresh = { attempt++ }
    linked.unlink = {
        linked.uri = null
        linked.notes = emptyList()
        linked.error = null
        linked.loading = false
        temporary = false
        prefs.edit().remove("uri").remove("temporary").apply()
    }
    linked.allowTemporaryCopy = {
        temporary = true
        if (prefs.contains("uri")) prefs.edit().putBoolean("temporary", true).apply()
        attempt++
    }
    val uri = linked.uri
    LaunchedEffect(uri, attempt) {
        if (uri == null) return@LaunchedEffect
        linked.loading = true
        linked.error = null
        val useCopy = temporary
        val read: Result<List<StickyNote>> = coroutineScope {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                val worker = launch(Dispatchers.IO) {
                    val result = try {
                        Result.success(if (useCopy) {
                            StickyNotesReader.readTemporary(context.contentResolver, uri, context.cacheDir, cancellation)
                        } else StickyNotesReader.readDirect(context.contentResolver, uri, cancellation))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                    continuation.resume(result)
                }
                continuation.invokeOnCancellation { worker.cancel(); cancellation.cancel() }
            }
        }
        read.onSuccess { linked.notes = it }.onFailure { linked.error = it }
        linked.loading = false
    }
    return linked
}

internal fun AppLanguage.stickyLabel(fr: String, en: String): String = if (this == AppLanguage.FR) fr else en

@Composable
internal fun StickyNotesPanel(source: LinkedStickyNotes, language: AppLanguage) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = source.link) {
            Text(language.stickyLabel("Lier Notes.db (Simple Sticky Notes)", "Link Notes.db (Simple Sticky Notes)"))
        }
        if (source.uri != null) {
            val label = when {
                source.loading -> language.stickyLabel("Chargement…", "Loading…")
                source.error is DirectStickyNotesAccessUnavailable -> language.stickyLabel(
                    "Lecture directe indisponible. Autorise une copie temporaire pour lire la base.",
                    "Direct reading is unavailable. Allow a temporary copy to read the database."
                )
                source.error is StickyNotesWalMode -> language.stickyLabel(
                    "La base utilise un journal WAL. Choisis une sauvegarde SQLite autonome.",
                    "The database uses WAL. Select a standalone SQLite backup."
                )
                source.error != null -> language.stickyLabel("Impossible de lire la base.", "Could not read the database.")
                else -> language.stickyLabel(
                    "${source.notes.size} note(s) sur l’accueil · Lecture seule",
                    "${source.notes.size} note(s) on the home screen · Read only"
                )
            }
            Text(label, style = MaterialTheme.typography.bodySmall)
            if (source.error is DirectStickyNotesAccessUnavailable) {
                OutlinedButton(onClick = source.allowTemporaryCopy) {
                    Text(language.stickyLabel("Lire avec une copie temporaire", "Read using a temporary copy"))
                }
            }
            TextButton(onClick = source.refresh, enabled = !source.loading) {
                Text(language.stickyLabel("Actualiser", "Refresh"))
            }
            TextButton(onClick = source.unlink) {
                Text(language.stickyLabel("Délier Notes.db", "Unlink Notes.db"))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickyNoteScreen(note: StickyNote?, loading: Boolean, language: AppLanguage, onBack: () -> Unit) {
    var expandedImage by remember(note?.id) { mutableStateOf<ByteArray?>(null) }
    val title = note?.title?.takeIf { it.isNotBlank() }
        ?: language.stickyLabel("Sans titre", "Untitled")
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(title, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, language.stickyLabel("Retour", "Back"))
                }
            }
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text(language.stickyLabel("Simple Sticky Notes · Lecture seule", "Simple Sticky Notes · Read only")) }
            if (loading && note == null) item { CircularProgressIndicator() }
            else if (note == null) item { Text(language.stickyLabel("Note indisponible.", "Note unavailable.")) }
            if (note != null) {
                item {
                    SelectionContainer {
                        if (note.formattedText.isEmpty()) Text(note.text)
                        else Text(buildAnnotatedString {
                            note.formattedText.forEach { run ->
                                val style = run.style
                                val decorations = listOfNotNull(
                                    TextDecoration.Underline.takeIf { style.underline },
                                    TextDecoration.LineThrough.takeIf { style.strike }
                                )
                                withStyle(SpanStyle(
                                    color = style.color?.let { Color(it) } ?: Color.Unspecified,
                                    background = style.highlight?.let { Color(it) } ?: Color.Unspecified,
                                    fontWeight = FontWeight.Bold.takeIf { style.bold },
                                    fontStyle = FontStyle.Italic.takeIf { style.italic },
                                    textDecoration = TextDecoration.combine(decorations)
                                )) { append(run.text) }
                            }
                        })
                    }
                }
                items(note.images.size) { index ->
                    val bytes = note.images[index]
                    StickyNoteImage(bytes, 480, language.stickyLabel("Agrandir l’image", "Enlarge image"),
                        Modifier.fillMaxWidth().heightIn(max = 200.dp), onClick = { expandedImage = bytes })
                }
            }
        }
    }
    expandedImage?.let { bytes ->
        Dialog(onDismissRequest = { expandedImage = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    TextButton(onClick = { expandedImage = null }) { Text(language.stickyLabel("Fermer l’image", "Close image")) }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        StickyNoteImage(bytes, 1800, language.stickyLabel("Image de la note", "Note image"), Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun StickyNoteImage(bytes: ByteArray, maxDecodePx: Int, description: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val bitmap by produceState<Bitmap?>(null, bytes, maxDecodePx) {
        value = withContext(Dispatchers.IO) { decodeScaledBitmap(bytes, maxDecodePx) }
    }
    val image = bitmap ?: return
    Image(image.asImageBitmap(), description, if (onClick == null) modifier else modifier.clickable(onClick = onClick),
        contentScale = ContentScale.Fit)
}
