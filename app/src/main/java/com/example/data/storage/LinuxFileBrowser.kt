package com.example.data.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.domain.model.DistroId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LinuxFileEntry(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val canRead: Boolean,
    val canWrite: Boolean,
    val canExecute: Boolean,
)

data class SharedStorageEntry(
    val name: String,
    val uriString: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
)

class LinuxFileBrowser(
    private val context: Context,
    private val storage: StorageLayoutManager,
) {
    suspend fun listDirectory(distro: DistroId, relativePath: String): Result<List<LinuxFileEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val root = storage.distroRootDir(distro).canonicalFile
                val cleanRel = relativePath.trimStart('/')
                val target = if (cleanRel.isBlank()) root else File(root, cleanRel).canonicalFile

                if (!target.path.startsWith(root.path)) {
                    return@withContext Result.failure(SecurityException("Path escapes ${distro.displayName} rootfs"))
                }
                if (!target.exists() || !target.isDirectory) {
                    return@withContext Result.success(emptyList())
                }

                val entries = (target.listFiles() ?: emptyArray())
                    .map { file ->
                        val rel = file.absolutePath.removePrefix(root.absolutePath).ifBlank { "/" }
                        LinuxFileEntry(
                            name = file.name,
                            relativePath = if (rel.startsWith("/")) rel else "/$rel",
                            absolutePath = file.absolutePath,
                            isDirectory = file.isDirectory,
                            sizeBytes = if (file.isDirectory) 0L else file.length(),
                            lastModifiedMs = file.lastModified(),
                            canRead = file.canRead(),
                            canWrite = file.canWrite(),
                            canExecute = file.canExecute(),
                        )
                    }
                    .sortedWith(compareByDescending<LinuxFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })

                Result.success(entries)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun createFolder(distro: DistroId, parentRelPath: String, name: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val sanitized = name.trim().replace("/", "")
            if (sanitized.isBlank() || sanitized == "." || sanitized == "..") {
                return@withContext Result.failure(IllegalArgumentException("Invalid folder name"))
            }
            val root = storage.distroRootDir(distro).canonicalFile
            val parent = if (parentRelPath.trim('/').isBlank()) root else File(root, parentRelPath.trim('/')).canonicalFile
            if (!parent.path.startsWith(root.path)) {
                return@withContext Result.failure(SecurityException("Invalid path"))
            }
            val newDir = File(parent, sanitized)
            if (newDir.mkdirs()) Result.success(Unit)
            else Result.failure(IllegalStateException("Could not create folder"))
        }

    suspend fun readTextPreview(distro: DistroId, relativePath: String, maxBytes: Int = 32 * 1024): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val root = storage.distroRootDir(distro).canonicalFile
                val file = File(root, relativePath.trimStart('/')).canonicalFile
                if (!file.path.startsWith(root.path) || !file.isFile) {
                    return@withContext Result.failure(IllegalArgumentException("Not a readable file"))
                }
                val bytes = file.inputStream().use { input ->
                    val buf = ByteArray(maxBytes)
                    val read = input.read(buf)
                    if (read <= 0) ByteArray(0) else buf.copyOf(read)
                }
                Result.success(String(bytes, Charsets.UTF_8))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteEntry(distro: DistroId, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val root = storage.distroRootDir(distro).canonicalFile
            val clean = relativePath.trimStart('/')
            if (clean.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Cannot delete root directory"))
            }
            val target = File(root, clean).canonicalFile
            if (!target.path.startsWith(root.path)) {
                return@withContext Result.failure(SecurityException("Invalid path"))
            }
            if (storage.deleteRecursivelySafe(target)) Result.success(Unit)
            else Result.failure(IllegalStateException("Failed to delete $clean"))
        }

    suspend fun listSharedAndroidFolder(treeUriString: String): List<SharedStorageEntry> =
        withContext(Dispatchers.IO) {
            try {
                val treeUri = Uri.parse(treeUriString)
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                )
                val results = mutableListOf<SharedStorageEntry>()
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idIdx)
                        val name = cursor.getString(nameIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        val size = cursor.getLong(sizeIdx)
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        results.add(
                            SharedStorageEntry(
                                name = name,
                                uriString = docUri.toString(),
                                isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                                sizeBytes = size,
                            ),
                        )
                    }
                }
                results.sortedWith(compareByDescending<SharedStorageEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
            } catch (_: Exception) {
                emptyList()
            }
        }

    suspend fun copySharedFileIntoDistro(
        distro: DistroId,
        sourceUriString: String,
        fileName: String,
        targetRelDir: String = "/root/shared",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val root = storage.distroRootDir(distro).canonicalFile
            val destDir = File(root, targetRelDir.trimStart('/')).apply { mkdirs() }
            val destFile = File(destDir, fileName.replace("/", "_")).canonicalFile
            if (!destFile.path.startsWith(root.path)) {
                return@withContext Result.failure(SecurityException("Invalid target path"))
            }
            val uri = Uri.parse(sourceUriString)
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Cannot open shared document"))
            Result.success(destFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
