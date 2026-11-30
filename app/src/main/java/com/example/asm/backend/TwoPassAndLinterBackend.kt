package com.example.asm.backend

import com.example.asm.engine.MultiArchAssembler
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DiagnosticSeverity

data class ForwardReference(
    val symbol: String,
    val usedAtLine: Int,
    val definedAtLine: Int?
)

data class TwoPassAnalysisResult(
    val tokenCount: Int,
    val symbolTableLines: Map<String, Int>,
    val duplicateLabels: List<Pair<String, Int>>,
    val forwardReferences: List<ForwardReference>,
    val unresolvedSymbols: List<ForwardReference>,
    val pass1DurationUs: Long,
    val pass2DurationUs: Long
)

data class LinterFinding(
    val ruleId: String,
    val lineNumber: Int,
    val severity: DiagnosticSeverity,
    val messageEs: String,
    val messageEn: String
)

data class ThunkStrategyAdvice(
    val protectedModeDetected: Boolean,
    val int10hDetected: Boolean,
    val conflictDetected: Boolean,
    val recommendedStrategyEs: String,
    val riskWarnings: List<String>,
    val helperSnippet: String
)

data class ProtectedModeCheckItem(
    val stepName: String,
    val passed: Boolean,
    val detailEs: String
)

data class ProtectedModeValidationReport(
    val transitionAttempted: Boolean,
    val readyForProtectedMode: Boolean,
    val checks: List<ProtectedModeCheckItem>,
    val summaryEs: String
)

object TwoPassSemanticAnalyzer {

    fun analyze(source: String, arch: CpuArchitecture): TwoPassAnalysisResult {
        val lines = source.lines()
        val symbolLines = linkedMapOf<String, Int>()
        val duplicates = mutableListOf<Pair<String, Int>>()
        var tokenCount = 0

        // Pass 1: Lexing + Symbol & Label Registration
        val t1Start = System.nanoTime()
        val labelRegex = Regex("^([A-Za-z_.][A-Za-z0-9_.]*)\\s*:")
        val dataLabelRegex = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s+(?:db|dw|dd|dq|resb|resw|resd|resq|equ)\\b", RegexOption.IGNORE_CASE)
        val procRegex = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s+PROC\\b", RegexOption.IGNORE_CASE)

        lines.forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val stripped = stripComment(raw, arch).trim()
            if (stripped.isEmpty()) return@forEachIndexed
            tokenCount += stripped.split(Regex("[\\s,]+")).count { it.isNotBlank() }

            val lbl = labelRegex.find(stripped)?.groupValues?.get(1)
                ?: dataLabelRegex.find(stripped)?.groupValues?.get(1)
                ?: procRegex.find(stripped)?.groupValues?.get(1)
            if (lbl != null) {
                val key = lbl.uppercase()
                if (symbolLines.containsKey(key)) {
                    duplicates.add(lbl to lineNum)
                } else {
                    symbolLines[key] = lineNum
                }
            }
        }
        val pass1Us = ((System.nanoTime() - t1Start) / 1000L).coerceAtLeast(1L)

        // Pass 2: Forward-Reference & Jump/Symbol Resolution
        val t2Start = System.nanoTime()
        val forwardRefs = mutableListOf<ForwardReference>()
        val unresolved = mutableListOf<ForwardReference>()
        val branchMnemonics = setOf(
            "JMP", "JE", "JZ", "JNE", "JNZ", "JL", "JG", "JLE", "JGE", "JA", "JB", "LOOP", "CALL",
            "B", "B.EQ", "B.NE", "B.LT", "B.GT", "BL", "CBZ", "CBNZ",
            "J", "JAL", "BEQ", "BNE", "BLT", "BGE", "BEQZ", "BNEZ", "JSR", "BCC", "BCS", "BMI", "BPL"
        )
        lines.forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val stripped = stripComment(raw, arch).trim()
            if (stripped.isEmpty()) return@forEachIndexed
            val body = stripped.substringAfter(':', stripped).trim()
            val parts = body.split(Regex("\\s+"), limit = 2)
            val op = parts.firstOrNull()?.uppercase().orEmpty()
            if (op in branchMnemonics && parts.size > 1) {
                val targetRaw = parts[1].split(",").last().trim().removePrefix("SHORT ").removePrefix("NEAR ").trim()
                if (Regex("^[A-Za-z_.][A-Za-z0-9_.]*$").matches(targetRaw) && !targetRaw.contains(":")) {
                    val defLine = symbolLines[targetRaw.uppercase()]
                    val ref = ForwardReference(targetRaw, lineNum, defLine)
                    if (defLine == null) {
                        unresolved.add(ref)
                    } else if (defLine > lineNum) {
                        forwardRefs.add(ref)
                    }
                }
            }
        }
        val pass2Us = ((System.nanoTime() - t2Start) / 1000L).coerceAtLeast(1L)

        return TwoPassAnalysisResult(
            tokenCount = tokenCount,
            symbolTableLines = symbolLines,
            duplicateLabels = duplicates,
            forwardReferences = forwardRefs,
            unresolvedSymbols = unresolved,
            pass1DurationUs = pass1Us,
            pass2DurationUs = pass2Us
        )
    }

    internal fun stripComment(line: String, arch: CpuArchitecture): String {
        var inQuote: Char? = null
        for (i in line.indices) {
            val c = line[i]
            if (inQuote != null) {
                if (c == inQuote) inQuote = null
                continue
            }
            if (c == '"' || c == '\'') {
                inQuote = c
                continue
            }
            if (c == ';') return line.substring(0, i)
            if (c == '/' && i + 1 < line.length && line[i + 1] == '/') return line.substring(0, i)
            if (c == '#' && arch == CpuArchitecture.RISCV64) return line.substring(0, i)
        }
        return line
    }
}

