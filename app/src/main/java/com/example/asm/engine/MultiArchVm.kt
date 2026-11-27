package com.example.asm.engine

import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.CpuFlags
import com.example.asm.model.DecodedInstruction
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
        val mem = state.memory.copyOf()
        val writes = mutableListOf<MemoryWriteEvent>()
        var flags = state.flags
        var nextPc = state.pc + instr.byteLength
        var halted = false
        var exitCode: Int? = state.exitCode
        var lastError: String? = null
        val out = StringBuilder(state.consoleOutput)
        val callStack = state.callStack.toMutableList()
        val nextCycle = state.cycleCount + 1L

        fun writeByte(addr: Long, b: Byte) {
            val idx = (addr - state.memoryBase).toInt()
            if (idx in mem.indices) {
                mem[idx] = b
                writes.add(MemoryWriteEvent(addr, 1, nextCycle))
            }
        }

        fun readByte(addr: Long): Byte {
            val idx = (addr - state.memoryBase).toInt()
            return if (idx in mem.indices) mem[idx] else 0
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

        fun writeWord32(addr: Long, value: Long) {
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

        fun readString(addr: Long, maxLen: Int? = null): String {
            val sb = StringBuilder()
            val startIdx = (addr - state.memoryBase).toInt()
            if (startIdx !in mem.indices) return ""
            val limit = maxLen ?: 256
            for (i in 0 until limit) {
                if (startIdx + i >= mem.size) break
                val b = mem[startIdx + i]
                if (maxLen == null && b == 0.toByte()) break
                sb.append((b.toInt() and 0xFF).toChar())
            }
            return sb.toString()
        }

        fun regVal(name: String): Long {
            val key = normalizeReg(name, state.architecture)
            if (key == "ZERO" || key == "XZR") return 0L
            return regs[key] ?: 0L
        }

        fun setReg(name: String, v: Long) {
            val key = normalizeReg(name, state.architecture)
            if (key == "ZERO" || key == "XZR") return
            regs[key] = if (state.architecture == CpuArchitecture.MOS6502) (v and 0xFFL) else v
        }

        fun evalExpr(token: String): Long {
            val clean = token.trim().removePrefix("#")
            program.symbolTable[clean]?.let { return it }
            MultiArchAssembler.parseNumber(clean)?.let { return it }
            if (isRegName(clean, state.architecture)) return regVal(clean)
            if (clean.startsWith("[") && clean.endsWith("]")) {
                val inner = clean.substring(1, clean.length - 1).trim()
                val addr = resolveMemAddress(inner, ::regVal, program.symbolTable)
                return readWord64(addr)
            }
            return 0L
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
                        "MOV" -> {
                            val dst = ops[0]
                            val srcVal = evalExpr(ops[1])
                            if (dst.startsWith("[")) {
                                val addr = resolveMemAddress(dst.removeSurrounding("[", "]"), ::regVal, program.symbolTable)
                                writeWord64(addr, srcVal)
                            } else {
                                setReg(dst, srcVal)
                            }
                        }
                        "LEA" -> {
                            val dst = ops[0]
                            val inner = ops[1].trim().removeSurrounding("[", "]")
                            val addr = resolveMemAddress(inner, ::regVal, program.symbolTable)
                            setReg(dst, addr)
                        }
                        "ADD" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            val r = a + b
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "SUB" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            val r = a - b
                            setReg(ops[0], r)
                            flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = a < b, overflow = false)
                        }
                        "MUL" -> {
                            val r = regVal("RAX") * evalExpr(ops[0])
                            setReg("RAX", r)
                            updateFlags(r)
                        }
                        "IMUL" -> {
                            val r = evalExpr(ops[0]) * evalExpr(ops.getOrElse(1) { "RAX" })
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "INC" -> {
                            val r = evalExpr(ops[0]) + 1L
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "DEC" -> {
                            val r = evalExpr(ops[0]) - 1L
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "AND" -> {
                            val r = evalExpr(ops[0]) and evalExpr(ops[1])
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "OR" -> {
                            val r = evalExpr(ops[0]) or evalExpr(ops[1])
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "XOR" -> {
                            val r = evalExpr(ops[0]) xor evalExpr(ops[1])
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "NOT" -> setReg(ops[0], evalExpr(ops[0]).inv())
                        "SHL" -> {
                            val r = evalExpr(ops[0]) shl evalExpr(ops[1]).toInt()
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "SHR" -> {
                            val r = evalExpr(ops[0]) ushr evalExpr(ops[1]).toInt()
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "CMP" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            val diff = a - b
                            flags = CpuFlags(zero = diff == 0L, negative = diff < 0L, carry = a < b, overflow = false)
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
                            setReg(ops[0], readWord64(sp))
                            setReg("RSP", sp + 8L)
                        }
                        "JMP" -> nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JE", "JZ" -> if (flags.zero) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JNE", "JNZ" -> if (!flags.zero) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JL" -> if (flags.negative != flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JG" -> if (!flags.zero && flags.negative == flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JLE" -> if (flags.zero || flags.negative != flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JGE" -> if (flags.negative == flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "CALL" -> {
                            val newSp = regVal("RSP") - 8L
                            setReg("RSP", newSp)
                            writeWord64(newSp, nextPc)
                            val targetName = ops[0]
                            callStack.add(targetName)
                            nextPc = program.symbolTable[targetName] ?: nextPc
                        }
                        "RET" -> {
                            val sp = regVal("RSP")
                            nextPc = readWord64(sp)
                            setReg("RSP", sp + 8L)
                            if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                        }
                        "SYSCALL", "INT" -> {
                            when (regVal("RAX")) {
                                1L -> {
                                    val ptr = regVal("RSI")
                                    val len = regVal("RDX").toInt().coerceIn(0, 512)
                                    out.append(readString(ptr, len))
                                }
                                10L -> out.append("${regVal("RDI")}\n")
                                60L -> {
                                    halted = true
                                    exitCode = regVal("RDI").toInt()
                                }
                            }
                        }
                        "HLT" -> {
                            halted = true
                            exitCode = 0
                        }
                        "NOP" -> Unit
                    }
                }

                CpuArchitecture.ARM64 -> {
                    val ops = instr.operands
                    when (instr.mnemonic) {
                        "MOV", "MOVZ" -> setReg(ops[0], evalExpr(ops[1]))
                        "ADR" -> setReg(ops[0], program.symbolTable[ops[1]] ?: evalExpr(ops[1]))
                        "ADD" -> {
                            val r = evalExpr(ops[1]) + evalExpr(ops[2])
                            setReg(ops[0], r)
                            updateFlags(r)
                        }
                        "SUB" -> {
                            val a = evalExpr(ops[1])
                            val b = evalExpr(ops[2])
                            val r = a - b
                            setReg(ops[0], r)
                            flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = a >= b, overflow = false)
                        }
                        "MUL" -> setReg(ops[0], evalExpr(ops[1]) * evalExpr(ops[2]))
                        "UDIV" -> {
                            val d = evalExpr(ops[2])
                            setReg(ops[0], if (d != 0L) evalExpr(ops[1]) / d else 0L)
                        }
                        "AND" -> setReg(ops[0], evalExpr(ops[1]) and evalExpr(ops[2]))
                        "ORR" -> setReg(ops[0], evalExpr(ops[1]) or evalExpr(ops[2]))
                        "EOR" -> setReg(ops[0], evalExpr(ops[1]) xor evalExpr(ops[2]))
                        "LSL" -> setReg(ops[0], evalExpr(ops[1]) shl evalExpr(ops[2]).toInt())
                        "LSR" -> setReg(ops[0], evalExpr(ops[1]) ushr evalExpr(ops[2]).toInt())
                        "CMP" -> {
                            val a = evalExpr(ops[0])
                            val b = evalExpr(ops[1])
                            val r = a - b
                            flags = CpuFlags(zero = r == 0L, negative = r < 0L, carry = a >= b, overflow = false)
                        }
                        "LDR", "LDRB" -> {
                            val addr = resolveArmOrBracketAddress(ops.drop(1), ::regVal, program.symbolTable)
                            val v = if (instr.mnemonic == "LDRB") (readByte(addr).toLong() and 0xFFL) else readWord64(addr)
                            setReg(ops[0], v)
                        }
                        "STR", "STRB" -> {
                            val addr = resolveArmOrBracketAddress(ops.drop(1), ::regVal, program.symbolTable)
                            val v = evalExpr(ops[0])
                            if (instr.mnemonic == "STRB") writeByte(addr, v.toByte()) else writeWord64(addr, v)
                        }
                        "B" -> nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "B.EQ" -> if (flags.zero) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "B.NE" -> if (!flags.zero) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "B.LT" -> if (flags.negative != flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "B.GT" -> if (!flags.zero && flags.negative == flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "B.LE" -> if (flags.zero || flags.negative != flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "B.GE" -> if (flags.negative == flags.overflow) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "BL" -> {
                            setReg("LR", nextPc)
                            callStack.add(ops[0])
                            nextPc = program.symbolTable[ops[0]] ?: nextPc
                        }
                        "RET" -> {
                            nextPc = regVal("LR")
                            if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                        }
                        "SVC" -> {
                            when (regVal("X8")) {
                                64L -> out.append(readString(regVal("X1"), regVal("X2").toInt().coerceIn(0, 512)))
                                100L -> out.append("${regVal("X0")}\n")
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
                        "LA" -> setReg(ops[0], program.symbolTable[ops[1]] ?: evalExpr(ops[1]))
                        "MV" -> setReg(ops[0], evalExpr(ops[1]))
                        "ADD", "ADDI" -> setReg(ops[0], evalExpr(ops[1]) + evalExpr(ops[2]))
                        "SUB" -> setReg(ops[0], evalExpr(ops[1]) - evalExpr(ops[2]))
                        "MUL" -> setReg(ops[0], evalExpr(ops[1]) * evalExpr(ops[2]))
                        "AND", "ANDI" -> setReg(ops[0], evalExpr(ops[1]) and evalExpr(ops[2]))
                        "OR", "ORI" -> setReg(ops[0], evalExpr(ops[1]) or evalExpr(ops[2]))
                        "XOR", "XORI" -> setReg(ops[0], evalExpr(ops[1]) xor evalExpr(ops[2]))
                        "SLL", "SLLI" -> setReg(ops[0], evalExpr(ops[1]) shl evalExpr(ops[2]).toInt())
                        "SRL", "SRLI" -> setReg(ops[0], evalExpr(ops[1]) ushr evalExpr(ops[2]).toInt())
                        "SLT", "SLTI" -> setReg(ops[0], if (evalExpr(ops[1]) < evalExpr(ops[2])) 1L else 0L)
                        "LW", "LB" -> {
                            val addr = resolveRiscvMem(ops[1], ::regVal)
                            setReg(ops[0], if (instr.mnemonic == "LB") (readByte(addr).toLong() and 0xFFL) else readWord32(addr))
                        }
                        "SW", "SB" -> {
                            val addr = resolveRiscvMem(ops[1], ::regVal)
                            val v = evalExpr(ops[0])
                            if (instr.mnemonic == "SB") writeByte(addr, v.toByte()) else writeWord32(addr, v)
                        }
                        "J" -> nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "JAL" -> {
                            val rd = if (ops.size >= 2) ops[0] else "ra"
                            val lbl = ops.last()
                            setReg(rd, nextPc)
                            callStack.add(lbl)
                            nextPc = program.symbolTable[lbl] ?: nextPc
                        }
                        "JALR" -> {
                            nextPc = regVal(ops.getOrElse(1) { "ra" })
                            if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                        }
                        "RET" -> {
                            nextPc = regVal("ra")
                            if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                        }
                        "BEQ" -> if (evalExpr(ops[0]) == evalExpr(ops[1])) nextPc = program.symbolTable[ops[2]] ?: nextPc
                        "BNE" -> if (evalExpr(ops[0]) != evalExpr(ops[1])) nextPc = program.symbolTable[ops[2]] ?: nextPc
                        "BLT" -> if (evalExpr(ops[0]) < evalExpr(ops[1])) nextPc = program.symbolTable[ops[2]] ?: nextPc
                        "BGE" -> if (evalExpr(ops[0]) >= evalExpr(ops[1])) nextPc = program.symbolTable[ops[2]] ?: nextPc
                        "ECALL" -> {
                            when (regVal("A7")) {
                                1L -> out.append("${regVal("A0")}\n")
                                4L -> out.append(readString(regVal("A0")))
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
                        "AND" -> { val v = regVal("A") and evalExpr(ops[0]); setReg("A", v); updateFlags(v, true) }
                        "ORA" -> { val v = regVal("A") or evalExpr(ops[0]); setReg("A", v); updateFlags(v, true) }
                        "EOR" -> { val v = regVal("A") xor evalExpr(ops[0]); setReg("A", v); updateFlags(v, true) }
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
                        "JMP" -> nextPc = program.symbolTable[ops[0]] ?: evalExpr(ops[0])
                        "BNE" -> if (!flags.zero) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "BEQ" -> if (flags.zero) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "BCC" -> if (!flags.carry) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "BCS" -> if (flags.carry) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "BMI" -> if (flags.negative) nextPc = program.symbolTable[ops[0]] ?: nextPc
                        "BPL" -> if (!flags.negative) nextPc = program.symbolTable[ops[0]] ?: nextPc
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
                            nextPc = program.symbolTable[ops[0]] ?: nextPc
                        }
                        "RTS" -> {
                            var sp = (regVal("SP") + 1) and 0xFF
                            val lo = readByte(0x0100L + sp).toLong() and 0xFFL
                            sp = (sp + 1) and 0xFF
                            val hi = readByte(0x0100L + sp).toLong() and 0xFFL
                            setReg("SP", sp)
                            nextPc = ((hi shl 8) or lo) + 1
                            if (callStack.size > 1) callStack.removeAt(callStack.lastIndex)
                        }
                        "CLC" -> flags = flags.copy(carry = false)
                        "SEC" -> flags = flags.copy(carry = true)
                        "NOP" -> Unit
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
            callStack = callStack
        )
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
        while (!current.halted && steps < maxCycles) {
            current = step(current, program)
            steps++
            onStep?.invoke(current)
            if (current.currentLine != null && current.currentLine in breakpoints && !current.halted) {
                break
            }
        }
        if (!current.halted && steps >= maxCycles) {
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
                "EAX", "AL" -> "RAX"
                "EBX", "BL" -> "RBX"
                "ECX", "CL" -> "RCX"
                "EDX", "DL" -> "RDX"
                "ESI" -> "RSI"
                "EDI" -> "RDI"
                else -> up
            }
            CpuArchitecture.ARM64 -> if (up.startsWith("W") && up.drop(1).toIntOrNull() != null) "X${up.drop(1)}" else up
            CpuArchitecture.RISCV64 -> when (up) {
                "X0" -> "ZERO"
                "X1" -> "RA"
                "X2" -> "SP"
                else -> up
            }
            CpuArchitecture.MOS6502 -> up
        }
    }

    private fun isRegName(token: String, arch: CpuArchitecture): Boolean {
        val up = token.trim().uppercase()
        return up in arch.registers.map { it.uppercase() } || up in setOf("ZERO", "XZR", "EAX", "EBX", "ECX", "EDX", "W0", "W1", "W8")
    }

    private fun resolveMemAddress(expr: String, regLookup: (String) -> Long, symbols: Map<String, Long>): Long {
        val clean = expr.trim()
        symbols[clean]?.let { return it }
        MultiArchAssembler.parseNumber(clean)?.let { return it }
        val plusIdx = clean.indexOf('+')
        if (plusIdx > 0) {
            val left = clean.substring(0, plusIdx).trim()
            val right = clean.substring(plusIdx + 1).trim()
            val lv = symbols[left] ?: MultiArchAssembler.parseNumber(left) ?: regLookup(left)
            val rv = symbols[right] ?: MultiArchAssembler.parseNumber(right) ?: regLookup(right)
            return lv + rv
        }
        val minusIdx = clean.indexOf('-')
        if (minusIdx > 0) {
            val left = clean.substring(0, minusIdx).trim()
            val right = clean.substring(minusIdx + 1).trim()
            val lv = symbols[left] ?: MultiArchAssembler.parseNumber(left) ?: regLookup(left)
            val rv = MultiArchAssembler.parseNumber(right) ?: regLookup(right)
            return lv - rv
        }
        return regLookup(clean)
    }

    private fun resolveArmOrBracketAddress(ops: List<String>, regLookup: (String) -> Long, symbols: Map<String, Long>): Long {
        val joined = ops.joinToString(",").trim().removeSurrounding("[", "]")
        val parts = joined.split(",")
        val base = parts[0].trim()
        val baseVal = symbols[base] ?: regLookup(base)
        val offset = parts.getOrNull(1)?.trim()?.removePrefix("#")?.let { MultiArchAssembler.parseNumber(it) } ?: 0L
        return baseVal + offset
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
