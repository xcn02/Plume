package com.example.widget

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as dayNightColor
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.PlumeApplication
import com.example.R
import com.example.data.model.NoteColor
import com.example.data.model.NoteType
import com.example.ui.components.ChecklistHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface WidgetDisplayLine {
    val lineIndex: Int

    data class Checklist(
        override val lineIndex: Int,
        val checked: Boolean,
        val text: String
    ) : WidgetDisplayLine

    data class Plain(
        override val lineIndex: Int,
        val text: String
    ) : WidgetDisplayLine
}

data class WidgetParsedBody(
    val rows: List<WidgetDisplayLine>,
    val checkedCount: Int,
    val totalCount: Int
)

object WidgetChecklistParser {
    fun parse(
        content: String,
        isMarkdown: Boolean,
        hideCheckedItems: Boolean
    ): WidgetParsedBody {
        if (content.isBlank()) {
            return WidgetParsedBody(rows = emptyList(), checkedCount = 0, totalCount = 0)
        }
        val rawLines = content.lines()
        var checked = 0
        var total = 0
        val rows = ArrayList<WidgetDisplayLine>(rawLines.size)

        rawLines.forEachIndexed { idx, line ->
            val parsed = ChecklistHelper.parseLine(idx, line, defaultMarkdown = isMarkdown)
            if (parsed != null) {
                total += 1
                if (parsed.checked) checked += 1
                if (!hideCheckedItems || !parsed.checked) {
                    rows.add(
                        WidgetDisplayLine.Checklist(
                            lineIndex = idx,
                            checked = parsed.checked,
                            text = parsed.text
                        )
                    )
                }
            } else if (line.isNotBlank()) {
                rows.add(WidgetDisplayLine.Plain(lineIndex = idx, text = line))
            }
        }

        return WidgetParsedBody(
            rows = rows,
            checkedCount = checked,
            totalCount = total
        )
    }
}

private data class ResolvedWidgetNote(
    val title: String,
    val content: String,
    val color: NoteColor,
    val isMarkdown: Boolean,
    val isWritable: Boolean,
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

class ChecklistWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChecklistWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetPrefs.deleteConfig(context, it) }
    }
}

class FullNoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val config = WidgetPrefs.loadConfig(context, appWidgetId, WidgetDisplayStyle.TRANSLUCENT_PAPER)
        val resolved = resolveWidgetNote(context, config, preferChecklistFallback = false)
        provideContent {
            SingleNoteFullWidgetContent(
                appWidgetId = appWidgetId,
                resolved = resolved,
                config = config,
                preferChecklist = false
            )
        }
    }
}

class StickyNoteWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val loaded = WidgetPrefs.loadConfig(context, appWidgetId, WidgetDisplayStyle.FULL_COLOR)
        val config = loaded.copy(colorOverride = loaded.colorOverride ?: NoteColor.TERRACOTTA)
        val resolved = resolveWidgetNote(context, config, preferChecklistFallback = false)
        provideContent {
            SingleNoteFullWidgetContent(
                appWidgetId = appWidgetId,
                resolved = resolved,
                config = config,
                preferChecklist = false
            )
        }
    }
}

class ChecklistWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val config = WidgetPrefs.loadConfig(context, appWidgetId, WidgetDisplayStyle.TRANSLUCENT_PAPER)
        val resolved = resolveWidgetNote(context, config, preferChecklistFallback = true)
        provideContent {
            SingleNoteFullWidgetContent(
                appWidgetId = appWidgetId,
                resolved = resolved,
                config = config,
                preferChecklist = true
            )
        }
    }
}

class ToggleChecklistItemCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val lineIndex = parameters[PlumeWidgetKeys.EXTRA_LINE_INDEX] ?: return
        val noteId = parameters[PlumeWidgetKeys.EXTRA_NOTE_ID]
        val externalUri = parameters[PlumeWidgetKeys.EXTRA_EXTERNAL_URI]
        val app = context.applicationContext as? PlumeApplication ?: return

        var readOnlyNotice = false
        withContext(Dispatchers.IO) {
            if (!noteId.isNullOrBlank()) {
                val note = app.notesRepository.getNoteById(noteId)
                if (note != null && !note.isDeleted && !note.isVaulted) {
                    if (note.isReadOnly) {
                        readOnlyNotice = true
                    } else {
                        val updated = ChecklistHelper.toggleItemAtLine(note.content, lineIndex)
                        if (updated != note.content) {
                            val existingDoc = com.example.ui.components.BlockDocumentCodec.decodeOrFromMarkdown(
                                note.documentJson,
                                note.content
                            )
                            val nextDoc = com.example.ui.components.BlockDocumentCodec.fromMarkdown(
                                updated,
                                existingDoc = existingDoc
                            )
                            app.notesRepository.saveNote(
                                note.copy(
                                    content = updated,
                                    documentJson = com.example.ui.components.BlockDocumentCodec.encode(nextDoc),
                                    schemaVersion = nextDoc.schemaVersion
                                )
                            )
                        }
                    }
                }
            } else if (!externalUri.isNullOrBlank()) {
                val uri = Uri.parse(externalUri)
                val payload = app.backupManager.readExternalTextFile(uri).getOrNull()
                if (payload != null) {
                    if (!payload.isWritable) {
                        readOnlyNotice = true
                    } else {
                        val updated = ChecklistHelper.toggleItemAtLine(payload.content, lineIndex)
                        if (updated != payload.content) {
                            val writeRes = app.backupManager.writeExternalTextFile(uri, updated)
                            if (writeRes.isFailure) {
                                readOnlyNotice = true
                            }
                        }
                    }
                }
            }
        }

        if (readOnlyNotice) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "Note en lecture seule — ouvrez-la dans Plume",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        PlumeWidgetUpdater.refreshAll(context)
    }
}

class ToggleHideCheckedCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val appWidgetId = parameters[PlumeWidgetKeys.EXTRA_WIDGET_ID]
            ?: runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrDefault(-1)
        if (appWidgetId != -1) {
            val existing = WidgetPrefs.loadConfig(
                context = context,
                appWidgetId = appWidgetId,
                defaultStyle = WidgetDisplayStyle.TRANSLUCENT_PAPER
            )
            WidgetPrefs.saveConfig(
                context = context,
                appWidgetId = appWidgetId,
                config = existing.copy(hideCheckedItems = !existing.hideCheckedItems)
            )
        }
        PlumeWidgetUpdater.refreshAll(context)
    }
}