object AsmLinterService {

    fun lint(source: String, arch: CpuArchitecture): List<LinterFinding> {
        val findings = mutableListOf<LinterFinding>()
        val analysis = TwoPassSemanticAnalyzer.analyze(source, arch)

        // 1. Duplicate labels
        analysis.duplicateLabels.forEach { (label, line) ->
            findings.add(
                LinterFinding(
                    ruleId = "DUPLICATE_LABEL",
                    lineNumber = line,
                    severity = DiagnosticSeverity.ERROR,
                    messageEs = "Etiqueta duplicada '$label' en línea $line.",
                    messageEn = "Duplicate label '$label' at line $line."
                )
            )
        }

        // 2. Missing or out-of-range jump targets
        analysis.unresolvedSymbols.forEach { ref ->
            findings.add(
                LinterFinding(
                    ruleId = "JUMP_TARGET_MISSING",
                    lineNumber = ref.usedAtLine,
                    severity = DiagnosticSeverity.ERROR,
                    messageEs = "Salto hacia etiqueta inexistente '${ref.symbol}'.",
                    messageEn = "Branch targets undefined label '${ref.symbol}'."
                )
            )
        }
        analysis.forwardReferences.forEach { ref ->
            val lineDist = (ref.definedAtLine ?: ref.usedAtLine) - ref.usedAtLine
            if (arch == CpuArchitecture.MOS6502 && lineDist > 42) {
                findings.add(
                    LinterFinding(
                        ruleId = "SHORT_JUMP_RANGE",
                        lineNumber = ref.usedAtLine,
                        severity = DiagnosticSeverity.WARNING,
                        messageEs = "Salto relativo en 6502 hacia '${ref.symbol}' ($lineDist líneas) podría exceder ±127 bytes.",
                        messageEn = "6502 relative branch to '${ref.symbol}' ($lineDist lines) may exceed ±127 bytes."
                    )
                )
            }
        }

        // 3. Register width mismatches & BIOS int 10h / Protected Mode semantic lint
        var trackedAh: Int? = null
        var trackedAl: Int? = null
        var activeMode = 0x03
        var inProtectedMode = false

        val lines = source.lines()
        lines.forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val code = TwoPassSemanticAnalyzer.stripComment(raw, arch).trim()
            if (code.isEmpty()) return@forEachIndexed
            val upper = code.uppercase()

            // Track mov ah/al/ax & CR0
            Regex("^MOV\\s+(AH|AL|AX|CR0)\\s*,\\s*(.+)$", RegexOption.IGNORE_CASE).matchEntire(code)?.let { m ->
                val reg = m.groupValues[1].uppercase()
                val num = MultiArchAssembler.parseNumber(m.groupValues[2].trim())
                when (reg) {
                    "AH" -> trackedAh = num?.toInt()?.and(0xFF)
                    "AL" -> trackedAl = num?.toInt()?.and(0xFF)
                    "AX" -> if (num != null) {
                        trackedAh = ((num shr 8) and 0xFF).toInt()
                        trackedAl = (num and 0xFF).toInt()
                    }
                    "CR0" -> if (upper.contains("EAX") || (num != null && (num and 1L) != 0L)) {
                        inProtectedMode = true
                    }
                }
            }
            if (Regex("^OR\\s+EAX\\s*,\\s*1\\b", RegexOption.IGNORE_CASE).containsMatchIn(code)) {
                // Likely activating PE bit right before mov cr0, eax
                val nextLine = lines.getOrNull(idx + 1)?.uppercase().orEmpty()
                if (nextLine.contains("CR0")) inProtectedMode = true
            }

            // Catch `init 10` / `init 10h`
            if (arch == CpuArchitecture.X86_64 && Regex("^INIT\\s+10H?\\b", RegexOption.IGNORE_CASE).containsMatchIn(code)) {
                findings.add(
                    LinterFinding(
                        ruleId = "INVALID_INT10H",
                        lineNumber = lineNum,
                        severity = DiagnosticSeverity.ERROR,
                        messageEs = "Sintaxis inválida 'init 10': usa 'int 10h' para video BIOS.",
                        messageEn = "Invalid 'init 10': use 'int 10h' for BIOS video."
                    )
                )
            }

            // Validate `int 10h`
            if (arch == CpuArchitecture.X86_64 && Regex("^INT\\s+(?:10H|0X10|16)\\b", RegexOption.IGNORE_CASE).containsMatchIn(code)) {
                if (inProtectedMode) {
                    findings.add(
                        LinterFinding(
                            ruleId = "INT10H_IN_PROTECTED_MODE",
                            lineNumber = lineNum,
                            severity = DiagnosticSeverity.ERROR,
                            messageEs = "Llamada a 'int 10h' con Modo Protegido activo (CR0.PE=1): requiere V86, modo real o VESA/VBE.",
                            messageEn = "'int 10h' called in Protected Mode (CR0.PE=1): requires V86, Real Mode, or VESA/VBE."
                        )
                    )
                } else {
                    val ahVal = trackedAh
                    if (ahVal != null) {
                        val err = BiosInt10hCatalog.validateCall(ahVal, trackedAl, activeMode)
                        if (err != null) {
                            findings.add(
                                LinterFinding(
                                    ruleId = "INVALID_INT10H",
                                    lineNumber = lineNum,
                                    severity = DiagnosticSeverity.WARNING,
                                    messageEs = err,
                                    messageEn = err
                                )
                            )
                        } else if (ahVal == 0x00) {
                            trackedAl?.let { activeMode = it }
                        }
                    }
                }
            }

            // Check obvious register width mismatch on x86 MOV/ADD/SUB (e.g. `mov rax, ax` or `mov al, rbx`)
            if (arch == CpuArchitecture.X86_64) {
                Regex("^(?:MOV|ADD|SUB|CMP)\\s+([A-Za-z0-9]+)\\s*,\\s*([A-Za-z0-9]+)$", RegexOption.IGNORE_CASE)
                    .matchEntire(code)?.let { m ->
                        val w1 = x86RegBits(m.groupValues[1])
                        val w2 = x86RegBits(m.groupValues[2])
                        if (w1 > 0 && w2 > 0 && w1 != w2) {
                            findings.add(
                                LinterFinding(
                                    ruleId = "REGISTER_MISMATCH",
                                    lineNumber = lineNum,
                                    severity = DiagnosticSeverity.WARNING,
                                    messageEs = "Mezcla de ancho de registros (${m.groupValues[1]}:${w1}b vs ${m.groupValues[2]}:${w2}b); usa MOVZX/MOVSX si es intencional.",
                                    messageEn = "Register width mismatch (${m.groupValues[1]}:${w1}b vs ${m.groupValues[2]}:${w2}b)."
                                )
                            )
                        }
                    }
            }
        }

