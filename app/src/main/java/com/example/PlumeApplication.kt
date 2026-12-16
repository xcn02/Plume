package com.example

import android.app.Application
import com.example.data.local.PlumeDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.NotesRepository
import com.example.data.sync.BackupManager
import com.example.data.sync.SyncOrchestrator
import com.example.widget.PlumeQuickActions

class PlumeApplication : Application() {
    val database: PlumeDatabase by lazy { PlumeDatabase.create(this) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
    val imageAttachmentManager: com.example.data.media.ImageAttachmentManager by lazy {
        com.example.data.media.ImageAttachmentManager(this)
    }
    val notesRepository: NotesRepository by lazy {
        NotesRepository(database.noteDao(), preferencesRepository, imageAttachmentManager)
    }
    val syncOrchestrator: SyncOrchestrator by lazy {
        SyncOrchestrator(this, database.noteDao(), preferencesRepository, imageAttachmentManager)
    }
    val backupManager: BackupManager by lazy {
        BackupManager(this, database.noteDao(), imageAttachmentManager)
    }

    override fun onCreate() {
        super.onCreate()
        PlumeQuickActions.installLauncherShortcuts(this)
    }
}
