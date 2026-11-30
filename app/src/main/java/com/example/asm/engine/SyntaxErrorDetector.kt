package com.example.asm.engine

import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DiagnosticSeverity

data class SimpleSyntaxFix(
    val labelEs: String,
    val labelEn: String,
    val fixedLine: String
)

data class SyntaxIssue(
    val id: String,
    val lineNumber: Int,
    val originalLine: String,
    val messageEs: String,
    val messageEn: String,
    val severity: DiagnosticSeverity,
    val fix: SimpleSyntaxFix? = null
)

object SyntaxErrorDetector {

    private val x86Opcodes = listOf(
        "MOV", "MOVZX", "MOVSX", "MOVSXD", "XCHG", "ADD", "SUB", "MUL", "IMUL", "DIV", "IDIV",
        "INC", "DEC", "NEG", "AND", "OR", "XOR", "NOT", "SHL", "SHR", "SAL", "SAR", "ROL", "ROR",
        "CMP", "TEST", "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE",
        "JA", "JAE", "JB", "JBE", "JS", "JNS", "JO", "JNO", "LOOP", "CALL", "RET", "LEAVE",
        "PUSH", "POP", "LEA", "NOP", "SYSCALL", "INT", "HLT", "CLI", "STI", "LGDT", "LIDT"
    )

    private val armOpcodes = listOf(
        "MOV", "MOVZ", "MOVK", "MOVN", "MVN", "NEG", "NEGS",
        "ADD", "ADDS", "SUB", "SUBS", "MUL", "UDIV", "SDIV",
        "AND", "ORR", "EOR", "LSL", "LSR", "ASR", "CMP", "CMN", "TST",
        "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "B.HS", "B.LO",
        "BEQ", "BNE", "BLT", "BGT", "BLE", "BGE", "CBZ", "CBNZ", "BL", "BLR", "BR", "RET",
        "LDR", "STR", "LDRB", "STRB", "LDRH", "STRH", "LDRSW", "LDUR", "STUR", "STP", "LDP",
        "ADR", "ADRP", "SVC", "NOP", "HLT"
    )

    private val riscvOpcodes = listOf(
        "LI", "LA", "MV", "LUI", "AUIPC",
        "ADD", "ADDI", "SUB", "SUBI", "MUL", "DIV", "DIVU", "REM", "REMU",
        "AND", "ANDI", "OR", "ORI", "XOR", "XORI", "NEG", "NOT",
        "SLL", "SLLI", "SRL", "SRLI", "SRA", "SRAI", "SLT", "SLTI", "SLTU", "SLTIU", "SEQZ", "SNEZ",
        "J", "JR", "JAL", "JALR", "RET",
        "BEQ", "BNE", "BLT", "BGE", "BGT", "BLE", "BLTU", "BGEU", "BGTU",
        "BEQZ", "BNEZ", "BLEZ", "BGEZ", "BLTZ", "BGTZ",
        "LD", "SD", "LW", "LWU", "SW", "LH", "LHU", "SH", "LB", "LBU", "SB",
        "ECALL", "EBREAK", "NOP"
    )

    private val m6502Opcodes = listOf(
        "LDA", "LDX", "LDY", "STA", "STX", "STY", "TAX", "TXA", "TAY", "TYA", "TXS", "TSX",
        "ADC", "SBC", "INX", "INY", "DEX", "DEY", "INC", "DEC", "AND", "ORA", "EOR",
        "ASL", "LSR", "ROL", "ROR", "BIT", "CMP", "CPX", "CPY",
        "JMP", "JSR", "RTS", "RTI", "BEQ", "BNE", "BCC", "BCS", "BMI", "BPL", "BVC", "BVS",
        "PHA", "PLA", "CLC", "SEC", "CLD", "SED", "CLI", "SEI", "NOP", "BRK"
    )

    private val zeroOpOpcodes = setOf(
        "RET", "NOP", "SYSCALL", "HLT", "LEAVE", "CDQ", "CQO", "CLD", "STD",
        "ECALL", "EBREAK",
        "RTS", "RTI", "BRK", "INX", "INY", "DEX", "DEY",
        "TAX", "TXA", "TAY", "TYA", "TXS", "TSX", "PHA", "PLA",
        "CLC", "SEC", "SED", "CLI", "SEI", "STI", "ASL", "LSR", "ROL", "ROR"
    )

