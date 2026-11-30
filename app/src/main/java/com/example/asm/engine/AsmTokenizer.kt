package com.example.asm.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.example.asm.model.CpuArchitecture

enum class SyntaxTheme(
    val id: String,
    val label: String,
    val opcode: Color,
    val register: Color,
    val directive: Color,
    val labelColor: Color,
    val number: Color,
    val stringColor: Color,
    val comment: Color,
    val punctuation: Color,
    val defaultText: Color,
    val editorBackground: Color? = null
) {
    PREMIUM_CYBER(
        id = "premium_cyber",
        label = "Cyan Premium",
        opcode = Color(0xFF00E5FF),
        register = Color(0xFFC084FC),
        directive = Color(0xFFFBBF24),
        labelColor = Color(0xFFE2E8F0),
        number = Color(0xFF4ADE80),
        stringColor = Color(0xFF86EFAC),
        comment = Color(0x999CA3AF),
        punctuation = Color(0xFF94A3B8),
        defaultText = Color(0xFFE5E7EB)
    ),
    CLASSIC_TERMINAL(
        id = "classic_terminal",
        label = "Classic Terminal",
        opcode = Color(0xFFFFFFFF),
        register = Color(0xFFD4D4D8),
        directive = Color(0xFFE4E4E7),
        labelColor = Color(0xFFFAFAFA),
        number = Color(0xFFF4F4F5),
        stringColor = Color(0xFFA1A1AA),
        comment = Color(0x999CA3AF),
        punctuation = Color(0xFF71717A),
        defaultText = Color(0xFFE4E4E7),
        editorBackground = Color(0xFF050608)
    ),
    MINIMAL_NEUTRAL(
        id = "minimal_neutral",
        label = "Neutro Básico",
        opcode = Color(0xFFF0F3F6),
        register = Color(0xFFB8C4D4),
        directive = Color(0xFFA0AAB8),
        labelColor = Color(0xFFD7DCE3),
        number = Color(0xFF9EB3C8),
        stringColor = Color(0xFFA8B8A8),
        comment = Color(0x996B7280),
        punctuation = Color(0xFF8B949E),
        defaultText = Color(0xFFD1D5DB)
    ),
    HERO_CYBER(
        id = "hero_cyber",
        label = "Suave Azul",
        opcode = Color(0xFF93C5FD),
        register = Color(0xFFA7F3D0),
        directive = Color(0xFFC4B5FD),
        labelColor = Color(0xFFFDE68A),
        number = Color(0xFFFCA5A5),
        stringColor = Color(0xFFBBF7D0),
        comment = Color(0x9964748B),
        punctuation = Color(0xFF94A3B8),
        defaultText = Color(0xFFE2E8F0)
    ),
    SOLARIZED_SLATE(
        id = "solarized_slate",
        label = "Slate",
        opcode = Color(0xFF7CA7C9),
        register = Color(0xFF8AB5B0),
        directive = Color(0xFF9A9EC4),
        labelColor = Color(0xFFC2AE7C),
        number = Color(0xFFB8889E),
        stringColor = Color(0xFF99AD7C),
        comment = Color(0x9966747D),
        punctuation = Color(0xFF8C979E),
        defaultText = Color(0xFFE0E2E6)
    );

    companion object {
        fun fromId(id: String): SyntaxTheme = entries.firstOrNull { it.id == id } ?: PREMIUM_CYBER
    }
}

object AsmSyntaxHighlighter {

    private val commonOpcodes = setOf(
        "MOV", "MOVZ", "MOVK", "MOVN", "MVN", "MOVZX", "MOVSX", "MOVSXD", "XCHG",
        "ADD", "ADDS", "ADDI", "SUB", "SUBS", "SUBI", "MUL", "IMUL", "DIV", "DIVU", "IDIV", "UDIV", "SDIV", "REM", "REMU",
        "INC", "DEC", "NEG", "NEGS", "AND", "ANDI", "OR", "ORI", "ORR", "XOR", "XORI", "EOR", "NOT",
        "SHL", "SAL", "SHR", "SAR", "LSL", "LSR", "ASR", "ROL", "ROR", "SLL", "SLLI", "SRL", "SRLI", "SRA", "SRAI",
        "SLT", "SLTI", "SLTU", "SLTIU", "SEQZ", "SNEZ", "CMP", "CMN", "TEST", "TST", "BIT",
        "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JNGE", "JG", "JNLE", "JLE", "JNG", "JGE", "JNL",
        "JA", "JNBE", "JAE", "JNB", "JNC", "JB", "JNAE", "JC", "JBE", "JNA", "JS", "JNS", "JO", "JNO",
        "LOOP", "LOOPE", "LOOPZ", "LOOPNE", "LOOPNZ",
        "PUSH", "POP", "CALL", "RET", "LEAVE", "ENTER", "CDQ", "CQO", "LEA", "NOP", "SYSCALL", "INT", "HLT", "CLD", "STD", "BSWAP",
        "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "B.HS", "B.CS", "B.LO", "B.CC", "B.HI", "B.LS",
        "CBZ", "CBNZ", "BL", "BLR", "BR", "LDR", "STR", "LDRB", "STRB", "LDRH", "STRH", "LDRSW", "LDUR", "STUR", "STP", "LDP",
        "ADR", "ADRP", "SVC", "SXTW", "UXTW",
        "LI", "LA", "MV", "LUI", "AUIPC", "J", "JR", "JAL", "JALR",
        "BEQ", "BNE", "BLT", "BGE", "BGT", "BLE", "BLTU", "BGEU", "BGTU", "BEQZ", "BNEZ", "BLEZ", "BGEZ", "BLTZ", "BGTZ",
        "LD", "SD", "LW", "LWU", "SW", "LH", "LHU", "SH", "LB", "LBU", "SB", "ECALL", "EBREAK",
        "LDA", "LDX", "LDY", "STA", "STX", "STY", "TAX", "TXA", "TAY", "TYA", "TXS", "TSX",
        "ADC", "SBC", "INX", "INY", "DEX", "DEY", "ORA", "ASL", "CPX", "CPY",
        "JSR", "RTS", "RTI", "BCC", "BCS", "BMI", "BPL", "BVC", "BVS", "PHA", "PLA", "CLC", "SEC", "SED", "CLI", "SEI", "BRK"
    )

