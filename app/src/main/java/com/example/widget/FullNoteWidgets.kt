package com.example.widget

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.PlumeApplication
import com.example.data.model.NoteColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ResolvedWidgetNote(
    val title: String,
    val content: String,
    val color: NoteColor,
    val noteId: String?,
    val externalUri: String?
)

class FullNoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FullNoteWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetPrefs.deleteConfig(context, it) }
    }
}

class StickyNoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StickyNoteWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetPrefs.deleteConfig(context, it) }
    }
}

class FullNoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val config = WidgetPrefs.loadConfig(context, appWidgetId, WidgetDisplayStyle.TRANSLUCENT_PAPER)
        val resolved = resolveWidgetNote(context, config)
        provideContent {
            SingleNoteFullWidgetContent(
                resolved = resolved,
                style = config.style,
                colorOverride = config.colorOverride
            )
        }
    }
}

class StickyNoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val config = WidgetPrefs.loadConfig(context, appWidgetId, WidgetDisplayStyle.FULL_COLOR)
        val resolved = resolveWidgetNote(context, config)
        provideContent {
            SingleNoteFullWidgetContent(
                resolved = resolved,
                style = config.style,
                colorOverride = config.colorOverride ?: NoteColor.TERRACOTTA
            )
        }
    }
}

private suspend fun resolveWidgetNote(
    context: Context,
    config: WidgetNoteConfig
): ResolvedWidgetNote? = withContext(Dispatchers.IO) {
    val app = context.applicationContext as? PlumeApplication ?: return@withContext null

    val extUri = config.externalUri
    if (!extUri.isNullOrBlank()) {
        val payload = app.backupManager.readExternalTextFile(Uri.parse(extUri)).getOrNull()
        if (payload != null) {
            return@withContext ResolvedWidgetNote(
                title = payload.displayName.substringBeforeLast('.').ifBlank { payload.displayName },
                content = payload.content,
                color = config.colorOverride ?: NoteColor.MIST_BLUE,
                noteId = null,
                externalUri = payload.uriString
            )
        }
    }

    val targetId = config.noteId
    val dbNote = if (!targetId.isNullOrBlank()) {
        app.notesRepository.getNoteById(targetId)
    } else {
        null
    } ?: app.notesRepository.getWidgetNotes(limit = 1).firstOrNull()

    dbNote?.let {
        ResolvedWidgetNote(
            title = it.title.ifBlank { "Note sans titre" },
            content = it.content,
            color = config.colorOverride ?: it.color,
            noteId = it.id,
            externalUri = null
        )
    }
}

private fun stickyVibrantColor(color: NoteColor): Pair<Color, Color> {
    return when (color) {
        NoteColor.PAPER -> Color(0xFFFAF7F2) to Color(0xFF1E1D1B)
        NoteColor.TERRACOTTA -> Color(0xFFD66A00) to Color(0xFFFFFFFF)
        NoteColor.MIST_BLUE -> Color(0xFF155CE0) to Color(0xFFFFFFFF)
        NoteColor.SAGE -> Color(0xFF2D6A4F) to Color(0xFFFFFFFF)
        NoteColor.OCHRE -> Color(0xFFC27C0E) to Color(0xFFFFFFFF)
        NoteColor.LAVENDER -> Color(0xFF6247AA) to Color(0xFFFFFFFF)
        NoteColor.ROSE_CLAY -> Color(0xFFB23A61) to Color(0xFFFFFFFF)
        NoteColor.SLATE -> Color(0xFF3E4A56) to Color(0xFFFFFFFF)
    }
}

@Composable
private fun SingleNoteFullWidgetContent(
    resolved: ResolvedWidgetNote?,
    style: WidgetDisplayStyle,
    colorOverride: NoteColor?
) {
    val activeColor = colorOverride ?: resolved?.color ?: NoteColor.PAPER
    val isSticky = style == WidgetDisplayStyle.FULL_COLOR

    val (bgProvider, titleColorProvider, bodyColorProvider) = if (isSticky) {
        val (vibrantBg, onVibrant) = stickyVibrantColor(activeColor)
        Triple(
            ColorProvider(day = vibrantBg, night = vibrantBg),
            ColorProvider(day = onVibrant, night = onVibrant),
            ColorProvider(day = onVibrant.copy(alpha = 0.94f), night = onVibrant.copy(alpha = 0.94f))
        )
    } else {
        Triple(
            ColorProvider(day = Color(0xE8FAF7F2), night = Color(0xE821201E)),
            ColorProvider(day = Color(0xFF1E1D1B), night = Color(0xFFECE7DF)),
            ColorProvider(day = Color(0xFF33302B), night = Color(0xFFDAD2C5))
        )
    }

    val openAction = when {
        resolved?.noteId != null -> actionStartActivity<MainActivity>(
            parameters = actionParametersOf(
                PlumeWidgetKeys.EXTRA_ACTION to PlumeWidgetKeys.ACTION_OPEN_NOTE,
                PlumeWidgetKeys.EXTRA_NOTE_ID to resolved.noteId
            )
        )
        resolved?.externalUri != null -> actionStartActivity<MainActivity>(
            parameters = actionParametersOf(
                PlumeWidgetKeys.EXTRA_ACTION to PlumeWidgetKeys.ACTION_OPEN_EXTERNAL,
                PlumeWidgetKeys.EXTRA_EXTERNAL_URI to resolved.externalUri
            )
        )
        else -> actionStartActivity<MainActivity>()
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgProvider)
            .cornerRadius(22.dp)
            .padding(14.dp)
    ) {
        if (resolved == null) {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Plume",
                    style = TextStyle(
                        color = titleColorProvider,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "Touchez pour configurer",
                    style = TextStyle(color = bodyColorProvider, fontSize = 12.sp)
                )
            }
        } else {
            Text(
                text = resolved.title,
                style = TextStyle(
                    color = titleColorProvider,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(openAction)
            )

            Spacer(modifier = GlanceModifier.height(6.dp))

            val lines = resolved.content.lines()
            if (lines.isEmpty() || (lines.size == 1 && lines[0].isBlank())) {
                Text(
                    text = "Note vide…",
                    style = TextStyle(color = bodyColorProvider, fontSize = 13.sp),
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openAction)
                )
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(lines) { rawLine ->
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clickable(openAction)
                        ) {
                            Text(
                                text = rawLine.ifEmpty { " " },
                                style = TextStyle(
                                    color = bodyColorProvider,
                                    fontSize = 13.sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
