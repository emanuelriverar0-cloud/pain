package com.example

import com.example.asm.backend.AsmBuildTarget
import com.example.asm.backend.AsmLinterService
import com.example.asm.backend.AsmPluginRegistry
import com.example.asm.backend.AsmSourceFileSpec
import com.example.asm.backend.AsmTemplatesCatalog
import com.example.asm.backend.AsmTestHarness
import com.example.asm.backend.AutoDocsGenerator
import com.example.asm.backend.BiosInt10hCatalog
import com.example.asm.backend.ConfigurableBuildPipeline
import com.example.asm.backend.EmulatorOrchestrator
import com.example.asm.backend.ExecutionSandbox
import com.example.asm.backend.ExecutionSandboxPolicy
import com.example.asm.backend.IdeFullTextIndex
import com.example.asm.backend.IdeTelemetryProfiler
import com.example.asm.backend.MacroSnippetEngine
import com.example.asm.backend.ProjectBundleCodec
import com.example.asm.backend.ProtectedModeTransitionValidator
import com.example.asm.backend.RealModeThunkAdvisor
import com.example.asm.backend.TwoPassSemanticAnalyzer
import com.example.asm.backend.VersionRecoveryService
import com.example.asm.backend.VersionedProjectManifest
import com.example.asm.backend.VideoMetadata
import com.example.asm.backend.VideoModeRegistry
import com.example.asm.backend.VmExecutionSnapshotService
import com.example.asm.engine.MultiArchVm
import com.example.asm.model.CpuArchitecture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdeBackendSuiteTest {

    @Test
    fun catalogsTwoPassLinterAndProtectedModeValidatorsWork() {
        // Catalogs (#2, #3, #10)
        assertNotNull(BiosInt10hCatalog.lookup(0x00))
        assertNotNull(BiosInt10hCatalog.lookup(0x0E))
        assertNull(BiosInt10hCatalog.validateCall(0x00, 0x03, 0x03))
        assertNotNull(BiosInt10hCatalog.validateCall(0x0C, null, 0x03)) // 0Ch requires mode 13h
        assertNotNull(VideoModeRegistry.findMode(0x13))
        assertNotNull(VideoModeRegistry.validateCompatibility(0x13, inProtectedMode = true))
        assertNull(VideoModeRegistry.validateCompatibility(0x118, inProtectedMode = true)) // VESA LFB ok in PM

        // Two-pass + Linter (#4, #5)
        val buggyCode = """
            _start:
                jmp forward_lbl
                mov rax, ax
                init 10
            dup:
            dup:
                jmp nowhere_lbl
            forward_lbl:
                hlt
        """.trimIndent()
        val twoPass = TwoPassSemanticAnalyzer.analyze(buggyCode, CpuArchitecture.X86_64)
        assertTrue(twoPass.forwardReferences.any { it.symbol == "forward_lbl" })
        assertTrue(twoPass.unresolvedSymbols.any { it.symbol == "nowhere_lbl" })
        assertTrue(twoPass.duplicateLabels.any { it.first == "dup" })

        val findings = AsmLinterService.lint(buggyCode, CpuArchitecture.X86_64)
        val rules = findings.map { it.ruleId }.toSet()
        assertTrue("DUPLICATE_LABEL" in rules)
        assertTrue("JUMP_TARGET_MISSING" in rules)
        assertTrue("REGISTER_MISMATCH" in rules)
        assertTrue("INVALID_INT10H" in rules)

        // Protected Mode Validator & Thunk Advisor (#10, #11, #12)
        val pmTpl = AsmTemplatesCatalog.templates.first { it.id == "tpl_protected_mode_gdt" }.code
        val pmReport = ProtectedModeTransitionValidator.validate(pmTpl)
        assertTrue(pmReport.transitionAttempted)
        assertTrue("GDT template should pass all 6 checks: ${pmReport.checks}", pmReport.readyForProtectedMode)

        val conflictAdvice = RealModeThunkAdvisor.evaluate("$pmTpl\nint 10h")
        assertTrue(conflictAdvice.conflictDetected)
        assertTrue(conflictAdvice.riskWarnings.isNotEmpty())
    }

    @Test
    fun pipelineSandboxSnapshotsMacrosTestHarnessBundleAndDocsWork() {
        // Macros (#15)
        val macroSource = """
            %macro SET_VIDEO 1
                mov ah, 00h
                mov al, %1
                int 10h
            %endmacro
            section .text
            _start:
                SET_VIDEO 03h
                mov ah, 0Eh
                mov al, 'Z'
                int 10h
                hlt
        """.trimIndent()
        val macroRes = MacroSnippetEngine.expandMacros(macroSource)
        assertEquals(1, macroRes.macrosDefined)
        assertEquals(1, macroRes.invocationsExpanded)
        assertTrue(macroRes.errors.isEmpty())

        // Pipeline + Orchestrator + Sandbox (#6, #7, #8, #17, #18)
        val orchestrator = EmulatorOrchestrator()
        val (build, exec) = orchestrator.buildAndRunReproducible(macroSource, CpuArchitecture.X86_64, AsmBuildTarget.EMU8086)
        assertTrue(build.compiledProgram.success)
        assertNotNull(build.artifact)
        assertNotNull(exec)
        assertTrue(exec!!.completed)
        assertEquals("Z", exec.consoleOutput)
        assertEquals(0x03, exec.biosVideo.mode)

        // Sandbox policy blocks int 10h when disabled (#8)
        val sandbox = ExecutionSandbox()
        val blocked = sandbox.execute(build.compiledProgram, ExecutionSandboxPolicy(allowBiosInt10h = false))
        assertFalse(blocked.completed)
        assertTrue(blocked.violationReason?.contains("int 10h") == true)

        // Snapshot diff (#9)
        val vm = MultiArchVm()
        val s0 = VmExecutionSnapshotService.capture(vm.createInitialState(build.compiledProgram), "Init")
        val s1 = VmExecutionSnapshotService.capture(
            vm.runUntilBreakOrHalt(vm.createInitialState(build.compiledProgram), build.compiledProgram, emptySet()),
            "Done"
        )
        val diff = VmExecutionSnapshotService.diff(s0, s1)
        assertTrue(diff.cycleDelta > 0)
        assertTrue(diff.registerChanges.isNotEmpty())

        // Test Harness (#16)
        val harness = AsmTestHarness()
        val suiteResults = harness.runSuite(AsmTestHarness.defaultBiosAndCoreSuite())
        assertTrue("All default BIOS tests should pass: $suiteResults", suiteResults.all { it.passed })

        // Version Semantic Diff, Full-Text Index, Telemetry, Bundle SHA-256 & AutoDocs (#1, #13, #14, #18, #19, #20)
        val semDiff = VersionRecoveryService.computeSemanticDiff("mov eax, 1", macroSource, CpuArchitecture.X86_64, CpuArchitecture.X86_64)
        assertTrue(semDiff.changedLinesCount > 0)

        val hits = IdeFullTextIndex.search("teletype", macroSource, CpuArchitecture.X86_64)
        assertTrue(hits.any { it.category == "int 10h" })

        val profiler = IdeTelemetryProfiler()
        profiler.recordBuild(build)
        profiler.recordExecution(exec.durationMs, 1024)
        assertEquals(1, profiler.report().totalBuilds)
        assertTrue(AsmPluginRegistry.listPlugins().size >= 2)

        val srcSha = ConfigurableBuildPipeline.sha256Hex(macroSource.toByteArray())
        val manifest = VersionedProjectManifest(
            projectId = "p1",
            name = "TestBios",
            architectureId = CpuArchitecture.X86_64.id,
            buildTarget = AsmBuildTarget.EMU8086,
            videoMetadata = VideoMetadata(preferredModeHex = 0x03, usesBiosInt10h = true),
            files = listOf(AsmSourceFileSpec("main.asm", CpuArchitecture.X86_64.id, macroSource, srcSha)),
            contentSha256 = srcSha,
            createdAt = 1L,
            updatedAt = 2L
        )
        val json = ProjectBundleCodec.exportManifestJson(manifest)
        val imported = ProjectBundleCodec.importAndVerifyManifestJson(json)
        assertTrue(imported.isSuccess)
        val corrupted = ProjectBundleCodec.importAndVerifyManifestJson(json.replace("Z", "Q"))
        assertTrue(corrupted.isFailure)

        val docs = AutoDocsGenerator.generate("TestBios", macroRes.expandedSource, CpuArchitecture.X86_64, build.compiledProgram)
        assertTrue(docs.int10hCallsSection.isNotEmpty())
        assertTrue(docs.videoModesUsed.any { it.contains("03h") })
    }
}
