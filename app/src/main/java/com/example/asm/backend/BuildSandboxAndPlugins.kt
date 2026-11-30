package com.example.asm.backend

import com.example.asm.engine.MultiArchAssembler
import com.example.asm.engine.MultiArchVm
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DiagnosticMessage
import com.example.asm.model.VmState
import java.security.MessageDigest
import java.util.UUID

interface AsmBackendPlugin {
    val pluginId: String
    val displayName: String
    val version: String
}

interface LinterPlugin : AsmBackendPlugin {
    fun analyze(source: String, architecture: CpuArchitecture): List<LinterFinding>
}

interface VisualizerPlugin : AsmBackendPlugin {
    fun summarizeState(state: VmState): String
}

object AsmPluginRegistry {
    private val linterPlugins = linkedMapOf<String, LinterPlugin>()
    private val visualizerPlugins = linkedMapOf<String, VisualizerPlugin>()

    init {
        registerLinter(object : LinterPlugin {
            override val pluginId = "core.bios.int10h.linter"
            override val displayName = "BIOS int 10h & GDT Linter"
            override val version = "1.0.0"
            override fun analyze(source: String, architecture: CpuArchitecture) =
                AsmLinterService.lint(source, architecture)
        })
        registerVisualizer(object : VisualizerPlugin {
            override val pluginId = "core.bios.video.visualizer"
            override val displayName = "BIOS VGA Text/13h Visualizer"
            override val version = "1.0.0"
            override fun summarizeState(state: VmState): String {
                val modeStr = "Modo %02Xh".format(state.biosVideo.mode)
                return "$modeStr · Cursor (${state.biosVideo.cursorRow},${state.biosVideo.cursorCol}) · Pixels=${state.biosVideo.pixels13h.size}"
            }
        })
    }

    fun registerLinter(plugin: LinterPlugin) {
        linterPlugins[plugin.pluginId] = plugin
    }

    fun registerVisualizer(plugin: VisualizerPlugin) {
        visualizerPlugins[plugin.pluginId] = plugin
    }

    fun runAllLinters(source: String, arch: CpuArchitecture): List<LinterFinding> =
        linterPlugins.values.flatMap { it.analyze(source, arch) }

    fun listPlugins(): List<AsmBackendPlugin> =
        (linterPlugins.values + visualizerPlugins.values).toList()
}

