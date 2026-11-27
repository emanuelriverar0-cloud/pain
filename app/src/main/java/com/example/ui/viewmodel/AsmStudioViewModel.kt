package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.asm.engine.AsmSyntaxHighlighter
import com.example.asm.engine.IsaKnowledgeBase
import com.example.asm.engine.MultiArchAssembler
import com.example.asm.engine.MultiArchVm
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.InstructionSpec
import com.example.asm.model.RamTelemetryPoint
import com.example.asm.model.SkillChallenge
import com.example.asm.model.VmState
import com.example.data.local.AsmDatabase
import com.example.data.local.AsmProjectEntity
import com.example.data.local.ProjectSnapshotEntity
import com.example.data.local.SyncLogEntity
import com.example.data.preferences.DisciplineProfile
import com.example.data.preferences.IdeSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.ProjectRepository
import com.example.data.sync.LocalSyncManager
import com.example.ui.components.ReadPerformanceMetrics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AutocompleteKind(val badge: String) {
    INSTRUCTION("OP"),
    REGISTER("REG"),
    DIRECTIVE("DIR"),
    LABEL("LBL")
}

data class AutocompleteSuggestion(
    val label: String,
    val detail: String,
    val insertText: String,
    val kind: AutocompleteKind
)

data class EditorSearchState(
    val isVisible: Boolean = false,
    val query: String = "",
    val replaceWith: String = "",
    val matchCase: Boolean = false,
    val matches: List<IntRange> = emptyList(),
    val activeIndex: Int = -1
) {
    val activeRange: IntRange? get() = matches.getOrNull(activeIndex)
}

data class CommentBreakpoint(
    val lineNumber: Int,
    val lineStartOffset: Int,
    val label: String,
    val rawComment: String
)

class AsmStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AsmDatabase.getInstance(application)
    private val syncManager = LocalSyncManager(application)
    private val repository = ProjectRepository(db.asmDao(), syncManager)
    val settingsRepository = SettingsRepository(application)

    private val assembler = MultiArchAssembler()
    private val vmEngine = MultiArchVm()

    val settings: StateFlow<IdeSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, IdeSettings())

    val projects: StateFlow<List<AsmProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val syncLogs: StateFlow<List<SyncLogEntity>> = repository.syncLogs
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeSnapshots: StateFlow<List<ProjectSnapshotEntity>> = _activeProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeSnapshots(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeProject = MutableStateFlow<AsmProjectEntity?>(null)
    val activeProject: StateFlow<AsmProjectEntity?> = _activeProject.asStateFlow()

    private val _editorValue = MutableStateFlow(TextFieldValue(""))
    val editorValue: StateFlow<TextFieldValue> = _editorValue.asStateFlow()

    private val _breakpoints = MutableStateFlow<Set<Int>>(emptySet())
    val breakpoints: StateFlow<Set<Int>> = _breakpoints.asStateFlow()

    private val _compiledProgram = MutableStateFlow<CompiledProgram?>(null)
    val compiledProgram: StateFlow<CompiledProgram?> = _compiledProgram.asStateFlow()

    private val _vmState = MutableStateFlow<VmState?>(null)
    val vmState: StateFlow<VmState?> = _vmState.asStateFlow()

    private val _ramHistory = MutableStateFlow<List<RamTelemetryPoint>>(emptyList())
    val ramHistory: StateFlow<List<RamTelemetryPoint>> = _ramHistory.asStateFlow()

    private val _compilePulseId = MutableStateFlow(0L)
    val compilePulseId: StateFlow<Long> = _compilePulseId.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _autocompleteHints = MutableStateFlow<List<AutocompleteSuggestion>>(emptyList())
    val autocompleteHints: StateFlow<List<AutocompleteSuggestion>> = _autocompleteHints.asStateFlow()

    private val _searchState = MutableStateFlow(EditorSearchState())
    val searchState: StateFlow<EditorSearchState> = _searchState.asStateFlow()

    private val _commentBreakpoints = MutableStateFlow<List<CommentBreakpoint>>(emptyList())
    val commentBreakpoints: StateFlow<List<CommentBreakpoint>> = _commentBreakpoints.asStateFlow()

    private val _activeChallenge = MutableStateFlow<SkillChallenge?>(null)
    val activeChallenge: StateFlow<SkillChallenge?> = _activeChallenge.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _performanceMetrics = MutableStateFlow(ReadPerformanceMetrics())
    val performanceMetrics: StateFlow<ReadPerformanceMetrics> = _performanceMetrics.asStateFlow()

    private var runJob: Job? = null
    private var autoSaveJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureSeedProjects()
            val list = repository.projects.first { it.isNotEmpty() }
            if (_activeProject.value == null) {
                openProject(list.first())
            }
        }
        viewModelScope.launch {
            projects.collectLatest { list ->
                val currentId = _activeProjectId.value
                if (currentId != null) {
                    list.firstOrNull { it.id == currentId }?.let { updated ->
                        _activeProject.value = updated
                    }
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun openProject(project: AsmProjectEntity, challenge: SkillChallenge? = null) {
        val readStartNs = System.nanoTime()
        pauseVm()
        _activeProjectId.value = project.id
        _activeProject.value = project
        _activeChallenge.value = challenge
        _editorValue.value = TextFieldValue(project.sourceCode, TextRange(0))
        _breakpoints.value = project.breakpointsCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        val arch = CpuArchitecture.fromId(project.architectureId)
        updateAutocomplete(_editorValue.value, arch)
        updateCommentBreakpoints(project.sourceCode, arch)
        if (_searchState.value.isVisible) {
            recomputeSearchMatches(project.sourceCode, keepIndex = false)
        }
        val compiled = compileActiveProgram(silent = true)
        val readElapsedNs = (System.nanoTime() - readStartNs).coerceAtLeast(1L)
        val bytesCount = project.sourceCode.toByteArray(Charsets.UTF_8).size.coerceAtLeast(1)
        val readMs = readElapsedNs / 1_000_000.0
        val mbPerSec = (bytesCount / (1024.0 * 1024.0)) / (readElapsedNs / 1_000_000_000.0)
        _performanceMetrics.value = _performanceMetrics.value.copy(
            lastReadLatencyMs = readMs,
            lastReadThroughputMbPerSec = mbPerSec,
            lastAssembleMs = compiled?.buildTimeMs ?: 0L,
            bytesRead = bytesCount
        )
    }

    fun createNewProject(name: String, arch: CpuArchitecture, description: String) {
        viewModelScope.launch {
            val created = repository.createProject(name, arch, description)
            openProject(created)
            _statusMessage.value = "Proyecto '${created.name}' creado (${arch.shortBadge})."
        }
    }

    fun deleteProject(project: AsmProjectEntity) {
        viewModelScope.launch {
            repository.deleteProject(project.id)
            val remaining = repository.projects.first()
            if (_activeProjectId.value == project.id) {
                remaining.firstOrNull()?.let { openProject(it) } ?: run {
                    _activeProjectId.value = null
                    _activeProject.value = null
                }
            }
            _statusMessage.value = "Proyecto '${project.name}' eliminado."
        }
    }

    fun changeActiveArchitecture(arch: CpuArchitecture) {
        val current = _activeProject.value ?: return
        pauseVm()
        viewModelScope.launch {
            val updated = repository.updateProjectArchitecture(current, arch)
            _activeProject.value = updated
            updateAutocomplete(_editorValue.value, arch)
            updateCommentBreakpoints(_editorValue.value.text, arch)
            compileActiveProgram(silent = true)
            _statusMessage.value = "Arquitectura cambiada a ${arch.displayName}"
        }
    }

    fun onEditorValueChange(newValue: TextFieldValue) {
        val t0 = System.nanoTime()
        _editorValue.value = newValue
        val project = _activeProject.value ?: return
        val arch = CpuArchitecture.fromId(project.architectureId)
        updateAutocomplete(newValue, arch)
        updateCommentBreakpoints(newValue.text, arch)
        val parseMicros = ((System.nanoTime() - t0) / 1_000L).coerceAtLeast(1L)
        val bytesCount = newValue.text.toByteArray(Charsets.UTF_8).size.coerceAtLeast(1)
        _performanceMetrics.value = _performanceMetrics.value.copy(
            lastHighlightMicros = parseMicros,
            bytesRead = bytesCount
        )
        if (_searchState.value.isVisible && _searchState.value.query.isNotEmpty()) {
            recomputeSearchMatches(newValue.text, keepIndex = true)
        }

        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450)
            val saved = repository.saveProjectCode(project, newValue.text, _breakpoints.value)
            _activeProject.value = saved
            if (settings.value.autoSyncOnSave && settings.value.syncFolderUri != null) {
                repository.syncAllWithLocalFolder(settings.value.syncFolderUri)
            }
        }
    }

    fun toggleBreakpoint(lineNumber: Int) {
        val next = _breakpoints.value.toMutableSet()
        if (lineNumber in next) next.remove(lineNumber) else next.add(lineNumber)
        _breakpoints.value = next
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            _activeProject.value = repository.saveProjectCode(project, _editorValue.value.text, next)
        }
    }

    fun jumpToCommentBreakpoint(bp: CommentBreakpoint) {
        val current = _editorValue.value
        val target = bp.lineStartOffset.coerceIn(0, current.text.length)
        _editorValue.value = current.copy(selection = TextRange(target))
    }

    fun jumpToLine(lineNumber: Int) {
        val current = _editorValue.value
        val lines = current.text.split("\n")
        val targetIdx = (lineNumber - 1).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
        var offset = 0
        for (i in 0 until targetIdx) {
            offset += lines[i].length + 1
        }
        _editorValue.value = current.copy(selection = TextRange(offset.coerceIn(0, current.text.length)))
    }

    fun insertCommentBreakpointAtCursorLine() {
        val project = _activeProject.value ?: return
        val arch = CpuArchitecture.fromId(project.architectureId)
        val current = _editorValue.value
        val text = current.text
        val cursor = current.selection.start.coerceIn(0, text.length)
        val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val line = text.substring(lineStart, lineEnd)
        val existingComment = AsmSyntaxHighlighter.findCommentStart(line, arch)
        if (existingComment >= 0) {
            val body = line.substring(existingComment)
                .let { if (it.startsWith("//")) it.drop(2) else it.drop(1) }
                .trim()
            if (AsmSyntaxHighlighter.isCommentBreakpointText(body)) {
                _editorValue.value = current.copy(selection = TextRange((lineStart + existingComment + 2).coerceAtMost(text.length)))
                return
            }
        }
        val tag = "${arch.commentPrefix} bp "
        val insertion = if (line.isBlank()) tag else " $tag"
        val newText = text.replaceRange(lineEnd, lineEnd, insertion)
        val newCursor = lineEnd + insertion.length
        onEditorValueChange(TextFieldValue(newText, TextRange(newCursor)))
    }

    private fun updateCommentBreakpoints(text: String, arch: CpuArchitecture) {
        val found = mutableListOf<CommentBreakpoint>()
        var offset = 0
        val lines = text.split("\n")
        lines.forEachIndexed { idx, line ->
            val commentIdx = AsmSyntaxHighlighter.findCommentStart(line, arch)
            if (commentIdx >= 0) {
                val commentBody = line.substring(commentIdx)
                    .let { if (it.startsWith("//")) it.drop(2) else it.drop(1) }
                    .trim()
                val label = AsmSyntaxHighlighter.extractCommentBreakpointLabel(commentBody)
                if (label != null) {
                    found.add(
                        CommentBreakpoint(
                            lineNumber = idx + 1,
                            lineStartOffset = offset,
                            label = label,
                            rawComment = commentBody
                        )
                    )
                }
            }
            offset += line.length + 1
        }
        _commentBreakpoints.value = found
    }

    // --- Hero UI Faster Coding Shortcuts ---

    fun insertAtCursor(snippet: String) {
        val current = _editorValue.value
        val start = current.selection.min.coerceIn(0, current.text.length)
        val end = current.selection.max.coerceIn(0, current.text.length)
        val newText = current.text.replaceRange(start, end, snippet)
        val newCursor = start + snippet.length
        onEditorValueChange(TextFieldValue(newText, TextRange(newCursor)))
    }

    fun insertAutocompleteSuggestion(suggestion: AutocompleteSuggestion) {
        val current = _editorValue.value
        val cursor = current.selection.start.coerceIn(0, current.text.length)
        val text = current.text
        var wordStart = cursor
        while (wordStart > 0 && (text[wordStart - 1].isLetterOrDigit() || text[wordStart - 1] in setOf('.', '_'))) {
            wordStart--
        }
        val newText = text.replaceRange(wordStart, cursor, suggestion.insertText)
        onEditorValueChange(TextFieldValue(newText, TextRange(wordStart + suggestion.insertText.length)))
    }

    fun applyTopAutocompleteOrTab() {
        val top = _autocompleteHints.value.firstOrNull()
        if (top != null) {
            insertAutocompleteSuggestion(top)
        } else {
            insertTab()
        }
    }

    fun insertAutocompleteInstruction(spec: InstructionSpec) {
        insertAutocompleteSuggestion(
            AutocompleteSuggestion(
                label = spec.mnemonic,
                detail = spec.syntax,
                insertText = "${spec.mnemonic.lowercase()} ",
                kind = AutocompleteKind.INSTRUCTION
            )
        )
    }

    // --- Search & Replace ---

    fun toggleSearchPanel(forceVisible: Boolean? = null) {
        val current = _searchState.value
        val nextVisible = forceVisible ?: !current.isVisible
        val selectedText = _editorValue.value.let { v ->
            if (!v.selection.collapsed) v.text.substring(v.selection.min, v.selection.max).takeIf { '\n' !in it && it.length <= 40 } else null
        }
        val nextQuery = if (nextVisible && selectedText != null && current.query.isEmpty()) selectedText else current.query
        _searchState.value = current.copy(isVisible = nextVisible, query = nextQuery)
        if (nextVisible && nextQuery.isNotEmpty()) {
            recomputeSearchMatches(_editorValue.value.text, keepIndex = false)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchState.value = _searchState.value.copy(query = query)
        recomputeSearchMatches(_editorValue.value.text, keepIndex = false)
    }

    fun updateReplaceQuery(replaceWith: String) {
        _searchState.value = _searchState.value.copy(replaceWith = replaceWith)
    }

    fun toggleSearchMatchCase() {
        _searchState.value = _searchState.value.copy(matchCase = !_searchState.value.matchCase)
        recomputeSearchMatches(_editorValue.value.text, keepIndex = false)
    }

    fun findNextMatch() {
        val st = _searchState.value
        if (st.matches.isEmpty()) return
        val nextIdx = (st.activeIndex + 1) % st.matches.size
        selectSearchMatch(nextIdx)
    }

    fun findPrevMatch() {
        val st = _searchState.value
        if (st.matches.isEmpty()) return
        val prevIdx = if (st.activeIndex <= 0) st.matches.lastIndex else st.activeIndex - 1
        selectSearchMatch(prevIdx)
    }

    fun replaceCurrentMatch() {
        val st = _searchState.value
        val range = st.activeRange ?: return
        val currentText = _editorValue.value.text
        if (range.first < 0 || range.last >= currentText.length) return
        val newText = currentText.replaceRange(range.first, range.last + 1, st.replaceWith)
        val nextCursor = range.first + st.replaceWith.length
        onEditorValueChange(TextFieldValue(newText, TextRange(nextCursor)))
        recomputeSearchMatches(newText, keepIndex = true)
    }

    fun replaceAllMatches() {
        val st = _searchState.value
        if (st.query.isEmpty() || st.matches.isEmpty()) return
        val currentText = _editorValue.value.text
        val count = st.matches.size
        val sb = StringBuilder()
        var lastEnd = 0
        for (range in st.matches) {
            sb.append(currentText, lastEnd, range.first)
            sb.append(st.replaceWith)
            lastEnd = range.last + 1
        }
        sb.append(currentText, lastEnd, currentText.length)
        val newText = sb.toString()
        onEditorValueChange(TextFieldValue(newText, TextRange(0)))
        recomputeSearchMatches(newText, keepIndex = false)
        _statusMessage.value = "$count coincidencia(s) reemplazadas."
    }

    private fun recomputeSearchMatches(text: String, keepIndex: Boolean) {
        val st = _searchState.value
        val q = st.query
        if (q.isEmpty()) {
            _searchState.value = st.copy(matches = emptyList(), activeIndex = -1)
            return
        }
        val found = mutableListOf<IntRange>()
        var idx = text.indexOf(q, startIndex = 0, ignoreCase = !st.matchCase)
        while (idx >= 0) {
            found.add(idx until (idx + q.length))
            idx = text.indexOf(q, startIndex = idx + q.length.coerceAtLeast(1), ignoreCase = !st.matchCase)
        }
        val nextActive = when {
            found.isEmpty() -> -1
            keepIndex && st.activeIndex in found.indices -> st.activeIndex
            else -> 0
        }
        _searchState.value = st.copy(matches = found, activeIndex = nextActive)
        if (!keepIndex && nextActive >= 0) {
            selectSearchMatch(nextActive)
        }
    }

    private fun selectSearchMatch(index: Int) {
        val st = _searchState.value
        val range = st.matches.getOrNull(index) ?: return
        _searchState.value = st.copy(activeIndex = index)
        val current = _editorValue.value
        if (range.last + 1 <= current.text.length) {
            _editorValue.value = current.copy(selection = TextRange(range.first, range.last + 1))
        }
    }

    fun insertTab() {
        val spaces = " ".repeat(settings.value.tabWidth.coerceIn(2, 8))
        insertAtCursor(spaces)
    }

    fun toggleCommentOnCurrentLine() {
        val project = _activeProject.value ?: return
        val arch = CpuArchitecture.fromId(project.architectureId)
        val prefix = "${arch.commentPrefix} "
        val current = _editorValue.value
        val text = current.text
        val cursor = current.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val trimmed = line.trimStart()
        val indentLen = line.length - trimmed.length
        val newLine = if (trimmed.startsWith(arch.commentPrefix)) {
            line.substring(0, indentLen) + trimmed.removePrefix(arch.commentPrefix).removePrefix(" ")
        } else {
            line.substring(0, indentLen) + prefix + trimmed
        }
        val newText = text.replaceRange(lineStart, lineEnd, newLine)
        onEditorValueChange(TextFieldValue(newText, TextRange((lineStart + newLine.length).coerceAtMost(newText.length))))
    }

    fun duplicateCurrentLine() {
        val current = _editorValue.value
        val text = current.text
        val cursor = current.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val insertion = "\n$line"
        val newText = text.substring(0, lineEnd) + insertion + text.substring(lineEnd)
        onEditorValueChange(TextFieldValue(newText, TextRange(lineEnd + insertion.length)))
    }

    fun formatAssemblyColumns() {
        val project = _activeProject.value ?: return
        val arch = CpuArchitecture.fromId(project.architectureId)
        val indent = " ".repeat(settings.value.tabWidth)
        val formatted = _editorValue.value.text.lines().joinToString("\n") { raw ->
            val trimmed = raw.trim()
            when {
                trimmed.isEmpty() -> ""
                trimmed.startsWith(arch.commentPrefix) || trimmed.startsWith(";") || trimmed.startsWith("//") -> trimmed
                trimmed.endsWith(":") || trimmed.uppercase().startsWith("SECTION") || trimmed.uppercase().startsWith("GLOBAL") || trimmed.startsWith(".") -> trimmed
                else -> "$indent$trimmed"
            }
        }
        onEditorValueChange(TextFieldValue(formatted, TextRange(formatted.length)))
        _statusMessage.value = "Código formateado y alineado."
    }

    private fun updateAutocomplete(value: TextFieldValue, arch: CpuArchitecture) {
        val cursor = value.selection.start.coerceIn(0, value.text.length)
        val text = value.text
        var start = cursor
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] in setOf('.', '_'))) {
            start--
        }
        val rawToken = text.substring(start, cursor)
        val token = rawToken.uppercase()
        if (token.isEmpty()) {
            _autocompleteHints.value = emptyList()
            return
        }

        val suggestions = mutableListOf<AutocompleteSuggestion>()

        // 1. ISA Instructions
        IsaKnowledgeBase.instructions
            .filter { arch in it.architectures && it.mnemonic.startsWith(token) }
            .forEach { spec ->
                suggestions.add(
                    AutocompleteSuggestion(
                        label = spec.mnemonic,
                        detail = spec.syntax,
                        insertText = "${spec.mnemonic.lowercase()} ",
                        kind = AutocompleteKind.INSTRUCTION
                    )
                )
            }

        // 2. Architecture Registers
        arch.registers
            .filter { it.uppercase().startsWith(token) }
            .forEach { reg ->
                suggestions.add(
                    AutocompleteSuggestion(
                        label = reg,
                        detail = "${arch.shortBadge} reg",
                        insertText = reg.lowercase(),
                        kind = AutocompleteKind.REGISTER
                    )
                )
            }

        // 3. Directives
        val archDirectives = when (arch) {
            CpuArchitecture.X86_64 -> listOf("section .text", "section .data", "global _start", "db", "dw", "dd", "dq", "equ")
            CpuArchitecture.ARM64 -> listOf(".text", ".data", ".global _start", ".asciz", ".word", ".quad", ".byte")
            CpuArchitecture.RISCV64 -> listOf(".text", ".data", ".globl _start", ".asciz", ".string", ".word", ".byte")
            CpuArchitecture.MOS6502 -> listOf(".org", ".byte", ".word", ".ascii", ".asciz")
        }
        archDirectives
            .filter { it.uppercase().startsWith(token) }
            .forEach { dir ->
                suggestions.add(
                    AutocompleteSuggestion(
                        label = dir,
                        detail = "Directiva",
                        insertText = "$dir ",
                        kind = AutocompleteKind.DIRECTIVE
                    )
                )
            }

        // 4. User-defined labels & data symbols from current buffer
        val labelMatches = Regex("^\\s*([A-Za-z_][A-Za-z0-9_]*)(?::|\\s+(?:db|dw|dd|dq|equ))", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
            .findAll(text)
            .map { it.groupValues[1] }
            .distinct()
            .filter { it.uppercase().startsWith(token) && !it.equals(rawToken, ignoreCase = false) }
            .toList()
        labelMatches.forEach { lbl ->
            suggestions.add(
                AutocompleteSuggestion(
                    label = lbl,
                    detail = "Etiqueta",
                    insertText = lbl,
                    kind = AutocompleteKind.LABEL
                )
            )
        }

        _autocompleteHints.value = suggestions.distinctBy { it.label.uppercase() }.take(8)
    }

    // --- Assemble & Debug Execution ---

    fun compileActiveProgram(silent: Boolean = false): CompiledProgram? {
        pauseVm()
        val project = _activeProject.value ?: return null
        val arch = CpuArchitecture.fromId(project.architectureId)
        val compiled = assembler.assemble(_editorValue.value.text, arch)
        val initial = vmEngine.createInitialState(compiled)
        _compiledProgram.value = compiled
        _vmState.value = initial
        _ramHistory.value = listOf(sampleRamPoint(initial, compiled))
        _performanceMetrics.value = _performanceMetrics.value.copy(lastAssembleMs = compiled.buildTimeMs)

        if (!silent) {
            _compilePulseId.value = _compilePulseId.value + 1L
            _statusMessage.value = if (compiled.success) {
                "Compilado OK (${compiled.codeBytes.size}B código, ${compiled.dataBytes.size}B datos) en ${compiled.buildTimeMs}ms."
            } else {
                "Compilación con ${compiled.errorCount} error(es)."
            }
        }
        return compiled
    }

    fun stepVm() {
        val program = _compiledProgram.value ?: compileActiveProgram(silent = true) ?: return
        if (!program.success) {
            _statusMessage.value = "Corrige los errores de ensamblador antes de ejecutar."
            return
        }
        val current = _vmState.value ?: vmEngine.createInitialState(program)
        if (current.halted) {
            _statusMessage.value = "El programa ya finalizó. Pulsa Reiniciar para depurar de nuevo."
            return
        }
        val next = vmEngine.step(current, program)
        _vmState.value = next
        appendRamSample(sampleRamPoint(next, program))
        evaluateChallengeIfActive(next)
    }

    fun runVm() {
        if (_isRunning.value) {
            pauseVm()
            return
        }
        val program = compileActiveProgram(silent = true) ?: return
        if (!program.success) {
            _statusMessage.value = "Error de compilación: revisa el panel de diagnóstico."
            return
        }
        var current = vmEngine.createInitialState(program)
        _vmState.value = current
        _ramHistory.value = listOf(sampleRamPoint(current, program))
        _isRunning.value = true

        runJob = viewModelScope.launch {
            val maxCycles = settings.value.maxCyclesGuard
            val delayMs = settings.value.stepDelayMs.toLong()
            val bps = _breakpoints.value

            if (delayMs <= 15L) {
                val collected = mutableListOf(sampleRamPoint(current, program))
                val result = vmEngine.runUntilBreakOrHalt(current, program, bps, maxCycles) { stepped ->
                    collected.add(sampleRamPoint(stepped, program))
                }
                _vmState.value = result
                _ramHistory.value = downsampleTelemetry(collected, maxPoints = 80)
                _isRunning.value = false
                evaluateChallengeIfActive(result)
                return@launch
            }

            while (!current.halted && current.cycleCount < maxCycles) {
                current = vmEngine.step(current, program)
                _vmState.value = current
                appendRamSample(sampleRamPoint(current, program))
                if (current.currentLine != null && current.currentLine in bps && !current.halted) {
                    _statusMessage.value = "Breakpoint alcanzado en línea ${current.currentLine}."
                    break
                }
                delay(delayMs)
            }
            if (!current.halted && current.cycleCount >= maxCycles) {
                _vmState.value = current.copy(
                    halted = true,
                    lastError = "Límite de $maxCycles ciclos alcanzado."
                )
            }
            _isRunning.value = false
            evaluateChallengeIfActive(_vmState.value!!)
        }
    }

    fun pauseVm() {
        runJob?.cancel()
        runJob = null
        _isRunning.value = false
    }

    fun resetVm() {
        pauseVm()
        val program = _compiledProgram.value ?: return
        val initial = vmEngine.createInitialState(program)
        _vmState.value = initial
        _ramHistory.value = listOf(sampleRamPoint(initial, program))
        _statusMessage.value = "CPU y memoria reiniciadas."
    }

    private fun sampleRamPoint(state: VmState, program: CompiledProgram): RamTelemetryPoint {
        var active = 0
        val mem = state.memory
        for (i in mem.indices) {
            if (mem[i] != 0.toByte()) active++
        }
        val stackBytes = if (state.architecture == CpuArchitecture.MOS6502) {
            (0xFFL - (state.registers["SP"] ?: 0xFFL)).coerceAtLeast(0L).toInt()
        } else {
            (state.stackBase - state.sp).coerceAtLeast(0L).toInt()
        }
        val staticBytes = program.codeBytes.size + program.dataBytes.size
        val writesInStep = state.lastMemoryWrites.sumOf { it.size }
        return RamTelemetryPoint(
            cycle = state.cycleCount,
            activeBytes = active,
            stackBytes = stackBytes,
            staticBytes = staticBytes,
            writesInStep = writesInStep,
            lineNumber = state.currentLine
        )
    }

    private fun appendRamSample(point: RamTelemetryPoint) {
        val current = _ramHistory.value
        val next = if (current.size >= 80) current.drop(1) + point else current + point
        _ramHistory.value = next
    }

    private fun downsampleTelemetry(points: List<RamTelemetryPoint>, maxPoints: Int): List<RamTelemetryPoint> {
        if (points.size <= maxPoints) return points
        val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
        val result = ArrayList<RamTelemetryPoint>(maxPoints)
        for (i in 0 until maxPoints) {
            val idx = (i * step).toInt().coerceIn(0, points.lastIndex)
            result.add(points[idx])
        }
        if (result.last() != points.last()) {
            result[result.lastIndex] = points.last()
        }
        return result
    }

    // --- Skills & Challenges ---

    fun launchChallenge(challenge: SkillChallenge) {
        viewModelScope.launch {
            val existing = projects.value.firstOrNull { it.id == "skill_${challenge.id}" }
            val proj = existing ?: AsmProjectEntity(
                id = "skill_${challenge.id}",
                name = "Reto_${challenge.architecture.shortBadge}_${challenge.id.takeLast(4)}",
                architectureId = challenge.architecture.id,
                sourceCode = challenge.starterCode,
                description = challenge.objectiveEs,
                contentHash = syncManager.computeHash(challenge.starterCode)
            ).also { db.asmDao().upsertProject(it) }
            openProject(proj, challenge)
        }
    }

    private fun evaluateChallengeIfActive(state: VmState) {
        val challenge = _activeChallenge.value ?: return
        if (!state.halted) return

        val regCheck = challenge.expectedRegisterCheck?.let { (reg, expected) ->
            state.registers[reg.uppercase()] == expected
        } ?: true

        val memCheck = challenge.expectedMemoryCheck?.let { (addr, expected) ->
            val idx = (addr - state.memoryBase).toInt()
            idx in state.memory.indices && state.memory[idx] == expected
        } ?: true

        val outCheck = challenge.expectedOutputContains?.let {
            state.consoleOutput.contains(it)
        } ?: true

        if (regCheck && memCheck && outCheck) {
            viewModelScope.launch {
                settingsRepository.recordSkillCompletion(challenge.id, challenge.xpReward)
            }
            _statusMessage.value = "¡Habilidad completada: ${challenge.titleEs}! (+${challenge.xpReward} XP)"
        }
    }

    // --- Local Sync & Snapshots ---

    fun createSnapshot(label: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val saved = repository.saveProjectCode(project, _editorValue.value.text, _breakpoints.value)
            repository.createSnapshot(saved, label)
            _statusMessage.value = "Snapshot '$label' guardado localmente."
        }
    }

    fun restoreSnapshot(snapshot: ProjectSnapshotEntity) {
        val project = _activeProject.value ?: return
        if (snapshot.projectId != project.id) return
        onEditorValueChange(TextFieldValue(snapshot.sourceCode, TextRange(0)))
        compileActiveProgram(silent = true)
        _statusMessage.value = "Snapshot '${snapshot.label}' restaurado."
    }

    fun setLocalSyncFolder(uri: Uri, folderDisplayName: String) {
        viewModelScope.launch {
            settingsRepository.updateSettings {
                it.copy(syncFolderUri = uri.toString(), syncFolderName = folderDisplayName)
            }
            syncWorkspaceNow()
        }
    }

    fun clearLocalSyncFolder() {
        viewModelScope.launch {
            settingsRepository.updateSettings {
                it.copy(syncFolderUri = null, syncFolderName = null)
            }
            _statusMessage.value = "Carpeta externa desvinculada. Usando espejo local interno."
        }
    }

    fun syncWorkspaceNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _activeProject.value?.let {
                repository.saveProjectCode(it, _editorValue.value.text, _breakpoints.value)
            }
            val report = repository.syncAllWithLocalFolder(settings.value.syncFolderUri)
            _statusMessage.value = report.summary
            _isSyncing.value = false
        }
    }

    fun buildExportAsmFilename(project: AsmProjectEntity): String =
        syncManager.buildPortableAsmFilename(project.name)

    fun exportActiveProject(uri: Uri) {
        val project = _activeProject.value ?: return
        exportProject(project, uri)
    }

    fun exportProject(project: AsmProjectEntity, uri: Uri) {
        viewModelScope.launch {
            val targetProject = if (project.id == _activeProject.value?.id) {
                repository.saveProjectCode(project, _editorValue.value.text, _breakpoints.value).also {
                    _activeProject.value = it
                }
            } else {
                project
            }
            val result = syncManager.exportProjectToDocumentUri(uri, targetProject)
            result.onSuccess { exportedName ->
                val bytes = targetProject.sourceCode.toByteArray(Charsets.UTF_8).size
                repository.logExport(targetProject.name, true, "Exportado como $exportedName ($bytes B)")
                _statusMessage.value = "Exportado '$exportedName' ($bytes B)."
            }.onFailure { err ->
                repository.logExport(targetProject.name, false, err.message ?: "Error al exportar .asm")
                _statusMessage.value = "Error al exportar archivo .asm."
            }
        }
    }

    fun shareActiveProject(chooserTitle: String, onLaunchChooser: (Intent) -> Unit) {
        val project = _activeProject.value ?: return
        shareProject(project, chooserTitle, onLaunchChooser)
    }

    fun shareProject(
        project: AsmProjectEntity,
        chooserTitle: String,
        onLaunchChooser: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            val targetProject = if (project.id == _activeProject.value?.id) {
                repository.saveProjectCode(project, _editorValue.value.text, _breakpoints.value).also {
                    _activeProject.value = it
                }
            } else {
                project
            }
            val result = syncManager.prepareShareProjectIntent(targetProject, chooserTitle)
            result.onSuccess { chooserIntent ->
                val filename = buildExportAsmFilename(targetProject)
                repository.logShare(targetProject.name, true, "Compartido como $filename")
                onLaunchChooser(chooserIntent)
            }.onFailure { err ->
                repository.logShare(targetProject.name, false, err.message ?: "Error al compartir")
                _statusMessage.value = "No se pudo compartir el proyecto."
            }
        }
    }

    fun importFileAsProject(uri: Uri) {
        viewModelScope.launch {
            val result = syncManager.importSourceFromDocumentUri(uri)
            result.onSuccess { (filename, content) ->
                val arch = when {
                    filename.endsWith(".s", true) -> CpuArchitecture.ARM64
                    content.contains("ecall", true) -> CpuArchitecture.RISCV64
                    content.contains(".org", true) || content.contains("lda ", true) -> CpuArchitecture.MOS6502
                    else -> CpuArchitecture.X86_64
                }
                val created = repository.createProject(
                    name = filename.substringBeforeLast("."),
                    architecture = arch,
                    description = "Importado desde $filename",
                    initialCode = content
                )
                openProject(created)
                _statusMessage.value = "Importado '$filename' (${arch.shortBadge})."
            }.onFailure {
                _statusMessage.value = "No se pudo importar: ${it.localizedMessage}"
            }
        }
    }

    fun applyDisciplineProfile(profile: DisciplineProfile) {
        viewModelScope.launch {
            settingsRepository.applyDisciplineProfile(profile)
            _statusMessage.value = "Perfil '${profile.labelEs}' aplicado."
        }
    }

    fun updateSettings(transform: (IdeSettings) -> IdeSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun updateZoomScale(scale: Float) {
        val clamped = scale.coerceIn(0.65f, 2.20f)
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(zoomScale = clamped) }
        }
    }
}
