package com.example.ui.navigation

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.asm.model.CpuArchitecture
import com.example.data.local.AsmProjectEntity
import com.example.data.preferences.AppLanguage
import com.example.ui.components.BrandRevealIntro
import com.example.ui.components.PerformanceHud
import com.example.ui.screens.DebuggerScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AsmStudioTheme
import com.example.ui.viewmodel.AsmStudioViewModel

object AsmRoutes {
    const val EDITOR = "editor"
    const val DEBUGGER = "debugger"
    const val SETTINGS = "settings"
}

private data class NavDestination(
    val route: String,
    val labelEs: String,
    val labelEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val destinations = listOf(
    NavDestination(AsmRoutes.EDITOR, "Editor", "Editor", Icons.Filled.Code, Icons.Outlined.Code),
    NavDestination(AsmRoutes.DEBUGGER, "Memoria", "Debugger", Icons.Filled.BugReport, Icons.Outlined.BugReport),
    NavDestination(AsmRoutes.SETTINGS, "Ajustes", "Settings", Icons.Filled.Tune, Icons.Outlined.Tune)
)

@Composable
fun AsmStudioApp(viewModel: AsmStudioViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val snapshots by viewModel.activeSnapshots.collectAsStateWithLifecycle()
    val syncLogs by viewModel.syncLogs.collectAsStateWithLifecycle()
    val editorValue by viewModel.editorValue.collectAsStateWithLifecycle()
    val breakpoints by viewModel.breakpoints.collectAsStateWithLifecycle()
    val compiledProgram by viewModel.compiledProgram.collectAsStateWithLifecycle()
    val vmState by viewModel.vmState.collectAsStateWithLifecycle()
    val ramHistory by viewModel.ramHistory.collectAsStateWithLifecycle()
    val compilePulseId by viewModel.compilePulseId.collectAsStateWithLifecycle()
    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
    val autocompleteHints by viewModel.autocompleteHints.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val commentBreakpoints by viewModel.commentBreakpoints.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val performanceMetrics by viewModel.performanceMetrics.collectAsStateWithLifecycle()

    val isEs = settings.language == AppLanguage.ES
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AsmRoutes.EDITOR
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var pendingExportProject by remember { mutableStateOf<AsmProjectEntity?>(null) }

    val syncFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val displayName = uri.lastPathSegment?.substringAfterLast(':') ?: "Carpeta Local"
            viewModel.setLocalSyncFolder(uri, displayName)
        }
    }

    val importFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFileAsProject(uri)
        }
    }

    val exportFileCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val target = pendingExportProject
        if (uri != null && target != null) {
            viewModel.exportProject(target, uri)
        }
        pendingExportProject = null
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    AsmStudioTheme(darkTheme = settings.darkTheme) {
        var showIntro by remember { mutableStateOf(true) }
        var liveZoomScale by remember { mutableFloatStateOf(settings.zoomScale) }
        var isPinching by remember { mutableStateOf(false) }

        LaunchedEffect(settings.zoomScale) {
            if (!isPinching) {
                liveZoomScale = settings.zoomScale
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var pinchStarted = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (!pinchStarted && kotlin.math.abs(zoomChange - 1f) > 0.01f) {
                                    pinchStarted = true
                                    isPinching = true
                                }
                                if (pinchStarted) {
                                    liveZoomScale = (liveZoomScale * zoomChange).coerceIn(0.65f, 2.20f)
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (pinchStarted) {
                            isPinching = false
                            viewModel.updateZoomScale(liveZoomScale)
                        }
                    }
                }
        ) {
            val useRail = maxWidth >= 680.dp
            val windowAdaptFactor = when {
                maxWidth < 340.dp -> (maxWidth.value / 340f).coerceIn(0.80f, 1.0f)
                maxWidth >= 840.dp -> 1.06f
                else -> 1.0f
            }
            val baseDensity = LocalDensity.current
            val effectiveDensity = remember(baseDensity, liveZoomScale, windowAdaptFactor) {
                Density(
                    density = baseDensity.density,
                    fontScale = (baseDensity.fontScale * liveZoomScale * windowAdaptFactor).coerceIn(0.55f, 2.40f)
                )
            }

            CompositionLocalProvider(LocalDensity provides effectiveDensity) {
                Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = if (isEs) dest.labelEs else dest.labelEn
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding()
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = if (isEs) dest.labelEs else dest.labelEn
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = AsmRoutes.EDITOR,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(AsmRoutes.EDITOR) {
                            EditorScreen(
                                project = activeProject,
                                projects = projects,
                                editorValue = editorValue,
                                breakpoints = breakpoints,
                                compiledProgram = compiledProgram,
                                vmState = vmState,
                                ramHistory = ramHistory,
                                compilePulseId = compilePulseId,
                                isRunning = isRunning,
                                autocompleteHints = autocompleteHints,
                                searchState = searchState,
                                commentBreakpoints = commentBreakpoints,
                                snapshots = snapshots,
                                settings = settings,
                                onEditorValueChange = viewModel::onEditorValueChange,
                                onSelectProject = viewModel::openProject,
                                onCreateProject = viewModel::createNewProject,
                                onDeleteProject = viewModel::deleteProject,
                                onImportFile = { importFilePicker.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                                onExportProject = { proj ->
                                    pendingExportProject = proj
                                    exportFileCreator.launch(viewModel.buildExportAsmFilename(proj))
                                },
                                onShareProject = { proj ->
                                    val title = if (isEs) "Compartir proyecto .asm" else "Share .asm project"
                                    viewModel.shareProject(proj, title) { shareIntent ->
                                        runCatching { context.startActivity(shareIntent) }
                                    }
                                },
                                onChangeArchitecture = viewModel::changeActiveArchitecture,
                                onToggleBreakpoint = viewModel::toggleBreakpoint,
                                onJumpToCommentBreakpoint = viewModel::jumpToCommentBreakpoint,
                                onJumpToLine = viewModel::jumpToLine,
                                onInsertCommentBreakpoint = viewModel::insertCommentBreakpointAtCursorLine,
                                onCompile = { viewModel.compileActiveProgram(silent = false) },
                                onRunOrPause = viewModel::runVm,
                                onStep = viewModel::stepVm,
                                onReset = viewModel::resetVm,
                                onInsertSnippet = viewModel::insertAtCursor,
                                onInsertSuggestion = viewModel::insertAutocompleteSuggestion,
                                onApplyTopAutocompleteOrTab = viewModel::applyTopAutocompleteOrTab,
                                onToggleSearch = { viewModel.toggleSearchPanel() },
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onReplaceQueryChange = viewModel::updateReplaceQuery,
                                onToggleMatchCase = viewModel::toggleSearchMatchCase,
                                onFindPrev = viewModel::findPrevMatch,
                                onFindNext = viewModel::findNextMatch,
                                onReplaceOne = viewModel::replaceCurrentMatch,
                                onReplaceAll = viewModel::replaceAllMatches,
                                onToggleComment = viewModel::toggleCommentOnCurrentLine,
                                onDuplicateLine = viewModel::duplicateCurrentLine,
                                onFormatCode = viewModel::formatAssemblyColumns,
                                onCreateSnapshot = viewModel::createSnapshot,
                                onRestoreSnapshot = viewModel::restoreSnapshot
                            )
                        }

                        composable(AsmRoutes.DEBUGGER) {
                            DebuggerScreen(
                                compiledProgram = compiledProgram,
                                vmState = vmState,
                                ramHistory = ramHistory,
                                isRunning = isRunning,
                                settings = settings,
                                onCompile = { viewModel.compileActiveProgram(silent = false) },
                                onRunOrPause = viewModel::runVm,
                                onStep = viewModel::stepVm,
                                onReset = viewModel::resetVm,
                                onChangeStepDelay = { delay ->
                                    viewModel.updateSettings { it.copy(stepDelayMs = delay) }
                                },
                                onChangeNumberBase = { base ->
                                    viewModel.updateSettings { it.copy(numberBase = base) }
                                }
                            )
                        }

                        composable(AsmRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                activeProject = activeProject,
                                syncLogs = syncLogs,
                                isSyncing = isSyncing,
                                onApplyDiscipline = viewModel::applyDisciplineProfile,
                                onUpdateSettings = viewModel::updateSettings,
                                onPickLocalSyncFolder = { syncFolderPicker.launch(null) },
                                onClearSyncFolder = viewModel::clearLocalSyncFolder,
                                onSyncNow = viewModel::syncWorkspaceNow,
                                onExportActiveAsm = {
                                    activeProject?.let { proj ->
                                        pendingExportProject = proj
                                        exportFileCreator.launch(viewModel.buildExportAsmFilename(proj))
                                    }
                                },
                                onCreateProject = viewModel::createNewProject,
                                onImportProject = {
                                    importFilePicker.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                                },
                                onShareActiveProject = {
                                    activeProject?.let { proj ->
                                        val title = if (isEs) "Compartir proyecto .asm" else "Share .asm project"
                                        viewModel.shareProject(proj, title) { shareIntent ->
                                            runCatching { context.startActivity(shareIntent) }
                                        }
                                    }
                                },
                                onReplayIntro = { showIntro = true }
                            )
                        }
                    }
                }
            }

            if ((isPinching || kotlin.math.abs(liveZoomScale - 1.0f) > 0.03f) && !showIntro) {
                val pct = kotlin.math.round(liveZoomScale * 100f).toInt()
                Surface(
                    onClick = {
                        liveZoomScale = 1.0f
                        viewModel.updateZoomScale(1.0f)
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 56.dp)
                        .heightIn(min = 36.dp)
                        .testTag("zoom_reset_pill")
                ) {
                    Text(
                        text = if (isEs) "Zoom $pct% · 100%" else "Zoom $pct% · Reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (settings.showPerformanceHud && !showIntro) {
                PerformanceHud(
                    metrics = performanceMetrics,
                    isSpanish = isEs,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 56.dp, end = 12.dp)
                )
            }

            if (showIntro) {
                BrandRevealIntro(
                    onFinished = { showIntro = false }
                )
            }
        }
        }
    }
}
