package com.example.data.sync

import android.util.Xml
import com.example.data.model.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class RemoteDavItem(
    val href: String,
    val filename: String,
    val etag: String?,
    val lastModified: Long,
    val isCollection: Boolean
)

class WebDavSyncClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val propfindMediaType = "application/xml; charset=utf-8".toMediaType()
    private val textMediaType = "text/plain; charset=utf-8".toMediaType()

    private val propfindBody = """
        <?xml version="1.0" encoding="utf-8" ?>
        <D:propfind xmlns:D="DAV:">
            <D:prop>
                <D:getlastmodified/>
                <D:getetag/>
                <D:resourcetype/>
            </D:prop>
        </D:propfind>
    """.trimIndent()

    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = buildFolderUrl(config)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(baseUrl)
                .method("PROPFIND", propfindBody.toRequestBody(propfindMediaType))
                .header("Authorization", auth)
                .header("Depth", "0")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code == 207) {
                    "HTTP ${response.code} OK"
                } else {
                    throw IllegalStateException("HTTP ${response.code}: ${response.message}")
                }
            }
        }
    }

    suspend fun ensureFolder(config: WebDavConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = buildFolderUrl(config)
            val auth = Credentials.basic(config.username, config.password)
            ensureCollection(baseUrl, auth)
        }
    }

    suspend fun ensureSubfolder(config: WebDavConfig, subfolder: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val subUrl = buildSubfolderUrl(config, subfolder)
            val auth = Credentials.basic(config.username, config.password)
            ensureCollection(subUrl, auth)
        }
    }

    private fun ensureCollection(folderUrl: String, auth: String) {
        val request = Request.Builder()
            .url(folderUrl)
            .method("MKCOL", ByteArray(0).toRequestBody(null))
            .header("Authorization", auth)
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful || response.code == 405) {
                "WebDAV : création du dossier impossible (HTTP ${response.code})"
            }
        }
    }

    suspend fun listFiles(config: WebDavConfig): Result<List<RemoteDavItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val folderUrl = buildFolderUrl(config)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(folderUrl)
                .method("PROPFIND", propfindBody.toRequestBody(propfindMediaType))
                .header("Authorization", auth)
                .header("Depth", "1")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 207) {
                    throw IllegalStateException("PROPFIND HTTP ${response.code}")
                }
                val xml = response.body?.string().orEmpty()
                check(response.code == 207 && xml.isNotBlank()) { "Réponse de liste WebDAV incomplète" }
                parseMultiStatusXml(xml, folderUrl)
                    .filter { !it.isCollection && it.filename.isNotBlank() }
            }
        }
    }

    suspend fun downloadFile(config: WebDavConfig, filename: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildFileUrl(config, filename)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("GET $filename HTTP ${response.code}")
                }
                response.body?.string().orEmpty()
            }
        }
    }

    suspend fun uploadFile(
        config: WebDavConfig,
        filename: String,
        content: String,
        existing: RemoteDavItem?
    ): Result<String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = buildFileUrl(config, filename)
                val auth = Credentials.basic(config.username, config.password)
                val request = Request.Builder()
                    .url(url)
                    .put(content.toRequestBody(textMediaType))
                    .header("Authorization", auth)
                    .apply {
                        if (existing == null) header("If-None-Match", "*")
                        else header("If-Match", strongEtag(existing))
                    }
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != 201 && response.code != 204) {
                        error(writeError(response.code))
                    }
                    response.header("ETag")
                }
            }
        }

    suspend fun listSubfolderFiles(config: WebDavConfig, subfolder: String): Result<List<RemoteDavItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val folderUrl = buildSubfolderUrl(config, subfolder)
                val auth = Credentials.basic(config.username, config.password)
                val request = Request.Builder()
                    .url(folderUrl)
                    .method("PROPFIND", propfindBody.toRequestBody(propfindMediaType))
                    .header("Authorization", auth)
                    .header("Depth", "1")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.code == 404) return@runCatching emptyList()
                    if (!response.isSuccessful && response.code != 207) {
                        throw IllegalStateException("PROPFIND $subfolder HTTP ${response.code}")
                    }
                    val xml = response.body?.string().orEmpty()
                    if (xml.isBlank()) return@runCatching emptyList()
                    parseMultiStatusXml(xml, folderUrl)
                        .filter { !it.isCollection && it.filename.isNotBlank() }
                }
            }
        }

    suspend fun downloadBinaryFile(
        config: WebDavConfig,
        subfolder: String,
        filename: String
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildSubfolderFileUrl(config, subfolder, filename)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("GET $subfolder/$filename HTTP ${response.code}")
                }
                response.body?.bytes() ?: ByteArray(0)
            }
        }
    }

    suspend fun uploadBinaryFile(
        config: WebDavConfig,
        subfolder: String,
        filename: String,
        bytes: ByteArray,
        mimeType: String = "application/octet-stream"
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildSubfolderFileUrl(config, subfolder, filename)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .put(bytes.toRequestBody(mimeType.toMediaType()))
                .header("Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 201 && response.code != 204) {
                    error(writeError(response.code))
                }
                response.header("ETag")
            }
        }
    }

    suspend fun deleteFile(config: WebDavConfig, existing: RemoteDavItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildFileUrl(config, existing.filename)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .delete()
                .header("If-Match", strongEtag(existing))
                .header("Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 404) {
                    error(writeError(response.code))
                }
            }
        }
    }

    suspend fun deleteSubfolderFile(
        config: WebDavConfig,
        subfolder: String,
        filename: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildSubfolderFileUrl(config, subfolder, filename)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .delete()
                .header("Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 404) {
                    error(writeError(response.code))
                }
            }
        }
    }

    private fun strongEtag(item: RemoteDavItem): String {
        val etag = item.etag
        check(etag != null && etag.length >= 2 && etag.startsWith('"') && etag.endsWith('"')) {
            "WebDAV : une version forte du fichier est nécessaire pour confirmer cette opération"
        }
        return etag
    }

    private fun writeError(status: Int): String = when (status) {
        412 -> "WebDAV : le fichier a changé pendant la synchronisation (HTTP 412)"
        423 -> "WebDAV : le fichier est verrouillé (HTTP 423)"
        else -> "WebDAV : opération d’écriture refusée (HTTP $status)"
    }

    fun buildFolderUrl(config: WebDavConfig): String {
        val base = config.serverUrl.trim().trimEnd('/')
        val folder = config.remoteFolder.trim().trim('/')
        return if (folder.isEmpty()) "$base/" else "$base/$folder/"
    }

    fun buildFileUrl(config: WebDavConfig, filename: String): String {
        val folderUrl = buildFolderUrl(config)
        val encoded = URI(null, null, filename, null).rawPath
        return "$folderUrl$encoded"
    }

    fun buildSubfolderUrl(config: WebDavConfig, subfolder: String): String {
        val folderUrl = buildFolderUrl(config)
        val clean = subfolder.trim().trim('/')
        val encoded = URI(null, null, clean, null).rawPath
        return "$folderUrl$encoded/"
    }

    fun buildSubfolderFileUrl(config: WebDavConfig, subfolder: String, filename: String): String {
        val subUrl = buildSubfolderUrl(config, subfolder)
        val encoded = URI(null, null, filename, null).rawPath
        return "$subUrl$encoded"
    }

    internal fun parseMultiStatusXml(xml: String, baseFolderUrl: String): List<RemoteDavItem> {
        if (xml.isBlank()) return emptyList()
        val items = mutableListOf<RemoteDavItem>()
        val basePath = runCatching { URI(baseFolderUrl).path.trimEnd('/') }.getOrDefault("")

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(StringReader(xml))

        var currentHref = ""
        var currentEtag: String? = null
        var currentModified = 0L
        var currentIsCollection = false
        var insideResponse = false
        var insideResourceType = false
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name?.lowercase(Locale.ROOT).orEmpty()
                    currentTag = name
                    when (name) {
                        "response" -> {
                            insideResponse = true
                            currentHref = ""
                            currentEtag = null
                            currentModified = 0L
                            currentIsCollection = false
                        }
                        "resourcetype" -> insideResourceType = true
                        "collection" -> if (insideResourceType) currentIsCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideResponse) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "href" -> currentHref += text
                                "getetag" -> currentEtag = text
                                "getlastmodified" -> currentModified = parseHttpDate(text)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name?.lowercase(Locale.ROOT).orEmpty()
                    if (name == "resourcetype") insideResourceType = false
                    if (name == "response" && insideResponse) {
                        insideResponse = false
                        val decodedPath = runCatching { URI(currentHref).path }.getOrDefault(currentHref)
                        val trimmedPath = decodedPath.trimEnd('/')
                        if (trimmedPath != basePath && currentHref.isNotBlank()) {
                            val fname = trimmedPath.substringAfterLast('/')
                            items.add(
                                RemoteDavItem(
                                    href = currentHref,
                                    filename = fname,
                                    etag = currentEtag,
                                    lastModified = currentModified,
                                    isCollection = currentIsCollection
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return items
    }

    private fun parseHttpDate(raw: String): Long {
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in formats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                return sdf.parse(raw)?.time ?: 0L
            }
        }
        return 0L
    }
}
