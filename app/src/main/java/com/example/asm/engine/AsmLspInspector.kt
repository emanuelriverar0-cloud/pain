package com.example.asm.engine

import com.example.asm.backend.BiosInt10hCatalog
import com.example.asm.model.CompiledProgram
import com.example.asm.model.CpuArchitecture
import com.example.asm.model.DiagnosticSeverity

enum class LspTokenCategory(val badge: String) {
    INSTRUCTION("OP"),
    REGISTER("REG"),
    BIOS_SERVICE("BIOS"),
    DIRECTIVE("DIR"),
    SYMBOL("SYM"),
    IMMEDIATE("IMM"),
    DIAGNOSTIC("ERR")
}

data class LspInspectInfo(
    val token: String,
    val lineNumber: Int,
    val category: LspTokenCategory,
    val title: String,
    val syntax: String,
    val summaryEs: String,
    val summaryEn: String,
    val flagsOrWidth: String,
    val extraHintEs: String? = null,
    val extraHintEn: String? = null,
    val lineDiagnostic: String? = null
)

object AsmLspInspector {

    private data class ExtraOpDoc(
        val syntax: String,
        val summaryEs: String,
        val summaryEn: String,
        val flags: String
    )

    private val extraOpcodeDocs: Map<String, ExtraOpDoc> = mapOf(
        "LEA" to ExtraOpDoc("LEA dst, [mem]", "Calcula dirección efectiva sin leer memoria.", "Computes effective address without memory read.", "Ninguna"),
        "XCHG" to ExtraOpDoc("XCHG op1, op2", "Intercambia los valores de dos operandos.", "Swaps values between two operands.", "Ninguna"),
        "MOVZX" to ExtraOpDoc("MOVZX dst, src", "Copia operando pequeño extendiendo con ceros.", "Copies smaller operand with zero-extension.", "Ninguna"),
        "MOVSX" to ExtraOpDoc("MOVSX dst, src", "Copia operando pequeño extendiendo con signo.", "Copies smaller operand with sign-extension.", "Ninguna"),
        "INC" to ExtraOpDoc("INC dst", "Incrementa el operando destino en 1.", "Increments destination by 1.", "Z, N, O"),
        "DEC" to ExtraOpDoc("DEC dst", "Decrementa el operando destino en 1.", "Decrements destination by 1.", "Z, N, O"),
        "NEG" to ExtraOpDoc("NEG dst", "Complemento a dos (cambia el signo).", "Two's complement negation.", "Z, N, C, O"),
        "AND" to ExtraOpDoc("AND dst, src", "Conjunción lógica bit a bit.", "Bitwise logical AND.", "Z, N"),
        "OR" to ExtraOpDoc("OR dst, src", "Disyunción lógica bit a bit.", "Bitwise logical OR.", "Z, N"),
        "NOT" to ExtraOpDoc("NOT dst", "Invierte todos los bits del operando.", "Inverts all bits of operand.", "Ninguna"),
        "SHL" to ExtraOpDoc("SHL dst, count", "Desplaza bits a la izquierda (multiplica por 2^n).", "Logical shift left.", "C, Z, N"),
        "SHR" to ExtraOpDoc("SHR dst, count", "Desplaza bits a la derecha sin signo.", "Logical shift right.", "C, Z, N"),
        "SAR" to ExtraOpDoc("SAR dst, count", "Desplaza bits a la derecha conservando signo.", "Arithmetic shift right (sign-preserving).", "C, Z, N"),
        "ROL" to ExtraOpDoc("ROL dst, count", "Rota bits a la izquierda.", "Rotates bits left.", "C"),
        "ROR" to ExtraOpDoc("ROR dst, count", "Rota bits a la derecha.", "Rotates bits right.", "C"),
        "TEST" to ExtraOpDoc("TEST op1, op2", "Realiza AND bit a bit y actualiza banderas sin guardar.", "Bitwise AND updating flags without storing.", "Z, N"),
        "IMUL" to ExtraOpDoc("IMUL dst [, src1, src2]", "Multiplicación entera con signo.", "Signed integer multiplication.", "C, O"),
        "DIV" to ExtraOpDoc("DIV src", "Divide RDX:RAX entre src (sin signo); cociente en RAX, resto en RDX.", "Unsigned divide RDX:RAX by src.", "Indef."),
        "IDIV" to ExtraOpDoc("IDIV src", "División entera con signo de RDX:RAX entre src.", "Signed integer division.", "Indef."),
        "LOOP" to ExtraOpDoc("LOOP label", "Decrementa RCX/CX y salta si es distinto de cero.", "Decrements RCX/CX and jumps if non-zero.", "Ninguna"),
        "CLD" to ExtraOpDoc("CLD", "Limpia DF=0: las instrucciones de cadena avanzan hacia adelante.", "Clears DF=0: string ops advance forward.", "DF=0"),
        "STD" to ExtraOpDoc("STD", "Activa DF=1: las instrucciones de cadena retroceden.", "Sets DF=1: string ops move backward.", "DF=1"),
        "CLI" to ExtraOpDoc("CLI", "Deshabilita interrupciones enmascarables (requerido antes de LGDT).", "Clears interrupt flag (before protected mode).", "IF=0"),
        "STI" to ExtraOpDoc("STI", "Habilita interrupciones hardware.", "Enables hardware interrupts.", "IF=1"),
        "LGDT" to ExtraOpDoc("LGDT [gdt_ptr]", "Carga el registro GDTR con la tabla global de descriptores.", "Loads GDTR from descriptor pointer.", "Ninguna"),
        "REP" to ExtraOpDoc("REP <string_op>", "Repite STOSB/MOVSB/LODSB mientras CX/RCX > 0.", "Repeats string op while CX/RCX > 0.", "CX/RCX"),
        "REPE" to ExtraOpDoc("REPE / REPZ <op>", "Repite CMPSB/SCASB mientras CX > 0 y ZF = 1.", "Repeats while CX > 0 and ZF = 1.", "CX, ZF"),
        "REPZ" to ExtraOpDoc("REPZ / REPE <op>", "Repite CMPSB/SCASB mientras CX > 0 y ZF = 1.", "Repeats while CX > 0 and ZF = 1.", "CX, ZF"),
        "REPNE" to ExtraOpDoc("REPNE / REPNZ <op>", "Repite CMPSB/SCASB mientras CX > 0 y ZF = 0.", "Repeats while CX > 0 and ZF = 0.", "CX, ZF"),
        "REPNZ" to ExtraOpDoc("REPNZ / REPNE <op>", "Repite CMPSB/SCASB mientras CX > 0 y ZF = 0.", "Repeats while CX > 0 and ZF = 0.", "CX, ZF"),
        "STOSB" to ExtraOpDoc("STOSB", "Escribe AL en [ES:DI] / [RDI] y avanza DI según DF.", "Stores AL to [ES:DI] / [RDI] and steps DI.", "DF"),
        "STOSW" to ExtraOpDoc("STOSW", "Escribe AX (2 bytes) en [ES:DI] / [RDI] y avanza DI += 2.", "Stores AX (2B) to [ES:DI] / [RDI].", "DF"),
        "LODSB" to ExtraOpDoc("LODSB", "Carga byte de [DS:SI] / [RSI] en AL y avanza SI.", "Loads byte from [DS:SI] / [RSI] into AL.", "DF"),
        "LODSW" to ExtraOpDoc("LODSW", "Carga palabra de [DS:SI] / [RSI] en AX y avanza SI.", "Loads word from [DS:SI] / [RSI] into AX.", "DF"),
        "MOVSB" to ExtraOpDoc("MOVSB", "Copia byte de [DS:SI] a [ES:DI] y actualiza SI/DI.", "Copies byte from [DS:SI] to [ES:DI].", "DF"),
        "MOVSW" to ExtraOpDoc("MOVSW", "Copia 2 bytes de [DS:SI] a [ES:DI] y actualiza SI/DI.", "Copies word from [DS:SI] to [ES:DI].", "DF"),
        "SCASB" to ExtraOpDoc("SCASB", "Compara AL con byte en [ES:DI] y actualiza banderas.", "Compares AL with byte at [ES:DI].", "Z, N, C, DF"),
        "CMPSB" to ExtraOpDoc("CMPSB", "Compara bytes [DS:SI] y [ES:DI] actualizando banderas.", "Compares bytes [DS:SI] and [ES:DI].", "Z, N, C, DF"),
        "HLT" to ExtraOpDoc("HLT", "Detiene limpiamente la ejecución de la CPU.", "Halts CPU execution cleanly.", "Ninguna"),
        "NOP" to ExtraOpDoc("NOP", "No realiza operación; avanza PC.", "No operation; advances PC.", "Ninguna"),
        "STP" to ExtraOpDoc("STP Xt1, Xt2, [Xn, #off]!", "Almacena par de registros de 64 bits en pila/memoria.", "Stores register pair to memory/stack.", "Ninguna"),
        "LDP" to ExtraOpDoc("LDP Xt1, Xt2, [Xn], #off", "Carga par de registros de 64 bits desde pila/memoria.", "Loads register pair from memory/stack.", "Ninguna"),
        "CBZ" to ExtraOpDoc("CBZ Xt, label", "Salta a label si Xt == 0 sin tocar banderas.", "Branches if Xt == 0.", "Ninguna"),
        "CBNZ" to ExtraOpDoc("CBNZ Xt, label", "Salta a label si Xt != 0 sin tocar banderas.", "Branches if Xt != 0.", "Ninguna"),
        "SUBS" to ExtraOpDoc("SUBS Xd, Xn, op", "Resta y actualiza banderas N, Z, C, V.", "Subtracts and updates condition flags.", "N, Z, C, V"),
        "ADDS" to ExtraOpDoc("ADDS Xd, Xn, op", "Suma y actualiza banderas N, Z, C, V.", "Adds and updates condition flags.", "N, Z, C, V"),
        "SLLI" to ExtraOpDoc("SLLI rd, rs1, shamt", "Desplaza rs1 a la izquierda shamt bits.", "Shift left logical immediate.", "Ninguna"),
        "SRLI" to ExtraOpDoc("SRLI rd, rs1, shamt", "Desplaza rs1 a la derecha shamt bits.", "Shift right logical immediate.", "Ninguna"),
        "LD" to ExtraOpDoc("LD rd, off(rs1)", "Carga doble palabra de 64 bits en RISC-V.", "Loads 64-bit doubleword.", "Ninguna"),
        "SD" to ExtraOpDoc("SD rs2, off(rs1)", "Guarda doble palabra de 64 bits en memoria.", "Stores 64-bit doubleword.", "Ninguna"),
        "LB" to ExtraOpDoc("LB rd, off(rs1)", "Carga 1 byte con extensión de signo.", "Loads 1 byte sign-extended.", "Ninguna"),
        "SB" to ExtraOpDoc("SB rs2, off(rs1)", "Almacena 1 byte en memoria.", "Stores 1 byte to memory.", "Ninguna"),
        "JALR" to ExtraOpDoc("JALR rd, rs1, imm", "Salto indirecto usando registro base.", "Indirect jump and link via register.", "Ninguna"),
        "LDY" to ExtraOpDoc("LDY #\$nn | \$addr", "Carga el registro índice Y en 6502.", "Loads 6502 Index Register Y.", "N, Z"),
        "STX" to ExtraOpDoc("STX \$addr", "Almacena el registro X en memoria.", "Stores X register to memory.", "Ninguna"),
        "STY" to ExtraOpDoc("STY \$addr", "Almacena el registro Y en memoria.", "Stores Y register to memory.", "Ninguna"),
        "CPX" to ExtraOpDoc("CPX #\$nn | \$addr", "Compara registro X con operando.", "Compares X register with operand.", "N, Z, C"),
        "CPY" to ExtraOpDoc("CPY #\$nn | \$addr", "Compara registro Y con operando.", "Compares Y register with operand.", "N, Z, C"),
        "CLC" to ExtraOpDoc("CLC", "Limpia Carry (C=0) antes de sumar con ADC.", "Clears Carry flag before ADC.", "C=0"),
        "SEC" to ExtraOpDoc("SEC", "Activa Carry (C=1) antes de restar con SBC.", "Sets Carry flag before SBC.", "C=1")
    )

