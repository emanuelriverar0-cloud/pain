package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AsmDao {
    @Query("SELECT * FROM asm_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<AsmProjectEntity>>

    @Query("SELECT * FROM asm_projects")
    suspend fun getAllProjectsOnce(): List<AsmProjectEntity>

    @Query("SELECT * FROM asm_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): AsmProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: AsmProjectEntity)

    @Query("DELETE FROM asm_projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM project_snapshots WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 20")
    fun observeSnapshots(projectId: String): Flow<List<ProjectSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: ProjectSnapshotEntity)

    @Query("SELECT * FROM sync_logs ORDER BY timestamp DESC LIMIT 30")
    fun observeSyncLogs(): Flow<List<SyncLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSyncLog(log: SyncLogEntity)

    @Query("DELETE FROM sync_logs")
    suspend fun clearSyncLogs()
}
