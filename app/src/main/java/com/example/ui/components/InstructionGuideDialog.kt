package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.asm.engine.IsaKnowledgeBase
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroRose
import com.example.ui.theme.HeroViolet
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun InstructionGuideDialog(
    isSpanish: Boolean,
    onDismiss: () -> Unit,
    onLoadSampleProject: ((name: String, code: String) -> Unit)? = null
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    val sectionTitles = if (isSpanish) {
        listOf(
            "0. Objetivo",
            "1. IDE ASM",
            "2. int 10h",
            "3. Modo Video",
            "4. Real vs Prot.",
            "5. Resumen"
        )
    } else {
        listOf(
            "0. Objective",
            "1. ASM IDE",
            "2. int 10h",
            "3. Video Mode",
            "4. Real vs Prot.",
            "5. Summary"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Code,
                    contentDescription = null,
                    tint = HeroCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isSpanish) "Guía y Repaso de Ensamblador" else "Assembly Guide & Review",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(sectionTitles) { idx, label ->
                        FilterChip(
                            selected = selectedSection == idx,
                            onClick = { selectedSection = idx },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("guide_section_$idx")
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedSection) {
                        0 -> SectionObjectiveContent(isSpanish = isSpanish)
                        1 -> SectionIdeContent(isSpanish = isSpanish)
                        2 -> SectionInt10hContent(
                            isSpanish = isSpanish,
                            onLoadSampleProject = onLoadSampleProject,
                            onDismiss = onDismiss
                        )
                        3 -> SectionVideoModeContent(
                            isSpanish = isSpanish,
                            onLoadSampleProject = onLoadSampleProject,
                            onDismiss = onDismiss
                        )
                        4 -> SectionRealVsProtectedContent(isSpanish = isSpanish)
                        else -> SectionSummaryContent(
                            isSpanish = isSpanish,
                            onLoadSampleProject = onLoadSampleProject,
                            onDismiss = onDismiss
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("guide_close_button")
            ) {
                Text(if (isSpanish) "Entendido" else "Got it")
            }
        }
    )
}

@Composable
private fun SectionObjectiveContent(isSpanish: Boolean) {
    GuideHighlightBox(
        title = if (isSpanish) "OBJETIVO DE LA APK" else "APK OBJECTIVE",
        accent = HeroCyan,
        body = if (isSpanish) {
            "ASM Studio es un IDE móvil autónomo para escribir, ensamblar, enlazar, depurar en tiempo real, emular interrupciones BIOS (int 10h / int 21h) y perfilar RAM en código Ensamblador multi-arquitectura (x86-64, x86 Modo Real, ARM64, RISC-V y MOS 6502)."
        } else {
            "ASM Studio is a standalone mobile IDE to write, assemble, link, debug in real time, emulate BIOS interrupts (int 10h / int 21h), and profile RAM across multi-architecture Assembly (x86-64, x86 Real Mode, ARM64, RISC-V, and MOS 6502)."
        }
    )
    GuideStepCard(
        step = "01",
        title = if (isSpanish) "Compilación en Pantalla Dedicada" else "Dedicated Compile Screen",
        body = if (isSpanish) {
            "Al pulsar Compilar o Ejecutar, se abre una pantalla independiente con la salida estándar, pantalla virtual BIOS (02h/03h/13h), diagnósticos tocables, código máquina y símbolos."
        } else {
            "Tapping Assemble or Run opens a dedicated output screen with stdout, BIOS virtual display (02h/03h/13h), tap-to-fix diagnostics, machine bytes, and symbol table."
        }
    )
    GuideStepCard(
        step = "02",
        title = if (isSpanish) "Detector de Errores y Autocompletado" else "Error Detector & Autocomplete",
        body = if (isSpanish) {
            "Detecta errores simples de sintaxis (incluido escribir 'init 10' en lugar de 'int 10h') y sugiere instrucciones, registros y directivas mientras escribes."
        } else {
            "Catches simple syntax mistakes (including 'init 10' instead of 'int 10h') and suggests instructions, registers, and directives as you type."
        }
    )
    GuideStepCard(
        step = "03",
        title = if (isSpanish) "Depurador de RAM, Zoom y Timeline" else "RAM Debugger, Zoom & Timeline",
        body = if (isSpanish) {
            "Pellizca la pantalla para hacer zoom, marca breakpoints en líneas o comentarios ('; bp nombre') e inspecciona registros, memoria y gráfico de RAM en tiempo real."
        } else {
            "Pinch anywhere to zoom, toggle breakpoints on lines or comments ('; bp name'), and inspect live registers, hex memory, and real-time RAM usage."
        }
    )
}

@Composable
private fun SectionIdeContent(isSpanish: Boolean) {
    GuideHighlightBox(
        title = if (isSpanish) "1. IDE DE ENSAMBLADOR" else "1. ASSEMBLY IDE",
        accent = HeroCyan,
        body = if (isSpanish) {
            "Un IDE de ensamblador integra en un solo entorno las herramientas necesarias para escribir, compilar, enlazar y depurar programas de bajo nivel (ejemplos: EMU8086, NASMIDE, VisualASM, MASM/NASM)."
        } else {
            "An assembly IDE integrates the tools needed to write, assemble, link, and debug low-level programs (examples: EMU8086, NASMIDE, VisualASM, MASM/NASM)."
        }
    )
    GuideStepCard(
        step = "01",
        title = if (isSpanish) "Componentes clave de un IDE ASM" else "Core Components of an ASM IDE",
        body = if (isSpanish) {
            "• Editor de código (resaltado y autocompletado).\n• Ensamblador (traduce mnemónicos a código máquina).\n• Enlazador (resuelve etiquetas y direcciones).\n• Depurador (paso a paso, registros y memoria).\n• Emulador o DOSBox integrado."
        } else {
            "• Code editor (syntax highlighting & autocomplete).\n• Assembler (translates mnemonics into machine code).\n• Linker (resolves labels and memory addresses).\n• Debugger (stepping, registers, memory).\n• Integrated emulator or DOSBox."
        }
    )
    GuideHighlightBox(
        title = if (isSpanish) "¿Por qué DOSBox o emulador para int 10h?" else "Why DOSBox / Emulator for int 10h?",
        accent = HeroAmber,
        body = if (isSpanish) {
            "En Windows moderno el procesador corre en Modo Protegido y bloquea el acceso directo a la BIOS. Para probar int 10h se necesita DOSBox o un emulador de Modo Real como el integrado en ASM Studio."
        } else {
            "Modern Windows runs in Protected Mode and blocks direct BIOS access. Testing int 10h requires DOSBox or a Real Mode emulator like the one built into ASM Studio."
        }
    )
}

@Composable
private fun SectionInt10hContent(
    isSpanish: Boolean,
    onLoadSampleProject: ((name: String, code: String) -> Unit)?,
    onDismiss: () -> Unit
) {
    GuideHighlightBox(
        title = if (isSpanish) "2. INT 10h — INTERRUPCIÓN DE VIDEO BIOS" else "2. INT 10h — BIOS VIDEO INTERRUPT",
        accent = HeroRose,
        body = if (isSpanish) {
            "No se escribe 'init 10' ni 'init 10h'. Lo correcto es 'int 10h' (interrupción 10 hexadecimal de la BIOS). El detector de errores de la app corrige automáticamente 'init 10' a 'int 10h'."
        } else {
            "Do not write 'init 10' or 'init 10h'. The correct instruction is 'int 10h' (hex 10 BIOS interrupt). The app's syntax detector auto-fixes 'init 10' to 'int 10h'."
        }
    )
    GuideCodeCard(
        title = if (isSpanish) "Uso de registros AH y AL" else "Using AH and AL registers",
        code = """
            mov ah, 00h    ; función 00h: establecer modo de video
            mov al, 03h    ; modo 03h: texto 80x25 a color
            int 10h        ; llama a servicios de video BIOS

            mov ah, 00h
            mov al, 13h    ; modo 13h: gráfico 320x200, 256 colores
            int 10h
        """.trimIndent()
    )
    GuideStepCard(
        step = "AH",
        title = if (isSpanish) "Funciones comunes de int 10h (emuladas)" else "Common int 10h Functions (Emulated)",
        body = if (isSpanish) {
            "• AH=00h: Establecer modo de video (AL = modo).\n" +
                "• AH=01h: Configurar cursor.\n" +
                "• AH=02h: Posicionar cursor (DH=fila, DL=col).\n" +
                "• AH=03h: Leer posición del cursor.\n" +
                "• AH=06h / 07h: Desplazar ventana / limpiar pantalla.\n" +
                "• AH=09h / 0Ah: Escribir caracteres.\n" +
                "• AH=0Ch: Pintar píxel en modo 13h (CX=x, DX=y, AL=color).\n" +
                "• AH=0Eh: Escribir carácter en modo teletype."
        } else {
            "• AH=00h: Set video mode (AL = mode).\n" +
                "• AH=01h: Configure cursor.\n" +
                "• AH=02h: Set cursor position (DH=row, DL=col).\n" +
                "• AH=03h: Read cursor position.\n" +
                "• AH=06h / 07h: Scroll window / clear screen.\n" +
                "• AH=09h / 0Ah: Write characters.\n" +
                "• AH=0Ch: Plot pixel in Mode 13h (CX=x, DX=y, AL=color).\n" +
                "• AH=0Eh: Teletype character output."
        }
    )
    if (onLoadSampleProject != null) {
        Button(
            onClick = {
                onLoadSampleProject("BIOS_Video_03h", IsaKnowledgeBase.biosVideoTextTemplate())
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("guide_try_int10h_text")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(if (isSpanish) " Cargar ejemplo int 10h (Modo 03h)" else " Load int 10h Demo (Mode 03h)")
        }
    }
}

@Composable
private fun SectionVideoModeContent(
    isSpanish: Boolean,
    onLoadSampleProject: ((name: String, code: String) -> Unit)?,
    onDismiss: () -> Unit
) {
    GuideHighlightBox(
        title = if (isSpanish) "3. MODO DE VIDEO" else "3. VIDEO MODES",
        accent = HeroEmerald,
        body = if (isSpanish) {
            "Un modo de video es una configuración de pantalla solicitada a la BIOS mediante int 10h con la función AH=00h y el número de modo en AL."
        } else {
            "A video mode is a display configuration requested from the BIOS using int 10h with function AH=00h and the mode number in AL."
        }
    )
    GuideStepCard(
        step = "02h",
        title = if (isSpanish) "Modo 02h — Texto 80x25 BIOS" else "Mode 02h — 80x25 BIOS Text",
        body = if (isSpanish) {
            "Modo clásico de texto monocromo de 80 columnas por 25 filas."
        } else {
            "Classic monochrome 80-column by 25-row text display mode."
        }
    )
    GuideStepCard(
        step = "03h",
        title = if (isSpanish) "Modo 03h — Texto 80x25 a Color" else "Mode 03h — 80x25 Color Text",
        body = if (isSpanish) {
            "Modo estándar de texto 80x25 con atributos de 16 colores."
        } else {
            "Standard 80x25 text mode supporting 16 color attributes."
        }
    )
    GuideStepCard(
        step = "13h",
        title = if (isSpanish) "Modo 13h — Gráfico 320x200 (256 colores)" else "Mode 13h — 320x200 Graphics (256 colors)",
        body = if (isSpanish) {
            "Modo gráfico VGA lineal (320x200 píxeles, 256 colores). Compatible con AH=0Ch en el emulador visual de la app."
        } else {
            "Linear VGA graphics mode (320x200 pixels, 256 colors). Supported via AH=0Ch in the app's visual emulator."
        }
    )
    GuideHighlightBox(
        title = if (isSpanish) "Aclaración sobre '2' vs Dos Pasadas" else "Clarification on '2' vs Two-Pass Assembler",
        accent = HeroAmber,
        body = if (isSpanish) {
            "Cuando se menciona no limitarse a '2', se refiere al modo de video 02h para trabajar con int 10h en general (03h, 13h, etc.). Por aparte, un ensamblador de dos pasadas lee el código dos veces para registrar etiquetas primero y resolver saltos futuros después (como hace este IDE)."
        } else {
            "Not staying only on '2' refers to video mode 02h so you explore int 10h broadly (03h, 13h, etc.). Separately, a two-pass assembler scans code twice to collect labels first and resolve forward jumps second (as this IDE does)."
        }
    )
    if (onLoadSampleProject != null) {
        OutlinedButton(
            onClick = {
                onLoadSampleProject("BIOS_VGA_13h", IsaKnowledgeBase.biosVideo13hTemplate())
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("guide_try_mode_13h")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(if (isSpanish) " Probar gráfico Modo 13h" else " Try Mode 13h Graphics")
        }
    }
}

@Composable
private fun SectionRealVsProtectedContent(isSpanish: Boolean) {
    GuideStepCard(
        step = "16b",
        title = if (isSpanish) "Modo Real (16 bits · Entorno DOS)" else "Real Mode (16-bit · DOS Environment)",
        body = if (isSpanish) {
            "• Arquitectura de 16 bits.\n" +
                "• Acceso directo a la BIOS y puertos de hardware.\n" +
                "• Se puede ejecutar int 10h sin problema.\n" +
                "• Limitado a 1 MB de memoria direccionable."
        } else {
            "• 16-bit execution mode.\n" +
                "• Direct access to BIOS and hardware.\n" +
                "• int 10h works directly without restrictions.\n" +
                "• Limited to 1 MB of addressable memory."
        }
    )
    GuideStepCard(
        step = "32/64",
        title = if (isSpanish) "Modo Protegido (32/64 bits · Moderno)" else "Protected Mode (32/64-bit · Modern)",
        body = if (isSpanish) {
            "• Modo nativo de CPUs modernas con más memoria y protección por hardware.\n" +
                "• La BIOS e int 10h dejan de estar disponibles directamente.\n" +
                "• Para activarlo: configurar la GDT, activar el bit PE (bit 0) del registro CR0 y hacer un salto lejano."
        } else {
            "• Native mode of modern CPUs with large memory and hardware protection.\n" +
                "• BIOS and int 10h are no longer directly callable.\n" +
                "• Entering it requires setting up the GDT, enabling the PE bit (bit 0) in CR0, and executing a far jump."
        }
    )
    GuideHighlightBox(
        title = if (isSpanish) "Alternativas gráficas en Modo Protegido" else "Video Alternatives in Protected Mode",
        accent = HeroViolet,
        body = if (isSpanish) {
            "Si necesitas video estando en Modo Protegido (CR0.PE=1): cambia temporalmente a Modo Real o modo Virtual 8086 (V86), utiliza VESA/VBE para framebuffer lineal o escribe tu propio controlador (driver) de video."
        } else {
            "If you need graphics in Protected Mode (CR0.PE=1): switch temporarily to Real Mode or Virtual 8086 (V86) mode, use VESA/VBE linear framebuffer, or write your own video driver."
        }
    )
}

@Composable
private fun SectionSummaryContent(
    isSpanish: Boolean,
    onLoadSampleProject: ((name: String, code: String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val rows = if (isSpanish) {
        listOf(
            "IDE de ensamblador" to "Entorno para editar, compilar, enlazar y depurar código assembly",
            "int 10h" to "Interrupción de BIOS para servicios de video (no 'init 10')",
            "Modo de video" to "Configuración de pantalla pedida con AH=00h de int 10h",
            "\"2\"" to "El modo de video 02h, distinto a un ensamblador de dos pasadas",
            "Modo real" to "16 bits, límite 1 MB; permite usar int 10h directamente",
            "Modo protegido" to "32/64 bits; bloquea int 10h (requiere V86, VESA/VBE o driver)"
        )
    } else {
        listOf(
            "Assembly IDE" to "Environment to edit, assemble, link, and debug assembly code",
            "int 10h" to "BIOS interrupt for video services (never 'init 10')",
            "Video Mode" to "Screen configuration requested via AH=00h of int 10h",
            "\"2\"" to "Video mode 02h, distinct from a two-pass assembler",
            "Real Mode" to "16-bit, 1 MB limit; allows calling int 10h directly",
            "Protected Mode" to "32/64-bit; blocks int 10h (needs V86, VESA/VBE, or driver)"
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isSpanish) "5. IDEA CENTRAL DEL REPASO" else "5. CORE REVIEW TABLE",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = HeroCyan
            )
            rows.forEachIndexed { idx, (concept, meaning) ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = concept,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = HeroAmber
                    )
                    Text(
                        text = meaning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    GuideHighlightBox(
        title = if (isSpanish) "CONCLUSIÓN" else "CONCLUSION",
        accent = HeroEmerald,
        body = if (isSpanish) {
            "Un IDE de ensamblador facilita el desarrollo a bajo nivel; int 10h es la interrupción de BIOS para video (nunca 'init 10'); los modos de video (02h, 03h, 13h) se eligen con AH=00h; y en Modo Protegido no se puede invocar int 10h directamente sin modo real, V86, VESA/VBE o drivers propios."
        } else {
            "An assembly IDE streamlines low-level development; int 10h is the BIOS video interrupt (never 'init 10'); video modes (02h, 03h, 13h) are selected via AH=00h; and Protected Mode cannot invoke int 10h directly without Real Mode, V86, VESA/VBE, or custom drivers."
        }
    )

    if (onLoadSampleProject != null) {
        Button(
            onClick = {
                onLoadSampleProject("BIOS_Video_03h", IsaKnowledgeBase.biosVideoTextTemplate())
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("guide_try_summary_demo")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(if (isSpanish) " Practicar int 10h ahora" else " Practice int 10h now")
        }
    }
}

@Composable
private fun GuideHighlightBox(
    title: String,
    accent: Color,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun GuideCodeCard(
    title: String,
    code: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = HeroCyan
            )
            Text(
                text = code,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = HeroEmerald
            )
        }
    }
}

@Composable
private fun GuideStepCard(
    step: String,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = HeroAmber
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(1.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
