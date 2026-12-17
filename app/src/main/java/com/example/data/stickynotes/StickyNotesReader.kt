package com.example.data.stickynotes

import android.content.ContentResolver
import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileDescriptor
import java.io.IOException

internal data class StickyNote(
    val id: Long,
    val title: String,
    val text: String,
    val images: List<ByteArray>,
    val formattedText: List<StickyTextRun> = emptyList()
)

internal class DirectStickyNotesAccessUnavailable(cause: Throwable) : IOException(cause)

internal class StickyNotesWalMode : IOException()

internal object StickyNotesReader {
    private const val MAX_RTF_BYTES = 16L * 1024 * 1024
    private const val MAX_IMAGE_BYTES_PER_OPEN = 32 * 1024 * 1024
    private const val MAX_CACHE_BYTES = 64L * 1024 * 1024

    fun readDirect(
        resolver: ContentResolver,
        uri: Uri,
        cancellation: CancellationSignal
    ): List<StickyNote> {
        val descriptor = resolver.openFileDescriptor(uri, "r", cancellation)
            ?: throw IOException("Provider returned no file descriptor")
        return descriptor.use {
            try {
                Os.lseek(it.fileDescriptor, 0, OsConstants.SEEK_CUR)
                requireStandaloneDatabase(it.fileDescriptor)
                readDatabase("/proc/self/fd/${it.fd}", cancellation)
            } catch (error: ErrnoException) {
                throw DirectStickyNotesAccessUnavailable(error)
            } catch (error: SQLiteCantOpenDatabaseException) {
                throw DirectStickyNotesAccessUnavailable(error)
            }
        }
    }

    fun readTemporary(
        resolver: ContentResolver,
        uri: Uri,
        cacheDir: File,
        cancellation: CancellationSignal
    ): List<StickyNote> {
        val temporary = File.createTempFile("sticky-notes-", ".db", cacheDir)
        try {
            val descriptor = resolver.openFileDescriptor(uri, "r", cancellation)
                ?: throw IOException("Provider returned no file descriptor")
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        cancellation.throwIfCanceled()
                        val size = input.read(buffer)
                        if (size == -1) break
                        total += size
                        if (total > MAX_CACHE_BYTES) throw IOException("Database exceeds cache limit")
                        output.write(buffer, 0, size)
                    }
                }
            }
            temporary.inputStream().use { requireStandaloneDatabase(it.fd) }
            return readDatabase(temporary.path, cancellation)
        } finally {
            SQLiteDatabase.deleteDatabase(temporary)
        }
    }

    private fun requireStandaloneDatabase(descriptor: FileDescriptor) {
        val header = ByteArray(20)
        var offset = 0
        while (offset < header.size) {
            val count = Os.pread(descriptor, header, offset, header.size - offset, offset.toLong())
            if (count == 0) throw IOException("Incomplete SQLite header")
            offset += count
        }
        if (!header.copyOfRange(0, 16).contentEquals("SQLite format 3\u0000".toByteArray())) {
            throw IOException("Invalid SQLite header")
        }
        // WAL databases may need a separate -wal file for committed changes.
        if (header[18] == 2.toByte() || header[19] == 2.toByte()) {
            throw StickyNotesWalMode()
        }
    }

    private fun readDatabase(path: String, cancellation: CancellationSignal): List<StickyNote> {
        cancellation.throwIfCanceled()
        // The default corruption handler may delete the source database.
        val flags = SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        return SQLiteDatabase.openDatabase(path, null, flags) {}.use { database ->
            val hasRichText = database.rawQuery("PRAGMA table_info(NOTES)", null, cancellation).use { columns ->
                val name = columns.getColumnIndexOrThrow("name")
                generateSequence { if (columns.moveToNext()) columns.getString(name) else null }
                    .any { it.equals("DATA", ignoreCase = true) }
            }
            val richTextSize = if (hasRichText) "length(DATA)" else "0"
            var remainingImageBytes = MAX_IMAGE_BYTES_PER_OPEN
            database.rawQuery(
                """
                SELECT TITLE, TEXT, rowid, $richTextSize
                FROM NOTES
                WHERE COALESCE(DELETED, 0) = 0
                ORDER BY UPDATED DESC, ID DESC
                """.trimIndent(),
                null,
                cancellation
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        cancellation.throwIfCanceled()
                        val size = cursor.getLong(3)
                        val id = cursor.getLong(2)
                        val richText = if (size in 1..MAX_RTF_BYTES) readRtf(database, id, cancellation) else null
                        val images = if (richText != null && remainingImageBytes > 0) {
                            readStickyNotesRtfImages(richText)
                                .takeWhile { image ->
                                    remainingImageBytes -= image.size
                                    remainingImageBytes >= 0
                                }
                                .toList()
                        } else {
                            emptyList()
                        }
                        add(StickyNote(
                            id, cursor.getString(0).orEmpty(), cursor.getString(1).orEmpty(), images,
                            richText?.let(::readStickyFormatting).orEmpty()
                        ))
                    }
                }
            }
        }
    }

    private fun readRtf(
        database: SQLiteDatabase,
        rowId: Long,
        cancellation: CancellationSignal
    ): String? {
        val richText = try {
            // A large RTF blob can exceed the capacity of an Android CursorWindow.
            database.compileStatement(
                "SELECT DATA FROM NOTES WHERE rowid = ? AND length(DATA) <= ?"
            ).use { statement ->
                statement.bindLong(1, rowId)
                statement.bindLong(2, MAX_RTF_BYTES)
                statement.simpleQueryForBlobFileDescriptor()?.let { descriptor ->
                    ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                }
            }
        } catch (_: SQLiteException) {
            null
        } catch (_: IOException) {
            null
        }
        cancellation.throwIfCanceled()
        return richText?.toString(Charsets.ISO_8859_1)
    }

}
