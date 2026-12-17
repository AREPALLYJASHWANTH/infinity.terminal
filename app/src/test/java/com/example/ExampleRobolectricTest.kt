package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.installer.DistroInstallerEngine
import com.example.data.installer.LinuxEnvironmentConfigurator
import com.example.data.local.db.AppDatabase
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.local.db.PackageCacheEntity
import com.example.data.preferences.AppSettings
import com.example.data.storage.LinuxFileEntry
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.domain.model.DistroInstallProgress
import com.example.domain.model.InstallStage
import com.example.domain.model.InstallStepProgress
import com.example.domain.model.InstallStepStatus
import com.example.domain.model.InstallStepType
import com.example.terminal.PtySessionController
import com.example.terminal.TerminalSessionUiState
import com.example.ui.screens.ChooseDistroScreen
import com.example.ui.screens.DistributionsScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InstallingLinuxScreen
import com.example.ui.screens.PackageManagerScreen
import com.example.ui.screens.SessionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.InfinityTerminalTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Infinity Terminal", appName)
    }

    @Test
    fun `ChooseDistroScreen allows selecting Ubuntu alone, Kali alone, or both without Coming Soon`() {
        var selected by mutableStateOf(emptySet<DistroId>())
        var skipped = false
        var installedClickCount = 0

        composeRule.setContent {
            InfinityTerminalTheme {
                ChooseDistroScreen(
                    selectedDistros = selected,
                    installedDistros = emptySet(),
                    availableStorageBytes = 8L * 1024L * 1024L * 1024L,
                    onToggleDistro = { distro ->
                        selected = if (distro in selected) selected - distro else selected + distro
                    },
                    onInstallSelected = { installedClickCount++ },
                    onSkipForNow = { skipped = true },
                )
            }
        }

        composeRule.waitForIdle()

        // Initially disabled when 0 selected, no "Coming Soon" anywhere
        composeRule.onNodeWithTag("install_selected_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Coming Soon", substring = true).assertDoesNotExist()

        // Select Ubuntu only
        composeRule.onNodeWithTag("distro_card_ubuntu").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("install_selected_button")
            .performScrollTo()
            .assertIsEnabled()
            .assertTextContains("Install Selected (1)")

        // Select Kali as well -> both selected
        composeRule.onNodeWithTag("distro_card_kali").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("install_selected_button")
            .performScrollTo()
            .assertIsEnabled()
            .assertTextContains("Install Selected (2)")

        // Deselect Ubuntu -> Kali only
        composeRule.onNodeWithTag("distro_card_ubuntu").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("install_selected_button")
            .performScrollTo()
            .assertIsEnabled()
            .assertTextContains("Install Selected (1)")

        // Skip for Now works
        composeRule.onNodeWithTag("skip_for_now_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(skipped)
    }

    @Test
    fun `Ubuntu and Kali filesystems remain isolated and uninstalling one preserves the other`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        val configurator = LinuxEnvironmentConfigurator(storage)

        // Prepare Ubuntu and Kali isolated rootfs directories
        val ubuntuRoot = storage.distroRootDir(DistroId.UBUNTU)
        val kaliRoot = storage.distroRootDir(DistroId.KALI)
        File(ubuntuRoot, "bin").mkdirs()
        File(ubuntuRoot, "usr/bin").mkdirs()
        File(ubuntuRoot, "bin/bash").writeText("#!/bin/sh")
        File(ubuntuRoot, "usr/bin/apt-get").writeText("#!/bin/sh")
        File(ubuntuRoot, "var/lib/dpkg").apply { mkdirs() }
        File(ubuntuRoot, "var/lib/dpkg/status").writeText(
            """
            Package: bash
            Status: install ok installed
            Architecture: arm64
            Version: 5.2.21-2ubuntu4
            Description: GNU Bourne Again SHell
            """.trimIndent() + "\n",
        )

        File(kaliRoot, "bin").mkdirs()
        File(kaliRoot, "usr/bin").mkdirs()
        File(kaliRoot, "bin/bash").writeText("#!/bin/sh")
        File(kaliRoot, "usr/bin/apt-get").writeText("#!/bin/sh")

        configurator.configureProot(DistroId.UBUNTU)
        configurator.configureBash(DistroId.UBUNTU)
        configurator.configureDns(DistroId.UBUNTU)
        configurator.configureApt(DistroId.UBUNTU)

        configurator.configureProot(DistroId.KALI)
        configurator.configureBash(DistroId.KALI)
        configurator.configureDns(DistroId.KALI)
        configurator.configureApt(DistroId.KALI)

        val ubuntuPkgs = configurator.parseInstalledDpkgPackages(DistroId.UBUNTU)
        assertEquals(1, ubuntuPkgs.size)
        assertEquals("bash", ubuntuPkgs.first().packageName)

        assertTrue(File(ubuntuRoot, "etc/apt/sources.list").readText().contains("ports.ubuntu.com"))
        assertTrue(File(kaliRoot, "etc/apt/sources.list").readText().contains("http.kali.org"))

        // Uninstall Ubuntu only; Kali must remain intact
        storage.deleteDistroEnvironmentOnly(DistroId.UBUNTU)
        assertFalse(File(ubuntuRoot, "bin/bash").exists())
        assertTrue(File(kaliRoot, "bin/bash").exists())
        assertTrue(File(kaliRoot, "etc/apt/sources.list").exists())
    }

    @Test
    fun `Settings About dialog displays Developer Information and opens external URLs`() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        composeRule.setContent {
            InfinityTerminalTheme {
                SettingsScreen(
                    settings = AppSettings(),
                    environments = emptyMap(),
                    onSetDarkTheme = {},
                    onSetFontSize = {},
                    onSetFontFamily = {},
                    onSetColorScheme = {},
                    onSetScrollback = {},
                    onSetKeepSessions = {},
                    onSetExtraKeyboard = {},
                    onSetBellSound = {},
                    onOpenDistroManagement = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("about_infinity_card").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Developer Information").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AREPALLY JASHWANTH").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dev_link_telegram").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dev_link_youtube").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dev_link_github").performScrollTo().assertIsDisplayed()

        val shadowApp = shadowOf(app)

        composeRule.onNodeWithTag("dev_link_telegram").performScrollTo().performClick()
        composeRule.waitForIdle()
        val tgIntent = shadowApp.nextStartedActivity
        assertNotNull(tgIntent)
        assertEquals(Intent.ACTION_VIEW, tgIntent.action)
        assertEquals("https://t.me/Infinitycodesfree", tgIntent.dataString)

        composeRule.onNodeWithTag("dev_link_youtube").performScrollTo().performClick()
        composeRule.waitForIdle()
        val ytIntent = shadowApp.nextStartedActivity
        assertNotNull(ytIntent)
        assertEquals(Intent.ACTION_VIEW, ytIntent.action)
        assertEquals("https://www.youtube.com/@InfinityCodeLabOfficial", ytIntent.dataString)

        composeRule.onNodeWithTag("dev_link_github").performScrollTo().performClick()
        composeRule.waitForIdle()
        val ghIntent = shadowApp.nextStartedActivity
        assertNotNull(ghIntent)
        assertEquals(Intent.ACTION_VIEW, ghIntent.action)
        assertEquals("https://github.com/AREPALLYJASHWANTH/", ghIntent.dataString)
    }

    @Test
    fun `Kali installer cleans incomplete rootfs on failure, preserves Ubuntu, and succeeds on retry reusing verified archive`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        org.robolectric.shadows.ShadowStatFs.registerStats(
            storage.baseDir.absolutePath,
            1_000_000,
            1_000_000,
            1_000_000,
        )
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            // Pre-populate an existing Ubuntu installation that must never be touched by Kali recovery
            val ubuntuRoot = storage.distroRootDir(DistroId.UBUNTU)
            File(ubuntuRoot, "bin").mkdirs()
            File(ubuntuRoot, "bin/bash").writeText("#!/bin/sh\necho ubuntu\n")

            // Prepare a valid Kali ARM64 tar.xz archive with kali-arm64/ wrapper and /proc/self/fd symlinks
            val kaliTarXzBytes = ByteArrayOutputStream().use { baos ->
                XZCompressorOutputStream(baos).use { xzOut ->
                    TarArchiveOutputStream(xzOut).apply {
                        setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    }.use { tar ->
                        val aos: org.apache.commons.compress.archivers.ArchiveOutputStream<TarArchiveEntry> = tar
                        fun addDir(name: String) {
                            aos.putArchiveEntry(TarArchiveEntry(name))
                            aos.closeArchiveEntry()
                        }
                        fun addFile(name: String, data: ByteArray, mode: Int = 0b110_100_100) {
                            val e = TarArchiveEntry(name).apply {
                                size = data.size.toLong()
                                this.mode = mode
                            }
                            aos.putArchiveEntry(e)
                            aos.write(data)
                            aos.closeArchiveEntry()
                        }
                        fun addSym(name: String, target: String) {
                            val e = TarArchiveEntry(name, TarConstants.LF_SYMLINK).apply {
                                linkName = target
                            }
                            aos.putArchiveEntry(e)
                            aos.closeArchiveEntry()
                        }
                        addDir("kali-arm64/")
                        addDir("kali-arm64/dev/")
                        addSym("kali-arm64/dev/fd", "/proc/self/fd")
                        addSym("kali-arm64/dev/stdin", "/proc/self/fd/0")
                        addSym("kali-arm64/dev/stdout", "/proc/self/fd/1")
                        addSym("kali-arm64/dev/stderr", "/proc/self/fd/2")
                        addSym("kali-arm64/bin", "usr/bin")
                        addDir("kali-arm64/usr/")
                        addDir("kali-arm64/usr/bin/")
                        addFile("kali-arm64/usr/bin/bash", "#!/bin/sh\necho kali\n".toByteArray(), 0b111_101_101)
                        addFile("kali-arm64/usr/bin/apt-get", "#!/bin/sh\n".toByteArray(), 0b111_101_101)
                        addDir("kali-arm64/etc/")
                        addSym("kali-arm64/etc/resolv.conf", "../run/systemd/resolve/stub-resolv.conf")
                        addFile("kali-arm64/etc/os-release", "PRETTY_NAME=\"Kali GNU/Linux Rolling\"\n".toByteArray())
                        aos.finish()
                    }
                }
                baos.toByteArray()
            }
            val sha256 = MessageDigest.getInstance("SHA-256")
                .digest(kaliTarXzBytes)
                .joinToString("") { "%02x".format(it) }

            val sumsBody = "$sha256  kali-nethunter-rootfs-minimal-arm64.tar.xz\n"
            var archiveDownloads = 0

            // Intercept HTTP calls so no real network is used
            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.toString()
                    val bodyBytes = when {
                        url.endsWith("SHA256SUMS") -> sumsBody.toByteArray()
                        url.endsWith("kali-nethunter-rootfs-minimal-arm64.tar.xz") -> {
                            archiveDownloads++
                            kaliTarXzBytes
                        }
                        else -> ByteArray(0)
                    }
                    val code = if (bodyBytes.isNotEmpty()) 200 else 404
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Not Found")
                        .body(bodyBytes.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                .build()

            // Put leftover partial debris in linux/kali before starting to verify cleanDistroRootForInstall wipes it
            val kaliRoot = storage.distroRootDir(DistroId.KALI)
            File(kaliRoot, "stale_partial/broken.txt").apply {
                parentFile?.mkdirs()
                writeText("stale")
            }

            // First verify incomplete dir cleanup when extraction fails on a bad tar entry:
            val badTarXzBytes = ByteArrayOutputStream().use { baos ->
                XZCompressorOutputStream(baos).use { xzOut ->
                    TarArchiveOutputStream(xzOut).use { tar ->
                        val aos: org.apache.commons.compress.archivers.ArchiveOutputStream<TarArchiveEntry> = tar
                        val ok = TarArchiveEntry("kali-arm64/partial.txt").apply { size = 2 }
                        aos.putArchiveEntry(ok)
                        aos.write("ok".toByteArray())
                        aos.closeArchiveEntry()
                        val bad = TarArchiveEntry("kali-arm64/../../etc/passwd").apply { size = 3 }
                        aos.putArchiveEntry(bad)
                        aos.write("bad".toByteArray())
                        aos.closeArchiveEntry()
                        aos.finish()
                    }
                }
                baos.toByteArray()
            }
            val badSha = MessageDigest.getInstance("SHA-256").digest(badTarXzBytes).joinToString("") { "%02x".format(it) }
            val badSums = "$badSha  kali-nethunter-rootfs-minimal-arm64.tar.xz\n"

            val failClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.toString()
                    val bodyBytes = when {
                        url.endsWith("SHA256SUMS") -> badSums.toByteArray()
                        url.endsWith("kali-nethunter-rootfs-minimal-arm64.tar.xz") -> badTarXzBytes
                        else -> ByteArray(0)
                    }
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(bodyBytes.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                .build()

            val failingEngine = DistroInstallerEngine(
                storage = storage,
                environmentDao = db.distroEnvironmentDao(),
                packageCacheDao = db.packageCacheDao(),
                okHttpClient = failClient,
            )
            failingEngine.startInstallations(listOf(DistroId.KALI))
            val deadline1 = System.currentTimeMillis() + 10_000L
            while (failingEngine.installStates.value[DistroId.KALI]?.stage != InstallStage.FAILED &&
                System.currentTimeMillis() < deadline1
            ) {
                Thread.sleep(25)
            }
            val failedProgress = failingEngine.installStates.value[DistroId.KALI]
            assertEquals(InstallStage.FAILED, failedProgress?.stage)
            assertTrue(failedProgress?.errorMessage?.contains("kali-arm64/../../etc/passwd") == true)
            // Incomplete extraction dir must be cleaned up, not marked installed, Ubuntu untouched!
            assertFalse(File(kaliRoot, "partial.txt").exists())
            assertNull(db.distroEnvironmentDao().getById(DistroId.KALI.id))
            assertTrue(File(ubuntuRoot, "bin/bash").exists())

            // Clean cached bad tarball so mockClient provides the valid Kali archive, then verify first pass + retry reuse
            storage.distroArchiveFile(DistroId.KALI, "kali-nethunter-rootfs-minimal-arm64.tar.xz").delete()

            val engine = DistroInstallerEngine(
                storage = storage,
                environmentDao = db.distroEnvironmentDao(),
                packageCacheDao = db.packageCacheDao(),
                okHttpClient = mockClient,
            )
            engine.startInstallations(listOf(DistroId.KALI))
            val deadline2 = System.currentTimeMillis() + 10_000L
            while (System.currentTimeMillis() < deadline2) {
                val st = engine.installStates.value[DistroId.KALI]?.stage
                if (st == InstallStage.COMPLETED || st == InstallStage.FAILED) break
                Thread.sleep(25)
            }

            val completed = engine.installStates.value[DistroId.KALI]
            assertEquals("Expected COMPLETED, got ${completed?.errorMessage}", InstallStage.COMPLETED, completed?.stage)
            assertEquals(1, archiveDownloads)

            val kaliEntity = db.distroEnvironmentDao().getById(DistroId.KALI.id)
            assertNotNull(kaliEntity)
            assertTrue(kaliEntity!!.isInstalled)
            assertTrue(kaliEntity.storageBytes > 0L)
            assertFalse(File(kaliRoot, "stale_partial/broken.txt").exists())
            assertTrue(Files.isSymbolicLink(File(kaliRoot, "dev/fd").toPath()))
            assertEquals("/proc/self/fd", Files.readSymbolicLink(File(kaliRoot, "dev/fd").toPath()).toString())
            assertTrue(File(kaliRoot, "etc/resolv.conf").readText().contains("1.1.1.1"))
            assertTrue(File(ubuntuRoot, "bin/bash").exists())

            // Retry reusing verified cached archive without re-downloading
            engine.retryInstallation(DistroId.KALI)
            val deadline3 = System.currentTimeMillis() + 10_000L
            while (System.currentTimeMillis() < deadline3) {
                val st = engine.installStates.value[DistroId.KALI]?.stage
                if (st == InstallStage.COMPLETED || st == InstallStage.FAILED) break
                Thread.sleep(25)
            }
            assertEquals(InstallStage.COMPLETED, engine.installStates.value[DistroId.KALI]?.stage)
            assertEquals(1, archiveDownloads)
        } finally {
            db.close()
        }
    }

    @Test
    fun `TerminalScreen displays compact session tabs, distro add buttons, and toolbar actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        val session1 = PtySessionController("s1", DistroId.UBUNTU, "Ubuntu #1", context, storage, 500)
        val session2 = PtySessionController("s2", DistroId.KALI, "Kali #1", context, storage, 500)
        var selectedId by mutableStateOf("s1")
        var createdDistro: DistroId? = null
        var closedId: String? = null

        val installedMap = mapOf(
            DistroId.UBUNTU to DistroEnvironmentEntity(
                distroId = DistroId.UBUNTU.id,
                name = DistroId.UBUNTU.displayName,
                version = DistroId.UBUNTU.version,
                architecture = DistroId.UBUNTU.architecture,
                isInstalled = true,
                isRunning = false,
                rootfsPath = storage.distroRootDir(DistroId.UBUNTU).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.UBUNTU).absolutePath,
                storageBytes = 1024L,
                sourceUrl = "",
                sha256 = "",
                installedAtEpochMs = 1L,
            ),
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                TerminalScreen(
                    installedDistros = installedMap,
                    sessions = listOf(session1, session2),
                    activeSessionId = selectedId,
                    settings = AppSettings(),
                    onSelectSession = { selectedId = it },
                    onNewSession = { createdDistro = it },
                    onCloseSession = { closedId = it },
                    onNavigateToDistros = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("terminal_tab_s1").assertIsDisplayed()
        composeRule.onNodeWithTag("terminal_tab_s2").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("s2", selectedId)

        composeRule.onNodeWithTag("new_session_ubuntu").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(DistroId.UBUNTU, createdDistro)

        composeRule.onNodeWithTag("terminal_copy_button").assertIsDisplayed()
        composeRule.onNodeWithTag("terminal_paste_button").assertIsDisplayed()
        composeRule.onNodeWithTag("terminal_clear_button").assertIsDisplayed()
        composeRule.onNodeWithTag("close_tab_s1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("s1", closedId)
    }

    @Test
    fun `InstallingLinuxScreen renders verification, extraction, and configuration checklists compactly`() {
        val steps = listOf(
            InstallStepProgress(InstallStepType.DOWNLOAD_ROOTFS, InstallStepStatus.COMPLETED, "kali.tar.xz"),
            InstallStepProgress(InstallStepType.VERIFY_SHA256, InstallStepStatus.COMPLETED, "SHA-256 verified"),
            InstallStepProgress(InstallStepType.EXTRACT_FILESYSTEM, InstallStepStatus.IN_PROGRESS, "1200 entries"),
            InstallStepProgress(InstallStepType.CONFIGURE_PROOT, InstallStepStatus.PENDING),
            InstallStepProgress(InstallStepType.CONFIGURE_BASH, InstallStepStatus.PENDING),
            InstallStepProgress(InstallStepType.CONFIGURE_DNS, InstallStepStatus.PENDING),
            InstallStepProgress(InstallStepType.CONFIGURE_APT, InstallStepStatus.PENDING),
            InstallStepProgress(InstallStepType.VERIFY_ENVIRONMENT, InstallStepStatus.PENDING),
            InstallStepProgress(InstallStepType.COMPLETE_INSTALLATION, InstallStepStatus.PENDING),
        )
        val progress = DistroInstallProgress(
            distro = DistroId.KALI,
            stage = InstallStage.EXTRACTING,
            progress = 0.68f,
            sourceLabel = "Kali NetHunter",
            expectedSha256 = "a".repeat(64),
            actualSha256 = "a".repeat(64),
            statusMessage = "Extracting (1200 entries): usr/bin/bash",
            steps = steps,
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                InstallingLinuxScreen(
                    selectedDistros = listOf(DistroId.KALI),
                    installStates = mapOf(DistroId.KALI to progress),
                    onPause = {},
                    onResume = {},
                    onRetry = {},
                    onCancel = {},
                    onBack = {},
                    onContinueToSummary = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Verify SHA-256 checksum").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Extract filesystem").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Configure PRoot").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Complete installation").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `SessionsScreen displays compact header, full-width new buttons, and compact session cards`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        val ubuntuSession = PtySessionController("u1", DistroId.UBUNTU, "Ubuntu #1", context, storage, 500)
        val kaliSession = PtySessionController("k1", DistroId.KALI, "Kali #1", context, storage, 500)

        var createdDistro: DistroId? = null
        var openedSessionId: String? = null
        var closedSessionId: String? = null

        val installed = mapOf(
            DistroId.UBUNTU to DistroEnvironmentEntity(
                distroId = DistroId.UBUNTU.id,
                name = DistroId.UBUNTU.displayName,
                version = DistroId.UBUNTU.version,
                architecture = DistroId.UBUNTU.architecture,
                isInstalled = true,
                isRunning = false,
                rootfsPath = storage.distroRootDir(DistroId.UBUNTU).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.UBUNTU).absolutePath,
                storageBytes = 1024L,
                sourceUrl = "",
                sha256 = "",
                installedAtEpochMs = 1L,
            ),
            DistroId.KALI to DistroEnvironmentEntity(
                distroId = DistroId.KALI.id,
                name = DistroId.KALI.displayName,
                version = DistroId.KALI.version,
                architecture = DistroId.KALI.architecture,
                isInstalled = true,
                isRunning = false,
                rootfsPath = storage.distroRootDir(DistroId.KALI).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.KALI).absolutePath,
                storageBytes = 2048L,
                sourceUrl = "",
                sha256 = "",
                installedAtEpochMs = 1L,
            ),
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                SessionsScreen(
                    installedDistros = installed,
                    sessions = listOf(ubuntuSession, kaliSession),
                    activeSessionId = "k1",
                    onCreateSession = { createdDistro = it },
                    onOpenSession = { openedSessionId = it },
                    onCloseSession = { closedSessionId = it },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Terminal Sessions").assertIsDisplayed()
        composeRule.onNodeWithText("2 active").assertIsDisplayed()
        composeRule.onNodeWithTag("sessions_new_kali").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(DistroId.KALI, createdDistro)

        composeRule.onNodeWithTag("session_card_u1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("session_open_u1").performClick()
        composeRule.waitForIdle()
        assertEquals("u1", openedSessionId)

        composeRule.onNodeWithTag("session_close_k1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("k1", closedSessionId)
    }

    @Test
    fun `PackageManagerScreen displays compact APT controls, environment chips, and aligned package cards`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        var selectedDistro by mutableStateOf(DistroId.UBUNTU)
        var updateClicked = false
        var upgradeClicked = false
        var installedPkg: String? = null
        var removedPkg: String? = null
        var infoPkgName: String? = null

        val installed = mapOf(
            DistroId.UBUNTU to DistroEnvironmentEntity(
                distroId = DistroId.UBUNTU.id,
                name = DistroId.UBUNTU.displayName,
                version = DistroId.UBUNTU.version,
                architecture = DistroId.UBUNTU.architecture,
                isInstalled = true,
                isRunning = false,
                rootfsPath = storage.distroRootDir(DistroId.UBUNTU).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.UBUNTU).absolutePath,
                storageBytes = 1024L,
                sourceUrl = "",
                sha256 = "",
                installedAtEpochMs = 1L,
            ),
            DistroId.KALI to DistroEnvironmentEntity(
                distroId = DistroId.KALI.id,
                name = DistroId.KALI.displayName,
                version = DistroId.KALI.version,
                architecture = DistroId.KALI.architecture,
                isInstalled = true,
                isRunning = false,
                rootfsPath = storage.distroRootDir(DistroId.KALI).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.KALI).absolutePath,
                storageBytes = 2048L,
                sourceUrl = "",
                sha256 = "",
                installedAtEpochMs = 1L,
            ),
        )

        val pkgs = listOf(
            PackageCacheEntity(
                id = "ubuntu:bash",
                distroId = DistroId.UBUNTU.id,
                packageName = "bash",
                version = "5.2.21",
                architecture = "arm64",
                status = "install ok installed",
                description = "GNU Bourne Again SHell",
                installedSizeKb = 1500L,
                section = "shells",
            ),
            PackageCacheEntity(
                id = "ubuntu:nmap",
                distroId = DistroId.UBUNTU.id,
                packageName = "nmap",
                version = "7.94",
                architecture = "arm64",
                status = "available",
                description = "Network exploration tool",
                installedSizeKb = 6200L,
                section = "net",
            ),
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                PackageManagerScreen(
                    installedDistros = installed,
                    selectedDistro = selectedDistro,
                    searchQuery = "",
                    packages = pkgs,
                    aptLogs = emptyList(),
                    isBusy = false,
                    onSelectDistro = { selectedDistro = it },
                    onSearchQueryChange = {},
                    onAptUpdate = { updateClicked = true },
                    onAptUpgrade = { upgradeClicked = true },
                    onInstallPackage = { installedPkg = it },
                    onRemovePackage = { removedPkg = it },
                    onShowPackageInfo = { infoPkgName = it.packageName },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("apt_distro_kali").performClick()
        composeRule.waitForIdle()
        assertEquals(DistroId.KALI, selectedDistro)

        composeRule.onNodeWithTag("apt_update_button").performClick()
        composeRule.onNodeWithTag("apt_upgrade_button").performClick()
        composeRule.waitForIdle()
        assertTrue(updateClicked)
        assertTrue(upgradeClicked)

        composeRule.onNodeWithTag("apt_install_input").performTextInput("curl")
        composeRule.onNodeWithTag("apt_install_button").performClick()
        composeRule.waitForIdle()
        assertEquals("curl", installedPkg)

        composeRule.onNodeWithTag("pkg_info_bash").performClick()
        composeRule.waitForIdle()
        assertEquals("bash", infoPkgName)

        composeRule.onNodeWithTag("pkg_remove_bash").performClick()
        composeRule.waitForIdle()
        assertEquals("bash", removedPkg)
    }

    @Test
    fun `HomeDashboardScreen displays installed distros, active sessions, storage, and recent activity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        var openedSessionId: String? = null
        val now = System.currentTimeMillis()
        val envs = mapOf(
            DistroId.UBUNTU to DistroEnvironmentEntity(
                distroId = DistroId.UBUNTU.id,
                name = DistroId.UBUNTU.displayName,
                version = DistroId.UBUNTU.version,
                architecture = DistroId.UBUNTU.architecture,
                isInstalled = true,
                isRunning = true,
                rootfsPath = storage.distroRootDir(DistroId.UBUNTU).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.UBUNTU).absolutePath,
                storageBytes = 512L * 1024L * 1024L,
                installedAtEpochMs = now - 60_000L,
                lastLaunchedEpochMs = now - 10_000L,
            ),
        )
        val active = listOf(
            TerminalSessionUiState(
                sessionId = "s_ubuntu_1",
                distro = DistroId.UBUNTU,
                title = "Ubuntu #1",
                isRunning = true,
                prootActive = false,
                runtimeModeLabel = "PRoot Bash",
                columns = 80,
                rows = 24,
                lines = emptyList(),
                commandHistory = emptyList(),
            ),
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                HomeDashboardScreen(
                    environments = envs,
                    activeSessions = active,
                    backups = emptyList(),
                    availableStorageBytes = 4L * 1024L * 1024L * 1024L,
                    totalStorageBytes = 16L * 1024L * 1024L * 1024L,
                    onLaunchDistro = {},
                    onInstallDistro = {},
                    onManageDistro = {},
                    onOpenSession = { openedSessionId = it },
                    onOpenTerminal = {},
                    onOpenPackageManager = {},
                    onOpenFileManager = {},
                    onOpenSessions = {},
                    onOpenSettings = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_installed_ubuntu").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_session_s_ubuntu_1").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("s_ubuntu_1", openedSessionId)
        composeRule.onNodeWithTag("dashboard_recent_activity_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ubuntu session launched").assertIsDisplayed()
    }

    @Test
    fun `DistributionsScreen wires Launch, Update, Repair, Backup, and Uninstall confirmation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        var launched: DistroId? = null
        var updated: DistroId? = null
        var repaired: DistroId? = null
        var uninstalled: DistroId? = null
        val envs = mapOf(
            DistroId.KALI to DistroEnvironmentEntity(
                distroId = DistroId.KALI.id,
                name = DistroId.KALI.displayName,
                version = DistroId.KALI.version,
                architecture = DistroId.KALI.architecture,
                isInstalled = true,
                isRunning = false,
                rootfsPath = storage.distroRootDir(DistroId.KALI).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.KALI).absolutePath,
                storageBytes = 256L * 1024L * 1024L,
                installedAtEpochMs = 1L,
            ),
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                DistributionsScreen(
                    environments = envs,
                    backups = emptyList(),
                    statusMessage = null,
                    onInstallDistro = {},
                    onLaunchDistro = { launched = it },
                    onRepairDistro = { repaired = it },
                    onUpdateDistroPackages = { updated = it },
                    onStopDistro = {},
                    onUninstallDistro = { uninstalled = it },
                    onBackupDistro = {},
                    onRestoreBackup = {},
                    onDeleteBackup = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manage_launch_kali").performScrollTo().performClick()
        composeRule.onNodeWithTag("manage_update_kali").performScrollTo().performClick()
        composeRule.onNodeWithTag("manage_repair_kali").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(DistroId.KALI, launched)
        assertEquals(DistroId.KALI, updated)
        assertEquals(DistroId.KALI, repaired)

        composeRule.onNodeWithTag("manage_uninstall_kali").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Uninstall Kali Linux?").assertIsDisplayed()
        composeRule.onNodeWithTag("manage_confirm_uninstall_button").performClick()
        composeRule.waitForIdle()
        assertEquals(DistroId.KALI, uninstalled)
    }

    @Test
    fun `FileManagerScreen supports breadcrumbs, search filter, sort options, and delete confirmation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = StorageLayoutManager(context)
        var navigatedPath: String? = null
        var deletedName: String? = null
        val envs = mapOf(
            DistroId.UBUNTU to DistroEnvironmentEntity(
                distroId = DistroId.UBUNTU.id,
                name = DistroId.UBUNTU.displayName,
                version = DistroId.UBUNTU.version,
                architecture = DistroId.UBUNTU.architecture,
                isInstalled = true,
                rootfsPath = storage.distroRootDir(DistroId.UBUNTU).absolutePath,
                prootConfigPath = storage.distroProotConfigFile(DistroId.UBUNTU).absolutePath,
                storageBytes = 1024L,
                installedAtEpochMs = 1L,
            ),
        )
        val entries = listOf(
            LinuxFileEntry("sources.list", "/etc/apt/sources.list", "/tmp/sources.list", false, 240L, 1700000000000L, true, true, false),
            LinuxFileEntry("run.sh", "/etc/apt/run.sh", "/tmp/run.sh", false, 1024L, 1700000500000L, true, true, true),
        )

        composeRule.setContent {
            InfinityTerminalTheme {
                FileManagerScreen(
                    installedDistros = envs,
                    selectedDistro = DistroId.UBUNTU,
                    currentPath = "/etc/apt",
                    entries = entries,
                    sharedEntries = emptyList(),
                    filePreview = null,
                    statusMessage = null,
                    onSelectDistro = {},
                    onNavigateToPath = { navigatedPath = it },
                    onNavigateUp = {},
                    onCreateFolder = {},
                    onPreviewFile = {},
                    onDismissPreview = {},
                    onDeleteEntry = { deletedName = it.name },
                    onLinkSharedFolder = {},
                    onImportSharedFile = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fm_breadcrumb_1").performClick()
        composeRule.waitForIdle()
        assertEquals("/etc", navigatedPath)

        composeRule.onNodeWithTag("fm_search_input").performTextInput("run")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fm_entry_run.sh").assertIsDisplayed()
        composeRule.onNodeWithTag("fm_entry_sources.list").assertDoesNotExist()

        composeRule.onNodeWithTag("fm_delete_run.sh").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete run.sh?").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        assertEquals("run.sh", deletedName)
    }
}
