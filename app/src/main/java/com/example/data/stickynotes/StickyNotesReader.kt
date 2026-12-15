package com.example.data.stickynotes

import android.content.ContentResolver
import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileDescriptor
import java.io.IOException

internal data class StickyNote(val title: String, val text: String)

internal class DirectStickyNotesAccessUnavailable(cause: Throwable) : IOException(cause)

internal class StickyNotesWalMode : IOException()

internal object StickyNotesReader {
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
            database.rawQuery(
                """
                SELECT TITLE, TEXT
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
                        add(StickyNote(cursor.getString(0).orEmpty(), cursor.getString(1).orEmpty()))
                    }
                }
            }
        }
    }
}
