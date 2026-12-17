package com.example.data

import com.example.data.installer.DistroInstallerEngine
import com.example.data.installer.LinuxEnvironmentConfigurator
import com.example.data.local.db.DistroEnvironmentDao
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.local.db.PackageCacheDao
import com.example.data.local.db.TerminalSessionDao
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.terminal.TerminalSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DistroRepository(
    private val storage: StorageLayoutManager,
    private val environmentDao: DistroEnvironmentDao,
    private val sessionDao: TerminalSessionDao,
    private val packageCacheDao: PackageCacheDao,
    private val installerEngine: DistroInstallerEngine,
    private val sessionManager: TerminalSessionManager,
    private val configurator: LinuxEnvironmentConfigurator,
) {
    val environments: Flow<List<DistroEnvironmentEntity>> = environmentDao.observeAll()

    suspend fun syncEnvironmentStorageSizes() = withContext(Dispatchers.IO) {
        for (distro in DistroId.entries) {
            val existing = environmentDao.getById(distro.id)
            if (existing != null && existing.isInstalled) {
                val root = storage.distroRootDir(distro)
                if (!root.exists() || root.listFiles()?.isEmpty() != false) {
                    environmentDao.deleteById(distro.id)
                } else {
                    val bytes = storage.calculateDirectorySizeBytes(root)
                    environmentDao.updateStorageBytes(distro.id, bytes)
                }
            }
        }
    }

    suspend fun uninstallDistro(distro: DistroId) = withContext(Dispatchers.IO) {
        installerEngine.cancelInstallation(distro)
        sessionManager.stopAllForDistro(distro)
        sessionDao.deleteByDistroId(distro.id)
        packageCacheDao.clearForDistro(distro.id)
        storage.deleteDistroEnvironmentOnly(distro)
        environmentDao.deleteById(distro.id)
    }

    suspend fun stopEnvironment(distro: DistroId) = withContext(Dispatchers.IO) {
        sessionManager.stopAllForDistro(distro)
        environmentDao.setRunning(distro.id, false)
    }

    suspend fun setSharedStorageUri(distro: DistroId, uriString: String?) = withContext(Dispatchers.IO) {
        environmentDao.updateSharedStorageUri(distro.id, uriString)
        val config = storage.distroProotConfigFile(distro)
        if (config.exists()) {
            val lines = config.readLines().filterNot { it.startsWith("SHARED_STORAGE_URI=") }
            val updated = if (uriString != null) lines + "SHARED_STORAGE_URI=$uriString" else lines
            config.writeText(updated.joinToString("\n") + "\n")
        }
    }

    suspend fun refreshPackagesFor(distro: DistroId): Int =
        configurator.parseInstalledDpkgPackages(distro).also { pkgs ->
            if (pkgs.isNotEmpty()) {
                packageCacheDao.clearForDistro(distro.id)
                packageCacheDao.insertAll(pkgs)
            }
        }.size
}
