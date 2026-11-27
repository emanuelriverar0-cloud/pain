package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "asm_projects")
data class AsmProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val architectureId: String,
    val sourceCode: String,
    val description: String,
    val breakpointsCsv: String = "",
    val completedSkillIdsCsv: String = "",
    val lastSyncStatus: String = "LOCAL_ONLY", // LOCAL_ONLY, SYNCED, MODIFIED
    val lastSyncedAt: Long = 0L,
    val contentHash: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_snapshots")
data class ProjectSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val label: String,
    val sourceCode: String,
    val architectureId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectName: String,
    val action: String, // PUSH, PULL, EXPORT, SNAPSHOT
    val status: String, // SUCCESS, ERROR
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)
