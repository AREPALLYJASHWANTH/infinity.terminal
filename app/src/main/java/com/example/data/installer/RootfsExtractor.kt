package com.example.data.installer

import android.annotation.SuppressLint
import android.os.Build
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.example.data.storage.StorageLayoutManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.coroutines.coroutineContext

class RootfsExtractor {

    internal sealed interface ArchiveTargetPath {
        data object RootWrapper : ArchiveTargetPath
        data class Relative(val segments: List<String>) : ArchiveTargetPath
    }

    private data class DeferredHardLink(
        val rawName: String,
        val linkSegments: List<String>,
        val rawTarget: String,
        val targetSegments: List<String>,
    )

    private data class DeferredSymlink(
        val rawName: String,
        val linkSegments: List<String>,
        val linkTarget: String,
    )

    suspend fun extractArchive(
        archiveFile: File,
        destinationRoot: File,
        onProgress: (extractedEntries: Int, currentEntry: String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        if (!archiveFile.exists() || archiveFile.length() == 0L) {
            throw IOException("Archive file missing or empty: ${archiveFile.name}")
        }
        if (!destinationRoot.exists() && !destinationRoot.mkdirs()) {
            throw IOException("Unable to create extraction directory: ${destinationRoot.absolutePath}")
        }

        var count = 0
        val deferredHardLinks = mutableListOf<DeferredHardLink>()
        val deferredSymlinks = mutableListOf<DeferredSymlink>()

        // Phase 1: Extract directories and regular files only, validating all entries lexically.
        // Symbolic links and hard links are validated immediately and deferred until Phase 2
        // so archive entries can never write through previously created links.
        openTarStream(archiveFile).use { tar ->
            val archiveStream: org.apache.commons.compress.archivers.ArchiveInputStream<*> = tar
            val buffer = ByteArray(64 * 1024)
            while (true) {
                coroutineContext.ensureActive()
                val rawEntry = archiveStream.nextEntry ?: break
                val entry: TarArchiveEntry = rawEntry as? TarArchiveEntry ?: continue

                // Skip special device/fifo entries — PRoot binds /dev from host
                if (entry.isCharacterDevice || entry.isBlockDevice || entry.isFIFO) {
                    continue
                }

                val targetPath = normalizeArchiveEntrySegments(
                    rawPath = entry.name,
                    isDirectory = entry.isDirectory,
                )
                val relativeSegments = when (targetPath) {
                    ArchiveTargetPath.RootWrapper -> continue
                    is ArchiveTargetPath.Relative -> targetPath.segments
                }
                val displayPath = relativeSegments.joinToString("/")

                when {
                    entry.isSymbolicLink -> {
                        validateSymlinkTarget(
                            entryName = entry.name,
                            linkRelativeSegments = relativeSegments,
                            linkTarget = entry.linkName,
                        )
                        deferredSymlinks.add(
                            DeferredSymlink(
                                rawName = entry.name,
                                linkSegments = relativeSegments,
                                linkTarget = entry.linkName,
                            ),
                        )
                    }
                    entry.isLink -> {
                        val targetSegments = validateHardLinkTarget(
                            entryName = entry.name,
                            rawTarget = entry.linkName,
                        )
                        deferredHardLinks.add(
                            DeferredHardLink(
                                rawName = entry.name,
                                linkSegments = relativeSegments,
                                rawTarget = entry.linkName,
                                targetSegments = targetSegments,
                            ),
                        )
                    }
                    entry.isDirectory -> {
                        ensureSafeDirectoryPath(destinationRoot, relativeSegments, entry.name)
                        count++
                    }
                    entry.isFile -> {
                        val parentDir = ensureSafeDirectoryPath(
                            destinationRoot = destinationRoot,
                            dirSegments = relativeSegments.dropLast(1),
                            rawEntryName = entry.name,
                        )
                        val targetFile = File(parentDir, relativeSegments.last())
                        if (StorageLayoutManager.isSymlinkPath(targetFile)) {
                            targetFile.delete()
                        } else if (targetFile.isDirectory) {
                            if (!targetFile.delete()) {
                                throw IOException("Path conflict extracting file '${entry.name}': non-empty directory exists")
                            }
                        } else if (targetFile.exists()) {
                            targetFile.delete()
                        }

                        try {
                            FileOutputStream(targetFile).use { out ->
                                while (true) {
                                    val read = tar.read(buffer)
                                    if (read == -1) break
                                    out.write(buffer, 0, read)
                                }
                            }
                            applyUnixMode(targetFile, entry.mode)
                        } catch (e: SecurityException) {
                            throw e
                        } catch (e: Exception) {
                            throw IOException("Failed extracting tar entry '${entry.name}': ${e.message}", e)
                        }
                        count++
                    }
                }

                if (count > 0 && count % 40 == 0) {
                    onProgress(count, displayPath)
                }
            }
        }

        // Phase 2a: Create deferred hard links before symlinks so hard-link targets cannot resolve via symlinks.
        for (hardLink in deferredHardLinks) {
            coroutineContext.ensureActive()
            val targetParent = ensureNoSymlinksOnExistingPath(
                destinationRoot = destinationRoot,
                segments = hardLink.targetSegments.dropLast(1),
                rawEntryName = hardLink.rawName,
            )
            val targetFile = File(targetParent, hardLink.targetSegments.last())
            if (StorageLayoutManager.isSymlinkPath(targetFile)) {
                throw SecurityException(
                    "Blocked hard link to symbolic link tar entry: ${hardLink.rawName} -> ${hardLink.rawTarget}",
                )
            }
            if (!targetFile.exists() || !targetFile.isFile) {
                throw IOException(
                    "Hard link target missing for tar entry '${hardLink.rawName}' -> '${hardLink.rawTarget}'",
                )
            }

            val linkParent = ensureSafeDirectoryPath(
                destinationRoot = destinationRoot,
                dirSegments = hardLink.linkSegments.dropLast(1),
                rawEntryName = hardLink.rawName,
            )
            val linkFile = File(linkParent, hardLink.linkSegments.last())
            if (StorageLayoutManager.isSymlinkPath(linkFile) || linkFile.isFile) {
                linkFile.delete()
            } else if (linkFile.isDirectory) {
                throw IOException("Cannot replace directory with hard link at tar entry '${hardLink.rawName}'")
            }

            createHardLink(targetFile, linkFile, hardLink.rawName)
            count++
            if (count % 40 == 0) {
                onProgress(count, hardLink.linkSegments.joinToString("/"))
            }
        }

        // Phase 2b: Create deferred symbolic links without following or resolving targets on the host filesystem.
        for (symlink in deferredSymlinks) {
            coroutineContext.ensureActive()
            val linkParent = ensureSafeDirectoryPath(
                destinationRoot = destinationRoot,
                dirSegments = symlink.linkSegments.dropLast(1),
                rawEntryName = symlink.rawName,
            )
            val linkFile = File(linkParent, symlink.linkSegments.last())
            if (StorageLayoutManager.isSymlinkPath(linkFile) || linkFile.isFile) {
                linkFile.delete()
            } else if (linkFile.isDirectory) {
                val empty = linkFile.list()?.isEmpty() == true
                if (!empty || !linkFile.delete()) {
                    throw IOException("Cannot replace non-empty directory with symbolic link at tar entry '${symlink.rawName}'")
                }
            }

            createSymlink(symlink.linkTarget, linkFile, symlink.rawName)
            count++
            if (count % 40 == 0) {
                onProgress(count, symlink.linkSegments.joinToString("/"))
            }
        }

        onProgress(count, "Filesystem extraction complete")
        count
    }

    private fun ensureSafeDirectoryPath(
        destinationRoot: File,
        dirSegments: List<String>,
        rawEntryName: String,
    ): File {
        var current = destinationRoot
        for (segment in dirSegments) {
            current = File(current, segment)
            if (StorageLayoutManager.isSymlinkPath(current)) {
                throw SecurityException("Blocked write through symbolic link at tar entry: $rawEntryName")
            }
            if (!current.exists()) {
                if (!current.mkdir()) {
                    if (!current.isDirectory || StorageLayoutManager.isSymlinkPath(current)) {
                        throw IOException("Failed creating directory '${current.name}' for tar entry: $rawEntryName")
                    }
                }
            } else if (!current.isDirectory) {
                throw IOException("Non-directory parent conflict at '${current.name}' for tar entry: $rawEntryName")
            }
        }
        return current
    }

    private fun ensureNoSymlinksOnExistingPath(
        destinationRoot: File,
        segments: List<String>,
        rawEntryName: String,
    ): File {
        var current = destinationRoot
        for (segment in segments) {
            current = File(current, segment)
            if (StorageLayoutManager.isSymlinkPath(current)) {
                throw SecurityException("Blocked symbolic link traversal resolving tar entry: $rawEntryName")
            }
        }
        return current
    }

    private fun createSymlink(target: String, linkFile: File, rawEntryName: String) {
        try {
            Os.symlink(target, linkFile.absolutePath)
            if (StorageLayoutManager.isSymlinkPath(linkFile)) {
                return
            }
        } catch (e: ErrnoException) {
            throw IOException("Failed creating symbolic link for tar entry '$rawEntryName' -> '$target': ${e.message}", e)
        } catch (_: Throwable) {
            // Pure JVM unit test where android.system.Os is an unmocked stub
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O || Build.VERSION.SDK_INT == 0) {
            try {
                createSymlinkNio(target, linkFile)
                return
            } catch (e: Exception) {
                throw IOException("Failed creating symbolic link for tar entry '$rawEntryName' -> '$target': ${e.message}", e)
            }
        }
        throw IOException("Symbolic links unsupported on device for tar entry '$rawEntryName'")
    }

    @SuppressLint("NewApi")
    private fun createSymlinkNio(target: String, linkFile: File) {
        Files.createSymbolicLink(linkFile.toPath(), Paths.get(target))
    }

    private fun createHardLink(targetFile: File, linkFile: File, rawEntryName: String) {
        try {
            Os.link(targetFile.absolutePath, linkFile.absolutePath)
            if (linkFile.exists()) {
                return
            }
        } catch (e: ErrnoException) {
            // Fall back to regular file copy only when cross-device/filesystem denies link()
            try {
                targetFile.copyTo(linkFile, overwrite = true)
                return
            } catch (copyError: Exception) {
                throw IOException(
                    "Failed creating hard link for tar entry '$rawEntryName': ${e.message ?: copyError.message}",
                    copyError,
                )
            }
        } catch (_: Throwable) {
            // Pure JVM unit test where android.system.Os is an unmocked stub
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O || Build.VERSION.SDK_INT == 0) {
            try {
                createHardLinkNio(targetFile, linkFile)
                return
            } catch (_: Exception) {
                targetFile.copyTo(linkFile, overwrite = true)
                return
            }
        }
        targetFile.copyTo(linkFile, overwrite = true)
    }

    @SuppressLint("NewApi")
    private fun createHardLinkNio(targetFile: File, linkFile: File) {
        Files.createLink(linkFile.toPath(), targetFile.toPath())
    }

    private fun openTarStream(archiveFile: File): TarArchiveInputStream {
        val buffered = BufferedInputStream(FileInputStream(archiveFile), 64 * 1024)
        val compressed: InputStream = when {
            archiveFile.name.endsWith(".tar.xz", ignoreCase = true) ||
                archiveFile.name.endsWith(".txz", ignoreCase = true) -> XZCompressorInputStream(buffered)
            archiveFile.name.endsWith(".tar.gz", ignoreCase = true) ||
                archiveFile.name.endsWith(".tgz", ignoreCase = true) -> GzipCompressorInputStream(buffered)
            else -> buffered
        }
        return TarArchiveInputStream(compressed)
    }

    private fun applyUnixMode(file: File, mode: Int) {
        val ownerExec = (mode and 0b001_000_000) != 0
        val ownerWrite = (mode and 0b010_000_000) != 0
        if (ownerExec) {
            file.setExecutable(true, false)
        }
        file.setWritable(ownerWrite, true)
    }

    companion object {
        private const val KALI_TOP_LEVEL_DIR = "kali-arm64"

        internal fun normalizeArchiveEntrySegments(
            rawPath: String,
            isDirectory: Boolean,
            stripKaliWrapper: Boolean = true,
        ): ArchiveTargetPath {
            if (rawPath.indexOf('\u0000') >= 0) {
                throw SecurityException("Blocked invalid tar entry (NUL byte): $rawPath")
            }
            if (rawPath.startsWith("/")) {
                throw SecurityException("Blocked absolute tar entry: $rawPath")
            }

            val rawSegments = rawPath.split('/')
                .filter { it.isNotEmpty() && it != "." }

            if (rawSegments.isEmpty()) {
                return ArchiveTargetPath.RootWrapper
            }

            val effectiveSegments = if (stripKaliWrapper && rawSegments.first() == KALI_TOP_LEVEL_DIR) {
                if (rawSegments.size == 1) {
                    if (isDirectory) return ArchiveTargetPath.RootWrapper
                    rawSegments
                } else {
                    rawSegments.drop(1)
                }
            } else {
                rawSegments
            }

            val normalized = ArrayDeque<String>()
            for (segment in effectiveSegments) {
                if (segment == "..") {
                    if (normalized.isEmpty()) {
                        throw SecurityException("Blocked path traversal tar entry: $rawPath")
                    }
                    normalized.removeLast()
                } else {
                    normalized.addLast(segment)
                }
            }

            return if (normalized.isEmpty()) {
                ArchiveTargetPath.RootWrapper
            } else {
                ArchiveTargetPath.Relative(normalized.toList())
            }
        }

        internal fun validateSymlinkTarget(
            entryName: String,
            linkRelativeSegments: List<String>,
            linkTarget: String,
        ) {
            if (linkTarget.isEmpty()) {
                throw SecurityException("Blocked empty symbolic link target for tar entry: $entryName")
            }
            if (linkTarget.indexOf('\u0000') >= 0) {
                throw SecurityException("Blocked symbolic link containing NUL byte: $entryName")
            }
            // Guest-absolute symbolic links (such as /proc/self/fd, /proc/self/fd/0..2, /sys/...)
            // are resolved by PRoot inside the guest rootfs and must NOT be resolved on Android's host FS.
            if (linkTarget.startsWith("/")) {
                return
            }

            // Guest-relative symbolic link must stay within the guest rootfs.
            val stack = ArrayDeque(linkRelativeSegments.dropLast(1))
            for (segment in linkTarget.split('/')) {
                if (segment.isEmpty() || segment == ".") continue
                if (segment == "..") {
                    if (stack.isEmpty()) {
                        throw SecurityException(
                            "Blocked escaping relative symbolic link: $entryName -> $linkTarget",
                        )
                    }
                    stack.removeLast()
                } else {
                    stack.addLast(segment)
                }
            }
        }

        internal fun validateHardLinkTarget(
            entryName: String,
            rawTarget: String,
        ): List<String> {
            if (rawTarget.isBlank()) {
                throw SecurityException("Blocked empty hard link target for tar entry: $entryName")
            }
            return when (val resolved = normalizeArchiveEntrySegments(rawTarget, isDirectory = false)) {
                ArchiveTargetPath.RootWrapper ->
                    throw SecurityException("Blocked invalid hard link target for tar entry: $entryName -> $rawTarget")
                is ArchiveTargetPath.Relative -> resolved.segments
            }
        }
    }
}
