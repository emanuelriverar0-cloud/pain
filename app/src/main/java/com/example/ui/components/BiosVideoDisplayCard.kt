package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.asm.model.BiosVideoState
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroRose
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BiosVideoDisplayCard(
    biosVideo: BiosVideoState,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    val modeLabel = when (biosVideo.mode) {
        0x02 -> if (isSpanish) "Modo 02h · Texto 80x25" else "Mode 02h · Text 80x25"
        0x03 -> if (isSpanish) "Modo 03h · Texto 80x25 Color" else "Mode 03h · Color Text 80x25"
        0x13 -> if (isSpanish) "Modo 13h · 320x200 256c" else "Mode 13h · 320x200 256c"
        else -> "Modo %02Xh".format(biosVideo.mode)
    }

    HeroGlassCard(
        borderColor = if (biosVideo.realModeActive) HeroCyan.copy(alpha = 0.55f) else HeroRose.copy(alpha = 0.65f),
        modifier = modifier.testTag("bios_video_display_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Tv, contentDescription = null, tint = HeroCyan, modifier = Modifier.size(20.dp))
                Text(
                    text = if (isSpanish) "Pantalla BIOS (int 10h)" else "BIOS Video (int 10h)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Cursor (${biosVideo.cursorRow},${biosVideo.cursorCol})",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BiosBadge(
                text = modeLabel,
                color = HeroCyan
            )
            BiosBadge(
                text = if (biosVideo.realModeActive) {
                    if (isSpanish) "Modo Real 16-bit" else "16-bit Real Mode"
                } else {
                    if (isSpanish) "Modo Protegido (CR0.PE=1)" else "Protected Mode (CR0.PE=1)"
                },
                color = if (biosVideo.realModeActive) HeroEmerald else HeroRose
            )
            biosVideo.lastFunction?.let { fn ->
                BiosBadge(text = fn, color = HeroAmber)
            }
        }

        Spacer(Modifier.height(8.dp))

        if (biosVideo.mode == 0x13) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bios_vga_13h_canvas")
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(320f / 200f)
                        .background(Color.Black)
                ) {
                    val cellW = (size.width / 320f).coerceAtLeast(1f)
                    val cellH = (size.height / 200f).coerceAtLeast(1f)
                    biosVideo.pixels13h.forEach { (idx, colorIdx) ->
                        val px = idx % 320
                        val py = idx / 320
                        drawRect(
                            color = vgaPaletteColor(colorIdx),
                            topLeft = Offset(px * cellW, py * cellH),
                            size = Size(cellW + 0.5f, cellH + 0.5f)
                        )
                    }
                }
            }
        } else {
            val textAccent = if (biosVideo.mode == 0x02) Color(0xFFB4F8C8) else HeroCyan
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF070B12),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bios_vga_text_screen")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (biosVideo.textRows.isEmpty()) {
                        Text(
                            text = if (isSpanish) "Pantalla de texto limpia (${modeLabel})_" else "Text screen cleared (${modeLabel})_",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = textAccent.copy(alpha = 0.7f)
                        )
                    } else {
                        val visibleRows = biosVideo.textRows.take(12)
                        visibleRows.forEachIndexed { rIdx, rowText ->
                            val lineStr = if (biosVideo.cursorVisible && rIdx == biosVideo.cursorRow) {
                                "$rowText▌"
                            } else {
                                rowText.ifEmpty { " " }
                            }
                            Text(
                                text = lineStr,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = textAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BiosBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun vgaPaletteColor(index: Int): Color {
    val base16 = listOf(
        Color(0xFF000000), Color(0xFF0000AA), Color(0xFF00AA00), Color(0xFF00AAAA),
        Color(0xFFAA0000), Color(0xFFAA00AA), Color(0xFFAA5500), Color(0xFFAAAAAA),
        Color(0xFF555555), Color(0xFF5555FF), Color(0xFF55FF55), Color(0xFF55FFFF),
        Color(0xFFFF5555), Color(0xFFFF55FF), Color(0xFFFFFF55), Color(0xFFFFFFFF)
    )
    val safe = index and 0xFF
    if (safe < 16) return base16[safe]
    val r = ((safe * 73) % 256)
    val g = ((safe * 151) % 256)
    val b = ((safe * 211) % 256)
    return Color(r / 255f, g / 255f, b / 255f)
}
