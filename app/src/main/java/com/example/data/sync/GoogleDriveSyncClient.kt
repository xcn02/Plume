package com.example.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@Serializable
data class DriveFileItem(
    val id: String,
    val name: String,
    val modifiedTime: String = ""
) {
    fun modifiedMillis(): Long {
        if (modifiedTime.isBlank()) return 0L
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (f in formats) {
            runCatching {
                val sdf = SimpleDateFormat(f, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                return sdf.parse(modifiedTime)?.time ?: 0L
            }
        }
        return 0L
    }
}

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileItem> = emptyList(),
    val nextPageToken: String? = null,
    val incompleteSearch: Boolean = false
)

class GoogleDriveSyncClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val textMediaType = "text/plain; charset=utf-8".toMediaType()

    suspend fun getOrCreateFolderId(accessToken: String, folderName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val escapedName = folderName.replace("\\", "\\\\").replace("'", "\\'")
                val matches = listFiles(
                    accessToken,
                    "name='$escapedName' and mimeType='application/vnd.google-apps.folder' and trashed=false"
                )
                check(matches.size <= 1) { "Plusieurs dossiers Google Drive correspondent à cette configuration" }
                matches.singleOrNull()?.id ?: run {
                    val metadata = JSONObject()
                        .put("name", folderName)
                        .put("mimeType", "application/vnd.google-apps.folder")
                        .toString()
                    val createRequest = Request.Builder()
                        .url("https://www.googleapis.com/drive/v3/files?fields=id")
                        .header("Authorization", "Bearer $accessToken")
                        .post(metadata.toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(createRequest).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException(driveError("création du dossier", resp.code))
                        }
                        JSONObject(resp.body?.string().orEmpty()).getString("id")
                    }
                }
            }
        }

    suspend fun findSubfolderId(
        accessToken: String,
        parentFolderId: String,
        subfolderName: String
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val escapedName = subfolderName.replace("\\", "\\\\").replace("'", "\\'")
            val matches = listFiles(
                accessToken,
                "'$parentFolderId' in parents and name='$escapedName' and mimeType='application/vnd.google-apps.folder' and trashed=false"
            )
            matches.firstOrNull()?.id
        }
    }

    suspend fun getOrCreateSubfolderId(
        accessToken: String,
        parentFolderId: String,
        subfolderName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val escapedName = subfolderName.replace("\\", "\\\\").replace("'", "\\'")
            val matches = listFiles(
                accessToken,
                "'$parentFolderId' in parents and name='$escapedName' and mimeType='application/vnd.google-apps.folder' and trashed=false"
            )
            matches.firstOrNull()?.id ?: run {
                val metadata = JSONObject()
                    .put("name", subfolderName)
                    .put("mimeType", "application/vnd.google-apps.folder")
                    .put("parents", org.json.JSONArray().put(parentFolderId))
                    .toString()
                val createRequest = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?fields=id")
                    .header("Authorization", "Bearer $accessToken")
                    .post(metadata.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(createRequest).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(driveError("création du sous-dossier", resp.code))
                    }
                    JSONObject(resp.body?.string().orEmpty()).getString("id")
                }
            }
        }
    }

    suspend fun listFilesInFolder(accessToken: String, folderId: String): Result<List<DriveFileItem>> =
        withContext(Dispatchers.IO) {
            runCatching { listFiles(accessToken, "'$folderId' in parents and trashed=false") }
        }

    private fun listFiles(accessToken: String, query: String): List<DriveFileItem> {
        val files = mutableListOf<DriveFileItem>()
        val seenTokens = mutableSetOf<String>()
        var pageToken: String? = null
        do {
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("fields", "nextPageToken,incompleteSearch,files(id,name,modifiedTime)")
                .addQueryParameter("pageSize", "200")
            pageToken?.let { url.addQueryParameter("pageToken", it) }
            val request = Request.Builder().url(url.build())
                .header("Authorization", "Bearer $accessToken").build()
            val page = client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { driveError("listing", response.code) }
                json.decodeFromString<DriveFileListResponse>(response.body?.string().orEmpty())
            }
            check(!page.incompleteSearch) { "La liste Google Drive est incomplète" }
            files.addAll(page.files)
            pageToken = page.nextPageToken?.takeIf { it.isNotBlank() }
            check(pageToken == null || seenTokens.add(pageToken)) { "Pagination Google Drive incohérente" }
        } while (pageToken != null)
        return files
    }

    private fun driveError(operation: String, status: Int): String = when (status) {
        401 -> "Autorisation Google Drive expirée ou révoquée. Reconnectez le compte."
        403 -> "Accès Google Drive refusé (HTTP 403). Vérifiez l’autorisation et l’activation de l’API."
        else -> "Google Drive $operation (HTTP $status)"
    }

    suspend fun downloadFile(accessToken: String, fileId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException(driveError("lecture", response.code))
                    }
                    response.body?.string().orEmpty()
                }
            }
        }

    suspend fun downloadBinaryFile(accessToken: String, fileId: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException(driveError("lecture binaire", response.code))
                    }
                    response.body?.bytes() ?: ByteArray(0)
                }
            }
        }

    suspend fun uploadOrUpdateFile(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        filename: String,
        content: String
    ): Result<Unit> = uploadOrUpdateBinaryFile(
        accessToken = accessToken,
        folderId = folderId,
        existingFileId = existingFileId,
        filename = filename,
        bytes = content.toByteArray(Charsets.UTF_8),
        mimeType = "text/plain; charset=utf-8"
    )

    suspend fun uploadOrUpdateBinaryFile(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        filename: String,
        bytes: ByteArray,
        mimeType: String = "application/octet-stream"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val metadataJson = JSONObject().apply {
                put("name", filename)
                if (existingFileId == null) {
                    put("parents", org.json.JSONArray().put(folderId))
                }
            }.toString()

            val multipart = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody(jsonMediaType))
                .addPart(bytes.toRequestBody(mimeType.toMediaType()))
                .build()

            val requestBuilder = Request.Builder()
                .header("Authorization", "Bearer $accessToken")

            val request = if (existingFileId == null) {
                requestBuilder
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                    .post(multipart)
                    .build()
            } else {
                requestBuilder
                    .url("https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=multipart")
                    .patch(multipart)
                    .build()
            }

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException(driveError("écriture", response.code))
                }
            }
        }
    }

    suspend fun deleteFile(accessToken: String, fileId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$fileId")
                    .header("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != 404) {
                        throw IllegalStateException(driveError("suppression", response.code))
                    }
                }
            }
        }
}
