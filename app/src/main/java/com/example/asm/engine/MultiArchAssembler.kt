package com.example.asm.engine

import com.example.asm.model.AssembledLine
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DecodedInstruction
import com.example.asm.model.DiagnosticMessage
import com.example.asm.model.DiagnosticSeverity
import com.example.asm.model.SimpleInstruction

data class UniversalAssemblyResult(
    val program: CompiledProgram,
    val detectedArchitecture: CpuArchitecture,
    val dialectLabel: String,
    val autoSwitchedArchitecture: Boolean
)

class MultiArchAssembler {

    private val x86Opcodes = setOf(
        "MOV", "MOVZX", "MOVSX", "MOVSXD", "XCHG", "ADD", "SUB", "MUL", "IMUL", "DIV", "IDIV",
        "INC", "DEC", "NEG", "AND", "OR", "XOR", "NOT", "SHL", "SHR", "SAL", "SAR", "ROL", "ROR",
        "CMP", "TEST", "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JNGE", "JG", "JNLE", "JLE", "JNG",
        "JGE", "JNL", "JA", "JNBE", "JAE", "JNB", "JNC", "JB", "JNAE", "JC", "JBE", "JNA",
        "JS", "JNS", "JO", "JNO", "LOOP", "LOOPE", "LOOPZ", "LOOPNE", "LOOPNZ",
        "PUSH", "POP", "CALL", "RET", "LEAVE", "ENTER", "CDQ", "CQO", "LEA", "NOP",
        "SYSCALL", "INT", "HLT", "CLD", "STD", "CLI", "STI", "LGDT", "LIDT", "BSWAP",
        "LODSB", "LODSW", "STOSB", "STOSW", "MOVSB", "MOVSW", "SCASB", "CMPSB",
        "REP", "REPE", "REPZ", "REPNE", "REPNZ"
    )

    private val armOpcodes = setOf(
        "MOV", "MOVZ", "MOVK", "MOVN", "MVN", "NEG", "NEGS",
        "ADD", "ADDS", "SUB", "SUBS", "MUL", "UDIV", "SDIV",
        "AND", "ORR", "EOR", "LSL", "LSR", "ASR", "CMP", "CMN", "TST",
        "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "B.HS", "B.CS", "B.LO", "B.CC", "B.HI", "B.LS",
        "BEQ", "BNE", "BLT", "BGT", "BLE", "BGE",
        "CBZ", "CBNZ", "BL", "BLR", "BR", "RET",
        "LDR", "STR", "LDRB", "STRB", "LDRH", "STRH", "LDRSW", "LDUR", "STUR", "STP", "LDP",
        "ADR", "ADRP", "SVC", "NOP", "HLT", "SXTW", "UXTW"
    )

