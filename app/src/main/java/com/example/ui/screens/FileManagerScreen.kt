package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.storage.LinuxFileEntry
import com.example.data.storage.SharedStorageEntry
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.ui.components.InfinityCard
import com.example.ui.components.InfinityEmptyState
import com.example.ui.components.InfinityFeedbackBanner
import com.example.ui.components.InfinityScreenHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.InfinitySecondary
import com.example.ui.theme.InfinitySuccess
import com.example.ui.theme.InfinityWarning
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.DateFormat
import java.util.Date

private enum class FileSortOrder(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    MODIFIED("Modified"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileManagerScreen(
    installedDistros: Map<DistroId, DistroEnvironmentEntity>,
    selectedDistro: DistroId,
    currentPath: String,
    entries: List<LinuxFileEntry>,
    sharedEntries: List<SharedStorageEntry>,
    filePreview: Pair<String, String>?,
    statusMessage: String?,
    onSelectDistro: (DistroId) -> Unit,
    onNavigateToPath: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onPreviewFile: (LinuxFileEntry) -> Unit,
    onDismissPreview: () -> Unit,
    onDeleteEntry: (LinuxFileEntry) -> Unit,
    onLinkSharedFolder: (String) -> Unit,
    onImportSharedFile: (SharedStorageEntry) -> Unit,
) {
    val context = LocalContext.current
    val installedList = DistroId.entries.filter { installedDistros[it]?.isInstalled == true }
    val currentEnv = installedDistros[selectedDistro]

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showSharedPanel by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(FileSortOrder.NAME) }
    var pendingDelete by remember { mutableStateOf<LinuxFileEntry?>(null) }

    val filteredEntries = remember(entries, searchQuery, sortOrder) {
        val base = if (searchQuery.isBlank()) {
            entries
        } else {
            val q = searchQuery.trim().lowercase()
            entries.filter { it.name.lowercase().contains(q) }
        }
        when (sortOrder) {
            FileSortOrder.NAME -> base.sortedWith(
                compareByDescending<LinuxFileEntry> { it.isDirectory }.thenBy { it.name.lowercase() },
            )
            FileSortOrder.SIZE -> base.sortedWith(
                compareByDescending<LinuxFileEntry> { it.isDirectory }
                    .thenByDescending { it.sizeBytes }
                    .thenBy { it.name.lowercase() },
            )
            FileSortOrder.MODIFIED -> base.sortedWith(
                compareByDescending<LinuxFileEntry> { it.isDirectory }
                    .thenByDescending { it.lastModifiedMs }
                    .thenBy { it.name.lowercase() },
            )
        }
    }

    val breadcrumbs = remember(currentPath) {
        val segments = currentPath.trim('/').split('/').filter { it.isNotBlank() }
        buildList {
            add("root" to "/")
            var running = ""
            segments.forEach { seg ->
                running = "$running/$seg"
                add(seg to running)
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: SecurityException) {
                try {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                }
            }
            onLinkSharedFolder(uri.toString())
            showSharedPanel = true
        }
    }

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
                .padding(horizontal = InfinityDimens.ScreenPadding, vertical = InfinityDimens.ComponentGap),
            verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
        ) {
            InfinityScreenHeader(
                title = "File Manager",
                subtitle = "Browse isolated Linux root filesystems and SAF shared folders",
                trailing = if (currentEnv != null) {
                    {
                        StatusPill(
                            text = StorageLayoutManager.formatBytes(currentEnv.storageBytes),
                            color = InfinitySecondary,
                            showDot = false,
                        )
                    }
                } else {
                    null
                },
            )

            if (installedList.isEmpty()) {
                InfinityEmptyState(
                    icon = Icons.Outlined.FolderOff,
                    title = "No Linux Filesystem Available",
                    description = "Install Ubuntu or Kali Linux from Distributions to browse isolated root filesystems.",
                    accentColor = InfinityPrimary,
                )
                return@Column
            }

            // Distro Switcher + Shared Storage Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    installedList.forEach { distro ->
                        val selected = distro == selectedDistro
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectDistro(distro) },
                            label = { Text(distro.displayName, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = distro.brandColor().copy(alpha = 0.22f),
                                selectedLabelColor = distro.brandColor(),
                            ),
                            modifier = Modifier.testTag("fm_distro_${distro.id}"),
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (currentEnv?.sharedStorageUri != null) {
                            showSharedPanel = !showSharedPanel
                        } else {
                            folderPickerLauncher.launch(null)
                        }
                    },
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("fm_shared_storage_button"),
                ) {
                    Icon(Icons.Outlined.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(if (showSharedPanel) "Linux FS" else "Android Shared", fontSize = 12.sp, maxLines = 1)
                }
            }

            InfinityFeedbackBanner(message = statusMessage, accentColor = InfinitySecondary)

            if (!showSharedPanel) {
                // Interactive Breadcrumb Bar + Up + New Folder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(InfinityDimens.CornerMedium))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(InfinityDimens.CornerMedium))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onNavigateUp,
                        enabled = currentPath != "/",
                        modifier = Modifier.testTag("fm_up_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Parent directory")
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        breadcrumbs.forEachIndexed { idx, (label, path) ->
                            if (idx > 0) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            val isCurrent = idx == breadcrumbs.lastIndex
                            Surface(
                                shape = RoundedCornerShape(InfinityDimens.CornerSmall),
                                color = if (isCurrent) selectedDistro.brandColor().copy(alpha = 0.16f) else Color.Transparent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                                    .clickable { onNavigateToPath(path) }
                                    .testTag("fm_breadcrumb_$idx"),
                            ) {
                                Text(
                                    text = if (idx == 0) "/linux/${selectedDistro.id}" else label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) selectedDistro.brandColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showNewFolderDialog = true },
                        modifier = Modifier.testTag("fm_new_folder_button"),
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Create folder", tint = InfinityPrimary)
                    }
                }

                // Search + Sort Bar
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Filter ${entries.size} item(s) in directory", fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fm_search_input"),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Sort:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .padding(end = 2.dp),
                        )
                        FileSortOrder.entries.forEach { order ->
                            FilterChip(
                                selected = sortOrder == order,
                                onClick = { sortOrder = order },
                                label = { Text(order.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = InfinityPrimary.copy(alpha = 0.2f),
                                    selectedLabelColor = InfinityPrimary,
                                ),
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .testTag("fm_sort_${order.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            if (showSharedPanel) {
                InfinityCard(borderColor = InfinityPrimary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Android Shared Folder (SAF Bind)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = { folderPickerLauncher.launch(null) }) {
                            Text("Change Folder")
                        }
                    }
                    Text(
                        text = "Tap any file below to import safely into /root/shared inside ${selectedDistro.displayName}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (sharedEntries.isEmpty()) {
                    InfinityEmptyState(
                        icon = Icons.Outlined.SdStorage,
                        title = "Shared Folder Is Empty",
                        description = "Add files to your selected Android folder or tap Change Folder above.",
                        accentColor = InfinitySecondary,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(sharedEntries, key = { it.uriString }) { shared ->
                            InfinityCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = if (shared.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = if (shared.isDirectory) InfinitySecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(shared.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            if (shared.isDirectory) "Directory" else StorageLayoutManager.formatBytes(shared.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!shared.isDirectory) {
                                        Button(
                                            onClick = { onImportSharedFile(shared) },
                                            shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                                            colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary, contentColor = Color.White),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                            modifier = Modifier.height(44.dp),
                                        ) {
                                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Import")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (filteredEntries.isEmpty()) {
                InfinityEmptyState(
                    icon = Icons.Outlined.Folder,
                    title = if (searchQuery.isBlank()) "Empty Directory" else "No Matching Files",
                    description = if (searchQuery.isBlank()) {
                        "This directory has no visible files or subdirectories."
                    } else {
                        "No entries match \"$searchQuery\" in $currentPath."
                    },
                    accentColor = InfinitySecondary,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredEntries, key = { it.relativePath }) { entry ->
                        val perms = buildString {
                            append(if (entry.isDirectory) 'd' else '-')
                            append(if (entry.canRead) 'r' else '-')
                            append(if (entry.canWrite) 'w' else '-')
                            append(if (entry.canExecute) 'x' else '-')
                        }
                        val (fileIcon, iconTint) = resolveFileIconAndTint(entry, selectedDistro.brandColor())
                        val modifiedLabel = if (entry.lastModifiedMs > 0L) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(entry.lastModifiedMs))
                        } else {
                            ""
                        }
                        val detailLine = buildString {
                            append(perms)
                            append(" • ")
                            append(if (entry.isDirectory) "Directory" else StorageLayoutManager.formatBytes(entry.sizeBytes))
                            if (modifiedLabel.isNotBlank()) {
                                append(" • ")
                                append(modifiedLabel)
                            }
                        }

                        InfinityCard(
                            cornerRadius = InfinityDimens.CornerMedium,
                            contentPadding = 10.dp,
                            onClick = {
                                if (entry.isDirectory) {
                                    onNavigateToPath(entry.relativePath)
                                } else {
                                    onPreviewFile(entry)
                                }
                            },
                            modifier = Modifier.testTag("fm_entry_${entry.name}"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                                        .background(iconTint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = fileIcon,
                                        contentDescription = if (entry.isDirectory) "Directory" else "File",
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = detailLine,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { pendingDelete = entry },
                                    modifier = Modifier.testTag("fm_delete_${entry.name}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete ${entry.name}",
                                        tint = InfinityError.copy(alpha = 0.85f),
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

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete ${entry.name}?") },
            text = {
                Text(
                    if (entry.isDirectory) {
                        "This permanently deletes the directory ${entry.relativePath} and its contents inside ${selectedDistro.displayName}."
                    } else {
                        "This permanently deletes ${entry.relativePath} inside ${selectedDistro.displayName}."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEntry(entry)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityError, contentColor = Color.White),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Create Folder in ${selectedDistro.displayName}") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    label = { Text("Folder name") },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateFolder(newFolderName.trim())
                            newFolderName = ""
                            showNewFolderDialog = false
                        }
                    },
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    filePreview?.let { (name, content) ->
        AlertDialog(
            onDismissRequest = onDismissPreview,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(name) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = content.ifEmpty { "(empty file)" },
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissPreview) {
                    Text("Close")
                }
            },
        )
    }
}

private fun resolveFileIconAndTint(
    entry: LinuxFileEntry,
    distroColor: Color,
): Pair<ImageVector, Color> {
    if (entry.isDirectory) return Icons.Outlined.Folder to distroColor
    val lower = entry.name.lowercase()
    return when {
        lower.endsWith(".sh") || lower.endsWith(".py") || lower.endsWith(".pl") || lower.endsWith(".rb") || entry.canExecute ->
            Icons.Outlined.Terminal to InfinitySuccess
        lower.endsWith(".tar") || lower.endsWith(".gz") || lower.endsWith(".xz") || lower.endsWith(".zip") || lower.endsWith(".deb") ->
            Icons.Outlined.Archive to InfinityWarning
        lower.endsWith(".conf") || lower.endsWith(".json") || lower.endsWith(".yaml") || lower.endsWith(".yml") ||
            lower.endsWith(".xml") || lower.endsWith(".toml") || lower.endsWith(".list") || lower.endsWith(".md") ->
            Icons.Outlined.Code to InfinitySecondary
        else -> Icons.Outlined.Description to InfinityPrimary
    }
}
