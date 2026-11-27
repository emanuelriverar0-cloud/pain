package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.asm.engine.AsmVisualTransformation
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DiagnosticSeverity
import com.example.asm.model.RamTelemetryPoint
import com.example.asm.model.VmState
import com.example.data.local.AsmProjectEntity
import com.example.data.local.ProjectSnapshotEntity
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.IdeSettings
import com.example.ui.components.InstructionGuideDialog
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.SnapshotHistoryDialog
import com.example.ui.components.TimelineRibbon
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroRose
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.AutocompleteSuggestion
import com.example.ui.viewmodel.CommentBreakpoint
import com.example.ui.viewmodel.EditorSearchState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EditorScreen(
    project: AsmProjectEntity?,
    projects: List<AsmProjectEntity>,
    editorValue: TextFieldValue,
    breakpoints: Set<Int>,
    compiledProgram: CompiledProgram?,
    vmState: VmState?,
    ramHistory: List<RamTelemetryPoint>,
    compilePulseId: Long,
    isRunning: Boolean,
    autocompleteHints: List<AutocompleteSuggestion>,
    searchState: EditorSearchState,
    commentBreakpoints: List<CommentBreakpoint>,
    snapshots: List<ProjectSnapshotEntity>,
    settings: IdeSettings,
    onEditorValueChange: (TextFieldValue) -> Unit,
    onSelectProject: (AsmProjectEntity) -> Unit,
    onCreateProject: (name: String, arch: CpuArchitecture, desc: String) -> Unit,
    onDeleteProject: (AsmProjectEntity) -> Unit,
    onImportFile: () -> Unit,
    onExportProject: (AsmProjectEntity) -> Unit,
    onShareProject: (AsmProjectEntity) -> Unit,
    onChangeArchitecture: (CpuArchitecture) -> Unit,
    onToggleBreakpoint: (Int) -> Unit,
    onJumpToCommentBreakpoint: (CommentBreakpoint) -> Unit,
    onJumpToLine: (Int) -> Unit,
    onInsertCommentBreakpoint: () -> Unit,
    onCompile: () -> Unit,
    onRunOrPause: () -> Unit,
    onStep: () -> Unit,
    onReset: () -> Unit,
    onInsertSnippet: (String) -> Unit,
    onInsertSuggestion: (AutocompleteSuggestion) -> Unit,
    onApplyTopAutocompleteOrTab: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onToggleMatchCase: () -> Unit,
    onFindPrev: () -> Unit,
    onFindNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onToggleComment: () -> Unit,
    onDuplicateLine: () -> Unit,
    onFormatCode: () -> Unit,
    onCreateSnapshot: (String) -> Unit,
    onRestoreSnapshot: (ProjectSnapshotEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEs = settings.language == AppLanguage.ES
    var fileMenuOpen by remember { mutableStateOf(false) }
    var archMenuOpen by remember { mutableStateOf(false) }
    var consoleExpanded by remember { mutableStateOf(true) }
    var bpSidebarExpanded by remember { mutableStateOf(true) }
    var showSnapshots by remember { mutableStateOf(false) }
    var showNewDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }

    if (project == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(if (isEs) "Cargando editor..." else "Loading editor...")
        }
        return
    }

    val arch = CpuArchitecture.fromId(project.architectureId)
    val errorLines = remember(compiledProgram) {
        compiledProgram?.diagnostics
            ?.filter { it.severity == DiagnosticSeverity.ERROR }
            ?.map { it.line }
            ?.toSet() ?: emptySet()
    }
    val validAssembledLines = remember(compiledProgram, errorLines) {
        compiledProgram?.assembledLines
            ?.map { it.lineNumber }
            ?.filter { it !in errorLines }
            ?.toSet() ?: emptySet()
    }
    val visualTransformation = remember(
        arch,
        settings.syntaxTheme,
        errorLines,
        searchState.isVisible,
        searchState.query,
        searchState.matchCase,
        searchState.activeRange
    ) {
        AsmVisualTransformation(
            architecture = arch,
            theme = settings.syntaxTheme,
            errorLines = errorLines,
            searchQuery = if (searchState.isVisible) searchState.query else "",
            matchCase = searchState.matchCase,
            activeMatchRange = if (searchState.isVisible) searchState.activeRange else null
        )
    }

    val lines = remember(editorValue.text) { editorValue.text.split("\n") }
    val lineStartOffsets = remember(lines) {
        val offsets = IntArray(lines.size)
        var acc = 0
        for (i in lines.indices) {
            offsets[i] = acc
            acc += lines[i].length + 1
        }
        offsets
    }
    val currentCursorLine = remember(editorValue.selection.start, lineStartOffsets) {
        val cursor = editorValue.selection.start.coerceAtLeast(0)
        var idx = lineStartOffsets.binarySearch(cursor)
        if (idx < 0) idx = (-idx - 2).coerceAtLeast(0)
        idx + 1
    }
    val commentBpLines = remember(commentBreakpoints) {
        commentBreakpoints.map { it.lineNumber }.toSet()
    }
    val lineToBytes = remember(compiledProgram) {
        compiledProgram?.assembledLines?.associate { it.lineNumber to it.bytes } ?: emptyMap()
    }

    val verticalScroll = rememberScrollState()
    var editorLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var pendingScrollLine by remember { mutableStateOf<Int?>(null) }
    var flashHighlightLine by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val fontSizeSp = settings.fontSizeSp.sp
    val lineHeightSp = (settings.fontSizeSp + 6).sp

    val scanProgress = remember { Animatable(0f) }
    val flashProgress = remember { Animatable(0f) }
    val shakeOffset = remember { Animatable(0f) }
    var scanActive by remember { mutableStateOf(false) }
    var flashActive by remember { mutableStateOf(false) }

    LaunchedEffect(compilePulseId) {
        if (compilePulseId > 0L) {
            consoleExpanded = true
            scanActive = true
            flashActive = true
            scanProgress.snapTo(0f)
            flashProgress.snapTo(0f)
            val hasErrors = (compiledProgram?.errorCount ?: 0) > 0
            coroutineScope {
                launch {
                    scanProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 300, easing = LinearEasing)
                    )
                    scanActive = false
                }
                launch {
                    flashProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 520, easing = LinearEasing)
                    )
                    flashActive = false
                }
                if (hasErrors) {
                    launch {
                        shakeOffset.snapTo(0f)
                        shakeOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = keyframes {
                                durationMillis = 360
                                0f at 0
                                -14f at 50
                                14f at 110
                                -10f at 170
                                10f at 230
                                -5f at 290
                                5f at 330
                                0f at 360
                            }
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(pendingScrollLine, editorLayoutResult) {
        val targetLine = pendingScrollLine ?: return@LaunchedEffect
        val layout = editorLayoutResult
        val idx = (targetLine - 1).coerceIn(0, (lineStartOffsets.size - 1).coerceAtLeast(0))
        val yPx = if (layout != null && layout.layoutInput.text.text == editorValue.text && lineStartOffsets.isNotEmpty()) {
            val offset = lineStartOffsets[idx].coerceIn(0, editorValue.text.length)
            layout.getLineTop(layout.getLineForOffset(offset)).roundToInt()
        } else {
            ((targetLine - 1) * with(density) { lineHeightSp.toPx() }).roundToInt()
        }
        verticalScroll.animateScrollTo((yPx - 24).coerceAtLeast(0))
        pendingScrollLine = null
    }

    LaunchedEffect(flashHighlightLine) {
        if (flashHighlightLine != null) {
            delay(1400)
            flashHighlightLine = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Minimal Monochrome Editor Header
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // File / Project Menu + Arch Menu
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box {
                            Surface(
                                onClick = { fileMenuOpen = true },
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Transparent,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("editor_file_menu")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Folder,
                                        contentDescription = if (isEs) "Archivos" else "Files",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = project.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 110.dp)
                                    )
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = fileMenuOpen,
                                onDismissRequest = { fileMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Proyecto Nuevo" else "New Project") },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        showNewDialog = true
                                    },
                                    modifier = Modifier.testTag("menu_new_project")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Importar Proyecto" else "Import Project") },
                                    leadingIcon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        onImportFile()
                                    },
                                    modifier = Modifier.testTag("menu_import_project")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Compartir Proyecto" else "Share Project") },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        onShareProject(project)
                                    },
                                    modifier = Modifier.testTag("menu_share_project")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Exportar como .asm" else "Export as .asm") },
                                    leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        onExportProject(project)
                                    },
                                    modifier = Modifier.testTag("menu_export_asm")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Buscar y Reemplazar" else "Find & Replace") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        onToggleSearch()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Reiniciar CPU" else "Reset CPU") },
                                    leadingIcon = { Icon(Icons.Filled.RestartAlt, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        onReset()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Historial / Snapshots" else "Snapshots") },
                                    leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        showSnapshots = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isEs) "Guía de Uso y Objetivo" else "Instruction Guide") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                                    onClick = {
                                        fileMenuOpen = false
                                        showGuideDialog = true
                                    },
                                    modifier = Modifier.testTag("menu_instruction_guide")
                                )
                                if (projects.size > 1) {
                                    DropdownMenuItem(
                                        text = { Text(if (isEs) "Eliminar actual" else "Delete current") },
                                        leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                                        onClick = {
                                            fileMenuOpen = false
                                            onDeleteProject(project)
                                        }
                                    )
                                }
                                HorizontalDivider()
                                projects.forEach { item ->
                                    val isCurrent = item.id == project.id
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${item.name} (${CpuArchitecture.fromId(item.architectureId).shortBadge})",
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = {
                                            if (isCurrent) Icon(Icons.Filled.Check, contentDescription = null)
                                        },
                                        onClick = {
                                            fileMenuOpen = false
                                            onSelectProject(item)
                                        }
                                    )
                                }
                            }
                        }

                        Box {
                            Surface(
                                onClick = { archMenuOpen = true },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("editor_arch_switcher")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = when (arch) {
                                            CpuArchitecture.X86_64 -> "x86"
                                            CpuArchitecture.ARM64 -> "ARM"
                                            CpuArchitecture.RISCV64 -> "RISC-V"
                                            CpuArchitecture.MOS6502 -> "ASM"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = if (isEs) "Seleccionar arquitectura" else "Select architecture",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = archMenuOpen,
                                onDismissRequest = { archMenuOpen = false }
                            ) {
                                CpuArchitecture.entries.forEach { option ->
                                    val label = when (option) {
                                        CpuArchitecture.X86_64 -> "x86 (x86-64)"
                                        CpuArchitecture.ARM64 -> "ARM (AArch64)"
                                        CpuArchitecture.RISCV64 -> "RISC-V (RV64I)"
                                        CpuArchitecture.MOS6502 -> "ASM (MOS 6502)"
                                    }
                                    val selected = option == arch
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = {
                                            if (selected) {
                                                Icon(Icons.Filled.Check, contentDescription = null)
                                            }
                                        },
                                        onClick = {
                                            archMenuOpen = false
                                            onChangeArchitecture(option)
                                        },
                                        modifier = Modifier.testTag("arch_option_${option.id}")
                                    )
                                }
                            }
                        }
                    }

                    // Minimal Compile, Execution & Search Controls
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleSearch,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_search_toggle_button")
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = if (isEs) "Buscar y reemplazar" else "Search & replace",
                                tint = if (searchState.isVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onCompile,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_compile_button")
                        ) {
                            Icon(
                                Icons.Filled.Build,
                                contentDescription = if (isEs) "Compilar" else "Assemble",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onRunOrPause,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_run_button")
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isRunning) "Pause" else "Run",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onStep,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_step_button")
                        ) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = if (isEs) "Paso" else "Step",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }

        // Collapsible Search & Replace Bar inside Code Editor Area
        AnimatedVisibility(visible = searchState.isVisible) {
            EditorSearchReplaceBar(
                searchState = searchState,
                isSpanish = isEs,
                onSearchQueryChange = onSearchQueryChange,
                onReplaceQueryChange = onReplaceQueryChange,
                onToggleMatchCase = onToggleMatchCase,
                onFindPrev = onFindPrev,
                onFindNext = onFindNext,
                onReplaceOne = onReplaceOne,
                onReplaceAll = onReplaceAll,
                onClose = onToggleSearch
            )
        }

        // Window-Adaptive Wrapped Code Editor Canvas + Comment Breakpoints Mini-Sidebar
        val editorCanvasBg = settings.syntaxTheme.editorBackground ?: MaterialTheme.colorScheme.background
        val hasCustomDarkCanvas = settings.syntaxTheme.editorBackground != null
        val gutterPrimaryColor = if (hasCustomDarkCanvas) settings.syntaxTheme.opcode else MaterialTheme.colorScheme.onSurface
        val gutterMutedColor = if (hasCustomDarkCanvas) {
            settings.syntaxTheme.defaultText.copy(alpha = 0.62f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        }
        val editorCursorColor = if (hasCustomDarkCanvas) settings.syntaxTheme.opcode else MaterialTheme.colorScheme.primary

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(editorCanvasBg)
        ) {
            val sidebarWidth = if (maxWidth >= 380.dp) 88.dp else 72.dp
            val syncedLayout = editorLayoutResult?.takeIf { it.layoutInput.text.text == editorValue.text }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = shakeOffset.value }
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(verticalScroll)
                        .padding(vertical = 8.dp)
                ) {
                    if (settings.showLineNumbers) {
                        if (syncedLayout != null && lineStartOffsets.isNotEmpty()) {
                            val totalHeightDp = with(density) { syncedLayout.size.height.toDp() }
                            val singleVisualLineHeightDp = with(density) {
                                val h = if (syncedLayout.lineCount > 0) {
                                    syncedLayout.getLineBottom(0) - syncedLayout.getLineTop(0)
                                } else {
                                    lineHeightSp.toPx()
                                }
                                h.coerceAtLeast(18f).toDp()
                            }
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(totalHeightDp)
                                    .padding(end = 4.dp)
                            ) {
                                lines.forEachIndexed { idx, _ ->
                                    val lineNum = idx + 1
                                    val startOffset = lineStartOffsets[idx].coerceIn(0, editorValue.text.length)
                                    val visualLine = syncedLayout.getLineForOffset(startOffset)
                                    val topPx = syncedLayout.getLineTop(visualLine)
                                    val hasBp = lineNum in breakpoints
                                    val hasCommentBp = lineNum in commentBpLines
                                    val isCurrentPc = vmState?.currentLine == lineNum
                                    val isFlashed = flashHighlightLine == lineNum
                                    val hasError = lineNum in errorLines

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier
                                            .offset { IntOffset(0, topPx.roundToInt()) }
                                            .fillMaxWidth()
                                            .heightIn(min = singleVisualLineHeightDp)
                                            .background(
                                                if (isFlashed) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                                else Color.Transparent
                                            )
                                            .clickable { onToggleBreakpoint(lineNum) }
                                            .testTag("gutter_line_$lineNum")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        hasBp -> HeroRose
                                                        isCurrentPc -> HeroCyan
                                                        hasError -> HeroRose
                                                        hasCommentBp -> HeroAmber
                                                        else -> Color.Transparent
                                                    }
                                                )
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = lineNum.toString(),
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = fontSizeSp,
                                                lineHeight = lineHeightSp,
                                                fontWeight = if (isCurrentPc || isFlashed || hasCommentBp) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isFlashed -> editorCursorColor
                                                    isCurrentPc -> gutterPrimaryColor
                                                    hasError -> HeroRose
                                                    hasCommentBp -> HeroAmber
                                                    else -> gutterMutedColor
                                                }
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .width(42.dp)
                                    .padding(end = 4.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                lines.forEachIndexed { idx, _ ->
                                    val lineNum = idx + 1
                                    val hasBp = lineNum in breakpoints
                                    val hasCommentBp = lineNum in commentBpLines
                                    val isCurrentPc = vmState?.currentLine == lineNum
                                    val hasError = lineNum in errorLines

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleBreakpoint(lineNum) }
                                            .testTag("gutter_line_$lineNum")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        hasBp -> HeroRose
                                                        isCurrentPc -> HeroCyan
                                                        hasError -> HeroRose
                                                        hasCommentBp -> HeroAmber
                                                        else -> Color.Transparent
                                                    }
                                                )
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = lineNum.toString(),
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = fontSizeSp,
                                                lineHeight = lineHeightSp,
                                                fontWeight = if (isCurrentPc || hasCommentBp) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isCurrentPc -> gutterPrimaryColor
                                                    hasError -> HeroRose
                                                    hasCommentBp -> HeroAmber
                                                    else -> gutterMutedColor
                                                }
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (settings.showInlineHex && compiledProgram?.success == true) {
                        if (syncedLayout != null && lineStartOffsets.isNotEmpty()) {
                            val totalHeightDp = with(density) { syncedLayout.size.height.toDp() }
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(totalHeightDp)
                                    .padding(horizontal = 3.dp)
                            ) {
                                lines.forEachIndexed { idx, _ ->
                                    val bytes = lineToBytes[idx + 1]
                                    if (bytes != null && bytes.isNotEmpty()) {
                                        val startOffset = lineStartOffsets[idx].coerceIn(0, editorValue.text.length)
                                        val topPx = syncedLayout.getLineTop(syncedLayout.getLineForOffset(startOffset))
                                        val hexPreview = bytes.take(3).joinToString("") { "%02X".format(it) }
                                        Text(
                                            text = hexPreview,
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = (settings.fontSizeSp - 2).coerceAtLeast(9).sp,
                                                lineHeight = lineHeightSp,
                                                color = gutterMutedColor
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.offset { IntOffset(0, topPx.roundToInt()) }
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .width(56.dp)
                                    .padding(horizontal = 3.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                lines.forEachIndexed { idx, _ ->
                                    val bytes = lineToBytes[idx + 1]
                                    val hexPreview = if (bytes != null && bytes.isNotEmpty()) {
                                        bytes.take(3).joinToString("") { "%02X".format(it) }
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = hexPreview,
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = (settings.fontSizeSp - 2).coerceAtLeast(9).sp,
                                            lineHeight = lineHeightSp,
                                            color = gutterMutedColor
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    ) {
                        BasicTextField(
                            value = editorValue,
                            onValueChange = onEditorValueChange,
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = fontSizeSp,
                                lineHeight = lineHeightSp,
                                color = settings.syntaxTheme.defaultText
                            ),
                            cursorBrush = SolidColor(editorCursorColor),
                            visualTransformation = visualTransformation,
                            onTextLayout = { editorLayoutResult = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("asm_code_editor")
                        )

                        Canvas(modifier = Modifier.matchParentSize()) {
                            if (syncedLayout != null && lineStartOffsets.isNotEmpty()) {
                                val totalLines = lines.size.coerceAtLeast(1)

                                // 1. Sequential green flash on valid assembled lines
                                if (flashActive) {
                                    val p = flashProgress.value
                                    validAssembledLines.forEach { lineNum ->
                                        val idx = lineNum - 1
                                        if (idx in lineStartOffsets.indices) {
                                            val lineTrigger = (idx.toFloat() / totalLines).coerceIn(0f, 0.85f)
                                            if (p >= lineTrigger) {
                                                val local = ((p - lineTrigger) / 0.35f).coerceIn(0f, 1f)
                                                val alpha = sin(local * PI).toFloat().coerceIn(0f, 1f)
                                                if (alpha > 0.01f) {
                                                    val startOff = lineStartOffsets[idx].coerceIn(0, editorValue.text.length)
                                                    val endOff = (if (idx + 1 < lineStartOffsets.size) lineStartOffsets[idx + 1] - 1 else editorValue.text.length)
                                                        .coerceIn(startOff, editorValue.text.length)
                                                    val startV = syncedLayout.getLineForOffset(startOff)
                                                    val endV = syncedLayout.getLineForOffset(endOff)
                                                    val topPx = syncedLayout.getLineTop(startV)
                                                    val bottomPx = syncedLayout.getLineBottom(endV)
                                                    drawRect(
                                                        color = Color(0xFF4ADE80).copy(alpha = alpha * 0.22f),
                                                        topLeft = Offset(0f, topPx),
                                                        size = Size(size.width, (bottomPx - topPx).coerceAtLeast(4f))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 2. Wavy red squiggle underline on compile error lines
                                val waveLen = 6.dp.toPx()
                                val halfWave = waveLen / 2f
                                val amp = 1.8.dp.toPx()
                                val strokePx = 1.5.dp.toPx()
                                errorLines.forEach { lineNum ->
                                    val idx = lineNum - 1
                                    if (idx in lineStartOffsets.indices) {
                                        val startOff = lineStartOffsets[idx].coerceIn(0, editorValue.text.length)
                                        val endOff = (if (idx + 1 < lineStartOffsets.size) lineStartOffsets[idx + 1] - 1 else editorValue.text.length)
                                            .coerceIn(startOff, editorValue.text.length)
                                        val startV = syncedLayout.getLineForOffset(startOff)
                                        val endV = syncedLayout.getLineForOffset(endOff)
                                        for (v in startV..endV) {
                                            val left = syncedLayout.getLineLeft(v)
                                            val right = maxOf(left + 22.dp.toPx(), syncedLayout.getLineRight(v))
                                            val baseY = syncedLayout.getLineBottom(v) - 2.dp.toPx()
                                            val path = Path().apply {
                                                moveTo(left, baseY)
                                                var x = left
                                                var up = true
                                                while (x < right) {
                                                    val nextX = (x + halfWave).coerceAtMost(right)
                                                    val midX = (x + nextX) / 2f
                                                    val ctrlY = if (up) baseY - amp else baseY + amp
                                                    quadraticTo(midX, ctrlY, nextX, baseY)
                                                    x = nextX
                                                    up = !up
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(0xFFEF4444),
                                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. 300ms Cyan Scan Line sweeping top-to-bottom on compile
                            if (scanActive) {
                                val scanY = scanProgress.value * size.height
                                val glowHeight = 36.dp.toPx()
                                val glowTop = (scanY - glowHeight).coerceAtLeast(0f)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color(0xFF00E5FF).copy(alpha = 0.28f)),
                                        startY = glowTop,
                                        endY = scanY
                                    ),
                                    topLeft = Offset(0f, glowTop),
                                    size = Size(size.width, (scanY - glowTop).coerceAtLeast(1f))
                                )
                                drawLine(
                                    color = Color(0xFF00E5FF),
                                    start = Offset(0f, scanY),
                                    end = Offset(size.width, scanY),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                        }
                    }
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outline)

                CommentBreakpointSidebar(
                    expanded = bpSidebarExpanded,
                    expandedWidth = sidebarWidth,
                    commentPrefix = arch.commentPrefix,
                    breakpoints = commentBreakpoints,
                    currentCursorLine = currentCursorLine,
                    isSpanish = isEs,
                    onToggleExpanded = { bpSidebarExpanded = !bpSidebarExpanded },
                    onInsertCommentBp = onInsertCommentBreakpoint,
                    onJumpToBreakpoint = { bp ->
                        onJumpToCommentBreakpoint(bp)
                        pendingScrollLine = bp.lineNumber
                        flashHighlightLine = bp.lineNumber
                    }
                )
            }
        }

        // Enhanced Code Autocomplete Strip (Opcodes, Registers, Directives, Labels)
        AnimatedVisibility(visible = autocompleteHints.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(autocompleteHints) { item ->
                            Surface(
                                onClick = { onInsertSuggestion(item) },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("autocomplete_item_${item.label}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.kind.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = item.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive Execution Timeline Ribbon
        TimelineRibbon(
            ramHistory = ramHistory,
            activeLine = vmState?.currentLine,
            isSpanish = isEs,
            onSelectLine = { line ->
                onJumpToLine(line)
                pendingScrollLine = line
                flashHighlightLine = line
            }
        )

        // Minimal Monochrome Shortcut Bar
        if (settings.showShortcutBar) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            val tabLabel = if (autocompleteHints.isNotEmpty()) {
                                if (isEs) "Completar" else "Complete"
                            } else {
                                "TAB"
                            }
                            MinimalKeyChip(tabLabel, onClick = onApplyTopAutocompleteOrTab, tag = "key_tab")
                        }
                        item { MinimalKeyChip(if (isEs) "Guía" else "Guide", onClick = { showGuideDialog = true }, tag = "key_guide") }
                        item { MinimalKeyChip(if (isEs) "Buscar" else "Find", onClick = onToggleSearch, tag = "key_search") }
                        item { MinimalKeyChip("${arch.commentPrefix} bp", onClick = onInsertCommentBreakpoint, tag = "key_comment_bp") }
                        item { MinimalKeyChip(if (isEs) "Comentar" else "Comment", onClick = onToggleComment, tag = "key_comment") }
                        item { MinimalKeyChip(if (isEs) "Duplicar" else "Dup", onClick = onDuplicateLine, tag = "key_duplicate") }
                        item { MinimalKeyChip(if (isEs) "Alinear" else "Align", onClick = onFormatCode, tag = "key_format") }
                        val symbols = listOf(",", ":", "[]", "#", "0x", "$", "${arch.commentPrefix} ")
                        items(symbols) { sym ->
                            MinimalKeyChip(
                                label = sym.trim().ifEmpty { sym },
                                onClick = { onInsertSnippet(if (sym == "[]") "[]" else sym) },
                                tag = "key_sym_${sym.hashCode()}"
                            )
                        }
                        items(arch.registers.take(5)) { reg ->
                            MinimalKeyChip(
                                label = reg.lowercase(),
                                onClick = { onInsertSnippet(reg.lowercase()) },
                                tag = "key_reg_$reg"
                            )
                        }
                    }
                }
            }
        }

        // Minimal Console & Output Drawer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { consoleExpanded = !consoleExpanded }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("toggle_console_drawer"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val ok = compiledProgram?.success == true
                    Text(
                        text = if (compiledProgram == null) {
                            if (isEs) "Consola" else "Console"
                        } else if (ok) {
                            "${if (isEs) "Compilado OK" else "Build OK"} · ${compiledProgram.codeBytes.size}B · ${vmState?.cycleCount ?: 0} ${if (isEs) "ciclos" else "cycles"}"
                        } else {
                            "${compiledProgram.errorCount} ${if (isEs) "error(es)" else "error(s)"}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (compiledProgram != null && !ok) HeroRose else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (consoleExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                        contentDescription = if (consoleExpanded) "Collapse console" else "Expand console",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(
                    visible = consoleExpanded,
                    enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(240)),
                    exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(180))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 120.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        compiledProgram?.diagnostics?.forEach { diag ->
                            Text(
                                text = "[L${diag.line}] ${diag.message}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (diag.severity == DiagnosticSeverity.ERROR) HeroRose else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val output = vmState?.consoleOutput.orEmpty()
                        val vmErr = vmState?.lastError
                        if (output.isNotEmpty()) {
                            Text(
                                text = "> $output",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = HeroEmerald
                            )
                        } else if (compiledProgram?.diagnostics.isNullOrEmpty()) {
                            Text(
                                text = if (isEs) "Listo." else "Ready.",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (vmErr != null) {
                            Text(
                                text = vmErr,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = HeroRose
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        NewProjectDialog(
            defaultArchitecture = arch,
            isSpanish = isEs,
            onDismiss = { showNewDialog = false },
            onConfirm = { name, chosenArch, desc ->
                showNewDialog = false
                onCreateProject(name, chosenArch, desc)
            }
        )
    }

    if (showSnapshots) {
        SnapshotHistoryDialog(
            projectName = project.name,
            snapshots = snapshots,
            isSpanish = isEs,
            onDismiss = { showSnapshots = false },
            onCreateSnapshot = onCreateSnapshot,
            onRestoreSnapshot = {
                onRestoreSnapshot(it)
                showSnapshots = false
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

@Composable
private fun MinimalKeyChip(
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EditorSearchReplaceBar(
    searchState: EditorSearchState,
    isSpanish: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onToggleMatchCase: () -> Unit,
    onFindPrev: () -> Unit,
    onFindNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: Search input, counter, Aa match-case toggle, prev/next arrows, close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchState.query.isEmpty()) {
                                Text(
                                    text = if (isSpanish) "Buscar..." else "Find...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                            }
                            BasicTextField(
                                value = searchState.query,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_query_input")
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        val matchCountText = if (searchState.matches.isEmpty()) {
                            "0/0"
                        } else {
                            "${searchState.activeIndex + 1}/${searchState.matches.size}"
                        }
                        Text(
                            text = matchCountText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    onClick = onToggleMatchCase,
                    shape = RoundedCornerShape(6.dp),
                    color = if (searchState.matchCase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_match_case_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Aa",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (searchState.matchCase) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onFindPrev,
                    enabled = searchState.matches.isNotEmpty(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = if (isSpanish) "Coincidencia anterior" else "Previous match",
                        tint = if (searchState.matches.isNotEmpty()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }

                IconButton(
                    onClick = onFindNext,
                    enabled = searchState.matches.isNotEmpty(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (isSpanish) "Siguiente coincidencia" else "Next match",
                        tint = if (searchState.matches.isNotEmpty()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isSpanish) "Cerrar búsqueda" else "Close search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Row 2: Replace input + Replace One + Replace All
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        if (searchState.replaceWith.isEmpty()) {
                            Text(
                                text = if (isSpanish) "Reemplazar por..." else "Replace with...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            )
                        }
                        BasicTextField(
                            value = searchState.replaceWith,
                            onValueChange = onReplaceQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("replace_query_input")
                        )
                    }
                }

                val hasActiveMatch = searchState.activeRange != null
                Surface(
                    onClick = onReplaceOne,
                    enabled = hasActiveMatch,
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("replace_one_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = if (isSpanish) "Reemplazar" else "Replace",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasActiveMatch) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }
                }

                val hasAnyMatch = searchState.matches.isNotEmpty()
                Surface(
                    onClick = onReplaceAll,
                    enabled = hasAnyMatch,
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("replace_all_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = if (isSpanish) "Todo" else "All",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasAnyMatch) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun CommentBreakpointSidebar(
    expanded: Boolean,
    expandedWidth: androidx.compose.ui.unit.Dp,
    commentPrefix: String,
    breakpoints: List<CommentBreakpoint>,
    currentCursorLine: Int,
    isSpanish: Boolean,
    onToggleExpanded: () -> Unit,
    onInsertCommentBp: () -> Unit,
    onJumpToBreakpoint: (CommentBreakpoint) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .width(if (expanded) expandedWidth else 48.dp)
            .fillMaxHeight()
            .testTag("comment_bp_sidebar")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header / Collapse Toggle
            Surface(
                onClick = onToggleExpanded,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("bp_sidebar_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        } else {
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft
                        },
                        contentDescription = if (expanded) {
                            if (isSpanish) "Ocultar barra de breakpoints" else "Collapse breakpoint sidebar"
                        } else {
                            if (isSpanish) "Mostrar barra de breakpoints" else "Expand breakpoint sidebar"
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = if (expanded) "BP (${breakpoints.size})" else "${breakpoints.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (breakpoints.isNotEmpty()) HeroAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            if (expanded) {
                // Quick insert comment breakpoint button
                Surface(
                    onClick = onInsertCommentBp,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("bp_sidebar_add")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = if (isSpanish) "Agregar breakpoint comentario" else "Add comment breakpoint",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "bp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                if (breakpoints.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            text = if (isSpanish) "$commentPrefix bp\nmarca" else "$commentPrefix bp\nmark",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(breakpoints, key = { it.lineNumber }) { bp ->
                            val isActive = bp.lineNumber == currentCursorLine
                            Surface(
                                onClick = { onJumpToBreakpoint(bp) },
                                shape = RoundedCornerShape(6.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    Color.Transparent
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) HeroAmber.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("bp_sidebar_item_${bp.lineNumber}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(HeroAmber)
                                        )
                                        Text(
                                            text = "L${bp.lineNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = bp.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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

