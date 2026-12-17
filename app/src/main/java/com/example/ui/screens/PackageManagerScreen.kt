package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.local.db.PackageCacheEntity
import com.example.domain.model.DistroId
import com.example.ui.components.InfinityEmptyState
import com.example.ui.components.InfinityScreenHeader
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityAccent
import com.example.ui.theme.InfinityBackground
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySuccess
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PackageManagerScreen(
    installedDistros: Map<DistroId, DistroEnvironmentEntity>,
    selectedDistro: DistroId,
    searchQuery: String,
    packages: List<PackageCacheEntity>,
    aptLogs: List<String>,
    isBusy: Boolean,
    onSelectDistro: (DistroId) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAptUpdate: () -> Unit,
    onAptUpgrade: () -> Unit,
    onInstallPackage: (String) -> Unit,
    onRemovePackage: (String) -> Unit,
    onShowPackageInfo: (PackageCacheEntity) -> Unit,
) {
    val installedList = DistroId.entries.filter { installedDistros[it]?.isInstalled == true }
    var installInput by remember { mutableStateOf("") }
    var infoPkg by remember { mutableStateOf<PackageCacheEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
                .padding(horizontal = InfinityDimens.ScreenPadding, vertical = 10.dp),
        ) {
            InfinityScreenHeader(
                title = "APT Package Manager",
                subtitle = "Executes APT exclusively inside the selected Linux environment — never against Android.",
                modifier = Modifier.padding(bottom = 8.dp),
            )

            if (installedList.isEmpty()) {
                InfinityEmptyState(
                    icon = Icons.Outlined.Inventory2,
                    title = "No Linux Distribution Installed",
                    description = "Install Ubuntu or Kali Linux from Distributions to manage APT packages.",
                    accentColor = InfinityPrimary,
                )
                return@Column
            }

            // Compact Environment Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                installedList.forEach { distro ->
                    val selected = distro == selectedDistro
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectDistro(distro) },
                        label = {
                            Text(
                                text = "${distro.displayName} APT",
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = distro.brandColor().copy(alpha = 0.25f),
                            selectedLabelColor = distro.brandColor(),
                        ),
                        modifier = Modifier.testTag("apt_distro_${distro.id}"),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Equal-sized Update & Upgrade Buttons Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
            ) {
                Button(
                    onClick = onAptUpdate,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("apt_update_button"),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("apt update", fontSize = 13.sp, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onAptUpgrade,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("apt_upgrade_button"),
                ) {
                    Icon(Icons.Outlined.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("apt upgrade", fontSize = 13.sp, maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))

            // Horizontally aligned Install Input & Download Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
            ) {
                OutlinedTextField(
                    value = installInput,
                    onValueChange = { installInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    label = { Text("Install package (e.g. curl, git, nmap)", fontSize = 12.sp) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apt_install_input"),
                )
                Button(
                    onClick = {
                        if (installInput.isNotBlank()) {
                            onInstallPackage(installInput.trim())
                            installInput = ""
                        }
                    },
                    enabled = !isBusy && installInput.isNotBlank(),
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = selectedDistro.brandColor(), contentColor = Color.White),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(48.dp)
                        .testTag("apt_install_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = "Install package",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Compact Search Packages Field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text("Search ${selectedDistro.displayName} packages (${packages.size})", fontSize = 12.sp) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apt_search_input"),
            )

            // Package Operation Console Output
            if (aptLogs.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 96.dp)
                        .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
                        .background(InfinityBackground)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(InfinityDimens.CornerMedium))
                        .padding(8.dp),
                ) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
                        items(aptLogs) { line ->
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = InfinityAccent,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Scrollable Compact Package List
            if (packages.isEmpty()) {
                InfinityEmptyState(
                    icon = Icons.Outlined.Inventory2,
                    title = "No Packages Found",
                    description = if (searchQuery.isBlank()) {
                        "Run apt update above to sync package lists for ${selectedDistro.displayName}."
                    } else {
                        "No cached packages match \"$searchQuery\"."
                    },
                    accentColor = InfinitySecondary,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(packages, key = { it.id }) { pkg ->
                        val isInstalledPkg = pkg.status.contains("installed", ignoreCase = true)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight()
                                .clickable {
                                    infoPkg = pkg
                                    onShowPackageInfo(pkg)
                                }
                                .testTag("pkg_card_${pkg.packageName}"),
                            shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .padding(start = InfinityDimens.CardPadding, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .wrapContentHeight(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = pkg.packageName,
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.align(Alignment.CenterVertically),
                                        )
                                        CompactPackageStatusBadge(
                                            installed = isInstalledPkg,
                                            modifier = Modifier.align(Alignment.CenterVertically),
                                        )
                                    }
                                    Text(
                                        text = "${pkg.version} • ${pkg.architecture} • ${pkg.section}",
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = pkg.description,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        infoPkg = pkg
                                        onShowPackageInfo(pkg)
                                    },
                                    modifier = Modifier.testTag("pkg_info_${pkg.packageName}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = "Package info",
                                        tint = InfinitySecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                if (isInstalledPkg) {
                                    IconButton(
                                        onClick = { onRemovePackage(pkg.packageName) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("pkg_remove_${pkg.packageName}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Remove package",
                                            tint = InfinityError,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { onInstallPackage(pkg.packageName) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("pkg_install_${pkg.packageName}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Download,
                                            contentDescription = "Install package",
                                            tint = InfinityPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    infoPkg?.let { pkg ->
        AlertDialog(
            onDismissRequest = { infoPkg = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(pkg.packageName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Distribution: ${selectedDistro.displayName}")
                    Text("Version: ${pkg.version}")
                    Text("Architecture: ${pkg.architecture}")
                    Text("Section: ${pkg.section}")
                    Text("Status: ${pkg.status}")
                    Text("Installed Size: ${pkg.installedSizeKb} KB")
                    Spacer(Modifier.height(6.dp))
                    Text(pkg.description, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { infoPkg = null }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun CompactPackageStatusBadge(
    installed: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (installed) InfinitySuccess else InfinitySecondary
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.38f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = if (installed) "Installed" else "Available",
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
            )
        }
    }
}
