package com.example.data.repository

import com.example.asm.engine.IsaKnowledgeBase
import com.example.asm.model.CpuArchitecture
import com.example.data.local.AsmDao
import com.example.data.local.AsmProjectEntity
import com.example.data.local.ProjectSnapshotEntity
import com.example.data.local.SyncLogEntity
import com.example.data.sync.LocalSyncManager
import com.example.data.sync.SyncReport
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ProjectRepository(
    private val dao: AsmDao,
    private val syncManager: LocalSyncManager
) {
    val projects: Flow<List<AsmProjectEntity>> = dao.observeProjects()
    val syncLogs: Flow<List<SyncLogEntity>> = dao.observeSyncLogs()

    fun observeSnapshots(projectId: String): Flow<List<ProjectSnapshotEntity>> =
        dao.observeSnapshots(projectId)

    suspend fun ensureSeedProjects() {
        val existing = dao.getAllProjectsOnce()
        if (existing.isNotEmpty()) return

        val now = System.currentTimeMillis()
        val seeds = listOf(
            AsmProjectEntity(
                id = "seed_x64_hello",
                name = "Kernel_Syscall_x64",
                architectureId = CpuArchitecture.X86_64.id,
                sourceCode = IsaKnowledgeBase.starterTemplate(CpuArchitecture.X86_64),
                description = "Ejemplo x86-64 con sys_write, aritmética IMUL y salida por consola.",
                contentHash = syncManager.computeHash(IsaKnowledgeBase.starterTemplate(CpuArchitecture.X86_64)),
                updatedAt = now,
                createdAt = now
            ),
            AsmProjectEntity(
                id = "seed_arm64_demo",
                name = "AArch64_SvcDemo",
                architectureId = CpuArchitecture.ARM64.id,
                sourceCode = IsaKnowledgeBase.starterTemplate(CpuArchitecture.ARM64),
                description = "Programa ARM64 con direccionamiento ADR y supervisor call SVC.",
                contentHash = syncManager.computeHash(IsaKnowledgeBase.starterTemplate(CpuArchitecture.ARM64)),
                updatedAt = now - 60_000,
                createdAt = now - 60_000
            ),
            AsmProjectEntity(
                id = "seed_riscv_demo",
                name = "RISCV_Pipeline",
                architectureId = CpuArchitecture.RISCV64.id,
                sourceCode = IsaKnowledgeBase.starterTemplate(CpuArchitecture.RISCV64),
                description = "Pipeline RISC-V RV64I con ECALL de cadena y enteros.",
                contentHash = syncManager.computeHash(IsaKnowledgeBase.starterTemplate(CpuArchitecture.RISCV64)),
                updatedAt = now - 120_000,
                createdAt = now - 120_000
            ),
            AsmProjectEntity(
                id = "seed_6502_matrix",
                name = "6502_PixelMatrix",
                architectureId = CpuArchitecture.MOS6502.id,
                sourceCode = IsaKnowledgeBase.starterTemplate(CpuArchitecture.MOS6502),
                description = "Dibuja en el framebuffer mapeado en memoria \$0200-\$023F y puerto \$FF00.",
                contentHash = syncManager.computeHash(IsaKnowledgeBase.starterTemplate(CpuArchitecture.MOS6502)),
                updatedAt = now - 180_000,
                createdAt = now - 180_000
            )
        )
        seeds.forEach { dao.upsertProject(it) }
    }

    suspend fun createProject(
        name: String,
        architecture: CpuArchitecture,
        description: String,
        initialCode: String = IsaKnowledgeBase.starterTemplate(architecture)
    ): AsmProjectEntity {
        val now = System.currentTimeMillis()
        val entity = AsmProjectEntity(
            id = "proj_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifEmpty { "Nuevo_${architecture.shortBadge}" },
            architectureId = architecture.id,
            sourceCode = initialCode,
            description = description.ifBlank { "Proyecto ${architecture.displayName}" },
            contentHash = syncManager.computeHash(initialCode),
            lastSyncStatus = "LOCAL_ONLY",
            updatedAt = now,
            createdAt = now
        )
        dao.upsertProject(entity)
        return entity
    }

    suspend fun saveProjectCode(
        project: AsmProjectEntity,
        newCode: String,
        breakpoints: Set<Int>
    ): AsmProjectEntity {
        val hash = syncManager.computeHash(newCode)
        val syncStatus = if (project.lastSyncedAt > 0L && hash != project.contentHash) "MODIFIED" else project.lastSyncStatus
        val updated = project.copy(
            sourceCode = newCode,
            breakpointsCsv = breakpoints.sorted().joinToString(","),
            contentHash = hash,
            lastSyncStatus = syncStatus,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertProject(updated)
        return updated
    }

    suspend fun updateProjectArchitecture(project: AsmProjectEntity, arch: CpuArchitecture): AsmProjectEntity {
        val updated = project.copy(
            architectureId = arch.id,
            lastSyncStatus = if (project.lastSyncedAt > 0L) "MODIFIED" else project.lastSyncStatus,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertProject(updated)
        return updated
    }

    suspend fun deleteProject(id: String) {
        dao.deleteProjectById(id)
    }

    suspend fun createSnapshot(project: AsmProjectEntity, label: String) {
        dao.insertSnapshot(
            ProjectSnapshotEntity(
                projectId = project.id,
                label = label.ifBlank { "Checkpoint" },
                sourceCode = project.sourceCode,
                architectureId = project.architectureId
            )
        )
        dao.insertSyncLog(
            SyncLogEntity(
                projectName = project.name,
                action = "SNAPSHOT",
                status = "SUCCESS",
                details = "Snapshot local '$label' guardado."
            )
        )
    }

    suspend fun syncAllWithLocalFolder(treeUri: String?): SyncReport {
        val projects = dao.getAllProjectsOnce()
        val report = syncManager.syncProjectsWithFolder(
            treeUriString = treeUri,
            projects = projects,
            onPullDiscovered = { name, arch, code, hash ->
                val entity = AsmProjectEntity(
                    id = "sync_${UUID.randomUUID().toString().take(8)}",
                    name = name,
                    architectureId = arch.id,
                    sourceCode = code,
                    description = "Importado desde carpeta local sincronizada",
                    lastSyncStatus = "SYNCED",
                    lastSyncedAt = System.currentTimeMillis(),
                    contentHash = hash
                )
                dao.upsertProject(entity)
            },
            onMarkSynced = { id, hash ->
                dao.getProjectById(id)?.let { current ->
                    dao.upsertProject(
                        current.copy(
                            lastSyncStatus = "SYNCED",
                            lastSyncedAt = System.currentTimeMillis(),
                            contentHash = hash
                        )
                    )
                }
            }
        )
        dao.insertSyncLog(
            SyncLogEntity(
                projectName = "Workspace (${projects.size})",
                action = if (report.pulledCount > 0) "PULL/PUSH" else "PUSH",
                status = if (report.errorCount == 0) "SUCCESS" else "ERROR",
                details = report.summary
            )
        )
        return report
    }

    suspend fun logExport(projectName: String, success: Boolean, details: String) {
        dao.insertSyncLog(
            SyncLogEntity(
                projectName = projectName,
                action = "EXPORT",
                status = if (success) "SUCCESS" else "ERROR",
                details = details
            )
        )
    }

    suspend fun logShare(projectName: String, success: Boolean, details: String) {
        dao.insertSyncLog(
            SyncLogEntity(
                projectName = projectName,
                action = "SHARE",
                status = if (success) "SUCCESS" else "ERROR",
                details = details
            )
        )
    }
}
