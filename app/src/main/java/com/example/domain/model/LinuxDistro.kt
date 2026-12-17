package com.example.domain.model

enum class DistroId(
    val id: String,
    val displayName: String,
    val version: String,
    val architecture: String,
    val packageManager: String,
    val description: String,
    val estimatedDownloadMb: Int,
    val estimatedRequiredMb: Int,
    val hostname: String,
) {
    UBUNTU(
        id = "ubuntu",
        displayName = "Ubuntu",
        version = "24.04 LTS",
        architecture = "ARM64",
        packageManager = "APT",
        description = "A powerful Linux environment for general use and development.",
        estimatedDownloadMb = 36,
        estimatedRequiredMb = 350,
        hostname = "ubuntu-arm64",
    ),
    KALI(
        id = "kali",
        displayName = "Kali Linux",
        version = "Rolling",
        architecture = "ARM64",
        packageManager = "APT",
        description = "A Debian-based Linux distribution focused on security testing and learning.",
        estimatedDownloadMb = 145,
        estimatedRequiredMb = 650,
        hostname = "kali-arm64",
    );

    companion object {
        fun fromId(id: String): DistroId = entries.firstOrNull { it.id == id } ?: UBUNTU
    }
}

/**
 * Authentic upstream manifest endpoints for ARM64 rootfs discovery and SHA-256 verification.
 * Exact tarball URLs and SHA-256 digests are fetched and parsed live from these official
 * manifests at install time — never hardcoded or fabricated.
 */
object DistroManifestCatalog {

    data class ManifestEndpoint(
        val label: String,
        val manifestUrl: String,
        val baseDownloadUrl: String,
        val kind: ManifestKind,
    )

    enum class ManifestKind {
        SHA256SUMS,
        PROOT_DISTRO_SH,
    }

    fun endpointsFor(distro: DistroId): List<ManifestEndpoint> = when (distro) {
        DistroId.UBUNTU -> listOf(
            ManifestEndpoint(
                label = "Ubuntu Official CDImage (24.04 LTS)",
                manifestUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/SHA256SUMS",
                baseDownloadUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/",
                kind = ManifestKind.SHA256SUMS,
            ),
            ManifestEndpoint(
                label = "Canonical Partner OCI (Noble ARM64)",
                manifestUrl = "https://partner-images.canonical.com/oci/noble/current/SHA256SUMS",
                baseDownloadUrl = "https://partner-images.canonical.com/oci/noble/current/",
                kind = ManifestKind.SHA256SUMS,
            ),
            ManifestEndpoint(
                label = "GitHub Fallback (termux/proot-distro)",
                manifestUrl = "https://raw.githubusercontent.com/termux/proot-distro/master/distro-plugins/ubuntu.sh",
                baseDownloadUrl = "",
                kind = ManifestKind.PROOT_DISTRO_SH,
            ),
        )

        DistroId.KALI -> listOf(
            ManifestEndpoint(
                label = "Kali Official NetHunter RootFS (ARM64)",
                manifestUrl = "https://kali.download/nethunter-images/current/rootfs/SHA256SUMS",
                baseDownloadUrl = "https://kali.download/nethunter-images/current/rootfs/",
                kind = ManifestKind.SHA256SUMS,
            ),
            ManifestEndpoint(
                label = "Kali Official Mirror (cdimage.kali.org)",
                manifestUrl = "https://cdimage.kali.org/nethunter-images/current/rootfs/SHA256SUMS",
                baseDownloadUrl = "https://cdimage.kali.org/nethunter-images/current/rootfs/",
                kind = ManifestKind.SHA256SUMS,
            ),
        )
    }

    fun defaultSourcesListContent(distro: DistroId): String = when (distro) {
        DistroId.UBUNTU -> """
            # Ubuntu 24.04 LTS (Noble Numbat) ARM64 Repositories
            deb http://ports.ubuntu.com/ubuntu-ports/ noble main restricted universe multiverse
            deb http://ports.ubuntu.com/ubuntu-ports/ noble-updates main restricted universe multiverse
            deb http://ports.ubuntu.com/ubuntu-ports/ noble-security main restricted universe multiverse
            deb http://ports.ubuntu.com/ubuntu-ports/ noble-backports main restricted universe multiverse
        """.trimIndent() + "\n"

        DistroId.KALI -> """
            # Kali Linux Rolling ARM64 Repositories
            deb http://http.kali.org/kali kali-rolling main contrib non-free non-free-firmware
        """.trimIndent() + "\n"
    }
}
