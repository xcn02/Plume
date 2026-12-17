package com.example.data.stickynotes

import android.content.ContentResolver
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.io.OutputStream

internal class StickyNoteConflict : IOException()
internal class StickyNoteUnsupportedFormatting : IOException()

internal object StickyNotesWriter {
    private const val MAX_BYTES = 64L * 1024 * 1024

    fun prepareCopy(
        resolver: ContentResolver,
        source: Uri,
        cacheDir: File,
        note: StickyNote,
        title: String,
        text: String
    ): File {
        val copy = File.createTempFile("sticky-edit-", ".db", cacheDir)
        try {
            val stream = resolver.openInputStream(source) ?: throw IOException("Missing source")
            stream.use { input -> copy.outputStream().use { output -> copyBounded(input, output) } }
            copy.inputStream().use {
                val header = ByteArray(20)
                java.io.DataInputStream(it).readFully(header)
                if (!header.copyOfRange(0, 16).contentEquals("SQLite format 3\u0000".toByteArray())) {
                    throw IOException("Invalid SQLite file")
                }
                if (header[18] != 1.toByte() || header[19] != 1.toByte()) throw StickyNotesWalMode()
            }
            val flags = SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            SQLiteDatabase.openDatabase(copy.path, null, flags) {}.use { db ->
                db.beginTransaction()
                try {
                    db.rawQuery(
                        "SELECT TITLE, TEXT, length(DATA) FROM NOTES WHERE rowid = ? AND COALESCE(DELETED, 0) = 0",
                        arrayOf(note.id.toString())
                    ).use { cursor ->
                        if (!cursor.moveToFirst() || cursor.getString(0).orEmpty() != note.title ||
                            cursor.getString(1).orEmpty() != note.text
                        ) throw StickyNoteConflict()
                        val updated = System.currentTimeMillis() / 86_400_000.0 + 25_569.0
                        if (text == note.text) {
                            db.execSQL("UPDATE NOTES SET TITLE = ?, UPDATED = ? WHERE rowid = ?",
                                arrayOf<Any>(title, updated, note.id))
                        } else {
                            val length = cursor.getLong(2)
                            if (length > 16L * 1024 * 1024) throw StickyNoteUnsupportedFormatting()
                            val data = if (length == 0L) null else db.compileStatement(
                                "SELECT DATA FROM NOTES WHERE rowid = ?"
                            ).use { statement ->
                                statement.bindLong(1, note.id)
                                val descriptor = statement.simpleQueryForBlobFileDescriptor()
                                    ?: throw StickyNoteUnsupportedFormatting()
                                ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                            }
                            val patched = patchStickyBody(data?.toString(Charsets.ISO_8859_1), note.text, text)
                            db.execSQL("UPDATE NOTES SET TITLE = ?, TEXT = ?, DATA = ?, UPDATED = ? WHERE rowid = ?",
                                arrayOf<Any>(title, text, patched.toByteArray(Charsets.ISO_8859_1), updated, note.id))
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                db.rawQuery("PRAGMA quick_check", null).use {
                    if (!it.moveToFirst() || it.getString(0) != "ok") throw IOException("SQLite integrity check failed")
                }
            }
            return copy
        } catch (error: Exception) {
            SQLiteDatabase.deleteDatabase(copy)
            throw error
        }
    }

    private fun copyBounded(input: java.io.InputStream, output: OutputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var size = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            size += count
            if (size > MAX_BYTES) throw IOException("Database too large")
            output.write(buffer, 0, count)
        }
    }
}

private val rtfToken = Regex("""\\u(-?\d+) ?\?|\\'([\da-fA-F]{2})|\\([\\{}])|\\[a-z]+-?\d* ?|\\[^a-z]|[{}]|[^\\{}]+""")
private val hiddenGroup = Regex("""\{\\(?:\*|pict\b|object\b|fonttbl\b|colortbl\b|stylesheet\b|info\b)""")

internal fun patchStickyBody(rtf: String?, before: String, after: String): String {
    val previous = before.replace("\r\n", "\n")
    val desired = after.replace("\r\n", "\n")
    val lines = previous.split('\n').toMutableList()
    val replacements = desired.split('\n')
    var result = rtf
    if (lines.size == replacements.size && lines.size > 1) {
        for (index in lines.indices) {
            if (lines[index] == replacements[index]) continue
            val oldText = lines.joinToString("\n")
            lines[index] = replacements[index]
            result = patchStickyText(result, oldText, lines.joinToString("\n"))
        }
    } else {
        result = patchStickyText(rtf, previous, desired)
    }
    val updated = result ?: patchStickyText(null, "", desired)
    if (rtf != null && readStickyFormatting(rtf).joinToString("") { it.text }.trimEnd() == previous.trimEnd() &&
        readStickyFormatting(updated).joinToString("") { it.text }.trimEnd() != desired.trimEnd()
    ) throw StickyNoteUnsupportedFormatting()
    return updated
}

internal fun patchStickyText(rtf: String?, before: String, after: String): String {
    if (rtf.isNullOrEmpty()) return "{\\rtf1\\ansi\\uc1 " + encodeStickyText(after) + "}"
    if (!rtf.startsWith("{\\rtf")) throw StickyNoteUnsupportedFormatting()
    val start = before.commonPrefixWith(after).length
    val suffix = before.drop(start).commonSuffixWith(after.drop(start)).length
    val end = before.length - suffix
    val anchorStart = maxOf(before.lastIndexOf('\n', start - 1) + 1, start - 32)
    val nextLine = before.indexOf('\n', end).let { if (it < 0) before.length else it }
    val anchor = before.substring(anchorStart, minOf(nextLine, end + 32))
    val bodyStart = rtf.indexOf("\\pard")
    val ignored = mutableListOf(false)
    val candidates = mutableListOf<Pair<Int, Int>>()
    val run = StringBuilder()
    val offsets = mutableListOf<Int>()
    var runEnd = 0
    fun finishRun() {
        if (anchor.isNotEmpty()) {
            var match = run.indexOf(anchor)
            while (match >= 0) {
                val first = match + start - anchorStart
                val last = first + end - start
                candidates += (offsets.getOrNull(first) ?: runEnd) to (offsets.getOrNull(last) ?: runEnd)
                match = run.indexOf(anchor, match + 1)
            }
        }
        run.clear()
        offsets.clear()
    }
    val charset = charset("windows-1252")
    for (token in rtfToken.findAll(rtf)) {
        val value = token.value
        val offset = token.range.first
        when {
            value == "{" -> {
                finishRun()
                ignored += ignored.last() || hiddenGroup.matchAt(rtf, offset) != null
            }
            value == "}" -> {
                finishRun()
                if (ignored.size <= 1) throw StickyNoteUnsupportedFormatting()
                ignored.removeAt(ignored.lastIndex)
            }
            !ignored.last() && offset > bodyStart -> {
                val (unicode, hex, symbol) = token.destructured
                val escaped = when {
                    unicode.isNotEmpty() -> unicode.toIntOrNull()?.toChar()?.toString()
                    hex.isNotEmpty() -> byteArrayOf(hex.toInt(16).toByte()).toString(charset)
                    symbol.isNotEmpty() -> symbol
                    else -> null
                }
                if (escaped != null) {
                    run.append(escaped)
                    offsets += offset
                    runEnd = offset + value.length
                } else if (value.startsWith('\\')) {
                    finishRun()
                } else {
                    value.forEachIndexed { index, char ->
                        if (char != '\r' && char != '\n') {
                            run.append(char)
                            offsets += offset + index
                        }
                    }
                    runEnd = offset + value.length
                }
            }
        }
    }
    finishRun()
    val cut = candidates.singleOrNull()
    if (cut == null) {
        if (before.isEmpty() && !Regex("""\\(?:pict|object)\b""").containsMatchIn(rtf)) {
            return "{\\rtf1\\ansi\\uc1 " + encodeStickyText(after) + "}"
        }
        throw StickyNoteUnsupportedFormatting()
    }
    return rtf.replaceRange(cut.first, cut.second, encodeStickyText(after.substring(start, after.length - suffix)))
}

private fun encodeStickyText(text: String): String = buildString {
    for (char in text) when (char) {
        '\n' -> append("\\par\n")
        '\r' -> Unit
        '\t' -> append("\\tab ")
        '\\', '{', '}' -> append('\\').append(char)
        else -> if (char.code < 128) append(char) else append("\\u").append(char.code.toShort()).append('?')
    }
}
