package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.storage.BackupArchiveInfo
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.ui.components.DistroEmblem
import com.example.ui.components.InfinityCard
import com.example.ui.components.InfinityEmptyState
import com.example.ui.components.InfinityFeedbackBanner
import com.example.ui.components.InfinityScreenHeader
import com.example.ui.components.InfinitySectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TechTagChip
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySuccess
import java.text.DateFormat
import java.util.Date

@Composable
fun DistributionsScreen(
    environments: Map<DistroId, DistroEnvironmentEntity>,
    backups: List<BackupArchiveInfo>,
    statusMessage: String?,
    onInstallDistro: (DistroId) -> Unit,
    onLaunchDistro: (DistroId) -> Unit,
    onRepairDistro: (DistroId) -> Unit = onInstallDistro,
    onUpdateDistroPackages: (DistroId) -> Unit = {},
    onStopDistro: (DistroId) -> Unit,
    onUninstallDistro: (DistroId) -> Unit,
    onBackupDistro: (DistroId) -> Unit,
    onRestoreBackup: (BackupArchiveInfo) -> Unit,
    onDeleteBackup: (BackupArchiveInfo) -> Unit,
) {
    var pendingUninstall by remember { mutableStateOf<DistroId?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(InfinityDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
        ) {
            InfinityScreenHeader(
                title = "Linux Distributions",
                subtitle = "Manage Ubuntu 24.04 LTS and Kali Linux independently. Installing, repairing, backing up, or uninstalling one never affects the other.",
            )

            InfinityFeedbackBanner(message = statusMessage, accentColor = InfinitySecondary)

            DistroId.entries.forEach { distro ->
                val env = environments[distro]
                val isInstalled = env?.isInstalled == true
                DistroManagementCard(
                    distro = distro,
                    env = env,
                    isInstalled = isInstalled,
                    onInstall = { onInstallDistro(distro) },
                    onLaunch = { onLaunchDistro(distro) },
                    onRepair = { onRepairDistro(distro) },
                    onUpdate = { onUpdateDistroPackages(distro) },
                    onStop = { onStopDistro(distro) },
                    onBackup = { onBackupDistro(distro) },
                    onRequestUninstall = { pendingUninstall = distro },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            InfinitySectionHeader(
                title = "Environment Backups",
                subtitle = "Compressed rootfs snapshots stored in app-private storage",
            )

            if (backups.isEmpty()) {
                InfinityEmptyState(
                    icon = Icons.Outlined.Backup,
                    title = "No Backups Created Yet",
                    description = "Tap Backup on any installed distribution to archive its isolated root filesystem.",
                    accentColor = InfinitySecondary,
                )
            } else {
                backups.forEach { backup ->
                    InfinityCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DistroEmblem(distro = backup.distro, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${backup.distro.displayName} Backup",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${StorageLayoutManager.formatBytes(backup.sizeBytes)} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(backup.createdAtMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = { onRestoreBackup(backup) },
                                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(44.dp),
                            ) {
                                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Restore")
                            }
                            OutlinedButton(
                                onClick = { onDeleteBackup(backup) },
                                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                                border = BorderStroke(1.dp, InfinityError.copy(alpha = 0.45f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(44.dp),
                            ) {
                                Icon(Icons.Outlined.DeleteForever, contentDescription = "Delete backup", tint = InfinityError, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    pendingUninstall?.let { distro ->
        AlertDialog(
            onDismissRequest = { pendingUninstall = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Uninstall ${distro.displayName}?") },
            text = {
                Text("This permanently deletes ${distro.displayName}'s isolated filesystem (linux/${distro.id}). Any other installed distribution will remain completely untouched.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUninstallDistro(distro)
                        pendingUninstall = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityError, contentColor = Color.White),
                    modifier = Modifier.testTag("manage_confirm_uninstall_button"),
                ) {
                    Text("Uninstall")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUninstall = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun DistroManagementCard(
    distro: DistroId,
    env: DistroEnvironmentEntity?,
    isInstalled: Boolean,
    onInstall: () -> Unit,
    onLaunch: () -> Unit,
    onRepair: () -> Unit,
    onUpdate: () -> Unit,
    onStop: () -> Unit,
    onBackup: () -> Unit,
    onRequestUninstall: () -> Unit,
) {
    InfinityCard(
        modifier = Modifier.testTag("manage_card_${distro.id}"),
        borderColor = if (isInstalled) distro.brandColor().copy(alpha = 0.48f) else MaterialTheme.colorScheme.outline,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DistroEmblem(distro = distro, size = 48.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${distro.displayName} ${distro.version}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isInstalled && env != null) {
                        "Storage: ${StorageLayoutManager.formatBytes(env.storageBytes)} • /linux/${distro.id}"
                    } else {
                        distro.description
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = when {
                    env?.isRunning == true -> "Running"
                    isInstalled -> "Installed"
                    else -> "Not Installed"
                },
                color = when {
                    env?.isRunning == true -> InfinitySecondary
                    isInstalled -> InfinitySuccess
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TechTagChip(label = distro.architecture, accentColor = distro.brandColor())
            TechTagChip(label = distro.packageManager, accentColor = InfinitySecondary)
        }

        if (!isInstalled) {
            Button(
                onClick = onInstall,
                colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("manage_install_${distro.id}"),
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Install ${distro.displayName}")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onLaunch,
                    colors = ButtonDefaults.buttonColors(containerColor = distro.brandColor(), contentColor = Color.White),
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("manage_launch_${distro.id}"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Launch", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onUpdate,
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("manage_update_${distro.id}"),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Update", maxLines = 1)
                }

                if (env?.isRunning == true) {
                    OutlinedButton(
                        onClick = onStop,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("manage_stop_${distro.id}"),
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Stop", maxLines = 1)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRepair,
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("manage_repair_${distro.id}"),
                ) {
                    Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Repair", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onBackup,
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("manage_backup_${distro.id}"),
                ) {
                    Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Backup", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onRequestUninstall,
                    border = BorderStroke(1.dp, InfinityError.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("manage_uninstall_${distro.id}"),
                ) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = InfinityError, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Uninstall", color = InfinityError, maxLines = 1)
                }
            }
        }
    }
}
