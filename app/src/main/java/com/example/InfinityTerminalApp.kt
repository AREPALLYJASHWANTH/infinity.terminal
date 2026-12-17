package com.example

import android.app.Application
import android.content.Context
import com.example.data.DistroRepository
import com.example.data.apt.AptManager
import com.example.data.installer.DistroInstallerEngine
import com.example.data.installer.LinuxEnvironmentConfigurator
import com.example.data.installer.RootfsExtractor
import com.example.data.local.db.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.storage.EnvironmentBackupManager
import com.example.data.storage.LinuxFileBrowser
import com.example.data.storage.StorageLayoutManager
import com.example.terminal.TerminalSessionManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = AppDatabase.getInstance(appContext)
    val storageLayoutManager = StorageLayoutManager(appContext).apply { ensureBaseDirectories() }
    val settingsRepository = SettingsRepository(appContext)

    val configurator = LinuxEnvironmentConfigurator(storageLayoutManager)
    val extractor = RootfsExtractor()

    val installerEngine = DistroInstallerEngine(
        storage = storageLayoutManager,
        environmentDao = database.distroEnvironmentDao(),
        packageCacheDao = database.packageCacheDao(),
    )

    val sessionManager = TerminalSessionManager(
        context = appContext,
        storage = storageLayoutManager,
        environmentDao = database.distroEnvironmentDao(),
        sessionDao = database.terminalSessionDao(),
    )

    val aptManager = AptManager(
        context = appContext,
        storage = storageLayoutManager,
        packageCacheDao = database.packageCacheDao(),
        configurator = configurator,
    )

    val backupManager = EnvironmentBackupManager(
        storage = storageLayoutManager,
        environmentDao = database.distroEnvironmentDao(),
        packageCacheDao = database.packageCacheDao(),
        extractor = extractor,
        configurator = configurator,
    )

    val fileBrowser = LinuxFileBrowser(
        context = appContext,
        storage = storageLayoutManager,
    )

    val distroRepository = DistroRepository(
        storage = storageLayoutManager,
        environmentDao = database.distroEnvironmentDao(),
        sessionDao = database.terminalSessionDao(),
        packageCacheDao = database.packageCacheDao(),
        installerEngine = installerEngine,
        sessionManager = sessionManager,
        configurator = configurator,
    )
}

class InfinityTerminalApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