private suspend fun resolveWidgetNote(
    context: Context,
    config: WidgetNoteConfig,
    preferChecklistFallback: Boolean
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
                isMarkdown = payload.noteType == NoteType.MARKDOWN,
                isWritable = payload.isWritable,
                noteId = null,
                externalUri = payload.uriString
            )
        }
    }

    val targetId = config.noteId
    val explicitNote = if (!targetId.isNullOrBlank()) {
        app.notesRepository.getNoteById(targetId)
            ?.takeIf { !it.isVaulted && !it.isDeleted }
    } else {
        null
    }

    val dbNote = explicitNote ?: run {
        if (preferChecklistFallback) {
            val publicNotes = app.notesRepository.observePublicNotes().first()
                .sortedWith(compareByDescending<com.example.data.model.Note> { it.isPinned }.thenByDescending { it.updatedAt })
            publicNotes.firstOrNull { ChecklistHelper.hasChecklistContent(it.content) }
                ?: publicNotes.firstOrNull()
        } else {
            app.notesRepository.getWidgetNotes(limit = 1).firstOrNull()
        }
    }

    dbNote?.let {
        ResolvedWidgetNote(
            title = it.title.ifBlank { "Note sans titre" },
            content = it.content,
            color = config.colorOverride ?: it.color,
            isMarkdown = it.type == NoteType.MARKDOWN,
            isWritable = !it.isReadOnly,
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

private data class WidgetPalette(
    val bg: ColorProvider,
    val title: ColorProvider,
    val body: ColorProvider,
    val mutedBody: ColorProvider,
    val accent: ColorProvider,
    val pillBg: ColorProvider,
    val pillText: ColorProvider
)

@Composable
private fun SingleNoteFullWidgetContent(
    appWidgetId: Int,
    resolved: ResolvedWidgetNote?,
    config: WidgetNoteConfig,
    preferChecklist: Boolean
) {
    val activeColor = config.colorOverride ?: resolved?.color ?: NoteColor.PAPER
    val isSticky = config.style == WidgetDisplayStyle.FULL_COLOR

    val palette = if (isSticky) {
        val (vibrantBg, onVibrant) = stickyVibrantColor(activeColor)
        val isLightVibrant = activeColor == NoteColor.PAPER
        WidgetPalette(
            bg = dayNightColor(day = vibrantBg, night = vibrantBg),
            title = dayNightColor(day = onVibrant, night = onVibrant),
            body = dayNightColor(day = onVibrant.copy(alpha = 0.94f), night = onVibrant.copy(alpha = 0.94f)),
            mutedBody = dayNightColor(day = onVibrant.copy(alpha = 0.56f), night = onVibrant.copy(alpha = 0.56f)),
            accent = dayNightColor(
                day = if (isLightVibrant) Color(0xFFC14E22) else Color(0xFFFFFFFF),
                night = if (isLightVibrant) Color(0xFFC14E22) else Color(0xFFFFFFFF)
            ),
            pillBg = dayNightColor(
                day = if (isLightVibrant) Color(0x181E1D1B) else Color(0x2EFFFFFF),
                night = if (isLightVibrant) Color(0x181E1D1B) else Color(0x2EFFFFFF)
            ),
            pillText = dayNightColor(day = onVibrant, night = onVibrant)
        )
    } else {
        WidgetPalette(
            bg = dayNightColor(day = Color(0xE8FAF7F2), night = Color(0xE821201E)),
            title = dayNightColor(day = Color(0xFF1E1D1B), night = Color(0xFFECE7DF)),
            body = dayNightColor(day = Color(0xFF33302B), night = Color(0xFFDAD2C5)),
            mutedBody = dayNightColor(day = Color(0xFF8A8377), night = Color(0xFF8E877D)),
            accent = dayNightColor(day = Color(0xFFC14E22), night = Color(0xFFFFB599)),
            pillBg = dayNightColor(day = Color(0xFFFCE4D8), night = Color(0xFF472112)),
            pillText = dayNightColor(day = Color(0xFFC14E22), night = Color(0xFFFFB599))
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

    val quickCreateAction = actionStartActivity<MainActivity>(
        parameters = actionParametersOf(
            PlumeWidgetKeys.EXTRA_ACTION to if (preferChecklist) {
                PlumeWidgetKeys.ACTION_NEW_CHECKLIST
            } else {
                PlumeWidgetKeys.ACTION_NEW_SIMPLE
            }
        )
    )

    val parsed = resolved?.let {
        WidgetChecklistParser.parse(
            content = it.content,
            isMarkdown = it.isMarkdown,
            hideCheckedItems = config.hideCheckedItems
        )
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.bg)
            .cornerRadius(22.dp)
            .padding(14.dp)
    ) {
        if (resolved == null || parsed == null) {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(quickCreateAction),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (preferChecklist) "Plume • Checklist" else "Plume",
                    style = TextStyle(
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Text(
                    text = if (preferChecklist) "+ Créer une checklist" else "+ Créer une note",
                    style = TextStyle(
                        color = palette.pillText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .background(palette.pillBg)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else {
            // Header row: Title + Progress Pill + Hide-Checked Toggle + Quick New Note (+)
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = resolved.title,
                    style = TextStyle(
                        color = palette.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(openAction)
                )

                if (parsed.totalCount > 0 && config.showProgress) {
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = "${parsed.checkedCount}/${parsed.totalCount}",
                        style = TextStyle(
                            color = palette.pillText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = GlanceModifier
                            .background(palette.pillBg)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .clickable(openAction)
                    )
                }

                if (parsed.totalCount > 0 && appWidgetId != -1) {
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = GlanceModifier
                            .size(30.dp)
                            .cornerRadius(10.dp)
                            .clickable(
                                actionRunCallback<ToggleHideCheckedCallback>(
                                    actionParametersOf(PlumeWidgetKeys.EXTRA_WIDGET_ID to appWidgetId)
                                )
                            )
                    ) {
                        Image(
                            provider = ImageProvider(
                                if (config.hideCheckedItems) {
                                    R.drawable.ic_widget_visibility_off
                                } else {
                                    R.drawable.ic_widget_visibility
                                }
                            ),
                            contentDescription = if (config.hideCheckedItems) {
                                "Afficher les éléments cochés"
                            } else {
                                "Masquer les éléments cochés"
                            },
                            colorFilter = ColorFilter.tint(palette.title),
                            modifier = GlanceModifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.width(4.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = GlanceModifier
                        .size(30.dp)
                        .background(palette.pillBg)
                        .cornerRadius(10.dp)
                        .clickable(quickCreateAction)
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_add),
                        contentDescription = "Nouvelle note rapide",
                        colorFilter = ColorFilter.tint(palette.pillText),
                        modifier = GlanceModifier.size(18.dp)
                    )
                }
            }

            if (!resolved.isWritable && parsed.totalCount > 0) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "Lecture seule — toucher pour ouvrir",
                    style = TextStyle(color = palette.mutedBody, fontSize = 11.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.clickable(openAction)
                )
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            if (parsed.totalCount > 0 && parsed.rows.isEmpty()) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openAction),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Tout est terminé ✓",
                        style = TextStyle(
                            color = palette.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    if (appWidgetId != -1) {
                        Text(
                            text = "Afficher les cochés (${parsed.totalCount})",
                            style = TextStyle(
                                color = palette.pillText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = GlanceModifier
                                .background(palette.pillBg)
                                .cornerRadius(10.dp)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .clickable(
                                    actionRunCallback<ToggleHideCheckedCallback>(
                                        actionParametersOf(PlumeWidgetKeys.EXTRA_WIDGET_ID to appWidgetId)
                                    )
                                )
                        )
                    }
                }
            } else if (parsed.rows.isEmpty()) {
                Text(
                    text = "Note vide…",
                    style = TextStyle(color = palette.mutedBody, fontSize = 13.sp),
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(openAction)
                )
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(parsed.rows, itemId = { it.lineIndex.toLong() }) { row ->
                        when (row) {
                            is WidgetDisplayLine.Checklist -> {
                                val toggleParams = when {
                                    resolved.noteId != null -> actionParametersOf(
                                        PlumeWidgetKeys.EXTRA_NOTE_ID to resolved.noteId,
                                        PlumeWidgetKeys.EXTRA_LINE_INDEX to row.lineIndex
                                    )
                                    resolved.externalUri != null -> actionParametersOf(
                                        PlumeWidgetKeys.EXTRA_EXTERNAL_URI to resolved.externalUri,
                                        PlumeWidgetKeys.EXTRA_LINE_INDEX to row.lineIndex
                                    )
                                    else -> actionParametersOf(
                                        PlumeWidgetKeys.EXTRA_LINE_INDEX to row.lineIndex
                                    )
                                }
                                val rowClick = if (resolved.isWritable && (resolved.noteId != null || resolved.externalUri != null)) {
                                    actionRunCallback<ToggleChecklistItemCallback>(toggleParams)
                                } else {
                                    openAction
                                }
                                Row(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp, horizontal = 2.dp)
                                        .clickable(rowClick),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        provider = ImageProvider(
                                            if (row.checked) {
                                                R.drawable.ic_widget_checkbox_checked
                                            } else {
                                                R.drawable.ic_widget_checkbox_unchecked
                                            }
                                        ),
                                        contentDescription = if (row.checked) "Coché" else "À faire",
                                        colorFilter = ColorFilter.tint(
                                            if (row.checked) palette.accent else palette.body
                                        ),
                                        modifier = GlanceModifier.size(20.dp)
                                    )
                                    Spacer(modifier = GlanceModifier.width(8.dp))
                                    Text(
                                        text = row.text.ifBlank { "…" },
                                        style = TextStyle(
                                            color = if (row.checked) palette.mutedBody else palette.body,
                                            fontSize = 13.sp,
                                            textDecoration = if (row.checked) {
                                                TextDecoration.LineThrough
                                            } else {
                                                TextDecoration.None
                                            }
                                        ),
                                        modifier = GlanceModifier.defaultWeight()
                                    )
                                }
                            }
                            is WidgetDisplayLine.Plain -> {
                                Row(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp, horizontal = 2.dp)
                                        .clickable(openAction)
                                ) {
                                    Text(
                                        text = row.text,
                                        style = TextStyle(
                                            color = palette.body,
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
    }
}
