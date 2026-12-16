package com.example.data.sync

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SafFileEntry(
    val name: String,
    val lastModified: Long,
    val uri: Uri
)

internal interface SafDocumentStore {
    suspend fun listFiles(treeUriString: String): Result<List<SafFileEntry>>
    suspend fun readText(uri: Uri): Result<String>
    suspend fun writeText(
        treeUriString: String,
        filename: String,
        content: String,
        expectedUri: Uri?,
        expectedContent: String? = null
    ): Result<Uri>
    suspend fun deleteFile(uri: Uri, expectedContent: String): Result<Unit>
    suspend fun listSubfolderFiles(treeUriString: String, subfolder: String): Result<List<SafFileEntry>> =
        Result.success(emptyList())
    suspend fun readBinary(uri: Uri): Result<ByteArray> =
        Result.failure(UnsupportedOperationException())
    suspend fun writeBinary(
        treeUriString: String,
        subfolder: String,
        filename: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<Uri> = Result.failure(UnsupportedOperationException())
    suspend fun deleteSubfolderFile(uri: Uri): Result<Unit> = Result.success(Unit)
}

internal class SafSyncManager(private val context: Context) : SafDocumentStore {
    private val resolver get() = context.contentResolver

    override suspend fun listFiles(treeUriString: String): Result<List<SafFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching { queryFiles(Uri.parse(treeUriString)) }
        }

    override suspend fun readText(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Impossible de lire le fichier SAF")
        }
    }

    override suspend fun writeText(
        treeUriString: String,
        filename: String,
        content: String,
        expectedUri: Uri?,
        expectedContent: String?
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val existing = queryFiles(treeUri).singleOrNull { it.name == filename }
            check(existing?.uri == expectedUri) { "Le fichier SAF a changé pendant la synchronisation" }

            if (existing != null) {
                check(readText(existing.uri).getOrThrow() == expectedContent) {
                    "Le contenu SAF a changé pendant la synchronisation"
                }
            }

            val target = existing?.uri ?: run {
                val root = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri, DocumentsContract.getTreeDocumentId(treeUri)
                )
                DocumentsContract.createDocument(
                    resolver, root, if (filename.endsWith(".md", ignoreCase = true)) "text/markdown" else "text/plain", filename
                )
                    ?: error("Impossible de créer le fichier SAF")
            }
            resolver.openOutputStream(target, "wt")?.bufferedWriter()?.use { it.write(content) }
                ?: error("Impossible d’écrire le fichier SAF")
            check(readText(target).getOrThrow() == content) { "Écriture SAF non confirmée" }
            target
        }
    }

    override suspend fun deleteFile(uri: Uri, expectedContent: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(readText(uri).getOrThrow() == expectedContent) {
                "Le contenu SAF a changé avant la suppression"
            }
            check(DocumentsContract.deleteDocument(resolver, uri)) {
                "La suppression du fichier SAF a échoué"
            }
        }
    }

    private fun queryFiles(treeUri: Uri): List<SafFileEntry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED
        )
        val files = resolver.query(children, columns, null, null, null)?.use { cursor ->
            val entries = buildList {
                while (cursor.moveToNext()) {
                    val mimeType = cursor.getString(2) ?: error("Type de document SAF indisponible")
                    if (mimeType == Document.MIME_TYPE_DIR) continue
                    val id = cursor.getString(0)?.takeIf { it.isNotBlank() }
                        ?: error("Identifiant de document SAF indisponible")
                    val name = cursor.getString(1)?.takeIf { it.isNotBlank() }
                        ?: error("Nom de document SAF indisponible")
                    add(SafFileEntry(
                        name,
                        if (cursor.isNull(3)) 0L else cursor.getLong(3),
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    ))
                }
            }
            check(!cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING) &&
                cursor.extras.getString(DocumentsContract.EXTRA_ERROR).isNullOrEmpty()
            ) { "Le fournisseur SAF n’a pas fourni une liste complète" }
            entries
        } ?: error("Impossible de lire le dossier SAF")

        check(files.distinctBy { it.name }.size == files.size) {
            "Plusieurs fichiers SAF portent le même nom. Résolvez le conflit de noms dans le dossier."
        }
        return files
    }

    override suspend fun listSubfolderFiles(treeUriString: String, subfolder: String): Result<List<SafFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val treeUri = Uri.parse(treeUriString)
                val subDocUri = findSubfolderUri(treeUri, subfolder) ?: return@runCatching emptyList()
                val subDocId = DocumentsContract.getDocumentId(subDocUri)
                queryFolderFiles(treeUri, subDocId)
            }
        }

    override suspend fun readBinary(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Impossible de lire le fichier binaire SAF")
        }
    }

    override suspend fun writeBinary(
        treeUriString: String,
        subfolder: String,
        filename: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val subUri = findOrCreateSubfolderUri(treeUri, subfolder)
            val subDocId = DocumentsContract.getDocumentId(subUri)
            val existing = queryFolderFiles(treeUri, subDocId).firstOrNull { it.name == filename }
            val target = existing?.uri ?: DocumentsContract.createDocument(
                resolver, subUri, mimeType, filename
            ) ?: error("Impossible de créer le fichier image SAF")
            resolver.openOutputStream(target, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Impossible d'écrire le fichier image SAF")
            target
        }
    }

    override suspend fun deleteSubfolderFile(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.deleteDocument(resolver, uri)
            Unit
        }
    }

    private fun findSubfolderUri(treeUri: Uri, subfolder: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE
        )
        resolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val mime = cursor.getString(2).orEmpty()
                val name = cursor.getString(1).orEmpty()
                if (mime == Document.MIME_TYPE_DIR && name == subfolder) {
                    val id = cursor.getString(0) ?: continue
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                }
            }
        }
        return null
    }

    private fun findOrCreateSubfolderUri(treeUri: Uri, subfolder: String): Uri {
        findSubfolderUri(treeUri, subfolder)?.let { return it }
        val root = DocumentsContract.buildDocumentUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        return DocumentsContract.createDocument(resolver, root, Document.MIME_TYPE_DIR, subfolder)
            ?: error("Impossible de créer le sous-dossier SAF $subfolder")
    }

    private fun queryFolderFiles(treeUri: Uri, parentDocId: String): List<SafFileEntry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED
        )
        return resolver.query(children, columns, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(2).orEmpty()
                    if (mime == Document.MIME_TYPE_DIR) continue
                    val id = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                    val name = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    add(
                        SafFileEntry(
                            name = name,
                            lastModified = if (cursor.isNull(3)) 0L else cursor.getLong(3),
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        )
                    )
                }
            }
        } ?: emptyList()
    }
}
