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
            ensureCollection(baseUrl, auth)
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

    private fun ensureCollection(folderUrl: String, auth: String) {
        val request = Request.Builder()
            .url(folderUrl)
            .method("MKCOL", ByteArray(0).toRequestBody(null))
            .header("Authorization", auth)
            .build()
        client.newCall(request).execute().use { response ->
            // 201 Created, 405 Already Exists, 301/200 OK
            if (!response.isSuccessful && response.code != 405 && response.code != 409) {
                // Keep going if server rejects MKCOL on root or existing collection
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

    suspend fun uploadFile(config: WebDavConfig, filename: String, content: String): Result<String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = buildFileUrl(config, filename)
                val auth = Credentials.basic(config.username, config.password)
                val request = Request.Builder()
                    .url(url)
                    .put(content.toRequestBody(textMediaType))
                    .header("Authorization", auth)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != 201 && response.code != 204) {
                        throw IllegalStateException("PUT $filename HTTP ${response.code}")
                    }
                    response.header("ETag")
                }
            }
        }

    suspend fun deleteFile(config: WebDavConfig, filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildFileUrl(config, filename)
            val auth = Credentials.basic(config.username, config.password)
            val request = Request.Builder()
                .url(url)
                .delete()
                .header("Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 404) {
                    throw IllegalStateException("DELETE $filename HTTP ${response.code}")
                }
            }
        }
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
                                "getetag" -> currentEtag = text.trim('"')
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
