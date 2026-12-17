package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DistroEnvironmentDao {
    @Query("SELECT * FROM distro_environments ORDER BY distroId ASC")
    fun observeAll(): Flow<List<DistroEnvironmentEntity>>

    @Query("SELECT * FROM distro_environments WHERE distroId = :distroId")
    suspend fun getById(distroId: String): DistroEnvironmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DistroEnvironmentEntity)

    @Query("UPDATE distro_environments SET isRunning = :running WHERE distroId = :distroId")
    suspend fun setRunning(distroId: String, running: Boolean)

    @Query("UPDATE distro_environments SET storageBytes = :bytes WHERE distroId = :distroId")
    suspend fun updateStorageBytes(distroId: String, bytes: Long)

    @Query("UPDATE distro_environments SET sharedStorageUri = :uri WHERE distroId = :distroId")
    suspend fun updateSharedStorageUri(distroId: String, uri: String?)

    @Query("UPDATE distro_environments SET lastLaunchedEpochMs = :timestamp, isRunning = 1 WHERE distroId = :distroId")
    suspend fun markLaunched(distroId: String, timestamp: Long)

    @Query("DELETE FROM distro_environments WHERE distroId = :distroId")
    suspend fun deleteById(distroId: String)
}

@Dao
interface TerminalSessionDao {
    @Query("SELECT * FROM terminal_sessions ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<TerminalSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: TerminalSessionEntity)

    @Query("DELETE FROM terminal_sessions WHERE sessionId = :sessionId")
    suspend fun deleteById(sessionId: String)

    @Query("DELETE FROM terminal_sessions WHERE distroId = :distroId")
    suspend fun deleteByDistroId(distroId: String)

    @Query("UPDATE terminal_sessions SET isActive = :active WHERE sessionId = :sessionId")
    suspend fun setActive(sessionId: String, active: Boolean)
}

@Dao
interface PackageCacheDao {
    @Query("SELECT * FROM package_cache WHERE distroId = :distroId ORDER BY packageName ASC")
    fun observeByDistro(distroId: String): Flow<List<PackageCacheEntity>>

    @Query("SELECT * FROM package_cache WHERE distroId = :distroId AND (packageName LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%') ORDER BY packageName ASC")
    fun searchByDistro(distroId: String, query: String): Flow<List<PackageCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(packages: List<PackageCacheEntity>)

    @Query("DELETE FROM package_cache WHERE distroId = :distroId")
    suspend fun clearForDistro(distroId: String)
}