    private val directiveDocs: Map<String, ExtraOpDoc> = mapOf(
        "%MACRO" to ExtraOpDoc("%macro nombre argc", "Inicia una macro multilínea con parámetros %1..%N y etiquetas %%local.", "Starts multiline macro with %1..%N and %%local labels.", "Preprocesador"),
        "%ENDMACRO" to ExtraOpDoc("%endmacro", "Cierra la definición de macro multilínea.", "Closes multiline macro definition.", "Preprocesador"),
        "%DEFINE" to ExtraOpDoc("%define NOMBRE valor", "Define una sustitución textual o constante en compilación.", "Defines compile-time text/constant macro.", "Preprocesador"),
        "%IDEFINE" to ExtraOpDoc("%idefine NOMBRE valor", "Define una sustitución insensible a mayúsculas.", "Case-insensitive macro definition.", "Preprocesador"),
        "%ASSIGN" to ExtraOpDoc("%assign NOMBRE expr", "Asigna una constante numérica evaluada.", "Assigns numeric preprocessor constant.", "Preprocesador"),
        "EQU" to ExtraOpDoc("nombre EQU expr", "Define una constante simbólica (ej. len equ $ - msg).", "Defines symbolic constant (e.g. len equ $ - msg).", "Constante"),
        "TIMES" to ExtraOpDoc("times N db valor", "Repite una directiva de datos N veces consecutivas.", "Repeats a data directive N times.", "Datos"),
        "DB" to ExtraOpDoc("etiqueta db datos...", "Reserva bytes de 8 bits o cadenas ASCII en .data.", "Emits 8-bit bytes or ASCII strings in .data.", "1B/elem"),
        "DW" to ExtraOpDoc("etiqueta dw datos...", "Reserva palabras de 16 bits (little-endian).", "Emits 16-bit words (little-endian).", "2B/elem"),
        "DD" to ExtraOpDoc("etiqueta dd datos...", "Reserva dobles palabras de 32 bits.", "Emits 32-bit doublewords.", "4B/elem"),
        "DQ" to ExtraOpDoc("etiqueta dq datos...", "Reserva cuádruples palabras de 64 bits.", "Emits 64-bit quadwords.", "8B/elem"),
        "RESB" to ExtraOpDoc("buf resb N", "Reserva N bytes sin inicializar (en ceros).", "Reserves N zero-initialized bytes.", "BSS"),
        "BITS" to ExtraOpDoc("BITS 16 | 32 | 64", "Indica el modo de bits objetivo (16 = Modo Real BIOS).", "Selects target bitness (16 = BIOS Real Mode).", "Directiva"),
        "ORG" to ExtraOpDoc("ORG 0x7C00 | .ORG $0600", "Fija la dirección base de ensamblado actual.", "Sets current assembly origin address.", "Directiva"),
        ".ORG" to ExtraOpDoc(".ORG $0600", "Fija la dirección base de inicio para el código/datos.", "Sets assembly origin address.", "Directiva"),
        "SECTION" to ExtraOpDoc("SECTION .text | .data | .bss", "Cambia la sección activa de código o datos.", "Switches active code or data section.", "Sección"),
        ".TEXT" to ExtraOpDoc(".text", "Sección ejecutable de instrucciones.", "Executable instruction section.", "Sección"),
        ".DATA" to ExtraOpDoc(".data", "Sección de datos inicializados.", "Initialized data section.", "Sección"),
        ".ASCIZ" to ExtraOpDoc(".asciz \"texto\"", "Cadena ASCII terminada en byte nulo (0x00).", "Null-terminated ASCII string.", "Datos"),
        "GLOBAL" to ExtraOpDoc("global _start", "Exporta el símbolo de entrada para el enlazador.", "Exports entry symbol to linker.", "Enlace"),
        "PROC" to ExtraOpDoc("nombre PROC", "Declara inicio de procedimiento estilo MASM/TASM.", "Starts MASM/TASM style procedure.", "MASM"),
        "ENDP" to ExtraOpDoc("nombre ENDP", "Cierra procedimiento estilo MASM/TASM.", "Ends MASM/TASM style procedure.", "MASM")
    )