    private val jumpMnemonics = setOf(
        "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE",
        "JA", "JAE", "JB", "JBE", "JS", "JNS", "JO", "JNO", "LOOP", "CALL",
        "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "B.HS", "B.LO",
        "BEQ", "BNE", "BLT", "BGT", "BLE", "BGE", "CBZ", "CBNZ", "BL",
        "J", "JAL", "BLTU", "BGEU", "BGTU", "BEQZ", "BNEZ", "BLEZ", "BGEZ", "BLTZ", "BGTZ",
        "JSR", "BCC", "BCS", "BMI", "BPL", "BVC", "BVS"
    )

    private val dataDirectives = setOf(
        "DB", "DW", "DD", "DQ", "RESB", "RESW", "RESD", "RESQ",
        ".BYTE", ".HWORD", ".WORD", ".INT", ".LONG", ".DWORD", ".QUAD",
        ".ASCII", ".ASCIZ", ".STRING", ".SPACE", ".ZERO", ".SKIP"
    )

    private val sectionDirectives = setOf(
        "SECTION", ".SECTION", ".TEXT", ".DATA", ".RODATA", ".BSS",
        "SEGMENT", ".CODE", "GLOBAL", ".GLOBAL", ".GLOBL", "EXTERN", ".EXTERN", "EXTRN", "PUBLIC",
        "BITS", "USE16", "USE32", "USE64", "DEFAULT", "FORMAT", "ENTRY", "INCLUDE", "%INCLUDE",
        ".INTEL_SYNTAX", ".ATT_SYNTAX", ".ARCH", ".CPU", ".FPU", ".SYNTAX", ".THUMB", ".ARM",
        ".ORG", "ORG", ".ALIGN", ".BALIGN", ".P2ALIGN", "ALIGN", ".EABI_ATTRIBUTE",
        ".TYPE", ".SIZE", ".FILE", ".IDENT", ".OPTION", ".END", "END", "ENDP", "ENDS",
        ".MODEL", "MODEL", ".386", ".486", ".586", ".686", "ASSUME", "LOCAL", ".STACK", "STACK",
        ".EQU", ".SET", "EQU", "%DEFINE", "#DEFINE", "TIMES"
    )

