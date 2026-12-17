package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.storage.BackupArchiveInfo
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.terminal.TerminalSessionUiState
import com.example.ui.components.DistroEmblem
import com.example.ui.components.InfinityCard
import com.example.ui.components.InfinityEmptyState
import com.example.ui.components.InfinitySectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TechTagChip
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityAccent
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySuccess
import java.text.DateFormat
import java.util.Date

private data class RecentActivityEvent(
    val title: String,
    val detail: String,
    val timestampMs: Long,
    val icon: ImageVector,
    val accentColor: Color,
)

@Composable
fun HomeDashboardScreen(
    environments: Map<DistroId, DistroEnvironmentEntity>,
    activeSessions: List<TerminalSessionUiState>,
    backups: List<BackupArchiveInfo> = emptyList(),
    availableStorageBytes: Long,
    totalStorageBytes: Long,
    onLaunchDistro: (DistroId) -> Unit,
    onInstallDistro: (DistroId) -> Unit,
    onManageDistro: () -> Unit,
    onOpenSession: (String) -> Unit = { _ -> },
    onOpenTerminal: () -> Unit,
    onOpenPackageManager: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val installedList = DistroId.entries.filter { environments[it]?.isInstalled == true }
    val notInstalledList = DistroId.entries.filter { environments[it]?.isInstalled != true }
    val linuxUsedBytes = environments.values.sumOf { it.storageBytes }
    val usedFraction = if (totalStorageBytes > 0L) {
        ((totalStorageBytes - availableStorageBytes).toFloat() / totalStorageBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val recentEvents = remember(environments, activeSessions, backups) {
        buildList {
            environments.forEach { (distro, env) ->
                if (env.isInstalled && env.lastLaunchedEpochMs > 0L) {
                    add(
                        RecentActivityEvent(
                            title = "${distro.displayName} session launched",
                            detail = "${distro.architecture} • PRoot Bash",
                            timestampMs = env.lastLaunchedEpochMs,
                            icon = Icons.Outlined.Terminal,
                            accentColor = distro.brandColor(),
                        ),
                    )
                }
                if (env.isInstalled && env.installedAtEpochMs > 0L) {
                    add(
                        RecentActivityEvent(
                            title = "${distro.displayName} environment installed",
                            detail = StorageLayoutManager.formatBytes(env.storageBytes),
                            timestampMs = env.installedAtEpochMs,
                            icon = Icons.Outlined.Download,
                            accentColor = InfinitySuccess,
                        ),
                    )
                }
            }
            backups.take(3).forEach { backup ->
                add(
                    RecentActivityEvent(
                        title = "${backup.distro.displayName} backup archived",
                        detail = "${backup.file.name} (${StorageLayoutManager.formatBytes(backup.sizeBytes)})",
                        timestampMs = backup.createdAtMs,
                        icon = Icons.Outlined.Backup,
                        accentColor = InfinitySecondary,
                    ),
                )
            }
        }.sortedByDescending { it.timestampMs }.take(5)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(InfinityDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(InfinityDimens.SectionGap),
        ) {
            // Compact Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(InfinityDimens.CornerLarge))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(InfinityDimens.CornerLarge),
                    ),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_terminal_hero_banner_1797518489032),
                    contentDescription = "Infinity Terminal banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xF0080910), Color(0x99080910)),
                            ),
                        )
                        .padding(InfinityDimens.ScreenPadding),
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Infinity Terminal",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = "${installedList.size} Linux environment(s) • ${activeSessions.size} active session(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = InfinityAccent,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechTagChip(label = "ARM64", accentColor = InfinityPrimary)
                            TechTagChip(label = "PROOT", accentColor = InfinitySecondary)
                            TechTagChip(label = "PTY", accentColor = InfinitySuccess)
                        }
                    }
                }
            }

            // Section 1: Installed Linux Distributions
            Column(verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap)) {
                InfinitySectionHeader(
                    title = "Installed Linux Distributions",
                    subtitle = "Launch or manage isolated ARM64 environments",
                )

                if (installedList.isEmpty()) {
                    InfinityEmptyState(
                        icon = Icons.Outlined.Terminal,
                        title = "No Linux distribution installed yet",
                        description = "Install Ubuntu 24.04 LTS, Kali Linux, or both independently below.",
                        accentColor = InfinityPrimary,
                    )
                } else {
                    installedList.forEach { distro ->
                        val env = environments[distro]!!
                        InstalledDistroDashboardCard(
                            distro = distro,
                            env = env,
                            onLaunch = { onLaunchDistro(distro) },
                            onManage = onManageDistro,
                        )
                    }
                }

                if (notInstalledList.isNotEmpty()) {
                    notInstalledList.forEach { distro ->
                        AvailableDistroCard(
                            distro = distro,
                            onInstall = { onInstallDistro(distro) },
                        )
                    }
                }
            }

            // Section 2: Active Terminal Sessions
            Column(
                modifier = Modifier.testTag("dashboard_active_sessions_section"),
                verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
            ) {
                InfinitySectionHeader(
                    title = "Active Terminal Sessions",
                    subtitle = if (activeSessions.isEmpty()) {
                        "No shells currently running"
                    } else {
                        "${activeSessions.size} PTY session(s) ready"
                    },
                )

                if (activeSessions.isEmpty()) {
                    InfinityEmptyState(
                        icon = Icons.Outlined.Terminal,
                        title = "No Active Sessions",
                        description = if (installedList.isEmpty()) {
                            "Install Ubuntu or Kali Linux first to start an interactive Bash shell."
                        } else {
                            "Open a new shell from any installed distribution above."
                        },
                        accentColor = InfinitySecondary,
                        actionLabel = if (installedList.isNotEmpty()) "Open Terminal" else null,
                        onAction = if (installedList.isNotEmpty()) onOpenTerminal else null,
                    )
                } else {
                    InfinityCard {
                        activeSessions.forEachIndexed { index, session ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                                    .clickable { onOpenSession(session.sessionId) }
                                    .padding(vertical = 6.dp)
                                    .testTag("dashboard_session_${session.sessionId}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DistroEmblem(distro = session.distro, size = 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${session.runtimeModeLabel} • ${session.columns}x${session.rows} • ${session.lines.size} lines",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                StatusPill(
                                    text = if (session.isRunning) "Running" else "Exited",
                                    color = if (session.isRunning) InfinitySuccess else InfinityError,
                                )
                            }
                            if (index < activeSessions.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }

            // Section 3: Quick Launch Actions
            Column(verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap)) {
                InfinitySectionHeader(
                    title = "Quick Launch Actions",
                    subtitle = "Interactive shell, APT packages, files, and settings",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
                ) {
                    WorkspaceToolCard(
                        title = "Terminal Sessions",
                        subtitle = if (activeSessions.isEmpty()) "Open shell" else "${activeSessions.size} running",
                        icon = Icons.Outlined.Terminal,
                        accent = InfinityPrimary,
                        onClick = if (activeSessions.isNotEmpty()) onOpenSessions else onOpenTerminal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_sessions_card"),
                    )
                    WorkspaceToolCard(
                        title = "Package Manager",
                        subtitle = "APT (Ubuntu / Kali)",
                        icon = Icons.Outlined.Inventory2,
                        accent = InfinitySuccess,
                        onClick = onOpenPackageManager,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_packages_card"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
                ) {
                    WorkspaceToolCard(
                        title = "File Manager",
                        subtitle = "RootFS & Shared",
                        icon = Icons.Outlined.Folder,
                        accent = InfinitySecondary,
                        onClick = onOpenFileManager,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_files_card"),
                    )
                    WorkspaceToolCard(
                        title = "Settings",
                        subtitle = "Theme & Terminal",
                        icon = Icons.Outlined.Settings,
                        accent = InfinityAccent,
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_settings_card"),
                    )
                }
            }

            // Section 4: Storage Usage
            Column(verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap)) {
                InfinitySectionHeader(
                    title = "Storage Usage",
                    subtitle = "App-private Linux filesystems & internal storage",
                )

                InfinityCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
                                .background(InfinitySecondary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Storage,
                                contentDescription = "Storage",
                                tint = InfinitySecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Linux Environments: ${StorageLayoutManager.formatBytes(linuxUsedBytes)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Free internal space: ${StorageLayoutManager.formatBytes(availableStorageBytes)} / ${StorageLayoutManager.formatBytes(totalStorageBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { usedFraction },
                        color = InfinityPrimary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )

                    DistroId.entries.forEach { distro ->
                        val bytes = environments[distro]?.storageBytes ?: 0L
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "linux/${distro.id}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (environments[distro]?.isInstalled == true) {
                                    StorageLayoutManager.formatBytes(bytes)
                                } else {
                                    "Not installed"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Section 5: Recent Activity
            Column(verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap)) {
                InfinitySectionHeader(
                    title = "Recent Activity",
                    subtitle = "Latest environment installations, sessions, and backups",
                )

                if (recentEvents.isEmpty()) {
                    InfinityEmptyState(
                        icon = Icons.Outlined.History,
                        title = "No Recent Activity",
                        description = "Install or launch Ubuntu or Kali Linux to see environment history here.",
                        accentColor = InfinityAccent,
                        modifier = Modifier.testTag("dashboard_recent_activity_card"),
                    )
                } else {
                    InfinityCard(modifier = Modifier.testTag("dashboard_recent_activity_card")) {
                        recentEvents.forEachIndexed { index, event ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                                        .background(event.accentColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = event.icon,
                                        contentDescription = null,
                                        tint = event.accentColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = event.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(event.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (index < recentEvents.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledDistroDashboardCard(
    distro: DistroId,
    env: DistroEnvironmentEntity,
    onLaunch: () -> Unit,
    onManage: () -> Unit,
) {
    InfinityCard(
        modifier = Modifier.testTag("dashboard_installed_${distro.id}"),
        borderColor = distro.brandColor().copy(alpha = 0.45f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DistroEmblem(distro = distro, size = 46.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${distro.displayName} ${distro.version}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${distro.architecture} • ${StorageLayoutManager.formatBytes(env.storageBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = if (env.isRunning) "Running" else "Installed",
                color = if (env.isRunning) InfinitySecondary else InfinitySuccess,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = onLaunch,
                colors = ButtonDefaults.buttonColors(
                    containerColor = distro.brandColor(),
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("dashboard_launch_${distro.id}"),
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Launch")
            }

            OutlinedButton(
                onClick = onManage,
                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("dashboard_manage_${distro.id}"),
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Manage")
            }
        }
    }
}

@Composable
private fun AvailableDistroCard(
    distro: DistroId,
    onInstall: () -> Unit,
) {
    InfinityCard(
        modifier = Modifier.testTag("dashboard_available_${distro.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DistroEmblem(distro = distro, size = 44.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${distro.displayName} ${distro.version}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Not installed • ~${distro.estimatedDownloadMb} MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onInstall,
                colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(44.dp)
                    .testTag("dashboard_install_${distro.id}"),
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Install")
            }
        }
    }
}

@Composable
private fun WorkspaceToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InfinityCard(
        modifier = modifier.wrapContentHeight(),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
