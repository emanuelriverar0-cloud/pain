package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.asm.engine.IsaKnowledgeBase
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.InstructionSpec
import com.example.asm.model.SkillChallenge
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.IdeSettings
import com.example.ui.components.ArchBadgePill
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.archAccentColor
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroViolet

@Composable
fun SkillsScreen(
    settings: IdeSettings,
    onLaunchChallenge: (SkillChallenge) -> Unit,
    onInsertInstructionInEditor: (InstructionSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEs = settings.language == AppLanguage.ES
    var selectedSection by remember { mutableIntStateOf(0) } // 0: Challenges, 1: ISA Reference, 2: Shortcuts
    var isaArchFilter by remember { mutableStateOf<CpuArchitecture?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val completedIds = settings.completedSkillIds

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Skills Mastery Header
            item {
                HeroGlassCard(borderColor = HeroViolet.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEs) "Habilidades y Atajos ASM" else "ASM Skills & Shortcuts",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = if (isEs)
                                    "Domina múltiples arquitecturas con retos verificados por VM, atajos y referencia ISA."
                                else
                                    "Master multiple CPU ISAs with VM-verified challenges, shortcuts, and reference.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = HeroAmber.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HeroAmber.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${settings.totalXp}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = HeroAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${completedIds.size}/${IsaKnowledgeBase.challenges.size} ${if (isEs) "Retos" else "Done"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedSection == 0,
                                onClick = { selectedSection = 0 },
                                label = { Text(if (isEs) "Retos Prácticos" else "Challenges") },
                                leadingIcon = { Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("skills_tab_challenges")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedSection == 1,
                                onClick = { selectedSection = 1 },
                                label = { Text(if (isEs) "Enciclopedia ISA" else "ISA Reference") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("skills_tab_isa")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedSection == 2,
                                onClick = { selectedSection = 2 },
                                label = { Text(if (isEs) "Atajos IDE" else "Shortcuts") },
                                leadingIcon = { Icon(Icons.Filled.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("skills_tab_shortcuts")
                            )
                        }
                    }
                }
            }

            when (selectedSection) {
                0 -> {
                    items(IsaKnowledgeBase.challenges, key = { it.id }) { ch ->
                        val completed = ch.id in completedIds
                        val accent = archAccentColor(ch.architecture)
                        HeroGlassCard(
                            borderColor = if (completed) HeroEmerald.copy(alpha = 0.65f) else accent.copy(alpha = 0.35f)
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
                                    ArchBadgePill(ch.architecture)
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = if (isEs) ch.difficulty.labelEs else ch.difficulty.labelEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (completed) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", tint = HeroEmerald, modifier = Modifier.size(18.dp))
                                    }
                                    Text(
                                        text = "+${ch.xpReward} XP",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HeroAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isEs) ch.titleEs else ch.titleEn,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isEs) ch.objectiveEs else ch.objectiveEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${if (isEs) "Pista" else "Hint"}: ${if (isEs) ch.hintEs else ch.hintEn}",
                                style = MaterialTheme.typography.labelSmall,
                                color = HeroCyan
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { onLaunchChallenge(ch) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = Color(0xFF090D16)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("launch_challenge_${ch.id}")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEs) "Cargar en Editor y Probar" else "Load in Editor & Test")
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(if (isEs) "Buscar mnemónico (MOV, LDR, ECALL, LDA...)" else "Search mnemonic...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("isa_search_input")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = isaArchFilter == null,
                                        onClick = { isaArchFilter = null },
                                        label = { Text(if (isEs) "Todas" else "All") }
                                    )
                                }
                                items(CpuArchitecture.entries) { arch ->
                                    FilterChip(
                                        selected = isaArchFilter == arch,
                                        onClick = { isaArchFilter = if (isaArchFilter == arch) null else arch },
                                        label = { Text(arch.shortBadge) }
                                    )
                                }
                            }
                        }
                    }

                    val filteredIsa = IsaKnowledgeBase.instructions.filter { spec ->
                        val matchesArch = isaArchFilter == null || isaArchFilter in spec.architectures
                        val q = searchQuery.trim()
                        val matchesQuery = q.isEmpty() ||
                            spec.mnemonic.contains(q, ignoreCase = true) ||
                            spec.summaryEs.contains(q, ignoreCase = true) ||
                            spec.category.contains(q, ignoreCase = true)
                        matchesArch && matchesQuery
                    }

                    items(filteredIsa, key = { "${it.mnemonic}_${it.syntax}" }) { spec ->
                        HeroGlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = spec.syntax,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = HeroCyan
                                    )
                                    Text(
                                        text = "${spec.category} · Flags: ${spec.flagsAffected}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HeroViolet
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onInsertInstructionInEditor(spec) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isEs) "Insertar" else "Insert")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (isEs) spec.summaryEs else spec.summaryEn,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.background,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = spec.example,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HeroEmerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = spec.architectures.joinToString(" · ") { it.shortBadge },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                else -> {
                    items(IsaKnowledgeBase.shortcuts, key = { it.keys }) { sc ->
                        HeroGlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isEs) sc.titleEs else sc.titleEn,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (isEs) sc.descriptionEs else sc.descriptionEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Surface(
                                    color = HeroCyan.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, HeroCyan.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = sc.keys,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HeroCyan,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
