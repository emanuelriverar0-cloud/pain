package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class PixelParticleSpec(
    val letterIndex: Int,
    val gridX: Int,
    val gridY: Int,
    val scatterOffsetX: Float,
    val scatterOffsetY: Float,
    val startDelayRatio: Float,
    val initialColor: Color
)

private val PixelPalette32Bit = listOf(
    Color(0xFF00E5FF), // Electric cyan
    Color(0xFF38BDF8), // Sky blue
    Color(0xFF3B82F6), // Cobalt
    Color(0xFF818CF8), // Indigo
    Color(0xFFC084FC), // Violet
    Color(0xFFF472B6), // Pink magenta
    Color(0xFF34D399), // Mint emerald
    Color(0xFFFBBF24)  // Gold amber
)

private val PixelGlyphs: Map<Char, List<String>> = mapOf(
    'A' to listOf(
        "01110",
        "10001",
        "10001",
        "11111",
        "10001",
        "10001",
        "10001"
    ),
    'S' to listOf(
        "01111",
        "10000",
        "10000",
        "01110",
        "00001",
        "00001",
        "11110"
    ),
    'M' to listOf(
        "10001",
        "11011",
        "10101",
        "10101",
        "10001",
        "10001",
        "10001"
    ),
    ' ' to listOf(
        "000",
        "000",
        "000",
        "000",
        "000",
        "000",
        "000"
    ),
    't' to listOf(
        "0100",
        "0100",
        "1111",
        "0100",
        "0100",
        "0101",
        "0010"
    ),
    'u' to listOf(
        "00000",
        "00000",
        "10001",
        "10001",
        "10001",
        "10011",
        "01101"
    ),
    'd' to listOf(
        "00001",
        "00001",
        "01101",
        "10011",
        "10001",
        "10001",
        "01111"
    ),
    'i' to listOf(
        "010",
        "000",
        "110",
        "010",
        "010",
        "010",
        "111"
    ),
    'o' to listOf(
        "00000",
        "00000",
        "01110",
        "10001",
        "10001",
        "10001",
        "01110"
    )
)

private fun buildBrandParticles(brand: String = "ASM Studio"): Pair<Int, List<PixelParticleSpec>> {
    val particles = mutableListOf<PixelParticleSpec>()
    var cursorX = 0
    var activeLetterIdx = 0

    brand.forEachIndexed { charIndex, ch ->
        val glyph = PixelGlyphs[ch] ?: PixelGlyphs[' ']!!
        val glyphWidth = glyph.firstOrNull()?.length ?: 3
        if (ch != ' ') {
            val letterStart = activeLetterIdx * 0.095f
            glyph.forEachIndexed { rowIdx, row ->
                row.forEachIndexed { colIdx, bit ->
                    if (bit == '1') {
                        val seed = (charIndex * 31 + rowIdx * 17 + colIdx * 13)
                        val angle = ((seed * 53) % 360) * (PI / 180.0)
                        val radius = 14f + ((seed * 19) % 20).toFloat()
                        val rowMicroStagger = (rowIdx.toFloat() / 7f) * 0.025f
                        particles += PixelParticleSpec(
                            letterIndex = activeLetterIdx,
                            gridX = cursorX + colIdx,
                            gridY = rowIdx,
                            scatterOffsetX = (cos(angle) * radius).toFloat(),
                            scatterOffsetY = (sin(angle) * radius * 0.8f).toFloat(),
                            startDelayRatio = letterStart + rowMicroStagger,
                            initialColor = PixelPalette32Bit[(seed.coerceAtLeast(0)) % PixelPalette32Bit.size]
                        )
                    }
                }
            }
            activeLetterIdx++
        }
        cursorX += glyphWidth + if (ch == ' ') 0 else 1
    }
    val totalCols = (cursorX - 1).coerceAtLeast(1)
    return totalCols to particles
}

