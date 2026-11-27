package com.example.asm.engine

import com.example.asm.model.AssembledLine
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DecodedInstruction
import com.example.asm.model.DiagnosticMessage
import com.example.asm.model.DiagnosticSeverity
import com.example.asm.model.SimpleInstruction

class MultiArchAssembler {

    private val x86Opcodes = setOf(
        "MOV", "ADD", "SUB", "MUL", "IMUL", "INC", "DEC", "AND", "OR", "XOR", "NOT",
        "SHL", "SHR", "CMP", "TEST", "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG",
        "JLE", "JGE", "PUSH", "POP", "CALL", "RET", "LEA", "NOP", "SYSCALL", "INT", "HLT"
    )

    private val armOpcodes = setOf(
        "MOV", "MOVZ", "ADD", "SUB", "MUL", "UDIV", "AND", "ORR", "EOR", "LSL", "LSR",
        "CMP", "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "BL", "RET",
        "LDR", "STR", "LDRB", "STRB", "ADR", "SVC", "NOP", "HLT"
    )

    private val riscvOpcodes = setOf(
        "LI", "LA", "MV", "ADD", "ADDI", "SUB", "MUL", "AND", "ANDI", "OR", "ORI",
        "XOR", "XORI", "SLL", "SLLI", "SRL", "SRLI", "SLT", "SLTI", "J", "JAL",
        "JALR", "RET", "BEQ", "BNE", "BLT", "BGE", "LW", "SW", "LB", "SB",
        "ECALL", "EBREAK", "NOP"
    )