        return findings
    }

    private fun x86RegBits(reg: String): Int = when (reg.uppercase()) {
        "AL", "BL", "CL", "DL", "AH", "BH", "CH", "DH", "SIL", "DIL", "BPL", "SPL" -> 8
        "AX", "BX", "CX", "DX", "SI", "DI", "BP", "SP" -> 16
        "EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "EBP", "ESP", "CR0", "CR2", "CR3", "CR4" -> 32
        "RAX", "RBX", "RCX", "RDX", "RSI", "RDI", "RBP", "RSP" -> 64
        else -> 0
    }
}

object RealModeThunkAdvisor {

    fun evaluate(source: String): ThunkStrategyAdvice {
        val upper = source.uppercase()
        val protectedDetected = upper.contains("CR0") || upper.contains("LGDT") || upper.contains("GDT")
        val int10hDetected = Regex("\\bINT\\s+(?:10H|0X10)\\b").containsMatchIn(upper)
        val conflict = protectedDetected && int10hDetected

        val warnings = mutableListOf<String>()
        if (conflict) {
            warnings.add("RIESGO CRÍTICO: int 10h invoca la IVT de 16 bits (0x0000:0x0040), incompatible con selectores GDT de Modo Protegido.")
            warnings.add("Sin monitor Virtual-8086 (V86) o retorno temporal a Modo Real, un INT 10h en anillo 0 provoca General Protection Fault (#GP).")
        } else if (protectedDetected) {
            warnings.add("En Modo Protegido escribe en el Linear Framebuffer (VESA/VBE) o 0xB8000 en lugar de llamar a la BIOS.")
        }

        val strategy = when {
            conflict -> "Estrategia recomendada: usar monitor V86, hacer thunk temporal a Modo Real (desactivar CR0.PE con IDT real restaurada) o migrar a framebuffer lineal VESA/VBE."
            protectedDetected -> "Modo Protegido detectado: usar VESA/VBE LFB o memoria VGA directa (0xB8000 / 0xA0000) evitando interrupciones BIOS."
            int10hDetected -> "Modo Real 16-bit activo: int 10h disponible directamente sin necesidad de thunking."
            else -> "Sin conflicto BIOS/Modo Protegido."
        }

        val helperSnippet = """
            ; Thunk educativo: salida segura de Modo Protegido -> Modo Real para int 10h
            ; 1) CLI + cargar descriptores de 16 bits en CS/DS/SS
            ; 2) mov eax, cr0 / and eax, 0xFFFFFFFE / mov cr0, eax
            ; 3) jmp 0x0000:real_mode_entry  ; recargar CS e IDT real (0x0000, límite 0x3FF)
        """.trimIndent()

        return ThunkStrategyAdvice(
            protectedModeDetected = protectedDetected,
            int10hDetected = int10hDetected,
            conflictDetected = conflict,
            recommendedStrategyEs = strategy,
            riskWarnings = warnings,
            helperSnippet = helperSnippet
        )
    }
}

