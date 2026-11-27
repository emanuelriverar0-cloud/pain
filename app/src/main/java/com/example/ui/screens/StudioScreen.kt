package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.asm.model.CpuArchitecture
import com.example.data.local.AsmProjectEntity
import com.example.data.local.ProjectSnapshotEntity
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.IdeSettings
import com.example.ui.components.ArchBadgePill
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.SnapshotHistoryDialog
import com.example.ui.components.SyncStatusChip
import com.example.ui.components.archAccentColor
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroViolet

@Composable
fun StudioScreen(
    projects: List<AsmProjectEntity>,
    activeProject: AsmProjectEntity?,
    snapshots: List<ProjectSnapshotEntity>,
    settings: IdeSettings,
    isSyncing: Boolean,
    onOpenProjectInEditor: (AsmProjectEntity) -> Unit,
    onOpenProjectInDebugger: (AsmProjectEntity) -> Unit,
    onCreateProject: (name: String, arch: CpuArchitecture, desc: String) -> Unit,
    onDeleteProject: (AsmProjectEntity) -> Unit,
    onSyncNow: () -> Unit,
    onImportFile: () -> Unit,
    onExportProject: (AsmProjectEntity) -> Unit,
    onCreateSnapshot: (String) -> Unit,
    onRestoreSnapshot: (ProjectSnapshotEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEs = settings.language == AppLanguage.ES
    var selectedFilter by remember { mutableStateOf<CpuArchitecture?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var snapshotTarget by remember { mutableStateOf<AsmProjectEntity?>(null) }

    val filteredProjects = remember(projects, selectedFilter) {
        if (selectedFilter == null) projects
        else projects.filter { it.architectureId == selectedFilter!!.id }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = "ASM Studio Hero Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xB8090D16),
                                        Color(0xEB090D16)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = HeroCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, HeroCyan.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = if (isEs) settings.disciplineProfile.labelEs else settings.disciplineProfile.labelEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeroCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                color = HeroViolet.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, HeroViolet.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "${settings.totalXp} XP",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HeroViolet,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "ASM Studio",
                                style = MaterialTheme.typography.displaySmall,
                                color = Color(0xFFF8FAFC)
                            )
                            Text(
                                text = if (isEs)
                                    "IDE multi-arquitectura con ensamblador en tiempo real, debugger de memoria y sincronización local."
                                else
                                    "Multi-architecture Assembly IDE with live assembler, memory debugger, and local sync.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showNewDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HeroCyan,
                                    contentColor = Color(0xFF090D16)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hero_new_project_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEs) "Nuevo Proyecto" else "New Project")
                            }

                            OutlinedButton(
                                onClick = onSyncNow,
                                border = BorderStroke(1.dp, HeroEmerald.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HeroEmerald),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hero_sync_local_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = HeroEmerald
                                    )
                                } else {
                                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEs) "Sync Local" else "Local Sync")
                            }
                        }
                    }
                }
            }

            // Active Project Quick Resume
            if (activeProject != null) {
                val activeArch = CpuArchitecture.fromId(activeProject.architectureId)
                item {
                    HeroGlassCard(
                        borderColor = archAccentColor(activeArch).copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Memory,
                                    contentDescription = null,
                                    tint = archAccentColor(activeArch),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isEs) "Espacio Activo" else "Active Workspace",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = archAccentColor(activeArch)
                                )
                            }
                            SyncStatusChip(activeProject.lastSyncStatus, isEs)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeProject.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeArch.displayName} · ${activeProject.sourceCode.lines().size} líneas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ArchBadgePill(activeArch)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onOpenProjectInEditor(activeProject) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("resume_editor_button")
                            ) {
                                Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEs) "Abrir Editor" else "Open Editor")
                            }
                            OutlinedButton(
                                onClick = { onOpenProjectInDebugger(activeProject) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("resume_debugger_button")
                            ) {
                                Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEs) "Debugger RAM" else "RAM Debugger")
                            }
                        }
                    }
                }
            }

            // Section Header + Import Button + Architecture Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEs) "Proyectos Locales (${filteredProjects.size})" else "Local Projects (${filteredProjects.size})",
                            style = MaterialTheme.typography.titleLarge
                        )
                        OutlinedButton(
                            onClick = onImportFile,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("import_asm_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Importar .asm" else "Import .asm")
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedFilter == null,
                                onClick = { selectedFilter = null },
                                label = { Text(if (isEs) "Todas (${projects.size})" else "All (${projects.size})") },
                                modifier = Modifier.testTag("filter_all_arch")
                            )
                        }
                        items(CpuArchitecture.entries) { arch ->
                            val accent = archAccentColor(arch)
                            FilterChip(
                                selected = selectedFilter == arch,
                                onClick = { selectedFilter = if (selectedFilter == arch) null else arch },
                                label = { Text(arch.shortBadge) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.20f),
                                    selectedLabelColor = accent
                                ),
                                modifier = Modifier.testTag("filter_arch_${arch.id}")
                            )
                        }
                    }
                }
            }

            // Project List
            items(filteredProjects, key = { it.id }) { project ->
                val arch = CpuArchitecture.fromId(project.architectureId)
                val isCurrent = activeProject?.id == project.id
                HeroGlassCard(
                    borderColor = if (isCurrent) archAccentColor(arch).copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline,
                    onClick = { onOpenProjectInEditor(project) },
                    modifier = Modifier.testTag("project_card_${project.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = project.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        ArchBadgePill(arch)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SyncStatusChip(project.lastSyncStatus, isEs)
                            Text(
                                text = "${project.sourceCode.lines().size} L",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    onOpenProjectInEditor(project)
                                    snapshotTarget = project
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.History,
                                    contentDescription = if (isEs) "Snapshots locales" else "Local snapshots",
                                    tint = HeroCyan
                                )
                            }
                            IconButton(
                                onClick = { onExportProject(project) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.FileDownload,
                                    contentDescription = if (isEs) "Exportar archivo" else "Export file",
                                    tint = HeroEmerald
                                )
                            }
                            if (projects.size > 1) {
                                IconButton(
                                    onClick = { onDeleteProject(project) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = if (isEs) "Eliminar proyecto" else "Delete project",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        NewProjectDialog(
            defaultArchitecture = settings.defaultArchitecture,
            isSpanish = isEs,
            onDismiss = { showNewDialog = false },
            onConfirm = { name, arch, desc ->
                showNewDialog = false
                onCreateProject(name, arch, desc)
            }
        )
    }

    snapshotTarget?.let { target ->
        SnapshotHistoryDialog(
            projectName = target.name,
            snapshots = snapshots,
            isSpanish = isEs,
            onDismiss = { snapshotTarget = null },
            onCreateSnapshot = onCreateSnapshot,
            onRestoreSnapshot = {
                onRestoreSnapshot(it)
                snapshotTarget = null
            }
        )
    }
}
