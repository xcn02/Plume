package com.example.data.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SafFileEntry(
    val name: String,
    val lastModified: Long,
    val documentFile: DocumentFile
)

class SafSyncManager(private val context: Context) {

    suspend fun listFiles(treeUriString: String): Result<List<SafFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IllegalStateException("Dossier inaccessible")
            root.listFiles()
                .filter { it.isFile && !it.name.isNullOrBlank() }
                .map { doc ->
                    SafFileEntry(
                        name = doc.name.orEmpty(),
                        lastModified = doc.lastModified(),
                        documentFile = doc
                    )
                }
        }
    }

    suspend fun readText(documentFile: DocumentFile): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(documentFile.uri)?.bufferedReader()?.use {
                it.readText()
            } ?: throw IllegalStateException("Impossible de lire le fichier")
        }
    }

    suspend fun writeText(treeUriString: String, filename: String, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val treeUri = Uri.parse(treeUriString)
                val root = DocumentFile.fromTreeUri(context, treeUri)
                    ?: throw IllegalStateException("Dossier inaccessible")
                val existing = root.findFile(filename)
                val target = existing ?: root.createFile("text/plain", filename)
                    ?: throw IllegalStateException("Impossible de créer $filename")
                context.contentResolver.openOutputStream(target.uri, "wt")?.bufferedWriter()?.use {
                    it.write(content)
                } ?: throw IllegalStateException("Erreur d'écriture $filename")
            }
        }

    suspend fun deleteFile(treeUriString: String, filename: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching
            root.findFile(filename)?.delete()
            Unit
        }
    }
}
