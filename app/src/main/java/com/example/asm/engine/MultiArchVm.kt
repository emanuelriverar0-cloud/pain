package com.example.asm.engine

import com.example.asm.model.BiosVideoState
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.CpuFlags
import com.example.asm.model.MemoryWriteEvent
import com.example.asm.model.VmState

class MultiArchVm {

    companion object {
        const val RAM_SIZE = 65536 // 64 KB addressable memory space
    }

    fun createInitialState(program: CompiledProgram): VmState {
        val arch = program.architecture
        val memBase = if (arch == CpuArchitecture.MOS6502) 0x0000L else 0x00400000L
        val stackBase = if (arch == CpuArchitecture.MOS6502) 0x01FFL else memBase + 0xF000L
        val memory = ByteArray(RAM_SIZE)

        // Load .text bytes
        val codeOffset = (program.codeBaseAddress - memBase).toInt().coerceIn(0, RAM_SIZE - 1)
        program.codeBytes.forEachIndexed { i, b ->
            if (codeOffset + i < RAM_SIZE) memory[codeOffset + i] = b
        }

        // Load .data bytes
        val dataOffset = (program.dataBaseAddress - memBase).toInt().coerceIn(0, RAM_SIZE - 1)
        program.dataBytes.forEachIndexed { i, b ->
            if (dataOffset + i < RAM_SIZE) memory[dataOffset + i] = b
        }

        val regs = LinkedHashMap<String, Long>()
        arch.registers.forEach { regs[it.uppercase()] = 0L }
        when (arch) {
            CpuArchitecture.X86_64 -> {
                regs["RSP"] = stackBase
                regs["RBP"] = stackBase
            }
            CpuArchitecture.ARM64 -> regs["SP"] = stackBase
            CpuArchitecture.RISCV64 -> regs["SP"] = stackBase
            CpuArchitecture.MOS6502 -> regs["SP"] = 0xFFL
        }

        val entryLine = program.addressToLineMap[program.entryAddress]
        return VmState(
            architecture = arch,
            registers = regs,
            pc = program.entryAddress,
            sp = regs["RSP"] ?: regs["SP"] ?: stackBase,
            flags = CpuFlags(),
            memory = memory,
            memoryBase = memBase,
            codeBase = program.codeBaseAddress,
            dataBase = program.dataBaseAddress,
            stackBase = stackBase,
            consoleOutput = "",
            cycleCount = 0L,
            halted = false,
            exitCode = null,
            lastError = null,
            changedRegisters = emptySet(),
            lastMemoryWrites = emptyList(),
            currentLine = entryLine,
            callStack = listOf("_start")
        )
    }

