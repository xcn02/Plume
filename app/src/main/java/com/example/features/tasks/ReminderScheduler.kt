package com.example.features.tasks

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.widget.PlumeWidgetKeys

object ReminderScheduler {
    const val CHANNEL_ID = "plume_reminders"
    const val EXTRA_REMINDER_TITLE = "plume_reminder_title"
    const val EXTRA_REMINDER_BODY = "plume_reminder_body"
    const val EXTRA_REMINDER_KEY = "plume_reminder_key"
    const val EXTRA_NOTE_ID = "plume_reminder_note_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rappels Plume",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Rappels de notes et de tâches planifiés dans Plume"
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun scheduleNoteReminder(
        context: Context,
        noteId: String,
        title: String,
        triggerAtMillis: Long
    ) {
        val key = "note:$noteId"
        if (triggerAtMillis <= System.currentTimeMillis() - 60_000L) {
            cancelReminder(context, key)
            return
        }
        schedule(
            context = context,
            key = key,
            noteId = noteId,
            title = title.ifBlank { "Note sans titre" },
            body = "Rappel de note",
            triggerAtMillis = triggerAtMillis
        )
    }

    fun cancelNoteReminder(context: Context, noteId: String) {
        cancelReminder(context, "note:$noteId")
    }

    fun scheduleTaskReminder(
        context: Context,
        noteId: String,
        itemId: String,
        taskText: String,
        noteTitle: String,
        triggerAtMillis: Long
    ) {
        val key = "task:$noteId:$itemId"
        if (triggerAtMillis <= System.currentTimeMillis() - 60_000L) {
            cancelReminder(context, key)
            return
        }
        val body = if (noteTitle.isNotBlank()) "Tâche • $noteTitle" else "Rappel de tâche"
        schedule(
            context = context,
            key = key,
            noteId = noteId,
            title = taskText.ifBlank { "Tâche" },
            body = body,
            triggerAtMillis = triggerAtMillis
        )
    }

    fun cancelTaskReminder(context: Context, noteId: String, itemId: String) {
        cancelReminder(context, "task:$noteId:$itemId")
    }

    private fun schedule(
        context: Context,
        key: String,
        noteId: String,
        title: String,
        body: String,
        triggerAtMillis: Long
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_KEY, key)
            putExtra(EXTRA_NOTE_ID, noteId)
            putExtra(EXTRA_REMINDER_TITLE, title)
            putExtra(EXTRA_REMINDER_BODY, body)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L),
                pending
            )
        }
    }

    fun cancelReminder(context: Context, key: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pending)
        pending.cancel()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getStringExtra(ReminderScheduler.EXTRA_NOTE_ID) ?: return
        val key = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_KEY) ?: "note:$noteId"
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_TITLE) ?: "Plume"
        val body = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_BODY) ?: "Rappel"

        ReminderScheduler.ensureChannel(context)
        if (!ReminderScheduler.hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PlumeWidgetKeys.EXTRA_ACTION.name, PlumeWidgetKeys.ACTION_OPEN_NOTE)
            putExtra(PlumeWidgetKeys.EXTRA_NOTE_ID.name, noteId)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            key.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quick_new_note)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(key.hashCode(), notification)
        }
    }
}
