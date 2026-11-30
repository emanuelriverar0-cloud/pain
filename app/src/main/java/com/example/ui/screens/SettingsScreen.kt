package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.asm.engine.AsmSyntaxHighlighter
import com.example.asm.engine.SyntaxTheme
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.Endianness
import com.example.asm.model.NumberBase
import com.example.data.local.AsmProjectEntity
import com.example.data.local.SyncLogEntity
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.DisciplineProfile
import com.example.data.preferences.IdeSettings
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.InstructionGuideDialog
import com.example.ui.components.NewProjectDialog
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroObsidian
import com.example.ui.theme.HeroRose
import com.example.ui.theme.HeroViolet
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: IdeSettings,
    activeProject: AsmProjectEntity?,
    syncLogs: List<SyncLogEntity>,
    isSyncing: Boolean,
    onApplyDiscipline: (DisciplineProfile) -> Unit,
    onUpdateSettings: ((IdeSettings) -> IdeSettings) -> Unit,
    onPickLocalSyncFolder: () -> Unit,
    onClearSyncFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onExportActiveAsm: () -> Unit,
    onCreateProject: (name: String, arch: CpuArchitecture, desc: String) -> Unit,
    onImportProject: () -> Unit,
    onShareActiveProject: () -> Unit,
    onReplayIntro: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isEs = settings.language == AppLanguage.ES
    val dateFmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Project Management Actions (New, Import, Share)
            item {
                HeroGlassCard {
                    Text(
                        text = if (isEs) "Gestión de Proyectos" else "Project Actions",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isEs)
                            "Crea un proyecto nuevo, importa archivos .asm/.s o comparte el proyecto actual."
                        else
                            "Create a new project, import .asm/.s files, or share the active project.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { showNewProjectDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_new_project_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Proyecto Nuevo" else "New Project")
                        }
                        OutlinedButton(
                            onClick = onImportProject,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_import_project_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Importar Proyecto" else "Import Project")
                        }
                        OutlinedButton(
                            onClick = onShareActiveProject,
                            enabled = activeProject != null,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_share_project_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Compartir Proyecto" else "Share Project")
                        }
                    }
                }
            }
            // Multidisciplinary Profiles
            item {
                HeroGlassCard(borderColor = HeroCyan.copy(alpha = 0.45f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = HeroCyan)
                        Text(
                            text = if (isEs) "Ajustes Multidisciplinarios" else "Multidisciplinary Profiles",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isEs)
                            "Adapta automáticamente arquitectura, base numérica, opcodes hex y ritmo del debugger según tu disciplina."
                        else
                            "Automatically adapts target CPU, number base, inline hex, and debugger speed for your workflow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DisciplineProfile.entries.forEach { profile ->
                            val selected = settings.disciplineProfile == profile
                            Surface(
                                onClick = { onApplyDiscipline(profile) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) HeroCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) HeroCyan else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discipline_${profile.id}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isEs) profile.labelEs else profile.labelEn,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) HeroCyan else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = profile.recommendedArch.shortBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeroEmerald
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (isEs) profile.summaryEs else profile.summaryEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Local Synchronization (SAF)
            item {
                HeroGlassCard(borderColor = HeroEmerald.copy(alpha = 0.45f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null, tint = HeroEmerald)
                        Text(
                            text = if (isEs) "Sincronización Local de Proyectos" else "Local Project Synchronization",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (settings.syncFolderName != null) {
                            "${if (isEs) "Carpeta vinculada" else "Linked folder"}: ${settings.syncFolderName}"
                        } else {
                            if (isEs) "Modo espejo interno activo. Vincula una carpeta del dispositivo para exportar e importar .asm/.s y .asmproj.json."
                            else "Internal mirror active. Link a device folder to sync .asm/.s and .asmproj.json files."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.syncFolderName != null) HeroEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickLocalSyncFolder,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_sync_folder_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Vincular Carpeta" else "Link Folder")
                        }
                        OutlinedButton(
                            onClick = onSyncNow,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_sync_now_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Sincronizar" else "Sync Now")
                        }
                    }

                    if (activeProject != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onExportActiveAsm,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_export_asm_button")
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isEs) "Exportar '${activeProject.name}.asm'"
                                else "Export '${activeProject.name}.asm'"
                            )
                        }
                    }

                    if (settings.syncFolderUri != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onClearSyncFolder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isEs) "Desvincular Carpeta Externa" else "Unlink External Folder")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        title = if (isEs) "Auto-sincronizar al guardar código" else "Auto-sync on code save",
                        checked = settings.autoSyncOnSave,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoSyncOnSave = v) } },
                        tag = "switch_auto_sync"
                    )
                }
            }

            // Syntax Highlighting & Editor Appearance
            item {
                HeroGlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = HeroViolet)
                        Text(
                            text = if (isEs) "Editor y Resaltado de Sintaxis" else "Editor & Syntax Highlighting",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    val isClassicTerminal = settings.syntaxTheme == SyntaxTheme.CLASSIC_TERMINAL
                    SettingSwitchRow(
                        title = if (isEs) "Modo Classic Terminal (Monocromo)" else "Classic Terminal Mode (Monochrome)",
                        checked = isClassicTerminal,
                        onCheckedChange = { useClassic ->
                            onUpdateSettings {
                                it.copy(
                                    syntaxTheme = if (useClassic) SyntaxTheme.CLASSIC_TERMINAL else SyntaxTheme.PREMIUM_CYBER
                                )
                            }
                        },
                        tag = "switch_classic_terminal"
                    )
                    Text(
                        text = if (isClassicTerminal) {
                            if (isEs) "Alterna entre Cyan Premium y Classic Terminal (monocromo de alto contraste)."
                            else "Switch between Cyan Premium and Classic Terminal (high-contrast monochrome)."
                        } else {
                            if (isEs) "Activo: ${settings.syntaxTheme.label} · Activa para cambiar a Classic Terminal monocromo."
                            else "Active: ${settings.syntaxTheme.label} · Toggle on to switch to Classic Terminal monochrome."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(8.dp))
                    val previewCode = remember {
                        "section .text\nmov rax, 0x10 ; bp"
                    }
                    val previewAnnotated = remember(previewCode, settings.syntaxTheme) {
                        AsmSyntaxHighlighter.highlight(
                            text = previewCode,
                            architecture = CpuArchitecture.X86_64,
                            theme = settings.syntaxTheme
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = settings.syntaxTheme.editorBackground ?: HeroObsidian,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("syntax_theme_preview")
                    ) {
                        Text(
                            text = previewAnnotated,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (isEs) "Tema de Sintaxis" else "Syntax Theme",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SyntaxTheme.entries.forEach { theme ->
                            val chipLabelColor = if (!settings.darkTheme && theme.opcode.luminance() > 0.7f) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                theme.opcode
                            }
                            FilterChip(
                                selected = settings.syntaxTheme == theme,
                                onClick = { onUpdateSettings { it.copy(syntaxTheme = theme) } },
                                label = { Text(theme.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (!settings.darkTheme && theme.opcode.luminance() > 0.7f) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        theme.opcode.copy(alpha = 0.2f)
                                    },
                                    selectedLabelColor = chipLabelColor
                                ),
                                modifier = Modifier.testTag("syntax_theme_${theme.id}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${if (isEs) "Tamaño de fuente" else "Font size"}: ${settings.fontSizeSp}sp",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = settings.fontSizeSp.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v.roundToInt()) } },
                        valueRange = 11f..20f
                    )

                    SettingSwitchRow(
                        title = if (isEs) "Zoom al pellizcar pantalla" else "Pinch-to-zoom screen",
                        checked = settings.pinchToZoomEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(pinchToZoomEnabled = v) } },
                        tag = "switch_pinch_to_zoom"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val zoomPct = (settings.zoomScale * 100f).roundToInt()
                        Text(
                            text = "${if (isEs) "Zoom de pantalla (pellizcar)" else "Screen zoom (pinch)"}: $zoomPct%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        FilterChip(
                            selected = kotlin.math.abs(settings.zoomScale - 1.0f) < 0.03f,
                            onClick = { onUpdateSettings { it.copy(zoomScale = 1.0f) } },
                            label = { Text("100%") },
                            modifier = Modifier.testTag("settings_zoom_reset")
                        )
                    }
                    Slider(
                        value = settings.zoomScale,
                        onValueChange = { v -> onUpdateSettings { it.copy(zoomScale = v.coerceIn(0.65f, 2.20f)) } },
                        valueRange = 0.65f..2.20f,
                        modifier = Modifier.testTag("settings_zoom_slider")
                    )

                    Text(
                        text = if (isEs) "Tabulación (espacios)" else "Tab width",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 4, 8).forEach { spaces ->
                            FilterChip(
                                selected = settings.tabWidth == spaces,
                                onClick = { onUpdateSettings { it.copy(tabWidth = spaces) } },
                                label = { Text("$spaces esp") }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    SettingSwitchRow(
                        title = if (isEs) "Modo Oscuro" else "Dark Mode",
                        checked = settings.darkTheme,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(darkTheme = v) } },
                        tag = "switch_dark_theme"
                    )
                    SettingSwitchRow(
                        title = if (isEs) "Monitor de FPS y rapidez de lectura" else "FPS & read speed monitor",
                        checked = settings.showPerformanceHud,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showPerformanceHud = v) } },
                        tag = "switch_performance_hud"
                    )
                    SettingSwitchRow(
                        title = if (isEs) "Mostrar números de línea y breakpoints" else "Show line numbers & breakpoints",
                        checked = settings.showLineNumbers,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showLineNumbers = v) } },
                        tag = "switch_line_numbers"
                    )
                    SettingSwitchRow(
                        title = if (isEs) "Mostrar opcodes hex en línea" else "Show inline hex machine bytes",
                        checked = settings.showInlineHex,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showInlineHex = v) } },
                        tag = "switch_inline_hex"
                    )
                    SettingSwitchRow(
                        title = if (isEs) "Autocompletado inteligente de código" else "Smart code autocomplete",
                        checked = settings.autocompleteEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autocompleteEnabled = v) } },
                        tag = "switch_autocomplete"
                    )
                    SettingSwitchRow(
                        title = if (isEs) "Auto-indentación al saltar de línea" else "Auto-indent on new line",
                        checked = settings.autoIndent,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoIndent = v) } },
                        tag = "switch_auto_indent"
                    )
                    SettingSwitchRow(
                        title = if (isEs) "Barra rápida de atajos y registros" else "Quick shortcuts & register bar",
                        checked = settings.showShortcutBar,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showShortcutBar = v) } },
                        tag = "switch_shortcut_bar"
                    )
                }
            }

            // CPU Engine & Language
            item {
                HeroGlassCard {
                    Text(
                        text = if (isEs) "Arquitectura, Idioma y Motor VM" else "Architecture, Language & VM",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(10.dp))

                    Text(if (isEs) "Arquitectura por defecto" else "Default Architecture", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CpuArchitecture.entries.forEach { arch ->
                            FilterChip(
                                selected = settings.defaultArchitecture == arch,
                                onClick = { onUpdateSettings { it.copy(defaultArchitecture = arch) } },
                                label = { Text(arch.shortBadge) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(if (isEs) "Base numérica de registros" else "Register Number Base", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberBase.entries.forEach { base ->
                            FilterChip(
                                selected = settings.numberBase == base,
                                onClick = { onUpdateSettings { it.copy(numberBase = base) } },
                                label = { Text(base.name) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(if (isEs) "Endianness" else "Endianness", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Endianness.entries.forEach { end ->
                            FilterChip(
                                selected = settings.endianness == end,
                                onClick = { onUpdateSettings { it.copy(endianness = end) } },
                                label = { Text(end.name) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(if (isEs) "Idioma / Language" else "Language / Idioma", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { onUpdateSettings { it.copy(language = lang) } },
                                label = { Text(lang.label) },
                                modifier = Modifier.testTag("lang_chip_${lang.code}")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showGuideDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_guide_button")
                    ) {
                        Text(if (isEs) "Guía y Objetivo de ASM Studio" else "ASM Studio Instruction Guide")
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onReplayIntro,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("replay_intro_button")
                    ) {
                        Text(if (isEs) "Reproducir Intro ASM Studio" else "Replay Brand Reveal Intro")
                    }
                }
            }

            // Local Sync History Log
            item {
                Text(
                    text = if (isEs) "Registro de Sincronización Local" else "Local Sync Activity Log",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (syncLogs.isEmpty()) {
                item {
                    HeroGlassCard {
                        Text(
                            text = if (isEs) "Sin eventos de sincronización recientes." else "No recent sync events.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(syncLogs.take(10), key = { it.id }) { log ->
                    val statusColor = if (log.status == "SUCCESS") HeroEmerald else HeroRose
                    HeroGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(log.projectName, style = MaterialTheme.typography.titleSmall)
                            Surface(
                                color = statusColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = log.action,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = dateFmt.format(Date(log.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = HeroAmber
                        )
                    }
                }
            }
        }

        if (showNewProjectDialog) {
            NewProjectDialog(
                defaultArchitecture = settings.defaultArchitecture,
                isSpanish = isEs,
                onDismiss = { showNewProjectDialog = false },
                onConfirm = { name, chosenArch, desc ->
                    showNewProjectDialog = false
                    onCreateProject(name, chosenArch, desc)
                }
            )
        }

        if (showGuideDialog) {
            InstructionGuideDialog(
                isSpanish = isEs,
                onDismiss = { showGuideDialog = false }
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