    fun step(state: VmState, program: CompiledProgram): VmState {
        if (state.halted) return state
        val instr = program.instructions[state.pc] ?: return state.copy(
            halted = true,
            exitCode = state.exitCode ?: 0,
            currentLine = null
        )

        val regs = state.registers.toMutableMap()
        val segRegs = state.segmentRegisters.toMutableMap()
        val mem = state.memory.copyOf()
        val writes = mutableListOf<MemoryWriteEvent>()
        var flags = state.flags
        var biosVideo = state.biosVideo
        var cr0 = state.cr0
        var stdinQueue = state.stdinQueue
        var awaitingInput = false
        var inputPromptReason: String? = null
        var nextPc = state.pc + instr.byteLength
        var halted = false
        var exitCode: Int? = state.exitCode
        var lastError: String? = null
        val out = StringBuilder(state.consoleOutput)
        val callStack = state.callStack.toMutableList()
        val nextCycle = state.cycleCount + 1L

        fun mirrorToVram(addr: Long, b: Byte) {
            if (addr in 0xB8000L until (0xB8000L + 80L * 25L * 2L)) {
                val rel = (addr - 0xB8000L).toInt()
                if ((rel and 1) == 0) {
                    val cell = rel / 2
                    val row = cell / 80
                    val col = cell % 80
                    val ch = (b.toInt() and 0xFF).toChar()
                    biosVideo = biosVideo.copy(
                        modeConfigured = true,
                        textRows = writeBiosTextCells(biosVideo.textRows, row, col, ch, 1),
                        lastFunction = "VRAM 0xB8000 ($row,$col)"
                    )
                }
                writes.add(MemoryWriteEvent(addr, 1, nextCycle))
            } else if (addr in 0xA0000L until (0xA0000L + 320L * 200L)) {
                val offset = (addr - 0xA0000L).toInt()
                val color = b.toInt() and 0xFF
                biosVideo = biosVideo.copy(
                    mode = 0x13,
                    modeConfigured = true,
                    pixels13h = biosVideo.pixels13h + (offset to color),
                    lastFunction = "VRAM 0xA0000 (${offset % 320},${offset / 320})"
                )
                writes.add(MemoryWriteEvent(addr, 1, nextCycle))
            }
        }

        fun writeByte(addr: Long, b: Byte) {
            mirrorToVram(addr, b)
            val idx = (addr - state.memoryBase).toInt()
            if (idx in mem.indices) {
                mem[idx] = b
                writes.add(MemoryWriteEvent(addr, 1, nextCycle))
            }
        }

        fun readByte(addr: Long): Byte {
            if (addr in 0xA0000L until (0xA0000L + 320L * 200L)) {
                val offset = (addr - 0xA0000L).toInt()
                return (biosVideo.pixels13h[offset] ?: 0).toByte()
            }
            val idx = (addr - state.memoryBase).toInt()
            return if (idx in mem.indices) mem[idx] else 0
        }

        fun writeWord16(addr: Long, value: Long) {
            if (addr in 0xA0000L..0xB9000L) {
                mirrorToVram(addr, (value and 0xFF).toByte())
                mirrorToVram(addr + 1, ((value shr 8) and 0xFF).toByte())
            }
            val idx = (addr - state.memoryBase).toInt()
            if (idx >= 0 && idx + 2 <= mem.size) {
                for (i in 0 until 2) {
                    mem[idx + i] = ((value shr (i * 8)) and 0xFF).toByte()
                }
                writes.add(MemoryWriteEvent(addr, 2, nextCycle))
            }
        }

        fun readWord16(addr: Long): Long {
            val idx = (addr - state.memoryBase).toInt()
            if (idx < 0 || idx + 2 > mem.size) return 0L
            var v = 0L
            for (i in 0 until 2) {
                v = v or ((mem[idx + i].toLong() and 0xFFL) shl (i * 8))
            }
            return v
        }

        fun writeWord32(addr: Long, value: Long) {
            if (addr in 0xA0000L..0xB9000L) {
                for (i in 0 until 4) mirrorToVram(addr + i, ((value shr (i * 8)) and 0xFF).toByte())
            }
            val idx = (addr - state.memoryBase).toInt()
            if (idx >= 0 && idx + 4 <= mem.size) {
                for (i in 0 until 4) {
                    mem[idx + i] = ((value shr (i * 8)) and 0xFF).toByte()
                }
                writes.add(MemoryWriteEvent(addr, 4, nextCycle))
            }
        }

        fun readWord32(addr: Long): Long {
            val idx = (addr - state.memoryBase).toInt()
            if (idx < 0 || idx + 4 > mem.size) return 0L
            var v = 0L
            for (i in 0 until 4) {
                v = v or ((mem[idx + i].toLong() and 0xFFL) shl (i * 8))
            }
            return v
        }

        fun writeWord64(addr: Long, value: Long) {
            val idx = (addr - state.memoryBase).toInt()
            if (idx >= 0 && idx + 8 <= mem.size) {
                for (i in 0 until 8) {
                    mem[idx + i] = ((value shr (i * 8)) and 0xFF).toByte()
                }
                writes.add(MemoryWriteEvent(addr, 8, nextCycle))
            }
        }

        fun readWord64(addr: Long): Long {
            val idx = (addr - state.memoryBase).toInt()
            if (idx < 0 || idx + 8 > mem.size) return 0L
            var v = 0L
            for (i in 0 until 8) {
                v = v or ((mem[idx + i].toLong() and 0xFFL) shl (i * 8))
            }
            return v
        }

        fun readString(addr: Long, maxLen: Int? = null): String {
            val sb = StringBuilder()
            val startIdx = (addr - state.memoryBase).toInt()
            if (startIdx !in mem.indices) return ""
            val limit = maxLen ?: 512
            for (i in 0 until limit) {
                if (startIdx + i >= mem.size) break
                val b = mem[startIdx + i]
                if (maxLen == null && b == 0.toByte()) break
                sb.append((b.toInt() and 0xFF).toChar())
            }
            return sb.toString()
        }

        fun segVal(name: String): Long = segRegs[name.trim().uppercase()] ?: 0L

        fun regVal(name: String): Long {
            val up = name.trim().uppercase()
            if (up == "CR0") return cr0
            if (up in setOf("CS", "DS", "ES", "SS")) return segVal(up)
            val key = normalizeReg(up, state.architecture)
            if (key == "ZERO" || key == "XZR") return 0L
            val full = regs[key] ?: 0L
            if (state.architecture == CpuArchitecture.X86_64) {
                return when {
                    up in setOf("AH", "BH", "CH", "DH") -> (full shr 8) and 0xFFL
                    up in setOf("AL", "BL", "CL", "DL", "SIL", "DIL", "BPL", "SPL") ||
                        (up.startsWith("R") && up.endsWith("B") && up.drop(1).dropLast(1).toIntOrNull() != null) ->
                        full and 0xFFL
                    up in setOf("AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP") ||
                        (up.startsWith("R") && up.endsWith("W") && up.drop(1).dropLast(1).toIntOrNull() != null) ->
                        full and 0xFFFFL
                    up in setOf("EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP") ||
                        (up.startsWith("R") && up.endsWith("D") && up.drop(1).dropLast(1).toIntOrNull() != null) ->
                        full and 0xFFFF_FFFFL
                    else -> full
                }
            }
            if (state.architecture == CpuArchitecture.ARM64 && (up == "WSP" || (up.startsWith("W") && up.drop(1).toIntOrNull() != null))) {
                return full and 0xFFFF_FFFFL
            }
            return full
        }

        fun setReg(name: String, v: Long) {
            val up = name.trim().uppercase()
            if (up == "CR0") {
                cr0 = v
                biosVideo = biosVideo.copy(
                    realModeActive = (v and 1L) == 0L,
                    lastFunction = if ((v and 1L) != 0L) "CR0.PE=1 (Modo Protegido)" else "CR0.PE=0 (Modo Real)"
                )
                return
            }
            if (up in setOf("CS", "DS", "ES", "SS")) {
                segRegs[up] = v and 0xFFFFL
                return
            }
            val key = normalizeReg(up, state.architecture)
            if (key == "ZERO" || key == "XZR") return
            if (state.architecture == CpuArchitecture.MOS6502) {
                regs[key] = v and 0xFFL
                return
            }
            if (state.architecture == CpuArchitecture.X86_64) {
                val old = regs[key] ?: 0L
                regs[key] = when {
                    up in setOf("AH", "BH", "CH", "DH") -> (old and 0xFF00L.inv()) or ((v and 0xFFL) shl 8)
                    up in setOf("AL", "BL", "CL", "DL", "SIL", "DIL", "BPL", "SPL") ||
                        (up.startsWith("R") && up.endsWith("B") && up.drop(1).dropLast(1).toIntOrNull() != null) ->
                        (old and 0xFFL.inv()) or (v and 0xFFL)
                    up in setOf("AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP") ||
                        (up.startsWith("R") && up.endsWith("W") && up.drop(1).dropLast(1).toIntOrNull() != null) ->
                        (old and 0xFFFFL.inv()) or (v and 0xFFFFL)
                    up in setOf("EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP") ||
                        (up.startsWith("R") && up.endsWith("D") && up.drop(1).dropLast(1).toIntOrNull() != null) ->
                        v and 0xFFFF_FFFFL
                    else -> v
                }
                return
            }
            if (state.architecture == CpuArchitecture.ARM64 && (up == "WSP" || (up.startsWith("W") && up.drop(1).toIntOrNull() != null))) {
                regs[key] = v and 0xFFFF_FFFFL
                return
            }
            regs[key] = v
        }

        fun symAddr(name: String): Long? {
            val clean = name.trim().let { if (':' in it) it.substringAfter(':').trim() else it }
            return MultiArchAssembler.lookupSymbol(program.symbolTable, clean)
        }

        fun evalExpr(token: String): Long {
            val rawClean = token.trim().removePrefix("#")
            val sizeMatch = Regex("^(BYTE|WORD|DWORD|QWORD)\\s+(?:PTR\\s+)?(.*)$", RegexOption.IGNORE_CASE)
                .matchEntire(rawClean)
            val widthHint = sizeMatch?.groupValues?.get(1)?.uppercase()
            val clean = (sizeMatch?.groupValues?.get(2) ?: rawClean).replace("PTR ", "", ignoreCase = true).trim()

            symAddr(clean)?.let { return it }
            MultiArchAssembler.parseNumber(clean)?.let { return it }
            if (isRegName(clean, state.architecture)) return regVal(clean)
            if (clean.startsWith("[") && clean.endsWith("]")) {
                val inner = clean.substring(1, clean.length - 1).trim()
                val addr = resolveMemAddress(inner, ::regVal, ::segVal, program.symbolTable)
                return when (widthHint) {
                    "BYTE" -> readByte(addr).toLong() and 0xFFL
                    "WORD" -> readWord16(addr)
                    "DWORD" -> readWord32(addr)
                    else -> readWord64(addr)
                }
            }
            return 0L
        }

        fun writeMemOperand(rawDst: String, value: Long) {
            val sizeMatch = Regex("^(BYTE|WORD|DWORD|QWORD)\\s+(?:PTR\\s+)?(.*)$", RegexOption.IGNORE_CASE)
                .matchEntire(rawDst.trim())
            val widthHint = sizeMatch?.groupValues?.get(1)?.uppercase()
            val clean = (sizeMatch?.groupValues?.get(2) ?: rawDst).replace("PTR ", "", ignoreCase = true).trim()
            val inner = clean.removeSurrounding("[", "]")
            val addr = resolveMemAddress(inner, ::regVal, ::segVal, program.symbolTable)
            when (widthHint) {
                "BYTE" -> writeByte(addr, (value and 0xFFL).toByte())
                "WORD" -> writeWord16(addr, value)
                "DWORD" -> writeWord32(addr, value)
                else -> writeWord64(addr, value)
            }
        }

        fun isMemOperand(op: String): Boolean {
            val stripped = MultiArchAssembler.stripSizePrefix(op)
            return stripped.startsWith("[") && stripped.endsWith("]")
        }

        fun readOrReg(op: String): Long = evalExpr(op)
        fun writeOrReg(op: String, v: Long) {
            if (isMemOperand(op)) writeMemOperand(op, v) else setReg(op, v)
        }

        fun updateFlags(res: Long, is8Bit: Boolean = false) {
            val masked = if (is8Bit) res and 0xFF else res
            val signBit = if (is8Bit) (masked and 0x80L) != 0L else masked < 0L
            flags = flags.copy(zero = masked == 0L, negative = signBit)
        }

        try {
            when (state.architecture) {
                CpuArchitecture.X86_64 -> {
                    val ops = instr.operands
                    when (instr.mnemonic) {
                        "MOV", "MOVZX", "MOVSX", "MOVSXD" -> {
                            val v = evalExpr(ops[1])
                            writeOrReg(ops[0], v)
                        }
                        "XCHG" -> {
                            val a = readOrReg(ops[0])
                            val b = readOrReg(ops[1])
                            writeOrReg(ops[0], b)
                            writeOrReg(ops[1], a)
                        }
                        "LEA" -> {
                            val inner = MultiArchAssembler.stripSizePrefix(ops[1]).removeSurrounding("[", "]")
                            val addr = resolveMemAddress(inner, ::regVal, ::segVal, program.symbolTable)
                            setReg(ops[0], addr)
                        }
                        "ADD" -> {
                            val a = readOrReg(ops[0])
                            val b = evalExpr(ops[1])
                            val r = a + b
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "SUB" -> {
                            val a = readOrReg(ops[0])
                            val b = evalExpr(ops[1])
                            val r = a - b
                            writeOrReg(ops[0], r)
                            val signedOverflow = ((a xor b) < 0L) && ((a xor r) < 0L)
                            flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = a.toULong() < b.toULong(), overflow = signedOverflow)
                        }
                        "MUL" -> {
                            val r = regVal("RAX") * evalExpr(ops[0])
                            setReg("RAX", r)
                            updateFlags(r)
                        }
                        "IMUL" -> {
                            val r = if (ops.size >= 3) {
                                evalExpr(ops[1]) * evalExpr(ops[2])
                            } else if (ops.size == 2) {
                                evalExpr(ops[0]) * evalExpr(ops[1])
                            } else {
                                regVal("RAX") * evalExpr(ops[0])
                            }
                            setReg(if (ops.size >= 2) ops[0] else "RAX", r)
                            updateFlags(r)
                        }
                        "DIV", "IDIV" -> {
                            val divisor = evalExpr(ops[0])
                            if (divisor == 0L) {
                                halted = true
                                lastError = "División por cero en línea ${instr.lineNumber}."
                            } else {
                                val dividend = regVal("RAX")
                                setReg("RAX", dividend / divisor)
                                setReg("RDX", dividend % divisor)
                            }
                        }
                        "INC" -> {
                            val r = readOrReg(ops[0]) + 1L
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "DEC" -> {
                            val r = readOrReg(ops[0]) - 1L
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "NEG" -> {
                            val r = -readOrReg(ops[0])
                            writeOrReg(ops[0], r)
                            flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = r != 0L, overflow = false)
                        }
                        "AND" -> {
                            val r = readOrReg(ops[0]) and evalExpr(ops[1])
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "OR" -> {
                            val r = readOrReg(ops[0]) or evalExpr(ops[1])
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "XOR" -> {
                            val r = readOrReg(ops[0]) xor evalExpr(ops[1])
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "NOT" -> writeOrReg(ops[0], readOrReg(ops[0]).inv())
                        "SHL", "SAL" -> {
                            val r = readOrReg(ops[0]) shl (evalExpr(ops[1]).toInt() and 63)
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "SHR" -> {
                            val r = readOrReg(ops[0]) ushr (evalExpr(ops[1]).toInt() and 63)
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "SAR" -> {
                            val r = readOrReg(ops[0]) shr (evalExpr(ops[1]).toInt() and 63)
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "ROL" -> {
                            val amt = evalExpr(ops[1]).toInt() and 63
                            val v = readOrReg(ops[0])
                            val r = (v shl amt) or (v ushr (64 - amt))
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "ROR" -> {
                            val amt = evalExpr(ops[1]).toInt() and 63
                            val v = readOrReg(ops[0])
                            val r = (v ushr amt) or (v shl (64 - amt))
                            writeOrReg(ops[0], r)
                            updateFlags(r)
                        }
                        "BSWAP" -> {
                            writeOrReg(ops[0], java.lang.Long.reverseBytes(readOrReg(ops[0])))
                        }
                        "CMP" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            val diff = a - b
                            val signedOverflow = ((a xor b) < 0L) && ((a xor diff) < 0L)
                            flags = CpuFlags(zero = diff == 0L, negative = diff < 0L, carry = a.toULong() < b.toULong(), overflow = signedOverflow)
                        }
                        "TEST" -> {
                            val r = evalExpr(ops[0]) and evalExpr(ops[1])
                            updateFlags(r)
                        }
                        "PUSH" -> {
                            val newSp = regVal("RSP") - 8L
                            setReg("RSP", newSp)
                            writeWord64(newSp, evalExpr(ops[0]))
                        }
                        "POP" -> {
                            val sp = regVal("RSP")
                            writeOrReg(ops[0], readWord64(sp))
                            setReg("RSP", sp + 8L)
                        }
                        "JMP" -> nextPc = symAddr(ops[0]) ?: nextPc
                        "JE", "JZ" -> if (flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "JNE", "JNZ" -> if (!flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "JL", "JNGE" -> if (flags.negative != flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "JG", "JNLE" -> if (!flags.zero && flags.negative == flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "JLE", "JNG" -> if (flags.zero || flags.negative != flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "JGE", "JNL" -> if (flags.negative == flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "JA", "JNBE" -> if (!flags.carry && !flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "JAE", "JNB", "JNC" -> if (!flags.carry) nextPc = symAddr(ops[0]) ?: nextPc
                        "JB", "JNAE", "JC" -> if (flags.carry) nextPc = symAddr(ops[0]) ?: nextPc
                        "JBE", "JNA" -> if (flags.carry || flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "JS" -> if (flags.negative) nextPc = symAddr(ops[0]) ?: nextPc
                        "JNS" -> if (!flags.negative) nextPc = symAddr(ops[0]) ?: nextPc
                        "JO" -> if (flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "JNO" -> if (!flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "LOOP" -> {
                            val nextC = regVal("RCX") - 1L
                            setReg("RCX", nextC)
                            if (nextC != 0L) nextPc = symAddr(ops[0]) ?: nextPc
                        }
                        "LOOPE", "LOOPZ" -> {
                            val nextC = regVal("RCX") - 1L
                            setReg("RCX", nextC)
                            if (nextC != 0L && flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        }
                        "LOOPNE", "LOOPNZ" -> {
                            val nextC = regVal("RCX") - 1L
                            setReg("RCX", nextC)
                            if (nextC != 0L && !flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        }
                        "CALL" -> {
                            val newSp = regVal("RSP") - 8L
                            setReg("RSP", newSp)
                            writeWord64(newSp, nextPc)
                            val targetName = ops[0]
                            callStack.add(targetName)
                            nextPc = symAddr(targetName) ?: nextPc
                        }
                        "RET" -> {
                            val sp = regVal("RSP")
                            val retAddr = readWord64(sp)
                            setReg("RSP", sp + 8L)
                            if (retAddr == 0L && callStack.size <= 1) {
                                halted = true
                                exitCode = regVal("RAX").toInt()
                            } else {
                                nextPc = retAddr
                                if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                            }
                        }
                        "ENTER" -> {
                            val newSp = regVal("RSP") - 8L
                            setReg("RSP", newSp)
                            writeWord64(newSp, regVal("RBP"))
                            setReg("RBP", newSp)
                            val alloc = ops.firstOrNull()?.let { evalExpr(it) } ?: 0L
                            setReg("RSP", newSp - alloc)
                        }
                        "LEAVE" -> {
                            val bp = regVal("RBP")
                            setReg("RSP", bp)
                            setReg("RBP", readWord64(bp))
                            setReg("RSP", bp + 8L)
                        }
                        "CDQ", "CQO" -> {
                            setReg("RDX", if (regVal("RAX") < 0L) -1L else 0L)
                        }
                        "SYSCALL" -> {
                            when (regVal("RAX")) {
                                0L -> {
                                    val ptr = regVal("RSI")
                                    val maxLen = regVal("RDX").toInt().coerceIn(1, 512)
                                    if (stdinQueue.isEmpty()) {
                                        nextPc = state.pc
                                        awaitingInput = true
                                        inputPromptReason = "sys_read (STDIN) esperando entrada ($maxLen B max)"
                                    } else {
                                        val take = stdinQueue.take(maxLen)
                                        stdinQueue = stdinQueue.drop(take.length)
                                        take.forEachIndexed { i, ch ->
                                            writeByte(ptr + i, ch.code.toByte())
                                        }
                                        setReg("RAX", take.length.toLong())
                                    }
                                }
                                1L -> {
                                    val ptr = regVal("RSI")
                                    val len = regVal("RDX").toInt().coerceIn(0, 512)
                                    out.append(readString(ptr, if (len > 0) len else null))
                                }
                                10L -> out.append("${regVal("RDI")}\n")
                                11L -> out.append((regVal("RDI").toInt() and 0xFF).toChar())
                                60L -> {
                                    halted = true
                                    exitCode = regVal("RDI").toInt()
                                }
                            }
                        }
                        "INT" -> {
                            val intNum = ops.firstOrNull()?.let { MultiArchAssembler.parseNumber(it) } ?: 0x80L
                            if (intNum == 0x80L) {
                                when (regVal("RAX")) {
                                    3L -> {
                                        val ptr = regVal("RCX")
                                        val maxLen = regVal("RDX").toInt().coerceIn(1, 512)
                                        if (stdinQueue.isEmpty()) {
                                            nextPc = state.pc
                                            awaitingInput = true
                                            inputPromptReason = "int 0x80 sys_read esperando STDIN"
                                        } else {
                                            val take = stdinQueue.take(maxLen)
                                            stdinQueue = stdinQueue.drop(take.length)
                                            take.forEachIndexed { i, ch -> writeByte(ptr + i, ch.code.toByte()) }
                                            setReg("RAX", take.length.toLong())
                                        }
                                    }
                                    4L -> {
                                        val ds = segVal("DS")
                                        val rawPtr = regVal("RCX")
                                        val ptr = if (ds != 0L) ((ds and 0xFFFFL) shl 4) + (rawPtr and 0xFFFFL)
                                        else if (state.memoryBase == 0x00400000L && rawPtr in 1L..0xFFFFL) state.memoryBase + rawPtr
                                        else rawPtr
                                        val len = regVal("RDX").toInt().coerceIn(0, 512)
                                        out.append(readString(ptr, if (len > 0) len else null))
                                    }
                                    10L -> out.append("${regVal("RBX")}\n")
                                    1L -> {
                                        halted = true
                                        exitCode = regVal("RBX").toInt()
                                    }
                                }
                            } else if (intNum == 0x21L) {
                                val ah = (regVal("RAX") shr 8) and 0xFFL
                                fun dosPtr(): Long {
                                    val ds = segVal("DS")
                                    val raw = regVal("RDX")
                                    return when {
                                        ds != 0L -> ((ds and 0xFFFFL) shl 4) + (raw and 0xFFFFL)
                                        state.memoryBase == 0x00400000L && raw in 1L..0xFFFFL -> state.memoryBase + raw
                                        else -> raw
                                    }
                                }
                                when (ah) {
                                    0x01L -> {
                                        if (stdinQueue.isEmpty()) {
                                            nextPc = state.pc
                                            awaitingInput = true
                                            inputPromptReason = "DOS int 21h AH=01h esperando tecla"
                                        } else {
                                            val ch = stdinQueue.first()
                                            stdinQueue = stdinQueue.drop(1)
                                            setReg("AL", ch.code.toLong() and 0xFFL)
                                            out.append(ch)
                                        }
                                    }
                                    0x0AL -> {
                                        val bufAddr = dosPtr()
                                        val lineBreakIdx = stdinQueue.indexOf('\n')
                                        if (stdinQueue.isEmpty() && lineBreakIdx < 0) {
                                            nextPc = state.pc
                                            awaitingInput = true
                                            inputPromptReason = "DOS int 21h AH=0Ah esperando línea de texto"
                                        } else {
                                            val maxAllowed = (readByte(bufAddr).toInt() and 0xFF).let { if (it <= 0) 64 else it }
                                            val line = if (lineBreakIdx >= 0) {
                                                val s = stdinQueue.substring(0, lineBreakIdx)
                                                stdinQueue = stdinQueue.substring(lineBreakIdx + 1)
                                                s
                                            } else {
                                                val s = stdinQueue
                                                stdinQueue = ""
                                                s
                                            }.take((maxAllowed - 1).coerceAtLeast(0))
                                            writeByte(bufAddr + 1, line.length.toByte())
                                            line.forEachIndexed { idx, c -> writeByte(bufAddr + 2 + idx, c.code.toByte()) }
                                            writeByte(bufAddr + 2 + line.length, 0x0D.toByte())
                                        }
                                    }
                                    0x09L -> {
                                        val str = readString(dosPtr(), 512)
                                        out.append(str.substringBefore('$'))
                                    }
                                    0x02L -> {
                                        out.append((regVal("RDX").toInt() and 0xFF).toChar())
                                    }
                                    0x4CL -> {
                                        halted = true
                                        exitCode = (regVal("RAX") and 0xFF).toInt()
                                    }
                                }
                            } else if (intNum == 0x16L) {
                                if (!biosVideo.realModeActive) {
                                    halted = true
                                    lastError = "Modo Protegido activo (CR0.PE=1): int 16h bloqueada."
                                } else {
                                    val ah = (regVal("RAX") shr 8) and 0xFFL
                                    when (ah) {
                                        0x00L -> {
                                            if (stdinQueue.isEmpty()) {
                                                nextPc = state.pc
                                                awaitingInput = true
                                                inputPromptReason = "BIOS int 16h AH=00h esperando pulsación de tecla"
                                            } else {
                                                val ch = stdinQueue.first()
                                                stdinQueue = stdinQueue.drop(1)
                                                setReg("AL", ch.code.toLong() and 0xFFL)
                                                setReg("AH", ch.code.toLong() and 0xFFL)
                                            }
                                        }
                                        0x01L -> {
                                            if (stdinQueue.isEmpty()) {
                                                flags = flags.copy(zero = true)
                                            } else {
                                                val ch = stdinQueue.first()
                                                setReg("AL", ch.code.toLong() and 0xFFL)
                                                setReg("AH", ch.code.toLong() and 0xFFL)
                                                flags = flags.copy(zero = false)
                                            }
                                        }
                                    }
                                }
                            } else if (intNum == 0x1AL) {
                                val ah = (regVal("RAX") shr 8) and 0xFFL
                                if (ah == 0x00L) {
                                    val ticks = nextCycle and 0xFFFF_FFFFL
                                    setReg("CX", (ticks shr 16) and 0xFFFFL)
                                    setReg("DX", ticks and 0xFFFFL)
                                    setReg("AL", 0L)
                                }
                            } else if (intNum == 0x10L) {
                                if (!biosVideo.realModeActive) {
                                    halted = true
                                    lastError = "Modo Protegido activo (CR0.PE=1): int 10h de BIOS bloqueada sin V86 o VESA/VBE."
                                } else {
                                    val ah = (regVal("RAX") shr 8) and 0xFFL
                                    val al = regVal("RAX") and 0xFFL
                                    when (ah) {
                                        0x00L -> {
                                            val mode = al.toInt() and 0xFF
                                            biosVideo = biosVideo.copy(
                                                mode = mode,
                                                modeConfigured = true,
                                                cursorRow = 0,
                                                cursorCol = 0,
                                                textRows = emptyList(),
                                                pixels13h = emptyMap(),
                                                lastFunction = "AH=00h · Modo %02Xh".format(mode)
                                            )
                                        }
                                        0x01L -> {
                                            val ch = (regVal("RCX") shr 8) and 0xFFL
                                            biosVideo = biosVideo.copy(
                                                modeConfigured = true,
                                                cursorVisible = (ch and 0x20L) == 0L,
                                                lastFunction = "AH=01h · Cursor"
                                            )
                                        }
                                        0x02L -> {
                                            val row = ((regVal("RDX") shr 8) and 0xFFL).toInt().coerceIn(0, 24)
                                            val col = (regVal("RDX") and 0xFFL).toInt().coerceIn(0, 79)
                                            biosVideo = biosVideo.copy(
                                                modeConfigured = true,
                                                cursorRow = row,
                                                cursorCol = col,
                                                lastFunction = "AH=02h · Cursor ($row,$col)"
                                            )
                                        }
                                        0x03L -> {
                                            setReg("DH", biosVideo.cursorRow.toLong())
                                            setReg("DL", biosVideo.cursorCol.toLong())
                                            biosVideo = biosVideo.copy(
                                                modeConfigured = true,
                                                lastFunction = "AH=03h · Pos (${biosVideo.cursorRow},${biosVideo.cursorCol})"
                                            )
                                        }
                                        0x06L, 0x07L -> {
                                            if (al == 0L) {
                                                biosVideo = biosVideo.copy(
                                                    modeConfigured = true,
                                                    cursorRow = 0,
                                                    cursorCol = 0,
                                                    textRows = emptyList(),
                                                    pixels13h = emptyMap(),
                                                    lastFunction = "AH=%02Xh · Limpiar".format(ah.toInt())
                                                )
                                            } else {
                                                biosVideo = biosVideo.copy(
                                                    modeConfigured = true,
                                                    lastFunction = "AH=%02Xh · Desplazar".format(ah.toInt())
                                                )
                                            }
                                        }
                                        0x09L, 0x0AL -> {
                                            val ch = (al.toInt() and 0xFF).toChar()
                                            val count = (regVal("RCX") and 0xFFFFL).toInt().coerceIn(1, 80)
                                            val updatedRows = writeBiosTextCells(
                                                rows = biosVideo.textRows,
                                                row = biosVideo.cursorRow,
                                                col = biosVideo.cursorCol,
                                                ch = ch,
                                                repeatCount = count
                                            )
                                            biosVideo = biosVideo.copy(
                                                modeConfigured = true,
                                                textRows = updatedRows,
                                                lastFunction = "AH=%02Xh · '$ch' x$count".format(ah.toInt())
                                            )
                                        }
                                        0x0CL -> {
                                            val x = (regVal("RCX") and 0xFFFFL).toInt()
                                            val y = (regVal("RDX") and 0xFFFFL).toInt()
                                            val color = (al and 0xFFL).toInt()
                                            val nextPixels = if (x in 0 until 320 && y in 0 until 200) {
                                                biosVideo.pixels13h + ((y * 320 + x) to color)
                                            } else biosVideo.pixels13h
                                            biosVideo = biosVideo.copy(
                                                mode = if (biosVideo.modeConfigured) biosVideo.mode else 0x13,
                                                modeConfigured = true,
                                                pixels13h = nextPixels,
                                                lastFunction = "AH=0Ch · Pixel ($x,$y)=$color"
                                            )
                                        }
                                        0x0EL -> {
                                            val ch = (al.toInt() and 0xFF).toChar()
                                            out.append(ch)
                                            var r = biosVideo.cursorRow
                                            var c = biosVideo.cursorCol
                                            var rows = biosVideo.textRows
                                            when (ch) {
                                                '\r' -> c = 0
                                                '\n' -> {
                                                    c = 0
                                                    r = (r + 1).coerceAtMost(24)
                                                }
                                                else -> {
                                                    rows = writeBiosTextCells(rows, r, c, ch, 1)
                                                    c++
                                                    if (c >= 80) {
                                                        c = 0
                                                        r = (r + 1).coerceAtMost(24)
                                                    }
                                                }
                                            }
                                            biosVideo = biosVideo.copy(
                                                modeConfigured = true,
                                                cursorRow = r,
                                                cursorCol = c,
                                                textRows = rows,
                                                lastFunction = "AH=0Eh · Teletype"
                                            )
                                        }
                                    }
                                }
                            } else if (intNum == 0x20L || intNum == 3L) {
                                halted = true
                                exitCode = 0
                            }
                        }
                        "HLT" -> {
                            halted = true
                            exitCode = regVal("RDI").toInt()
                        }
                        "CLD" -> flags = flags.copy(direction = false)
                        "STD" -> flags = flags.copy(direction = true)
                        "LODSB", "LODSW", "STOSB", "STOSW", "MOVSB", "MOVSW", "SCASB", "CMPSB",
                        "REP", "REPE", "REPZ", "REPNE", "REPNZ" -> {
                            fun effSrc(): Long {
                                val ds = segVal("DS")
                                val raw = regVal("RSI")
                                return when {
                                    ds != 0L -> ((ds and 0xFFFFL) shl 4) + (raw and 0xFFFFL)
                                    state.memoryBase == 0x00400000L && raw in 1L..0xFFFFL -> state.memoryBase + raw
                                    else -> raw
                                }
                            }
                            fun effDst(): Long {
                                val es = segVal("ES")
                                val raw = regVal("RDI")
                                return when {
                                    es != 0L -> ((es and 0xFFFFL) shl 4) + (raw and 0xFFFFL)
                                    state.memoryBase == 0x00400000L && raw in 1L..0xFFFFL -> state.memoryBase + raw
                                    else -> raw
                                }
                            }
                            fun execStringUnit(opName: String) {
                                val dirSign = if (flags.direction) -1L else 1L
                                when (opName) {
                                    "LODSB" -> {
                                        setReg("AL", readByte(effSrc()).toLong() and 0xFFL)
                                        setReg("RSI", regVal("RSI") + dirSign)
                                    }
                                    "LODSW" -> {
                                        setReg("AX", readWord16(effSrc()))
                                        setReg("RSI", regVal("RSI") + dirSign * 2L)
                                    }
                                    "STOSB" -> {
                                        writeByte(effDst(), (regVal("AL") and 0xFFL).toByte())
                                        setReg("RDI", regVal("RDI") + dirSign)
                                    }
                                    "STOSW" -> {
                                        writeWord16(effDst(), regVal("AX") and 0xFFFFL)
                                        setReg("RDI", regVal("RDI") + dirSign * 2L)
                                    }
                                    "MOVSB" -> {
                                        writeByte(effDst(), readByte(effSrc()))
                                        setReg("RSI", regVal("RSI") + dirSign)
                                        setReg("RDI", regVal("RDI") + dirSign)
                                    }
                                    "MOVSW" -> {
                                        writeWord16(effDst(), readWord16(effSrc()))
                                        setReg("RSI", regVal("RSI") + dirSign * 2L)
                                        setReg("RDI", regVal("RDI") + dirSign * 2L)
                                    }
                                    "SCASB" -> {
                                        val a = regVal("AL") and 0xFFL
                                        val b = readByte(effDst()).toLong() and 0xFFL
                                        val d = a - b
                                        flags = flags.copy(zero = d == 0L, negative = (d and 0x80L) != 0L, carry = a < b)
                                        setReg("RDI", regVal("RDI") + dirSign)
                                    }
                                    "CMPSB" -> {
                                        val a = readByte(effSrc()).toLong() and 0xFFL
                                        val b = readByte(effDst()).toLong() and 0xFFL
                                        val d = a - b
                                        flags = flags.copy(zero = d == 0L, negative = (d and 0x80L) != 0L, carry = a < b)
                                        setReg("RSI", regVal("RSI") + dirSign)
                                        setReg("RDI", regVal("RDI") + dirSign)
                                    }
                                }
                            }

                            val m = instr.mnemonic
                            if (m.startsWith("REP")) {
                                val targetOp = ops.firstOrNull()?.uppercase().orEmpty()
                                var count = (regVal("RCX") and 0xFFFF_FFFFL).coerceAtMost(65_536L)
                                while (count > 0L) {
                                    execStringUnit(targetOp)
                                    count--
                                    setReg("RCX", count)
                                    if ((m == "REPE" || m == "REPZ") && !flags.zero) break
                                    if ((m == "REPNE" || m == "REPNZ") && flags.zero) break
                                }
                            } else {
                                execStringUnit(m)
                            }
                        }
                        "NOP", "CLI", "STI", "LGDT", "LIDT" -> Unit
                    }
                }

                CpuArchitecture.ARM64 -> {
                    val ops = instr.operands
                    when (instr.mnemonic) {
                        "MOV", "MOVZ" -> setReg(ops[0], evalExpr(ops[1]))
                        "MOVK" -> {
                            val prev = regVal(ops[0])
                            val imm = evalExpr(ops[1]) and 0xFFFFL
                            setReg(ops[0], (prev and 0xFFFFL.inv()) or imm)
                        }
                        "MOVN", "MVN" -> setReg(ops[0], evalExpr(ops[1]).inv())
                        "NEG", "NEGS" -> {
                            val r = -evalExpr(ops[1])
                            setReg(ops[0], r)
                            if (instr.mnemonic == "NEGS") updateFlags(r)
                        }
                        "ADR", "ADRP" -> setReg(ops[0], symAddr(ops[1]) ?: evalExpr(ops[1]))
                        "ADD", "ADDS" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            val rhs = evalExpr(ops.last())
                            val r = lhs + rhs
                            setReg(ops[0], r)
                            if (instr.mnemonic == "ADDS") updateFlags(r)
                        }
                        "SUB", "SUBS" -> {
                            val a = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            val b = evalExpr(ops.last())
                            val r = a - b
                            setReg(ops[0], r)
                            if (instr.mnemonic == "SUBS") {
                                flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = a.toULong() >= b.toULong(), overflow = false)
                            }
                        }
                        "MUL" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            val rhs = evalExpr(ops.last())
                            setReg(ops[0], lhs * rhs)
                        }
                        "UDIV", "SDIV" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            val d = evalExpr(ops.last())
                            setReg(ops[0], if (d != 0L) lhs / d else 0L)
                        }
                        "AND" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            setReg(ops[0], lhs and evalExpr(ops.last()))
                        }
                        "ORR" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            setReg(ops[0], lhs or evalExpr(ops.last()))
                        }
                        "EOR" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            setReg(ops[0], lhs xor evalExpr(ops.last()))
                        }
                        "LSL" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            setReg(ops[0], lhs shl (evalExpr(ops.last()).toInt() and 63))
                        }
                        "LSR" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            setReg(ops[0], lhs ushr (evalExpr(ops.last()).toInt() and 63))
                        }
                        "ASR" -> {
                            val lhs = if (ops.size >= 3) evalExpr(ops[1]) else regVal(ops[0])
                            setReg(ops[0], lhs shr (evalExpr(ops.last()).toInt() and 63))
                        }
                        "CMP" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            val r = a - b
                            flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = a.toULong() >= b.toULong(), overflow = false)
                        }
                        "CMN" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            updateFlags(a + b)
                        }
                        "TST" -> updateFlags(evalExpr(ops[0]) and evalExpr(ops[1]))
                        "LDR", "LDRB", "LDRH", "LDRSW", "LDUR" -> {
                            val resolved = resolveArmAddress(ops.drop(1), ::regVal, program.symbolTable)
                            if (resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                            val addr = resolved.effectiveAddr
                            val v = when (instr.mnemonic) {
                                "LDRB" -> readByte(addr).toLong() and 0xFFL
                                "LDRH" -> readWord16(addr)
                                "LDRSW" -> readWord32(addr).toInt().toLong()
                                else -> readWord64(addr)
                            }
                            setReg(ops[0], v)
                            if (!resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                        }
                        "STR", "STRB", "STRH", "STUR" -> {
                            val resolved = resolveArmAddress(ops.drop(1), ::regVal, program.symbolTable)
                            if (resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                            val addr = resolved.effectiveAddr
                            val v = evalExpr(ops[0])
                            when (instr.mnemonic) {
                                "STRB" -> writeByte(addr, v.toByte())
                                "STRH" -> writeWord16(addr, v)
                                else -> writeWord64(addr, v)
                            }
                            if (!resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                        }
                        "STP" -> {
                            val resolved = resolveArmAddress(ops.drop(2), ::regVal, program.symbolTable)
                            if (resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                            val baseAddr = resolved.effectiveAddr
                            writeWord64(baseAddr, evalExpr(ops[0]))
                            writeWord64(baseAddr + 8L, evalExpr(ops[1]))
                            if (!resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                        }
                        "LDP" -> {
                            val resolved = resolveArmAddress(ops.drop(2), ::regVal, program.symbolTable)
                            if (resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                            val baseAddr = resolved.effectiveAddr
                            setReg(ops[0], readWord64(baseAddr))
                            setReg(ops[1], readWord64(baseAddr + 8L))
                            if (!resolved.isPreIndex && resolved.writebackReg != null && resolved.writebackVal != null) {
                                setReg(resolved.writebackReg, resolved.writebackVal)
                            }
                        }
                        "B" -> nextPc = symAddr(ops[0]) ?: nextPc
                        "B.EQ", "BEQ" -> if (flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.NE", "BNE" -> if (!flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.LT", "BLT" -> if (flags.negative != flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.GT", "BGT" -> if (!flags.zero && flags.negative == flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.LE", "BLE" -> if (flags.zero || flags.negative != flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.GE", "BGE" -> if (flags.negative == flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.HS", "B.CS" -> if (flags.carry) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.LO", "B.CC" -> if (!flags.carry) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.HI" -> if (flags.carry && !flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "B.LS" -> if (!flags.carry || flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "CBZ" -> if (evalExpr(ops[0]) == 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "CBNZ" -> if (evalExpr(ops[0]) != 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "BL" -> {
                            setReg("LR", nextPc)
                            callStack.add(ops[0])
                            nextPc = symAddr(ops[0]) ?: nextPc
                        }
                        "BR" -> nextPc = regVal(ops[0])
                        "BLR" -> {
                            setReg("LR", nextPc)
                            nextPc = regVal(ops[0])
                        }
                        "RET" -> {
                            val lr = regVal("LR")
                            if (lr == 0L && callStack.size <= 1) {
                                halted = true
                                exitCode = regVal("X0").toInt()
                            } else {
                                nextPc = lr
                                if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                            }
                        }
                        "SVC" -> {
                            when (regVal("X8")) {
                                63L -> {
                                    val ptr = regVal("X1")
                                    val maxLen = regVal("X2").toInt().coerceIn(1, 512)
                                    if (stdinQueue.isEmpty()) {
                                        nextPc = state.pc
                                        awaitingInput = true
                                        inputPromptReason = "SVC read (X8=63) esperando STDIN"
                                    } else {
                                        val take = stdinQueue.take(maxLen)
                                        stdinQueue = stdinQueue.drop(take.length)
                                        take.forEachIndexed { i, ch -> writeByte(ptr + i, ch.code.toByte()) }
                                        setReg("X0", take.length.toLong())
                                    }
                                }
                                64L -> out.append(readString(regVal("X1"), regVal("X2").toInt().coerceIn(0, 512)))
                                100L -> out.append("${regVal("X0")}\n")
                                101L -> out.append((regVal("X0").toInt() and 0xFF).toChar())
                                93L -> {
                                    halted = true
                                    exitCode = regVal("X0").toInt()
                                }
                            }
                        }
                        "HLT" -> {
                            halted = true
                            exitCode = regVal("X0").toInt()
                        }
                        "NOP" -> Unit
                    }
                }

                CpuArchitecture.RISCV64 -> {
                    val ops = instr.operands
                    when (instr.mnemonic) {
                        "LI" -> setReg(ops[0], evalExpr(ops[1]))
                        "LA" -> setReg(ops[0], symAddr(ops[1]) ?: evalExpr(ops[1]))
                        "MV" -> setReg(ops[0], evalExpr(ops[1]))
                        "LUI" -> setReg(ops[0], evalExpr(ops[1]) shl 12)
                        "AUIPC" -> setReg(ops[0], state.pc + (evalExpr(ops[1]) shl 12))
                        "ADD", "ADDI" -> setReg(ops[0], evalExpr(ops[1]) + evalExpr(ops[2]))
                        "SUB", "SUBI" -> setReg(ops[0], evalExpr(ops[1]) - evalExpr(ops[2]))
                        "MUL" -> setReg(ops[0], evalExpr(ops[1]) * evalExpr(ops[2]))
                        "DIV", "DIVU" -> {
                            val d = evalExpr(ops[2])
                            setReg(ops[0], if (d != 0L) evalExpr(ops[1]) / d else -1L)
                        }
                        "REM", "REMU" -> {
                            val d = evalExpr(ops[2])
                            setReg(ops[0], if (d != 0L) evalExpr(ops[1]) % d else evalExpr(ops[1]))
                        }
                        "NEG" -> setReg(ops[0], -evalExpr(ops[1]))
                        "NOT" -> setReg(ops[0], evalExpr(ops[1]).inv())
                        "AND", "ANDI" -> setReg(ops[0], evalExpr(ops[1]) and evalExpr(ops[2]))
                        "OR", "ORI" -> setReg(ops[0], evalExpr(ops[1]) or evalExpr(ops[2]))
                        "XOR", "XORI" -> setReg(ops[0], evalExpr(ops[1]) xor evalExpr(ops[2]))
                        "SLL", "SLLI" -> setReg(ops[0], evalExpr(ops[1]) shl (evalExpr(ops[2]).toInt() and 63))
                        "SRL", "SRLI" -> setReg(ops[0], evalExpr(ops[1]) ushr (evalExpr(ops[2]).toInt() and 63))
                        "SRA", "SRAI" -> setReg(ops[0], evalExpr(ops[1]) shr (evalExpr(ops[2]).toInt() and 63))
                        "SLT", "SLTI" -> setReg(ops[0], if (evalExpr(ops[1]) < evalExpr(ops[2])) 1L else 0L)
                        "SLTU", "SLTIU" -> setReg(ops[0], if (evalExpr(ops[1]).toULong() < evalExpr(ops[2]).toULong()) 1L else 0L)
                        "SEQZ" -> setReg(ops[0], if (evalExpr(ops[1]) == 0L) 1L else 0L)
                        "SNEZ" -> setReg(ops[0], if (evalExpr(ops[1]) != 0L) 1L else 0L)
                        "LD", "LW", "LWU", "LH", "LHU", "LB", "LBU" -> {
                            val addr = symAddr(ops[1]) ?: resolveRiscvMem(ops[1], ::regVal)
                            val v = when (instr.mnemonic) {
                                "LD" -> readWord64(addr)
                                "LWU" -> readWord32(addr) and 0xFFFFFFFFL
                                "LW" -> readWord32(addr).toInt().toLong()
                                "LH" -> readWord16(addr).toShort().toLong()
                                "LHU" -> readWord16(addr) and 0xFFFFL
                                "LB" -> readByte(addr).toLong()
                                else -> readByte(addr).toLong() and 0xFFL
                            }
                            setReg(ops[0], v)
                        }
                        "SD", "SW", "SH", "SB" -> {
                            val addr = symAddr(ops[1]) ?: resolveRiscvMem(ops[1], ::regVal)
                            val v = evalExpr(ops[0])
                            when (instr.mnemonic) {
                                "SD" -> writeWord64(addr, v)
                                "SW" -> writeWord32(addr, v)
                                "SH" -> writeWord16(addr, v)
                                else -> writeByte(addr, v.toByte())
                            }
                        }
                        "J" -> nextPc = symAddr(ops[0]) ?: nextPc
                        "JR" -> nextPc = regVal(ops[0])
                        "JAL" -> {
                            val rd = if (ops.size >= 2) ops[0] else "RA"
                            val lbl = ops.last()
                            setReg(rd, nextPc)
                            callStack.add(lbl)
                            nextPc = symAddr(lbl) ?: nextPc
                        }
                        "JALR" -> {
                            val target = if (ops.size >= 2) regVal(ops[1]) else regVal(ops[0])
                            if (ops.size >= 2 && ops[0].uppercase() !in setOf("ZERO", "X0")) setReg(ops[0], nextPc)
                            nextPc = target
                            if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                        }
                        "RET" -> {
                            val ra = regVal("RA")
                            if (ra == 0L && callStack.size <= 1) {
                                halted = true
                                exitCode = regVal("A0").toInt()
                            } else {
                                nextPc = ra
                                if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                            }
                        }
                        "BEQ" -> if (evalExpr(ops[0]) == evalExpr(ops[1])) nextPc = symAddr(ops[2]) ?: nextPc
                        "BNE" -> if (evalExpr(ops[0]) != evalExpr(ops[1])) nextPc = symAddr(ops[2]) ?: nextPc
                        "BLT" -> if (evalExpr(ops[0]) < evalExpr(ops[1])) nextPc = symAddr(ops[2]) ?: nextPc
                        "BGE" -> if (evalExpr(ops[0]) >= evalExpr(ops[1])) nextPc = symAddr(ops[2]) ?: nextPc
                        "BGT" -> if (evalExpr(ops[0]) > evalExpr(ops[1])) nextPc = symAddr(ops[2]) ?: nextPc
                        "BLE" -> if (evalExpr(ops[0]) <= evalExpr(ops[1])) nextPc = symAddr(ops[2]) ?: nextPc
                        "BLTU" -> if (evalExpr(ops[0]).toULong() < evalExpr(ops[1]).toULong()) nextPc = symAddr(ops[2]) ?: nextPc
                        "BGEU" -> if (evalExpr(ops[0]).toULong() >= evalExpr(ops[1]).toULong()) nextPc = symAddr(ops[2]) ?: nextPc
                        "BGTU" -> if (evalExpr(ops[0]).toULong() > evalExpr(ops[1]).toULong()) nextPc = symAddr(ops[2]) ?: nextPc
                        "BEQZ" -> if (evalExpr(ops[0]) == 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "BNEZ" -> if (evalExpr(ops[0]) != 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "BLEZ" -> if (evalExpr(ops[0]) <= 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "BGEZ" -> if (evalExpr(ops[0]) >= 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "BLTZ" -> if (evalExpr(ops[0]) < 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "BGTZ" -> if (evalExpr(ops[0]) > 0L) nextPc = symAddr(ops[1]) ?: nextPc
                        "ECALL" -> {
                            when (regVal("A7")) {
                                1L -> out.append("${regVal("A0")}\n")
                                4L -> out.append(readString(regVal("A0")))
                                5L -> {
                                    val lineEnd = stdinQueue.indexOf('\n')
                                    if (stdinQueue.isBlank()) {
                                        nextPc = state.pc
                                        awaitingInput = true
                                        inputPromptReason = "ECALL read_int (a7=5) esperando entero"
                                    } else {
                                        val token = if (lineEnd >= 0) {
                                            val s = stdinQueue.substring(0, lineEnd).trim()
                                            stdinQueue = stdinQueue.substring(lineEnd + 1)
                                            s
                                        } else {
                                            val s = stdinQueue.trim()
                                            stdinQueue = ""
                                            s
                                        }
                                        setReg("A0", token.toLongOrNull() ?: 0L)
                                    }
                                }
                                11L -> out.append((regVal("A0").toInt() and 0xFF).toChar())
                                63L -> {
                                    val ptr = regVal("A1")
                                    val maxLen = regVal("A2").toInt().coerceIn(1, 512)
                                    if (stdinQueue.isEmpty()) {
                                        nextPc = state.pc
                                        awaitingInput = true
                                        inputPromptReason = "ECALL read (a7=63) esperando STDIN"
                                    } else {
                                        val take = stdinQueue.take(maxLen)
                                        stdinQueue = stdinQueue.drop(take.length)
                                        take.forEachIndexed { i, ch -> writeByte(ptr + i, ch.code.toByte()) }
                                        setReg("A0", take.length.toLong())
                                    }
                                }
                                64L -> out.append(readString(regVal("A1"), regVal("A2").toInt().coerceIn(0, 512)))
                                10L, 93L -> {
                                    halted = true
                                    exitCode = regVal("A0").toInt()
                                }
                            }
                        }
                        "EBREAK" -> {
                            halted = true
                            exitCode = 0
                        }
                        "NOP" -> Unit
                    }
                }

                CpuArchitecture.MOS6502 -> {
                    val ops = instr.operands
                    fun addr6502(): Long {
                        val base = evalExpr(ops[0]) and 0xFFFF
                        val idx = when (ops.getOrNull(1)?.uppercase()) {
                            "X" -> regVal("X")
                            "Y" -> regVal("Y")
                            else -> 0L
                        }
                        return (base + idx) and 0xFFFF
                    }
                    fun write6502(addr: Long, byteVal: Int) {
                        val b = (byteVal and 0xFF).toByte()
                        writeByte(addr, b)
                        if (addr == 0xFF00L) out.append((byteVal and 0xFF).toChar())
                        if (addr == 0xFF01L) out.append("${byteVal and 0xFF}\n")
                    }
                    when (instr.mnemonic) {
                        "LDA" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            setReg("A", v)
                            updateFlags(v, is8Bit = true)
                        }
                        "LDX" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            setReg("X", v)
                            updateFlags(v, is8Bit = true)
                        }
                        "LDY" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            setReg("Y", v)
                            updateFlags(v, is8Bit = true)
                        }
                        "STA" -> write6502(addr6502(), regVal("A").toInt())
                        "STX" -> write6502(addr6502(), regVal("X").toInt())
                        "STY" -> write6502(addr6502(), regVal("Y").toInt())
                        "TAX" -> { setReg("X", regVal("A")); updateFlags(regVal("X"), true) }
                        "TXA" -> { setReg("A", regVal("X")); updateFlags(regVal("A"), true) }
                        "TAY" -> { setReg("Y", regVal("A")); updateFlags(regVal("Y"), true) }
                        "TYA" -> { setReg("A", regVal("Y")); updateFlags(regVal("A"), true) }
                        "TXS" -> setReg("SP", regVal("X"))
                        "TSX" -> { setReg("X", regVal("SP")); updateFlags(regVal("X"), true) }
                        "ADC" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            val sum = regVal("A") + v + (if (flags.carry) 1L else 0L)
                            setReg("A", sum and 0xFF)
                            flags = flags.copy(zero = (sum and 0xFF) == 0L, negative = (sum and 0x80) != 0L, carry = sum > 0xFF)
                        }
                        "SBC" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            val diff = regVal("A") - v - (if (flags.carry) 0L else 1L)
                            setReg("A", diff and 0xFF)
                            flags = flags.copy(zero = (diff and 0xFF) == 0L, negative = (diff and 0x80) != 0L, carry = diff >= 0)
                        }
                        "INX" -> { val v = (regVal("X") + 1) and 0xFF; setReg("X", v); updateFlags(v, true) }
                        "INY" -> { val v = (regVal("Y") + 1) and 0xFF; setReg("Y", v); updateFlags(v, true) }
                        "DEX" -> { val v = (regVal("X") - 1) and 0xFF; setReg("X", v); updateFlags(v, true) }
                        "DEY" -> { val v = (regVal("Y") - 1) and 0xFF; setReg("Y", v); updateFlags(v, true) }
                        "INC" -> { val a = addr6502(); val v = (readByte(a).toInt() + 1) and 0xFF; write6502(a, v); updateFlags(v.toLong(), true) }
                        "DEC" -> { val a = addr6502(); val v = (readByte(a).toInt() - 1) and 0xFF; write6502(a, v); updateFlags(v.toLong(), true) }
                        "AND" -> { val v = regVal("A") and (if (ops[0].startsWith("#")) evalExpr(ops[0]) else readByte(addr6502()).toLong() and 0xFFL); setReg("A", v); updateFlags(v, true) }
                        "ORA" -> { val v = regVal("A") or (if (ops[0].startsWith("#")) evalExpr(ops[0]) else readByte(addr6502()).toLong() and 0xFFL); setReg("A", v); updateFlags(v, true) }
                        "EOR" -> { val v = regVal("A") xor (if (ops[0].startsWith("#")) evalExpr(ops[0]) else readByte(addr6502()).toLong() and 0xFFL); setReg("A", v); updateFlags(v, true) }
                        "ASL" -> {
                            val cur = if (ops.isEmpty()) regVal("A") else (readByte(addr6502()).toLong() and 0xFFL)
                            val carry = (cur and 0x80L) != 0L
                            val next = (cur shl 1) and 0xFFL
                            if (ops.isEmpty()) setReg("A", next) else write6502(addr6502(), next.toInt())
                            flags = flags.copy(zero = next == 0L, negative = (next and 0x80L) != 0L, carry = carry)
                        }
                        "LSR" -> {
                            val cur = if (ops.isEmpty()) regVal("A") else (readByte(addr6502()).toLong() and 0xFFL)
                            val carry = (cur and 1L) != 0L
                            val next = (cur ushr 1) and 0xFFL
                            if (ops.isEmpty()) setReg("A", next) else write6502(addr6502(), next.toInt())
                            flags = flags.copy(zero = next == 0L, negative = false, carry = carry)
                        }
                        "ROL" -> {
                            val cur = if (ops.isEmpty()) regVal("A") else (readByte(addr6502()).toLong() and 0xFFL)
                            val carry = (cur and 0x80L) != 0L
                            val next = ((cur shl 1) or (if (flags.carry) 1L else 0L)) and 0xFFL
                            if (ops.isEmpty()) setReg("A", next) else write6502(addr6502(), next.toInt())
                            flags = flags.copy(zero = next == 0L, negative = (next and 0x80L) != 0L, carry = carry)
                        }
                        "ROR" -> {
                            val cur = if (ops.isEmpty()) regVal("A") else (readByte(addr6502()).toLong() and 0xFFL)
                            val carry = (cur and 1L) != 0L
                            val next = ((cur ushr 1) or (if (flags.carry) 0x80L else 0L)) and 0xFFL
                            if (ops.isEmpty()) setReg("A", next) else write6502(addr6502(), next.toInt())
                            flags = flags.copy(zero = next == 0L, negative = (next and 0x80L) != 0L, carry = carry)
                        }
                        "CMP" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            val a = regVal("A")
                            val d = (a - v) and 0xFF
                            flags = flags.copy(zero = d == 0L, negative = (d and 0x80) != 0L, carry = a >= v)
                        }
                        "CPX" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            val x = regVal("X")
                            val d = (x - v) and 0xFF
                            flags = flags.copy(zero = d == 0L, negative = (d and 0x80) != 0L, carry = x >= v)
                        }
                        "CPY" -> {
                            val v = if (ops[0].startsWith("#")) evalExpr(ops[0]) else (readByte(addr6502()).toLong() and 0xFFL)
                            val y = regVal("Y")
                            val d = (y - v) and 0xFF
                            flags = flags.copy(zero = d == 0L, negative = (d and 0x80) != 0L, carry = y >= v)
                        }
                        "BIT" -> {
                            val v = readByte(addr6502()).toLong() and 0xFFL
                            val r = regVal("A") and v
                            flags = flags.copy(zero = r == 0L, negative = (v and 0x80L) != 0L, overflow = (v and 0x40L) != 0L)
                        }
                        "JMP" -> nextPc = symAddr(ops[0]) ?: evalExpr(ops[0])
                        "BNE" -> if (!flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "BEQ" -> if (flags.zero) nextPc = symAddr(ops[0]) ?: nextPc
                        "BCC" -> if (!flags.carry) nextPc = symAddr(ops[0]) ?: nextPc
                        "BCS" -> if (flags.carry) nextPc = symAddr(ops[0]) ?: nextPc
                        "BMI" -> if (flags.negative) nextPc = symAddr(ops[0]) ?: nextPc
                        "BPL" -> if (!flags.negative) nextPc = symAddr(ops[0]) ?: nextPc
                        "BVC" -> if (!flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "BVS" -> if (flags.overflow) nextPc = symAddr(ops[0]) ?: nextPc
                        "PHA" -> {
                            val sp = regVal("SP") and 0xFF
                            writeByte(0x0100L + sp, regVal("A").toByte())
                            setReg("SP", (sp - 1) and 0xFF)
                        }
                        "PLA" -> {
                            val sp = (regVal("SP") + 1) and 0xFF
                            setReg("SP", sp)
                            setReg("A", readByte(0x0100L + sp).toLong() and 0xFFL)
                        }
                        "JSR" -> {
                            var sp = regVal("SP") and 0xFF
                            val ret = nextPc - 1
                            writeByte(0x0100L + sp, ((ret shr 8) and 0xFF).toByte())
                            sp = (sp - 1) and 0xFF
                            writeByte(0x0100L + sp, (ret and 0xFF).toByte())
                            setReg("SP", (sp - 1) and 0xFF)
                            callStack.add(ops[0])
                            nextPc = symAddr(ops[0]) ?: nextPc
                        }
                        "RTS", "RTI" -> {
                            val curSp = regVal("SP") and 0xFF
                            if (curSp == 0xFFL && callStack.size <= 1) {
                                halted = true
                                exitCode = regVal("A").toInt()
                            } else {
                                var sp = (curSp + 1) and 0xFF
                                val lo = readByte(0x0100L + sp).toLong() and 0xFFL
                                sp = (sp + 1) and 0xFF
                                val hi = readByte(0x0100L + sp).toLong() and 0xFFL
                                setReg("SP", sp)
                                nextPc = ((hi shl 8) or lo) + 1
                                if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                            }
                        }
                        "CLC" -> flags = flags.copy(carry = false)
                        "SEC" -> flags = flags.copy(carry = true)
                        "NOP", "CLD", "SED", "CLI", "SEI" -> Unit
                        "BRK" -> {
                            halted = true
                            exitCode = 0
                        }
                    }
                }
            }
        } catch (e: Exception) {
            halted = true
            lastError = "Error de ejecución en línea ${instr.lineNumber}: ${e.message}"
        }

        val changed = regs.filter { (k, v) -> state.registers[k] != v }.keys
        val nextSp = regs["RSP"] ?: regs["SP"] ?: state.sp
        val nextLine = if (halted) null else program.addressToLineMap[nextPc]

        return state.copy(
            registers = regs,
            pc = nextPc,
            sp = nextSp,
            flags = flags,
            memory = mem,
            consoleOutput = out.toString(),
            cycleCount = nextCycle,
            halted = halted,
            exitCode = exitCode,
            lastError = lastError,
            changedRegisters = changed,
            lastMemoryWrites = if (writes.isNotEmpty()) writes else state.lastMemoryWrites,
            currentLine = nextLine,
            callStack = callStack,
            biosVideo = biosVideo,
            cr0 = cr0,
            segmentRegisters = segRegs,
            stdinQueue = stdinQueue,
            awaitingInput = awaitingInput,
            inputPromptReason = inputPromptReason
        )
    }

    private fun writeBiosTextCells(
        rows: List<String>,
        row: Int,
        col: Int,
        ch: Char,
        repeatCount: Int
    ): List<String> {
        val safeRow = row.coerceIn(0, 24)
        val safeCol = col.coerceIn(0, 79)
        val mutable = rows.toMutableList()
        while (mutable.size <= safeRow) mutable.add("")
        val lineChars = mutable[safeRow].padEnd(80, ' ').toCharArray()
        val printable = if (ch.code in 32..126) ch else ' '
        for (i in 0 until repeatCount) {
            val targetCol = safeCol + i
            if (targetCol >= 80) break
            lineChars[targetCol] = printable
        }
        mutable[safeRow] = String(lineChars).trimEnd()
        return mutable
    }

    fun runUntilBreakOrHalt(
        initialState: VmState,
        program: CompiledProgram,
        breakpoints: Set<Int>,
        maxCycles: Int = 5000,
        onStep: ((VmState) -> Unit)? = null
    ): VmState {
        var current = initialState
        var steps = 0
        while (!current.halted && !current.awaitingInput && steps < maxCycles) {
            current = step(current, program)
            steps++
            onStep?.invoke(current)
            if (current.awaitingInput) break
            if (current.currentLine != null && current.currentLine in breakpoints && !current.halted) {
                break
            }
        }
        if (!current.halted && !current.awaitingInput && steps >= maxCycles) {
            return current.copy(
                halted = true,
                lastError = "Límite de $maxCycles ciclos alcanzado (posible bucle infinito)."
            )
        }
        return current
    }

    private fun normalizeReg(name: String, arch: CpuArchitecture): String {
        val up = name.trim().uppercase()
        return when (arch) {
            CpuArchitecture.X86_64 -> when (up) {
                "EAX", "AX", "AL", "AH" -> "RAX"
                "EBX", "BX", "BL", "BH" -> "RBX"
                "ECX", "CX", "CL", "CH" -> "RCX"
                "EDX", "DX", "DL", "DH" -> "RDX"
                "ESI", "SI", "SIL" -> "RSI"
                "EDI", "DI", "DIL" -> "RDI"
                "EBP", "BP", "BPL" -> "RBP"
                "ESP", "SP", "SPL" -> "RSP"
                else -> if (up.startsWith("R") && up.lastOrNull() in setOf('D', 'W', 'B') && up.drop(1).dropLast(1).toIntOrNull() != null) {
                    up.dropLast(1)
                } else up
            }
            CpuArchitecture.ARM64 -> when {
                up == "WSP" -> "SP"
                up == "WZR" -> "XZR"
                up == "X30" -> "LR"
                up == "FP" -> "X29"
                up.startsWith("W") && up.drop(1).toIntOrNull() != null -> "X${up.drop(1)}"
                else -> up
            }
            CpuArchitecture.RISCV64 -> when (up) {
                "X0" -> "ZERO"
                "X1" -> "RA"
                "X2" -> "SP"
                "X3" -> "GP"
                "X4" -> "TP"
                "X5" -> "T0"
                "X6" -> "T1"
                "X7" -> "T2"
                "X8", "FP" -> "S0"
                "X9" -> "S1"
                "X10" -> "A0"
                "X11" -> "A1"
                "X12" -> "A2"
                "X13" -> "A3"
                "X14" -> "A4"
                "X15" -> "A5"
                "X16" -> "A6"
                "X17" -> "A7"
                "X18" -> "S2"
                "X19" -> "S3"
                "X28" -> "T3"
                "X29" -> "T4"
                "X30" -> "T5"
                "X31" -> "T6"
                else -> up
            }
            CpuArchitecture.MOS6502 -> up
        }
    }

    private fun isRegName(token: String, arch: CpuArchitecture): Boolean {
        val up = token.trim().uppercase()
        return when (arch) {
            CpuArchitecture.X86_64 -> up in setOf(
                "RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP",
                "R8", "R9", "R10", "R11", "R12", "R13", "R14", "R15",
                "EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP",
                "AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP",
                "AL", "BL", "CL", "DL", "AH", "BH", "CH", "DH", "SIL", "DIL", "BPL", "SPL",
                "CS", "DS", "ES", "SS", "CR0", "CR2", "CR3", "CR4"
            ) || (up.startsWith("R") && up.lastOrNull() in setOf('D', 'W', 'B') && up.drop(1).dropLast(1).toIntOrNull() != null)
            CpuArchitecture.ARM64 -> up in setOf("SP", "WSP", "LR", "XZR", "WZR", "FP") ||
                ((up.startsWith("X") || up.startsWith("W")) && up.drop(1).toIntOrNull()?.let { it in 0..30 } == true)
            CpuArchitecture.RISCV64 -> up in setOf(
                "ZERO", "RA", "SP", "GP", "TP", "FP",
                "T0", "T1", "T2", "T3", "T4", "T5", "T6",
                "S0", "S1", "S2", "S3", "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7"
            ) || (up.startsWith("X") && up.drop(1).toIntOrNull()?.let { it in 0..31 } == true)
            CpuArchitecture.MOS6502 -> up in setOf("A", "X", "Y", "SP")
        }
    }

    private fun resolveMemAddress(
        expr: String,
        regLookup: (String) -> Long,
        segLookup: (String) -> Long,
        symbols: Map<String, Long>
    ): Long {
        val clean = expr.trim()
        if (':' in clean) {
            val segPart = clean.substringBefore(':').trim()
            val offPart = clean.substringAfter(':').trim()
            val segVal = MultiArchAssembler.parseNumber(segPart) ?: segLookup(segPart)
            val offVal = resolveMemAddress(offPart, regLookup, segLookup, symbols)
            return ((segVal and 0xFFFFL) shl 4) + (offVal and 0xFFFFL)
        }
        MultiArchAssembler.lookupSymbol(symbols, clean)?.let { return it }
        MultiArchAssembler.parseNumber(clean)?.let { return it }

        fun evalTerm(term: String): Long {
            val t = term.trim()
            if (t.isEmpty()) return 0L
            val mulIdx = t.indexOf('*')
            if (mulIdx > 0) {
                val lhs = evalTerm(t.substring(0, mulIdx))
                val rhs = evalTerm(t.substring(mulIdx + 1))
                return lhs * rhs
            }
            return MultiArchAssembler.lookupSymbol(symbols, t)
                ?: MultiArchAssembler.parseNumber(t)
                ?: regLookup(t)
        }

        // Tokenize + and - terms
        var total = 0L
        var sign = 1L
        val buf = StringBuilder()
        for (c in clean) {
            if (c == '+' || c == '-') {
                if (buf.isNotEmpty()) {
                    total += sign * evalTerm(buf.toString())
                    buf.clear()
                }
                sign = if (c == '-') -1L else 1L
            } else {
                buf.append(c)
            }
        }
        if (buf.isNotEmpty()) {
            total += sign * evalTerm(buf.toString())
        }
        return total
    }

    private data class ArmResolvedAddr(
        val effectiveAddr: Long,
        val writebackReg: String? = null,
        val writebackVal: Long? = null,
        val isPreIndex: Boolean = false
    )

    private fun resolveArmAddress(
        ops: List<String>,
        regLookup: (String) -> Long,
        symbols: Map<String, Long>
    ): ArmResolvedAddr {
        val joined = ops.joinToString(",").trim()
        val openIdx = joined.indexOf('[')
        val closeIdx = joined.indexOf(']')
        if (openIdx < 0 || closeIdx <= openIdx) {
            val clean = joined.removePrefix("=").trim()
            val addr = MultiArchAssembler.lookupSymbol(symbols, clean)
                ?: MultiArchAssembler.parseNumber(clean)
                ?: regLookup(clean)
            return ArmResolvedAddr(effectiveAddr = addr)
        }

        val inside = joined.substring(openIdx + 1, closeIdx).trim()
        val trailing = joined.substring(closeIdx + 1).trim()
        val parts = inside.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val baseToken = parts.firstOrNull().orEmpty()
        val baseVal = MultiArchAssembler.lookupSymbol(symbols, baseToken) ?: regLookup(baseToken)

        var insideOffset = 0L
        if (parts.size >= 2) {
            val offToken = parts[1]
            insideOffset = offToken.removePrefix("#").let { MultiArchAssembler.parseNumber(it) }
                ?: MultiArchAssembler.lookupSymbol(symbols, offToken)
                ?: regLookup(offToken)
        }

        return when {
            trailing.startsWith("!") -> {
                val newAddr = baseVal + insideOffset
                ArmResolvedAddr(
                    effectiveAddr = newAddr,
                    writebackReg = baseToken,
                    writebackVal = newAddr,
                    isPreIndex = true
                )
            }
            trailing.startsWith(",") -> {
                val postToken = trailing.removePrefix(",").trim()
                val postImm = postToken.removePrefix("#").let { MultiArchAssembler.parseNumber(it) }
                    ?: regLookup(postToken)
                ArmResolvedAddr(
                    effectiveAddr = baseVal + insideOffset,
                    writebackReg = baseToken,
                    writebackVal = baseVal + postImm,
                    isPreIndex = false
                )
            }
            else -> ArmResolvedAddr(effectiveAddr = baseVal + insideOffset)
        }
    }

    private fun resolveRiscvMem(expr: String, regLookup: (String) -> Long): Long {
        val m = Regex("^(-?\\d+|0x[0-9a-fA-F]+)?\\(([^)]+)\\)$").matchEntire(expr.trim())
        return if (m != null) {
            val off = MultiArchAssembler.parseNumber(m.groupValues[1].ifEmpty { "0" }) ?: 0L
            val reg = m.groupValues[2].trim()
            regLookup(reg) + off
        } else {
            regLookup(expr)
        }
    }
}
