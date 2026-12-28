package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.NoteColor
import com.example.data.model.NoteEntity
import com.example.data.model.NoteRevisionEntity
import com.example.data.model.NoteType
import com.example.data.model.SafSyncRecord
import com.example.data.model.SyncStatus

class PlumeTypeConverters {
    @TypeConverter
    fun fromNoteType(value: NoteType): String = value.name

    @TypeConverter
    fun toNoteType(value: String): NoteType =
        runCatching { NoteType.valueOf(value) }.getOrDefault(NoteType.SIMPLE)

    @TypeConverter
    fun fromNoteColor(value: NoteColor): String = value.name

    @TypeConverter
    fun toNoteColor(value: String): NoteColor =
        runCatching { NoteColor.valueOf(value) }.getOrDefault(NoteColor.PAPER)

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus =
        runCatching { SyncStatus.valueOf(value) }.getOrDefault(SyncStatus.PENDING)

    @TypeConverter
    fun fromFontStyle(value: EditorFontStyle?): String? = value?.name

    @TypeConverter
    fun toFontStyle(value: String?): EditorFontStyle? =
        value?.let { runCatching { EditorFontStyle.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromFontSize(value: EditorFontSize?): String? = value?.name

    @TypeConverter
    fun toFontSize(value: String?): EditorFontSize? =
        value?.let { runCatching { EditorFontSize.valueOf(it) }.getOrNull() }
}

@Database(entities = [NoteEntity::class, NoteRevisionEntity::class, SafSyncRecord::class], version = 7, exportSchema = false)
@TypeConverters(PlumeTypeConverters::class)
abstract class PlumeDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN formattingJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN fontStyleOverride TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN fontSizeOverride TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN isReadOnly INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS note_revisions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        noteId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        formattingJson TEXT NOT NULL DEFAULT '',
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_revisions_noteId_createdAt ON note_revisions(noteId, createdAt)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE saf_sync_records (
                        folderUri TEXT NOT NULL,
                        noteId TEXT NOT NULL,
                        filename TEXT NOT NULL,
                        documentUri TEXT NOT NULL,
                        localHash TEXT NOT NULL,
                        remoteHash TEXT NOT NULL,
                        syncedAt INTEGER NOT NULL,
                        conflict INTEGER NOT NULL,
                        deleted INTEGER NOT NULL,
                        PRIMARY KEY (folderUri, noteId)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saf_sync_records ADD COLUMN deletionStarted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saf_sync_records ADD COLUMN remoteMissing INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saf_sync_records ADD COLUMN migrationHash TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN attachmentsJson TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): PlumeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PlumeDatabase::class.java,
                "plume_notes.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
        }
    }
}
