package com.example.asm.backend

data class BiosInt10hFunction(
    val ahHex: Int,
    val ahLabel: String,
    val titleEs: String,
    val titleEn: String,
    val parametersEs: String,
    val supportedModes: List<Int>,
    val validatedExample: String,
    val requiresRealMode: Boolean = true
)

data class VideoModeSpec(
    val modeHex: Int,
    val modeLabel: String,
    val standard: String, // "BIOS" or "VESA/VBE"
    val isGraphics: Boolean,
    val width: Int,
    val height: Int,
    val colors: Int,
    val requiresRealModeInt10h: Boolean,
    val descriptionEs: String
)

data class AsmBaseTemplate(
    val id: String,
    val category: String,
    val titleEs: String,
    val titleEn: String,
    val descriptionEs: String,
    val code: String
)

object BiosInt10hCatalog {

    val functions: List<BiosInt10hFunction> = listOf(
        BiosInt10hFunction(
            ahHex = 0x00,
            ahLabel = "AH=00h",
            titleEs = "Establecer modo de video",
            titleEn = "Set Video Mode",
            parametersEs = "AL = modo (02h texto mono, 03h texto color 80x25, 13h gráfico 320x200 256c)",
            supportedModes = listOf(0x02, 0x03, 0x13),
            validatedExample = "mov ah, 00h\nmov al, 03h\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x01,
            ahLabel = "AH=01h",
            titleEs = "Configurar forma del cursor",
            titleEn = "Set Cursor Shape",
            parametersEs = "CH = línea inicial / bit 5 oculta cursor, CL = línea final",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 01h\nmov ch, 06h\nmov cl, 07h\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x02,
            ahLabel = "AH=02h",
            titleEs = "Posicionar cursor",
            titleEn = "Set Cursor Position",
            parametersEs = "BH = página (0), DH = fila (0..24), DL = columna (0..79)",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 02h\nmov dh, 5\nmov dl, 10\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x03,
            ahLabel = "AH=03h",
            titleEs = "Leer posición del cursor",
            titleEn = "Get Cursor Position",
            parametersEs = "Retorna DH = fila actual, DL = columna actual",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 03h\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x06,
            ahLabel = "AH=06h",
            titleEs = "Desplazar arriba / Limpiar pantalla",
            titleEn = "Scroll Up / Clear Screen",
            parametersEs = "AL = líneas (0 limpia ventana), BH = atributo color",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 06h\nmov al, 0\nmov bh, 07h\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x07,
            ahLabel = "AH=07h",
            titleEs = "Desplazar ventana hacia abajo",
            titleEn = "Scroll Window Down",
            parametersEs = "AL = líneas (0 limpia ventana), BH = atributo color",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 07h\nmov al, 0\nmov bh, 07h\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x09,
            ahLabel = "AH=09h",
            titleEs = "Escribir carácter y atributo",
            titleEn = "Write Character & Attribute",
            parametersEs = "AL = carácter ASCII, BL = color, CX = repeticiones",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 09h\nmov al, '*'\nmov bl, 0Eh\nmov cx, 10\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x0A,
            ahLabel = "AH=0Ah",
            titleEs = "Escribir carácter sin atributo",
            titleEn = "Write Character Only",
            parametersEs = "AL = carácter ASCII, CX = repeticiones",
            supportedModes = listOf(0x02, 0x03),
            validatedExample = "mov ah, 0Ah\nmov al, '#'\nmov cx, 5\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x0C,
            ahLabel = "AH=0Ch",
            titleEs = "Escribir píxel en modo gráfico",
            titleEn = "Write Graphics Pixel",
            parametersEs = "AL = color VGA (0..255), CX = X (0..319), DX = Y (0..199)",
            supportedModes = listOf(0x13),
            validatedExample = "mov ah, 0Ch\nmov al, 14\nmov cx, 100\nmov dx, 80\nint 10h"
        ),
        BiosInt10hFunction(
            ahHex = 0x0E,
            ahLabel = "AH=0Eh",
            titleEs = "Escribir carácter en modo teletype",
            titleEn = "Teletype Output",
            parametersEs = "AL = carácter ASCII a imprimir y avanzar cursor",
            supportedModes = listOf(0x02, 0x03, 0x13),
            validatedExample = "mov ah, 0Eh\nmov al, 'A'\nint 10h"
        )
    )

