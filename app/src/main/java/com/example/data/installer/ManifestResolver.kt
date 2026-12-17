package com.example.data.installer

import com.example.domain.model.DistroId
import com.example.domain.model.DistroManifestCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class ResolvedRootfsAsset(
    val distro: DistroId,
    val sourceLabel: String,
    val downloadUrl: String,
    val archiveFileName: String,
    val expectedSha256: String,
)

class ManifestResolver(private val client: OkHttpClient) {

    suspend fun resolveLatestRootfs(distro: DistroId): ResolvedRootfsAsset = withContext(Dispatchers.IO) {
        val endpoints = DistroManifestCatalog.endpointsFor(distro)
        val errors = mutableListOf<String>()

        for (endpoint in endpoints) {
            try {
                val request = Request.Builder()
                    .url(endpoint.manifestUrl)
                    .header("User-Agent", "InfinityTerminal/1.0 (Android ARM64)")
                    .build()

                val bodyText = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} from ${endpoint.manifestUrl}")
                    }
                    response.body?.string() ?: throw IOException("Empty manifest body")
                }

                val parsed = when (endpoint.kind) {
                    DistroManifestCatalog.ManifestKind.SHA256SUMS ->
                        parseSha256Sums(distro, endpoint, bodyText)
                    DistroManifestCatalog.ManifestKind.PROOT_DISTRO_SH ->
                        parseProotDistroPlugin(distro, endpoint, bodyText)
                }

                if (parsed != null) return@withContext parsed
                errors.add("${endpoint.label}: matching ARM64 rootfs entry not found in manifest")
            } catch (e: Exception) {
                errors.add("${endpoint.label}: ${e.message ?: "network error"}")
            }
        }

        throw IOException(
            "Unable to resolve verified ${distro.displayName} ARM64 manifest:\n" +
                errors.joinToString("\n"),
        )
    }

    internal fun parseSha256Sums(
        distro: DistroId,
        endpoint: DistroManifestCatalog.ManifestEndpoint,
        content: String,
    ): ResolvedRootfsAsset? {
        val lineRegex = Regex("""^([a-fA-F0-9]{64})\s+[* ]?(.+)$""")
        val candidates = content.lineSequence()
            .mapNotNull { line ->
                val match = lineRegex.matchEntire(line.trim()) ?: return@mapNotNull null
                val sha = match.groupValues[1].lowercase()
                val fileName = match.groupValues[2].trim().removePrefix("./")
                sha to fileName
            }
            .toList()

        val selected = when (distro) {
            DistroId.UBUNTU -> {
                candidates.firstOrNull { (_, name) ->
                    Regex("""^ubuntu-base-24\.04(?:\.\d+)?-base-arm64\.tar\.gz$""").matches(name)
                } ?: candidates.firstOrNull { (_, name) ->
                    Regex("""^ubuntu-noble-oci-arm64-root\.tar\.gz$""").matches(name)
                }
            }

            DistroId.KALI -> {
                candidates.firstOrNull { (_, name) ->
                    name == "kali-nethunter-rootfs-minimal-arm64.tar.xz"
                } ?: candidates.firstOrNull { (_, name) ->
                    name == "kalifs-arm64-minimal.tar.xz"
                } ?: candidates.firstOrNull { (_, name) ->
                    name == "kali-nethunter-rootfs-nano-arm64.tar.xz"
                } ?: candidates.firstOrNull { (_, name) ->
                    name.contains("arm64") && (name.endsWith(".tar.xz") || name.endsWith(".tar.gz")) && name.contains("minimal")
                }
            }
        } ?: return null

        val (sha256, fileName) = selected
        val fullUrl = endpoint.baseDownloadUrl.trimEnd('/') + "/" + fileName.trimStart('/')
        return ResolvedRootfsAsset(
            distro = distro,
            sourceLabel = endpoint.label,
            downloadUrl = fullUrl,
            archiveFileName = fileName.substringAfterLast('/'),
            expectedSha256 = sha256,
        )
    }

    internal fun parseProotDistroPlugin(
        distro: DistroId,
        endpoint: DistroManifestCatalog.ManifestEndpoint,
        scriptContent: String,
    ): ResolvedRootfsAsset? {
        val urlRegex = Regex("""TARBALL_URL\['aarch64'\]\s*=\s*["']([^"']+)["']""")
        val shaRegex = Regex("""TARBALL_SHA256\['aarch64'\]\s*=\s*["']([a-fA-F0-9]{64})["']""")

        val url = urlRegex.find(scriptContent)?.groupValues?.get(1)?.trim() ?: return null
        val sha = shaRegex.find(scriptContent)?.groupValues?.get(1)?.trim()?.lowercase() ?: return null
        if (!url.startsWith("https://")) return null

        return ResolvedRootfsAsset(
            distro = distro,
            sourceLabel = endpoint.label,
            downloadUrl = url,
            archiveFileName = url.substringAfterLast('/').ifBlank { "${distro.id}-arm64-rootfs.tar.xz" },
            expectedSha256 = sha,
        )
    }
}
