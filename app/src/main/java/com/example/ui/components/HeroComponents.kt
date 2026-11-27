package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.asm.model.CpuArchitecture
import com.example.data.local.ProjectSnapshotEntity
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun archAccentColor(arch: CpuArchitecture): Color = HeroCyan

@Composable
fun HeroGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, borderColor, shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Column(
        modifier = baseModifier.padding(14.dp),
        content = content
    )
}

@Composable
fun ArchBadgePill(
    architecture: CpuArchitecture,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = architecture.shortBadge,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SyncStatusChip(
    status: String,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    val (label, color, icon) = when (status) {
        "SYNCED" -> Triple(if (isSpanish) "Sincronizado" else "Synced", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.CheckCircle)
        "MODIFIED" -> Triple(if (isSpanish) "Modificado" else "Modified", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.Edit)
        else -> Triple(if (isSpanish) "Local" else "Local", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.CloudOff)
    }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewProjectDialog(
    defaultArchitecture: CpuArchitecture,
    isSpanish: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, arch: CpuArchitecture, description: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedArch by remember { mutableStateOf(defaultArchitecture) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isSpanish) "Nuevo Proyecto ASM" else "New ASM Project",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isSpanish) "Nombre del proyecto" else "Project name") },
                    placeholder = { Text("Ej: MatrixSort_x64") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_name_input")
                )
                Text(
                    text = if (isSpanish) "Arquitectura objetivo" else "Target architecture",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CpuArchitecture.entries.forEach { arch ->
                        val selected = arch == selectedArch
                        FilterChip(
                            selected = selected,
                            onClick = { selectedArch = arch },
                            label = { Text(arch.shortBadge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = archAccentColor(arch).copy(alpha = 0.22f),
                                selectedLabelColor = archAccentColor(arch)
                            ),
                            modifier = Modifier.testTag("arch_chip_${arch.id}")
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isSpanish) "Descripción (opcional)" else "Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_desc_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, selectedArch, description) },
                modifier = Modifier.testTag("confirm_new_project_button")
            ) {
                Text(if (isSpanish) "Crear" else "Create")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_new_project_button")
            ) {
                Text(if (isSpanish) "Cancelar" else "Cancel")
            }
        }
    )
}

@Composable
fun SnapshotHistoryDialog(
    projectName: String,
    snapshots: List<ProjectSnapshotEntity>,
    isSpanish: Boolean,
    onDismiss: () -> Unit,
    onCreateSnapshot: (String) -> Unit,
    onRestoreSnapshot: (ProjectSnapshotEntity) -> Unit
) {
    var label by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.History, contentDescription = null, tint = HeroCyan)
                Text(
                    text = if (isSpanish) "Snapshots: $projectName" else "Snapshots: $projectName",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        placeholder = { Text(if (isSpanish) "Etiqueta checkpoint..." else "Checkpoint label...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("snapshot_label_input")
                    )
                    Button(
                        onClick = {
                            onCreateSnapshot(label.ifBlank { "v${snapshots.size + 1}" })
                            label = ""
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_snapshot_button")
                    ) {
                        Text(if (isSpanish) "Guardar" else "Save")
                    }
                }
                if (snapshots.isEmpty()) {
                    Text(
                        text = if (isSpanish) "Aún no hay checkpoints locales para este proyecto." else "No local checkpoints yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(snapshots, key = { it.id }) { snap ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(snap.label, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = fmt.format(Date(snap.createdAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { onRestoreSnapshot(snap) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.Restore, contentDescription = "Restore", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSpanish) "Restaurar" else "Restore")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isSpanish) "Cerrar" else "Close")
            }
        }
    )
}
