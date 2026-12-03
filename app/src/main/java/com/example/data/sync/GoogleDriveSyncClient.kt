package com.example.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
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
    val files: List<DriveFileItem> = emptyList()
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
                val escapedName = folderName.replace("'", "\\'")
                val query = URLEncoder.encode(
                    "name='$escapedName' and mimeType='application/vnd.google-apps.folder' and trashed=false",
                    "UTF-8"
                )
                val listRequest = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name)")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                client.newCall(listRequest).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Drive list folder HTTP ${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    val parsed = json.decodeFromString<DriveFileListResponse>(body)
                    parsed.files.firstOrNull()?.id
                } ?: run {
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
                            throw IllegalStateException("Drive create folder HTTP ${resp.code}")
                        }
                        JSONObject(resp.body?.string().orEmpty()).getString("id")
                    }
                }
            }
        }

    suspend fun listFilesInFolder(accessToken: String, folderId: String): Result<List<DriveFileItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val query = URLEncoder.encode("'$folderId' in parents and trashed=false", "UTF-8")
                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name,modifiedTime)&pageSize=200")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Drive list files HTTP ${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    json.decodeFromString<DriveFileListResponse>(body).files
                }
            }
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
                        throw IllegalStateException("Drive download HTTP ${response.code}")
                    }
                    response.body?.string().orEmpty()
                }
            }
        }

    suspend fun uploadOrUpdateFile(
        accessToken: String,
        folderId: String,
        existingFileId: String?,
        filename: String,
        content: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val metadataJson = JSONObject().apply {
                put("name", filename)
                if (existingFileId == null) {
                    put("parents", org.json.JSONArray().put(folderId))
                }
            }.toString()

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(metadataJson.toRequestBody(jsonMediaType))
                .addPart(content.toRequestBody(textMediaType))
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
                    throw IllegalStateException("Drive upload $filename HTTP ${response.code}")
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
                        throw IllegalStateException("Drive delete HTTP ${response.code}")
                    }
                }
            }
        }
}
