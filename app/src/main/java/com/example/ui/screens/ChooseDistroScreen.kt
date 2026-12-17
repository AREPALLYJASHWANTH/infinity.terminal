package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.ui.components.DistroEmblem
import com.example.ui.components.TechTagChip
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityAccent
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary

@Composable
fun ChooseDistroScreen(
    selectedDistros: Set<DistroId>,
    installedDistros: Set<DistroId>,
    availableStorageBytes: Long,
    onToggleDistro: (DistroId) -> Unit,
    onInstallSelected: () -> Unit,
    onSkipForNow: () -> Unit,
) {
    val selectedCount = selectedDistros.size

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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(InfinityDimens.CornerLarge))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(InfinityDimens.CornerLarge),
                        ),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_terminal_hero_banner_1797518489032),
                        contentDescription = "Infinity Terminal hero banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x66080910),
                                        Color(0xEB080910),
                                    ),
                                ),
                            )
                            .padding(InfinityDimens.ScreenPadding),
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Infinity Terminal",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Choose your isolated Linux environment",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InfinityAccent,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Choose a Linux Distribution",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Install Ubuntu 24.04 LTS, Kali Linux, or both independently with separate ARM64 root filesystems.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(InfinityDimens.CornerMedium),
                        )
                        .padding(horizontal = InfinityDimens.CardPadding, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storage,
                        contentDescription = "Available storage",
                        tint = InfinitySecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Internal free space: ${StorageLayoutManager.formatBytes(availableStorageBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                DistroId.entries.forEach { distro ->
                    val isSelected = distro in selectedDistros
                    val isInstalled = distro in installedDistros
                    DistroSelectionCard(
                        distro = distro,
                        selected = isSelected,
                        alreadyInstalled = isInstalled,
                        onToggle = { onToggleDistro(distro) },
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Button(
                        onClick = onInstallSelected,
                        enabled = selectedCount > 0,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = InfinityPrimary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("install_selected_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (selectedCount > 0) "Install Selected ($selectedCount)" else "Install Selected",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    OutlinedButton(
                        onClick = onSkipForNow,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("skip_for_now_button"),
                    ) {
                        Text(
                            text = "Skip for Now",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DistroSelectionCard(
    distro: DistroId,
    selected: Boolean,
    alreadyInstalled: Boolean,
    onToggle: () -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) InfinityPrimary else MaterialTheme.colorScheme.outline,
        animationSpec = tween(220),
        label = "distro_border",
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            InfinityPrimary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(220),
        label = "distro_bg",
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .then(
                if (selected) {
                    Modifier.shadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(InfinityDimens.CornerLarge),
                        ambientColor = InfinityPrimary,
                        spotColor = InfinityPrimary,
                    )
                } else {
                    Modifier
                },
            )
            .clip(RoundedCornerShape(InfinityDimens.CornerLarge))
            .clickable(onClick = onToggle)
            .testTag("distro_card_${distro.id}"),
        shape = RoundedCornerShape(InfinityDimens.CornerLarge),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(InfinityDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                DistroEmblem(distro = distro, size = 48.dp)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = distro.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Text(
                            text = distro.version,
                            style = MaterialTheme.typography.labelMedium,
                            color = distro.brandColor(),
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                    Text(
                        text = if (alreadyInstalled) {
                            "Already installed • Select to reinstall"
                        } else {
                            "~${distro.estimatedDownloadMb} MB rootfs download"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = InfinityPrimary,
                        uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkmarkColor = Color.White,
                    ),
                    modifier = Modifier.testTag("distro_checkbox_${distro.id}"),
                )
            }

            Text(
                text = distro.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TechTagChip(label = distro.architecture, accentColor = distro.brandColor())
                    TechTagChip(label = distro.packageManager, accentColor = InfinitySecondary)
                }

                AnimatedVisibility(visible = selected) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(InfinityPrimary)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "${distro.displayName} selected",
                            tint = Color.White,
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape),
                        )
                        Text(
                            text = "Selected",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
