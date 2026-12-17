package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.domain.model.DistroId
import com.example.ui.InfinityViewModel
import com.example.ui.navigation.InfinityRoute
import com.example.ui.screens.ChooseDistroScreen
import com.example.ui.screens.DistributionsScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InstallationCompleteScreen
import com.example.ui.screens.InstallingLinuxScreen
import com.example.ui.screens.PackageManagerScreen
import com.example.ui.screens.SessionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinityTerminalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as InfinityTerminalApp
        setContent {
            val vm: InfinityViewModel = viewModel(factory = InfinityViewModel.Factory(app.container))
            val settings by vm.settings.collectAsStateWithLifecycle()

            InfinityTerminalTheme(darkTheme = settings.darkTheme) {
                InfinityAppRoot(vm = vm)
            }
        }
    }
}

private data class NavDestinationItem(
    val route: InfinityRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfinityAppRoot(vm: InfinityViewModel) {
    val navController = rememberNavController()
    val context = LocalContext.current

    val settings by vm.settings.collectAsStateWithLifecycle()
    val environments by vm.environments.collectAsStateWithLifecycle()
    val installStates by vm.installStates.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val activeSessionId by vm.activeSessionId.collectAsStateWithLifecycle()
    val selectedSetupDistros by vm.selectedSetupDistros.collectAsStateWithLifecycle()
    val availableBytes by vm.availableStorageBytes.collectAsStateWithLifecycle()
    val totalBytes by vm.totalStorageBytes.collectAsStateWithLifecycle()

    val aptDistro by vm.aptDistro.collectAsStateWithLifecycle()
    val aptQuery by vm.aptQuery.collectAsStateWithLifecycle()
    val aptPackages by vm.aptPackages.collectAsStateWithLifecycle()
    val aptLogs by vm.aptLogs.collectAsStateWithLifecycle()
    val isAptBusy by vm.isAptBusy.collectAsStateWithLifecycle()

    val fmDistro by vm.fmDistro.collectAsStateWithLifecycle()
    val fmPath by vm.fmPath.collectAsStateWithLifecycle()
    val fmEntries by vm.fmEntries.collectAsStateWithLifecycle()
    val fmSharedEntries by vm.fmSharedEntries.collectAsStateWithLifecycle()
    val fmPreview by vm.fmPreview.collectAsStateWithLifecycle()
    val fmStatus by vm.fmStatus.collectAsStateWithLifecycle()

    val backups by vm.backups.collectAsStateWithLifecycle()
    val distroMgmtStatus by vm.distroMgmtStatus.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    val isMainWorkspace = currentDest?.let { dest ->
        dest.hasRoute<InfinityRoute.Home>() ||
            dest.hasRoute<InfinityRoute.Terminal>() ||
            dest.hasRoute<InfinityRoute.Distributions>() ||
            dest.hasRoute<InfinityRoute.PackageManager>() ||
            dest.hasRoute<InfinityRoute.FileManager>() ||
            dest.hasRoute<InfinityRoute.Sessions>() ||
            dest.hasRoute<InfinityRoute.Settings>()
    } ?: false

    val primaryTabs = listOf(
        NavDestinationItem(InfinityRoute.Home, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        NavDestinationItem(InfinityRoute.Terminal, "Terminal", Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_terminal"),
        NavDestinationItem(InfinityRoute.Distributions, "Distros", Icons.Filled.Dns, Icons.Outlined.Dns, "nav_distros"),
        NavDestinationItem(InfinityRoute.PackageManager, "Packages", Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_packages"),
        NavDestinationItem(InfinityRoute.FileManager, "Files", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
    )

    val allRailDestinations = primaryTabs + listOf(
        NavDestinationItem(InfinityRoute.Sessions, "Sessions", Icons.Filled.ViewCarousel, Icons.Outlined.ViewCarousel, "nav_sessions"),
        NavDestinationItem(InfinityRoute.Settings, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
    )

    fun navigateTopLevel(route: InfinityRoute) {
        navController.navigate(route) {
            popUpTo<InfinityRoute.Home> {
                saveState = true
                inclusive = (route == InfinityRoute.Home)
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun launchSingleDistroInstall(distro: DistroId) {
        requestNotificationsIfNeeded()
        vm.startSelectedInstallations(listOf(distro))
        navController.navigate(InfinityRoute.InstallingLinux(listOf(distro.id)))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isMainWorkspace && useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    allRailDestinations.forEach { item ->
                        val selected = currentDest?.hasRoute(item.route::class) == true
                        val iconVector = if (selected) item.selectedIcon else item.unselectedIcon
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(item.route) },
                            icon = {
                                if (item.route == InfinityRoute.Sessions && sessions.isNotEmpty()) {
                                    BadgedBox(badge = { Badge(containerColor = InfinitySecondary) { Text("${sessions.size}") } }) {
                                        Icon(iconVector, contentDescription = item.label)
                                    }
                                } else {
                                    Icon(iconVector, contentDescription = item.label)
                                }
                            },
                            label = { Text(item.label, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = InfinityPrimary,
                                selectedTextColor = InfinityPrimary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = InfinityPrimary.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier.testTag(item.testTag),
                        )
                    }
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    if (isMainWorkspace && !useRail) {
                        Column {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = "Infinity Terminal",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                actions = {
                                    IconButton(
                                        onClick = { navigateTopLevel(InfinityRoute.Sessions) },
                                        modifier = Modifier.testTag("top_sessions_button"),
                                    ) {
                                        if (sessions.isNotEmpty()) {
                                            BadgedBox(badge = { Badge(containerColor = InfinitySecondary) { Text("${sessions.size}") } }) {
                                                Icon(Icons.Outlined.ViewCarousel, contentDescription = "Terminal Sessions")
                                            }
                                        } else {
                                            Icon(Icons.Outlined.ViewCarousel, contentDescription = "Terminal Sessions")
                                        }
                                    }
                                    IconButton(
                                        onClick = { navigateTopLevel(InfinityRoute.Settings) },
                                        modifier = Modifier.testTag("top_settings_button"),
                                    ) {
                                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ),
                            )
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                },
                bottomBar = {
                    if (isMainWorkspace && !useRail) {
                        Column {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                primaryTabs.forEach { item ->
                                    val selected = currentDest?.hasRoute(item.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                            )
                                        },
                                        alwaysShowLabel = true,
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = InfinityPrimary,
                                            selectedTextColor = InfinityPrimary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            indicatorColor = InfinityPrimary.copy(alpha = 0.16f),
                                        ),
                                        modifier = Modifier.testTag(item.testTag),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    InfinityNavGraph(
                        navController = navController,
                        vm = vm,
                        settings = settings,
                        environments = environments,
                        installStates = installStates,
                        sessions = sessions,
                        activeSessionId = activeSessionId,
                        selectedSetupDistros = selectedSetupDistros,
                        availableBytes = availableBytes,
                        totalBytes = totalBytes,
                        aptDistro = aptDistro,
                        aptQuery = aptQuery,
                        aptPackages = aptPackages,
                        aptLogs = aptLogs,
                        isAptBusy = isAptBusy,
                        fmDistro = fmDistro,
                        fmPath = fmPath,
                        fmEntries = fmEntries,
                        fmSharedEntries = fmSharedEntries,
                        fmPreview = fmPreview,
                        fmStatus = fmStatus,
                        backups = backups,
                        distroMgmtStatus = distroMgmtStatus,
                        onRequestNotifications = ::requestNotificationsIfNeeded,
                        onLaunchSingleInstall = ::launchSingleDistroInstall,
                        onNavigateTopLevel = ::navigateTopLevel,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfinityNavGraph(
    navController: NavHostController,
    vm: InfinityViewModel,
    settings: com.example.data.preferences.AppSettings,
    environments: Map<DistroId, com.example.data.local.db.DistroEnvironmentEntity>,
    installStates: Map<DistroId, com.example.domain.model.DistroInstallProgress>,
    sessions: List<com.example.terminal.PtySessionController>,
    activeSessionId: String?,
    selectedSetupDistros: Set<DistroId>,
    availableBytes: Long,
    totalBytes: Long,
    aptDistro: DistroId,
    aptQuery: String,
    aptPackages: List<com.example.data.local.db.PackageCacheEntity>,
    aptLogs: List<String>,
    isAptBusy: Boolean,
    fmDistro: DistroId,
    fmPath: String,
    fmEntries: List<com.example.data.storage.LinuxFileEntry>,
    fmSharedEntries: List<com.example.data.storage.SharedStorageEntry>,
    fmPreview: Pair<String, String>?,
    fmStatus: String?,
    backups: List<com.example.data.storage.BackupArchiveInfo>,
    distroMgmtStatus: String?,
    onRequestNotifications: () -> Unit,
    onLaunchSingleInstall: (DistroId) -> Unit,
    onNavigateTopLevel: (InfinityRoute) -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = InfinityRoute.Splash,
    ) {
        composable<InfinityRoute.Splash> {
            SplashScreen(
                firstLaunchCompleted = settings.firstLaunchCompleted,
                onContinue = { goToSetup ->
                    val target = if (goToSetup) InfinityRoute.ChooseDistro else InfinityRoute.Home
                    navController.navigate(target) {
                        popUpTo(InfinityRoute.Splash) { inclusive = true }
                    }
                },
            )
        }

        composable<InfinityRoute.ChooseDistro> {
            val installedIds = environments.filterValues { it.isInstalled }.keys
            ChooseDistroScreen(
                selectedDistros = selectedSetupDistros,
                installedDistros = installedIds,
                availableStorageBytes = availableBytes,
                onToggleDistro = vm::toggleSetupDistro,
                onInstallSelected = {
                    val chosen = selectedSetupDistros.toList()
                    if (chosen.isNotEmpty()) {
                        onRequestNotifications()
                        vm.startSelectedInstallations(chosen)
                        navController.navigate(InfinityRoute.InstallingLinux(chosen.map { it.id }))
                    }
                },
                onSkipForNow = {
                    vm.skipSetupForNow()
                    navController.navigate(InfinityRoute.Home) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                },
            )
        }

        composable<InfinityRoute.InstallingLinux> { backStackEntry ->
            val route = backStackEntry.toRoute<InfinityRoute.InstallingLinux>()
            val distros = route.selectedDistros.map { DistroId.fromId(it) }
            InstallingLinuxScreen(
                selectedDistros = distros,
                installStates = installStates,
                onPause = vm::pauseInstall,
                onResume = vm::resumeInstall,
                onRetry = vm::retryInstall,
                onCancel = vm::cancelInstall,
                onBack = { navController.popBackStack() },
                onContinueToSummary = {
                    navController.navigate(InfinityRoute.InstallationComplete(route.selectedDistros))
                },
            )
        }

        composable<InfinityRoute.InstallationComplete> { backStackEntry ->
            val route = backStackEntry.toRoute<InfinityRoute.InstallationComplete>()
            val distros = route.selectedDistros.map { DistroId.fromId(it) }
            LaunchedEffect(Unit) { vm.refreshStorageAndBackups() }
            InstallationCompleteScreen(
                selectedDistros = distros,
                installStates = installStates,
                installedEnvironments = environments,
                onLaunchDistro = { distro ->
                    vm.launchDistroTerminal(distro)
                    navController.navigate(InfinityRoute.Home) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                    onNavigateTopLevel(InfinityRoute.Terminal)
                },
                onRetryDistro = { distro ->
                    vm.retryInstall(distro)
                    navController.popBackStack()
                },
                onGoToDashboard = {
                    navController.navigate(InfinityRoute.Home) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                },
            )
        }

        composable<InfinityRoute.Home> {
            val sessionStates = sessions.map { controller ->
                key(controller.sessionId) {
                    controller.state.collectAsStateWithLifecycle().value
                }
            }
            LaunchedEffect(Unit) { vm.refreshStorageAndBackups() }
            HomeDashboardScreen(
                environments = environments,
                activeSessions = sessionStates,
                backups = backups,
                availableStorageBytes = availableBytes,
                totalStorageBytes = totalBytes,
                onLaunchDistro = { distro ->
                    vm.launchDistroTerminal(distro)
                    onNavigateTopLevel(InfinityRoute.Terminal)
                },
                onInstallDistro = onLaunchSingleInstall,
                onManageDistro = { onNavigateTopLevel(InfinityRoute.Distributions) },
                onOpenSession = { sessionId ->
                    vm.selectTerminalSession(sessionId)
                    onNavigateTopLevel(InfinityRoute.Terminal)
                },
                onOpenTerminal = { onNavigateTopLevel(InfinityRoute.Terminal) },
                onOpenPackageManager = { onNavigateTopLevel(InfinityRoute.PackageManager) },
                onOpenFileManager = { onNavigateTopLevel(InfinityRoute.FileManager) },
                onOpenSessions = { onNavigateTopLevel(InfinityRoute.Sessions) },
                onOpenSettings = { onNavigateTopLevel(InfinityRoute.Settings) },
            )
        }

        composable<InfinityRoute.Terminal> {
            TerminalScreen(
                installedDistros = environments,
                sessions = sessions,
                activeSessionId = activeSessionId,
                settings = settings,
                onSelectSession = vm::selectTerminalSession,
                onNewSession = { distro -> vm.launchDistroTerminal(distro, forceNew = true) },
                onCloseSession = vm::closeTerminalSession,
                onNavigateToDistros = { onNavigateTopLevel(InfinityRoute.Distributions) },
            )
        }

        composable<InfinityRoute.Distributions> {
            LaunchedEffect(Unit) { vm.refreshStorageAndBackups() }
            DistributionsScreen(
                environments = environments,
                backups = backups,
                statusMessage = distroMgmtStatus,
                onInstallDistro = onLaunchSingleInstall,
                onLaunchDistro = { distro ->
                    vm.launchDistroTerminal(distro)
                    onNavigateTopLevel(InfinityRoute.Terminal)
                },
                onRepairDistro = onLaunchSingleInstall,
                onUpdateDistroPackages = { distro ->
                    vm.selectAptDistro(distro)
                    vm.runAptUpdate()
                    onNavigateTopLevel(InfinityRoute.PackageManager)
                },
                onStopDistro = vm::stopDistroEnvironment,
                onUninstallDistro = vm::uninstallDistro,
                onBackupDistro = vm::backupDistro,
                onRestoreBackup = vm::restoreBackup,
                onDeleteBackup = vm::deleteBackup,
            )
        }

        composable<InfinityRoute.PackageManager> {
            PackageManagerScreen(
                installedDistros = environments,
                selectedDistro = aptDistro,
                searchQuery = aptQuery,
                packages = aptPackages,
                aptLogs = aptLogs,
                isBusy = isAptBusy,
                onSelectDistro = vm::selectAptDistro,
                onSearchQueryChange = vm::setAptSearchQuery,
                onAptUpdate = vm::runAptUpdate,
                onAptUpgrade = vm::runAptUpgrade,
                onInstallPackage = vm::installAptPackage,
                onRemovePackage = vm::removeAptPackage,
                onShowPackageInfo = vm::showAptPackageInfo,
            )
        }

        composable<InfinityRoute.FileManager> {
            LaunchedEffect(Unit) { vm.refreshFileDirectory() }
            FileManagerScreen(
                installedDistros = environments,
                selectedDistro = fmDistro,
                currentPath = fmPath,
                entries = fmEntries,
                sharedEntries = fmSharedEntries,
                filePreview = fmPreview,
                statusMessage = fmStatus,
                onSelectDistro = vm::selectFileManagerDistro,
                onNavigateToPath = vm::navigateFileDirectory,
                onNavigateUp = vm::navigateFileUp,
                onCreateFolder = vm::createFileFolder,
                onPreviewFile = vm::previewFile,
                onDismissPreview = vm::dismissFilePreview,
                onDeleteEntry = vm::deleteFileEntry,
                onLinkSharedFolder = vm::linkSharedFolder,
                onImportSharedFile = vm::importSharedFile,
            )
        }

        composable<InfinityRoute.Sessions> {
            SessionsScreen(
                installedDistros = environments,
                sessions = sessions,
                activeSessionId = activeSessionId,
                onCreateSession = { distro ->
                    vm.launchDistroTerminal(distro, forceNew = true)
                    onNavigateTopLevel(InfinityRoute.Terminal)
                },
                onOpenSession = { sessionId ->
                    vm.selectTerminalSession(sessionId)
                    onNavigateTopLevel(InfinityRoute.Terminal)
                },
                onCloseSession = vm::closeTerminalSession,
            )
        }

        composable<InfinityRoute.Settings> {
            SettingsScreen(
                settings = settings,
                environments = environments,
                backupsCount = backups.size,
                backupsTotalBytes = backups.sumOf { it.sizeBytes },
                onSetDarkTheme = vm::setDarkTheme,
                onSetFontSize = vm::setTerminalFontSize,
                onSetFontFamily = vm::setTerminalFontFamily,
                onSetColorScheme = vm::setTerminalColorScheme,
                onSetScrollback = vm::setScrollbackLines,
                onSetKeepSessions = vm::setKeepSessions,
                onSetExtraKeyboard = vm::setExtraKeyboard,
                onSetBellSound = vm::setBellSound,
                onOpenDistroManagement = { onNavigateTopLevel(InfinityRoute.Distributions) },
            )
        }
    }
}
