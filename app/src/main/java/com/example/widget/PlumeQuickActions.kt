package com.example.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

object PlumeQuickActions {
    private const val SHORTCUT_NEW_NOTE = "plume_new_note"
    private const val SHORTCUT_NEW_CHECKLIST = "plume_new_checklist"
    private const val SHORTCUT_NEW_MARKDOWN = "plume_new_markdown"

    fun buildQuickLaunchIntent(context: Context, widgetAction: String): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(PlumeWidgetKeys.EXTRA_ACTION.name, widgetAction)
        }
    }

    fun installLauncherShortcuts(context: Context) {
        runCatching {
            val newNoteShortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_NEW_NOTE)
                .setShortLabel(context.getString(R.string.shortcut_new_note_short))
                .setLongLabel(context.getString(R.string.shortcut_new_note_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_new_note))
                .setIntent(buildQuickLaunchIntent(context, PlumeWidgetKeys.ACTION_NEW_SIMPLE))
                .setRank(0)
                .build()

            val newChecklistShortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_NEW_CHECKLIST)
                .setShortLabel(context.getString(R.string.shortcut_new_checklist_short))
                .setLongLabel(context.getString(R.string.shortcut_new_checklist_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_new_checklist))
                .setIntent(buildQuickLaunchIntent(context, PlumeWidgetKeys.ACTION_NEW_CHECKLIST))
                .setRank(1)
                .build()

            val newMarkdownShortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_NEW_MARKDOWN)
                .setShortLabel(context.getString(R.string.shortcut_new_markdown_short))
                .setLongLabel(context.getString(R.string.shortcut_new_markdown_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_new_markdown))
                .setIntent(buildQuickLaunchIntent(context, PlumeWidgetKeys.ACTION_NEW_MARKDOWN))
                .setRank(2)
                .build()

            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                listOf(newNoteShortcut, newChecklistShortcut, newMarkdownShortcut)
            )
        }
    }
}

class PlumeQuickNoteTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = getString(R.string.quick_tile_new_note)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(R.string.app_name)
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val launchIntent = PlumeQuickActions.buildQuickLaunchIntent(
            context = this,
            widgetAction = PlumeWidgetKeys.ACTION_NEW_SIMPLE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                1001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }
}
