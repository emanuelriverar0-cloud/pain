package com.example.asm.backend

import com.example.asm.model.BiosVideoState
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DiagnosticMessage

const val IDE_SCHEMA_VERSION = 2

enum class AsmBuildTarget(val displayName: String, val dialectHint: String) {
    UNIVERSAL("Universal Auto", "Auto-detectado"),
    NASM("NASM (Netwide)", "Intel / ELF / BIN"),
    MASM("MASM / TASM", "DOS / SEGMENT / PROC"),
    EMU8086("EMU8086 (16-bit)", "Modo Real / int 10h / 21h"),
    GAS("GAS (GNU AS)", "AT&T / ARM / RISC-V")
}

data class VideoMetadata(
    val preferredModeHex: Int = 0x03,
    val usesBiosInt10h: Boolean = false,
    val usesProtectedModeTransition: Boolean = false,
    val realModeRequired: Boolean = true
)

data class AsmSourceFileSpec(
    val path: String,
    val architectureId: String,
    val sourceCode: String,
    val sha256: String
)

data class VersionedProjectManifest(
    val schemaVersion: Int = IDE_SCHEMA_VERSION,
    val projectId: String,
    val name: String,
    val architectureId: String,
    val buildTarget: AsmBuildTarget = AsmBuildTarget.UNIVERSAL,
    val videoMetadata: VideoMetadata = VideoMetadata(),
    val files: List<AsmSourceFileSpec>,
    val contentSha256: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class BuildStageLog(
    val stageName: String,
    val durationMs: Long,
    val success: Boolean,
    val detail: String
)

data class BuildArtifact(
    val format: String,
    val sizeBytes: Int,
    val entryAddress: Long,
    val sha256: String
)

data class PipelineBuildResult(
    val target: AsmBuildTarget,
    val architecture: CpuArchitecture,
    val dialectLabel: String,
    val compiledProgram: CompiledProgram,
    val stages: List<BuildStageLog>,
    val artifact: BuildArtifact?,
    val totalBuildTimeMs: Long
)

data class ExecutionSandboxPolicy(
    val maxCycles: Int = 5000,
    val maxMemoryBytes: Int = 65536,
    val timeoutMs: Long = 1500L,
    val allowBiosInt10h: Boolean = true,
    val allowDosInt21h: Boolean = true,
    val allowProtectedModeTransitions: Boolean = true
)

data class SandboxExecutionReport(
    val completed: Boolean,
    val halted: Boolean,
    val exitCode: Int?,
    val cyclesExecuted: Long,
    val durationMs: Long,
    val consoleOutput: String,
    val biosVideo: BiosVideoState,
    val violationReason: String? = null,
    val finalRegisters: Map<String, Long>,
    val memorySnapshotBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = cyclesExecuted.hashCode() + durationMs.hashCode()
}

data class ExecutionStateSnapshot(
    val snapshotId: String,
    val label: String,
    val timestamp: Long,
    val cycleCount: Long,
    val pc: Long,
    val sp: Long,
    val registers: Map<String, Long>,
    val biosVideo: BiosVideoState,
    val memorySha256: String,
    val memoryNonZeroBytes: Int
)

data class SnapshotDiff(
    val registerChanges: Map<String, Pair<Long?, Long?>>,
    val videoModeChanged: Boolean,
    val previousMode: Int,
    val currentMode: Int,
    val cursorMoved: Boolean,
    val previousCursor: Pair<Int, Int>,
    val currentCursor: Pair<Int, Int>,
    val cycleDelta: Long,
    val nonZeroBytesDelta: Int
)

data class AsmTestCase(
    val id: String,
    val name: String,
    val architecture: CpuArchitecture,
    val sourceCode: String,
    val expectedConsoleContains: String? = null,
    val expectedVideoMode: Int? = null,
    val expectedScreenTextContains: String? = null,
    val expectedRegisters: Map<String, Long> = emptyMap(),
    val expectedMemoryBytes: Map<Long, Byte> = emptyMap(),
    val expectErrorContains: String? = null
)

data class AsmTestResult(
    val testId: String,
    val name: String,
    val passed: Boolean,
    val durationMs: Long,
    val failures: List<String>,
    val diagnostics: List<DiagnosticMessage> = emptyList()
)

data class TelemetryReport(
    val totalBuilds: Int,
    val totalExecutions: Int,
    val avgBuildTimeMs: Double,
    val avgExecutionTimeMs: Double,
    val peakMemoryActiveBytes: Int,
    val topFrequentErrors: List<Pair<String, Int>>,
    val bottleneckStage: String?
)