    fun inspectAtCursor(
        source: String,
        cursorOffset: Int,
        arch: CpuArchitecture,
        compiledProgram: CompiledProgram? = null,
        syntaxIssues: List<SyntaxIssue> = emptyList()
    ): LspInspectInfo? {
        if (source.isEmpty()) return null
        val safeCursor = cursorOffset.coerceIn(0, source.length)
        val lines = source.split("\n")
        val lineStarts = IntArray(lines.size)
        var acc = 0
        for (i in lines.indices) {
            lineStarts[i] = acc
            acc += lines[i].length + 1
        }
        var lineIdx = lineStarts.binarySearch(safeCursor)
        if (lineIdx < 0) lineIdx = (-lineIdx - 2).coerceAtLeast(0)
        val lineNumber = lineIdx + 1
        val lineText = lines.getOrElse(lineIdx) { "" }
        val colOffset = (safeCursor - lineStarts[lineIdx]).coerceIn(0, lineText.length)

        val lineDiag = syntaxIssues.firstOrNull { it.lineNumber == lineNumber }?.let {
            if (it.severity == DiagnosticSeverity.ERROR) it.messageEs else it.messageEs
        } ?: compiledProgram?.diagnostics?.firstOrNull { it.line == lineNumber }?.message

        val codeOnly = stripCommentSimple(lineText, arch)
        if (codeOnly.isBlank()) {
            return if (lineDiag != null) {
                LspInspectInfo(
                    token = "L$lineNumber",
                    lineNumber = lineNumber,
                    category = LspTokenCategory.DIAGNOSTIC,
                    title = "Diagnóstico en línea $lineNumber",
                    syntax = lineText.trim(),
                    summaryEs = lineDiag,
                    summaryEn = lineDiag,
                    flagsOrWidth = "L$lineNumber",
                    lineDiagnostic = lineDiag
                )
            } else null
        }

        val token = extractTokenAtOffset(codeOnly, colOffset.coerceAtMost(codeOnly.length))
            ?: firstMeaningfulToken(codeOnly)
            ?: return null

        val upper = token.uppercase()

        // 1. Check BIOS/DOS/System interrupt context on current line
        val lineUpper = codeOnly.uppercase()
        if (upper in setOf("INT", "10H", "0X10", "21H", "0X21", "16H", "0X16", "1AH", "0X1A", "0X80", "80H") &&
            Regex("\\bINT\\s+(10H|0X10|21H|0X21|16H|0X16|1AH|0X1A|0X80|80H)\\b").containsMatchIn(lineUpper)
        ) {
            inspectInterrupt(lineUpper, lines, lineIdx, lineNumber, lineDiag)?.let { return it }
        }

        // 2. Directives / Preprocessor
        directiveDocs[upper]?.let { doc ->
            return LspInspectInfo(
                token = token,
                lineNumber = lineNumber,
                category = LspTokenCategory.DIRECTIVE,
                title = "Directiva $upper",
                syntax = doc.syntax,
                summaryEs = doc.summaryEs,
                summaryEn = doc.summaryEn,
                flagsOrWidth = doc.flags,
                lineDiagnostic = lineDiag
            )
        }

        // 3. Knowledge base or extra opcode documentation
        val kbMatch = IsaKnowledgeBase.instructions.firstOrNull {
            it.mnemonic.equals(upper, ignoreCase = true) && arch in it.architectures
        } ?: IsaKnowledgeBase.instructions.firstOrNull {
            it.mnemonic.equals(upper, ignoreCase = true)
        }
        if (kbMatch != null) {
            return LspInspectInfo(
                token = kbMatch.mnemonic,
                lineNumber = lineNumber,
                category = LspTokenCategory.INSTRUCTION,
                title = "${kbMatch.mnemonic} · ${kbMatch.category}",
                syntax = kbMatch.syntax,
                summaryEs = kbMatch.summaryEs,
                summaryEn = kbMatch.summaryEn,
                flagsOrWidth = "Flags: ${kbMatch.flagsAffected}",
                extraHintEs = "Ejemplo: ${kbMatch.example}",
                extraHintEn = "Example: ${kbMatch.example}",
                lineDiagnostic = lineDiag
            )
        }

        extraOpcodeDocs[upper]?.let { doc ->
            return LspInspectInfo(
                token = upper,
                lineNumber = lineNumber,
                category = LspTokenCategory.INSTRUCTION,
                title = "Instrucción $upper",
                syntax = doc.syntax,
                summaryEs = doc.summaryEs,
                summaryEn = doc.summaryEn,
                flagsOrWidth = "Flags: ${doc.flags}",
                lineDiagnostic = lineDiag
            )
        }

        // 4. Registers
        inspectRegister(upper, arch, lineNumber, lineDiag)?.let { return it }

        // 5. Compiled Symbol Table lookup
        val cleanSym = token.trimEnd(':')
        val symAddr = compiledProgram?.symbolTable?.let { MultiArchAssembler.lookupSymbol(it, cleanSym) }
        if (symAddr != null) {
            return LspInspectInfo(
                token = cleanSym,
                lineNumber = lineNumber,
                category = LspTokenCategory.SYMBOL,
                title = "Símbolo $cleanSym",
                syntax = "0x%06X ($symAddr)".format(symAddr),
                summaryEs = "Etiqueta o constante resuelta en la tabla de símbolos (2 pasadas).",
                summaryEn = "Symbol or constant resolved in two-pass symbol table.",
                flagsOrWidth = "Addr 0x%X".format(symAddr),
                lineDiagnostic = lineDiag
            )
        }

        // 6. Numeric immediate or VRAM address
        val num = MultiArchAssembler.parseNumber(token)
        if (num != null) {
            val vramNoteEs = when (num) {
                in 0xA0000L until 0xAFC80L, 0xA000L -> "VRAM VGA Modo 13h (320×200, 256 colores)."
                in 0xB8000L until 0xB8FA0L, 0xB800L -> "VRAM Modo Texto 80×25 (carácter + atributo)."
                in 0x0200L..0x05FFL -> if (arch == CpuArchitecture.MOS6502) "Framebuffer pixel 6502 ($0200–$05FF)." else null
                else -> null
            }
            val ascii = if (num in 32L..126L) " · ASCII '${num.toInt().toChar()}'" else ""
            return LspInspectInfo(
                token = token,
                lineNumber = lineNumber,
                category = LspTokenCategory.IMMEDIATE,
                title = "Valor inmediato",
                syntax = "$num (0x%X)$ascii".format(num),
                summaryEs = vramNoteEs ?: "Constante numérica evaluada en decimal y hexadecimal.",
                summaryEn = vramNoteEs ?: "Numeric constant in decimal and hexadecimal.",
                flagsOrWidth = "0x%X".format(num),
                lineDiagnostic = lineDiag
            )
        }

        // Fallback if there's an error on this line
        if (lineDiag != null) {
            return LspInspectInfo(
                token = token,
                lineNumber = lineNumber,
                category = LspTokenCategory.DIAGNOSTIC,
                title = "Alerta en L$lineNumber",
                syntax = codeOnly.trim(),
                summaryEs = lineDiag,
                summaryEn = lineDiag,
                flagsOrWidth = "L$lineNumber",
                lineDiagnostic = lineDiag
            )
        }
        return null
    }