    private val directives = setOf(
        "SECTION", ".SECTION", "SEGMENT", "GLOBAL", "GLOBL", "EXTERN", ".EXTERN",
        ".TEXT", ".DATA", ".RODATA", ".BSS", ".CODE", ".GLOBAL", ".GLOBL",
        ".ASCIZ", ".ASCII", ".STRING", ".WORD", ".HWORD", ".INT", ".LONG", ".DWORD", ".QUAD", ".BYTE", ".ORG", "ORG",
        ".EQU", ".SET", ".SPACE", ".ZERO", ".SKIP", ".ALIGN", ".BALIGN", ".P2ALIGN", "ALIGN",
        "DB", "DW", "DD", "DQ", "RESB", "RESW", "RESD", "RESQ", "EQU", "BITS", "DEFAULT", "REL",
        "BYTE", "WORD", "DWORD", "QWORD", "PTR"
    )

    private val allRegisters = setOf(
        "RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP",
        "R8", "R9", "R10", "R11", "R12", "R13", "R14", "R15", "RIP",
        "EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP",
        "R8D", "R9D", "R10D", "R11D", "R12D", "R13D", "R14D", "R15D",
        "AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP",
        "AL", "BL", "CL", "DL", "AH", "BH", "CH", "DH", "SIL", "DIL", "BPL", "SPL",
        "X0", "X1", "X2", "X3", "X4", "X5", "X6", "X7", "X8", "X9", "X10", "X11", "X12", "X13", "X14", "X15",
        "X16", "X17", "X18", "X19", "X20", "X21", "X22", "X23", "X24", "X25", "X26", "X27", "X28", "X29", "X30", "X31",
        "W0", "W1", "W2", "W3", "W4", "W5", "W6", "W7", "W8", "W9", "W10", "W11", "W12", "W13", "W14", "W15",
        "LR", "PC", "XZR", "WZR", "WSP", "FP",
        "ZERO", "RA", "GP", "TP", "T0", "T1", "T2", "T3", "T4", "T5", "T6",
        "S0", "S1", "S2", "S3", "S4", "S5", "S6", "S7", "S8", "S9", "S10", "S11",
        "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7",
        "A", "X", "Y"
    )

    fun highlight(
        text: String,
        architecture: CpuArchitecture,
        theme: SyntaxTheme,
        errorLines: Set<Int> = emptySet(),
        searchQuery: String = "",
        matchCase: Boolean = false,
        activeMatchRange: IntRange? = null
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(text)
        val lines = text.split("\n")
        var globalOffset = 0

        lines.forEachIndexed { index, line ->
            val lineNum = index + 1
            val lineEnd = globalOffset + line.length

            if (lineNum in errorLines) {
                builder.addStyle(
                    SpanStyle(
                        background = Color(0x22EF4444)
                    ),
                    globalOffset,
                    lineEnd
                )
            }

            highlightLine(builder, line, globalOffset, architecture, theme)
            globalOffset = lineEnd + 1
        }

        if (searchQuery.isNotEmpty()) {
            var idx = text.indexOf(searchQuery, startIndex = 0, ignoreCase = !matchCase)
            while (idx >= 0) {
                val end = (idx + searchQuery.length).coerceAtMost(text.length)
                val isActive = activeMatchRange != null && activeMatchRange.first == idx
                builder.addStyle(
                    SpanStyle(
                        background = if (isActive) Color(0x708FA8C8) else Color(0x358FA8C8)
                    ),
                    idx,
                    end
                )
                idx = text.indexOf(searchQuery, startIndex = (idx + searchQuery.length).coerceAtLeast(idx + 1), ignoreCase = !matchCase)
            }
        }
        return builder.toAnnotatedString()
    }