    fun analyze(
        source: String,
        arch: CpuArchitecture,
        compiledProgram: CompiledProgram?
    ): List<SyntaxIssue> {
        val lines = source.lines()
        val issues = mutableListOf<SyntaxIssue>()
        val definedSymbols = (compiledProgram?.symbolTable?.keys.orEmpty() + extractSymbolsFallback(lines, arch))
            .distinct()
        val archOpcodes = opcodesFor(arch)
        val archRegs = arch.registers.map { it.uppercase() }

        lines.forEachIndexed { idx, rawLine ->
            val lineNum = idx + 1
            val commentIdx = AsmSyntaxHighlighter.findCommentStart(rawLine, arch)
            val codeRaw = if (commentIdx >= 0) rawLine.substring(0, commentIdx) else rawLine
            val commentSuffix = if (commentIdx >= 0) rawLine.substring(commentIdx) else ""
            val trimmedCode = codeRaw.trim()
            if (trimmedCode.isEmpty()) return@forEachIndexed

            val leadingWs = codeRaw.takeWhile { it.isWhitespace() }
            val trailingBeforeComment = if (commentIdx >= 0) {
                codeRaw.drop(leadingWs.length + trimmedCode.length)
            } else {
                ""
            }
            fun rebuildLine(newCode: String): String =
                "$leadingWs$newCode$trailingBeforeComment$commentSuffix"

            // 1. Unclosed quotes check
            val unclosedQuote = findUnclosedQuote(trimmedCode)
            if (unclosedQuote != null) {
                val fixed = rebuildLine("$trimmedCode$unclosedQuote")
                issues.add(
                    SyntaxIssue(
                        id = "quote_$lineNum",
                        lineNumber = lineNum,
                        originalLine = rawLine,
                        messageEs = "Comilla $unclosedQuote sin cerrar en la línea $lineNum.",
                        messageEn = "Unclosed $unclosedQuote quote on line $lineNum.",
                        severity = DiagnosticSeverity.ERROR,
                        fix = SimpleSyntaxFix(
                            labelEs = "Cerrar $unclosedQuote",
                            labelEn = "Close $unclosedQuote",
                            fixedLine = fixed
                        )
                    )
                )
                return@forEachIndexed
            }

            // 2. Bracket mismatch check (outside quotes)
            val bracketIssue = detectBracketIssue(trimmedCode)
            if (bracketIssue != null) {
                issues.add(
                    SyntaxIssue(
                        id = "bracket_$lineNum",
                        lineNumber = lineNum,
                        originalLine = rawLine,
                        messageEs = bracketIssue.first,
                        messageEn = bracketIssue.second,
                        severity = DiagnosticSeverity.ERROR,
                        fix = SimpleSyntaxFix(
                            labelEs = bracketIssue.third.first,
                            labelEn = bracketIssue.third.second,
                            fixedLine = rebuildLine(bracketIssue.third.third)
                        )
                    )
                )
                return@forEachIndexed
            }

            // 3. Section directive missing space: section.text / .section.data
            val secNoSpace = Regex("^(\\.?section)\\.([A-Za-z]+)$", RegexOption.IGNORE_CASE).matchEntire(trimmedCode)
            if (secNoSpace != null) {
                val fixedCode = "${secNoSpace.groupValues[1]} .${secNoSpace.groupValues[2]}"
                issues.add(
                    SyntaxIssue(
                        id = "sec_space_$lineNum",
                        lineNumber = lineNum,
                        originalLine = rawLine,
                        messageEs = "Falta un espacio entre '${secNoSpace.groupValues[1]}' y '.${secNoSpace.groupValues[2]}'.",
                        messageEn = "Missing space between '${secNoSpace.groupValues[1]}' and '.${secNoSpace.groupValues[2]}'.",
                        severity = DiagnosticSeverity.ERROR,
                        fix = SimpleSyntaxFix(
                            labelEs = "Separar '$fixedCode'",
                            labelEn = "Fix '$fixedCode'",
                            fixedLine = rebuildLine(fixedCode)
                        )
                    )
                )
                return@forEachIndexed
            }

            // 4. Double commas or trailing comma in code
            if (hasDoubleCommaOutsideQuotes(trimmedCode)) {
                val fixedCode = collapseDoubleCommas(trimmedCode)
                issues.add(
                    SyntaxIssue(
                        id = "dbl_comma_$lineNum",
                        lineNumber = lineNum,
                        originalLine = rawLine,
                        messageEs = "Coma duplicada ',,' en los operandos.",
                        messageEn = "Duplicate comma ',,' in operands.",
                        severity = DiagnosticSeverity.ERROR,
                        fix = SimpleSyntaxFix(
                            labelEs = "Quitar ',' extra",
                            labelEn = "Remove extra ','",
                            fixedLine = rebuildLine(fixedCode)
                        )
                    )
                )
                return@forEachIndexed
            }

            if (trimmedCode.endsWith(",") && !isInsideQuotesAtEnd(trimmedCode)) {
                val fixedCode = trimmedCode.dropLast(1).trimEnd()
                issues.add(
                    SyntaxIssue(
                        id = "trail_comma_$lineNum",
                        lineNumber = lineNum,
                        originalLine = rawLine,
                        messageEs = "Coma sobrante al final de la instrucción.",
                        messageEn = "Trailing comma at end of instruction.",
                        severity = DiagnosticSeverity.ERROR,
                        fix = SimpleSyntaxFix(
                            labelEs = "Quitar ',' final",
                            labelEn = "Remove trailing ','",
                            fixedLine = rebuildLine(fixedCode)
                        )
                    )
                )
                return@forEachIndexed
            }

            // Strip optional label prefix (e.g. `loop: mov rax, 1`)
            val colonIdx = findLabelColonOutsideQuotes(trimmedCode)
            val labelPrefix = if (colonIdx > 0) trimmedCode.substring(0, colonIdx + 1) + " " else ""
            val bodyAfterLabel = if (colonIdx > 0) trimmedCode.substring(colonIdx + 1).trim() else trimmedCode
            if (bodyAfterLabel.isEmpty()) return@forEachIndexed

            val firstSpaceSplit = bodyAfterLabel.split(Regex("\\s+"), limit = 2)
            val firstWord = firstSpaceSplit[0]
            val firstUpper = firstWord.uppercase()
            val restAfterMnemonic = firstSpaceSplit.getOrNull(1)?.trim().orEmpty()

            // Common BIOS/DOS typo: `init 10` or `init 10h` -> `int 10h`
            if (arch == CpuArchitecture.X86_64 && firstUpper == "INIT" && restAfterMnemonic.isNotEmpty()) {
                val vecToken = restAfterMnemonic.split(Regex("\\s+"), limit = 2).first().trim()
                val normalizedVec = when {
                    vecToken.equals("10", ignoreCase = true) -> "10h"
                    vecToken.equals("21", ignoreCase = true) -> "21h"
                    else -> vecToken
                }
                val fixedInt = if (firstWord.all { it.isUpperCase() }) "INT" else "int"
                val fixedCode = "$labelPrefix$fixedInt $normalizedVec"
                issues.add(
                    SyntaxIssue(
                        id = "init_int_typo_$lineNum",
                        lineNumber = lineNum,
                        originalLine = rawLine,
                        messageEs = "No se escribe 'init $vecToken'. La interrupción de BIOS correcta es 'int $normalizedVec'.",
                        messageEn = "Do not write 'init $vecToken'. The correct BIOS interrupt is 'int $normalizedVec'.",
                        severity = DiagnosticSeverity.ERROR,
                        fix = SimpleSyntaxFix(
                            labelEs = "Cambiar a '$fixedInt $normalizedVec'",
                            labelEn = "Change to '$fixedInt $normalizedVec'",
                            fixedLine = rebuildLine(fixedCode)
                        )
                    )
                )
                return@forEachIndexed
            }

            // Skip known section / data / equ / preprocessor / MASM / CFI / dialect lines
            if (firstUpper in sectionDirectives || firstUpper in dataDirectives || firstUpper.startsWith(".CFI_")) return@forEachIndexed
            val secondWordUpper = restAfterMnemonic.split(Regex("\\s+"), limit = 2).firstOrNull()?.uppercase().orEmpty()
            if (secondWordUpper in dataDirectives || secondWordUpper in setOf("EQU", "=", "PROC", "ENDP", "ENDS", "SEGMENT", "TIMES")) return@forEachIndexed
            if (trimmedCode.startsWith("*")) return@forEachIndexed
            // Skip AT&T (%reg / $imm), MIPS ($reg), or ARM32 (BX LR / SWI / R0..) dialect lines from false-positive typos
            if (restAfterMnemonic.contains("%") || restAfterMnemonic.contains("$") || firstUpper in setOf("ADDIU", "ADDU", "SUBU", "MULT", "MOVE", "BX", "SWI")) {
                return@forEachIndexed
            }

            // 5. Standalone word that isn't a valid opcode -> either missing ':' on label OR mnemonic typo
            if (firstUpper !in archOpcodes) {
                val bestOpcode = findClosestWord(firstUpper, archOpcodes, maxDist = 2)
                if (bestOpcode != null) {
                    val matchedCase = preserveCase(firstWord, bestOpcode)
                    val fixedCode = if (restAfterMnemonic.isEmpty()) {
                        "$labelPrefix$matchedCase"
                    } else {
                        "$labelPrefix$matchedCase $restAfterMnemonic"
                    }
                    issues.add(
                        SyntaxIssue(
                            id = "opcode_typo_$lineNum",
                            lineNumber = lineNum,
                            originalLine = rawLine,
                            messageEs = "Instrucción desconocida '$firstWord' — ¿quisiste decir '$matchedCase'?",
                            messageEn = "Unknown instruction '$firstWord' — did you mean '$matchedCase'?",
                            severity = DiagnosticSeverity.ERROR,
                            fix = SimpleSyntaxFix(
                                labelEs = "Cambiar a '$matchedCase'",
                                labelEn = "Change to '$matchedCase'",
                                fixedLine = rebuildLine(fixedCode)
                            )
                        )
                    )
                    return@forEachIndexed
                } else if (restAfterMnemonic.isEmpty() && colonIdx < 0 && Regex("^[A-Za-z_.][A-Za-z0-9_.]*$").matches(firstWord)) {
                    // Looks like a label missing its colon (e.g. `_start` or `loop_arm`)
                    val fixedCode = "$firstWord:"
                    issues.add(
                        SyntaxIssue(
                            id = "label_colon_$lineNum",
                            lineNumber = lineNum,
                            originalLine = rawLine,
                            messageEs = "La etiqueta '$firstWord' requiere ':' al final.",
                            messageEn = "Label '$firstWord' is missing trailing ':'.",
                            severity = DiagnosticSeverity.ERROR,
                            fix = SimpleSyntaxFix(
                                labelEs = "Agregar ':' ($fixedCode)",
                                labelEn = "Add ':' ($fixedCode)",
                                fixedLine = rebuildLine(fixedCode)
                            )
                        )
                    )
                    return@forEachIndexed
                }
            }

            // 6. Missing comma between space-separated operands (e.g. `mov rax rbx` or `add x0 x1 #2`)
            if (firstUpper in archOpcodes && firstUpper !in zeroOpOpcodes && restAfterMnemonic.isNotEmpty()) {
                val missingCommaFix = detectMissingCommaInOperands(firstUpper, restAfterMnemonic, arch)
                if (missingCommaFix != null) {
                    val fixedCode = "$labelPrefix$firstWord $missingCommaFix"
                    issues.add(
                        SyntaxIssue(
                            id = "missing_comma_$lineNum",
                            lineNumber = lineNum,
                            originalLine = rawLine,
                            messageEs = "Falta coma ',' entre los operandos de $firstUpper.",
                            messageEn = "Missing comma ',' between operands of $firstUpper.",
                            severity = DiagnosticSeverity.ERROR,
                            fix = SimpleSyntaxFix(
                                labelEs = "Insertar ',' ($firstWord $missingCommaFix)",
                                labelEn = "Insert ',' ($firstWord $missingCommaFix)",
                                fixedLine = rebuildLine(fixedCode)
                            )
                        )
                    )
                    return@forEachIndexed
                }
            }

            // 7. Undefined jump target label typo (e.g. `jmp looop` -> `jmp loop`)
            if (firstUpper in jumpMnemonics && restAfterMnemonic.isNotEmpty()) {
                val ops = splitTopLevelCommas(restAfterMnemonic)
                val targetOp = ops.lastOrNull()?.trim().orEmpty()
                if (targetOp.isNotEmpty() &&
                    !targetOp.startsWith("$") &&
                    MultiArchAssembler.parseNumber(targetOp) == null &&
                    MultiArchAssembler.lookupSymbol(definedSymbols.associateWith { 0L }, targetOp) == null &&
                    targetOp.uppercase() !in archRegs
                ) {
                    val bestLabel = findClosestWord(targetOp.uppercase(), definedSymbols.map { it.uppercase() }, maxDist = 2)
                        ?.let { matchUpper -> definedSymbols.firstOrNull { it.equals(matchUpper, ignoreCase = true) } }
                    if (bestLabel != null) {
                        val updatedOps = ops.dropLast(1) + bestLabel
                        val fixedCode = "$labelPrefix$firstWord ${updatedOps.joinToString(", ")}"
                        issues.add(
                            SyntaxIssue(
                                id = "label_typo_$lineNum",
                                lineNumber = lineNum,
                                originalLine = rawLine,
                                messageEs = "Etiqueta '$targetOp' no definida — ¿quisiste decir '$bestLabel'?",
                                messageEn = "Undefined label '$targetOp' — did you mean '$bestLabel'?",
                                severity = DiagnosticSeverity.ERROR,
                                fix = SimpleSyntaxFix(
                                    labelEs = "Usar '$bestLabel'",
                                    labelEn = "Use '$bestLabel'",
                                    fixedLine = rebuildLine(fixedCode)
                                )
                            )
                        )
                        return@forEachIndexed
                    }
                }
            }

            // 8. Register typo or wrong-architecture register hint on operand tokens
            if (firstUpper in archOpcodes && restAfterMnemonic.isNotEmpty()) {
                val ops = splitTopLevelCommas(restAfterMnemonic)
                val regFix = detectRegisterOrImmediateFix(firstUpper, ops, arch, archRegs, definedSymbols)
                if (regFix != null) {
                    val fixedCode = "$labelPrefix$firstWord ${regFix.updatedOperands.joinToString(", ")}"
                    issues.add(
                        SyntaxIssue(
                            id = "operand_fix_$lineNum",
                            lineNumber = lineNum,
                            originalLine = rawLine,
                            messageEs = regFix.messageEs,
                            messageEn = regFix.messageEn,
                            severity = regFix.severity,
                            fix = SimpleSyntaxFix(
                                labelEs = regFix.fixLabelEs,
                                labelEn = regFix.fixLabelEn,
                                fixedLine = rebuildLine(fixedCode)
                            )
                        )
                    )
                    return@forEachIndexed
                }
            }
        }

        // Include any compiler diagnostics on lines not already covered by syntax detector
        val coveredLines = issues.map { it.lineNumber }.toSet()
        compiledProgram?.diagnostics?.forEach { diag ->
            if (diag.line !in coveredLines && diag.severity == DiagnosticSeverity.ERROR) {
                val raw = lines.getOrNull(diag.line - 1).orEmpty()
                issues.add(
                    SyntaxIssue(
                        id = "compile_err_${diag.line}_${diag.message.hashCode()}",
                        lineNumber = diag.line,
                        originalLine = raw,
                        messageEs = diag.message,
                        messageEn = diag.message,
                        severity = diag.severity,
                        fix = null
                    )
                )
            }
        }

        return issues.sortedBy { it.lineNumber }
    }