class ConfigurableBuildPipeline(
    private val assembler: MultiArchAssembler = MultiArchAssembler()
) {
    fun build(
        source: String,
        fallbackArch: CpuArchitecture,
        target: AsmBuildTarget = AsmBuildTarget.UNIVERSAL
    ): PipelineBuildResult {
        val stages = mutableListOf<BuildStageLog>()
        val tTotalStart = System.currentTimeMillis()

        // Stage 1: Macro expansion + Two-Pass Semantic Analysis
        val t1 = System.currentTimeMillis()
        val macroRes = MacroSnippetEngine.expandMacros(source)
        val effectiveArchHint = when (target) {
            AsmBuildTarget.NASM, AsmBuildTarget.MASM, AsmBuildTarget.EMU8086 -> CpuArchitecture.X86_64
            else -> fallbackArch
        }
        val twoPass = TwoPassSemanticAnalyzer.analyze(macroRes.expandedSource, effectiveArchHint)
        stages.add(
            BuildStageLog(
                stageName = "Pass 1/2 Lex & Link (${target.displayName})",
                durationMs = (System.currentTimeMillis() - t1).coerceAtLeast(1L),
                success = twoPass.unresolvedSymbols.isEmpty(),
                detail = "${twoPass.tokenCount} tokens · ${twoPass.symbolTableLines.size} símbolos · ${twoPass.forwardReferences.size} ref. futuras"
            )
        )

        // Stage 2: Target Assembly & Linking
        val t2 = System.currentTimeMillis()
        val universal = assembler.assembleUniversal(macroRes.expandedSource, effectiveArchHint)
        val extraDiagnostics = mutableListOf<DiagnosticMessage>()
        val lintFindings = AsmPluginRegistry.runAllLinters(macroRes.expandedSource, universal.detectedArchitecture)
        lintFindings.forEach { f ->
            extraDiagnostics.add(DiagnosticMessage(f.lineNumber, 1, f.severity, "[${f.ruleId}] ${f.messageEs}"))
        }
        val mergedProgram = universal.program.copy(
            diagnostics = (universal.program.diagnostics + extraDiagnostics).distinctBy { "${it.line}:${it.message}" }
        )
        stages.add(
            BuildStageLog(
                stageName = "Target Emit (${universal.dialectLabel})",
                durationMs = (System.currentTimeMillis() - t2).coerceAtLeast(1L),
                success = mergedProgram.success,
                detail = if (mergedProgram.success) {
                    "${mergedProgram.codeBytes.size}B código + ${mergedProgram.dataBytes.size}B datos"
                } else {
                    "${mergedProgram.errorCount} error(es)"
                }
            )
        )

        // Stage 3: Artifact Packaging
        val t3 = System.currentTimeMillis()
        val artifact = if (mergedProgram.success) {
            val allBytes = mergedProgram.codeBytes + mergedProgram.dataBytes
            val format = when (target) {
                AsmBuildTarget.EMU8086 -> "COM/BIN 16-bit"
                AsmBuildTarget.MASM -> "MZ/OBJ"
                AsmBuildTarget.NASM -> "ELF64/BIN"
                AsmBuildTarget.GAS -> "ELF Object"
                AsmBuildTarget.UNIVERSAL -> "${universal.detectedArchitecture.shortBadge} BIN"
            }
            BuildArtifact(
                format = format,
                sizeBytes = allBytes.size,
                entryAddress = mergedProgram.entryAddress,
                sha256 = sha256Hex(allBytes)
            )
        } else null
        stages.add(
            BuildStageLog(
                stageName = "Artifact Link & Checksum",
                durationMs = (System.currentTimeMillis() - t3).coerceAtLeast(1L),
                success = artifact != null,
                detail = artifact?.let { "${it.format} · ${it.sizeBytes}B · ${it.sha256.take(10)}…" } ?: "Sin artefacto"
            )
        )

        val totalMs = (System.currentTimeMillis() - tTotalStart).coerceAtLeast(1L)
        return PipelineBuildResult(
            target = target,
            architecture = universal.detectedArchitecture,
            dialectLabel = universal.dialectLabel,
            compiledProgram = mergedProgram,
            stages = stages,
            artifact = artifact,
            totalBuildTimeMs = totalMs
        )
    }

    companion object {
        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

class ExecutionSandbox(
    private val vm: MultiArchVm = MultiArchVm()
) {
    fun execute(
        program: CompiledProgram,
        policy: ExecutionSandboxPolicy = ExecutionSandboxPolicy()
    ): SandboxExecutionReport {
        val t0 = System.currentTimeMillis()
        var current = vm.createInitialState(program)
        var cycles = 0
        var violation: String? = null

        if (current.memory.size > policy.maxMemoryBytes) {
            return SandboxExecutionReport(
                completed = false,
                halted = true,
                exitCode = -1,
                cyclesExecuted = 0L,
                durationMs = 0L,
                consoleOutput = "",
                biosVideo = current.biosVideo,
                violationReason = "Sandbox: memoria asignada (${current.memory.size}B) excede límite (${policy.maxMemoryBytes}B).",
                finalRegisters = current.registers,
                memorySnapshotBytes = ByteArray(0)
            )
        }

        while (!current.halted && cycles < policy.maxCycles) {
            val elapsed = System.currentTimeMillis() - t0
            if (elapsed > policy.timeoutMs) {
                violation = "Sandbox: timeout de ${policy.timeoutMs} ms superado tras $cycles ciclos."
                break
            }

            val instr = program.instructions[current.pc]
            if (instr != null && instr.mnemonic == "INT") {
                val vec = instr.operands.firstOrNull()?.let { MultiArchAssembler.parseNumber(it) }
                if (vec == 0x10L && !policy.allowBiosInt10h) {
                    violation = "Sandbox: política bloqueó interrupción BIOS int 10h."
                    break
                }
                if (vec == 0x21L && !policy.allowDosInt21h) {
                    violation = "Sandbox: política bloqueó interrupción DOS int 21h."
                    break
                }
            }

            current = vm.step(current, program)
            cycles++

            if (!current.biosVideo.realModeActive && !policy.allowProtectedModeTransitions) {
                violation = "Sandbox: transición a Modo Protegido (CR0.PE=1) deshabilitada por política."
                break
            }
        }

        if (violation == null && !current.halted && cycles >= policy.maxCycles) {
            violation = "Sandbox: límite de ${policy.maxCycles} ciclos de CPU alcanzado."
        }

        val duration = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
        return SandboxExecutionReport(
            completed = violation == null && current.lastError == null,
            halted = current.halted || violation != null,
            exitCode = current.exitCode,
            cyclesExecuted = current.cycleCount,
            durationMs = duration,
            consoleOutput = current.consoleOutput,
            biosVideo = current.biosVideo,
            violationReason = violation ?: current.lastError,
            finalRegisters = current.registers,
            memorySnapshotBytes = current.memory
        )
    }
}

class EmulatorOrchestrator(
    private val pipeline: ConfigurableBuildPipeline = ConfigurableBuildPipeline(),
    private val sandbox: ExecutionSandbox = ExecutionSandbox()
) {
    fun buildAndRunReproducible(
        source: String,
        fallbackArch: CpuArchitecture,
        target: AsmBuildTarget = AsmBuildTarget.UNIVERSAL,
        policy: ExecutionSandboxPolicy = ExecutionSandboxPolicy()
    ): Pair<PipelineBuildResult, SandboxExecutionReport?> {
        val build = pipeline.build(source, fallbackArch, target)
        if (!build.compiledProgram.success) return build to null
        val exec = sandbox.execute(build.compiledProgram, policy)
        return build to exec
    }
}

object VmExecutionSnapshotService {

    fun capture(state: VmState, label: String = "Snap"): ExecutionStateSnapshot {
        val memHash = ConfigurableBuildPipeline.sha256Hex(state.memory)
        val nonZero = state.memory.count { it.toInt() != 0 }
        return ExecutionStateSnapshot(
            snapshotId = UUID.randomUUID().toString().take(8),
            label = label,
            timestamp = System.currentTimeMillis(),
            cycleCount = state.cycleCount,
            pc = state.pc,
            sp = state.sp,
            registers = state.registers.toMap(),
            biosVideo = state.biosVideo,
            memorySha256 = memHash,
            memoryNonZeroBytes = nonZero
        )
    }

    fun diff(previous: ExecutionStateSnapshot, current: ExecutionStateSnapshot): SnapshotDiff {
        val keys = (previous.registers.keys + current.registers.keys).distinct()
        val regChanges = linkedMapOf<String, Pair<Long?, Long?>>()
        keys.forEach { k ->
            val oldV = previous.registers[k]
            val newV = current.registers[k]
            if (oldV != newV) {
                regChanges[k] = oldV to newV
            }
        }
        return SnapshotDiff(
            registerChanges = regChanges,
            videoModeChanged = previous.biosVideo.mode != current.biosVideo.mode ||
                previous.biosVideo.modeConfigured != current.biosVideo.modeConfigured,
            previousMode = previous.biosVideo.mode,
            currentMode = current.biosVideo.mode,
            cursorMoved = previous.biosVideo.cursorRow != current.biosVideo.cursorRow ||
                previous.biosVideo.cursorCol != current.biosVideo.cursorCol,
            previousCursor = previous.biosVideo.cursorRow to previous.biosVideo.cursorCol,
            currentCursor = current.biosVideo.cursorRow to current.biosVideo.cursorCol,
            cycleDelta = current.cycleCount - previous.cycleCount,
            nonZeroBytesDelta = current.memoryNonZeroBytes - previous.memoryNonZeroBytes
        )
    }
}
