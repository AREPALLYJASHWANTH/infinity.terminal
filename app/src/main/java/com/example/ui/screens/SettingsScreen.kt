package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.preferences.AppSettings
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.ui.components.DistroEmblem
import com.example.ui.components.InfinityCard
import com.example.ui.components.InfinityScreenHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.InfinityAccent
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySuccess
import com.example.ui.theme.TerminalPalettes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    environments: Map<DistroId, DistroEnvironmentEntity>,
    backupsCount: Int = 0,
    backupsTotalBytes: Long = 0L,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetFontSize: (Float) -> Unit,
    onSetFontFamily: (String) -> Unit,
    onSetColorScheme: (String) -> Unit,
    onSetScrollback: (Int) -> Unit,
    onSetKeepSessions: (Boolean) -> Unit,
    onSetExtraKeyboard: (Boolean) -> Unit,
    onSetBellSound: (Boolean) -> Unit,
    onOpenDistroManagement: () -> Unit,
) {
    var showAboutDialog by remember { mutableStateOf(false) }

    val fontFamilies = listOf("JetBrains Mono", "Space Grotesk", "System Mono")
    val scrollbackOptions = listOf(500, 1000, 2000, 5000, 10000)
    val totalRootfsBytes = environments.values.filter { it.isInstalled }.sumOf { it.storageBytes }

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
                title = "Settings",
                subtitle = "Customize appearance, PTY terminal, keyboard controls, and Linux environments",
            )

            // 1. Appearance & Themes
            SettingsGroupCard(title = "Appearance & Themes") {
                SettingsSwitchRow(
                    title = "Dark theme",
                    subtitle = if (settings.darkTheme) "Dark obsidian + neon purple" else "Light theme active",
                    checked = settings.darkTheme,
                    onCheckedChange = onSetDarkTheme,
                    testTag = "setting_dark_theme",
                )
            }

            // 2. Terminal Preferences
            SettingsGroupCard(title = "Terminal Preferences") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Terminal font size: ${settings.terminalFontSizeSp.toInt()} sp",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Slider(
                        value = settings.terminalFontSizeSp,
                        onValueChange = onSetFontSize,
                        valueRange = 10f..22f,
                        steps = 11,
                        colors = SliderDefaults.colors(
                            thumbColor = InfinityPrimary,
                            activeTrackColor = InfinityPrimary,
                        ),
                    )
                }

                Text(
                    text = "Terminal font family",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    fontFamilies.forEach { family ->
                        FilterChip(
                            selected = settings.terminalFontFamily == family,
                            onClick = { onSetFontFamily(family) },
                            label = { Text(family, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = InfinityPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = InfinityPrimary,
                            ),
                        )
                    }
                }

                Text(
                    text = "Terminal color scheme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TerminalPalettes.all.forEach { palette ->
                        FilterChip(
                            selected = settings.terminalColorScheme == palette.id,
                            onClick = { onSetColorScheme(palette.id) },
                            label = { Text(palette.name, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = InfinitySecondary.copy(alpha = 0.22f),
                                selectedLabelColor = InfinitySecondary,
                            ),
                        )
                    }
                }

                Text(
                    text = "Scrollback lines: ${settings.scrollbackLines}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    scrollbackOptions.forEach { lines ->
                        FilterChip(
                            selected = settings.scrollbackLines == lines,
                            onClick = { onSetScrollback(lines) },
                            label = { Text("$lines", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = InfinityPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = InfinityPrimary,
                            ),
                        )
                    }
                }

                SettingsSwitchRow(
                    title = "Bell sound",
                    subtitle = "Play audible bell tone on terminal BEL (0x07)",
                    checked = settings.bellSoundEnabled,
                    onCheckedChange = onSetBellSound,
                    testTag = "setting_bell_sound",
                )
            }

            // 3. Keyboard Settings
            SettingsGroupCard(title = "Keyboard Settings") {
                SettingsSwitchRow(
                    title = "Extra keyboard toolbar",
                    subtitle = "Show ESC, TAB, CTRL, ALT, SHIFT, and navigation keys",
                    checked = settings.extraKeyboardEnabled,
                    onCheckedChange = onSetExtraKeyboard,
                    testTag = "setting_extra_keyboard",
                )
            }

            // 4. Linux Environment Settings
            SettingsGroupCard(title = "Linux Environment Settings") {
                SettingsSwitchRow(
                    title = "Keep sessions",
                    subtitle = "Maintain foreground runtime service while sessions remain open",
                    checked = settings.keepSessions,
                    onCheckedChange = onSetKeepSessions,
                    testTag = "setting_keep_sessions",
                )

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

                DistroId.entries.forEach { distro ->
                    val env = environments[distro]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                            .clickable(onClick = onOpenDistroManagement)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DistroEmblem(distro = distro, size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${distro.displayName} environment",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (env?.isInstalled == true) {
                                    "Installed • ${StorageLayoutManager.formatBytes(env.storageBytes)}"
                                } else {
                                    "Not installed • Tap to install or configure"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(
                            text = if (env?.isInstalled == true) "Ready" else "Setup",
                            color = if (env?.isInstalled == true) InfinitySuccess else InfinitySecondary,
                            showDot = false,
                        )
                    }
                }
            }

            // 5. Storage & Backup
            SettingsGroupCard(title = "Storage & Backup") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Linux RootFS Footprint",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Total used across installed distributions: ${StorageLayoutManager.formatBytes(totalRootfsBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        text = StorageLayoutManager.formatBytes(totalRootfsBytes),
                        color = InfinityPrimary,
                        showDot = false,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Backup Archives",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "$backupsCount archive(s) • ${StorageLayoutManager.formatBytes(backupsTotalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenDistroManagement,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(44.dp),
                    ) {
                        Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Manage")
                    }
                }
            }

            // 6. About & Developer Information
            InfinityCard(
                modifier = Modifier.testTag("about_infinity_card"),
                onClick = { showAboutDialog = true },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
                            .background(InfinityAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = InfinityAccent, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "About Infinity Terminal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Version 1.0.0 • Developer Information (AREPALLY JASHWANTH)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showAboutDialog) {
        AboutInfinityDialog(onDismiss = { showAboutDialog = false })
    }
}