    private data class OperandFixResult(
        val updatedOperands: List<String>,
        val messageEs: String,
        val messageEn: String,
        val fixLabelEs: String,
        val fixLabelEn: String,
        val severity: DiagnosticSeverity
    )

    private fun detectRegisterOrImmediateFix(
        mnemonic: String,
        ops: List<String>,
        arch: CpuArchitecture,
        archRegs: List<String>,
        definedSymbols: List<String>
    ): OperandFixResult? {
        val symSet = definedSymbols.map { it.uppercase() }.toSet()

        // Check ARM64 missing '#' on bare immediate in final operand (e.g. `mov x0, 5` -> `mov x0, #5`)
        if (arch == CpuArchitecture.ARM64 && mnemonic in setOf("MOV", "MOVZ", "ADD", "ADDS", "SUB", "SUBS", "CMP", "CMN") && ops.size >= 2) {
            val lastOp = ops.last().trim()
            if (!lastOp.startsWith("#") &&
                !lastOp.startsWith("[") &&
                lastOp.uppercase() !in archRegs &&
                MultiArchAssembler.parseNumber(lastOp) != null
            ) {
                val updated = ops.dropLast(1) + "#$lastOp"
                return OperandFixResult(
                    updatedOperands = updated,
                    messageEs = "En ARM64 los inmediatos llevan '#' delante ('#$lastOp').",
                    messageEn = "ARM64 immediates normally use '#' prefix ('#$lastOp').",
                    fixLabelEs = "Agregar '#' (#$lastOp)",
                    fixLabelEn = "Add '#' (#$lastOp)",
                    severity = DiagnosticSeverity.WARNING
                )
            }
        }

        // Check register typo in operand 0 or 1 (e.g., `mov rxa, 1`, `add x0, x1, rbx`)
        for (i in ops.indices) {
            val op = ops[i].trim()
            if (op.startsWith("[") || op.startsWith("#") || op.startsWith("\"") || op.startsWith("'")) continue
            val clean = MultiArchAssembler.stripSizePrefix(op)
            val up = clean.uppercase()
            if (up in archRegs || up in symSet || MultiArchAssembler.parseNumber(clean) != null) continue
            if (mnemonic in jumpMnemonics && i == ops.lastIndex) continue
            if (!Regex("^[A-Za-z][A-Za-z0-9]{0,5}$").matches(clean)) continue

            val closestReg = findClosestWord(up, archRegs, maxDist = 1)
            if (closestReg != null) {
                val replaced = preserveCase(clean, closestReg)
                val updated = ops.toMutableList().also { it[i] = op.replace(clean, replaced) }
                return OperandFixResult(
                    updatedOperands = updated,
                    messageEs = "Registro desconocido '$clean' — ¿quisiste decir '$replaced'?",
                    messageEn = "Unknown register '$clean' — did you mean '$replaced'?",
                    fixLabelEs = "Cambiar '$clean' → '$replaced'",
                    fixLabelEn = "Fix '$clean' → '$replaced'",
                    severity = DiagnosticSeverity.ERROR
                )
            }
        }
        return null
    }

