package com.example.asm.engine

import com.example.asm.model.CpuArchitecture
import com.example.asm.model.InstructionSpec
import com.example.asm.model.ShortcutSpec
import com.example.asm.model.SkillChallenge
import com.example.asm.model.SkillDifficulty

object IsaKnowledgeBase {

    val instructions: List<InstructionSpec> = listOf(
        // x86-64
        InstructionSpec("MOV", "MOV dst, src", "Transferencia", "Copia el valor de src en dst.", "Copies src value into dst.", "Ninguna", "mov rax, 42", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64)),
        InstructionSpec("ADD", "ADD dst, src1 [, src2]", "Aritmética", "Suma operandos y guarda el resultado en dst.", "Adds operands and stores result in dst.", "Z, N, C, O", "add rax, rbx", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64)),
        InstructionSpec("SUB", "SUB dst, src1 [, src2]", "Aritmética", "Resta el operando fuente del destino.", "Subtracts source from destination.", "Z, N, C, O", "sub rcx, 1", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64)),
        InstructionSpec("MUL", "MUL [dst,] src", "Aritmética", "Multiplicación entera sin signo.", "Unsigned integer multiplication.", "C, O", "mul rbx", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64)),
        InstructionSpec("XOR", "XOR dst, src", "Lógica", "Operación OR exclusiva bit a bit; xor r, r limpia a 0.", "Bitwise exclusive OR; xor r, r zeros register.", "Z, N", "xor rax, rax", setOf(CpuArchitecture.X86_64, CpuArchitecture.RISCV64)),
        InstructionSpec("CMP", "CMP op1, op2", "Comparación", "Compara op1 - op2 y actualiza banderas sin guardar.", "Compares op1 - op2 and updates flags.", "Z, N, C, O", "cmp rcx, 0", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.MOS6502)),
        InstructionSpec("JMP", "JMP label", "Control", "Salto incondicional a la etiqueta indicada.", "Unconditional jump to target label.", "Ninguna", "jmp loop_start", setOf(CpuArchitecture.X86_64, CpuArchitecture.MOS6502)),
        InstructionSpec("JE", "JE / JZ label", "Control", "Salta si la bandera Zero (ZF) está activa.", "Jumps if Zero flag (ZF) is set.", "Ninguna", "je done", setOf(CpuArchitecture.X86_64)),
        InstructionSpec("JNE", "JNE / JNZ label", "Control", "Salta si la bandera Zero (ZF) es 0.", "Jumps if Zero flag (ZF) is clear.", "Ninguna", "jne loop", setOf(CpuArchitecture.X86_64)),
        InstructionSpec("PUSH", "PUSH src", "Pila", "Decrementa RSP y empuja el valor a la pila.", "Decrements RSP and pushes value onto stack.", "Ninguna", "push rax", setOf(CpuArchitecture.X86_64)),
        InstructionSpec("POP", "POP dst", "Pila", "Extrae el tope de la pila en dst e incrementa RSP.", "Pops stack top into dst and increments RSP.", "Ninguna", "pop rbx", setOf(CpuArchitecture.X86_64)),
        InstructionSpec("CALL", "CALL label", "Subrutina", "Guarda dirección de retorno en pila y salta a label.", "Pushes return address and jumps to label.", "Ninguna", "call calc_sum", setOf(CpuArchitecture.X86_64)),
        InstructionSpec("RET", "RET", "Subrutina", "Retorna de una subrutina al llamador.", "Returns from subroutine to caller.", "Ninguna", "ret", setOf(CpuArchitecture.X86_64, CpuArchitecture.ARM64, CpuArchitecture.RISCV64)),
        InstructionSpec("SYSCALL", "SYSCALL", "Sistema", "Invoca llamada al sistema (RAX=1 write, 10 print_int, 60 exit).", "Invokes OS syscall (RAX=1 write, 10 print_int, 60 exit).", "Ninguna", "syscall", setOf(CpuArchitecture.X86_64)),
        InstructionSpec("INT", "INT 10h | 21h | 0x80", "BIOS / Sistema", "Interrupción software: 10h Video BIOS (AH=00h modo, 02h cursor, 0Eh teletype, 0Ch pixel), 21h DOS.", "Software interrupt: 10h BIOS Video (AH=00h mode, 02h cursor, 0Eh teletype, 0Ch pixel), 21h DOS.", "Ninguna", "int 10h", setOf(CpuArchitecture.X86_64)),

        // ARM64
        InstructionSpec("LDR", "LDR Xt, [Xn, #off]", "Memoria", "Carga una palabra desde memoria hacia el registro Xt.", "Loads value from memory address into Xt.", "Ninguna", "ldr x1, [x0, #0]", setOf(CpuArchitecture.ARM64)),
        InstructionSpec("STR", "STR Xt, [Xn, #off]", "Memoria", "Almacena el registro Xt en la dirección de memoria.", "Stores Xt value into memory address.", "Ninguna", "str x1, [x0, #8]", setOf(CpuArchitecture.ARM64)),
        InstructionSpec("ADR", "ADR Xd, label", "Memoria", "Carga la dirección efectiva de una etiqueta en Xd.", "Loads label address into Xd.", "Ninguna", "adr x1, msg", setOf(CpuArchitecture.ARM64)),
        InstructionSpec("B.EQ", "B.EQ label", "Control", "Salta en ARM64 si Z == 1.", "Branches in ARM64 if Z == 1.", "Ninguna", "b.eq exit_ok", setOf(CpuArchitecture.ARM64)),
        InstructionSpec("B.NE", "B.NE label", "Control", "Salta en ARM64 si Z == 0.", "Branches in ARM64 if Z == 0.", "Ninguna", "b.ne loop", setOf(CpuArchitecture.ARM64)),
        InstructionSpec("BL", "BL label", "Subrutina", "Salta a subrutina guardando retorno en LR (X30).", "Branches with link, saving return address in LR.", "Ninguna", "bl multiply_fn", setOf(CpuArchitecture.ARM64)),
        InstructionSpec("SVC", "SVC #0", "Sistema", "Supervisor Call (X8=64 write, 100 print_int, 93 exit).", "Supervisor Call (X8=64 write, 100 print_int, 93 exit).", "Ninguna", "svc #0", setOf(CpuArchitecture.ARM64)),

        // RISC-V
        InstructionSpec("LI", "LI rd, imm", "Transferencia", "Carga inmediato de 64 bits en el registro rd.", "Loads immediate constant into rd.", "Ninguna", "li a0, 10", setOf(CpuArchitecture.RISCV64)),
        InstructionSpec("LA", "LA rd, label", "Memoria", "Carga la dirección de la etiqueta en rd.", "Loads address of label into rd.", "Ninguna", "la a1, banner", setOf(CpuArchitecture.RISCV64)),
        InstructionSpec("ADDI", "ADDI rd, rs1, imm", "Aritmética", "Suma inmediato al registro rs1 y guarda en rd.", "Adds immediate to rs1 and stores in rd.", "Ninguna", "addi t0, t0, 1", setOf(CpuArchitecture.RISCV64)),
        InstructionSpec("LW", "LW rd, off(rs1)", "Memoria", "Carga palabra de 32 bits desde memoria.", "Loads 32-bit word from memory.", "Ninguna", "lw t1, 0(sp)", setOf(CpuArchitecture.RISCV64)),
        InstructionSpec("SW", "SW rs2, off(rs1)", "Memoria", "Almacena palabra de 32 bits en memoria.", "Stores 32-bit word to memory.", "Ninguna", "sw a0, 0(sp)", setOf(CpuArchitecture.RISCV64)),
        InstructionSpec("BEQ", "BEQ rs1, rs2, label", "Control", "Salta si rs1 es igual a rs2.", "Branches if rs1 equals rs2.", "Ninguna", "beq t0, t1, done", setOf(CpuArchitecture.RISCV64, CpuArchitecture.MOS6502)),
        InstructionSpec("BNE", "BNE rs1, rs2, label", "Control", "Salta si rs1 es distinto de rs2.", "Branches if rs1 not equal to rs2.", "Ninguna", "bne t0, zero, loop", setOf(CpuArchitecture.RISCV64, CpuArchitecture.MOS6502)),
        InstructionSpec("JAL", "JAL rd, label", "Subrutina", "Salta y guarda PC+4 en rd.", "Jumps and links return address in rd.", "Ninguna", "jal ra, helper", setOf(CpuArchitecture.RISCV64)),
        InstructionSpec("ECALL", "ECALL", "Sistema", "Llamada al entorno (a7=1 int, 4 str, 64 write, 93/10 exit).", "Environment call (a7=1 int, 4 str, 64 write, 93/10 exit).", "Ninguna", "ecall", setOf(CpuArchitecture.RISCV64)),

        // MOS 6502
        InstructionSpec("LDA", "LDA #\$nn | \$addr", "Transferencia", "Carga el acumulador A con inmediato o memoria.", "Loads Accumulator A with immediate or memory.", "N, Z", "lda #\$2A", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("LDX", "LDX #\$nn | \$addr", "Transferencia", "Carga el registro índice X.", "Loads Index Register X.", "N, Z", "ldx #\$00", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("STA", "STA \$addr [, X]", "Memoria", "Almacena el acumulador A en memoria (\$0200+ pantalla).", "Stores Accumulator A into memory (\$0200+ framebuffer).", "Ninguna", "sta \$0200, X", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("ADC", "ADC #\$nn | \$addr", "Aritmética", "Suma con acarreo al acumulador A.", "Add with carry to Accumulator A.", "N, V, Z, C", "adc #\$01", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("INX", "INX", "Aritmética", "Incrementa el registro X en 1.", "Increments X register by 1.", "N, Z", "inx", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("DEX", "DEX", "Aritmética", "Decrementa el registro X en 1.", "Decrements X register by 1.", "N, Z", "dex", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("JSR", "JSR label", "Subrutina", "Salta a subrutina guardando retorno en pila.", "Jumps to subroutine pushing return PC.", "Ninguna", "jsr draw_row", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("RTS", "RTS", "Subrutina", "Retorna de subrutina 6502.", "Returns from 6502 subroutine.", "Ninguna", "rts", setOf(CpuArchitecture.MOS6502)),
        InstructionSpec("BRK", "BRK", "Sistema", "Detiene la ejecución del procesador 6502.", "Halts 6502 processor execution.", "Ninguna", "brk", setOf(CpuArchitecture.MOS6502))
    )

    val shortcuts: List<ShortcutSpec> = listOf(
        ShortcutSpec("Ctrl + B", "Compilar Ensamblador", "Assemble Program", "Ejecuta el ensamblador de dos pasadas y genera código máquina.", "Runs two-pass assembler and emits machine code.", "Compilación"),
        ShortcutSpec("F5", "Ejecutar / Continuar", "Run / Continue", "Inicia o reanuda la VM hasta breakpoint o HLT/EXIT.", "Starts or resumes VM until breakpoint or exit.", "Depuración"),
        ShortcutSpec("F10", "Paso a Paso (Step)", "Step Instruction", "Ejecuta exactamente 1 instrucción y actualiza registros/RAM.", "Executes 1 instruction and updates live registers/RAM.", "Depuración"),
        ShortcutSpec("Ctrl + /", "Comentar Línea", "Toggle Comment", "Inserta o quita el prefijo de comentario según la arquitectura.", "Toggles architecture-specific comment prefix on active line.", "Edición"),
        ShortcutSpec("Ctrl + D", "Duplicar Línea", "Duplicate Line", "Clona la línea actual debajo del cursor.", "Duplicates current line right below cursor.", "Edición"),
        ShortcutSpec("Alt + F", "Alinear Columnas", "Format Columns", "Formatea etiquetas, opcodes y comentarios en columnas limpias.", "Aligns labels, opcodes, and inline comments cleanly.", "Productividad"),
        ShortcutSpec("Tab / ⇧", "Indentación Rápida", "Quick Indent", "Inserta espacios de tabulación configurados en Ajustes.", "Inserts configured tab spaces from Settings.", "Productividad")
    )

    val challenges: List<SkillChallenge> = listOf(
        SkillChallenge(
            id = "ch_x64_fib",
            architecture = CpuArchitecture.X86_64,
            titleEs = "Fibonacci en Registros",
            titleEn = "Register Fibonacci",
            difficulty = SkillDifficulty.BASIC,
            xpReward = 150,
            objectiveEs = "Calcula el 8.º número de Fibonacci (21) en el registro RAX antes de terminar.",
            objectiveEn = "Compute the 8th Fibonacci number (21) in register RAX before exit.",
            hintEs = "Usa RBX=0, RAX=1 y un bucle con RCX=7 donde sumes y intercambies valores.",
            hintEn = "Use RBX=0, RAX=1 and loop RCX=7 times adding and swapping values.",
            starterCode = """
                ; Reto: Fibonacci(8) -> RAX = 21
                section .text
                global _start
                _start:
                    mov rbx, 0      ; F(0)
                    mov rax, 1      ; F(1)
                    mov rcx, 7      ; iteraciones restantes
                fib_loop:
                    mov rdx, rax
                    add rax, rbx
                    mov rbx, rdx
                    dec rcx
                    cmp rcx, 0
                    jne fib_loop
                    mov rdi, rax
                    mov rax, 10     ; sys_print_int
                    syscall
                    mov rax, rdi    ; restaura RAX=21
                    mov rdi, 0
                    hlt
            """.trimIndent(),
            expectedRegisterCheck = "RAX" to 21L
        ),
        SkillChallenge(
            id = "ch_arm_sum",
            architecture = CpuArchitecture.ARM64,
            titleEs = "Acumulador ARM64",
            titleEn = "ARM64 Loop Accumulator",
            difficulty = SkillDifficulty.BASIC,
            xpReward = 180,
            objectiveEs = "Suma los enteros del 1 al 10 y deja el resultado (55) en X0.",
            objectiveEn = "Sum integers 1 through 10 and leave the result (55) in X0.",
            hintEs = "Inicializa X0=0, X1=10; suma X1 en X0 y decrementa X1 hasta llegar a 0.",
            hintEn = "Initialize X0=0, X1=10; add X1 to X0 and decrement X1 until 0.",
            starterCode = """
                // Reto ARM64: Suma 1..10 -> X0 = 55
                .text
                .global _start
                _start:
                    mov x0, #0
                    mov x1, #10
                loop_sum:
                    add x0, x0, x1
                    sub x1, x1, #1
                    cmp x1, #0
                    b.ne loop_sum
                    mov x8, #100    // print_int(X0)
                    svc #0
                    hlt
            """.trimIndent(),
            expectedRegisterCheck = "X0" to 55L
        ),
        SkillChallenge(
            id = "ch_rv_factorial",
            architecture = CpuArchitecture.RISCV64,
            titleEs = "Factorial en RISC-V",
            titleEn = "RISC-V Factorial",
            difficulty = SkillDifficulty.INTERMEDIATE,
            xpReward = 240,
            objectiveEs = "Calcula 5! (120) en el registro a0 usando instrucciones MUL y BNE.",
            objectiveEn = "Compute 5! (120) in register a0 using MUL and BNE.",
            hintEs = "Inicia a0=1, t0=5; multiplica a0 por t0 y resta 1 a t0 mientras t0 != zero.",
            hintEn = "Start a0=1, t0=5; multiply a0 by t0 and decrement t0 while t0 != zero.",
            starterCode = """
                # Reto RISC-V: 5! -> a0 = 120
                .text
                .globl _start
                _start:
                    li a0, 1
                    li t0, 5
                fact_loop:
                    mul a0, a0, t0
                    addi t0, t0, -1
                    bne t0, zero, fact_loop
                    li a7, 1        # print_int(a0)
                    ecall
                    ebreak
            """.trimIndent(),
            expectedRegisterCheck = "A0" to 120L
        ),
        SkillChallenge(
            id = "ch_6502_pixel",
            architecture = CpuArchitecture.MOS6502,
            titleEs = "Matriz LED 6502",
            titleEn = "6502 Pixel Matrix",
            difficulty = SkillDifficulty.ADVANCED,
            xpReward = 300,
            objectiveEs = "Pinta un patrón en el framebuffer ($0200-$020F) escribiendo el color $06 en $0200.",
            objectiveEn = "Paint a pattern in the 6502 framebuffer ($0200-$020F) writing color $06 at $0200.",
            hintEs = "Usa LDA #$06 y STA $0200, X dentro de un bucle con INX.",
            hintEn = "Use LDA #$06 and STA $0200, X in a loop with INX.",
            starterCode = $$"""
                ; Reto 6502: Framebuffer en $0200
                .org $0600
                start:
                    ldx #$00
                    lda #$06
                paint:
                    sta $0200, X
                    clc
                    adc #$01
                    inx
                    cpx #$20
                    bne paint
                    brk
            """.trimIndent(),
            expectedMemoryCheck = 0x0200L to 0x06.toByte()
        )
    )

    fun starterTemplate(arch: CpuArchitecture): String = when (arch) {
        CpuArchitecture.X86_64 -> """
            ; ASM Studio — x86-64 (Intel Syntax)
            section .data
                msg db "Hola ASM Studio!", 10
                msg_len equ 17

            section .text
            global _start

            _start:
                mov rax, 1          ; sys_write
                mov rdi, 1          ; stdout
                lea rsi, [msg]      ; puntero al mensaje
                mov rdx, msg_len    ; longitud
                syscall

                mov rbx, 7
                mov rcx, 6
                imul rbx, rcx       ; rbx = 42
                mov rdi, rbx
                mov rax, 10         ; print_int(42)
                syscall

                mov rax, 60         ; sys_exit
                mov rdi, 0
                syscall
        """.trimIndent()

        CpuArchitecture.ARM64 -> """
            // ASM Studio — ARM64 (AArch64)
            .data
            banner:
                .asciz "ARM64 listo!\n"

            .text
            .global _start

            _start:
                mov x0, #1          // stdout
                adr x1, banner      // puntero a cadena
                mov x2, #13         // bytes
                mov x8, #64         // write syscall
                svc #0

                mov x3, #16
                mov x4, #26
                add x0, x3, x4      // x0 = 42
                mov x8, #100        // print_int
                svc #0

                mov x0, #0
                mov x8, #93         // exit
                svc #0
        """.trimIndent()

        CpuArchitecture.RISCV64 -> """
            # ASM Studio — RISC-V (RV64I)
            .data
            hello:
                .asciz "RISC-V activo!\n"

            .text
            .globl _start

            _start:
                la a0, hello
                li a7, 4            # print_string
                ecall

                li t0, 15
                li t1, 27
                add a0, t0, t1      # a0 = 42
                li a7, 1            # print_int
                ecall

                li a0, 0
                li a7, 93           # exit
                ecall
        """.trimIndent()

        CpuArchitecture.MOS6502 -> $$"""
            ; ASM Studio — MOS 6502 (8-bit + Pixel Buffer $0200)
            .org $0600

            init:
                ldx #$00
                lda #$01
            draw_loop:
                sta $0200, X        ; escribe pixel en $0200+X
                clc
                adc #$03
                inx
                cpx #$40
                bne draw_loop

                lda #$41            ; 'A'
                sta $FF00           ; puerto serial stdout
                lda #$2B            ; '+'
                sta $FF00
                brk
        """.trimIndent()
    }

    fun biosVideoTextTemplate(): String = """
        ; BIOS int 10h — Modo Texto 03h (80x25 Color) en Modo Real
        BITS 16
        section .data
            saludo db "BIOS int 10h OK!", 0

        section .text
        global _start
        _start:
            mov ah, 00h         ; AH=00h: establecer modo de video
            mov al, 03h         ; AL=03h: texto 80x25 a color
            int 10h

            mov ah, 02h         ; AH=02h: posicionar cursor
            mov dh, 2           ; fila 2
            mov dl, 4           ; columna 4
            int 10h

            lea rsi, [saludo]
            mov ah, 0Eh         ; AH=0Eh: teletype BIOS
        print_loop:
            mov al, byte ptr [rsi]
            cmp al, 0
            je done
            int 10h
            inc rsi
            jmp print_loop
        done:
            hlt
    """.trimIndent()

    fun biosVideo13hTemplate(): String = """
        ; BIOS int 10h — Modo Gráfico 13h (320x200, 256 colores)
        BITS 16
        section .text
        global _start
        _start:
            mov ah, 00h         ; AH=00h: establecer modo de video
            mov al, 13h         ; AL=13h: gráfico 320x200 256 colores
            int 10h

            mov rcx, 20         ; X inicial
            mov rdx, 40         ; Y inicial
            mov ah, 0Ch         ; AH=0Ch: pintar pixel VGA
            mov al, 11          ; color cyan VGA
        draw_diag:
            int 10h
            inc rcx
            inc rdx
            cmp rcx, 180
            jl draw_diag
            hlt
    """.trimIndent()
}