    fun lookup(ah: Int): BiosInt10hFunction? = functions.firstOrNull { it.ahHex == ah }

    fun validateCall(ah: Int, al: Int?, activeMode: Int): String? {
        val fn = lookup(ah)
            ?: return "Función BIOS int 10h desconocida o no catalogada: AH=0x%02X.".format(ah)
        if (ah == 0x00 && al != null && VideoModeRegistry.findMode(al) == null) {
            return "Modo de video AL=0x%02X no registrado en BIOS/VESA (modos válidos: 02h, 03h, 13h).".format(al)
        }
        if (ah != 0x00 && activeMode !in fn.supportedModes) {
            return "${fn.ahLabel} (${fn.titleEs}) no es compatible con el modo activo 0x%02X.".format(activeMode)
        }
        return null
    }
}

object VideoModeRegistry {

    val modes: List<VideoModeSpec> = listOf(
        VideoModeSpec(
            modeHex = 0x02,
            modeLabel = "02h",
            standard = "BIOS",
            isGraphics = false,
            width = 80,
            height = 25,
            colors = 2,
            requiresRealModeInt10h = true,
            descriptionEs = "Modo texto 80x25 monocromo clásico de BIOS ('modo 2')."
        ),
        VideoModeSpec(
            modeHex = 0x03,
            modeLabel = "03h",
            standard = "BIOS",
            isGraphics = false,
            width = 80,
            height = 25,
            colors = 16,
            requiresRealModeInt10h = true,
            descriptionEs = "Modo texto 80x25 a 16 colores estándar de BIOS/DOS."
        ),
        VideoModeSpec(
            modeHex = 0x13,
            modeLabel = "13h",
            standard = "BIOS",
            isGraphics = true,
            width = 320,
            height = 200,
            colors = 256,
            requiresRealModeInt10h = true,
            descriptionEs = "Modo gráfico VGA lineal 320x200 con paleta de 256 colores."
        ),
        VideoModeSpec(
            modeHex = 0x101,
            modeLabel = "101h",
            standard = "VESA/VBE",
            isGraphics = true,
            width = 640,
            height = 480,
            colors = 256,
            requiresRealModeInt10h = false,
            descriptionEs = "VESA VBE 640x480 8-bit apto para framebuffer en modo protegido."
        ),
        VideoModeSpec(
            modeHex = 0x103,
            modeLabel = "103h",
            standard = "VESA/VBE",
            isGraphics = true,
            width = 800,
            height = 600,
            colors = 256,
            requiresRealModeInt10h = false,
            descriptionEs = "VESA VBE 800x600 8-bit con LFB (Linear Framebuffer)."
        ),
        VideoModeSpec(
            modeHex = 0x118,
            modeLabel = "118h",
            standard = "VESA/VBE",
            isGraphics = true,
            width = 1024,
            height = 768,
            colors = 16777216,
            requiresRealModeInt10h = false,
            descriptionEs = "VESA VBE 1024x768 24-bit TrueColor para sistemas en modo protegido."
        )
    )

    fun findMode(modeHex: Int): VideoModeSpec? = modes.firstOrNull { it.modeHex == modeHex }

    fun validateCompatibility(modeHex: Int, inProtectedMode: Boolean): String? {
        val spec = findMode(modeHex)
            ?: return "Modo de video 0x%02X no reconocido en el registro BIOS/VESA.".format(modeHex)
        if (inProtectedMode && spec.requiresRealModeInt10h) {
            return "El modo ${spec.modeLabel} requiere int 10h en Modo Real (o V86). En Modo Protegido usa VESA/VBE LFB o driver propio."
        }
        return null
    }
}

object AsmTemplatesCatalog {

