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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun InstructionGuideDialog(
    isSpanish: Boolean,
    onDismiss: () -> Unit
) {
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
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isSpanish) "Guía y Objetivo de ASM Studio" else "ASM Studio Guide & Objective",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isSpanish) "OBJETIVO DE LA APK" else "APK OBJECTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E5FF)
                        )
                        Text(
                            text = if (isSpanish) {
                                "ASM Studio es un IDE móvil autónomo para escribir, ensamblar, depurar en tiempo real y perfilar uso de RAM en código Ensamblador multi-arquitectura (x86-64, ARM64, RISC-V RV64I y MOS 6502) directamente en tu dispositivo, con exportación portátil a archivos .asm."
                            } else {
                                "ASM Studio is a standalone mobile IDE to write, assemble, debug in real time, and profile RAM usage across multi-architecture Assembly (x86-64, ARM64, RISC-V RV64I, MOS 6502) directly on your device, with portable .asm file export."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                GuideStepCard(
                    step = "01",
                    title = if (isSpanish) "Arquitectura y Gestión de Proyectos" else "Architecture & Project Management",
                    body = if (isSpanish) {
                        "Cambia la CPU desde el selector superior (x86, ARM, RISC-V, ASM). En el menú de carpeta o en Ajustes puedes crear un Proyecto Nuevo, Importar, Compartir o Exportar como .asm."
                    } else {
                        "Switch CPUs from the top dropdown (x86, ARM, RISC-V, ASM). From the folder menu or Settings you can create a New Project, Import, Share, or Export as .asm."
                    }
                )

                GuideStepCard(
                    step = "02",
                    title = if (isSpanish) "Sintaxis Premium y Autocompletado" else "Premium Syntax & Autocomplete",
                    body = if (isSpanish) {
                        "Instrucciones en Cyan negrita, Registros en Púrpura, Directivas en Ámbar, Hex/Inmediatos en Verde y Comentarios en Gris itálico. Usa la barra de sugerencias o la Lupa para Buscar y Reemplazar."
                    } else {
                        "Instructions in bold Cyan, Registers in Purple, Directives in Amber, Hex/Immediates in Green, and Comments in italic Gray. Use the suggestion strip or Search icon for Find & Replace."
                    }
                )

                GuideStepCard(
                    step = "03",
                    title = if (isSpanish) "Compilación Visual y Timeline" else "Visual Compile & Timeline",
                    body = if (isSpanish) {
                        "Al pulsar Compilar un escáner cyan recorre el código, las líneas válidas destellan en verde y los errores se marcan con subrayado ondulado rojo. La cinta TIMELINE permite saltar a cada ciclo ejecutado."
                    } else {
                        "Pressing Assemble sweeps a cyan scan line across the code, flashes valid lines in green, and flags errors with a red wavy underline. The TIMELINE ribbon lets you jump to executed cycles."
                    }
                )

                GuideStepCard(
                    step = "04",
                    title = if (isSpanish) "Breakpoints en Comentario y Barra Lateral" else "Comment Breakpoints & Mini Sidebar",
                    body = if (isSpanish) {
                        "Toca un número de línea para pausar la CPU, o escribe '; bp nombre' (o '// bp', '# bp') para que aparezca en la mini barra lateral derecha y puedas navegar al instante."
                    } else {
                        "Tap a line number to pause the CPU, or write '; bp name' (or '// bp', '# bp') so it appears in the right mini-sidebar for instant navigation."
                    }
                )

                GuideStepCard(
                    step = "05",
                    title = if (isSpanish) "Depurador de RAM, Zoom y FPS" else "RAM Debugger, Zoom & FPS",
                    body = if (isSpanish) {
                        "En la pestaña Memoria observa registros, volcados Hex/ASCII y el gráfico de RAM y Stack en tiempo real. Pellizca con dos dedos en cualquier pantalla para hacer zoom y activa el monitor FPS en Ajustes."
                    } else {
                        "In the Debugger tab inspect registers, Hex/ASCII dumps, and the real-time RAM & Stack chart. Pinch with two fingers anywhere to zoom, and toggle the FPS monitor in Settings."
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("guide_close_button")
            ) {
                Text(if (isSpanish) "Entendido" else "Got it")
            }
        }
    )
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
                    color = Color(0xFFFBBF24)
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