@Composable
fun BrandRevealIntro(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeline = remember { Animatable(0f) }
    val tiltSweep = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val (totalCols, particles) = remember { buildBrandParticles("ASM Studio") }
    val density = LocalDensity.current.density

    LaunchedEffect(Unit) {
        // 3D tilt follows the step-by-step left-to-right assembly and settles level
        tiltSweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3050, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))
        )
    }

    LaunchedEffect(Unit) {
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2700, easing = LinearEasing)
        )
        delay(650)
        exitAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    val p = timeline.value
    val tiltP = tiltSweep.value
    // Smooth 3D tilt curve: tilts left-to-right as letters form step by step, then levels flat
    val tiltWave = sin(tiltP * PI).toFloat()
    val rotY = (-14f * (1f - tiltP)) + (8f * tiltWave * cos(tiltP * PI).toFloat())
    val rotX = (9f * (1f - tiltP)) - (4f * tiltWave)
    val rotZ = -1.6f * (1f - tiltP)
    val cardScale = 0.93f + 0.07f * FastOutSlowInEasing.transform((tiltP * 1.4f).coerceIn(0f, 1f))

    val glassShape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exitAlpha.value }
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0B2247),
                        Color(0xFF061126),
                        Color(0xFF02040A)
                    )
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .semantics { contentDescription = "ASM Studio" }
            .testTag("brand_reveal_intro"),
        contentAlignment = Alignment.Center
    ) {
        // Ambient deep-blue glow pools behind the glassmorphic card so frost refraction stands out
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val orbShift = (tiltP - 0.5f) * size.width * 0.08f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x551D4ED8), Color.Transparent),
                    center = Offset(cx - size.minDimension * 0.24f + orbShift, cy - size.minDimension * 0.12f),
                    radius = size.minDimension * 0.42f
                ),
                radius = size.minDimension * 0.42f,
                center = Offset(cx - size.minDimension * 0.24f + orbShift, cy - size.minDimension * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x440EA5E9), Color.Transparent),
                    center = Offset(cx + size.minDimension * 0.26f - orbShift, cy + size.minDimension * 0.12f),
                    radius = size.minDimension * 0.38f
                ),
                radius = size.minDimension * 0.38f,
                center = Offset(cx + size.minDimension * 0.26f - orbShift, cy + size.minDimension * 0.12f)
            )
        }

        // Single clean tilted glassmorphism container showing only "ASM Studio"
        BoxWithConstraints(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .height(148.dp)
                .graphicsLayer {
                    cameraDistance = 14f * density
                    rotationX = rotX
                    rotationY = rotY
                    rotationZ = rotZ
                    scaleX = cardScale
                    scaleY = cardScale
                    alpha = (p * 10f).coerceIn(0f, 1f)
                }
                .clip(glassShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0x28FFFFFF),
                            Color(0x1438BDF8),
                            Color(0x1E0A1933)
                        )
                    )
                )
                .border(
                    width = 1.25.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0x70E0F2FE),
                            Color(0x2260A5FA),
                            Color(0x4593C5FD)
                        )
                    ),
                    shape = glassShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Specular diagonal glass sheen sweeping across the frosted surface
                val sheenX = size.width * (-0.3f + tiltP * 1.6f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x1CFFFFFF),
                            Color.Transparent
                        ),
                        start = Offset(sheenX - size.width * 0.25f, 0f),
                        end = Offset(sheenX + size.width * 0.25f, size.height)
                    ),
                    size = size
                )

                // Top glass inner rim highlight
                drawRoundRect(
                    color = Color(0x28FFFFFF),
                    topLeft = Offset(2f, 2f),
                    size = Size(size.width - 4f, 2f),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                val totalRows = 7
                val usableW = size.width * 0.82f
                val usableH = size.height * 0.44f
                val pixelSize = minOf(usableW / totalCols.toFloat(), usableH / totalRows.toFloat())
                val gridW = pixelSize * totalCols
                val gridH = pixelSize * totalRows
                val originX = (size.width - gridW) * 0.5f
                val originY = (size.height - gridH) * 0.5f
                val blockSize = pixelSize * 0.90f

                for (particle in particles) {
                    val letterWindow = 0.21f
                    val rawT = ((p - particle.startDelayRatio) / letterWindow).coerceIn(0f, 1f)
                    if (rawT <= 0.005f) continue

                    // Sub-phase 1 (0..0.72): multi-color 32-bit particles assemble that letter's pixel grid
                    val convergeT = (rawT / 0.72f).coerceIn(0f, 1f)
                    val moveT = FastOutSlowInEasing.transform(convergeT)
                    val particleAlpha = (convergeT * 3.5f).coerceIn(0f, 1f)

                    val targetX = originX + particle.gridX * pixelSize
                    val targetY = originY + particle.gridY * pixelSize
                    val currentX = targetX + particle.scatterOffsetX * pixelSize * 0.36f * (1f - moveT)
                    val currentY = targetY + particle.scatterOffsetY * pixelSize * 0.36f * (1f - moveT)

                    // Sub-phase 2 (0.72..1.0): once that letter has formed, turn its pixels crisp white
                    val whiteBlend = ((rawT - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    val fillColor = lerp(particle.initialColor, Color.White, whiteBlend)
                        .copy(alpha = particleAlpha)

                    // Soft halo while converging or locking white
                    if (whiteBlend > 0.1f) {
                        drawRect(
                            color = Color.White.copy(alpha = 0.14f * whiteBlend * particleAlpha),
                            topLeft = Offset(currentX - pixelSize * 0.12f, currentY - pixelSize * 0.12f),
                            size = Size(blockSize + pixelSize * 0.24f, blockSize + pixelSize * 0.24f),
                            style = Fill
                        )
                    }

                    // Crisp 32-bit pixel block
                    val animatedSize = blockSize * (0.65f + 0.35f * moveT)
                    val offsetPad = (blockSize - animatedSize) * 0.5f
                    drawRect(
                        color = fillColor,
                        topLeft = Offset(currentX + offsetPad, currentY + offsetPad),
                        size = Size(animatedSize, animatedSize),
                        style = Fill
                    )

                    // Subtle 32-bit pixel bevel highlight on top edge of each block
                    if (whiteBlend > 0.5f) {
                        drawRect(
                            color = Color(0xFFE2E8F0).copy(alpha = 0.45f * particleAlpha),
                            topLeft = Offset(currentX + offsetPad, currentY + offsetPad + animatedSize * 0.78f),
                            size = Size(animatedSize, animatedSize * 0.22f),
                            style = Fill
                        )
                    }
                }
            }
        }
    }
}