    private fun detectMissingCommaInOperands(
        mnemonic: String,
        rest: String,
        arch: CpuArchitecture
    ): String? {
        // Only check if there are NO commas outside brackets/quotes
        if (splitTopLevelCommas(rest).size > 1) return null
        if (rest.contains(",")) return null

        val parts = splitTopLevelSpaces(rest)
        if (parts.size < 2) return null

        // Ignore valid size prefixes like `dword ptr [rbp-4]` or single bracket expression
        if (parts.size == 2 && parts[0].uppercase() in setOf("BYTE", "WORD", "DWORD", "QWORD", "PTR")) return null
        if (parts.size == 3 && parts[1].equals("PTR", ignoreCase = true)) return null

        val expectedMinOps = when {
            arch == CpuArchitecture.RISCV64 && mnemonic in setOf("ADD", "ADDI", "SUB", "SUBI", "MUL", "DIV", "BEQ", "BNE", "BLT", "BGE") -> 3
            arch == CpuArchitecture.ARM64 && mnemonic in setOf("ADD", "ADDS", "SUB", "SUBS", "STP", "LDP") -> 2
            mnemonic in setOf("MOV", "MOVZ", "ADD", "SUB", "CMP", "LEA", "AND", "OR", "XOR", "SHL", "SHR", "LI", "LA", "MV", "LDR", "STR", "CBZ", "CBNZ") -> 2
            else -> 1
        }
        if (expectedMinOps < 2) return null

        // Collapse `byte ptr [x]` if present before joining with commas
        val merged = mutableListOf<String>()
        var idx = 0
        while (idx < parts.size) {
            val tok = parts[idx]
            if (tok.uppercase() in setOf("BYTE", "WORD", "DWORD", "QWORD") && idx + 1 < parts.size) {
                if (parts[idx + 1].equals("PTR", ignoreCase = true) && idx + 2 < parts.size) {
                    merged.add("$tok ${parts[idx + 1]} ${parts[idx + 2]}")
                    idx += 3
                    continue
                }
                merged.add("$tok ${parts[idx + 1]}")
                idx += 2
                continue
            }
            merged.add(tok)
            idx++
        }
        if (merged.size < 2) return null
        return merged.joinToString(", ")
    }

