package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DistroId
import com.example.domain.model.DistroInstallProgress
import com.example.domain.model.InstallStage
import com.example.domain.model.InstallStepStatus
import com.example.domain.model.InstallStepType
import com.example.ui.components.DistroEmblem
import com.example.ui.components.InfinityCard
import com.example.ui.components.StatusPill
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySuccess
import com.example.ui.theme.InfinityWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallingLinuxScreen(
    selectedDistros: List<DistroId>,
    installStates: Map<DistroId, DistroInstallProgress>,
    onPause: (DistroId) -> Unit,
    onResume: (DistroId) -> Unit,
    onRetry: (DistroId) -> Unit,
    onCancel: (DistroId) -> Unit,
    onBack: () -> Unit,
    onContinueToSummary: () -> Unit,
) {
    val progresses = selectedDistros.map { installStates[it] ?: DistroInstallProgress(it) }
    val allFinished = progresses.isNotEmpty() && progresses.none { it.isActive || it.stage == InstallStage.PAUSED || it.stage == InstallStage.IDLE }
    val anySucceeded = progresses.any { it.stage == InstallStage.COMPLETED }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Installing Linux",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("installer_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(InfinityDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
            ) {
                Text(
                    text = "Each selected distribution downloads, verifies SHA-256 integrity, and extracts into its own isolated ARM64 root filesystem.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                progresses.forEach { progress ->
                    DistroInstallerCard(
                        progress = progress,
                        onPause = { onPause(progress.distro) },
                        onResume = { onResume(progress.distro) },
                        onRetry = { onRetry(progress.distro) },
                        onCancel = { onCancel(progress.distro) },
                    )
                }

                if (allFinished || anySucceeded) {
                    Button(
                        onClick = onContinueToSummary,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (allFinished) InfinityPrimary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("continue_to_summary_button"),
                    ) {
                        Text(
                            text = if (allFinished) "Continue to Summary" else "View Partial Results",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DistroInstallerCard(
    progress: DistroInstallProgress,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val distro = progress.distro
    val statusColor = when (progress.stage) {
        InstallStage.COMPLETED -> InfinitySuccess
        InstallStage.FAILED -> InfinityError
        InstallStage.PAUSED, InstallStage.CANCELLED -> InfinityWarning
        else -> distro.brandColor()
    }

    val verificationSteps = progress.steps.filter {
        it.step == InstallStepType.DOWNLOAD_ROOTFS ||
            it.step == InstallStepType.VERIFY_SHA256
    }
    val extractionStep = progress.steps.firstOrNull {
        it.step == InstallStepType.EXTRACT_FILESYSTEM
    }
    val configurationSteps = progress.steps.filter {
        it.step != InstallStepType.DOWNLOAD_ROOTFS &&
            it.step != InstallStepType.VERIFY_SHA256 &&
            it.step != InstallStepType.EXTRACT_FILESYSTEM
    }

    InfinityCard(
        modifier = Modifier.testTag("installer_card_${distro.id}"),
        borderColor = statusColor.copy(alpha = 0.45f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DistroEmblem(distro = distro, size = 44.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${distro.displayName} ${distro.version}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = progress.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(
                text = "${(progress.progress * 100).toInt()}%",
                color = statusColor,
            )
        }

        LinearProgressIndicator(
            progress = { progress.progress.coerceIn(0f, 1f) },
            color = statusColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
        )

        if (progress.sourceLabel.isNotBlank() || progress.expectedSha256.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(InfinityDimens.CornerSmall),
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (progress.sourceLabel.isNotBlank()) {
                    Text(
                        text = "Source: ${progress.sourceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (progress.expectedSha256.isNotBlank()) {
                    val shaTag = if (progress.actualSha256.isNotBlank()) "Verified" else "Expected"
                    Text(
                        text = "SHA-256 ($shaTag): ${progress.expectedSha256.take(20)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (progress.actualSha256.isNotBlank()) InfinitySuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Verification checklist (Download & SHA-256 verification)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            verificationSteps.forEach { step ->
                InstallStepRow(step = step)
            }
        }

        // Extraction status immediately below SHA-256 verification checklist
        if (extractionStep != null) {
            InstallStepRow(step = extractionStep)
        }

        // Configuration checklist immediately below extraction status
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            configurationSteps.forEach { step ->
                InstallStepRow(step = step)
            }
        }

        if (progress.errorMessage != null) {
            Text(
                text = progress.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = InfinityError,
            )
        }

        if (progress.canPause || progress.canResume || progress.canCancel || progress.canRetry) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (progress.canPause) {
                    OutlinedButton(
                        onClick = onPause,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("pause_${distro.id}_button"),
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pause")
                    }
                }
                if (progress.canResume) {
                    Button(
                        onClick = onResume,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("resume_${distro.id}_button"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Resume")
                    }
                }
                if (progress.canCancel) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        border = BorderStroke(1.dp, InfinityError.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("cancel_${distro.id}_button"),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = InfinityError, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Cancel", color = InfinityError)
                    }
                }
                if (progress.canRetry) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("retry_${distro.id}_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Retry")
                    }
                }
            }
        }
    }
}

@Composable
private fun InstallStepRow(
    step: com.example.domain.model.InstallStepProgress,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        when (step.status) {
            InstallStepStatus.COMPLETED -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Completed",
                tint = InfinitySuccess,
                modifier = Modifier.size(16.dp),
            )
            InstallStepStatus.IN_PROGRESS -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = InfinityPrimary,
                modifier = Modifier.size(16.dp),
            )
            InstallStepStatus.FAILED -> Icon(
                imageVector = Icons.Filled.Error,
                contentDescription = "Failed",
                tint = InfinityError,
                modifier = Modifier.size(16.dp),
            )
            InstallStepStatus.CANCELLED -> Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Cancelled",
                tint = InfinityWarning,
                modifier = Modifier.size(16.dp),
            )
            InstallStepStatus.PENDING -> Box(
                modifier = Modifier
                    .size(16.dp)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline),
            )
        }
        Text(
            text = step.step.title,
            style = MaterialTheme.typography.bodySmall,
            color = if (step.status == InstallStepStatus.PENDING) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (step.detail.isNotBlank()) {
            Text(
                text = step.detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp),
            )
        }
    }
}
