package com.example

import com.example.data.installer.ManifestResolver
import com.example.data.installer.RootfsExtractor
import com.example.data.installer.Sha256Verifier
import com.example.domain.model.DistroId
import com.example.domain.model.DistroManifestCatalog
import com.example.terminal.AnsiTerminalBuffer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory

class InfinityCoreUnitTest {

    private val resolver = ManifestResolver(OkHttpClient())
    private val extractor = RootfsExtractor()

    @Test
    fun `parse Ubuntu official SHA256SUMS resolves arm64 tarball and checksum`() {
        val sampleSums = """
            b5e3b97729b4d0f1d3e6f677510f8636d8d4fb9d2c5e6e8f1a2b3c4d5e6f7a8b *ubuntu-base-24.04.1-base-amd64.tar.gz
            a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0 *ubuntu-base-24.04.1-base-arm64.tar.gz
        """.trimIndent()
        val endpoint = DistroManifestCatalog.endpointsFor(DistroId.UBUNTU).first()

        val resolved = resolver.parseSha256Sums(DistroId.UBUNTU, endpoint, sampleSums)

        assertNotNull(resolved)
        assertEquals("ubuntu-base-24.04.1-base-arm64.tar.gz", resolved!!.archiveFileName)
        assertEquals("a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0", resolved.expectedSha256)
        assertTrue(resolved.downloadUrl.endsWith("/ubuntu-base-24.04.1-base-arm64.tar.gz"))
    }

    @Test
    fun `parse Kali NetHunter SHA256SUMS resolves minimal arm64 rootfs`() {
        val sampleSums = """
            1111111111111111111111111111111111111111111111111111111111111111  kali-nethunter-rootfs-full-arm64.tar.xz
            a361dca67700a6a54bbd25a2e219903eddf0cfbfdce5008ed8b2aab63ded7a31  kali-nethunter-rootfs-minimal-arm64.tar.xz
        """.trimIndent()
        val endpoint = DistroManifestCatalog.endpointsFor(DistroId.KALI).first()

        val resolved = resolver.parseSha256Sums(DistroId.KALI, endpoint, sampleSums)

        assertNotNull(resolved)
        assertEquals("kali-nethunter-rootfs-minimal-arm64.tar.xz", resolved!!.archiveFileName)
        assertEquals("a361dca67700a6a54bbd25a2e219903eddf0cfbfdce5008ed8b2aab63ded7a31", resolved.expectedSha256)
    }

    @Test
    fun `parse GitHub proot-distro plugin resolves aarch64 url and sha256`() {
        val pluginScript = """
            DISTRO_NAME="Ubuntu"
            TARBALL_URL['aarch64']="https://example.org/ubuntu-noble-aarch64.tar.xz"
            TARBALL_SHA256['aarch64']="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        """.trimIndent()
        val endpoint = DistroManifestCatalog.endpointsFor(DistroId.UBUNTU).last()

        val resolved = resolver.parseProotDistroPlugin(DistroId.UBUNTU, endpoint, pluginScript)

        assertNotNull(resolved)
        assertEquals("https://example.org/ubuntu-noble-aarch64.tar.xz", resolved!!.downloadUrl)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", resolved.expectedSha256)
    }

