package com.example.data.storage

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.example.domain.model.DistroId
import java.io.File
import java.nio.file.Files

class StorageLayoutManager(private val context: Context) {

    val baseDir: File
        get() = context.filesDir

    val linuxRootParent: File
        get() = File(baseDir, "linux").apply { mkdirs() }

    val downloadsDir: File
        get() = File(baseDir, "downloads").apply { mkdirs() }

    val backupsDir: File
        get() = File(baseDir, "backups").apply { mkdirs() }

    val configurationDir: File
        get() = File(baseDir, "configuration").apply { mkdirs() }

    fun distroRootDir(distro: DistroId): File =
        File(linuxRootParent, distro.id).apply { mkdirs() }

    /**
     * Deletes only the extracted root filesystem directory for [distro] and recreates it empty.
     * Preserves verified archives in [downloadsDir], backups, and all other distributions.
     */
    fun cleanDistroRootForInstall(distro: DistroId): File {
        val root = File(linuxRootParent, distro.id)
        deleteRecursivelySafe(root)
        root.mkdirs()
        return root
    }

    /**
     * Removes an incomplete extracted rootfs directory for [distro] on failure or cancellation
     * without touching verified downloads or unrelated distributions.
     */
    fun deleteDistroExtractionDirOnly(distro: DistroId): Boolean {
        val root = File(linuxRootParent, distro.id)
        return deleteRecursivelySafe(root)
    }

    fun distroPartFile(distro: DistroId, fileName: String): File =
        File(downloadsDir, "${distro.id}_$fileName.part")

    fun distroArchiveFile(distro: DistroId, fileName: String): File =
        File(downloadsDir, "${distro.id}_$fileName")

    fun distroProotConfigFile(distro: DistroId): File =
        File(configurationDir, "${distro.id}_proot.conf")

    fun distroBackupFile(distro: DistroId, timestampMs: Long): File =
        File(backupsDir, "${distro.id}_backup_$timestampMs.tar.gz")

    fun availableInternalBytes(): Long {
        val stat = StatFs(baseDir.absolutePath)
        return stat.availableBytes
    }

    fun totalInternalBytes(): Long {
        val stat = StatFs(baseDir.absolutePath)
        return stat.totalBytes
    }

    fun hasEnoughStorageFor(distros: List<DistroId>): Boolean {
        val neededBytes = distros.sumOf { it.estimatedRequiredMb.toLong() * 1024L * 1024L }
        return availableInternalBytes() >= neededBytes
    }

    fun calculateDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (isSymlink(child)) continue
                if (child.isDirectory) {
                    stack.add(child)
                } else {
                    total += child.length()
                }
            }
        }
        return total
    }

    fun deleteDistroEnvironmentOnly(distro: DistroId): Boolean {
        val root = File(linuxRootParent, distro.id)
        val rootDeleted = deleteRecursivelySafe(root)
        val prootCfg = distroProotConfigFile(distro)
        if (prootCfg.exists()) prootCfg.delete()
        downloadsDir.listFiles()?.filter { it.name.startsWith("${distro.id}_") }?.forEach { it.delete() }
        return rootDeleted
    }

    fun deleteRecursivelySafe(target: File): Boolean {
        if (!target.exists() && !isSymlink(target)) return true
        if (target.isDirectory && !isSymlink(target)) {
            target.listFiles()?.forEach { child ->
                deleteRecursivelySafe(child)
            }
        }
        return target.delete()
    }

    private fun isSymlink(file: File): Boolean = isSymlinkPath(file)

    fun ensureBaseDirectories() {
        linuxRootParent
        downloadsDir
        backupsDir
        configurationDir
    }

    companion object {
        fun isSymlinkPath(file: File): Boolean {
            try {
                val stat = Os.lstat(file.absolutePath)
                if (stat != null && stat.st_mode != 0) {
                    return OsConstants.S_ISLNK(stat.st_mode)
                }
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.ENOENT) return false
            } catch (_: Throwable) {
                // Pure JVM unit test where android.system.Os is an unmocked stub
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O || Build.VERSION.SDK_INT == 0) {
                try {
                    return isSymbolicLinkNio(file)
                } catch (_: Throwable) {
                }
            }
            return try {
                val parent = file.parentFile ?: return false
                val linkInCanonicalParent = File(parent.canonicalFile, file.name)
                linkInCanonicalParent.canonicalFile != linkInCanonicalParent.absoluteFile
            } catch (_: Exception) {
                false
            }
        }

        @SuppressLint("NewApi")
        private fun isSymbolicLinkNio(file: File): Boolean = Files.isSymbolicLink(file.toPath())

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format("%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format("%.2f GB", gb)
        }
    }
}
