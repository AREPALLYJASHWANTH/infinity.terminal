package com.example.domain.model

enum class InstallStepType(val title: String) {
    DOWNLOAD_ROOTFS("Download root filesystem"),
    VERIFY_SHA256("Verify SHA-256 checksum"),
    EXTRACT_FILESYSTEM("Extract filesystem"),
    CONFIGURE_PROOT("Configure PRoot"),
    CONFIGURE_BASH("Configure Bash"),
    CONFIGURE_DNS("Configure DNS"),
    CONFIGURE_APT("Configure APT repositories"),
    VERIFY_ENVIRONMENT("Verify Linux environment"),
    COMPLETE_INSTALLATION("Complete installation"),
}

enum class InstallStepStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class InstallStepProgress(
    val step: InstallStepType,
    val status: InstallStepStatus = InstallStepStatus.PENDING,
    val detail: String = "",
)

enum class InstallStage {
    IDLE,
    RESOLVING_MANIFEST,
    DOWNLOADING,
    PAUSED,
    VERIFYING_SHA256,
    EXTRACTING,
    CONFIGURING,
    VERIFYING_ENVIRONMENT,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class DistroInstallProgress(
    val distro: DistroId,
    val stage: InstallStage = InstallStage.IDLE,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val extractedEntries: Int = 0,
    val sourceLabel: String = "",
    val resolvedUrl: String = "",
    val archiveFileName: String = "",
    val expectedSha256: String = "",
    val actualSha256: String = "",
    val statusMessage: String = "Queued",
    val errorMessage: String? = null,
    val steps: List<InstallStepProgress> = defaultSteps(),
) {
    val isActive: Boolean
        get() = stage in setOf(
            InstallStage.RESOLVING_MANIFEST,
            InstallStage.DOWNLOADING,
            InstallStage.VERIFYING_SHA256,
            InstallStage.EXTRACTING,
            InstallStage.CONFIGURING,
            InstallStage.VERIFYING_ENVIRONMENT,
        )

    val canPause: Boolean get() = stage == InstallStage.DOWNLOADING
    val canResume: Boolean get() = stage == InstallStage.PAUSED
    val canCancel: Boolean get() = isActive || stage == InstallStage.PAUSED
    val canRetry: Boolean get() = stage == InstallStage.FAILED || stage == InstallStage.CANCELLED

    companion object {
        fun defaultSteps(): List<InstallStepProgress> =
            InstallStepType.entries.map { InstallStepProgress(it, InstallStepStatus.PENDING) }
    }
}