    private val m6502Opcodes = setOf(
        "LDA", "LDX", "LDY", "STA", "STX", "STY", "TAX", "TXA", "TAY", "TYA",
        "ADC", "SBC", "INX", "INY", "DEX", "DEY", "INC", "DEC", "AND", "ORA", "EOR",
        "ASL", "LSR", "CMP", "CPX", "CPY", "JMP", "JSR", "RTS", "BEQ", "BNE",
        "BCC", "BCS", "BMI", "BPL", "PHA", "PLA", "CLC", "SEC", "NOP", "BRK"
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

    fun assemble(source: String, arch: CpuArchitecture): CompiledProgram {
        val startTime = System.currentTimeMillis()
        val diagnostics = mutableListOf<DiagnosticMessage>()
        val symbolTable = mutableMapOf<String, Long>()
        val constants = mutableMapOf<String, Long>()

        val codeBase = if (arch == CpuArchitecture.MOS6502) 0x0600L else 0x00400000L
        val dataBase = if (arch == CpuArchitecture.MOS6502) 0x0400L else 0x00402000L

        var currentSection = Section.TEXT
        var codeCursor = codeBase
        var dataCursor = dataBase

        val parsedItems = mutableListOf<ParsedItem>()
        val rawLines = source.lines()

        // Pass 1: Parse lines, build symbol table & constants, compute addresses
        rawLines.forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val stripped = stripComment(raw, arch).trim()
            if (stripped.isEmpty()) return@forEachIndexed

            // Section / Global directives
            val upper = stripped.uppercase()
            if (upper == "SECTION .TEXT" || upper == ".TEXT") {
                currentSection = Section.TEXT
                return@forEachIndexed
            }
            if (upper == "SECTION .DATA" || upper == ".DATA" || upper == "SECTION .BSS") {
                currentSection = Section.DATA
                return@forEachIndexed
            }
            if (upper.startsWith("GLOBAL ") || upper.startsWith(".GLOBAL ") || upper.startsWith(".GLOBL ")) {
                return@forEachIndexed
            }
            if (arch == CpuArchitecture.MOS6502 && upper.startsWith(".ORG ")) {
                val addrToken = stripped.substringAfter(" ").trim()
                val parsedAddr = parseNumber(addrToken)
                if (parsedAddr != null) {
                    if (currentSection == Section.TEXT) codeCursor = parsedAddr and 0xFFFF else dataCursor = parsedAddr and 0xFFFF
                } else {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Dirección inválida en .org: $addrToken"))
                }
                return@forEachIndexed
            }

            // EQU constant: `name equ value`
            val equMatch = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s+equ\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(stripped)
            if (equMatch != null) {
                val constName = equMatch.groupValues[1]
                val valExpr = equMatch.groupValues[2].trim()
                val num = parseNumber(valExpr)
                if (num != null) {
                    constants[constName.uppercase()] = num
                    symbolTable[constName] = num
                } else {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Constante EQU inválida: $valExpr"))
                }
                return@forEachIndexed
            }

            // Extract optional label
            var remainder = stripped
            var label: String? = null
            val colonIdx = findLabelColon(remainder)
            if (colonIdx > 0) {
                label = remainder.substring(0, colonIdx).trim()
                remainder = remainder.substring(colonIdx + 1).trim()
                val targetAddr = if (currentSection == Section.TEXT) codeCursor else dataCursor
                symbolTable[label] = targetAddr
            }

            if (remainder.isEmpty()) {
                parsedItems.add(ParsedItem(lineNum, raw, currentSection, label, null, emptyList()))
                return@forEachIndexed
            }

            // Check NASM style data definition without colon: `msg db "Hi", 0`
            val firstToken = remainder.split(Regex("\\s+"), limit = 2)
            val secondWord = firstToken.getOrNull(1)?.trim()?.split(Regex("\\s+"), limit = 2)?.firstOrNull()?.uppercase()
            if (label == null && secondWord in setOf("DB", "DW", "DD", "DQ")) {
                val dataLabel = firstToken[0]
                symbolTable[dataLabel] = dataCursor
                val rest = firstToken[1].trim()
                val parts = rest.split(Regex("\\s+"), limit = 2)
                val dir = parts[0].uppercase()
                val ops = splitOperands(parts.getOrNull(1).orEmpty())
                val size = estimateDataSize(dir, ops)
                parsedItems.add(ParsedItem(lineNum, raw, Section.DATA, dataLabel, dir, ops, isDataDirective = true))
                dataCursor += size
                return@forEachIndexed
            }

            val splitMnemonic = remainder.split(Regex("\\s+"), limit = 2)
            val mnemonic = splitMnemonic[0].uppercase()
            val operands = splitOperands(splitMnemonic.getOrNull(1).orEmpty())

            if (mnemonic in setOf("DB", "DW", "DD", "DQ", ".BYTE", ".WORD", ".QUAD", ".ASCII", ".ASCIZ", ".STRING")) {
                val size = estimateDataSize(mnemonic, operands)
                parsedItems.add(ParsedItem(lineNum, raw, Section.DATA, label, mnemonic, operands, isDataDirective = true))
                dataCursor += size
            } else {
                if (!isSupportedOpcode(mnemonic, arch)) {
                    diagnostics.add(
                        DiagnosticMessage(
                            lineNum,
                            1,
                            DiagnosticSeverity.ERROR,
                            "Instrucción no soportada en ${arch.displayName}: $mnemonic"
                        )
                    )
                }
                val instrLen = estimateInstructionLength(arch, mnemonic, operands)
                parsedItems.add(ParsedItem(lineNum, raw, Section.TEXT, label, mnemonic, operands, isDataDirective = false))
                codeCursor += instrLen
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
                // Label-only line
                val addr = symbolTable[item.label] ?: emitCodeAddr
                assembledLines.add(AssembledLine(item.lineNumber, addr, byteArrayOf(), item.rawLine, item.label))
                continue
            }

            if (item.isDataDirective) {
                val bytes = encodeData(mnemonic, item.operands, item.lineNumber, diagnostics)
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

        val entryAddress = symbolTable["_start"]
            ?: symbolTable["start"]
            ?: symbolTable["main"]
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
            "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE", "CALL",
            "B", "B.EQ", "B.NE", "B.LT", "B.GT", "B.LE", "B.GE", "BL",
            "J", "JAL", "BEQ", "BNE", "BLT", "BGE", "JSR", "BCC", "BCS", "BMI", "BPL"
        )
        if (m in jumpMnemonics) {
            val targetOp = ops.lastOrNull()
            if (targetOp == null) {
                diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "$m requiere una etiqueta de destino."))
            } else if (!targetOp.startsWith("$") && parseNumber(targetOp) == null && targetOp !in symbols) {
                diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "Etiqueta no definida: '$targetOp'"))
            }
        }
        val zeroOpMnemonics = setOf("RET", "NOP", "SYSCALL", "HLT", "ECALL", "EBREAK", "RTS", "BRK", "INX", "INY", "DEX", "DEY", "TAX", "TXA", "TAY", "TYA", "PHA", "PLA", "CLC", "SEC")
        if (m !in zeroOpMnemonics && ops.isEmpty()) {
            diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "Faltan operandos para $m."))
        }
        // Validate bare identifier in immediate/source position when not register/number/memory
        if (arch == CpuArchitecture.X86_64 && m == "MOV" && ops.size == 2) {
            val src = ops[1]
            if (!src.startsWith("[") && !isRegister(src, arch) && parseNumber(src) == null && src.uppercase() !in constants && src !in symbols && !src.startsWith("'")) {
                diagnostics.add(DiagnosticMessage(item.lineNumber, 1, DiagnosticSeverity.ERROR, "Operando desconocido: '$src'"))
            }
        }
    }

    private fun estimateInstructionLength(arch: CpuArchitecture, mnemonic: String, operands: List<String>): Int = when (arch) {
        CpuArchitecture.ARM64, CpuArchitecture.RISCV64 -> 4
        CpuArchitecture.MOS6502 -> when {
            operands.isEmpty() -> 1
            mnemonic in setOf("BEQ", "BNE", "BCC", "BCS", "BMI", "BPL") -> 2
            operands[0].startsWith("#") -> 2
            else -> 3
        }
        CpuArchitecture.X86_64 -> when (mnemonic) {
            "RET", "NOP", "HLT" -> 1
            "SYSCALL", "INT" -> 2
            "PUSH", "POP", "INC", "DEC" -> 2
            "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE", "CALL" -> 5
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

        // Deterministic realistic encoding bytes for 32/64-bit ISAs
        val hash = mnemonic.hashCode()
        bytes[0] = when (arch) {
            CpuArchitecture.X86_64 -> when (mnemonic) {
                "MOV" -> 0x48.toByte()
                "ADD" -> 0x48.toByte()
                "SYSCALL" -> 0x0F.toByte()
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
        val clean = op.trim().removePrefix("#")
        return constants[clean.uppercase()] ?: symbols[clean] ?: parseNumber(clean) ?: 0L
    }

    private fun estimateDataSize(directive: String, operands: List<String>): Int {
        var total = 0
        for (op in operands) {
            val trimmed = op.trim()
            if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
                val content = unescapeString(trimmed.substring(1, trimmed.length - 1))
                total += content.length
                if (directive in setOf(".ASCIZ", ".STRING")) total += 1
            } else {
                total += when (directive) {
                    "DW", ".WORD" -> if (directive == ".WORD") 4 else 2
                    "DD" -> 4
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
        diagnostics: MutableList<DiagnosticMessage>
    ): ByteArray {
        val out = mutableListOf<Byte>()
        for (op in operands) {
            val trimmed = op.trim()
            if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
                val str = unescapeString(trimmed.substring(1, trimmed.length - 1))
                str.forEach { out.add(it.code.toByte()) }
                if (directive in setOf(".ASCIZ", ".STRING")) out.add(0)
            } else {
                val num = parseNumber(trimmed)
                if (num == null) {
                    diagnostics.add(DiagnosticMessage(lineNum, 1, DiagnosticSeverity.ERROR, "Dato inválido en $directive: $trimmed"))
                } else {
                    val width = when (directive) {
                        "DW" -> 2
                        "DD", ".WORD" -> 4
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

    private fun unescapeString(raw: String): String =
        raw.replace("\\n", "\n").replace("\\t", "\t").replace("\\0", "\u0000")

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
        val up = token.uppercase()
        return when (arch) {
            CpuArchitecture.X86_64 -> up in setOf("RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP", "R8", "R9", "R10", "R11", "R12", "R13", "R14", "R15", "EAX", "EBX", "ECX", "EDX", "AL", "BL", "CL", "DL")
            CpuArchitecture.ARM64 -> up in setOf("X0", "X1", "X2", "X3", "X4", "X5", "X6", "X7", "X8", "X9", "X10", "X11", "X12", "SP", "LR", "XZR", "W0", "W1", "W2", "W8")
            CpuArchitecture.RISCV64 -> up in setOf("ZERO", "RA", "SP", "GP", "TP", "T0", "T1", "T2", "T3", "T4", "T5", "T6", "S0", "S1", "S2", "S3", "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7")
            CpuArchitecture.MOS6502 -> up in setOf("A", "X", "Y", "SP")
        }
    }

    companion object {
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
                    clean.startsWith("0b", ignoreCase = true) -> clean.substring(2).toLong(2)
                    clean.endsWith("h", ignoreCase = true) && clean.first().isDigit() -> clean.dropLast(1).toLong(16)
                    else -> clean.toLong(10)
                }
            } catch (_: NumberFormatException) {
                null
            }
        }
    }
}