    private fun inspectInterrupt(
        lineUpper: String,
        lines: List<String>,
        lineIdx: Int,
        lineNumber: Int,
        lineDiag: String?
    ): LspInspectInfo? {
        val ah = findRecentImmForReg(lines, lineIdx, setOf("AH", "EAX", "RAX", "AX"), isHighByte = false)
        val al = findRecentImmForReg(lines, lineIdx, setOf("AL"), isHighByte = false)

        if (Regex("\\bINT\\s+(10H|0X10)\\b").containsMatchIn(lineUpper)) {
            val fn = ah?.let { BiosInt10hCatalog.lookup(it and 0xFF) }
            return if (fn != null) {
                val modeDetail = if (fn.ahHex == 0x00 && al != null) {
                    " · Modo AL=0x%02X".format(al and 0xFF)
                } else ""
                LspInspectInfo(
                    token = "int 10h (${fn.ahLabel})",
                    lineNumber = lineNumber,
                    category = LspTokenCategory.BIOS_SERVICE,
                    title = "BIOS int 10h · ${fn.ahLabel}: ${fn.titleEs}$modeDetail",
                    syntax = "mov ah, 0x%02X ; int 10h".format(fn.ahHex),
                    summaryEs = fn.parametersEs,
                    summaryEn = "${fn.titleEn}: ${fn.parametersEs}",
                    flagsOrWidth = "Modo Real",
                    extraHintEs = "Modos compatibles: ${fn.supportedModes.joinToString { "%02Xh".format(it) }}",
                    extraHintEn = "Supported modes: ${fn.supportedModes.joinToString { "%02Xh".format(it) }}",
                    lineDiagnostic = lineDiag
                )
            } else {
                LspInspectInfo(
                    token = "int 10h",
                    lineNumber = lineNumber,
                    category = LspTokenCategory.BIOS_SERVICE,
                    title = "BIOS int 10h · Video en Modo Real",
                    syntax = "mov ah, <fn> ; int 10h",
                    summaryEs = "AH=00h modo (03h texto, 13h VGA), AH=02h cursor, AH=06h limpiar, AH=0Ch pixel, AH=0Eh teletype.",
                    summaryEn = "AH=00h mode (03h text, 13h VGA), AH=02h cursor, AH=06h clear, AH=0Ch pixel, AH=0Eh teletype.",
                    flagsOrWidth = "Modo Real",
                    extraHintEs = "Bloqueado si CR0.PE=1 (Modo Protegido).",
                    extraHintEn = "Blocked if CR0.PE=1 (Protected Mode).",
                    lineDiagnostic = lineDiag
                )
            }
        }

        if (Regex("\\bINT\\s+(21H|0X21)\\b").containsMatchIn(lineUpper)) {
            val descEs = when (ah?.and(0xFF)) {
                0x01 -> "AH=01h: Lee 1 carácter de teclado con eco (espera STDIN si está vacío) → AL."
                0x02 -> "AH=02h: Imprime el carácter ASCII en DL."
                0x09 -> "AH=09h: Imprime cadena en DS:DX terminada en '$'."
                0x0A -> "AH=0Ah: Lee línea en buffer [DX] (byte 0=max, byte 1=leídos)."
                0x4C -> "AH=4Ch: Termina el programa DOS con código de salida AL."
                else -> "AH=01h leer char, AH=02h imprimir char, AH=09h imprimir '$', AH=0Ah entrada línea, AH=4Ch salir."
            }
            return LspInspectInfo(
                token = "int 21h",
                lineNumber = lineNumber,
                category = LspTokenCategory.BIOS_SERVICE,
                title = "DOS int 21h · Servicios MS-DOS",
                syntax = "mov ah, <fn> ; int 21h",
                summaryEs = descEs,
                summaryEn = descEs,
                flagsOrWidth = "DOS / Real",
                lineDiagnostic = lineDiag
            )
        }

        if (Regex("\\bINT\\s+(16H|0X16)\\b").containsMatchIn(lineUpper)) {
            return LspInspectInfo(
                token = "int 16h",
                lineNumber = lineNumber,
                category = LspTokenCategory.BIOS_SERVICE,
                title = "BIOS int 16h · Teclado",
                syntax = "mov ah, 00h | 01h ; int 16h",
                summaryEs = "AH=00h espera tecla y devuelve ASCII en AL; AH=01h consulta buffer sin bloquear (ZF=1 si vacío).",
                summaryEn = "AH=00h waits for key into AL; AH=01h polls key buffer (ZF=1 if empty).",
                flagsOrWidth = "BIOS KBD",
                lineDiagnostic = lineDiag
            )
        }

        if (Regex("\\bINT\\s+(1AH|0X1A)\\b").containsMatchIn(lineUpper)) {
            return LspInspectInfo(
                token = "int 1Ah",
                lineNumber = lineNumber,
                category = LspTokenCategory.BIOS_SERVICE,
                title = "BIOS int 1Ah · Reloj RTC",
                syntax = "mov ah, 00h ; int 1Ah",
                summaryEs = "AH=00h devuelve los ticks del sistema (~18.2 Hz) en CX:DX.",
                summaryEn = "AH=00h returns system clock ticks in CX:DX.",
                flagsOrWidth = "BIOS RTC",
                lineDiagnostic = lineDiag
            )
        }

        if (Regex("\\bINT\\s+(0X80|80H)\\b").containsMatchIn(lineUpper)) {
            return LspInspectInfo(
                token = "int 0x80",
                lineNumber = lineNumber,
                category = LspTokenCategory.BIOS_SERVICE,
                title = "Linux x86 32-bit Syscall",
                syntax = "mov eax, <nr> ; int 0x80",
                summaryEs = "EAX=1 sys_exit, EAX=3 sys_read (STDIN), EAX=4 sys_write (EBX=fd, ECX=buf, EDX=len).",
                summaryEn = "EAX=1 sys_exit, EAX=3 sys_read (STDIN), EAX=4 sys_write (EBX=fd, ECX=buf, EDX=len).",
                flagsOrWidth = "32-bit ABI",
                lineDiagnostic = lineDiag
            )
        }
        return null
    }