    private val riscvOpcodes = setOf(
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

    private val m6502Opcodes = setOf(
        "LDA", "LDX", "LDY", "STA", "STX", "STY", "TAX", "TXA", "TAY", "TYA", "TXS", "TSX",
        "ADC", "SBC", "INX", "INY", "DEX", "DEY", "INC", "DEC", "AND", "ORA", "EOR",
        "ASL", "LSR", "ROL", "ROR", "BIT", "CMP", "CPX", "CPY",
        "JMP", "JSR", "RTS", "RTI", "BEQ", "BNE", "BCC", "BCS", "BMI", "BPL", "BVC", "BVS",
        "PHA", "PLA", "CLC", "SEC", "CLD", "SED", "CLI", "SEI", "NOP", "BRK"
    )

    private val dataDirectives = setOf(
        "DB", "DW", "DD", "DQ",
        "RESB", "RESW", "RESD", "RESQ",
        ".BYTE", ".HWORD", ".WORD", ".INT", ".LONG", ".DWORD", ".QUAD",
        ".ASCII", ".ASCIZ", ".STRING", ".SPACE", ".ZERO", ".SKIP"
    )

    private enum class Section { TEXT, DATA }

    private data class ParsedItem(
        val lineNumber: Int,
        val rawLine: String,
        val section: Section,
        val label: String?,
        val mnemonic: String?,
        val operands: List<String>,
        val isDataDirective: Boolean = false
    )

    fun detectArchitectureAndDialect(
        source: String,
        fallbackArch: CpuArchitecture
    ): Pair<CpuArchitecture, String> {
        val cleanedLines = source.lines().map { stripComment(it, CpuArchitecture.RISCV64).trim() }.filter { it.isNotEmpty() }
        val joined = cleanedLines.joinToString("\n")
        val upper = joined.uppercase()

        val hasAttReg = Regex("%(?:r|e)?(?:ax|bx|cx|dx|si|di|bp|sp|ip|8|9|1[0-5])\\b", RegexOption.IGNORE_CASE).containsMatchIn(joined)
        val hasBiosRealMode = Regex("\\b(?:INT\\s+(?:10H|0X10|21H|0X21)|BITS\\s+16|ORG\\s+0X7C00)\\b", RegexOption.IGNORE_CASE).containsMatchIn(joined)
        val hasMasm = Regex("\\b(?:PROC|ENDP|OFFSET|PTR|MODEL|ASSUME|INT\\s+21H|INT\\s+10H)\\b", RegexOption.IGNORE_CASE).containsMatchIn(joined)
        val hasX86Regs = Regex("\\b(?:RAX|RBX|RCX|RDX|RSI|RDI|RBP|RSP|EAX|EBX|ECX|EDX|AX|BX(?!\\s+LR)|CX|DX|AH|AL|SYSCALL|INT\\s+(?:0?X?80|10H|21H))\\b").containsMatchIn(upper)

        val hasArmRegs = Regex("\\b(?:X[0-9]|X[12][0-9]|X30|W[0-9]|LR|XZR)\\b").containsMatchIn(upper)
        val hasArm32 = Regex("\\b(?:BX\\s+LR|SWI\\s+#?0|R[0-9]\\b)").containsMatchIn(upper) && !hasX86Regs
        val hasArmOps = Regex("\\b(?:STP|LDP|ADRP|CBZ|CBNZ|SVC\\s+#?0|B\\.(?:EQ|NE|LT|GT|LE|GE))\\b").containsMatchIn(upper)

        val hasMipsRegs = Regex("\\$(?:zero|v[01]|a[0-3]|t[0-9]|s[0-7]|sp|ra|fp)\\b", RegexOption.IGNORE_CASE).containsMatchIn(joined)
        val hasRiscv = Regex("\\b(?:ADDI|ECALL|EBREAK|BEQZ|BNEZ|BGTZ|BLTZ|JALR|AUIPC|LI\\s+[AT][0-7]|MV\\s+[AT][0-7])\\b").containsMatchIn(upper)

        val has6502 = Regex("\\b(?:LDA|LDX|LDY|STA|STX|STY|INX|INY|DEX|DEY|JSR|RTS|BRK|TAX|TXA|TAY|TYA)\\b").containsMatchIn(upper) ||
            Regex("#\\$[0-9A-F]{2}\\b", RegexOption.IGNORE_CASE).containsMatchIn(joined)

        val scores = linkedMapOf(
            CpuArchitecture.X86_64 to ((if (hasAttReg) 5 else 0) + (if (hasMasm) 4 else 0) + (if (hasBiosRealMode) 4 else 0) + (if (hasX86Regs) 4 else 0)),
            CpuArchitecture.ARM64 to ((if (hasArmRegs) 4 else 0) + (if (hasArmOps) 5 else 0) + (if (hasArm32) 3 else 0)),
            CpuArchitecture.RISCV64 to ((if (hasMipsRegs) 5 else 0) + (if (hasRiscv) 5 else 0)),
            CpuArchitecture.MOS6502 to (if (has6502) 5 else 0)
        )

        val best = scores.maxByOrNull { it.value }
        val detectedArch = if (best != null && best.value > 0) {
            if ((scores[fallbackArch] ?: 0) >= best.value) fallbackArch else best.key
        } else {
            fallbackArch
        }

        val dialect = when (detectedArch) {
            CpuArchitecture.X86_64 -> when {
                hasAttReg -> "AT&T / GAS x86"
                hasBiosRealMode -> "Modo Real BIOS / DOS x86"
                hasMasm -> "MASM / TASM / Intel"
                else -> "NASM / Intel x86-64"
            }
            CpuArchitecture.ARM64 -> if (hasArm32 && !hasArmRegs) "ARM32 / Thumb → ARM64" else "ARM64 (AArch64)"
            CpuArchitecture.RISCV64 -> if (hasMipsRegs) "MIPS → RISC-V RV64" else "RISC-V (RV64I)"
            CpuArchitecture.MOS6502 -> "MOS 6502 (8-bit)"
        }
        return detectedArch to dialect
    }

    fun assembleUniversal(source: String, preferredArch: CpuArchitecture): UniversalAssemblyResult {
        val (detectedArch, dialect) = detectArchitectureAndDialect(source, preferredArch)
        val compiled = assemble(source, detectedArch)
        return UniversalAssemblyResult(
            program = compiled,
            detectedArchitecture = detectedArch,
            dialectLabel = dialect,
            autoSwitchedArchitecture = detectedArch != preferredArch
        )
    }

    fun assemble(source: String, arch: CpuArchitecture): CompiledProgram {
        val startTime = System.currentTimeMillis()
        val diagnostics = mutableListOf<DiagnosticMessage>()
        val symbolTable = mutableMapOf<String, Long>()
        val constants = mutableMapOf<String, Long>()
        val macros = mutableMapOf<String, String>()

        val codeBase = if (arch == CpuArchitecture.MOS6502) 0x0600L else 0x00400000L
        val dataBase = if (arch == CpuArchitecture.MOS6502) 0x0400L else 0x00402000L

        var currentSection = Section.TEXT
        var lastCursorSection = Section.TEXT
        var codeCursor = codeBase
        var dataCursor = dataBase

        val parsedItems = mutableListOf<ParsedItem>()
        val expandedLines = preprocessMultilineMacros(source.lines(), arch)

        // Pass 1: Parse lines, build symbol table & constants, compute addresses
        expandedLines.forEach { (lineNum, raw) ->
            try {
            val commentStripped = stripComment(raw, arch).trim()
            if (commentStripped.isEmpty()) return@forEach
            val stripped = expandMacros(commentStripped, macros).trim()
            if (stripped.isEmpty()) return@forEach

            val upper = stripped.uppercase()

            // Preprocessor %define / %idefine / %assign / #define NAME VALUE
            val defineMatch = Regex("^(?:[%#]define|%idefine|%assign)\\s+([A-Za-z_][A-Za-z0-9_]*)\\s+(.+)$", RegexOption.IGNORE_CASE)
                .matchEntire(stripped)
            if (defineMatch != null) {
                val mName = defineMatch.groupValues[1]
                val mVal = defineMatch.groupValues[2].trim()
                macros[mName] = mVal
                evaluateEquExpression(mVal, codeCursor, symbolTable, constants)?.let {
                    constants[mName.uppercase()] = it
                    symbolTable[mName] = it
                }
                return@forEach
            }

            // Section / Segment directives
            if (upper in setOf("SECTION .TEXT", ".SECTION .TEXT", ".TEXT", "SEGMENT .TEXT", ".CODE", "CODE SEGMENT")) {
                currentSection = Section.TEXT
                lastCursorSection = Section.TEXT
                return@forEach
            }
            if (upper in setOf(
                    "SECTION .DATA", ".SECTION .DATA", ".DATA",
                    "SECTION .RODATA", ".SECTION .RODATA", ".RODATA",
                    "SECTION .BSS", ".SECTION .BSS", ".BSS",
                    "SEGMENT .DATA", "SEGMENT .BSS", "DATA SEGMENT"
                ) || upper.startsWith("SECTION .") || upper.startsWith(".SECTION .")
            ) {
                currentSection = if (upper.contains("TEXT") || upper.contains("CODE")) Section.TEXT else Section.DATA
                lastCursorSection = currentSection
                return@forEach
            }

            // Assembler meta-directives (ignored safely across NASM, MASM, FASM, GAS, ARMASM, CA65)
            val firstWordUpper = upper.split(Regex("\\s+"), limit = 2).firstOrNull().orEmpty()
            if (firstWordUpper in setOf(
                    "GLOBAL", ".GLOBAL", ".GLOBL", "EXTERN", ".EXTERN", "EXTRN", "PUBLIC",
                    "BITS", "USE16", "USE32", "USE64", "DEFAULT", "FORMAT", "ENTRY", "INCLUDE", "%INCLUDE",
                    ".INTEL_SYNTAX", ".ATT_SYNTAX", ".ARCH", ".CPU", ".FPU", ".SYNTAX", ".THUMB", ".ARM",
                    ".ALIGN", ".BALIGN", ".P2ALIGN", "ALIGN", ".EABI_ATTRIBUTE",
                    ".TYPE", ".SIZE", ".FILE", ".IDENT", ".OPTION", ".END", "END", "ENDP", "ENDS",
                    ".MODEL", "MODEL", ".386", ".486", ".586", ".686", "ASSUME", "LOCAL", ".STACK", "STACK"
                ) || firstWordUpper.startsWith(".CFI_")
            ) {
                return@forEach
            }

            // Origin directive (.org $0600, org 0x600, * = $0600)
            if (firstWordUpper == ".ORG" || firstWordUpper == "ORG" || stripped.startsWith("*")) {
                val addrToken = if (stripped.startsWith("*")) {
                    stripped.substringAfter("=", "").trim()
                } else {
                    stripped.substringAfter(" ", "").trim()
                }
                val parsedAddr = parseNumber(addrToken)
                if (parsedAddr != null) {
                    val masked = if (arch == CpuArchitecture.MOS6502) (parsedAddr and 0xFFFF) else parsedAddr
                    if (currentSection == Section.TEXT) codeCursor = masked else dataCursor = masked
                } else if (addrToken.isNotEmpty()) {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Dirección inválida en .org: $addrToken"))
                }
                return@forEach
            }

            // .equ / .set NAME, EXPR
            val dotEquMatch = Regex("^\\.(?:equ|set)\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*,\\s*(.+)$", RegexOption.IGNORE_CASE)
                .matchEntire(stripped)
            if (dotEquMatch != null) {
                val constName = dotEquMatch.groupValues[1]
                val valExpr = dotEquMatch.groupValues[2].trim()
                val hereCursor = if (lastCursorSection == Section.DATA) dataCursor else codeCursor
                val num = evaluateEquExpression(valExpr, hereCursor, symbolTable, constants)
                if (num != null) {
                    constants[constName.uppercase()] = num
                    symbolTable[constName] = num
                } else {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Constante EQU inválida: $valExpr"))
                }
                return@forEach
            }

            // EQU / = constant: `name equ value` or `name = value`
            val equMatch = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s+(?:equ|=)\\s+(.+)$", RegexOption.IGNORE_CASE)
                .matchEntire(stripped)
            if (equMatch != null) {
                val constName = equMatch.groupValues[1]
                val valExpr = equMatch.groupValues[2].trim()
                val hereCursor = if (lastCursorSection == Section.DATA) dataCursor else codeCursor
                val num = evaluateEquExpression(valExpr, hereCursor, symbolTable, constants)
                if (num != null) {
                    constants[constName.uppercase()] = num
                    symbolTable[constName] = num
                } else {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Constante EQU inválida: $valExpr"))
                }
                return@forEach
            }

            // MASM `name PROC` / `name ENDP` / `seg ENDS`
            val procMatch = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s+(PROC|ENDP|ENDS|SEGMENT)\\b.*$", RegexOption.IGNORE_CASE)
                .matchEntire(stripped)
            if (procMatch != null) {
                val sym = procMatch.groupValues[1]
                val kw = procMatch.groupValues[2].uppercase()
                if (kw == "PROC") {
                    symbolTable[sym] = codeCursor
                    parsedItems.add(ParsedItem(lineNum, raw, Section.TEXT, sym, null, emptyList()))
                }
                return@forEach
            }

            // Extract optional label (with colon)
            var remainder = stripped
            var label: String? = null
            val colonIdx = findLabelColon(remainder)
            if (colonIdx > 0) {
                label = remainder.substring(0, colonIdx).trim()
                remainder = remainder.substring(colonIdx + 1).trim()
            }

            if (remainder.isEmpty()) {
                if (label != null) {
                    val targetAddr = if (currentSection == Section.TEXT) codeCursor else dataCursor
                    symbolTable[label] = targetAddr
                }
                parsedItems.add(ParsedItem(lineNum, raw, currentSection, label, null, emptyList()))
                return@forEach
            }

            // Expand NASM `times N db val` (with optional colon or colonless label like `pad times 4 db 0`)
            val timesMatch = Regex("^(?:([A-Za-z_][A-Za-z0-9_]*)\\s+)?TIMES\\s+([^\\s]+)\\s+(DB|DW|DD|DQ|\\.BYTE|\\.WORD)\\s+(.+)$", RegexOption.IGNORE_CASE)
                .matchEntire(remainder)
            if (timesMatch != null) {
                val effectiveLabel = label ?: timesMatch.groupValues[1].ifBlank { null }
                val count = (evaluateEquExpression(timesMatch.groupValues[2], dataCursor, symbolTable, constants)
                    ?: parseNumber(timesMatch.groupValues[2]))?.toInt()?.coerceIn(1, 2048) ?: 1
                val dir = timesMatch.groupValues[3].uppercase()
                val singleVal = timesMatch.groupValues[4].trim()
                val ops = List(count) { singleVal }
                if (effectiveLabel != null) symbolTable[effectiveLabel] = dataCursor
                val size = estimateDataSize(dir, ops)
                parsedItems.add(ParsedItem(lineNum, raw, Section.DATA, effectiveLabel, dir, ops, isDataDirective = true))
                dataCursor += size
                lastCursorSection = Section.DATA
                return@forEach
            }

            // Check NASM/MASM style data definition without colon: `msg db "Hi", 0` or `buf resb 16` or `arr db 10 dup(0)`
            val firstToken = remainder.split(Regex("\\s+"), limit = 2)
            val secondWord = firstToken.getOrNull(1)?.trim()?.split(Regex("\\s+"), limit = 2)?.firstOrNull()?.uppercase()
            if (label == null && secondWord in dataDirectives) {
                val dataLabel = firstToken[0]
                symbolTable[dataLabel] = dataCursor
                val rest = firstToken[1].trim()
                val parts = rest.split(Regex("\\s+"), limit = 2)
                val dir = parts[0].uppercase()
                val ops = expandDupOperands(splitOperands(parts.getOrNull(1).orEmpty()))
                val size = estimateDataSize(dir, ops)
                parsedItems.add(ParsedItem(lineNum, raw, Section.DATA, dataLabel, dir, ops, isDataDirective = true))
                dataCursor += size
                lastCursorSection = Section.DATA
                return@forEach
            }

            val splitMnemonic = remainder.split(Regex("\\s+"), limit = 2)
            val rawMnemonic = splitMnemonic[0].uppercase()
            val rawOps = splitOperands(splitMnemonic.getOrNull(1).orEmpty())

            if (rawMnemonic in dataDirectives) {
                if (label != null) {
                    symbolTable[label] = dataCursor
                }
                val expandedOps = expandDupOperands(rawOps)
                val size = estimateDataSize(rawMnemonic, expandedOps)
                parsedItems.add(ParsedItem(lineNum, raw, Section.DATA, label, rawMnemonic, expandedOps, isDataDirective = true))
                dataCursor += size
                lastCursorSection = Section.DATA
            } else {
                val (mnemonic, operands) = normalizeInstructionDialect(rawMnemonic, rawOps, arch)
                if (label != null) {
                    symbolTable[label] = codeCursor
                }
                if (!isSupportedOpcode(mnemonic, arch)) {
                    diagnostics.add(
                        DiagnosticMessage(
                            lineNum,
                            1,
                            DiagnosticSeverity.ERROR,
                            "Instrucción no soportada en ${arch.displayName}: $rawMnemonic"
                        )
                    )
                }
                val instrLen = estimateInstructionLength(arch, mnemonic, operands)
                parsedItems.add(ParsedItem(lineNum, raw, Section.TEXT, label, mnemonic, operands, isDataDirective = false))
                codeCursor += instrLen
                lastCursorSection = Section.TEXT
            }
            } catch (e: Exception) {
                diagnostics.add(
                    DiagnosticMessage(
                        lineNum,
                        1,
                        DiagnosticSeverity.ERROR,
                        "Error de sintaxis: ${e.message ?: "línea inválida"}"
                    )
                )
            }
        }

        // Pass 2: Emit bytes, decode instructions, validate symbols & operands
        val assembledLines = mutableListOf<AssembledLine>()
        val instructionMap = mutableMapOf<Long, DecodedInstruction>()
        val addressToLine = mutableMapOf<Long, Int>()
        val lineToAddress = mutableMapOf<Int, Long>()
        val codeByteList = mutableListOf<Byte>()
        val dataByteList = mutableListOf<Byte>()

        var emitCodeAddr = codeBase
        var emitDataAddr = dataBase

        for (item in parsedItems) {
            val mnemonic = item.mnemonic
            if (mnemonic == null) {
                val addr = lookupSymbol(symbolTable, item.label.orEmpty()) ?: emitCodeAddr
                assembledLines.add(AssembledLine(item.lineNumber, addr, byteArrayOf(), item.rawLine, item.label))
                continue
            }

            if (item.isDataDirective) {
                val bytes = encodeData(mnemonic, item.operands, item.lineNumber, constants, symbolTable, diagnostics)
                val addr = emitDataAddr
                dataByteList.addAll(bytes.toList())
                assembledLines.add(AssembledLine(item.lineNumber, addr, bytes, item.rawLine, item.label))
                emitDataAddr += bytes.size
            } else {
                if (!isSupportedOpcode(mnemonic, arch)) continue
                validateOperands(item, arch, symbolTable, constants, diagnostics)
                val len = estimateInstructionLength(arch, mnemonic, item.operands)
                val encoded = encodeInstruction(arch, mnemonic, item.operands, emitCodeAddr, symbolTable, constants, len)
                val addr = emitCodeAddr
                codeByteList.addAll(encoded.toList())

                val resolvedOps = item.operands.map { op ->
                    constants[op.uppercase()]?.toString() ?: op
                }

                instructionMap[addr] = SimpleInstruction(
                    lineNumber = item.lineNumber,
                    address = addr,
                    byteLength = encoded.size,
                    rawBytes = encoded,
                    mnemonic = mnemonic,
                    operands = resolvedOps,
                    sourceLine = item.rawLine.trim()
                )
                addressToLine[addr] = item.lineNumber
                lineToAddress[item.lineNumber] = addr
                assembledLines.add(AssembledLine(item.lineNumber, addr, encoded, item.rawLine, item.label))
                emitCodeAddr += encoded.size
            }
        }

        val entryAddress = lookupSymbol(symbolTable, "_start")
            ?: lookupSymbol(symbolTable, "start")
            ?: lookupSymbol(symbolTable, "main")
            ?: lineToAddress.values.minOrNull()
            ?: codeBase

        val hasErrors = diagnostics.any { it.severity == DiagnosticSeverity.ERROR }
        if (!hasErrors && instructionMap.isEmpty()) {
            diagnostics.add(DiagnosticMessage(1, 1, DiagnosticSeverity.WARNING, "El programa no contiene instrucciones ejecutables."))
        }

        val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
        return CompiledProgram(
            architecture = arch,
            assembledLines = assembledLines,
            instructions = instructionMap,
            addressToLineMap = addressToLine,
            lineToAddressMap = lineToAddress,
            symbolTable = symbolTable,
            codeBytes = codeByteList.toByteArray(),
            dataBytes = dataByteList.toByteArray(),
            codeBaseAddress = codeBase,
            dataBaseAddress = dataBase,
            entryAddress = entryAddress,
            diagnostics = diagnostics,
            success = !hasErrors,
            buildTimeMs = elapsed
        )
    }

    private fun isSupportedOpcode(mnemonic: String, arch: CpuArchitecture): Boolean = when (arch) {
        CpuArchitecture.X86_64 -> mnemonic in x86Opcodes
        CpuArchitecture.ARM64 -> mnemonic in armOpcodes
        CpuArchitecture.RISCV64 -> mnemonic in riscvOpcodes
        CpuArchitecture.MOS6502 -> mnemonic in m6502Opcodes
    }

    private fun validateOperands(
        item: ParsedItem,
        arch: CpuArchitecture,
        symbols: Map<String, Long>,
        constants: Map<String, Long>,
        diagnostics: MutableList<DiagnosticMessage>
    ) {
        val m = item.mnemonic ?: return
        val ops = item.operands
        val jumpMnemonics = setOf(
            "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JNGE", "JG", "JNLE", "JLE", "JNG",
            "JGE", "JNL", "JA", "JNBE", "JAE", "JNB", "JNC", "JB", "JNAE", "JC", "JBE", "JNA",
            "JS", "JNS", "JO", "JNO", "LOOP", "LOOPE", "LOOPZ", "LOOPNE", "LOOPNZ", "CALL",
            "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "B.HS", "B.CS", "B.LO", "B.CC", "B.HI", "B.LS",
            "BEQ", "BNE", "BLT", "BGT", "BLE", "BGE", "CBZ", "CBNZ", "BL",
            "J", "JAL", "BLTU", "BGEU", "BGTU", "BEQZ", "BNEZ", "BLEZ", "BGEZ", "BLTZ", "BGTZ",
            "JSR", "BCC", "BCS", "BMI", "BPL", "BVC", "BVS"
        )
        if (m in jumpMnemonics) {
            val targetOp = ops.lastOrNull()
            if (targetOp == null) {
                diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "$m requiere una etiqueta de destino."))
            } else {
                val cleanTarget = if (targetOp.contains(':') && !targetOp.startsWith("[")) {
                    targetOp.substringAfter(':').trim()
                } else {
                    targetOp
                }
                if (!cleanTarget.startsWith("$") && parseNumber(cleanTarget) == null && lookupSymbol(symbols, cleanTarget) == null && !isRegister(cleanTarget, arch)) {
                    diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "Etiqueta no definida: '$targetOp'"))
                }
            }
        }
        val zeroOpMnemonics = setOf(
            "RET", "NOP", "SYSCALL", "HLT", "LEAVE", "CDQ", "CQO", "CLD", "STD",
            "LODSB", "LODSW", "STOSB", "STOSW", "MOVSB", "MOVSW", "SCASB", "CMPSB",
            "ECALL", "EBREAK",
            "RTS", "RTI", "BRK", "INX", "INY", "DEX", "DEY",
            "TAX", "TXA", "TAY", "TYA", "TXS", "TSX", "PHA", "PLA",
            "CLC", "SEC", "CLD", "SED", "CLI", "SEI",
            "ASL", "LSR", "ROL", "ROR"
        )
        val twoOpRequired = setOf(
            "MOV", "MOVZX", "MOVSX", "MOVSXD", "XCHG", "LEA", "ADD", "SUB", "IMUL",
            "AND", "OR", "XOR", "SHL", "SHR", "SAL", "SAR", "CMP", "TEST",
            "MOVZ", "MOVK", "MOVN", "MVN", "NEG", "NEGS", "ADDS", "SUBS", "ORR", "EOR",
            "LSL", "LSR", "ASR", "CMN", "TST", "LDR", "STR", "LDRB", "STRB", "LDRH", "STRH",
            "LDRSW", "LDUR", "STUR", "ADR", "ADRP", "CBZ", "CBNZ",
            "LI", "LA", "MV", "LUI", "AUIPC", "SEQZ", "SNEZ",
            "LD", "SD", "LW", "LWU", "SW", "LH", "LHU", "SH", "LB", "LBU", "SB",
            "BEQZ", "BNEZ", "BLEZ", "BGEZ", "BLTZ", "BGTZ"
        )
        val threeOpRequired = when (arch) {
            CpuArchitecture.RISCV64 -> setOf(
                "ADD", "ADDI", "SUB", "SUBI", "MUL", "DIV", "DIVU", "REM", "REMU",
                "AND", "ANDI", "OR", "ORI", "XOR", "XORI",
                "SLL", "SLLI", "SRL", "SRLI", "SRA", "SRAI", "SLT", "SLTI", "SLTU", "SLTIU",
                "BEQ", "BNE", "BLT", "BGE", "BGT", "BLE", "BLTU", "BGEU", "BGTU"
            )
            CpuArchitecture.ARM64 -> setOf("STP", "LDP")
            else -> emptySet()
        }
        val minOps = when {
            m in threeOpRequired -> 3
            m in twoOpRequired && !(arch == CpuArchitecture.X86_64 && m == "IMUL") -> 2
            m !in zeroOpMnemonics -> 1
            else -> 0
        }
        if (ops.size < minOps) {
            diagnostics.add(
                DiagnosticMessage(
                    item.lineNumber,
                    1,
                    DiagnosticSeverity.ERROR,
                    "$m requiere al menos $minOps operando(s) en ${arch.shortBadge}."
                )
            )
        }
        if (arch == CpuArchitecture.X86_64 && m == "MOV" && ops.size >= 2) {
            val src = stripSizePrefix(ops[1]).replace(Regex("^OFFSET\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (!src.startsWith("[") &&
                !isRegister(src, arch) &&
                parseNumber(src) == null &&
                src.uppercase() !in constants &&
                lookupSymbol(symbols, src) == null &&
                !src.startsWith("'") &&
                evaluateEquExpression(src, 0L, symbols, constants) == null
            ) {
                diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "Operando desconocido: '${ops[1]}'"))
            }
        }
    }

    private fun estimateInstructionLength(arch: CpuArchitecture, mnemonic: String, operands: List<String>): Int = when (arch) {
        CpuArchitecture.ARM64, CpuArchitecture.RISCV64 -> 4
        CpuArchitecture.MOS6502 -> when {
            operands.isEmpty() -> 1
            mnemonic in setOf("BEQ", "BNE", "BCC", "BCS", "BMI", "BPL", "BVC", "BVS") -> 2
            operands[0].startsWith("#") -> 2
            else -> 3
        }
        CpuArchitecture.X86_64 -> when (mnemonic) {
            "RET", "NOP", "HLT", "LEAVE", "CDQ", "CQO", "CLD", "STD", "CLI", "STI",
            "LODSB", "LODSW", "STOSB", "STOSW", "MOVSB", "MOVSW", "SCASB", "CMPSB" -> 1
            "SYSCALL", "INT", "REP", "REPE", "REPZ", "REPNE", "REPNZ" -> 2
            "PUSH", "POP", "INC", "DEC", "NEG", "NOT" -> 2
            "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE", "JA", "JB", "JAE", "JBE", "JC", "JNC", "JS", "JNS", "LOOP", "CALL" -> 5
            else -> if (operands.any { parseNumber(it) != null && (parseNumber(it) ?: 0L) > 255 }) 7 else 4
        }
    }

    private fun encodeInstruction(
        arch: CpuArchitecture,
        mnemonic: String,
        operands: List<String>,
        addr: Long,
        symbols: Map<String, Long>,
        constants: Map<String, Long>,
        length: Int
    ): ByteArray {
        val bytes = ByteArray(length)
        if (arch == CpuArchitecture.MOS6502) {
            val opByte = when (mnemonic) {
                "LDA" -> if (operands.firstOrNull()?.startsWith("#") == true) 0xA9 else 0xAD
                "LDX" -> if (operands.firstOrNull()?.startsWith("#") == true) 0xA2 else 0xAE
                "LDY" -> if (operands.firstOrNull()?.startsWith("#") == true) 0xA0 else 0xAC
                "STA" -> if (operands.size > 1) 0x9D else 0x8D
                "STX" -> 0x8E
                "STY" -> 0x8C
                "ADC" -> 0x69
                "SBC" -> 0xE9
                "INX" -> 0xE8
                "INY" -> 0xC8
                "DEX" -> 0xCA
                "DEY" -> 0x88
                "CMP" -> 0xC9
                "CPX" -> 0xE0
                "CPY" -> 0xC0
                "BNE" -> 0xD0
                "BEQ" -> 0xF0
                "JMP" -> 0x4C
                "JSR" -> 0x20
                "RTS" -> 0x60
                "CLC" -> 0x18
                "SEC" -> 0x38
                "PHA" -> 0x48
                "PLA" -> 0x68
                "NOP" -> 0xEA
                "BRK" -> 0x00
                else -> (mnemonic.hashCode() and 0xFF)
            }
            bytes[0] = opByte.toByte()
            val arg = operands.firstOrNull()?.let { parseOperandValue(it, symbols, constants) } ?: 0L
            if (length >= 2) bytes[1] = (arg and 0xFF).toByte()
            if (length >= 3) bytes[2] = ((arg shr 8) and 0xFF).toByte()
            return bytes
        }

        val hash = mnemonic.hashCode()
        bytes[0] = when (arch) {
            CpuArchitecture.X86_64 -> when (mnemonic) {
                "MOV" -> 0x48.toByte()
                "ADD" -> 0x48.toByte()
                "SYSCALL" -> 0x0F.toByte()
                "INT" -> 0xCD.toByte()
                "RET" -> 0xC3.toByte()
                "NOP" -> 0x90.toByte()
                "HLT" -> 0xF4.toByte()
                "JMP" -> 0xE9.toByte()
                "CALL" -> 0xE8.toByte()
                "PUSH" -> 0x50.toByte()
                "POP" -> 0x58.toByte()
                else -> (0x40 + (hash and 0x3F)).toByte()
            }
            CpuArchitecture.ARM64 -> (0xD2 or (hash and 0x0F)).toByte()
            CpuArchitecture.RISCV64 -> (0x13 or ((hash and 0x0E) shl 2)).toByte()
            CpuArchitecture.MOS6502 -> 0xEA.toByte()
        }
        val argVal = operands.lastOrNull()?.let { parseOperandValue(it, symbols, constants) } ?: addr
        for (i in 1 until length) {
            bytes[i] = ((argVal shr ((i - 1) * 8)) and 0xFF).toByte()
        }
        return bytes
    }

    private fun parseOperandValue(op: String, symbols: Map<String, Long>, constants: Map<String, Long>): Long {
        val clean = stripSizePrefix(op.trim().removePrefix("#"))
        return constants[clean.uppercase()] ?: lookupSymbol(symbols, clean) ?: parseNumber(clean) ?: 0L
    }

    private fun estimateDataSize(directive: String, operands: List<String>): Int {
        if (directive in setOf("RESB", "RESW", "RESD", "RESQ", ".SPACE", ".ZERO", ".SKIP")) {
            val count = operands.firstOrNull()?.let { parseNumber(it)?.toInt() } ?: 1
            val mult = when (directive) {
                "RESW" -> 2
                "RESD" -> 4
                "RESQ" -> 8
                else -> 1
            }
            return (count * mult).coerceIn(1, 4096)
        }
        var total = 0
        for (op in operands) {
            val trimmed = op.trim()
            if (((trimmed.startsWith("\"") && trimmed.endsWith("\"")) || (trimmed.startsWith("'") && trimmed.endsWith("'"))) && trimmed.length >= 2) {
                val content = unescapeString(trimmed.substring(1, trimmed.length - 1))
                total += content.length
                if (directive in setOf(".ASCIZ", ".STRING")) total += 1
            } else {
                total += when (directive) {
                    "DW", ".HWORD" -> 2
                    "DD", ".WORD", ".INT", ".LONG", ".DWORD" -> 4
                    "DQ", ".QUAD" -> 8
                    else -> 1
                }
            }
        }
        return total.coerceAtLeast(1)
    }

    private fun encodeData(
        directive: String,
        operands: List<String>,
        lineNum: Int,
        constants: Map<String, Long>,
        symbols: Map<String, Long>,
        diagnostics: MutableList<DiagnosticMessage>
    ): ByteArray {
        if (directive in setOf("RESB", "RESW", "RESD", "RESQ", ".SPACE", ".ZERO", ".SKIP")) {
            val size = estimateDataSize(directive, operands)
            return ByteArray(size)
        }
        val out = mutableListOf<Byte>()
        for (op in operands) {
            val trimmed = op.trim()
            val isQuotedString = ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) ||
                (trimmed.startsWith("'") && trimmed.endsWith("'") && trimmed.length > 3)) && trimmed.length >= 2
            if (isQuotedString) {
                val str = unescapeString(trimmed.substring(1, trimmed.length - 1))
                str.forEach { out.add(it.code.toByte()) }
                if (directive in setOf(".ASCIZ", ".STRING")) out.add(0)
            } else if (trimmed == "?") {
                val width = when (directive) {
                    "DW", ".HWORD" -> 2
                    "DD", ".WORD", ".INT", ".LONG", ".DWORD" -> 4
                    "DQ", ".QUAD" -> 8
                    else -> 1
                }
                repeat(width) { out.add(0) }
            } else {
                val num = constants[trimmed.uppercase()] ?: lookupSymbol(symbols, trimmed) ?: parseNumber(trimmed)
                if (num == null) {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Dato inválido en $directive: $trimmed"))
                } else {
                    val width = when (directive) {
                        "DW", ".HWORD" -> 2
                        "DD", ".WORD", ".INT", ".LONG", ".DWORD" -> 4
                        "DQ", ".QUAD" -> 8
                        else -> 1
                    }
                    for (b in 0 until width) {
                        out.add(((num shr (b * 8)) and 0xFF).toByte())
                    }
                }
            }
        }
        return out.toByteArray()
    }

    private fun evaluateEquExpression(
        expr: String,
        hereCursor: Long,
        symbols: Map<String, Long>,
        constants: Map<String, Long>
    ): Long? {
        val clean = expr.trim()
        if (clean == "$") return hereCursor
        parseNumber(clean)?.let { return it }
        constants[clean.uppercase()]?.let { return it }
        lookupSymbol(symbols, clean)?.let { return it }

        val minusIdx = clean.indexOf('-', startIndex = 1)
        if (minusIdx > 0) {
            val left = clean.substring(0, minusIdx).trim()
            val right = clean.substring(minusIdx + 1).trim()
            val lv = if (left == "$") hereCursor else (constants[left.uppercase()] ?: lookupSymbol(symbols, left) ?: parseNumber(left))
            val rv = if (right == "$") hereCursor else (constants[right.uppercase()] ?: lookupSymbol(symbols, right) ?: parseNumber(right))
            if (lv != null && rv != null) return lv - rv
        }
        val plusIdx = clean.indexOf('+', startIndex = 1)
        if (plusIdx > 0) {
            val left = clean.substring(0, plusIdx).trim()
            val right = clean.substring(plusIdx + 1).trim()
            val lv = if (left == "$") hereCursor else (constants[left.uppercase()] ?: lookupSymbol(symbols, left) ?: parseNumber(left))
            val rv = if (right == "$") hereCursor else (constants[right.uppercase()] ?: lookupSymbol(symbols, right) ?: parseNumber(right))
            if (lv != null && rv != null) return lv + rv
        }
        return null
    }

    private fun unescapeString(raw: String): String =
        raw.replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
            .replace("\\0", "\u0000")

    private fun stripComment(line: String, arch: CpuArchitecture): String {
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
            if (c == ';') return line.substring(0, i)
            if (c == '/' && i + 1 < line.length && line[i + 1] == '/') return line.substring(0, i)
            if (c == '#' && arch == CpuArchitecture.RISCV64) return line.substring(0, i)
            i++
        }
        return line
    }

    private fun findLabelColon(line: String): Int {
        var inQuote = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '"' || c == '\'') inQuote = !inQuote
            if (!inQuote && c == ':') return i
            if (!inQuote && c.isWhitespace()) return -1
        }
        return -1
    }

    private fun splitOperands(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes: Char? = null
        var bracketDepth = 0
        for (c in raw) {
            when {
                inQuotes != null -> {
                    current.append(c)
                    if (c == inQuotes) inQuotes = null
                }
                c == '"' || c == '\'' -> {
                    inQuotes = c
                    current.append(c)
                }
                c == '[' -> {
                    bracketDepth++
                    current.append(c)
                }
                c == ']' -> {
                    bracketDepth = (bracketDepth - 1).coerceAtLeast(0)
                    current.append(c)
                }
                c == ',' && bracketDepth == 0 -> {
                    val token = current.toString().trim()
                    if (token.isNotEmpty()) result.add(token)
                    current.clear()
                }
                else -> current.append(c)
            }
        }
        val last = current.toString().trim()
        if (last.isNotEmpty()) result.add(last)
        return result
    }

    private fun isRegister(token: String, arch: CpuArchitecture): Boolean {
        val up = token.trim().uppercase()
        return when (arch) {
            CpuArchitecture.X86_64 -> up in setOf(
                "RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP",
                "R8", "R9", "R10", "R11", "R12", "R13", "R14", "R15",
                "EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP",
                "R8D", "R9D", "R10D", "R11D", "R12D", "R13D", "R14D", "R15D",
                "AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP",
                "AL", "BL", "CL", "DL", "AH", "BH", "CH", "DH", "SIL", "DIL", "BPL", "SPL",
                "CS", "DS", "ES", "SS", "CR0", "CR2", "CR3", "CR4"
            )
            CpuArchitecture.ARM64 -> {
                if (up in setOf("SP", "WSP", "LR", "XZR", "WZR", "FP")) true
                else if (up.startsWith("X") || up.startsWith("W")) {
                    val n = up.drop(1).toIntOrNull()
                    n != null && n in 0..30
                } else false
            }
            CpuArchitecture.RISCV64 -> {
                if (up in setOf(
                        "ZERO", "RA", "SP", "GP", "TP", "FP",
                        "T0", "T1", "T2", "T3", "T4", "T5", "T6",
                        "S0", "S1", "S2", "S3", "S4", "S5", "S6", "S7", "S8", "S9", "S10", "S11",
                        "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7"
                    )
                ) true
                else if (up.startsWith("X")) {
                    val n = up.drop(1).toIntOrNull()
                    n != null && n in 0..31
                } else false
            }
            CpuArchitecture.MOS6502 -> up in setOf("A", "X", "Y", "SP")
        }
    }

    private fun normalizeInstructionDialect(
        rawMnemonic: String,
        rawOps: List<String>,
        arch: CpuArchitecture
    ): Pair<String, List<String>> {
        when (arch) {
            CpuArchitecture.X86_64 -> {
                val isAttSyntax = rawOps.any { op ->
                    op.trim().startsWith("%") || op.trim().startsWith("$") || Regex("\\(%[a-z0-9]+\\)", RegexOption.IGNORE_CASE).containsMatchIn(op)
                }
                if (isAttSyntax) {
                    val baseMnemonic = if (rawMnemonic !in x86Opcodes && rawMnemonic.length > 2 && rawMnemonic.last() in setOf('B', 'W', 'L', 'Q')) {
                        val candidate = rawMnemonic.dropLast(1)
                        if (candidate in x86Opcodes) candidate else rawMnemonic
                    } else rawMnemonic

                    val convertedOps = rawOps.map { convertAttOperandToIntel(it) }
                    val reordered = if (convertedOps.size == 2 && baseMnemonic != "INT") {
                        listOf(convertedOps[1], convertedOps[0])
                    } else if (convertedOps.size == 3) {
                        listOf(convertedOps[2], convertedOps[1], convertedOps[0])
                    } else convertedOps
                    return baseMnemonic to reordered
                }
                val masmCleanOps = rawOps.map { op ->
                    op.trim().replace(Regex("^OFFSET\\s+", RegexOption.IGNORE_CASE), "").trim()
                }
                return rawMnemonic to masmCleanOps
            }
            CpuArchitecture.ARM64 -> {
                if (rawMnemonic == "SWI") return "SVC" to rawOps
                if (rawMnemonic == "BX" && rawOps.firstOrNull()?.equals("LR", ignoreCase = true) == true) {
                    return "RET" to emptyList()
                }
                if (rawMnemonic == "LDR" && rawOps.size == 2 && rawOps[1].trim().startsWith("=")) {
                    val sym = rawOps[1].trim().drop(1)
                    return "ADR" to listOf(mapArm32Reg(rawOps[0]), sym)
                }
                val mappedOps = rawOps.map { mapArm32Reg(it) }
                return rawMnemonic to mappedOps
            }
            CpuArchitecture.RISCV64 -> {
                val isMips = rawOps.any { it.trim().startsWith("$") } ||
                    rawMnemonic in setOf("ADDIU", "ADDU", "SUBU", "MULT", "MOVE", "SYSCALL")
                if (isMips) {
                    val mappedMnemonic = when (rawMnemonic) {
                        "ADDIU" -> "ADDI"
                        "ADDU" -> "ADD"
                        "SUBU" -> "SUB"
                        "MULT" -> "MUL"
                        "MOVE" -> "MV"
                        "SYSCALL" -> "ECALL"
                        "B" -> "J"
                        "JR" -> if (rawOps.firstOrNull()?.equals("\$ra", ignoreCase = true) == true) "RET" else "JR"
                        else -> rawMnemonic
                    }
                    val mappedOps = if (mappedMnemonic == "RET") emptyList() else rawOps.map { mapMipsReg(it) }
                    return mappedMnemonic to mappedOps
                }
                return rawMnemonic to rawOps
            }
            CpuArchitecture.MOS6502 -> return rawMnemonic to rawOps
        }
    }

    private fun convertAttOperandToIntel(op: String): String {
        val t = op.trim()
        // AT&T immediate `$10` or `$0x80` -> `10` / `0x80`
        if (t.startsWith("$")) return t.drop(1).trim()
        // AT&T memory `off(%reg)` or `(%reg)` -> `[reg + off]` or `[reg]`
        val memMatch = Regex("^(-?[0-9A-Za-z_]+)?\\(%([A-Za-z0-9]+)\\)$").matchEntire(t)
        if (memMatch != null) {
            val off = memMatch.groupValues[1]
            val reg = memMatch.groupValues[2]
            return if (off.isEmpty()) "[$reg]" else if (off.startsWith("-")) "[$reg$off]" else "[$reg+$off]"
        }
        // AT&T register `%eax` -> `eax`
        return t.replace(Regex("%([A-Za-z0-9]+)"), "$1")
    }

    private fun mapArm32Reg(op: String): String {
        return op.trim().replace(Regex("\\b[Rr]([0-9]|1[0-5])\\b")) { m ->
            when (val idx = m.groupValues[1].toInt()) {
                13 -> "SP"
                14 -> "LR"
                15 -> "PC"
                else -> "X$idx"
            }
        }
    }

    private fun mapMipsReg(op: String): String {
        return op.trim().replace(Regex("\\$(zero|0|v[01]|a[0-3]|t[0-9]|s[0-7]|sp|ra|fp)\\b", RegexOption.IGNORE_CASE)) { m ->
            when (m.groupValues[1].lowercase()) {
                "zero", "0" -> "zero"
                "v0" -> "a7"
                "v1" -> "a1"
                "fp" -> "s0"
                "t8" -> "t5"
                "t9" -> "t6"
                else -> m.groupValues[1].lowercase()
            }
        }
    }

    private fun expandDupOperands(ops: List<String>): List<String> {
        val out = mutableListOf<String>()
        val dupRegex = Regex("^(\\d+|0x[0-9A-Fa-f]+)\\s+DUP\\((.+)\\)$", RegexOption.IGNORE_CASE)
        for (op in ops) {
            val m = dupRegex.matchEntire(op.trim())
            if (m != null) {
                val count = parseNumber(m.groupValues[1])?.toInt()?.coerceIn(1, 2048) ?: 1
                val inner = m.groupValues[2].trim()
                repeat(count) { out.add(inner) }
            } else {
                out.add(op)
            }
        }
        return out
    }

    private fun expandMacros(line: String, macros: Map<String, String>): String {
        if (macros.isEmpty()) return line
        var result = line
        macros.forEach { (k, v) ->
            result = result.replace(Regex("\\b${Regex.escape(k)}\\b"), v)
        }
        return result
    }

    private data class MacroDef(val name: String, val paramCount: Int, val bodyLines: List<String>)

    private fun preprocessMultilineMacros(
        rawLines: List<String>,
        arch: CpuArchitecture
    ): List<Pair<Int, String>> {
        val macroDefs = mutableMapOf<String, MacroDef>()
        val stage1 = mutableListOf<Pair<Int, String>>()
        var activeName: String? = null
        var activeArgCount = 0
        var activeBody = mutableListOf<String>()

        rawLines.forEachIndexed { idx, line ->
            val lineNum = idx + 1
            val trimmed = stripComment(line, arch).trim()
            val startMatch = Regex("^%macro\\s+([A-Za-z_][A-Za-z0-9_]*)\\s+(\\d+)$", RegexOption.IGNORE_CASE)
                .matchEntire(trimmed)
            val endMatch = trimmed.equals("%endmacro", ignoreCase = true)

            when {
                startMatch != null -> {
                    activeName = startMatch.groupValues[1].uppercase()
                    activeArgCount = startMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 16) ?: 0
                    activeBody = mutableListOf()
                }
                endMatch && activeName != null -> {
                    val name = activeName
                    macroDefs[name] = MacroDef(name, activeArgCount, activeBody.toList())
                    activeName = null
                    activeBody = mutableListOf()
                }
                activeName != null -> activeBody.add(line)
                else -> stage1.add(lineNum to line)
            }
        }
        if (macroDefs.isEmpty()) return stage1

        val output = mutableListOf<Pair<Int, String>>()
        var invocationId = 0
        for ((lineNum, line) in stage1) {
            val trimmed = stripComment(line, arch).trim()
            if (trimmed.isEmpty()) {
                output.add(lineNum to line)
                continue
            }
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            val macroName = parts[0].uppercase()
            val def = macroDefs[macroName]
            if (def != null) {
                invocationId++
                val args = splitOperands(parts.getOrNull(1).orEmpty())
                for (bodyLine in def.bodyLines) {
                    var expanded = bodyLine
                    for (pIdx in 1..def.paramCount.coerceAtLeast(args.size)) {
                        val replacement = args.getOrNull(pIdx - 1).orEmpty()
                        expanded = expanded.replace("%$pIdx", replacement)
                    }
                    expanded = expanded.replace(Regex("%%([A-Za-z_][A-Za-z0-9_]*)")) { m ->
                        "__mac_${invocationId}_${m.groupValues[1]}"
                    }
                    output.add(lineNum to expanded)
                }
            } else {
                output.add(lineNum to line)
            }
        }
        return output
    }

    companion object {
        fun lookupSymbol(symbols: Map<String, Long>, name: String): Long? {
            symbols[name]?.let { return it }
            return symbols.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        }

        fun stripSizePrefix(operand: String): String {
            return operand.trim().replace(
                Regex("^(?:(?:BYTE|WORD|DWORD|QWORD)\\s+(?:PTR\\s+)?|PTR\\s+|OFFSET\\s+)", RegexOption.IGNORE_CASE),
                ""
            ).trim()
        }

        fun parseNumber(token: String): Long? {
            val clean = token.trim().removePrefix("#")
            if (clean.isEmpty()) return null
            if (clean.length == 3 && clean.startsWith("'") && clean.endsWith("'")) {
                return clean[1].code.toLong()
            }
            return try {
                when {
                    clean.startsWith("0x", ignoreCase = true) -> clean.substring(2).toLong(16)
                    clean.startsWith("-0x", ignoreCase = true) -> -clean.substring(3).toLong(16)
                    clean.startsWith("$") -> clean.substring(1).toLong(16)
                    clean.startsWith("%") && clean.length > 1 && clean.drop(1).all { it == '0' || it == '1' } ->
                        clean.substring(1).toLong(2)
                    clean.startsWith("0b", ignoreCase = true) -> clean.substring(2).toLong(2)
                    clean.startsWith("0o", ignoreCase = true) -> clean.substring(2).toLong(8)
                    clean.endsWith("b", ignoreCase = true) && clean.length > 1 && clean.dropLast(1).all { it == '0' || it == '1' } ->
                        clean.dropLast(1).toLong(2)
                    clean.endsWith("h", ignoreCase = true) && clean.first().isDigit() -> clean.dropLast(1).toLong(16)
                    else -> clean.toLong(10)
                }
            } catch (_: NumberFormatException) {
                null
            }
        }
    }
}
