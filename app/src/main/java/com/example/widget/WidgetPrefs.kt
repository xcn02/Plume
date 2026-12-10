package com.example.widget

import android.content.Context
import com.example.data.model.NoteColor

enum class WidgetDisplayStyle {
    TRANSLUCENT_PAPER,
    FULL_COLOR
}

data class WidgetNoteConfig(
    val targetKey: String = "",
    val style: WidgetDisplayStyle = WidgetDisplayStyle.TRANSLUCENT_PAPER,
    val colorOverride: NoteColor? = null,
    val hideCheckedItems: Boolean = false,
    val showProgress: Boolean = true
) {
    val noteId: String?
        get() = if (targetKey.startsWith(PREFIX_NOTE)) targetKey.removePrefix(PREFIX_NOTE) else null

    val externalUri: String?
        get() = if (targetKey.startsWith(PREFIX_EXT)) targetKey.removePrefix(PREFIX_EXT) else null

    companion object {
        const val PREFIX_NOTE = "note::"
        const val PREFIX_EXT = "ext::"

        fun forDbNote(noteId: String): String = "$PREFIX_NOTE$noteId"
        fun forExternalUri(uriString: String): String = "$PREFIX_EXT$uriString"
    }
}

object WidgetPrefs {
    private const val PREFS_NAME = "plume_widget_configs"
    private const val KEY_TARGET = "target_"
    private const val KEY_STYLE = "style_"
    private const val KEY_COLOR = "color_"
    private const val KEY_HIDE_CHECKED = "hide_checked_"
    private const val KEY_SHOW_PROGRESS = "show_progress_"

    fun saveConfig(context: Context, appWidgetId: Int, config: WidgetNoteConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putString("$KEY_TARGET$appWidgetId", config.targetKey)
            putString("$KEY_STYLE$appWidgetId", config.style.name)
            if (config.colorOverride != null) {
                putString("$KEY_COLOR$appWidgetId", config.colorOverride.name)
            } else {
                remove("$KEY_COLOR$appWidgetId")
            }
            putBoolean("$KEY_HIDE_CHECKED$appWidgetId", config.hideCheckedItems)
            putBoolean("$KEY_SHOW_PROGRESS$appWidgetId", config.showProgress)
            apply()
        }
    }

    fun loadConfig(
        context: Context,
        appWidgetId: Int,
        defaultStyle: WidgetDisplayStyle
    ): WidgetNoteConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val target = prefs.getString("$KEY_TARGET$appWidgetId", "") ?: ""
        val style = prefs.getString("$KEY_STYLE$appWidgetId", null)
            ?.let { runCatching { WidgetDisplayStyle.valueOf(it) }.getOrNull() }
            ?: defaultStyle
        val color = prefs.getString("$KEY_COLOR$appWidgetId", null)
            ?.let { runCatching { NoteColor.valueOf(it) }.getOrNull() }
        val hideChecked = prefs.getBoolean("$KEY_HIDE_CHECKED$appWidgetId", false)
        val showProgress = prefs.getBoolean("$KEY_SHOW_PROGRESS$appWidgetId", true)
        return WidgetNoteConfig(
            targetKey = target,
            style = style,
            colorOverride = color,
            hideCheckedItems = hideChecked,
            showProgress = showProgress
        )
    }

    fun deleteConfig(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            remove("$KEY_TARGET$appWidgetId")
            remove("$KEY_STYLE$appWidgetId")
            remove("$KEY_COLOR$appWidgetId")
            remove("$KEY_HIDE_CHECKED$appWidgetId")
            remove("$KEY_SHOW_PROGRESS$appWidgetId")
            apply()
        }
    }
}