    val templates: List<AsmBaseTemplate> = listOf(
        AsmBaseTemplate(
            id = "tpl_mode_03h",
            category = "Video BIOS",
            titleEs = "Cambio a Modo Texto 03h",
            titleEn = "Switch to Text Mode 03h",
            descriptionEs = "Configura modo texto 80x25 color, limpia pantalla con AH=06h y posiciona cursor.",
            code = """
                ; Cambio a Modo 03h y limpieza de pantalla (Modo Real)
                BITS 16
                section .text
                global _start
                _start:
                    mov ah, 00h     ; establecer modo video
                    mov al, 03h     ; 80x25 color
                    int 10h
                    mov ah, 06h     ; limpiar ventana
                    mov al, 0
                    mov bh, 07h
                    int 10h
                    mov ah, 02h     ; posicionar cursor
                    mov dh, 1
                    mov dl, 2
                    int 10h
                    mov ah, 0Eh     ; teletype
                    mov al, 'O'
                    int 10h
                    mov al, 'K'
                    int 10h
                    hlt
            """.trimIndent()
        ),
        AsmBaseTemplate(
            id = "tpl_write_chars_09h",
            category = "Video BIOS",
            titleEs = "Escritura de caracteres (AH=09h)",
            titleEn = "Write Repeated Characters (AH=09h)",
            descriptionEs = "Escribe caracteres con atributo de color en la posición actual del cursor.",
            code = """
                ; Escritura de caracteres con int 10h AH=09h
                BITS 16
                section .text
                global _start
                _start:
                    mov ah, 00h
                    mov al, 03h
                    int 10h
                    mov ah, 02h
                    mov dh, 0
                    mov dl, 0
                    int 10h
                    mov ah, 09h     ; escribir carácter con atributo
                    mov al, '='
                    mov bl, 0Bh     ; cyan brillante
                    mov cx, 12
                    int 10h
                    hlt
            """.trimIndent()
        ),
        AsmBaseTemplate(
            id = "tpl_mode_13h_gfx",
            category = "Gráficos VGA",
            titleEs = "Modo Gráfico 13h (320x200)",
            titleEn = "Mode 13h Graphics (320x200)",
            descriptionEs = "Activa modo 13h (256 colores) y dibuja una barra horizontal con AH=0Ch.",
            code = """
                ; Modo gráfico 13h con int 10h AH=0Ch
                BITS 16
                section .text
                global _start
                _start:
                    mov ah, 00h
                    mov al, 13h
                    int 10h
                    mov rcx, 40
                    mov rdx, 100
                    mov ah, 0Ch
                    mov al, 14      ; amarillo VGA
                line_px:
                    int 10h
                    inc rcx
                    cmp rcx, 280
                    jl line_px
                    hlt
            """.trimIndent()
        ),
        AsmBaseTemplate(
            id = "tpl_protected_mode_gdt",
            category = "Modo Protegido",
            titleEs = "Transición Real → Protegido (GDT + CR0.PE)",
            titleEn = "Real → Protected Mode Transition",
            descriptionEs = "Deshabilita interrupciones, carga GDT, activa bit PE en CR0 y prepara salto lejano.",
            code = """
                ; Transición educativa Modo Real -> Modo Protegido (32-bit)
                BITS 16
                section .data
                gdt_start:
                    dq 0                ; Descriptor nulo obligatorio
                gdt_code:
                    dw 0xFFFF           ; Límite 4GB
                    dw 0x0000
                    db 0x00
                    db 0x9A             ; Código ejecutable/lectura ring 0
                    db 0xCF
                    db 0x00
                gdt_data:
                    dw 0xFFFF
                    dw 0x0000
                    db 0x00
                    db 0x92             ; Datos lectura/escritura ring 0
                    db 0xCF
                    db 0x00
                gdt_ptr:
                    dw 23
                    dd gdt_start

                section .text
                global _start
                _start:
                    cli                 ; 1. Deshabilitar interrupciones BIOS
                    lgdt [gdt_ptr]      ; 2. Cargar tabla GDT
                    mov eax, cr0
                    or eax, 1           ; 3. Activar bit PE (bit 0 de CR0)
                    mov cr0, eax
                    mov esp, 0x90000    ; 4. Pila en modo protegido
                    jmp pm_entry        ; 5. Salto lejano a código 32-bit (en NASM real: jmp 08h:pm_entry)
                pm_entry:
                    mov ebx, 0x10       ; Selector de datos GDT
                    hlt
            """.trimIndent()
        )
    )
}
