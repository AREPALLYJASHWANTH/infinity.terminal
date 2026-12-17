package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "distro_environments")
data class DistroEnvironmentEntity(
    @PrimaryKey val distroId: String,
    val name: String,
    val version: String,
    val architecture: String,
    val isInstalled: Boolean = false,
    val isRunning: Boolean = false,
    val rootfsPath: String = "",
    val prootConfigPath: String = "",
    val storageBytes: Long = 0L,
    val sourceUrl: String = "",
    val sha256: String = "",
    val installedAtEpochMs: Long = 0L,
    val lastLaunchedEpochMs: Long = 0L,
    val sharedStorageUri: String? = null,
)

@Entity(tableName = "terminal_sessions")
data class TerminalSessionEntity(
    @PrimaryKey val sessionId: String,
    val distroId: String,
    val title: String,
    val createdAtEpochMs: Long,
    val workingDirectory: String = "/root",
    val isActive: Boolean = true,
    val columns: Int = 80,
    val rows: Int = 24,
)

@Entity(tableName = "package_cache")
data class PackageCacheEntity(
    @PrimaryKey val id: String,
    val distroId: String,
    val packageName: String,
    val version: String,
    val architecture: String,
    val status: String,
    val description: String,
    val installedSizeKb: Long,
    val section: String,
)
