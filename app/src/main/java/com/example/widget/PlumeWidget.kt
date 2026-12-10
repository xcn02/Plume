package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.PlumeApplication
import com.example.data.model.Note
import com.example.data.model.NoteType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PlumeWidgetKeys {
    val EXTRA_ACTION = ActionParameters.Key<String>("plume_widget_action")
    val EXTRA_NOTE_ID = ActionParameters.Key<String>("plume_widget_note_id")
    val EXTRA_EXTERNAL_URI = ActionParameters.Key<String>("plume_widget_external_uri")
    val EXTRA_LINE_INDEX = ActionParameters.Key<Int>("plume_widget_line_index")
    val EXTRA_WIDGET_ID = ActionParameters.Key<Int>("plume_widget_id")
    const val ACTION_OPEN_NOTE = "open_note"
    const val ACTION_OPEN_EXTERNAL = "open_external"
    const val ACTION_NEW_SIMPLE = "new_simple"
    const val ACTION_NEW_MARKDOWN = "new_markdown"
    const val ACTION_NEW_CHECKLIST = "new_checklist"
}

object PlumeWidgetUpdater {
    suspend fun refreshAll(context: Context) {
        runCatching { PlumeWidget().updateAll(context) }
        runCatching { FullNoteWidget().updateAll(context) }
        runCatching { StickyNoteWidget().updateAll(context) }
        runCatching { ChecklistWidget().updateAll(context) }
    }
}

class PlumeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlumeWidget()
}

class PlumeWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val notes = withContext(Dispatchers.IO) {
            val app = context.applicationContext as? PlumeApplication
            app?.notesRepository?.getWidgetNotes(limit = 6) ?: emptyList()
        }

        provideContent {
            WidgetContent(notes = notes)
        }
    }

    @Composable
    private fun WidgetContent(notes: List<Note>) {
        val bgProvider = ColorProvider(
            day = Color(0xFFFAF7F2),
            night = Color(0xFF1A1917)
        )
        val headerTextProvider = ColorProvider(
            day = Color(0xFF1E1D1B),
            night = Color(0xFFECE7DF)
        )
        val subTextProvider = ColorProvider(
            day = Color(0xFF5F5A52),
            night = Color(0xFFB5ADA1)
        )
        val terracottaProvider = ColorProvider(
            day = Color(0xFFC14E22),
            night = Color(0xFFFFB599)
        )
        val buttonBgProvider = ColorProvider(
            day = Color(0xFFFCE4D8),
            night = Color(0xFF472112)
        )

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bgProvider)
                .cornerRadius(20.dp)
                .padding(12.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Plume",
                    style = TextStyle(
                        color = headerTextProvider,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity<MainActivity>())
                )
                Text(
                    text = "+ Simple",
                    style = TextStyle(
                        color = terracottaProvider,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .background(buttonBgProvider)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .clickable(
                            actionStartActivity<MainActivity>(
                                parameters = actionParametersOf(
                                    PlumeWidgetKeys.EXTRA_ACTION to PlumeWidgetKeys.ACTION_NEW_SIMPLE
                                )
                            )
                        )
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = "+ Liste",
                    style = TextStyle(
                        color = terracottaProvider,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .background(buttonBgProvider)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .clickable(
                            actionStartActivity<MainActivity>(
                                parameters = actionParametersOf(
                                    PlumeWidgetKeys.EXTRA_ACTION to PlumeWidgetKeys.ACTION_NEW_CHECKLIST
                                )
                            )
                        )
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = "+ .md",
                    style = TextStyle(
                        color = terracottaProvider,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .background(buttonBgProvider)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .clickable(
                            actionStartActivity<MainActivity>(
                                parameters = actionParametersOf(
                                    PlumeWidgetKeys.EXTRA_ACTION to PlumeWidgetKeys.ACTION_NEW_MARKDOWN
                                )
                            )
                        )
                )
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            if (notes.isEmpty()) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Aucune note épinglée ou récente",
                        style = TextStyle(color = subTextProvider, fontSize = 13.sp)
                    )
                }
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(notes, itemId = { it.id.hashCode().toLong() }) { note ->
                        Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
                            val cardColor = ColorProvider(
                                day = note.color.lightBg,
                                night = note.color.darkBg
                            )
                            Column(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .background(cardColor)
                                    .cornerRadius(12.dp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .clickable(
                                        actionStartActivity<MainActivity>(
                                            parameters = actionParametersOf(
                                                PlumeWidgetKeys.EXTRA_ACTION to PlumeWidgetKeys.ACTION_OPEN_NOTE,
                                                PlumeWidgetKeys.EXTRA_NOTE_ID to note.id
                                            )
                                        )
                                    )
                            ) {
                                val badge = if (note.type == NoteType.MARKDOWN) "MD" else "TXT"
                                val pinPrefix = if (note.isPinned) "★ " else ""
                                Text(
                                    text = "$pinPrefix${note.title.ifBlank { "Note sans titre" }}  [$badge]",
                                    style = TextStyle(
                                        color = headerTextProvider,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                                if (note.content.isNotBlank()) {
                                    Text(
                                        text = note.content.replace("\n", " ").take(80),
                                        style = TextStyle(
                                            color = subTextProvider,
                                            fontSize = 12.sp
                                        ),
                                        maxLines = 1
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