private data class DeveloperLinkItem(
    val id: String,
    val nameRes: Int,
    val descRes: Int,
    val iconRes: Int,
    val tintIcon: Boolean,
    val url: String,
)

@Composable
private fun AboutInfinityDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val links = remember {
        listOf(
            DeveloperLinkItem(
                id = "telegram",
                nameRes = R.string.dev_link_telegram_title,
                descRes = R.string.dev_link_telegram_desc,
                iconRes = R.drawable.ic_telegram,
                tintIcon = false,
                url = "https://t.me/Infinitycodesfree",
            ),
            DeveloperLinkItem(
                id = "youtube",
                nameRes = R.string.dev_link_youtube_title,
                descRes = R.string.dev_link_youtube_desc,
                iconRes = R.drawable.ic_youtube,
                tintIcon = false,
                url = "https://www.youtube.com/@InfinityCodeLabOfficial",
            ),
            DeveloperLinkItem(
                id = "github",
                nameRes = R.string.dev_link_github_title,
                descRes = R.string.dev_link_github_desc,
                iconRes = R.drawable.ic_github,
                tintIcon = true,
                url = "https://github.com/AREPALLYJASHWANTH/",
            ),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "About Infinity Terminal",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Infinity Terminal v1.0.0\n\n" +
                        "Native Android Linux terminal supporting independent Ubuntu 24.04 LTS and Kali Linux ARM64 environments, SHA-256 verified rootfs manifests, interactive PTY/Bash terminal sessions, isolated APT package management, and Scoped Storage integration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.developer_info_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InfinityAccent,
                    )
                    Text(
                        text = stringResource(R.string.developer_name),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    links.forEach { link ->
                        val platformName = stringResource(link.nameRes)
                        val platformDesc = stringResource(link.descRes)
                        DeveloperLinkCard(
                            name = platformName,
                            description = platformDesc,
                            iconRes = link.iconRes,
                            tintIcon = link.tintIcon,
                            testTag = "dev_link_${link.id}",
                            onClick = { openExternalUrl(context, link.url) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = InfinityAccent)
            }
        },
    )
}

@Composable
private fun DeveloperLinkCard(
    name: String,
    description: String,
    iconRes: Int,
    tintIcon: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        border = BorderStroke(1.dp, InfinityPrimary.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                    .background(InfinityPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (tintIcon) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = "$name icon",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Image(
                        painter = painterResource(id = iconRes),
                        contentDescription = "$name icon",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open $name link",
                tint = InfinityAccent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(
            context,
            context.getString(R.string.error_no_browser_app),
            Toast.LENGTH_SHORT,
        ).show()
    } catch (_: Exception) {
        Toast.makeText(
            context,
            context.getString(R.string.error_no_browser_app),
            Toast.LENGTH_SHORT,
        ).show()
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    InfinityCard {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = InfinityAccent,
        )
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = InfinityPrimary,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
