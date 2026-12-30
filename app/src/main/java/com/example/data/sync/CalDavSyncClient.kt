package com.example.data.sync

import com.example.data.model.CalDavConfig
import com.example.data.model.NoteColor
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class CalDavJournalItem(
    val uid: String,
    val summary: String,
    val description: String,
    val categories: String,
    val color: NoteColor,
    val type: NoteType,
    val isPinned: Boolean,
    val lastModified: Long,
    val filename: String
)

class CalDavSyncClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val icsMediaType = "text/calendar; charset=utf-8".toMediaType()
    private val webDavHelper = WebDavSyncClient(client)

    private val reportBody = """
        <?xml version="1.0" encoding="utf-8" ?>
        <C:calendar-query xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
            <D:prop>
                <D:getetag/>
                <D:getlastmodified/>
            </D:prop>
            <C:filter>
                <C:comp-filter name="VCALENDAR">
                    <C:comp-filter name="VJOURNAL"/>
                </C:comp-filter>
            </C:filter>
        </C:calendar-query>
    """.trimIndent()

    suspend fun testConnection(config: CalDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = config.collectionUrl.trim().trimEnd('/') + "/"
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .method("PROPFIND", "<D:propfind xmlns:D='DAV:'><D:prop><D:displayname/></D:prop></D:propfind>".toRequestBody(xmlMediaType))
                .header("Authorization", auth)
                .header("Depth", "0")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 207) {
                    "CalDAV HTTP ${response.code} OK"
                } else {
                    throw IllegalStateException("CalDAV HTTP ${response.code}")
                }
            }
        }
    }

    suspend fun listJournals(config: CalDavConfig): Result<List<RemoteDavItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = config.collectionUrl.trim().trimEnd('/') + "/"
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .method("REPORT", reportBody.toRequestBody(xmlMediaType))
                .header("Authorization", auth)
                .header("Depth", "1")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 207) {
                    throw IllegalStateException("CalDAV REPORT HTTP ${response.code}")
                }
                val xml = response.body?.string().orEmpty()
                webDavHelper.parseMultiStatusXml(xml, url)
                    .filter { !it.isCollection && it.filename.endsWith(".ics", ignoreCase = true) }
            }
        }
    }

    suspend fun downloadJournal(config: CalDavConfig, filename: String): Result<CalDavJournalItem?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = config.collectionUrl.trim().trimEnd('/') + "/$filename"
                val auth = Credentials.basic(config.username, config.password)
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("Authorization", auth)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IllegalStateException("GET $filename HTTP ${response.code}")
                    val raw = response.body?.string().orEmpty()
                    parseVJournal(raw, filename)
                }
            }
        }

    suspend fun uploadNoteAsVJournal(config: CalDavConfig, note: NoteEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val filename = "${note.id}.ics"
                val url = config.collectionUrl.trim().trimEnd('/') + "/$filename"
                val auth = Credentials.basic(config.username, config.password)
                val icsBody = serializeNoteToVJournal(note)
                val request = Request.Builder()
                    .url(url)
                    .put(icsBody.toRequestBody(icsMediaType))
                    .header("Authorization", auth)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != 201 && response.code != 204) {
                        throw IllegalStateException("CalDAV PUT HTTP ${response.code}")
                    }
                }
            }
        }

    suspend fun deleteJournal(config: CalDavConfig, noteId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = config.collectionUrl.trim().trimEnd('/') + "/$noteId.ics"
                val auth = Credentials.basic(config.username, config.password)
                val request = Request.Builder()
                    .url(url)
                    .delete()
                    .header("Authorization", auth)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != 404) {
                        throw IllegalStateException("CalDAV DELETE HTTP ${response.code}")
                    }
                }
            }
        }

    fun serializeNoteToVJournal(note: NoteEntity): String {
        val stamp = formatIcsDate(note.updatedAt)
        val escapedSummary = escapeIcs(note.title.ifBlank { "Note" })
        val escapedDesc = escapeIcs(note.content)
        return buildString {
            appendLine("BEGIN:VCALENDAR")
            appendLine("VERSION:2.0")
            appendLine("PRODID:-//Plume Notes//FR")
            appendLine("BEGIN:VJOURNAL")
            appendLine("UID:${note.id}")
            appendLine("DTSTAMP:$stamp")
            appendLine("LAST-MODIFIED:$stamp")
            appendLine("SUMMARY:$escapedSummary")
            appendLine("DESCRIPTION:$escapedDesc")
            if (note.tagsCsv.isNotBlank()) {
                appendLine("CATEGORIES:${escapeIcs(note.tagsCsv)}")
            }
            appendLine("X-PLUME-COLOR:${note.color.name}")
            appendLine("X-PLUME-TYPE:${note.type.name}")
            appendLine("X-PLUME-PINNED:${note.isPinned}")
            appendLine("END:VJOURNAL")
            appendLine("END:VCALENDAR")
        }
    }

    fun parseVJournal(rawIcs: String, filename: String): CalDavJournalItem? {
        val unfolded = rawIcs.replace("\r\n ", "").replace("\r\n\t", "").replace("\n ", "")
        val lines = unfolded.lines()
        if (!lines.any { it.trim().equals("BEGIN:VJOURNAL", ignoreCase = true) }) return null

        var uid = filename.removeSuffix(".ics")
        var summary = ""
        var description = ""
        var categories = ""
        var color = NoteColor.PAPER
        var type = NoteType.SIMPLE
        var pinned = false
        var modified = System.currentTimeMillis()

        for (line in lines) {
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val key = line.substring(0, idx).substringBefore(';').uppercase(Locale.ROOT)
            val value = line.substring(idx + 1)
            when (key) {
                "UID" -> uid = value.trim()
                "SUMMARY" -> summary = unescapeIcs(value)
                "DESCRIPTION" -> description = unescapeIcs(value)
                "CATEGORIES" -> categories = unescapeIcs(value)
                "X-PLUME-COLOR" -> color = runCatching { NoteColor.valueOf(value.trim()) }.getOrDefault(NoteColor.PAPER)
                "X-PLUME-TYPE" -> type = runCatching { NoteType.valueOf(value.trim()) }.getOrDefault(NoteType.SIMPLE)
                "X-PLUME-PINNED" -> pinned = value.trim().equals("true", ignoreCase = true)
                "LAST-MODIFIED" -> modified = parseIcsDate(value.trim()) ?: modified
            }
        }

        return CalDavJournalItem(
            uid = uid,
            summary = summary,
            description = description,
            categories = categories,
            color = color,
            type = type,
            isPinned = pinned,
            lastModified = modified,
            filename = filename
        )
    }

    private fun escapeIcs(text: String): String = text
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")

    private fun unescapeIcs(text: String): String = text
        .replace("\\n", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")

    private fun formatIcsDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private fun parseIcsDate(raw: String): Long? {
        return runCatching {
            val sdf = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(raw)?.time
        }.getOrNull()
    }
}

fun CalDavJournalItem.toNoteEntity(): NoteEntity {
    val doc = com.example.ui.components.BlockDocumentCodec.fromMarkdown(description)
    return NoteEntity(
        id = uid,
        title = summary,
        content = com.example.ui.components.BlockDocumentCodec.toPlainText(doc),
        type = type,
        color = color,
        tagsCsv = categories,
        isPinned = isPinned,
        isVaulted = false,
        isDeleted = false,
        createdAt = lastModified,
        updatedAt = lastModified,
        remoteFilename = filename,
        syncStatus = SyncStatus.SYNCED,
        documentJson = com.example.ui.components.BlockDocumentCodec.encode(doc)
    )
}
