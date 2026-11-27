package com.example

import com.example.asm.engine.AsmSyntaxHighlighter
import com.example.asm.engine.IsaKnowledgeBase
import com.example.asm.engine.MultiArchAssembler
import com.example.asm.engine.MultiArchVm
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
}
