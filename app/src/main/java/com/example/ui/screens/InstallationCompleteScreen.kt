package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.domain.model.DistroInstallProgress
import com.example.domain.model.InstallStage
import com.example.ui.components.DistroEmblem
import com.example.ui.components.InfinityCard
import com.example.ui.components.StatusPill
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySuccess
import com.example.ui.theme.InfinityWarning

@Composable
fun InstallationCompleteScreen(
    selectedDistros: List<DistroId>,
    installStates: Map<DistroId, DistroInstallProgress>,
    installedEnvironments: Map<DistroId, DistroEnvironmentEntity>,
    onLaunchDistro: (DistroId) -> Unit,
    onRetryDistro: (DistroId) -> Unit,
    onGoToDashboard: () -> Unit,
) {
    val allSucceeded = selectedDistros.all { distro ->
        installedEnvironments[distro]?.isInstalled == true || installStates[distro]?.stage == InstallStage.COMPLETED
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(InfinityDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (allSucceeded) Icons.Filled.CheckCircle else Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = if (allSucceeded) InfinitySuccess else InfinityWarning,
                        modifier = Modifier.size(32.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Installation Complete",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (allSucceeded) {
                                "Your selected Linux environments are configured and ready."
                            } else {
                                "Review each distribution's installation result below."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                selectedDistros.forEach { distro ->
                    val env = installedEnvironments[distro]
                    val progress = installStates[distro]
                    val isInstalled = env?.isInstalled == true || progress?.stage == InstallStage.COMPLETED
                    val isFailed = progress?.stage == InstallStage.FAILED

                    val statusColor = when {
                        isInstalled -> InfinitySuccess
                        isFailed -> InfinityError
                        else -> InfinityWarning
                    }
                    val statusLabel = when {
                        isInstalled -> "Installed"
                        isFailed -> "Failed"
                        progress?.stage == InstallStage.CANCELLED -> "Cancelled"
                        else -> "Pending"
                    }

                    InfinityCard(
                        modifier = Modifier.testTag("complete_card_${distro.id}"),
                        borderColor = statusColor.copy(alpha = 0.45f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            DistroEmblem(distro = distro, size = 46.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = distro.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (env != null && env.storageBytes > 0L) {
                                        "${distro.version} • ${StorageLayoutManager.formatBytes(env.storageBytes)}"
                                    } else {
                                        "${distro.version} • ${distro.architecture}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(text = statusLabel, color = statusColor)
                        }

                        if (!isInstalled && progress?.errorMessage != null) {
                            Text(
                                text = progress.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = InfinityError,
                            )
                        }

                        if (isInstalled) {
                            Button(
                                onClick = { onLaunchDistro(distro) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = distro.brandColor(),
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("launch_${distro.id}_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Launch ${distro.displayName}")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onRetryDistro(distro) },
                                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("retry_complete_${distro.id}_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Retry ${distro.displayName} Installation")
                            }
                        }
                    }
                }

                Button(
                    onClick = onGoToDashboard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InfinityPrimary,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("go_to_dashboard_button"),
                ) {
                    Icon(Icons.Filled.Dashboard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Go to Dashboard", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