    private fun detectBracketIssue(code: String): Triple<String, String, Triple<String, String, String>>? {
        var inQuote: Char? = null
        var sqDepth = 0
        var parenDepth = 0
        var extraCloseSq = false
        var extraCloseParen = false
        var i = 0
        while (i < code.length) {
            val c = code[i]
            if (inQuote != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == inQuote) inQuote = null
                i++
                continue
            }
            when (c) {
                '"', '\'' -> inQuote = c
                '[' -> sqDepth++
                ']' -> if (sqDepth > 0) sqDepth-- else extraCloseSq = true
                '(' -> parenDepth++
                ')' -> if (parenDepth > 0) parenDepth-- else extraCloseParen = true
            }
            i++
        }
        if (sqDepth > 0) {
            val closeStr = "]".repeat(sqDepth)
            return Triple(
                "Corchete '[' sin cerrar.",
                "Unclosed '[' bracket.",
                Triple("Cerrar '$closeStr'", "Close '$closeStr'", "$code$closeStr")
            )
        }
        if (parenDepth > 0) {
            val closeStr = ")".repeat(parenDepth)
            return Triple(
                "Paréntesis '(' sin cerrar.",
                "Unclosed '(' parenthesis.",
                Triple("Cerrar '$closeStr'", "Close '$closeStr'", "$code$closeStr")
            )
        }
        if (extraCloseSq) {
            val fixed = code.replaceFirst("]", "")
            return Triple(
                "Corchete ']' sobrante sin apertura.",
                "Stray closing ']' bracket.",
                Triple("Quitar ']'", "Remove ']'", fixed)
            )
        }
        if (extraCloseParen) {
            val fixed = code.replaceFirst(")", "")
            return Triple(
                "Paréntesis ')' sobrante sin apertura.",
                "Stray closing ')' parenthesis.",
                Triple("Quitar ')'", "Remove ')'", fixed)
            )
        }
        return null
    }

    private fun findUnclosedQuote(code: String): Char? {
        var inQuote: Char? = null
        var i = 0
        while (i < code.length) {
            val c = code[i]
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
        return inQuote
    }

    private fun hasDoubleCommaOutsideQuotes(code: String): Boolean {
        var inQuote: Char? = null
        var prevComma = false
        for (c in code) {
            if (inQuote != null) {
                if (c == inQuote) inQuote = null
                continue
            }
            if (c == '"' || c == '\'') {
                inQuote = c
                prevComma = false
                continue
            }
            if (c == ',') {
                if (prevComma) return true
                prevComma = true
            } else if (!c.isWhitespace()) {
                prevComma = false
            }
        }
        return false
    }

    private fun collapseDoubleCommas(code: String): String {
        val sb = StringBuilder()
        var inQuote: Char? = null
        var lastWasComma = false
        for (c in code) {
            if (inQuote != null) {
                sb.append(c)
                if (c == inQuote) inQuote = null
                continue
            }
            if (c == '"' || c == '\'') {
                inQuote = c
                lastWasComma = false
                sb.append(c)
                continue
            }
            if (c == ',') {
                if (!lastWasComma) {
                    sb.append(c)
                    lastWasComma = true
                }
            } else {
                if (!c.isWhitespace()) lastWasComma = false
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun isInsideQuotesAtEnd(code: String): Boolean = findUnclosedQuote(code) != null

    private fun findLabelColonOutsideQuotes(line: String): Int {
        var inQuote = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '"' || c == '\'') inQuote = !inQuote
            if (!inQuote && c == ':') return i
            if (!inQuote && c.isWhitespace()) return -1
        }
        return -1
    }

    private fun splitTopLevelCommas(raw: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuote: Char? = null
        var depth = 0
        for (c in raw) {
            when {
                inQuote != null -> {
                    sb.append(c)
                    if (c == inQuote) inQuote = null
                }
                c == '"' || c == '\'' -> {
                    inQuote = c
                    sb.append(c)
                }
                c == '[' || c == '(' -> {
                    depth++
                    sb.append(c)
                }
                c == ']' || c == ')' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    sb.append(c)
                }
                c == ',' && depth == 0 -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
        }
        val last = sb.toString().trim()
        if (last.isNotEmpty()) result.add(last)
        return result
    }

    private fun splitTopLevelSpaces(raw: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuote: Char? = null
        var depth = 0
        for (c in raw) {
            when {
                inQuote != null -> {
                    sb.append(c)
                    if (c == inQuote) inQuote = null
                }
                c == '"' || c == '\'' -> {
                    inQuote = c
                    sb.append(c)
                }
                c == '[' || c == '(' -> {
                    depth++
                    sb.append(c)
                }
                c == ']' || c == ')' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    sb.append(c)
                }
                c.isWhitespace() && depth == 0 -> {
                    if (sb.isNotEmpty()) {
                        result.add(sb.toString())
                        sb.clear()
                    }
                }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun extractSymbolsFallback(lines: List<String>, arch: CpuArchitecture): List<String> {
        val syms = mutableListOf<String>()
        for (raw in lines) {
            val idx = AsmSyntaxHighlighter.findCommentStart(raw, arch)
            val code = (if (idx >= 0) raw.substring(0, idx) else raw).trim()
            val cIdx = findLabelColonOutsideQuotes(code)
            if (cIdx > 0) syms.add(code.substring(0, cIdx).trim())
        }
        return syms
    }

    private fun opcodesFor(arch: CpuArchitecture): List<String> = when (arch) {
        CpuArchitecture.X86_64 -> x86Opcodes
        CpuArchitecture.ARM64 -> armOpcodes
        CpuArchitecture.RISCV64 -> riscvOpcodes
        CpuArchitecture.MOS6502 -> m6502Opcodes
    }

    private fun preserveCase(sample: String, replacementUpper: String): String {
        val allUpper = sample.any { it.isLetter() } && sample.filter { it.isLetter() }.all { it.isUpperCase() }
        return if (allUpper) replacementUpper else replacementUpper.lowercase()
    }

    private fun findClosestWord(targetUpper: String, candidates: List<String>, maxDist: Int): String? {
        if (targetUpper.length < 2) return null
        var best: String? = null
        var bestDist = maxDist + 1
        for (cand in candidates) {
            if (kotlin.math.abs(cand.length - targetUpper.length) > maxDist) continue
            val d = levenshtein(targetUpper, cand)
            if (d in 1 until bestDist) {
                bestDist = d
                best = cand
            }
        }
        return best
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[a.length][b.length]
    }
}
