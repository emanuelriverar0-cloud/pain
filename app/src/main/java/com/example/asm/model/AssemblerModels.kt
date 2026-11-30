package com.example.asm.model

enum class DiagnosticSeverity {
    INFO,
    WARNING,
    ERROR
}

data class DiagnosticMessage(
    val line: Int,
    val column: Int = 1,
    val severity: DiagnosticSeverity,
    val message: String
)

data class AssembledLine(
    val lineNumber: Int,
    val address: Long,
    val bytes: ByteArray,
    val source: String,
    val label: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AssembledLine) return false
        return lineNumber == other.lineNumber && address == other.address && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = lineNumber
        result = 31 * result + address.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

sealed interface DecodedInstruction {
    val lineNumber: Int
    val address: Long
    val byteLength: Int
    val rawBytes: ByteArray
    val mnemonic: String
    val operands: List<String>
    val sourceLine: String
}

data class SimpleInstruction(
    override val lineNumber: Int,
    override val address: Long,
    override val byteLength: Int,
    override val rawBytes: ByteArray,
    override val mnemonic: String,
    override val operands: List<String>,
    override val sourceLine: String
) : DecodedInstruction {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SimpleInstruction) return false
        return lineNumber == other.lineNumber && address == other.address && mnemonic == other.mnemonic
    }

    override fun hashCode(): Int = 31 * lineNumber + address.hashCode()
}

data class CompiledProgram(
    val architecture: CpuArchitecture,
    val assembledLines: List<AssembledLine>,
    val instructions: Map<Long, DecodedInstruction>,
    val addressToLineMap: Map<Long, Int>,
    val lineToAddressMap: Map<Int, Long>,
    val symbolTable: Map<String, Long>,
    val codeBytes: ByteArray,
    val dataBytes: ByteArray,
    val codeBaseAddress: Long,
    val dataBaseAddress: Long,
    val entryAddress: Long,
    val diagnostics: List<DiagnosticMessage>,
    val success: Boolean,
    val buildTimeMs: Long = 0L
) {
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }

    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = architecture.hashCode() + success.hashCode()
}

data class CpuFlags(
    val zero: Boolean = false,
    val negative: Boolean = false,
    val carry: Boolean = false,
    val overflow: Boolean = false,
    val direction: Boolean = false
)

data class MemoryWriteEvent(
    val address: Long,
    val size: Int,
    val cycle: Long
)

data class BiosVideoState(
    val mode: Int = 0x03,
    val modeConfigured: Boolean = false,
    val realModeActive: Boolean = true,
    val cursorRow: Int = 0,
    val cursorCol: Int = 0,
    val cursorVisible: Boolean = true,
    val textRows: List<String> = emptyList(),
    val pixels13h: Map<Int, Int> = emptyMap(),
    val lastFunction: String? = null
)

data class VmState(
    val architecture: CpuArchitecture,
    val registers: Map<String, Long>,
    val pc: Long,
    val sp: Long,
    val flags: CpuFlags = CpuFlags(),
    val memory: ByteArray,
    val memoryBase: Long,
    val codeBase: Long,
    val dataBase: Long,
    val stackBase: Long,
    val consoleOutput: String = "",
    val cycleCount: Long = 0L,
    val halted: Boolean = false,
    val exitCode: Int? = null,
    val lastError: String? = null,
    val changedRegisters: Set<String> = emptySet(),
    val lastMemoryWrites: List<MemoryWriteEvent> = emptyList(),
    val currentLine: Int? = null,
    val callStack: List<String> = emptyList(),
    val biosVideo: BiosVideoState = BiosVideoState(),
    val cr0: Long = 0L,
    val segmentRegisters: Map<String, Long> = mapOf(
        "CS" to 0L,
        "DS" to 0L,
        "ES" to 0L,
        "SS" to 0L
    ),
    val stdinQueue: String = "",
    val awaitingInput: Boolean = false,
    val inputPromptReason: String? = null
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = cycleCount.hashCode() + pc.hashCode()
}

data class RamTelemetryPoint(
    val cycle: Long,
    val activeBytes: Int,
    val stackBytes: Int,
    val staticBytes: Int,
    val writesInStep: Int,
    val lineNumber: Int? = null
)

