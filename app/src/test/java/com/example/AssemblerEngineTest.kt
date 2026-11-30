package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.asm.engine.AsmAutocompleteEngine
import com.example.asm.engine.AsmLspInspector
import com.example.asm.engine.AsmSyntaxHighlighter
import com.example.asm.engine.AutocompleteKind
import com.example.asm.engine.IsaKnowledgeBase
import com.example.asm.engine.LspTokenCategory
import com.example.asm.engine.MultiArchAssembler
import com.example.asm.engine.MultiArchVm
import com.example.asm.engine.SyntaxErrorDetector
import com.example.asm.engine.SyntaxTheme
import com.example.asm.model.CpuArchitecture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssemblerEngineTest {

    private val assembler = MultiArchAssembler()
    private val vm = MultiArchVm()

    @Test
    fun allStarterTemplatesAssembleAndExecuteCleanly() {
        CpuArchitecture.entries.forEach { arch ->
            val src = IsaKnowledgeBase.starterTemplate(arch)
            val compiled = assembler.assemble(src, arch)
            assertTrue("Expected ${arch.displayName} template to compile cleanly, errors: ${compiled.diagnostics}", compiled.success)
            val initial = vm.createInitialState(compiled)
            val finalState = vm.runUntilBreakOrHalt(initial, compiled, emptySet(), maxCycles = 2000)
            assertTrue("Expected ${arch.displayName} VM to halt cleanly, err: ${finalState.lastError}", finalState.halted)
            assertEquals("No runtime errors expected for ${arch.displayName}", null, finalState.lastError)
        }
    }

    @Test
    fun x86FibonacciChallengeProduces21InRax() {
        val ch = IsaKnowledgeBase.challenges.first { it.id == "ch_x64_fib" }
        val compiled = assembler.assemble(ch.starterCode, ch.architecture)
        assertTrue(compiled.success)
        val result = vm.runUntilBreakOrHalt(vm.createInitialState(compiled), compiled, emptySet())
        assertEquals(21L, result.registers["RAX"])
        assertTrue(result.consoleOutput.contains("21"))
    }

    @Test
    fun arm64AccumulatorChallengeProduces55InX0() {
        val ch = IsaKnowledgeBase.challenges.first { it.id == "ch_arm_sum" }
        val compiled = assembler.assemble(ch.starterCode, ch.architecture)
        assertTrue(compiled.success)
        val result = vm.runUntilBreakOrHalt(vm.createInitialState(compiled), compiled, emptySet())
        assertEquals(55L, result.registers["X0"])
        assertTrue(result.consoleOutput.contains("55"))
    }

    @Test
    fun riscvFactorialChallengeProduces120InA0() {
        val ch = IsaKnowledgeBase.challenges.first { it.id == "ch_rv_factorial" }
        val compiled = assembler.assemble(ch.starterCode, ch.architecture)
        assertTrue(compiled.success)
        val result = vm.runUntilBreakOrHalt(vm.createInitialState(compiled), compiled, emptySet())
        assertEquals(120L, result.registers["A0"])
        assertTrue(result.consoleOutput.contains("120"))
    }

    @Test
    fun mos6502PixelChallengeWritesFramebufferMemory() {
        val ch = IsaKnowledgeBase.challenges.first { it.id == "ch_6502_pixel" }
        val compiled = assembler.assemble(ch.starterCode, ch.architecture)
        assertTrue(compiled.success)
        val result = vm.runUntilBreakOrHalt(vm.createInitialState(compiled), compiled, emptySet())
        val offset = (0x0200L - result.memoryBase).toInt()
        assertEquals(0x06.toByte(), result.memory[offset])
    }

    @Test
    fun assemblerReportsUndefinedLabelError() {
        val badSource = """
            section .text
            _start:
                jmp missing_label
                hlt
        """.trimIndent()
        val compiled = assembler.assemble(badSource, CpuArchitecture.X86_64)
        assertTrue(!compiled.success)
        assertTrue(compiled.errorCount >= 1)
    }

    @Test
    fun commentBreakpointParsingDetectsMarkersAcrossArchitectures() {
        assertEquals("inicio bucle", AsmSyntaxHighlighter.extractCommentBreakpointLabel("bp inicio bucle"))
        assertEquals("check rax", AsmSyntaxHighlighter.extractCommentBreakpointLabel("@bp: check rax"))
        assertEquals("BP", AsmSyntaxHighlighter.extractCommentBreakpointLabel("breakpoint"))
        assertNull(AsmSyntaxHighlighter.extractCommentBreakpointLabel("normal comment here"))
        assertFalse(AsmSyntaxHighlighter.isCommentBreakpointText("simple note"))

        assertTrue(AsmSyntaxHighlighter.findCommentStart("db \"; bp fake\"", CpuArchitecture.X86_64) == -1)
        assertTrue(AsmSyntaxHighlighter.findCommentStart("mov x0, #1 // bp arm", CpuArchitecture.ARM64) > 0)
        assertTrue(AsmSyntaxHighlighter.findCommentStart("addi a0, zero, 1 # bp rv", CpuArchitecture.RISCV64) > 0)
    }

    @Test
    fun vmOnStepCallbackTracksStackAndMemoryWrites() {
        val src = """
            section .text
            _start:
                mov rax, 42
                push rax
                pop rbx
                hlt
        """.trimIndent()
        val compiled = assembler.assemble(src, CpuArchitecture.X86_64)
        assertTrue(compiled.success)
        val initial = vm.createInitialState(compiled)
        val stackDepths = mutableListOf<Long>()
        val writeCounts = mutableListOf<Int>()
        val finalState = vm.runUntilBreakOrHalt(initial, compiled, emptySet()) { state ->
            stackDepths.add(state.stackBase - state.sp)
            writeCounts.add(state.lastMemoryWrites.sumOf { it.size })
        }
        assertTrue(finalState.halted)
        assertEquals(42L, finalState.registers["RBX"])
        assertTrue("Expected stack depth to grow to 8 bytes on PUSH", stackDepths.any { it == 8L })
        assertTrue("Expected 8-byte write event on PUSH", writeCounts.any { it == 8 })
    }

    @Test
    fun syntaxThemesSupportPremiumAndClassicTerminalMonochrome() {
        assertEquals(SyntaxTheme.CLASSIC_TERMINAL, SyntaxTheme.fromId("classic_terminal"))
        assertEquals(SyntaxTheme.PREMIUM_CYBER, SyntaxTheme.fromId("premium_cyber"))

        val sample = "section .text\nmov rax, 0x10 ; bp test"
        val premium = AsmSyntaxHighlighter.highlight(sample, CpuArchitecture.X86_64, SyntaxTheme.PREMIUM_CYBER)
        val classic = AsmSyntaxHighlighter.highlight(sample, CpuArchitecture.X86_64, SyntaxTheme.CLASSIC_TERMINAL)

        assertTrue(premium.spanStyles.any { it.item.color == SyntaxTheme.PREMIUM_CYBER.opcode })
        assertTrue(classic.spanStyles.any { it.item.color == SyntaxTheme.CLASSIC_TERMINAL.opcode })
        assertTrue(SyntaxTheme.CLASSIC_TERMINAL.editorBackground != null)
    }

    @Test
    fun realUserProgramsAssembleAndRunAcrossArchitectures() {
        // 1. Classic NASM x86 with `equ $ - msg`, `int 0x80`, and case-insensitive label
        val nasmX86 = """
            section .data
                msg db 'Hola', 0
                len equ $ - msg
            section .text
            global _start
            _start:
                mov eax, 4
                mov ebx, 1
                mov ecx, MSG
                mov edx, len
                int 0x80
                mov ecx, 3
                xor eax, eax
            SumLoop:
                add eax, ecx
                loop sumloop
                mov ebx, eax
                mov eax, 1
                int 0x80
        """.trimIndent()
        val x86Comp = assembler.assemble(nasmX86, CpuArchitecture.X86_64)
        assertTrue("Expected NASM x86 to assemble cleanly: ${x86Comp.diagnostics}", x86Comp.success)
        val x86Res = vm.runUntilBreakOrHalt(vm.createInitialState(x86Comp), x86Comp, emptySet())
        assertTrue(x86Res.halted)
        assertEquals("Hola\u0000", x86Res.consoleOutput)
        assertEquals(6L, x86Res.registers["RAX"]?.let { x86Res.registers["RBX"] })

        // 2. RISC-V using raw x0..x31 ABI aliases and pseudo-branch BGTZ
        val riscvRaw = """
            .text
            main:
                addi x10, x0, 12
                addi x11, x0, 30
                add x10, x10, x11
                bgtz x10, done
                addi x10, x0, 0
            done:
                addi x17, x0, 1
                ecall
                addi x17, x0, 93
                ecall
        """.trimIndent()
        val rvComp = assembler.assemble(riscvRaw, CpuArchitecture.RISCV64)
        assertTrue("Expected RISC-V raw registers to assemble cleanly: ${rvComp.diagnostics}", rvComp.success)
        val rvRes = vm.runUntilBreakOrHalt(vm.createInitialState(rvComp), rvComp, emptySet())
        assertTrue(rvRes.halted)
        assertEquals(42L, rvRes.registers["A0"])
        assertTrue(rvRes.consoleOutput.contains("42"))

        // 3. ARM64 with SUBS, CBNZ, and stack pair STP/LDP
        val armCode = """
            .text
            _start:
                mov x0, #0
                mov x1, #4
                stp x0, x1, [sp, #-16]!
                ldp x0, x1, [sp], #16
            loop_arm:
                add x0, x0, x1
                subs x1, x1, #1
                cbnz x1, LOOP_ARM
                hlt
        """.trimIndent()
        val armComp = assembler.assemble(armCode, CpuArchitecture.ARM64)
        assertTrue("Expected ARM64 to assemble cleanly: ${armComp.diagnostics}", armComp.success)
        val armRes = vm.runUntilBreakOrHalt(vm.createInitialState(armComp), armComp, emptySet())
        assertTrue(armRes.halted)
        assertEquals(10L, armRes.registers["X0"])
    }

    @Test
    fun malformedInputsDivisionByZeroAndTwoOpArmDoNotCrash() {
        val assembler = MultiArchAssembler()
        val vm = MultiArchVm()

        // Missing operands caught cleanly at assemble time
        val badX86 = assembler.assemble("mov rax\nadd rbx", CpuArchitecture.X86_64)
        assertFalse(badX86.success)
        assertTrue(badX86.errorCount >= 2)

        val badRv = assembler.assemble("beq x10, x11", CpuArchitecture.RISCV64)
        assertFalse(badRv.success)

        // Division by zero halts safely with diagnostic message
        val divZero = assembler.assemble("mov rax, 10\nmov rbx, 0\ndiv rbx\nhlt", CpuArchitecture.X86_64)
        assertTrue(divZero.success)
        val divRes = vm.runUntilBreakOrHalt(vm.createInitialState(divZero), divZero, emptySet())
        assertTrue(divRes.halted)
        assertTrue(divRes.lastError?.contains("cero", ignoreCase = true) == true)

        // Top-level RET halts cleanly in x86-64
        val topRet = assembler.assemble("mov rax, 77\nret", CpuArchitecture.X86_64)
        assertTrue(topRet.success)
        val retRes = vm.runUntilBreakOrHalt(vm.createInitialState(topRet), topRet, emptySet())
        assertTrue(retRes.halted)
        assertEquals(77, retRes.exitCode)

        // ARM64 2-operand ALU shorthand works cleanly
        val arm2Op = assembler.assemble("mov x0, #5\nadd x0, #7\nsub x0, #2\nhlt", CpuArchitecture.ARM64)
        assertTrue(arm2Op.success)
        val arm2Res = vm.runUntilBreakOrHalt(vm.createInitialState(arm2Op), arm2Op, emptySet())
        assertTrue(arm2Res.halted)
        assertEquals(10L, arm2Res.registers["X0"])

        // Unclosed string in highlighter does not throw
        val highlighted = AsmSyntaxHighlighter.highlight("msg db \"unclosed\nmov rax, 1", CpuArchitecture.X86_64, SyntaxTheme.PREMIUM_CYBER)
        assertTrue(highlighted.text.isNotEmpty())
    }

    @Test
    fun syntaxErrorDetectorDetectsAndFixesSimpleSyntaxWithoutCreatingCode() {
        val buggySource = """
            section.text
            _start
                mvo rax, 1
                mov rxa, 2
                mov rax rbx
                mov rax, [rbx+4
                msg db "hola
                jmp looop
            loop:
                totally_invalid_unknown_construct 1, 2, 3, 4
                hlt
        """.trimIndent()

        val compiled = assembler.assemble(buggySource, CpuArchitecture.X86_64)
        val issues = SyntaxErrorDetector.analyze(buggySource, CpuArchitecture.X86_64, compiled)

        assertEquals("section .text", issues.firstOrNull { it.lineNumber == 1 }?.fix?.fixedLine?.trim())
        assertEquals("_start:", issues.firstOrNull { it.lineNumber == 2 }?.fix?.fixedLine?.trim())
        assertEquals("mov rax, 1", issues.firstOrNull { it.lineNumber == 3 }?.fix?.fixedLine?.trim())
        assertEquals("mov rax, 2", issues.firstOrNull { it.lineNumber == 4 }?.fix?.fixedLine?.trim())
        assertEquals("mov rax, rbx", issues.firstOrNull { it.lineNumber == 5 }?.fix?.fixedLine?.trim())
        assertEquals("mov rax, [rbx+4]", issues.firstOrNull { it.lineNumber == 6 }?.fix?.fixedLine?.trim())
        assertEquals("msg db \"hola\"", issues.firstOrNull { it.lineNumber == 7 }?.fix?.fixedLine?.trim())
        assertEquals("jmp loop", issues.firstOrNull { it.lineNumber == 8 }?.fix?.fixedLine?.trim())

        // Complex / unrecognized constructs must NOT generate or invent code
        val nonFixable = issues.firstOrNull { it.lineNumber == 10 }
        assertTrue("Expected compiler error reported on line 10", nonFixable != null)
        assertNull("Unrecognized construct must not synthesize new code", nonFixable?.fix)
    }

    @Test
    fun contextAwareAutocompleteSuggestsAndAppliesAcrossArchitectures() {
        // 1. Mnemonic position in x86-64
        val mnemonicVal = TextFieldValue("    mo", TextRange(6))
        val mnemonicHints = AsmAutocompleteEngine.suggest(mnemonicVal, CpuArchitecture.X86_64)
        assertTrue(mnemonicHints.any { it.label == "MOV" && it.kind == AutocompleteKind.INSTRUCTION })
        val movSuggestion = mnemonicHints.first { it.label == "MOV" }
        val appliedMov = AsmAutocompleteEngine.applySuggestion(mnemonicVal, movSuggestion)
        assertEquals("    mov ", appliedMov.text)
        assertEquals(8, appliedMov.selection.start)

        // 2. Operand position right after comma (empty token still suggests registers)
        val afterComma = TextFieldValue("    mov rax,", TextRange(12))
        val regHints = AsmAutocompleteEngine.suggest(afterComma, CpuArchitecture.X86_64)
        assertTrue(regHints.any { it.kind == AutocompleteKind.REGISTER && it.label == "RAX" })
        val appliedReg = AsmAutocompleteEngine.applySuggestion(afterComma, regHints.first { it.label == "RBX" })
        assertEquals("    mov rax, rbx", appliedReg.text)

        // 3. Jump target position immediately prioritizes user-defined labels
        val jumpSrc = "loop_sum:\n    dec rcx\n    jmp "
        val jumpVal = TextFieldValue(jumpSrc, TextRange(jumpSrc.length))
        val labelHints = AsmAutocompleteEngine.suggest(jumpVal, CpuArchitecture.X86_64)
        assertTrue(labelHints.any { it.kind == AutocompleteKind.LABEL && it.label == "loop_sum" })

        // 4. Inside comment stays silent
        val commentVal = TextFieldValue("; mov ", TextRange(6))
        assertTrue(AsmAutocompleteEngine.suggest(commentVal, CpuArchitecture.X86_64).isEmpty())

        // 5. ARM64 & RISC-V fuzzy/prefix instructions + forced empty-line trigger
        val armFuzzy = TextFieldValue("cbn", TextRange(3))
        assertTrue(AsmAutocompleteEngine.suggest(armFuzzy, CpuArchitecture.ARM64).any { it.label == "CBNZ" })

        val rvEmpty = TextFieldValue("", TextRange(0))
        val forcedRv = AsmAutocompleteEngine.suggest(rvEmpty, CpuArchitecture.RISCV64, forceShow = true)
        assertTrue(forcedRv.any { it.kind == AutocompleteKind.INSTRUCTION })
    }

    @Test
    fun universalAssemblerSupportsAttMasmMipsArmAndAutoDetection() {
        // 1. AT&T / GAS x86 syntax (`%eax`, `$val`, reversed src/dst)
        val attCode = """
            .text
            .globl _start
            _start:
                movl $15, %eax
                addl $27, %eax
                hlt
        """.trimIndent()
        val attRes = assembler.assembleUniversal(attCode, CpuArchitecture.ARM64)
        assertEquals(CpuArchitecture.X86_64, attRes.detectedArchitecture)
        assertTrue("AT&T x86 should assemble cleanly: ${attRes.program.diagnostics}", attRes.program.success)
        val attVm = vm.runUntilBreakOrHalt(vm.createInitialState(attRes.program), attRes.program, emptySet())
        assertEquals(42L, attVm.registers["RAX"])

        // 2. MASM / DOS 8086 (`PROC`, `OFFSET`, `INT 21h`, `TIMES`, `%define`)
        val masmCode = """
            %define EXIT_OK 0
            .model small
            .data
                saludo db 'Hola DOS!$'
                pad times 4 db 0
            .code
            main PROC
                mov dx, OFFSET saludo
                mov ah, 09h
                int 21h
                mov ah, 4Ch
                mov al, EXIT_OK
                int 21h
            main ENDP
            END main
        """.trimIndent()
        val masmRes = assembler.assembleUniversal(masmCode, CpuArchitecture.X86_64)
        assertTrue("MASM/DOS should assemble cleanly: ${masmRes.program.diagnostics}", masmRes.program.success)
        val masmVm = vm.runUntilBreakOrHalt(vm.createInitialState(masmRes.program), masmRes.program, emptySet())
        assertTrue(masmVm.halted)
        assertEquals("Hola DOS!", masmVm.consoleOutput)

        // 3. MIPS syntax auto-detected and executed on RISC-V RV64 engine
        val mipsCode = """
            .text
            main:
                addiu ${'$'}t0, ${'$'}zero, 18
                addiu ${'$'}t1, ${'$'}zero, 24
                addu ${'$'}a0, ${'$'}t0, ${'$'}t1
                li ${'$'}v0, 1
                syscall
                li ${'$'}v0, 10
                syscall
        """.trimIndent()
        val mipsRes = assembler.assembleUniversal(mipsCode, CpuArchitecture.X86_64)
        assertEquals(CpuArchitecture.RISCV64, mipsRes.detectedArchitecture)
        assertTrue("MIPS should assemble cleanly: ${mipsRes.program.diagnostics}", mipsRes.program.success)
        val mipsVm = vm.runUntilBreakOrHalt(vm.createInitialState(mipsRes.program), mipsRes.program, emptySet())
        assertEquals(42L, mipsVm.registers["A0"])

        // 4. ARM32 syntax (`R0`, `BX LR`) auto-detected and normalized
        val arm32Code = """
            .text
            helper:
                mov r0, #99
                bx lr
        """.trimIndent()
        val arm32Res = assembler.assembleUniversal(arm32Code, CpuArchitecture.X86_64)
        assertEquals(CpuArchitecture.ARM64, arm32Res.detectedArchitecture)
        assertTrue("ARM32 should assemble cleanly: ${arm32Res.program.diagnostics}", arm32Res.program.success)
        val arm32Vm = vm.runUntilBreakOrHalt(vm.createInitialState(arm32Res.program), arm32Res.program, emptySet())
        assertTrue(arm32Vm.halted)
        assertEquals(99L, arm32Vm.registers["X0"])
    }

    @Test
    fun biosInt10hModesRealVsProtectedAndInitTypoDetection() {
        // 1. Typo `init 10` / `init 10h` is detected and suggests `int 10h`
        val badBios = """
            mov ah, 00h
            mov al, 03h
            init 10
        """.trimIndent()
        val issues = SyntaxErrorDetector.analyze(badBios, CpuArchitecture.X86_64, null)
        assertEquals(1, issues.size)
        assertEquals("int 10h", issues.first().fix?.fixedLine?.trim())

        // 2. Mode 03h text & teletype AH=0Eh
        val textProg = assembler.assembleUniversal(IsaKnowledgeBase.biosVideoTextTemplate(), CpuArchitecture.X86_64)
        assertTrue("Text int 10h should assemble: ${textProg.program.diagnostics}", textProg.program.success)
        val textVm = vm.runUntilBreakOrHalt(vm.createInitialState(textProg.program), textProg.program, emptySet())
        assertTrue(textVm.halted)
        assertTrue(textVm.biosVideo.modeConfigured)
        assertTrue(textVm.biosVideo.realModeActive)
        assertEquals(0x03, textVm.biosVideo.mode)
        assertEquals("BIOS int 10h OK!", textVm.consoleOutput)
        assertTrue(textVm.biosVideo.textRows.any { it.contains("BIOS int 10h OK!") })

        // 3. Mode 13h 320x200 256-color pixel plotting via AH=0Ch
        val gfxProg = assembler.assembleUniversal(IsaKnowledgeBase.biosVideo13hTemplate(), CpuArchitecture.X86_64)
        assertTrue("Mode 13h should assemble: ${gfxProg.program.diagnostics}", gfxProg.program.success)
        val gfxVm = vm.runUntilBreakOrHalt(vm.createInitialState(gfxProg.program), gfxProg.program, emptySet())
        assertTrue(gfxVm.halted)
        assertEquals(0x13, gfxVm.biosVideo.mode)
        assertTrue(gfxVm.biosVideo.pixels13h.isNotEmpty())

        // 4. Protected Mode (CR0.PE = 1) blocks int 10h
        val protCode = """
            mov eax, 1
            mov cr0, eax
            mov ah, 00h
            mov al, 03h
            int 10h
        """.trimIndent()
        val protProg = assembler.assembleUniversal(protCode, CpuArchitecture.X86_64)
        assertTrue("Protected mode sample should assemble: ${protProg.program.diagnostics}", protProg.program.success)
        val protVm = vm.runUntilBreakOrHalt(vm.createInitialState(protProg.program), protProg.program, emptySet())
        assertTrue(protVm.halted)
        assertFalse(protVm.biosVideo.realModeActive)
        assertTrue(protVm.lastError?.contains("Modo Protegido") == true)
    }

    @Test
    fun optionAMultilineMacrosVramStringOpsZeroExtensionStdinAndLspWork() {
        // 1. Multiline %macro / %endmacro with params and %%local labels
        val macroSrc = """
            %macro ADD_LOOP 2
                mov rcx, %2
            %%step:
                add %1, rcx
                loop %%step
            %endmacro
            section .text
            _start:
                mov rax, 0
                ADD_LOOP rax, 4
                hlt
        """.trimIndent()
        val macroComp = assembler.assemble(macroSrc, CpuArchitecture.X86_64)
        assertTrue("Macro code should assemble cleanly: ${macroComp.diagnostics}", macroComp.success)
        val macroVm = vm.runUntilBreakOrHalt(vm.createInitialState(macroComp), macroComp, emptySet())
        assertTrue(macroVm.halted)
        assertEquals(10L, macroVm.registers["RAX"]) // 4+3+2+1

        // 2. Mapped VRAM 0xA0000 via ES:DI + CLD + REP STOSB and 0xB8000 text write
        val vramSrc = """
            BITS 16
            section .text
            _start:
                mov ah, 00h
                mov al, 13h
                int 10h
                mov ax, 0xA000
                mov es, ax
                xor di, di
                mov cx, 16
                mov al, 4
                cld
                rep stosb
                mov byte [0xB8000], 'A'
                hlt
        """.trimIndent()
        val vramComp = assembler.assembleUniversal(vramSrc, CpuArchitecture.X86_64)
        assertTrue("VRAM program should assemble cleanly: ${vramComp.program.diagnostics}", vramComp.program.success)
        val vramVm = vm.runUntilBreakOrHalt(vm.createInitialState(vramComp.program), vramComp.program, emptySet())
        assertTrue(vramVm.halted)
        assertEquals(4, vramVm.biosVideo.pixels13h[0])
        assertEquals(4, vramVm.biosVideo.pixels13h[15])
        assertTrue(vramVm.biosVideo.textRows.firstOrNull()?.startsWith("A") == true)

        // 3. 32-bit zero-extension clears upper 32 bits in x86-64 EAX and ARM64 W0
        val zxX86 = assembler.assemble("mov rax, 0x1122334455667788\nmov eax, 5\nhlt", CpuArchitecture.X86_64)
        assertTrue(zxX86.success)
        val zxX86Res = vm.runUntilBreakOrHalt(vm.createInitialState(zxX86), zxX86, emptySet())
        assertEquals(5L, zxX86Res.registers["RAX"])

        val zxArm = assembler.assemble("mov x0, #0\nadd x0, x0, #5000000000\nmov w0, #9\nhlt", CpuArchitecture.ARM64)
        assertTrue(zxArm.success)
        val zxArmRes = vm.runUntilBreakOrHalt(vm.createInitialState(zxArm), zxArm, emptySet())
        assertEquals(9L, zxArmRes.registers["X0"])

        // 4. Interactive STDIN pause (awaitingInput) & resume for BIOS int 16h and SYSCALL read
        val kbdSrc = """
            BITS 16
            section .text
            _start:
                mov ah, 00h
                int 16h
                mov ah, 0Eh
                int 10h
                hlt
        """.trimIndent()
        val kbdComp = assembler.assemble(kbdSrc, CpuArchitecture.X86_64)
        assertTrue(kbdComp.success)
        val paused = vm.runUntilBreakOrHalt(vm.createInitialState(kbdComp), kbdComp, emptySet())
        assertFalse(paused.halted)
        assertTrue("Expected VM to pause awaiting keyboard input", paused.awaitingInput)

        val resumed = vm.runUntilBreakOrHalt(
            paused.copy(stdinQueue = "Z", awaitingInput = false, inputPromptReason = null),
            kbdComp,
            emptySet()
        )
        assertTrue(resumed.halted)
        assertEquals("Z", resumed.consoleOutput)

        // 5. Mini-LSP cursor inspector inspects mnemonics, BIOS int 10h, registers, and symbols
        val lspSrc = """
            section .data
                msg db "Hi", 0
            section .text
            _start:
                mov ah, 0Eh
                mov al, 'X'
                int 10h
                lea rsi, [msg]
        """.trimIndent()
        val lspComp = assembler.assemble(lspSrc, CpuArchitecture.X86_64)
        val intIdx = lspSrc.indexOf("int 10h") + 1
        val intInfo = AsmLspInspector.inspectAtCursor(lspSrc, intIdx, CpuArchitecture.X86_64, lspComp)
        assertEquals(LspTokenCategory.BIOS_SERVICE, intInfo?.category)
        assertTrue(intInfo?.title?.contains("0Eh") == true)

        val symIdx = lspSrc.indexOf("[msg]") + 2
        val symInfo = AsmLspInspector.inspectAtCursor(lspSrc, symIdx, CpuArchitecture.X86_64, lspComp)
        assertEquals(LspTokenCategory.SYMBOL, symInfo?.category)

        val regIdx = lspSrc.indexOf("rsi") + 1
        val regInfo = AsmLspInspector.inspectAtCursor(lspSrc, regIdx, CpuArchitecture.X86_64, lspComp)
        assertEquals(LspTokenCategory.REGISTER, regInfo?.category)
    }
}


