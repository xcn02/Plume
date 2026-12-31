package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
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

@Database(entities = [NoteEntity::class, NoteRevisionEntity::class, SafSyncRecord::class], version = 9, exportSchema = false)
@TypeConverters(PlumeTypeConverters::class)
abstract class PlumeDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    companion object {
        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderAt INTEGER")
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderNotifiedAt INTEGER")
            }
        }

        fun create(context: Context): PlumeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PlumeDatabase::class.java,
                "plume_notes.db"
            )
                .addMigrations(MIGRATION_8_9)
                .build()
        }
    }
}