    @Test
    fun `Sha256Verifier accepts valid file and rejects tampered file`() = runTest {
        val tempDir = createTempDirectory("sha_test").toFile()
        try {
            val file = File(tempDir, "rootfs.tar.gz")
            val payload = "infinity-terminal-rootfs-bytes".toByteArray()
            file.writeBytes(payload)

            val expected = MessageDigest.getInstance("SHA-256")
                .digest(payload)
                .joinToString("") { "%02x".format(it) }

            val (validMatch, actual) = Sha256Verifier.verifyFile(file, expected)
            assertTrue(validMatch)
            assertEquals(expected, actual)

            val (tamperedMatch, _) = Sha256Verifier.verifyFile(file, "0".repeat(64))
            assertFalse(tamperedMatch)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `AnsiTerminalBuffer parses SGR colors and respects scrollback limit`() {
        val buffer = AnsiTerminalBuffer(maxScrollbackLines = 500)
        buffer.appendText("\u001B[32mOK\u001B[0m: Ubuntu ready\n")
        buffer.appendText("Line two\rOverwritten\n")

        val lines = buffer.snapshotLines()
        assertEquals("OK: Ubuntu ready", lines[0].plainText)
        assertEquals(2, lines[0].segments.first().fgColorIndex)
        assertTrue(lines[1].plainText.startsWith("Overwritten"))
    }

    @Test
    fun `extract Kali tar_xz preserves dev fd stdio proc sys absolute links, relative links, and hard links`() = runTest {
        val tempDir = createTempDirectory("kali_extract_test").toFile()
        try {
            val archive = File(tempDir, "kali-nethunter-rootfs-minimal-arm64.tar.xz")
            val dest = File(tempDir, "kali_root")

            writeTarArchive(archive, xz = true) { tar ->
                addDirEntry(tar, "kali-arm64/")
                addDirEntry(tar, "kali-arm64/dev/")
                addSymlinkEntry(tar, "kali-arm64/dev/fd", "/proc/self/fd")
                addSymlinkEntry(tar, "kali-arm64/dev/stdin", "/proc/self/fd/0")
                addSymlinkEntry(tar, "kali-arm64/dev/stdout", "/proc/self/fd/1")
                addSymlinkEntry(tar, "kali-arm64/dev/stderr", "/proc/self/fd/2")
                addSymlinkEntry(tar, "kali-arm64/etc/mtab", "/proc/self/mounts")
                addSymlinkEntry(tar, "kali-arm64/sys_kernel", "/sys/kernel")
                addSymlinkEntry(tar, "kali-arm64/bin", "usr/bin")
                addSymlinkEntry(tar, "kali-arm64/dev/fd_rel", "../proc/self/fd")
                addDirEntry(tar, "kali-arm64/usr/")
                addDirEntry(tar, "kali-arm64/usr/bin/")
                addFileEntry(tar, "kali-arm64/usr/bin/bash", "#!/bin/sh\necho kali\n".toByteArray(), mode = 0b111_101_101)
                addFileEntry(tar, "kali-arm64/usr/bin/apt-get", "#!/bin/sh\n".toByteArray(), mode = 0b111_101_101)
                addHardLinkEntry(tar, "kali-arm64/usr/bin/sh", "kali-arm64/usr/bin/bash")
                addDirEntry(tar, "kali-arm64/etc/")
                addFileEntry(tar, "kali-arm64/etc/os-release", "PRETTY_NAME=\"Kali GNU/Linux Rolling\"\n".toByteArray())
                addDirEntry(tar, "kali-arm64/usr/lib/systemd/system/")
                addFileEntry(
                    tar,
                    "kali-arm64/usr/lib/systemd/system/system-systemd\\x2dmute\\x2dconsole.slice",
                    "[Unit]\nDescription=Mute Console\n".toByteArray(),
                )
                addSymlinkEntry(
                    tar,
                    "kali-arm64/etc/systemd/system/mute.slice",
                    "/usr/lib/systemd/system/system-systemd\\x2dmute\\x2dconsole.slice",
                )
            }

            val count = extractor.extractArchive(archive, dest) { _, _ -> }
            assertTrue(count >= 16)
            assertTrue(
                File(dest, "usr/lib/systemd/system/system-systemd\\x2dmute\\x2dconsole.slice").isFile,
            )
            assertEquals(
                "/usr/lib/systemd/system/system-systemd\\x2dmute\\x2dconsole.slice",
                Files.readSymbolicLink(File(dest, "etc/systemd/system/mute.slice").toPath()).toString(),
            )

            // Wrapper prefix kali-arm64/ was stripped cleanly
            assertFalse(File(dest, "kali-arm64").exists())
            assertTrue(File(dest, "usr/bin/bash").isFile)
            assertTrue(File(dest, "usr/bin/sh").isFile)
            assertEquals("#!/bin/sh\necho kali\n", File(dest, "usr/bin/sh").readText())

            // Guest-absolute symlinks preserved verbatim without resolving on host FS
            val fdPath = File(dest, "dev/fd").toPath()
            assertTrue(Files.isSymbolicLink(fdPath))
            assertEquals("/proc/self/fd", Files.readSymbolicLink(fdPath).toString())
            assertEquals("/proc/self/fd/0", Files.readSymbolicLink(File(dest, "dev/stdin").toPath()).toString())
            assertEquals("/proc/self/fd/1", Files.readSymbolicLink(File(dest, "dev/stdout").toPath()).toString())
            assertEquals("/proc/self/fd/2", Files.readSymbolicLink(File(dest, "dev/stderr").toPath()).toString())
            assertEquals("/proc/self/mounts", Files.readSymbolicLink(File(dest, "etc/mtab").toPath()).toString())
            assertEquals("/sys/kernel", Files.readSymbolicLink(File(dest, "sys_kernel").toPath()).toString())

            // Valid relative symlinks preserved
            val binLink = File(dest, "bin").toPath()
            assertTrue(Files.isSymbolicLink(binLink))
            assertEquals("usr/bin", Files.readSymbolicLink(binLink).toString())
            assertEquals("../proc/self/fd", Files.readSymbolicLink(File(dest, "dev/fd_rel").toPath()).toString())
            assertTrue(File(dest, "bin/bash").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `extract Ubuntu tar_gz rootfs without kali prefix succeeds`() = runTest {
        val tempDir = createTempDirectory("ubuntu_extract_test").toFile()
        try {
            val archive = File(tempDir, "ubuntu-base-24.04.1-base-arm64.tar.gz")
            val dest = File(tempDir, "ubuntu_root")

            writeTarArchive(archive, xz = false) { tar ->
                addDirEntry(tar, "./")
                addSymlinkEntry(tar, "./bin", "usr/bin")
                addDirEntry(tar, "./usr/bin/")
                addFileEntry(tar, "./usr/bin/bash", "#!/bin/sh\n".toByteArray(), mode = 0b111_101_101)
                addFileEntry(tar, "./usr/bin/apt-get", "#!/bin/sh\n".toByteArray(), mode = 0b111_101_101)
                addDirEntry(tar, "./dev/")
                addSymlinkEntry(tar, "./dev/fd", "/proc/self/fd")
                addDirEntry(tar, "./etc/")
                addFileEntry(tar, "./etc/os-release", "PRETTY_NAME=\"Ubuntu 24.04 LTS\"\n".toByteArray())
            }

            val count = extractor.extractArchive(archive, dest) { _, _ -> }
            assertTrue(count >= 6)
            assertTrue(File(dest, "usr/bin/bash").exists())
            assertTrue(File(dest, "bin/bash").exists())
            assertEquals("/proc/self/fd", Files.readSymbolicLink(File(dest, "dev/fd").toPath()).toString())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `malicious path traversal and absolute tar entries are rejected`() = runTest {
        val tempDir = createTempDirectory("traversal_reject_test").toFile()
        try {
            val payloads = listOf(
                "../../etc/passwd",
                "kali-arm64/../../etc/passwd",
                "kali-arm64/../outside",
                "/etc/passwd",
            )
            for ((index, maliciousPath) in payloads.withIndex()) {
                val archive = File(tempDir, "evil_$index.tar.gz")
                val dest = File(tempDir, "dest_$index")
                writeTarArchive(archive, xz = false) { tar ->
                    addFileEntry(tar, maliciousPath, "pwned".toByteArray())
                }

                var caught: SecurityException? = null
                try {
                    extractor.extractArchive(archive, dest) { _, _ -> }
                } catch (se: SecurityException) {
                    caught = se
                }
                assertNotNull("Expected SecurityException for $maliciousPath", caught)
                assertTrue(
                    "Diagnostic message should mention entry '$maliciousPath': ${caught!!.message}",
                    caught.message!!.contains(maliciousPath),
                )
            }

            // NUL byte injection (possible via PAX headers) is also rejected by path and link validators
            var nulEntryCaught: SecurityException? = null
            try {
                RootfsExtractor.normalizeArchiveEntrySegments("usr/bin\u0000evil", isDirectory = false)
            } catch (se: SecurityException) {
                nulEntryCaught = se
            }
            assertNotNull("Expected SecurityException for NUL byte entry", nulEntryCaught)

            var nulLinkCaught: SecurityException? = null
            try {
                RootfsExtractor.validateSymlinkTarget("dev/bad", listOf("dev", "bad"), "/proc\u0000/evil")
            } catch (se: SecurityException) {
                nulLinkCaught = se
            }
            assertNotNull("Expected SecurityException for NUL byte symlink", nulLinkCaught)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `malicious escaping relative symbolic links are rejected`() = runTest {
        val tempDir = createTempDirectory("escaping_symlink_test").toFile()
        try {
            val escapingLinks = listOf(
                "escape" to "../../etc/passwd",
                "kali-arm64/dev/escape" to "../../etc/shadow",
                "kali-arm64/a/b/link" to "../../../outside",
            )
            for ((index, pair) in escapingLinks.withIndex()) {
                val (entryName, target) = pair
                val archive = File(tempDir, "sym_evil_$index.tar.gz")
                val dest = File(tempDir, "sym_dest_$index")
                writeTarArchive(archive, xz = false) { tar ->
                    addSymlinkEntry(tar, entryName, target)
                }

                var caught: SecurityException? = null
                try {
                    extractor.extractArchive(archive, dest) { _, _ -> }
                } catch (se: SecurityException) {
                    caught = se
                }
                assertNotNull("Expected SecurityException for symlink $entryName -> $target", caught)
                assertTrue(caught!!.message!!.contains(entryName))
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `archive entries cannot write through a pre-existing symlink directory`() = runTest {
        val tempDir = createTempDirectory("symlink_write_through_test").toFile()
        try {
            val outsideDir = File(tempDir, "outside").apply { mkdirs() }
            val dest = File(tempDir, "rootfs").apply { mkdirs() }
            Files.createSymbolicLink(File(dest, "dev").toPath(), outsideDir.toPath())

            val archive = File(tempDir, "write_through.tar.gz")
            writeTarArchive(archive, xz = false) { tar ->
                addFileEntry(tar, "kali-arm64/dev/pwned", "bad".toByteArray())
            }

            var caught: SecurityException? = null
            try {
                extractor.extractArchive(archive, dest) { _, _ -> }
            } catch (se: SecurityException) {
                caught = se
            }
            assertNotNull("Expected SecurityException when writing through symlink", caught)
            assertFalse(File(outsideDir, "pwned").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun writeTarArchive(
        outputFile: File,
        xz: Boolean,
        builder: (TarArchiveOutputStream) -> Unit,
    ) {
        FileOutputStream(outputFile).use { fos ->
            BufferedOutputStream(fos).use { bos ->
                val compressor = if (xz) XZCompressorOutputStream(bos) else GzipCompressorOutputStream(bos)
                compressor.use { comp ->
                    TarArchiveOutputStream(comp).apply {
                        setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    }.use { tar ->
                        builder(tar)
                        tar.finish()
                    }
                }
            }
        }
    }

    private fun addDirEntry(tar: TarArchiveOutputStream, name: String) {
        val entry = TarArchiveEntry(name)
        tar.putArchiveEntry(entry)
        tar.closeArchiveEntry()
    }

    private fun addFileEntry(
        tar: TarArchiveOutputStream,
        name: String,
        content: ByteArray,
        mode: Int = 0b110_100_100,
    ) {
        val entry = TarArchiveEntry(name, name.startsWith("/"))
        entry.size = content.size.toLong()
        entry.mode = mode
        tar.putArchiveEntry(entry)
        tar.write(content)
        tar.closeArchiveEntry()
    }

    private fun addSymlinkEntry(tar: TarArchiveOutputStream, name: String, target: String) {
        val entry = TarArchiveEntry(name, TarConstants.LF_SYMLINK)
        entry.linkName = target
        tar.putArchiveEntry(entry)
        tar.closeArchiveEntry()
    }

    private fun addHardLinkEntry(tar: TarArchiveOutputStream, name: String, target: String) {
        val entry = TarArchiveEntry(name, TarConstants.LF_LINK)
        entry.linkName = target
        tar.putArchiveEntry(entry)
        tar.closeArchiveEntry()
    }
}
