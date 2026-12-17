package com.example.data.installer

import com.example.data.local.db.DistroEnvironmentDao
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.local.db.PackageCacheDao
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.domain.model.DistroInstallProgress
import com.example.domain.model.InstallStage
import com.example.domain.model.InstallStepProgress
import com.example.domain.model.InstallStepStatus
import com.example.domain.model.InstallStepType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DistroInstallerEngine(
    private val storage: StorageLayoutManager,
    private val environmentDao: DistroEnvironmentDao,
    private val packageCacheDao: PackageCacheDao,
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val extractor: RootfsExtractor = RootfsExtractor(),
    private val configurator: LinuxEnvironmentConfigurator = LinuxEnvironmentConfigurator(storage),
    private val manifestResolver: ManifestResolver = ManifestResolver(okHttpClient),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloader = RootfsDownloader(okHttpClient)

    private val activeJobs = ConcurrentHashMap<DistroId, Job>()
    private val pauseFlags = ConcurrentHashMap<DistroId, Boolean>()

    private val _installStates = MutableStateFlow<Map<DistroId, DistroInstallProgress>>(emptyMap())
    val installStates: StateFlow<Map<DistroId, DistroInstallProgress>> = _installStates.asStateFlow()

    fun startInstallations(distros: List<DistroId>) {
        storage.ensureBaseDirectories()
        distros.distinct().forEach { distro ->
            val current = _installStates.value[distro]
            if (current == null || (!current.isActive && current.stage != InstallStage.COMPLETED)) {
                startSingleInstallation(distro)
            }
        }
    }

    fun startSingleInstallation(distro: DistroId) {
        activeJobs[distro]?.cancel()
        pauseFlags[distro] = false

        _installStates.update { current ->
            current + (
                distro to DistroInstallProgress(
                    distro = distro,
                    stage = InstallStage.RESOLVING_MANIFEST,
                    statusMessage = "Checking storage & resolving manifest...",
                )
                )
        }

        val job = scope.launch {
            runInstallPipeline(distro)
        }
        activeJobs[distro] = job
    }

    fun pauseDownload(distro: DistroId) {
        pauseFlags[distro] = true
    }

    fun resumeInstallation(distro: DistroId) {
        startSingleInstallation(distro)
    }

    fun retryInstallation(distro: DistroId) {
        startSingleInstallation(distro)
    }

    fun cancelInstallation(distro: DistroId) {
        pauseFlags[distro] = false
        activeJobs[distro]?.cancel()
        activeJobs.remove(distro)
        updateDistroState(distro) { state ->
            state.copy(
                stage = InstallStage.CANCELLED,
                statusMessage = "Installation cancelled",
                errorMessage = null,
                steps = markActiveStep(state.steps, InstallStepStatus.CANCELLED),
            )
        }
    }

    private suspend fun runInstallPipeline(distro: DistroId) {
        var extractionStarted = false
        var installCompleted = false
        try {
            // Storage check
            if (!storage.hasEnoughStorageFor(listOf(distro))) {
                val avail = StorageLayoutManager.formatBytes(storage.availableInternalBytes())
                throw IOException("Insufficient storage for ${distro.displayName}. Available: $avail, required: ~${distro.estimatedRequiredMb} MB.")
            }

            // Step 1a: Resolve authentic manifest
            updateStep(distro, InstallStepType.DOWNLOAD_ROOTFS, InstallStepStatus.IN_PROGRESS, "Resolving official ARM64 manifest...")
            val asset = manifestResolver.resolveLatestRootfs(distro)

            updateDistroState(distro) { state ->
                state.copy(
                    stage = InstallStage.DOWNLOADING,
                    sourceLabel = asset.sourceLabel,
                    resolvedUrl = asset.downloadUrl,
                    archiveFileName = asset.archiveFileName,
                    expectedSha256 = asset.expectedSha256,
                    statusMessage = "Downloading ${asset.archiveFileName}...",
                    progress = 0.05f,
                )
            }

            // Step 1b: Download tarball (reuses verified archive if already on disk)
            val partFile = storage.distroPartFile(distro, asset.archiveFileName)
            val archiveFile = storage.distroArchiveFile(distro, asset.archiveFileName)
            val downloadedFile = downloader.downloadWithResume(
                url = asset.downloadUrl,
                partFile = partFile,
                destFile = archiveFile,
                isPauseRequested = { pauseFlags[distro] == true },
                onProgress = { downloaded, total, speed ->
                    val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.2f
                    val dlStr = StorageLayoutManager.formatBytes(downloaded)
                    val totStr = if (total > 0L) StorageLayoutManager.formatBytes(total) else "Unknown"
                    val spdStr = if (speed > 0L) "${StorageLayoutManager.formatBytes(speed)}/s" else ""
                    updateDistroState(distro) { state ->
                        state.copy(
                            stage = InstallStage.DOWNLOADING,
                            progress = 0.05f + frac * 0.45f,
                            bytesDownloaded = downloaded,
                            totalBytes = total,
                            speedBytesPerSec = speed,
                            statusMessage = "Downloading $dlStr / $totStr $spdStr".trim(),
                        )
                    }
                    updateStep(distro, InstallStepType.DOWNLOAD_ROOTFS, InstallStepStatus.IN_PROGRESS, "$dlStr / $totStr")
                },
            )
            updateStep(distro, InstallStepType.DOWNLOAD_ROOTFS, InstallStepStatus.COMPLETED, asset.archiveFileName)

            // Step 2: Verify SHA-256 checksum
            updateDistroState(distro) { it.copy(stage = InstallStage.VERIFYING_SHA256, progress = 0.53f, statusMessage = "Verifying SHA-256 integrity...") }
            updateStep(distro, InstallStepType.VERIFY_SHA256, InstallStepStatus.IN_PROGRESS, "Computing SHA-256...")

            val (verified, actualSha) = Sha256Verifier.verifyFile(downloadedFile, asset.expectedSha256)
            if (!verified) {
                downloadedFile.delete()
                throw IOException("SHA-256 mismatch! Expected ${asset.expectedSha256.take(12)}..., got ${actualSha.take(12)}... Archive rejected.")
            }
            updateDistroState(distro) { it.copy(actualSha256 = actualSha, progress = 0.58f) }
            updateStep(distro, InstallStepType.VERIFY_SHA256, InstallStepStatus.COMPLETED, "SHA-256 verified")

            // Step 3: Clean any incomplete extraction dir for this distro only, then extract into isolated root
            updateDistroState(distro) {
                it.copy(
                    stage = InstallStage.EXTRACTING,
                    progress = 0.60f,
                    statusMessage = "Extracting ${distro.displayName} root filesystem...",
                )
            }
            updateStep(distro, InstallStepType.EXTRACT_FILESYSTEM, InstallStepStatus.IN_PROGRESS, "Unpacking ${asset.archiveFileName}...")

            extractionStarted = true
            val rootDir = storage.cleanDistroRootForInstall(distro)
            val entriesCount = extractor.extractArchive(downloadedFile, rootDir) { count, entryName ->
                updateDistroState(distro) { state ->
                    state.copy(
                        extractedEntries = count,
                        progress = (0.60f + (count.coerceAtMost(6000) / 6000f) * 0.22f).coerceAtMost(0.82f),
                        statusMessage = "Extracting ($count entries): ${entryName.takeLast(32)}",
                    )
                }
                updateStep(
                    distro,
                    InstallStepType.EXTRACT_FILESYSTEM,
                    InstallStepStatus.IN_PROGRESS,
                    "$count entries • ${entryName.takeLast(24)}",
                )
            }
            updateStep(distro, InstallStepType.EXTRACT_FILESYSTEM, InstallStepStatus.COMPLETED, "$entriesCount entries extracted")

            // Step 4: Configure PRoot
            updateDistroState(distro) { it.copy(stage = InstallStage.CONFIGURING, progress = 0.84f, statusMessage = "Configuring PRoot bindings...") }
            updateStep(distro, InstallStepType.CONFIGURE_PROOT, InstallStepStatus.IN_PROGRESS)
            val prootConfig = configurator.configureProot(distro)
            updateStep(distro, InstallStepType.CONFIGURE_PROOT, InstallStepStatus.COMPLETED, prootConfig.name)

            // Step 5: Configure Bash
            updateDistroState(distro) { it.copy(progress = 0.87f, statusMessage = "Configuring Bash shell...") }
            updateStep(distro, InstallStepType.CONFIGURE_BASH, InstallStepStatus.IN_PROGRESS)
            configurator.configureBash(distro)
            updateStep(distro, InstallStepType.CONFIGURE_BASH, InstallStepStatus.COMPLETED, ".bashrc & PS1 ready")

            // Step 6: Configure DNS
            updateDistroState(distro) { it.copy(progress = 0.90f, statusMessage = "Configuring DNS resolvers...") }
            updateStep(distro, InstallStepType.CONFIGURE_DNS, InstallStepStatus.IN_PROGRESS)
            configurator.configureDns(distro)
            updateStep(distro, InstallStepType.CONFIGURE_DNS, InstallStepStatus.COMPLETED, "1.1.1.1 / 8.8.8.8")

            // Step 7: Configure APT repositories
            updateDistroState(distro) { it.copy(progress = 0.93f, statusMessage = "Configuring APT repositories...") }
            updateStep(distro, InstallStepType.CONFIGURE_APT, InstallStepStatus.IN_PROGRESS)
            configurator.configureApt(distro)
            updateStep(distro, InstallStepType.CONFIGURE_APT, InstallStepStatus.COMPLETED, "sources.list configured")

            // Step 8: Verify Linux environment
            updateDistroState(distro) { it.copy(stage = InstallStage.VERIFYING_ENVIRONMENT, progress = 0.96f, statusMessage = "Verifying Linux environment...") }
            updateStep(distro, InstallStepType.VERIFY_ENVIRONMENT, InstallStepStatus.IN_PROGRESS)
            val verificationSummary = configurator.verifyLinuxEnvironment(distro)
            updateStep(distro, InstallStepType.VERIFY_ENVIRONMENT, InstallStepStatus.COMPLETED, verificationSummary)

            // Step 9: Persist DB metadata & index real dpkg packages
            updateStep(distro, InstallStepType.COMPLETE_INSTALLATION, InstallStepStatus.IN_PROGRESS)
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
                    sourceUrl = asset.downloadUrl,
                    sha256 = actualSha,
                    installedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            installCompleted = true

            updateStep(distro, InstallStepType.COMPLETE_INSTALLATION, InstallStepStatus.COMPLETED, "${StorageLayoutManager.formatBytes(sizeBytes)} ready")
            updateDistroState(distro) { state ->
                state.copy(
                    stage = InstallStage.COMPLETED,
                    progress = 1f,
                    statusMessage = "${distro.displayName} installed (${StorageLayoutManager.formatBytes(sizeBytes)})",
                    errorMessage = null,
                )
            }
        } catch (_: DownloadPausedException) {
            updateDistroState(distro) { state ->
                state.copy(
                    stage = InstallStage.PAUSED,
                    statusMessage = "Download paused — tap Resume to continue",
                    errorMessage = null,
                )
            }
        } catch (ce: CancellationException) {
            if (extractionStarted && !installCompleted) {
                storage.deleteDistroExtractionDirOnly(distro)
            }
            throw ce
        } catch (e: Exception) {
            if (extractionStarted && !installCompleted) {
                // Clean up only the incomplete rootfs for this distro while keeping verified archive for retry
                storage.deleteDistroExtractionDirOnly(distro)
            }
            val msg = e.message ?: "Installation failed"
            updateDistroState(distro) { state ->
                state.copy(
                    stage = InstallStage.FAILED,
                    statusMessage = "Failed: $msg",
                    errorMessage = msg,
                    steps = markActiveStep(state.steps, InstallStepStatus.FAILED, msg),
                )
            }
        }
    }

    private fun updateDistroState(
        distro: DistroId,
        transform: (DistroInstallProgress) -> DistroInstallProgress,
    ) {
        _installStates.update { map ->
            val current = map[distro] ?: DistroInstallProgress(distro)
            map + (distro to transform(current))
        }
    }

    private fun updateStep(
        distro: DistroId,
        stepType: InstallStepType,
        status: InstallStepStatus,
        detail: String = "",
    ) {
        updateDistroState(distro) { state ->
            val updatedSteps = state.steps.map { item ->
                if (item.step == stepType) {
                    item.copy(status = status, detail = detail.ifBlank { item.detail })
                } else {
                    item
                }
            }
            state.copy(steps = updatedSteps)
        }
    }

    private fun markActiveStep(
        steps: List<InstallStepProgress>,
        newStatus: InstallStepStatus,
        detail: String = "",
    ): List<InstallStepProgress> = steps.map { item ->
        if (item.status == InstallStepStatus.IN_PROGRESS) {
            item.copy(status = newStatus, detail = detail.ifBlank { item.detail })
        } else {
            item
        }
    }

    companion object {
        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