    private fun inspectRegister(
        upper: String,
        arch: CpuArchitecture,
        lineNumber: Int,
        lineDiag: String?
    ): LspInspectInfo? {
        return when (arch) {
            CpuArchitecture.X86_64 -> when (upper) {
                "RAX", "EAX", "AX", "AH", "AL" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Acumulador x86 ($upper)",
                    syntax = "RAX (64b) · EAX (32b) · AX (16b) · AH/AL (8b)",
                    summaryEs = "Acumulador principal, retorno de funciones, nº syscall/función BIOS (AH) y valor de píxel/carácter (AL).",
                    summaryEn = "Primary accumulator, syscall/BIOS function (AH), pixel/char value (AL).",
                    flagsOrWidth = widthLabelX86(upper),
                    extraHintEs = if (upper == "EAX") "Escribir en EAX pone a cero los 32 bits superiores de RAX." else null,
                    extraHintEn = if (upper == "EAX") "Writing EAX zero-extends upper 32 bits of RAX." else null,
                    lineDiagnostic = lineDiag
                )
                "RBX", "EBX", "BX", "BH", "BL" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Registro Base ($upper)",
                    syntax = "RBX · EBX · BX · BH/BL",
                    summaryEs = "Registro base preservado; color/atributo en int 10h AH=09h o fd en int 0x80.",
                    summaryEn = "Base register; BIOS color/attribute or int 0x80 fd.",
                    flagsOrWidth = widthLabelX86(upper), lineDiagnostic = lineDiag
                )
                "RCX", "ECX", "CX", "CH", "CL" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Contador ($upper)",
                    syntax = "RCX · ECX · CX · CH/CL",
                    summaryEs = "Contador de bucles (LOOP, REP STOSB/MOVSB) y coordenada X en VGA AH=0Ch.",
                    summaryEn = "Loop/REP counter and VGA pixel X coordinate.",
                    flagsOrWidth = widthLabelX86(upper), lineDiagnostic = lineDiag
                )
                "RDX", "EDX", "DX", "DH", "DL" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Registro de Datos ($upper)",
                    syntax = "RDX · EDX · DX · DH/DL",
                    summaryEs = "Puntero/tamaño en syscalls, fila/columna cursor (DH/DL) y coordenada Y VGA (DX).",
                    summaryEn = "Syscall length/data, cursor DH/DL and VGA Y coordinate.",
                    flagsOrWidth = widthLabelX86(upper), lineDiagnostic = lineDiag
                )
                "RSI", "ESI", "SI", "SIL" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Índice Fuente ($upper)",
                    syntax = "RSI · ESI · SI",
                    summaryEs = "Puntero origen para LODSB/MOVSB ([DS:SI]) y arg2 en syscall x86-64.",
                    summaryEn = "Source index for LODSB/MOVSB ([DS:SI]) and x86-64 syscall arg2.",
                    flagsOrWidth = widthLabelX86(upper), lineDiagnostic = lineDiag
                )
                "RDI", "EDI", "DI", "DIL" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Índice Destino ($upper)",
                    syntax = "RDI · EDI · DI",
                    summaryEs = "Puntero destino para STOSB/MOVSB ([ES:DI]) y arg1 (fd) en syscall x86-64.",
                    summaryEn = "Destination index for STOSB/MOVSB ([ES:DI]) and syscall arg1.",
                    flagsOrWidth = widthLabelX86(upper), lineDiagnostic = lineDiag
                )
                "RSP", "ESP", "SP", "RBP", "EBP", "BP" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Puntero de Pila / Marco ($upper)",
                    syntax = "RSP/ESP/SP · RBP/EBP/BP",
                    summaryEs = "Apunta al tope de la pila (PUSH/POP/CALL/RET) o marco base actual.",
                    summaryEn = "Stack top or frame base pointer.",
                    flagsOrWidth = widthLabelX86(upper), lineDiagnostic = lineDiag
                )
                "CS", "DS", "ES", "SS" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Registro de Segmento $upper",
                    syntax = "$upper:offset -> (seg << 4) + offset",
                    summaryEs = "Segmento de 16 bits en Modo Real (ej. ES=0xA000 apunta a VRAM VGA 0xA0000).",
                    summaryEn = "16-bit Real Mode segment (e.g. ES=0xA000 maps to VGA VRAM 0xA0000).",
                    flagsOrWidth = "16-bit SEG", lineDiagnostic = lineDiag
                )
                "CR0", "CR2", "CR3", "CR4" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Registro de Control $upper",
                    syntax = "mov eax, cr0 ; or eax, 1 ; mov cr0, eax",
                    summaryEs = "Controla el modo del procesador; bit 0 (PE) activa Modo Protegido y deshabilita int 10h.",
                    summaryEn = "CPU control register; bit 0 (PE) enables Protected Mode.",
                    flagsOrWidth = "CTRL", lineDiagnostic = lineDiag
                )
                else -> {
                    val isR = Regex("^R(8|9|1[0-5])D?$").matches(upper)
                    if (!isR) null else LspInspectInfo(
                        token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                        title = "Registro extendido $upper",
                        syntax = upper,
                        summaryEs = "Registro de propósito general x86-64.",
                        summaryEn = "General-purpose x86-64 register.",
                        flagsOrWidth = if (upper.endsWith("D")) "32-bit" else "64-bit",
                        lineDiagnostic = lineDiag
                    )
                }
            }
            CpuArchitecture.ARM64 -> {
                val isX = Regex("^[XW]([0-9]|[12][0-9]|30)$").matches(upper)
                val special = upper in setOf("SP", "WSP", "LR", "FP", "XZR", "WZR")
                if (!isX && !special) null else {
                    val role = when (upper) {
                        "X0", "W0" -> "Argumento 1 / valor de retorno."
                        "X8", "W8" -> "Número de syscall para SVC #0 (64 write, 63 read, 93 exit)."
                        "LR", "X30" -> "Link Register: dirección de retorno de BL."
                        "SP", "WSP" -> "Puntero de pila (alineado a 16 bytes)."
                        "XZR", "WZR" -> "Registro cero constante (descarta escrituras)."
                        else -> "Registro ARM64 de propósito general."
                    }
                    LspInspectInfo(
                        token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                        title = "Registro ARM64 $upper",
                        syntax = "X0..X30 (64b) · W0..W30 (32b zero-ext)",
                        summaryEs = role,
                        summaryEn = role,
                        flagsOrWidth = if (upper.startsWith("W")) "32-bit" else "64-bit",
                        lineDiagnostic = lineDiag
                    )
                }
            }
            CpuArchitecture.RISCV64 -> {
                val isReg = upper in setOf(
                    "ZERO", "RA", "SP", "GP", "TP", "FP",
                    "T0", "T1", "T2", "T3", "T4", "T5", "T6",
                    "S0", "S1", "S2", "S3", "S4", "S5", "S6", "S7", "S8", "S9", "S10", "S11",
                    "A0", "A1", "A2", "A3", "A4", "A5", "A6", "A7"
                ) || Regex("^X([0-9]|[12][0-9]|3[01])$").matches(upper)
                if (!isReg) null else {
                    val role = when (upper) {
                        "ZERO", "X0" -> "Siempre vale 0 (solo lectura)."
                        "RA", "X1" -> "Dirección de retorno (JAL / RET)."
                        "SP", "X2" -> "Puntero de pila."
                        "A0", "X10" -> "Argumento 0 / valor de retorno."
                        "A7", "X17" -> "Número de servicio ECALL (1 print_int, 4 print_str, 5 read_int, 63 read, 64 write, 93 exit)."
                        else -> if (upper.startsWith("T")) "Registro temporal (caller-saved)." else "Registro RISC-V RV64I."
                    }
                    LspInspectInfo(
                        token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                        title = "Registro RISC-V $upper",
                        syntax = upper,
                        summaryEs = role,
                        summaryEn = role,
                        flagsOrWidth = "64-bit",
                        lineDiagnostic = lineDiag
                    )
                }
            }
            CpuArchitecture.MOS6502 -> when (upper) {
                "A" -> LspInspectInfo(
                    token = "A", lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Acumulador A (6502)",
                    syntax = "LDA / STA / ADC / SBC",
                    summaryEs = "Registro principal de 8 bits para aritmética, lógica y transferencias.",
                    summaryEn = "Primary 8-bit accumulator for ALU and memory transfers.",
                    flagsOrWidth = "8-bit", lineDiagnostic = lineDiag
                )
                "X", "Y" -> LspInspectInfo(
                    token = upper, lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Registro Índice $upper (6502)",
                    syntax = "LD$upper / ST$upper / IN$upper / DE$upper",
                    summaryEs = "Índice de 8 bits para direccionamiento indexado (ej. STA \$0200, $upper).",
                    summaryEn = "8-bit index register for indexed addressing.",
                    flagsOrWidth = "8-bit", lineDiagnostic = lineDiag
                )
                "SP" -> LspInspectInfo(
                    token = "SP", lineNumber = lineNumber, category = LspTokenCategory.REGISTER,
                    title = "Puntero de Pila 6502",
                    syntax = "Página 1 (\$0100–\$01FF)",
                    summaryEs = "Desplazamiento de 8 bits dentro de la página de pila \$0100.",
                    summaryEn = "8-bit offset within 6502 stack page \$0100.",
                    flagsOrWidth = "8-bit", lineDiagnostic = lineDiag
                )
                else -> null
            }
        }
    }

    private fun widthLabelX86(reg: String): String = when {
        reg.startsWith("R") -> "64-bit"
        reg.startsWith("E") -> "32-bit"
        reg.endsWith("H") || reg.endsWith("L") -> "8-bit"
        else -> "16-bit"
    }

    private fun findRecentImmForReg(
        lines: List<String>,
        lineIdx: Int,
        targetRegs: Set<String>,
        isHighByte: Boolean
    ): Int? {
        val from = (lineIdx - 6).coerceAtLeast(0)
        for (i in lineIdx downTo from) {
            val clean = stripCommentSimple(lines[i], CpuArchitecture.X86_64).trim()
            val m = Regex("\\bMOV\\s+([A-Za-z0-9]+)\\s*,\\s*([^,\\s]+)", RegexOption.IGNORE_CASE).find(clean) ?: continue
            val r = m.groupValues[1].uppercase()
            if (r in targetRegs) {
                val n = MultiArchAssembler.parseNumber(m.groupValues[2])?.toInt() ?: continue
                return if (isHighByte) (n shr 8) and 0xFF else (n and 0xFF)
            }
        }
        return null
    }

    private fun stripCommentSimple(line: String, arch: CpuArchitecture): String {
        var inQuotes: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes != null) {
                if (c == '\\') { i += 2; continue }
                if (c == inQuotes) inQuotes = null
                i++
                continue
            }
            if (c == '"' || c == '\'') { inQuotes = c; i++; continue }
            if (c == ';') return line.substring(0, i)
            if (c == '/' && i + 1 < line.length && line[i + 1] == '/') return line.substring(0, i)
            if (c == '#' && arch == CpuArchitecture.RISCV64) return line.substring(0, i)
            i++
        }
        return line
    }

    private fun isTokenChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '_' || c == '.' || c == '%' || c == '$'

    private fun extractTokenAtOffset(line: String, offset: Int): String? {
        if (line.isEmpty()) return null
        val idx = when {
            offset < line.length && isTokenChar(line[offset]) -> offset
            offset > 0 && isTokenChar(line[offset - 1]) -> offset - 1
            else -> return null
        }
        var start = idx
        while (start > 0 && isTokenChar(line[start - 1])) start--
        var end = idx + 1
        while (end < line.length && isTokenChar(line[end])) end++
        return line.substring(start, end).trim().takeIf { it.isNotEmpty() }
    }

    private fun firstMeaningfulToken(line: String): String? {
        val trimmed = line.trim()
        val afterLabel = if (trimmed.contains(':') && !trimmed.startsWith("[")) {
            val colon = trimmed.indexOf(':')
            val before = trimmed.substring(0, colon)
            if (!before.any { it.isWhitespace() }) trimmed.substring(colon + 1).trim() else trimmed
        } else trimmed
        val candidate = afterLabel.ifEmpty { trimmed }
        return candidate.split(Regex("[\\s,]+")).firstOrNull { it.isNotBlank() }
    }
}
