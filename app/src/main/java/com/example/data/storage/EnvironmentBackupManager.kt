package com.example.data.storage

import com.example.data.installer.LinuxEnvironmentConfigurator
import com.example.data.installer.RootfsExtractor
import com.example.data.local.db.DistroEnvironmentDao
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.local.db.PackageCacheDao
import com.example.domain.model.DistroId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class BackupArchiveInfo(
    val file: File,
    val distro: DistroId,
    val sizeBytes: Long,
    val createdAtMs: Long,
)

class EnvironmentBackupManager(
    private val storage: StorageLayoutManager,
    private val environmentDao: DistroEnvironmentDao,
    private val packageCacheDao: PackageCacheDao,
    private val extractor: RootfsExtractor,
    private val configurator: LinuxEnvironmentConfigurator,
) {
    fun listBackups(): List<BackupArchiveInfo> {
        val files = storage.backupsDir.listFiles() ?: return emptyList()
        return files.filter { it.isFile && it.name.endsWith(".tar.gz") }
            .mapNotNull { file ->
                val distro = when {
                    file.name.startsWith("${DistroId.UBUNTU.id}_") -> DistroId.UBUNTU
                    file.name.startsWith("${DistroId.KALI.id}_") -> DistroId.KALI
                    else -> return@mapNotNull null
                }
                BackupArchiveInfo(
                    file = file,
                    distro = distro,
                    sizeBytes = file.length(),
                    createdAtMs = file.lastModified(),
                )
            }
            .sortedByDescending { it.createdAtMs }
    }

    suspend fun createBackup(distro: DistroId): Result<BackupArchiveInfo> = withContext(Dispatchers.IO) {
        try {
            val rootDir = storage.distroRootDir(distro)
            if (!rootDir.exists() || (rootDir.listFiles()?.isEmpty() != false)) {
                return@withContext Result.failure(IllegalStateException("${distro.displayName} is not installed"))
            }
            val timestamp = System.currentTimeMillis()
            val backupFile = storage.distroBackupFile(distro, timestamp)
            val rootPath = rootDir.canonicalPath

            FileOutputStream(backupFile).use { fos ->
                BufferedOutputStream(fos, 64 * 1024).use { bos ->
                    GzipCompressorOutputStream(bos).use { gzos ->
                        TarArchiveOutputStream(gzos).apply {
                            setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                        }.use { tarOut ->
                            val buffer = ByteArray(64 * 1024)
                            val stack = ArrayDeque<File>()
                            stack.add(rootDir)
                            while (stack.isNotEmpty()) {
                                val current = stack.removeLast()
                                val children = current.listFiles() ?: continue
                                for (child in children) {
                                    val rel = child.absolutePath.removePrefix(rootDir.absolutePath).trimStart('/')
                                    if (rel.isEmpty()) continue
                                    val isSymlink = child.canonicalPath != child.absolutePath &&
                                        !child.canonicalPath.startsWith("$rootPath/$rel")
                                    if (isSymlink) continue

                                    if (child.isDirectory) {
                                        val dirEntry = TarArchiveEntry(child, "$rel/")
                                        tarOut.putArchiveEntry(dirEntry)
                                        tarOut.closeArchiveEntry()
                                        stack.add(child)
                                    } else if (child.isFile) {
                                        val fileEntry = TarArchiveEntry(child, rel)
                                        if (child.canExecute()) {
                                            fileEntry.mode = 0b111_101_101
                                        }
                                        tarOut.putArchiveEntry(fileEntry)
                                        FileInputStream(child).use { fis ->
                                            while (true) {
                                                val read = fis.read(buffer)
                                                if (read == -1) break
                                                tarOut.write(buffer, 0, read)
                                            }
                                        }
                                        tarOut.closeArchiveEntry()
                                    }
                                }
                            }
                            tarOut.finish()
                        }
                    }
                }
            }

            Result.success(
                BackupArchiveInfo(
                    file = backupFile,
                    distro = distro,
                    sizeBytes = backupFile.length(),
                    createdAtMs = timestamp,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreBackup(backup: BackupArchiveInfo): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val distro = backup.distro
            val rootDir = storage.distroRootDir(distro)
            storage.deleteRecursivelySafe(rootDir)
            rootDir.mkdirs()

            extractor.extractArchive(backup.file, rootDir) { _, _ -> }
            val prootConfig = configurator.configureProot(distro)
            configurator.configureBash(distro)
            configurator.configureDns(distro)
            configurator.configureApt(distro)
            val sizeBytes = storage.calculateDirectorySizeBytes(rootDir)

            val packages = configurator.parseInstalledDpkgPackages(distro)
            packageCacheDao.clearForDistro(distro.id)
            if (packages.isNotEmpty()) {
                packageCacheDao.insertAll(packages)
            }

            environmentDao.upsert(
                DistroEnvironmentEntity(
                    distroId = distro.id,
                    name = distro.displayName,
                    version = distro.version,
                    architecture = distro.architecture,
                    isInstalled = true,
                    isRunning = false,
                    rootfsPath = rootDir.absolutePath,
                    prootConfigPath = prootConfig.absolutePath,
                    storageBytes = sizeBytes,
                    sourceUrl = "Restored from ${backup.file.name}",
                    sha256 = "",
                    installedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteBackup(backup: BackupArchiveInfo): Boolean = backup.file.delete()
}
