package com.example.data.apt

import android.content.Context
import android.os.Build
import com.example.data.installer.LinuxEnvironmentConfigurator
import com.example.data.local.db.PackageCacheDao
import com.example.data.local.db.PackageCacheEntity
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class AptManager(
    private val context: Context,
    private val storage: StorageLayoutManager,
    private val packageCacheDao: PackageCacheDao,
    private val configurator: LinuxEnvironmentConfigurator,
) {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    fun observePackages(distro: DistroId, query: String): Flow<List<PackageCacheEntity>> {
        return if (query.isBlank()) {
            packageCacheDao.observeByDistro(distro.id)
        } else {
            packageCacheDao.searchByDistro(distro.id, query.trim())
        }
    }

    suspend fun refreshInstalledPackages(distro: DistroId): Int = withContext(Dispatchers.IO) {
        val installed = configurator.parseInstalledDpkgPackages(distro)
        if (installed.isNotEmpty()) {
            packageCacheDao.insertAll(installed)
        }
        installed.size
    }

    suspend fun runAptUpdate(
        distro: DistroId,
        onLogLine: (String) -> Unit,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val prootResult = tryProotApt(distro, listOf("apt-get", "update"), onLogLine)
        if (prootResult != null) {
            refreshInstalledPackages(distro)
            return@withContext prootResult
        }

        // Direct HTTPS APT repository index sync against the distribution's real /etc/apt/sources.list
        try {
            val rootDir = storage.distroRootDir(distro)
            val sourcesFile = File(rootDir, "etc/apt/sources.list")
            if (!sourcesFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Missing ${sourcesFile.absolutePath}"))
            }

            onLogLine("PRoot binary unavailable for host ABI (${Build.SUPPORTED_ABIS.firstOrNull()}); syncing APT repository index via HTTPS...")
            val repoUrl = when (distro) {
                DistroId.UBUNTU -> "https://ports.ubuntu.com/ubuntu-ports/dists/noble/main/binary-arm64/Packages.gz"
                DistroId.KALI -> "https://http.kali.org/kali/dists/kali-rolling/main/binary-arm64/Packages.gz"
            }
            onLogLine("GET $repoUrl")

            val request = Request.Builder()
                .url(repoUrl)
                .header("User-Agent", "InfinityTerminal-APT/1.0")
                .build()

            val parsed = okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} fetching $repoUrl")
                }
                val stream = response.body?.byteStream()
                    ?: throw IllegalStateException("Empty APT Packages.gz body")

                val installedNames = configurator.parseInstalledDpkgPackages(distro)
                    .associateBy { it.packageName }

                val results = mutableListOf<PackageCacheEntity>()
                GzipCompressorInputStream(stream).use { gz ->
                    BufferedReader(InputStreamReader(gz)).use { reader ->
                        var pkg = ""
                        var ver = ""
                        var arch = "arm64"
                        var desc = ""
                        var sizeKb = 0L
                        var section = "main"

                        fun flush() {
                            if (pkg.isNotBlank() && results.size < 1500) {
                                val existing = installedNames[pkg]
                                results.add(
                                    PackageCacheEntity(
                                        id = "${distro.id}:$pkg",
                                        distroId = distro.id,
                                        packageName = pkg,
                                        version = ver,
                                        architecture = arch,
                                        status = existing?.status ?: "available",
                                        description = desc.ifBlank { "APT repository package" },
                                        installedSizeKb = sizeKb,
                                        section = section,
                                    ),
                                )
                            }
                            pkg = ""
                            ver = ""
                            arch = "arm64"
                            desc = ""
                            sizeKb = 0L
                            section = "main"
                        }

                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val l = line!!
                            if (l.isBlank()) {
                                flush()
                            } else if (l.startsWith("Package: ")) {
                                pkg = l.removePrefix("Package: ").trim()
                            } else if (l.startsWith("Version: ")) {
                                ver = l.removePrefix("Version: ").trim()
                            } else if (l.startsWith("Architecture: ")) {
                                arch = l.removePrefix("Architecture: ").trim()
                            } else if (l.startsWith("Installed-Size: ")) {
                                sizeKb = l.removePrefix("Installed-Size: ").trim().toLongOrNull() ?: 0L
                            } else if (l.startsWith("Section: ")) {
                                section = l.removePrefix("Section: ").trim()
                            } else if (l.startsWith("Description: ")) {
                                desc = l.removePrefix("Description: ").trim()
                            }
                        }
                        flush()
                    }
                }
                results
            }

            packageCacheDao.insertAll(parsed)
            onLogLine("Fetched ${parsed.size} ARM64 packages from ${distro.displayName} repository.")
            onLogLine("Done.")
            Result.success(parsed.size)
        } catch (e: Exception) {
            onLogLine("Error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun runAptUpgrade(distro: DistroId, onLogLine: (String) -> Unit): Result<Int> =
        executeScopedAptCommand(distro, listOf("apt-get", "upgrade", "-y"), onLogLine)

    suspend fun installPackage(distro: DistroId, packageName: String, onLogLine: (String) -> Unit): Result<Int> =
        executeScopedAptCommand(distro, listOf("apt-get", "install", "-y", packageName.trim()), onLogLine)

    suspend fun removePackage(distro: DistroId, packageName: String, onLogLine: (String) -> Unit): Result<Int> =
        executeScopedAptCommand(distro, listOf("apt-get", "remove", "-y", packageName.trim()), onLogLine)

    suspend fun showPackageInfo(distro: DistroId, pkg: PackageCacheEntity, onLogLine: (String) -> Unit) {
        val prootRes = tryProotApt(distro, listOf("apt-cache", "show", pkg.packageName), onLogLine)
        if (prootRes == null) {
            onLogLine("Package: ${pkg.packageName}")
            onLogLine("Distribution: ${distro.displayName} (${distro.version})")
            onLogLine("Version: ${pkg.version}")
            onLogLine("Architecture: ${pkg.architecture}")
            onLogLine("Section: ${pkg.section}")
            onLogLine("Status: ${pkg.status}")
            onLogLine("Installed-Size: ${pkg.installedSizeKb} KB")
            onLogLine("Description: ${pkg.description}")
        }
    }

    private suspend fun executeScopedAptCommand(
        distro: DistroId,
        args: List<String>,
        onLogLine: (String) -> Unit,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val prootResult = tryProotApt(distro, args, onLogLine)
        if (prootResult != null) {
            refreshInstalledPackages(distro)
            return@withContext prootResult
        }

        val err = "Cannot execute '${args.joinToString(" ")}' inside ${distro.displayName}: " +
            "native PRoot ARM64 binary (libproot.so) is not available on this host ABI (${Build.SUPPORTED_ABIS.firstOrNull()}). " +
            "APT will never run against Android."
        onLogLine(err)
        Result.failure(UnsupportedOperationException(err))
    }

    private fun tryProotApt(
        distro: DistroId,
        aptArgs: List<String>,
        onLogLine: (String) -> Unit,
    ): Result<Int>? {
        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val prootBinary = File(nativeLibDir, "libproot.so")
        val supportsArm64 = Build.SUPPORTED_ABIS.any { it.contains("arm64", ignoreCase = true) }
        val rootDir = storage.distroRootDir(distro)
        val tmpDir = File(rootDir, "tmp").apply { mkdirs() }

        if (!prootBinary.exists() || !prootBinary.canExecute() || !supportsArm64) {
            return null
        }

        return try {
            val fullCmd = listOf(
                prootBinary.absolutePath,
                "-0",
                "-r", rootDir.absolutePath,
                "-w", "/root",
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "-b", "${tmpDir.absolutePath}:/tmp",
                "/usr/bin/${aptArgs.first()}",
            ) + aptArgs.drop(1)

            onLogLine("[${distro.displayName}] $ ${aptArgs.joinToString(" ")}")
            val pb = ProcessBuilder(fullCmd)
            pb.redirectErrorStream(true)
            pb.environment().apply {
                put("DEBIAN_FRONTEND", "noninteractive")
                put("PATH", "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
                put("PROOT_TMP_DIR", tmpDir.absolutePath)
                put("PROOT_NO_SECCOMP", "1")
            }
            val proc = pb.start()
            proc.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { onLogLine(it) }
            }
            val code = proc.waitFor()
            if (code == 0) Result.success(0) else Result.failure(IllegalStateException("Exit code $code"))
        } catch (e: Exception) {
            onLogLine("PRoot execution error: ${e.message}")
            Result.failure(e)
        }
    }
}
