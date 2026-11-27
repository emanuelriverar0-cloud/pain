package com.example.asm.model

enum class CpuArchitecture(
    val id: String,
    val displayName: String,
    val shortBadge: String,
    val bitWidth: Int,
    val defaultEndian: Endianness,
    val commentPrefix: String,
    val fileExtension: String,
    val registers: List<String>,
    val quickOpcodes: List<String>,
    val descriptionEs: String,
    val descriptionEn: String
) {
    X86_64(
        id = "x86_64",
        displayName = "x86-64 (Intel)",
        shortBadge = "x64",
        bitWidth = 64,
        defaultEndian = Endianness.LITTLE,
        commentPrefix = ";",
        fileExtension = "asm",
        registers = listOf("RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP", "R8", "R9", "R10", "R11"),
        quickOpcodes = listOf("MOV", "ADD", "SUB", "MUL", "CMP", "JMP", "JE", "JNE", "PUSH", "POP", "CALL", "RET", "SYSCALL"),
        descriptionEs = "Arquitectura CISC de 64 bits con sintaxis Intel, pila descendente y llamadas syscall.",
        descriptionEn = "64-bit CISC architecture with Intel syntax, descending stack, and syscall interface."
    ),
    ARM64(
        id = "arm64",
        displayName = "ARM64 (AArch64)",
        shortBadge = "ARM",
        bitWidth = 64,
        defaultEndian = Endianness.LITTLE,
        commentPrefix = "//",
        fileExtension = "s",
        registers = listOf("X0", "X1", "X2", "X3", "X4", "X5", "X6", "X7", "X8", "X9", "X10", "SP", "LR"),
        quickOpcodes = listOf("MOV", "ADD", "SUB", "MUL", "LDR", "STR", "CMP", "B", "B.EQ", "B.NE", "BL", "RET", "SVC"),
        descriptionEs = "Arquitectura RISC de 64 bits de bajo consumo usada en dispositivos móviles y Apple Silicon.",
        descriptionEn = "64-bit RISC load/store architecture powering mobile devices and modern servers."
    ),
    RISCV64(
        id = "riscv64",
        displayName = "RISC-V (RV64I)",
        shortBadge = "RV64",
        bitWidth = 64,
        defaultEndian = Endianness.LITTLE,
        commentPrefix = "#",
        fileExtension = "s",
        registers = listOf("zero", "ra", "sp", "a0", "a1", "a2", "a3", "a7", "t0", "t1", "t2", "s0", "s1"),
        quickOpcodes = listOf("LI", "LA", "MV", "ADD", "ADDI", "SUB", "LW", "SW", "BEQ", "BNE", "BLT", "JAL", "ECALL"),
        descriptionEs = "ISA abierta y modular basada en principios RISC limpios con ABI estándar a0-a7/t0-t2.",
        descriptionEn = "Open modular RISC ISA with clean load/store semantics and standard ABI registers."
    ),
    MOS6502(
        id = "mos6502",
        displayName = "MOS 6502 (8-bit)",
        shortBadge = "6502",
        bitWidth = 8,
        defaultEndian = Endianness.LITTLE,
        commentPrefix = ";",
        fileExtension = "asm",
        registers = listOf("A", "X", "Y", "SP"),
        quickOpcodes = listOf("LDA", "LDX", "LDY", "STA", "ADC", "SBC", "INX", "DEX", "CMP", "BNE", "BEQ", "JMP", "JSR", "RTS", "BRK"),
        descriptionEs = "Microprocesador clásico de 8 bits con página cero y framebuffer mapeado en $0200-$02FF.",
        descriptionEn = "Classic 8-bit microprocessor with zero-page addressing and memory-mapped display at $0200."
    );

    companion object {
        fun fromId(id: String): CpuArchitecture =
            entries.firstOrNull { it.id == id } ?: X86_64
    }
}

enum class Endianness {
    LITTLE,
    BIG
}

enum class NumberBase {
    HEX,
    DECIMAL,
    BINARY
}

data class InstructionSpec(
    val mnemonic: String,
    val syntax: String,
    val category: String,
    val summaryEs: String,
    val summaryEn: String,
    val flagsAffected: String,
    val example: String,
    val architectures: Set<CpuArchitecture>
)