object ProtectedModeTransitionValidator {

    fun validate(source: String): ProtectedModeValidationReport {
        val upper = source.uppercase()
        val hasGdt = upper.contains("GDT") || upper.contains("LGDT")
        val hasCr0Pe = upper.contains("CR0") && (upper.contains("OR EAX, 1") || upper.contains("OR EAX,1") || upper.contains("MOV CR0"))
        val attempted = hasGdt || hasCr0Pe

        if (!attempted) {
            return ProtectedModeValidationReport(
                transitionAttempted = false,
                readyForProtectedMode = false,
                checks = emptyList(),
                summaryEs = "El programa no solicita transición a Modo Protegido (ejecución estándar)."
            )
        }

        val hasCli = Regex("\\bCLI\\b").containsMatchIn(upper)
        val hasLgdt = Regex("\\bLGDT\\b").containsMatchIn(upper)
        val hasNullAndDescriptors = upper.contains("DQ 0") || upper.contains("DD 0, 0") || (upper.contains("0X9A") && upper.contains("0X92"))
        val hasStack = upper.contains("ESP") || upper.contains("SS")
        val hasJump = Regex("\\bJMP\\b").containsMatchIn(upper)

        val checks = listOf(
            ProtectedModeCheckItem("Interrupciones deshabilitadas (CLI)", hasCli, if (hasCli) "CLI presente antes de cambiar modo." else "Falta 'CLI': una IRQ de BIOS durante la transición causa fallo triple."),
            ProtectedModeCheckItem("Tabla GDT y descriptores (Nulo/Código/Datos)", hasNullAndDescriptors, if (hasNullAndDescriptors) "Descriptores GDT detectados." else "Define descriptor nulo (dq 0) + código (0x9A) y datos (0x92)."),
            ProtectedModeCheckItem("Registro GDTR cargado (LGDT)", hasLgdt, if (hasLgdt) "Instrucción LGDT detectada." else "Falta 'lgdt [gdt_ptr]' antes de activar CR0.PE."),
            ProtectedModeCheckItem("Activación de bit PE en CR0", hasCr0Pe, if (hasCr0Pe) "Activación de CR0.PE detectada." else "Activa bit 0 de CR0 (or eax, 1 / mov cr0, eax)."),
            ProtectedModeCheckItem("Pila de modo protegido (ESP/SS)", hasStack, if (hasStack) "Pila configurada." else "Configura ESP válido antes de usar CALL/PUSH en 32-bit."),
            ProtectedModeCheckItem("Salto lejano tras CR0.PE (JMP)", hasJump, if (hasJump) "Salto para vaciar pipeline detectado." else "Agrega un salto lejano (jmp selector:etiqueta) tras activar CR0.PE.")
        )

        val ready = checks.all { it.passed }
        val summary = if (ready) {
            "Transición Real → Protegido validada (6/6 requisitos verificados)."
        } else {
            val missing = checks.count { !it.passed }
            "Transición Real → Protegido incompleta ($missing requisito(s) pendiente(s))."
        }

        return ProtectedModeValidationReport(
            transitionAttempted = true,
            readyForProtectedMode = ready,
            checks = checks,
            summaryEs = summary
        )
    }
}
