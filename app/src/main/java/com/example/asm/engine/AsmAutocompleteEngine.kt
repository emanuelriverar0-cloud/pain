package com.example.asm.engine

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.asm.model.CpuArchitecture

enum class AutocompleteKind(val badge: String) {
    INSTRUCTION("OP"),
    REGISTER("REG"),
    DIRECTIVE("DIR"),
    LABEL("LBL"),
    SNIPPET("TPL")
}

data class AutocompleteSuggestion(
    val label: String,
    val detail: String,
    val insertText: String,
    val kind: AutocompleteKind,
    val cursorBackOffset: Int = 0
)

object AsmAutocompleteEngine {

    private data class ExtraOpcode(
        val mnemonic: String,
        val syntax: String,
        val archs: Set<CpuArchitecture>
    )

    private val extraOpcodes = listOf(
        // x86-64 extras beyond IsaKnowledgeBase
        ExtraOpcode("MOVZX", "MOVZX dst, src", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("MOVSX", "MOVSX dst, src", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("XCHG", "XCHG op1, op2", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("IMUL", "IMUL dst, src", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("DIV", "DIV src", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("IDIV", "IDIV src", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("INC", "INC dst", setOf(CpuArchitecture.X86_64, CpuArchitecture.MOS6502)),
        ExtraOpcode("DEC", "DEC dst", setOf(CpuArchitecture.X86_64, CpuArchitecture.MOS6502)),
        ExtraOpcode("NEG", "NEG dst", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64)),
        ExtraOpcode("AND", "AND dst, src", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64, CpuArchitecture.MOS6502)),
        ExtraOpcode("OR", "OR dst, src", setOf(CpuArchitecture.X86_64, CpuArchitecture.RISCV64)),
        ExtraOpcode("NOT", "NOT dst", setOf(CpuArchitecture.X86_64, CpuArchitecture.RISCV64)),
        ExtraOpcode("SHL", "SHL dst, cnt", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("SHR", "SHR dst, cnt", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("TEST", "TEST op1, op2", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("JZ", "JZ label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("JNZ", "JNZ label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("JL", "JL label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("JG", "JG label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("JLE", "JLE label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("JGE", "JGE label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("LOOP", "LOOP label", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("LEA", "LEA dst, [mem]", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("INT", "INT 10h | 21h | 0x80", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("CLI", "CLI", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("STI", "STI", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("LGDT", "LGDT [gdt_ptr]", setOf(CpuArchitecture.X86_64)),
        ExtraOpcode("NOP", "NOP", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64, CpuArchitecture.MOS6502)),
        ExtraOpcode("HLT", "HLT", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64)),

        // ARM64 extras
        ExtraOpcode("MOVZ", "MOVZ Xd, #imm", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("MOVK", "MOVK Xd, #imm", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("MVN", "MVN Xd, Xm", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("ADDS", "ADDS Xd, Xn, op2", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("SUBS", "SUBS Xd, Xn, op2", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("UDIV", "UDIV Xd, Xn, Xm", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("SDIV", "SDIV Xd, Xn, Xm", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("ORR", "ORR Xd, Xn, op2", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("EOR", "EOR Xd, Xn, op2", setOf(CpuArchitecture.ARM64, CpuArchitecture.MOS6502)),
        ExtraOpcode("LSL", "LSL Xd, Xn, #sh", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("LSR", "LSR Xd, Xn, #sh", setOf(CpuArchitecture.ARM64, CpuArchitecture.MOS6502)),
        ExtraOpcode("ASR", "ASR Xd, Xn, #sh", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("B", "B label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("B.LT", "B.LT label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("B.GT", "B.GT label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("B.LE", "B.LE label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("B.GE", "B.GE label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("CBZ", "CBZ Xt, label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("CBNZ", "CBNZ Xt, label", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("STP", "STP Xt1, Xt2, [sp, #-16]!", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("LDP", "LDP Xt1, Xt2, [sp], #16", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("LDRB", "LDRB Wt, [Xn, #off]", setOf(CpuArchitecture.ARM64)),
        ExtraOpcode("STRB", "STRB Wt, [Xn, #off]", setOf(CpuArchitecture.ARM64)),

        // RISC-V extras
        ExtraOpcode("LUI", "LUI rd, imm", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("ANDI", "ANDI rd, rs1, imm", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("ORI", "ORI rd, rs1, imm", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("XORI", "XORI rd, rs1, imm", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("SLLI", "SLLI rd, rs1, shamt", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("SRLI", "SRLI rd, rs1, shamt", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("SRAI", "SRAI rd, rs1, shamt", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BLT", "BLT rs1, rs2, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BGE", "BGE rs1, rs2, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BGT", "BGT rs1, rs2, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BLE", "BLE rs1, rs2, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BEQZ", "BEQZ rs, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BNEZ", "BNEZ rs, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BGTZ", "BGTZ rs, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("BLTZ", "BLTZ rs, label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("J", "J label", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("JALR", "JALR rd, rs1, 0", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("LB", "LB rd, off(rs1)", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("SB", "SB rs2, off(rs1)", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("LD", "LD rd, off(rs1)", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("SD", "SD rs2, off(rs1)", setOf(CpuArchitecture.RISCV64)),
        ExtraOpcode("EBREAK", "EBREAK", setOf(CpuArchitecture.RISCV64)),

        // MOS 6502 extras
        ExtraOpcode("LDY", "LDY #\$nn | \$addr", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("STX", "STX \$addr", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("STY", "STY \$addr", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("SBC", "SBC #\$nn | \$addr", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("INY", "INY", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("DEY", "DEY", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("TAX", "TAX", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("TXA", "TXA", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("TAY", "TAY", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("TYA", "TYA", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("ORA", "ORA #\$nn | \$addr", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("CPX", "CPX #\$nn", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("CPY", "CPY #\$nn", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("BCC", "BCC label", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("BCS", "BCS label", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("CLC", "CLC", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("SEC", "SEC", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("PHA", "PHA", setOf(CpuArchitecture.MOS6502)),
        ExtraOpcode("PLA", "PLA", setOf(CpuArchitecture.MOS6502))
    )

    private val zeroOpSet = setOf(
        "RET", "NOP", "SYSCALL", "HLT", "LEAVE", "ECALL", "EBREAK",
        "RTS", "RTI", "BRK", "INX", "INY", "DEX", "DEY",
        "TAX", "TXA", "TAY", "TYA", "TXS", "TSX", "PHA", "PLA",
        "CLC", "SEC", "SED", "CLI", "SEI"
    )

    private val jumpTargetMnemonics = setOf(
        "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE", "LOOP", "CALL",
        "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "BL", "CBZ", "CBNZ",
        "J", "JAL", "BEQ", "BNE", "BLT", "BGE", "BGT", "BLE", "BEQZ", "BNEZ", "BGTZ", "BLTZ",
        "JSR", "BCC", "BCS", "BMI", "BPL"
    )

    private val branchMultiArgTargetMnemonics = setOf(
        "CBZ", "CBNZ", "BEQ", "BNE", "BLT", "BGE", "BGT", "BLE", "JAL"
    )

    private val extraRegsByArch = mapOf(
        CpuArchitecture.X86_64 to listOf("EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP", "R12", "R13", "R14", "R15", "AL", "BL", "CL", "DL"),
        CpuArchitecture.ARM64 to listOf("W0", "W1", "W2", "W3", "W4", "X11", "X12", "X29", "X30", "XZR", "WZR"),
        CpuArchitecture.RISCV64 to listOf("x0", "x1", "x2", "x5", "x6", "x7", "x10", "x11", "x12", "x17", "t3", "t4", "s2"),
        CpuArchitecture.MOS6502 to emptyList()
    )

    fun suggest(
        value: TextFieldValue,
        arch: CpuArchitecture,
        forceShow: Boolean = false
    ): List<AutocompleteSuggestion> {
        val text = value.text
        val cursor = value.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineBeforeCursor = text.substring(lineStart, cursor)

        // Do not autocomplete inside comments or quotes
        val commentStart = AsmSyntaxHighlighter.findCommentStart(lineBeforeCursor, arch)
        if (commentStart >= 0) return emptyList()
        if (isInsideQuotes(lineBeforeCursor)) return emptyList()

        // Find active partial word directly before cursor
        var wordStart = cursor
        while (wordStart > lineStart && isTokenChar(text[wordStart - 1])) {
            wordStart--
        }
        val rawToken = text.substring(wordStart, cursor)
        val tokenUpper = rawToken.uppercase()
        val beforeTokenOnLine = text.substring(lineStart, wordStart)

        // Strip optional label prefix `loop: ...`
        val strippedLinePrefix = stripOptionalLabelPrefix(beforeTokenOnLine).trimStart()
        val inMnemonicPosition = strippedLinePrefix.isEmpty()

        // Parse active mnemonic if we are in operand position
        val prefixParts = strippedLinePrefix.split(Regex("\\s+"), limit = 2)
        val activeMnemonic = prefixParts.firstOrNull()?.uppercase().orEmpty()
        val operandsBeforeToken = prefixParts.getOrNull(1).orEmpty()
        val commaCountBeforeToken = countTopLevelCommas(operandsBeforeToken)

        val expectsJumpLabel = when {
            activeMnemonic in branchMultiArgTargetMnemonics -> {
                val neededCommas = if (activeMnemonic in setOf("CBZ", "CBNZ", "JAL")) 1 else 2
                commaCountBeforeToken >= neededCommas
            }
            activeMnemonic in jumpTargetMnemonics -> commaCountBeforeToken == 0
            else -> false
        }

        // Only stay silent on empty lines unless forceShow or directly in an operand/jump context
        val afterOperandDelimiter = !inMnemonicPosition && (
            beforeTokenOnLine.endsWith(" ") ||
                beforeTokenOnLine.endsWith("\t") ||
                beforeTokenOnLine.endsWith(",")
            )
        if (tokenUpper.isEmpty() && !forceShow && !afterOperandDelimiter) {
            return emptyList()
        }

        val labels = extractLabelsAndSymbols(text, arch)
        val suggestions = mutableListOf<AutocompleteSuggestion>()

        if (inMnemonicPosition) {
            addInstructionSuggestions(suggestions, tokenUpper, arch)
            addDirectiveSuggestions(suggestions, tokenUpper, arch)
            if (forceShow && tokenUpper.isEmpty()) {
                addStarterTemplates(suggestions, arch)
            }
        } else if (expectsJumpLabel) {
            addLabelSuggestions(suggestions, tokenUpper, rawToken, labels, allowEmptyMatch = true)
            if (tokenUpper.isNotEmpty()) {
                addRegisterSuggestions(suggestions, tokenUpper, arch, allowEmptyMatch = false)
            }
        } else {
            // Operand position: prioritize registers, symbols/labels, and addressing snippets
            addRegisterSuggestions(suggestions, tokenUpper, arch, allowEmptyMatch = afterOperandDelimiter || forceShow)
            addLabelSuggestions(suggestions, tokenUpper, rawToken, labels, allowEmptyMatch = afterOperandDelimiter || forceShow)
            addOperandSnippets(suggestions, tokenUpper, activeMnemonic, commaCountBeforeToken, arch)
        }

        return suggestions
            .distinctBy { "${it.kind}:${it.label.uppercase()}" }
            .take(10)
    }

    fun applySuggestion(
        current: TextFieldValue,
        suggestion: AutocompleteSuggestion
    ): TextFieldValue {
        val text = current.text
        val cursor = current.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        var wordStart = cursor
        while (wordStart > lineStart && isTokenChar(text[wordStart - 1])) {
            wordStart--
        }

        // If preceded directly by comma without space (e.g. `mov rax,`), insert a leading space for readability
        val prefixInsertion = if (wordStart == cursor && wordStart > lineStart && text[wordStart - 1] == ',') {
            " ${suggestion.insertText}"
        } else {
            suggestion.insertText
        }

        val newText = text.replaceRange(wordStart, cursor, prefixInsertion)
        val nextCursor = (wordStart + prefixInsertion.length - suggestion.cursorBackOffset)
            .coerceIn(0, newText.length)
        return TextFieldValue(newText, TextRange(nextCursor))
    }

    private fun addInstructionSuggestions(
        out: MutableList<AutocompleteSuggestion>,
        tokenUpper: String,
        arch: CpuArchitecture
    ) {
        val primarySpecs = IsaKnowledgeBase.instructions
            .filter { arch in it.architectures }
            .map { Triple(it.mnemonic, it.syntax, it.mnemonic !in zeroOpSet) }
        val extraSpecs = extraOpcodes
            .filter { arch in it.archs }
            .map { Triple(it.mnemonic, it.syntax, it.mnemonic !in zeroOpSet) }

        val allOps = (primarySpecs + extraSpecs).distinctBy { it.first }

        val matches = if (tokenUpper.isEmpty()) {
            val quick = arch.quickOpcodes.withIndex().associate { it.value.uppercase() to it.index }
            allOps.sortedBy { quick[it.first] ?: 999 }
        } else {
            val prefixMatches = allOps.filter { it.first.startsWith(tokenUpper) }
            val containsMatches = allOps.filter { !it.first.startsWith(tokenUpper) && it.first.contains(tokenUpper) }
            prefixMatches + containsMatches
        }

        matches.forEach { (mnemonic, syntax, takesOperands) ->
            out.add(
                AutocompleteSuggestion(
                    label = mnemonic,
                    detail = syntax,
                    insertText = if (takesOperands) "${mnemonic.lowercase()} " else mnemonic.lowercase(),
                    kind = AutocompleteKind.INSTRUCTION
                )
            )
        }
    }

    private fun addDirectiveSuggestions(
        out: MutableList<AutocompleteSuggestion>,
        tokenUpper: String,
        arch: CpuArchitecture
    ) {
        val dirs = when (arch) {
            CpuArchitecture.X86_64 -> listOf(
                "section .text" to "Sección de código",
                "section .data" to "Sección de datos",
                "global _start" to "Punto de entrada",
                "db" to "Byte / string",
                "dw" to "Word (16-bit)",
                "dd" to "Dword (32-bit)",
                "dq" to "Qword (64-bit)",
                "equ" to "Constante simbólica"
            )
            CpuArchitecture.ARM64 -> listOf(
                ".text" to "Sección de código",
                ".data" to "Sección de datos",
                ".global _start" to "Punto de entrada",
                ".asciz" to "Cadena terminada en 0",
                ".word" to "Entero 32-bit",
                ".quad" to "Entero 64-bit",
                ".byte" to "Byte 8-bit"
            )
            CpuArchitecture.RISCV64 -> listOf(
                ".text" to "Sección de código",
                ".data" to "Sección de datos",
                ".globl _start" to "Punto de entrada",
                ".asciz" to "Cadena terminada en 0",
                ".string" to "Cadena UTF-8",
                ".word" to "Entero 32-bit",
                ".byte" to "Byte 8-bit"
            )
            CpuArchitecture.MOS6502 -> listOf(
                ".org" to "Dirección origen (\$0600)",
                ".byte" to "Bytes en memoria",
                ".word" to "Dirección 16-bit",
                ".ascii" to "Cadena ASCII",
                ".asciz" to "Cadena ASCII + 0"
            )
        }

        dirs.filter { (dir, _) ->
            tokenUpper.isEmpty() || dir.uppercase().startsWith(tokenUpper) || dir.uppercase().contains(tokenUpper)
        }.forEach { (dir, desc) ->
            out.add(
                AutocompleteSuggestion(
                    label = dir,
                    detail = desc,
                    insertText = "$dir ",
                    kind = AutocompleteKind.DIRECTIVE
                )
            )
        }
    }

    private fun addRegisterSuggestions(
        out: MutableList<AutocompleteSuggestion>,
        tokenUpper: String,
        arch: CpuArchitecture,
        allowEmptyMatch: Boolean
    ) {
        val allRegs = (arch.registers + extraRegsByArch[arch].orEmpty()).distinctBy { it.uppercase() }
        val filtered = if (tokenUpper.isEmpty()) {
            if (allowEmptyMatch) arch.registers else emptyList()
        } else {
            val starts = allRegs.filter { it.uppercase().startsWith(tokenUpper) }
            val contains = allRegs.filter { !it.uppercase().startsWith(tokenUpper) && it.uppercase().contains(tokenUpper) }
            starts + contains
        }

        filtered.forEach { reg ->
            val formatted = if (arch == CpuArchitecture.MOS6502) reg.uppercase() else reg.lowercase()
            out.add(
                AutocompleteSuggestion(
                    label = reg,
                    detail = "${arch.shortBadge} reg",
                    insertText = formatted,
                    kind = AutocompleteKind.REGISTER
                )
            )
        }
    }

    private fun addLabelSuggestions(
        out: MutableList<AutocompleteSuggestion>,
        tokenUpper: String,
        rawToken: String,
        labels: List<Pair<String, String>>,
        allowEmptyMatch: Boolean
    ) {
        val filtered = if (tokenUpper.isEmpty()) {
            if (allowEmptyMatch) labels else emptyList()
        } else {
            labels.filter { (name, _) ->
                name.uppercase().startsWith(tokenUpper) && !name.equals(rawToken, ignoreCase = false)
            }
        }
        filtered.forEach { (name, kindDesc) ->
            out.add(
                AutocompleteSuggestion(
                    label = name,
                    detail = kindDesc,
                    insertText = name,
                    kind = AutocompleteKind.LABEL
                )
            )
        }
    }

    private fun addOperandSnippets(
        out: MutableList<AutocompleteSuggestion>,
        tokenUpper: String,
        mnemonic: String,
        commaCount: Int,
        arch: CpuArchitecture
    ) {
        if (tokenUpper.isNotEmpty() && !tokenUpper.startsWith("#") && !tokenUpper.startsWith("0X") && !tokenUpper.startsWith("$")) {
            return
        }
        val list = mutableListOf<AutocompleteSuggestion>()
        when (arch) {
            CpuArchitecture.ARM64 -> {
                if (mnemonic in setOf("LDR", "STR", "STP", "LDP", "LDRB", "STRB") && commaCount >= 1) {
                    list.add(AutocompleteSuggestion("[x0, #0]", "Memoria base + offset", "[x0, #0]", AutocompleteKind.SNIPPET))
                    list.add(AutocompleteSuggestion("[sp, #-16]!", "Push pila ARM64", "[sp, #-16]!", AutocompleteKind.SNIPPET))
                } else {
                    list.add(AutocompleteSuggestion("#0", "Inmediato ARM64", "#", AutocompleteKind.SNIPPET))
                    list.add(AutocompleteSuggestion("#0x10", "Inmediato hex", "#0x", AutocompleteKind.SNIPPET))
                }
            }
            CpuArchitecture.X86_64 -> {
                if (mnemonic == "INT") {
                    list.add(AutocompleteSuggestion("10h", "BIOS Video (AH=00h..0Eh)", "10h", AutocompleteKind.SNIPPET))
                    list.add(AutocompleteSuggestion("21h", "DOS Services (AH=09h/4Ch)", "21h", AutocompleteKind.SNIPPET))
                    list.add(AutocompleteSuggestion("0x80", "Syscall Linux x86", "0x80", AutocompleteKind.SNIPPET))
                } else {
                    list.add(AutocompleteSuggestion("0x10", "Literal hexadecimal", "0x", AutocompleteKind.SNIPPET))
                    list.add(AutocompleteSuggestion("[rbx]", "Memoria indirecta", "[rbx]", AutocompleteKind.SNIPPET))
                }
            }
            CpuArchitecture.RISCV64 -> {
                if (mnemonic in setOf("LW", "SW", "LD", "SD", "LB", "SB") && commaCount >= 1) {
                    list.add(AutocompleteSuggestion("0(sp)", "Desplazamiento pila", "0(sp)", AutocompleteKind.SNIPPET))
                } else {
                    list.add(AutocompleteSuggestion("0x10", "Literal hexadecimal", "0x", AutocompleteKind.SNIPPET))
                }
            }
            CpuArchitecture.MOS6502 -> {
                list.add(AutocompleteSuggestion("#\$00", "Inmediato 6502", "#\$", AutocompleteKind.SNIPPET))
                list.add(AutocompleteSuggestion("\$0200, X", "Framebuffer indexado", "\$0200, X", AutocompleteKind.SNIPPET))
            }
        }
        list.filter { tokenUpper.isEmpty() || it.label.uppercase().startsWith(tokenUpper) }
            .forEach { out.add(it) }
    }

    private fun addStarterTemplates(
        out: MutableList<AutocompleteSuggestion>,
        arch: CpuArchitecture
    ) {
        when (arch) {
            CpuArchitecture.X86_64 -> {
                out.add(AutocompleteSuggestion("_start:", "Etiqueta inicial", "_start:\n    ", AutocompleteKind.SNIPPET))
                out.add(AutocompleteSuggestion("mov rax, 0", "Plantilla MOV", "mov rax, 0", AutocompleteKind.SNIPPET))
            }
            CpuArchitecture.ARM64 -> {
                out.add(AutocompleteSuggestion("_start:", "Etiqueta inicial", "_start:\n    ", AutocompleteKind.SNIPPET))
                out.add(AutocompleteSuggestion("mov x0, #0", "Plantilla MOV", "mov x0, #0", AutocompleteKind.SNIPPET))
            }
            CpuArchitecture.RISCV64 -> {
                out.add(AutocompleteSuggestion("_start:", "Etiqueta inicial", "_start:\n    ", AutocompleteKind.SNIPPET))
                out.add(AutocompleteSuggestion("li a0, 0", "Plantilla LI", "li a0, 0", AutocompleteKind.SNIPPET))
            }
            CpuArchitecture.MOS6502 -> {
                out.add(AutocompleteSuggestion("start:", "Etiqueta inicial", "start:\n    ", AutocompleteKind.SNIPPET))
                out.add(AutocompleteSuggestion("lda #\$00", "Plantilla LDA", "lda #\$00", AutocompleteKind.SNIPPET))
            }
        }
    }

    private fun extractLabelsAndSymbols(text: String, arch: CpuArchitecture): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val seen = mutableSetOf<String>()
        text.lineSequence().forEach { raw ->
            val commentIdx = AsmSyntaxHighlighter.findCommentStart(raw, arch)
            val code = (if (commentIdx >= 0) raw.substring(0, commentIdx) else raw).trim()
            if (code.isEmpty()) return@forEach

            val colonIdx = code.indexOf(':')
            if (colonIdx > 0 && !code.substring(0, colonIdx).contains(' ')) {
                val lbl = code.substring(0, colonIdx).trim()
                if (lbl.isNotEmpty() && seen.add(lbl.uppercase())) {
                    result.add(lbl to "Etiqueta")
                }
            } else {
                val dataMatch = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s+(?:db|dw|dd|dq|equ)\\b", RegexOption.IGNORE_CASE)
                    .find(code)
                if (dataMatch != null) {
                    val sym = dataMatch.groupValues[1]
                    if (seen.add(sym.uppercase())) {
                        result.add(sym to "Dato / Const")
                    }
                }
            }
        }
        return result
    }

    private fun isTokenChar(c: Char): Boolean =
        c.isLetterOrDigit() || c in setOf('.', '_', '#', '$')

    private fun stripOptionalLabelPrefix(lineBeforeWord: String): String {
        val trimmed = lineBeforeWord.trimStart()
        var inQuote = false
        for (i in trimmed.indices) {
            val c = trimmed[i]
            if (c == '"' || c == '\'') inQuote = !inQuote
            if (!inQuote && c == ':') {
                return trimmed.substring(i + 1)
            }
            if (!inQuote && c.isWhitespace()) return trimmed
        }
        return trimmed
    }

    private fun countTopLevelCommas(raw: String): Int {
        var count = 0
        var inQuote: Char? = null
        var depth = 0
        for (c in raw) {
            when {
                inQuote != null -> if (c == inQuote) inQuote = null
                c == '"' || c == '\'' -> inQuote = c
                c == '[' || c == '(' -> depth++
                c == ']' || c == ')' -> depth = (depth - 1).coerceAtLeast(0)
                c == ',' && depth == 0 -> count++
            }
        }
        return count
    }

    private fun isInsideQuotes(raw: String): Boolean {
        var inQuote: Char? = null
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (inQuote != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == inQuote) inQuote = null
            } else if (c == '"' || c == '\'') {
                inQuote = c
            }
            i++
        }
        return inQuote != null
    }
}
