package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.local.db.PackageCacheEntity
import com.example.data.preferences.AppSettings
import com.example.data.storage.BackupArchiveInfo
import com.example.data.storage.LinuxFileEntry
import com.example.data.storage.SharedStorageEntry
import com.example.domain.model.DistroId
import com.example.domain.model.DistroInstallProgress
import com.example.terminal.PtySessionController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class InfinityViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val environments: StateFlow<Map<DistroId, DistroEnvironmentEntity>> =
        container.distroRepository.environments
            .map { list -> list.associateBy { DistroId.fromId(it.distroId) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val installStates: StateFlow<Map<DistroId, DistroInstallProgress>> =
        container.installerEngine.installStates

    val sessions: StateFlow<List<PtySessionController>> = container.sessionManager.sessions
    val activeSessionId: StateFlow<String?> = container.sessionManager.activeSessionId

    private val _selectedSetupDistros = MutableStateFlow<Set<DistroId>>(emptySet())
    val selectedSetupDistros: StateFlow<Set<DistroId>> = _selectedSetupDistros.asStateFlow()

    private val _availableStorageBytes = MutableStateFlow(container.storageLayoutManager.availableInternalBytes())
    val availableStorageBytes: StateFlow<Long> = _availableStorageBytes.asStateFlow()

    private val _totalStorageBytes = MutableStateFlow(container.storageLayoutManager.totalInternalBytes())
    val totalStorageBytes: StateFlow<Long> = _totalStorageBytes.asStateFlow()

    // Package Manager State
    private val _aptDistro = MutableStateFlow(DistroId.UBUNTU)
    val aptDistro: StateFlow<DistroId> = _aptDistro.asStateFlow()

    private val _aptQuery = MutableStateFlow("")
    val aptQuery: StateFlow<String> = _aptQuery.asStateFlow()

    private val _aptLogs = MutableStateFlow<List<String>>(emptyList())
    val aptLogs: StateFlow<List<String>> = _aptLogs.asStateFlow()

    private val _isAptBusy = MutableStateFlow(false)
    val isAptBusy: StateFlow<Boolean> = _isAptBusy.asStateFlow()

    val aptPackages: StateFlow<List<PackageCacheEntity>> =
        combine(_aptDistro, _aptQuery) { distro, query -> distro to query }
            .flatMapLatest { (distro, query) ->
                container.aptManager.observePackages(distro, query)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // File Manager State
    private val _fmDistro = MutableStateFlow(DistroId.UBUNTU)
    val fmDistro: StateFlow<DistroId> = _fmDistro.asStateFlow()

    private val _fmPath = MutableStateFlow("/")
    val fmPath: StateFlow<String> = _fmPath.asStateFlow()

    private val _fmEntries = MutableStateFlow<List<LinuxFileEntry>>(emptyList())
    val fmEntries: StateFlow<List<LinuxFileEntry>> = _fmEntries.asStateFlow()

    private val _fmSharedEntries = MutableStateFlow<List<SharedStorageEntry>>(emptyList())
    val fmSharedEntries: StateFlow<List<SharedStorageEntry>> = _fmSharedEntries.asStateFlow()

    private val _fmPreview = MutableStateFlow<Pair<String, String>?>(null)
    val fmPreview: StateFlow<Pair<String, String>?> = _fmPreview.asStateFlow()

    private val _fmStatus = MutableStateFlow<String?>(null)
    val fmStatus: StateFlow<String?> = _fmStatus.asStateFlow()

    // Distribution Management / Backups
    private val _backups = MutableStateFlow<List<BackupArchiveInfo>>(emptyList())
    val backups: StateFlow<List<BackupArchiveInfo>> = _backups.asStateFlow()

    private val _distroMgmtStatus = MutableStateFlow<String?>(null)
    val distroMgmtStatus: StateFlow<String?> = _distroMgmtStatus.asStateFlow()

    init {
        viewModelScope.launch {
            settings.collect { prefs ->
                if (_selectedSetupDistros.value.isEmpty() && prefs.selectedSetupDistros.isNotEmpty()) {
                    _selectedSetupDistros.value = prefs.selectedSetupDistros.map { DistroId.fromId(it) }.toSet()
                }
            }
        }
        viewModelScope.launch {
            environments.collect { map ->
                val firstInstalled = DistroId.entries.firstOrNull { map[it]?.isInstalled == true }
                if (firstInstalled != null) {
                    if (map[_aptDistro.value]?.isInstalled != true) {
                        _aptDistro.value = firstInstalled
                    }
                    if (map[_fmDistro.value]?.isInstalled != true) {
                        _fmDistro.value = firstInstalled
                        refreshFileDirectory()
                    }
                }
            }
        }
        refreshStorageAndBackups()
        refreshFileDirectory()
    }

    fun refreshStorageAndBackups() {
        viewModelScope.launch {
            container.distroRepository.syncEnvironmentStorageSizes()
            _availableStorageBytes.value = container.storageLayoutManager.availableInternalBytes()
            _totalStorageBytes.value = container.storageLayoutManager.totalInternalBytes()
            _backups.value = container.backupManager.listBackups()
        }
    }

    fun toggleSetupDistro(distro: DistroId) {
        val next = _selectedSetupDistros.value.toMutableSet().apply {
            if (contains(distro)) remove(distro) else add(distro)
        }
        _selectedSetupDistros.value = next
        viewModelScope.launch {
            container.settingsRepository.setSelectedSetupDistros(next.map { it.id }.toSet())
        }
    }

    fun startSelectedInstallations(distros: List<DistroId>) {
        viewModelScope.launch {
            container.settingsRepository.setFirstLaunchCompleted(true)
        }
        container.installerEngine.startInstallations(distros)
    }

    fun skipSetupForNow() {
        viewModelScope.launch {
            container.settingsRepository.setFirstLaunchCompleted(true)
        }
    }

    fun pauseInstall(distro: DistroId) = container.installerEngine.pauseDownload(distro)
    fun resumeInstall(distro: DistroId) = container.installerEngine.resumeInstallation(distro)
    fun retryInstall(distro: DistroId) = container.installerEngine.retryInstallation(distro)
    fun cancelInstall(distro: DistroId) = container.installerEngine.cancelInstallation(distro)

    fun launchDistroTerminal(distro: DistroId, forceNew: Boolean = false) {
        container.sessionManager.openOrCreateSession(
            distro = distro,
            maxScrollback = settings.value.scrollbackLines,
            forceNew = forceNew,
        )
    }

    fun selectTerminalSession(sessionId: String) {
        container.sessionManager.selectSession(sessionId)
    }

    fun closeTerminalSession(sessionId: String) {
        container.sessionManager.closeSession(sessionId)
    }

    fun stopDistroEnvironment(distro: DistroId) {
        viewModelScope.launch {
            container.distroRepository.stopEnvironment(distro)
            _distroMgmtStatus.value = "${distro.displayName} stopped"
        }
    }

    fun uninstallDistro(distro: DistroId) {
        viewModelScope.launch {
            container.distroRepository.uninstallDistro(distro)
            refreshStorageAndBackups()
            _distroMgmtStatus.value = "${distro.displayName} uninstalled independently"
        }
    }

    fun backupDistro(distro: DistroId) {
        viewModelScope.launch {
            _distroMgmtStatus.value = "Backing up ${distro.displayName}..."
            val result = container.backupManager.createBackup(distro)
            _backups.value = container.backupManager.listBackups()
            _distroMgmtStatus.value = result.fold(
                onSuccess = { "Backup saved: ${it.file.name}" },
                onFailure = { "Backup failed: ${it.message}" },
            )
        }
    }

    fun restoreBackup(backup: BackupArchiveInfo) {
        viewModelScope.launch {
            _distroMgmtStatus.value = "Restoring ${backup.distro.displayName}..."
            val result = container.backupManager.restoreBackup(backup)
            refreshStorageAndBackups()
            _distroMgmtStatus.value = result.fold(
                onSuccess = { "${backup.distro.displayName} restored cleanly" },
                onFailure = { "Restore failed: ${it.message}" },
            )
        }
    }

    fun deleteBackup(backup: BackupArchiveInfo) {
        container.backupManager.deleteBackup(backup)
        _backups.value = container.backupManager.listBackups()
    }

    // APT Actions
    fun selectAptDistro(distro: DistroId) {
        _aptDistro.value = distro
        viewModelScope.launch {
            container.aptManager.refreshInstalledPackages(distro)
        }
    }

    fun setAptSearchQuery(query: String) {
        _aptQuery.value = query
    }

    fun runAptUpdate() {
        runAptTask { container.aptManager.runAptUpdate(_aptDistro.value, it) }
    }

    fun runAptUpgrade() {
        runAptTask { container.aptManager.runAptUpgrade(_aptDistro.value, it) }
    }

    fun installAptPackage(pkgName: String) {
        runAptTask { container.aptManager.installPackage(_aptDistro.value, pkgName, it) }
    }

    fun removeAptPackage(pkgName: String) {
        runAptTask { container.aptManager.removePackage(_aptDistro.value, pkgName, it) }
    }

    fun showAptPackageInfo(pkg: PackageCacheEntity) {
        viewModelScope.launch {
            _aptLogs.value = emptyList()
            container.aptManager.showPackageInfo(_aptDistro.value, pkg) { line ->
                _aptLogs.update { (it + line).takeLast(120) }
            }
        }
    }

    private fun runAptTask(block: suspend ((String) -> Unit) -> Result<Int>) {
        if (_isAptBusy.value) return
        viewModelScope.launch {
            _isAptBusy.value = true
            _aptLogs.value = emptyList()
            block { line ->
                _aptLogs.update { (it + line).takeLast(200) }
            }
            _isAptBusy.value = false
            refreshStorageAndBackups()
        }
    }

    // File Manager Actions
    fun selectFileManagerDistro(distro: DistroId) {
        _fmDistro.value = distro
        _fmPath.value = "/"
        refreshFileDirectory()
    }

    fun navigateFileDirectory(relPath: String) {
        _fmPath.value = relPath
        refreshFileDirectory()
    }

    fun navigateFileUp() {
        val current = _fmPath.value.trimEnd('/')
        val parent = current.substringBeforeLast('/', "").ifBlank { "/" }
        _fmPath.value = parent
        refreshFileDirectory()
    }

    fun refreshFileDirectory() {
        viewModelScope.launch {
            val distro = _fmDistro.value
            val result = container.fileBrowser.listDirectory(distro, _fmPath.value)
            _fmEntries.value = result.getOrDefault(emptyList())
            val sharedUri = environments.value[distro]?.sharedStorageUri
            if (sharedUri != null) {
                _fmSharedEntries.value = container.fileBrowser.listSharedAndroidFolder(sharedUri)
            } else {
                _fmSharedEntries.value = emptyList()
            }
        }
    }

    fun createFileFolder(name: String) {
        viewModelScope.launch {
            val res = container.fileBrowser.createFolder(_fmDistro.value, _fmPath.value, name)
            _fmStatus.value = res.fold(onSuccess = { "Created folder $name" }, onFailure = { it.message })
            refreshFileDirectory()
        }
    }

    fun previewFile(entry: LinuxFileEntry) {
        viewModelScope.launch {
            val res = container.fileBrowser.readTextPreview(_fmDistro.value, entry.relativePath)
            res.onSuccess { text -> _fmPreview.value = entry.name to text }
                .onFailure { _fmStatus.value = it.message }
        }
    }

    fun dismissFilePreview() {
        _fmPreview.value = null
    }

    fun deleteFileEntry(entry: LinuxFileEntry) {
        viewModelScope.launch {
            val res = container.fileBrowser.deleteEntry(_fmDistro.value, entry.relativePath)
            _fmStatus.value = res.fold(onSuccess = { "Deleted ${entry.name}" }, onFailure = { it.message })
            refreshFileDirectory()
        }
    }

    fun linkSharedFolder(treeUriString: String) {
        viewModelScope.launch {
            val distro = _fmDistro.value
            container.distroRepository.setSharedStorageUri(distro, treeUriString)
            _fmSharedEntries.value = container.fileBrowser.listSharedAndroidFolder(treeUriString)
            _fmStatus.value = "Shared Android folder linked to ${distro.displayName}"
        }
    }

    fun importSharedFile(entry: SharedStorageEntry) {
        viewModelScope.launch {
            val distro = _fmDistro.value
            val res = container.fileBrowser.copySharedFileIntoDistro(distro, entry.uriString, entry.name)
            _fmStatus.value = res.fold(
                onSuccess = { "Imported ${entry.name} into /root/shared" },
                onFailure = { "Import failed: ${it.message}" },
            )
            refreshFileDirectory()
        }
    }

    // Settings
    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setDarkTheme(enabled) }
    fun setTerminalFontSize(sp: Float) = viewModelScope.launch { container.settingsRepository.setTerminalFontSize(sp) }
    fun setTerminalFontFamily(family: String) = viewModelScope.launch { container.settingsRepository.setTerminalFontFamily(family) }
    fun setTerminalColorScheme(scheme: String) = viewModelScope.launch { container.settingsRepository.setTerminalColorScheme(scheme) }
    fun setScrollbackLines(lines: Int) = viewModelScope.launch {
        container.settingsRepository.setScrollbackLines(lines)
        container.sessionManager.updateScrollbackForAll(lines)
    }
    fun setKeepSessions(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setKeepSessions(enabled) }
    fun setExtraKeyboard(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setExtraKeyboardEnabled(enabled) }
    fun setBellSound(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setBellSoundEnabled(enabled) }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InfinityViewModel(container) as T
        }
    }
}
