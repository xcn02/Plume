package com.example.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.PlumeApplication
import com.example.data.local.AppUiPreferences
import com.example.data.model.NoteColor
import com.example.data.model.NoteType
import com.example.ui.components.ChecklistHelper
import com.example.ui.theme.LocalPlumeStrings
import com.example.ui.theme.PlumeTheme
import com.example.ui.theme.ProvidePlumeStrings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private data class WidgetCandidate(
    val targetKey: String,
    val title: String,
    val subtitle: String,
    val noteType: NoteType,
    val defaultColor: NoteColor,
    val isExternal: Boolean,
    val checklistChecked: Int,
    val checklistTotal: Int
)

class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = application as PlumeApplication
        val providerClassName = AppWidgetManager.getInstance(this)
            .getAppWidgetInfo(appWidgetId)
            ?.provider
            ?.className
            .orEmpty()
        val isStickyDefault = providerClassName.contains("StickyNoteWidgetReceiver")
        val isChecklistDefault = providerClassName.contains("ChecklistWidgetReceiver")
        val existingConfig = WidgetPrefs.loadConfig(
            context = this,
            appWidgetId = appWidgetId,
            defaultStyle = if (isStickyDefault) WidgetDisplayStyle.FULL_COLOR else WidgetDisplayStyle.TRANSLUCENT_PAPER
        )

        setContent {
            val uiPrefs by app.preferencesRepository.uiPreferences.collectAsStateWithLifecycle(
                initialValue = AppUiPreferences()
            )
            PlumeTheme(
                themeMode = uiPrefs.themeMode,
                useDynamicColor = uiPrefs.useDynamicColor
            ) {
                ProvidePlumeStrings(language = uiPrefs.language) {
                    WidgetConfigScreen(
                        app = app,
                        initialConfig = existingConfig,
                        isStickyDefault = isStickyDefault,
                        isChecklistDefault = isChecklistDefault,
                        onConfirm = { chosenConfig ->
                            WidgetPrefs.saveConfig(this, appWidgetId, chosenConfig)
                            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            setResult(Activity.RESULT_OK, resultValue)
                            val mgr = GlanceAppWidgetManager(this)
                            val scope = kotlinx.coroutines.MainScope()
                            scope.launch {
                                runCatching {
                                    val glanceId = mgr.getGlanceIdBy(appWidgetId)
                                    when {
                                        isStickyDefault -> StickyNoteWidget().update(this@WidgetConfigActivity, glanceId)
                                        isChecklistDefault -> ChecklistWidget().update(this@WidgetConfigActivity, glanceId)
                                        else -> FullNoteWidget().update(this@WidgetConfigActivity, glanceId)
                                    }
                                }
                                PlumeWidgetUpdater.refreshAll(this@WidgetConfigActivity)
                                finish()
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    app: PlumeApplication,
    initialConfig: WidgetNoteConfig,
    isStickyDefault: Boolean,
    isChecklistDefault: Boolean,
    onConfirm: (WidgetNoteConfig) -> Unit
) {
    val strings = LocalPlumeStrings.current
    val scope = rememberCoroutineScope()
    var candidates by remember { mutableStateOf<List<WidgetCandidate>>(emptyList()) }
    var selectedKey by remember { mutableStateOf(initialConfig.targetKey) }
    var selectedStyle by remember { mutableStateOf(initialConfig.style) }
    var selectedColor by remember {
        mutableStateOf(
            initialConfig.colorOverride ?: if (isStickyDefault) NoteColor.TERRACOTTA else null
        )
    }
    var hideCheckedItems by remember { mutableStateOf(initialConfig.hideCheckedItems) }
    var showProgress by remember { mutableStateOf(initialConfig.showProgress) }
    var onlyChecklistsFilter by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val dbNotes = app.notesRepository.observePublicNotes().first()
            .sortedWith(compareByDescending<com.example.data.model.Note> { it.isPinned }.thenByDescending { it.updatedAt })
        val prefs = app.preferencesRepository.uiPreferences.first()
        val pinnedExt = app.backupManager.loadPinnedExternalFiles(prefs.pinnedExternalFiles)

        val rawList = dbNotes.map { note ->
            val stats = ChecklistHelper.countChecklistStats(note.content)
            WidgetCandidate(
                targetKey = WidgetNoteConfig.forDbNote(note.id),
                title = note.title.ifBlank { strings.untitledNote },
                subtitle = note.content.replace("\n", " ").take(80),
                noteType = note.type,
                defaultColor = note.color,
                isExternal = false,
                checklistChecked = stats.checked,
                checklistTotal = stats.total
            )
        } + pinnedExt.map { ext ->
            val stats = ChecklistHelper.countChecklistStats(ext.content)
            WidgetCandidate(
                targetKey = WidgetNoteConfig.forExternalUri(ext.uriString),
                title = ext.displayName,
                subtitle = ext.content.replace("\n", " ").take(80),
                noteType = ext.noteType,
                defaultColor = NoteColor.MIST_BLUE,
                isExternal = true,
                checklistChecked = stats.checked,
                checklistTotal = stats.total
            )
        }
        val list = if (isChecklistDefault) {
            rawList.sortedByDescending { it.checklistTotal > 0 }
        } else {
            rawList
        }
        candidates = list
        if (isChecklistDefault && list.any { it.checklistTotal > 0 }) {
            onlyChecklistsFilter = true
        }
        if (selectedKey.isBlank() || list.none { it.targetKey == selectedKey }) {
            selectedKey = list.firstOrNull()?.targetKey.orEmpty()
        }
    }

    val visibleCandidates = remember(candidates, onlyChecklistsFilter) {
        if (onlyChecklistsFilter) candidates.filter { it.checklistTotal > 0 } else candidates
    }
    val hasAnyChecklist = remember(candidates) { candidates.any { it.checklistTotal > 0 } }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(strings.widgetConfigTitle) })
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        enabled = !saving && selectedKey.isNotBlank(),
                        modifier = Modifier.testTag("widget_config_confirm_button"),
                        onClick = {
                            saving = true
                            scope.launch {
                                onConfirm(
                                    WidgetNoteConfig(
                                        targetKey = selectedKey,
                                        style = selectedStyle,
                                        colorOverride = selectedColor,
                                        hideCheckedItems = hideCheckedItems,
                                        showProgress = showProgress
                                    )
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.confirm)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = strings.widgetConfigStyle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = selectedStyle == WidgetDisplayStyle.TRANSLUCENT_PAPER,
                    onClick = { selectedStyle = WidgetDisplayStyle.TRANSLUCENT_PAPER },
                    label = { Text(strings.widgetStylePaper) },
                    modifier = Modifier.testTag("widget_style_paper_chip")
                )
                FilterChip(
                    selected = selectedStyle == WidgetDisplayStyle.FULL_COLOR,
                    onClick = { selectedStyle = WidgetDisplayStyle.FULL_COLOR },
                    label = { Text(strings.widgetStyleColor) },
                    modifier = Modifier.testTag("widget_style_color_chip")
                )
            }

            if (selectedStyle == WidgetDisplayStyle.FULL_COLOR) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NoteColor.entries.filter { it != NoteColor.PAPER }.forEach { color ->
                        val chosen = selectedColor == color
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color.accent)
                                .border(
                                    width = if (chosen) 3.dp else 1.dp,
                                    color = if (chosen) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = color }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = showProgress,
                    onClick = { showProgress = !showProgress },
                    label = { Text(strings.widgetShowProgressLabel) },
                    modifier = Modifier.testTag("widget_show_progress_chip")
                )
                FilterChip(
                    selected = hideCheckedItems,
                    onClick = { hideCheckedItems = !hideCheckedItems },
                    label = { Text(strings.widgetHideCheckedLabel) },
                    modifier = Modifier.testTag("widget_hide_checked_chip")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.widgetConfigPickNote,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (hasAnyChecklist) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !onlyChecklistsFilter,
                            onClick = { onlyChecklistsFilter = false },
                            label = { Text(strings.widgetConfigFilterAll) },
                            modifier = Modifier.testTag("widget_filter_all_chip")
                        )
                        FilterChip(
                            selected = onlyChecklistsFilter,
                            onClick = { onlyChecklistsFilter = true },
                            label = { Text(strings.widgetConfigFilterChecklists) },
                            modifier = Modifier.testTag("widget_filter_checklists_chip")
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (visibleCandidates.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.widgetConfigNoNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleCandidates, key = { it.targetKey }) { item ->
                        val selected = selectedKey == item.targetKey
                        Surface(
                            onClick = { selectedKey = item.targetKey },
                            shape = RoundedCornerShape(14.dp),
                            color = item.defaultColor.containerColor(isDark),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { selectedKey = item.targetKey }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                if (item.isExternal) {
                                    Icon(
                                        Icons.Outlined.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else if (item.checklistTotal > 0) {
                                    Icon(
                                        Icons.Outlined.CheckBox,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (item.checklistTotal > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "${item.checklistChecked}/${item.checklistTotal}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