    private fun highlightLine(
        builder: AnnotatedString.Builder,
        line: String,
        baseOffset: Int,
        architecture: CpuArchitecture,
        theme: SyntaxTheme
    ) {
        val commentIdx = findCommentStart(line, architecture)
        val codePart = if (commentIdx >= 0) line.substring(0, commentIdx) else line

        if (commentIdx >= 0) {
            val commentBody = line.substring(commentIdx)
                .let { if (it.startsWith("//")) it.drop(2) else it.drop(1) }
                .trim()
            val isBreakpointComment = isCommentBreakpointText(commentBody)
            builder.addStyle(
                SpanStyle(
                    color = if (isBreakpointComment) theme.labelColor else theme.comment,
                    fontStyle = if (isBreakpointComment) FontStyle.Normal else FontStyle.Italic,
                    fontWeight = if (isBreakpointComment) FontWeight.SemiBold else FontWeight.Normal
                ),
                baseOffset + commentIdx,
                baseOffset + line.length
            )
        }

        var i = 0
        val n = codePart.length
        while (i < n) {
            val ch = codePart[i]
            when {
                ch.isWhitespace() -> i++
                ch == '"' || ch == '\'' -> {
                    val quote = ch
                    var j = i + 1
                    while (j < n && codePart[j] != quote) {
                        if (codePart[j] == '\\' && j + 1 < n) j++
                        j++
                    }
                    if (j < n) j++
                    builder.addStyle(
                        SpanStyle(color = theme.stringColor),
                        baseOffset + i,
                        baseOffset + j
                    )
                    i = j
                }
                ch in ",[]():+#$" && !(ch == '$' && i + 1 < n && isHexChar(codePart[i + 1])) && !(ch == '#' && i + 1 < n && (codePart[i + 1].isDigit() || codePart[i + 1] == '$' || codePart[i + 1] == '-')) -> {
                    builder.addStyle(
                        SpanStyle(color = theme.punctuation),
                        baseOffset + i,
                        baseOffset + i + 1
                    )
                    i++
                }
                else -> {
                    var j = i
                    while (j < n && !codePart[j].isWhitespace() && codePart[j] !in ",[]():+\"'") {
                        j++
                    }
                    if (j == i) {
                        i++
                        continue
                    }
                    val token = codePart.substring(i, j)
                    val upper = token.uppercase()
                    val isFollowedByColon = j < n && codePart[j] == ':'

                    val style = when {
                        isFollowedByColon -> SpanStyle(color = theme.labelColor, fontWeight = FontWeight.Bold)
                        upper in directives -> SpanStyle(color = theme.directive, fontWeight = FontWeight.SemiBold)
                        upper in commonOpcodes -> SpanStyle(color = theme.opcode, fontWeight = FontWeight.Bold)
                        upper in allRegisters -> SpanStyle(color = theme.register, fontWeight = FontWeight.Medium)
                        isNumericLiteral(token) -> SpanStyle(color = theme.number)
                        else -> SpanStyle(color = theme.defaultText)
                    }
                    builder.addStyle(style, baseOffset + i, baseOffset + j)
                    i = j
                }
            }
        }
    }

    private val commentBreakpointRegex = Regex(
        "^(?:@?bp|\\[bp\\]|#bp|breakpoint|break|@?mark)(?:\\s*[:\\-]?\\s*(.*))?$",
        RegexOption.IGNORE_CASE
    )

    fun isCommentBreakpointText(commentBody: String): Boolean =
        commentBreakpointRegex.matches(commentBody.trim())

    fun extractCommentBreakpointLabel(commentBody: String): String? {
        val match = commentBreakpointRegex.matchEntire(commentBody.trim()) ?: return null
        return match.groupValues[1].trim().ifEmpty { "BP" }
    }

    fun findCommentStart(line: String, architecture: CpuArchitecture): Int {
        var inString: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inString != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == inString) inString = null
                i++
                continue
            }
            if (c == '"' || c == '\'') {
                inString = c
                i++
                continue
            }
            if (c == ';') return i
            if (c == '/' && i + 1 < line.length && line[i + 1] == '/') return i
            if (c == '#' && architecture == CpuArchitecture.RISCV64) return i
            i++
        }
        return -1
    }

    private fun isNumericLiteral(token: String): Boolean {
        val t = token.removePrefix("#")
        if (t.isEmpty()) return false
        if (t.startsWith("0x", ignoreCase = true) || t.startsWith("$")) return true
        if (t.startsWith("0b", ignoreCase = true)) return true
        if (t.endsWith("h", ignoreCase = true) && t.first().isDigit()) return true
        return t.toLongOrNull() != null
    }

    private fun isHexChar(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
}

class AsmVisualTransformation(
    private val architecture: CpuArchitecture,
    private val theme: SyntaxTheme,
    private val errorLines: Set<Int>,
    private val searchQuery: String = "",
    private val matchCase: Boolean = false,
    private val activeMatchRange: IntRange? = null
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = AsmSyntaxHighlighter.highlight(
            text = text.text,
            architecture = architecture,
            theme = theme,
            errorLines = errorLines,
            searchQuery = searchQuery,
            matchCase = matchCase,
            activeMatchRange = activeMatchRange
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
