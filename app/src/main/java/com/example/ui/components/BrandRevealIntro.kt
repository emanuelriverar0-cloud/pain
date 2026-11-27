package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroObsidian
import com.example.ui.theme.HeroTextMuted
import com.example.ui.theme.HeroTextPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BrandRevealIntro(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTitle = "ASM Studio"
    val snakeProgress = remember { Animatable(0f) }
    val letterProgress = remember { Animatable(0f) }
    val spiderProgress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }

    var oLetterRectInText by remember { mutableStateOf<Rect?>(null) }
    var textTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }
    var boxTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(Unit) {
        // 1. Curved snake lines slithering from the 4 window walls toward the center
        val snakeJob = launch {
            snakeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
            )
        }
        delay(520)
        // 2. Letter-by-letter reveal of "ASM Studio"
        val letterJob = launch {
            letterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1100, easing = LinearEasing)
            )
        }
        letterJob.join()
        snakeJob.join()

        // 3. Minimalist spider emerges out of the 'o' in "Studio"
        spiderProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
        )
        delay(550)

        // 4. Smooth fade out into the editor
        exitAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { boxTopLeftInRoot = it.positionInRoot() }
            .graphicsLayer { alpha = exitAlpha.value }
            .background(HeroObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .testTag("brand_reveal_intro"),
        contentAlignment = Alignment.Center
    ) {
        // Canvas layer: Snake paths from window walls + Minimalist center logo + Spider emerging from 'o'
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Capture root-relative offset cleanly via DrawScope size
                }
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            drawSnakeWallLines(
                w = w,
                h = h,
                cx = cx,
                cy = cy,
                progress = snakeProgress.value
            )

            // Center minimalist emblem ring formed as snakes converge
            val ringProgress = ((snakeProgress.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
            if (ringProgress > 0f) {
                val radius = (minOf(w, h) * 0.20f).coerceIn(72f, 130f)
                drawArc(
                    color = HeroCyan.copy(alpha = 0.28f * ringProgress),
                    startAngle = -90f,
                    sweepAngle = 360f * ringProgress,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius - 14f),
                    size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                )
            }

            // Spider emerging directly from the 'o' of "Studio"
            val sp = spiderProgress.value
            if (sp > 0f) {
                val oRect = oLetterRectInText
                val origin = if (oRect != null) {
                    Offset(
                        x = cx + (oRect.center.x - (textWidthEstimate(oRect) / 2f)),
                        y = cy - 4f
                    )
                } else {
                    Offset(cx + 88f, cy - 4f)
                }
                val exactOrigin = if (oRect != null && textTopLeftInRoot != Offset.Zero) {
                    Offset(
                        x = (textTopLeftInRoot.x - boxTopLeftInRoot.x) + oRect.center.x,
                        y = (textTopLeftInRoot.y - boxTopLeftInRoot.y) + oRect.center.y
                    )
                } else {
                    origin
                }
                drawMinimalistSpider(origin = exactOrigin, progress = sp)
            }
        }

        // Center Typography: Letter-by-letter "ASM Studio"
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box {
                // Hidden full string to lock exact centered layout & capture exact 'o' bounding box
                Text(
                    text = appTitle,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 34.sp,
                    letterSpacing = 1.sp,
                    color = Color.Transparent,
                    onTextLayout = { layoutResult ->
                        val lastIdx = appTitle.lastIndex
                        if (lastIdx >= 0) {
                            oLetterRectInText = layoutResult.getBoundingBox(lastIdx)
                        }
                    },
                    modifier = Modifier.onGloballyPositioned { coords ->
                        textTopLeftInRoot = coords.positionInRoot()
                    }
                )

                // Visible letter-by-letter animated characters overlaid identically
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val totalChars = appTitle.length
                    appTitle.forEachIndexed { index, ch ->
                        val startFrac = (index.toFloat() / totalChars) * 0.72f
                        val charAlpha = ((letterProgress.value - startFrac) / 0.24f).coerceIn(0f, 1f)
                        val slideY = (1f - charAlpha) * 14f
                        val scale = 0.86f + 0.14f * charAlpha

                        Text(
                            text = ch.toString(),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp,
                            letterSpacing = 1.sp,
                            color = HeroTextPrimary,
                            modifier = Modifier.graphicsLayer {
                                alpha = charAlpha
                                translationY = slideY
                                scaleX = scale
                                scaleY = scale
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(44.dp))

            val subAlpha = ((letterProgress.value - 0.65f) / 0.35f).coerceIn(0f, 1f)
            Text(
                text = "ASSEMBLY IDE · MULTI-ARCH",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                letterSpacing = 2.5.sp,
                color = HeroTextMuted,
                modifier = Modifier.graphicsLayer { alpha = subAlpha }
            )
        }

        // Subtle skip hint at bottom
        Text(
            text = "Toca para continuar",
            style = MaterialTheme.typography.labelSmall,
            color = HeroTextMuted.copy(alpha = 0.5f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        )
    }
}

private fun textWidthEstimate(rect: Rect): Float = rect.width

private fun DrawScope.drawSnakeWallLines(
    w: Float,
    h: Float,
    cx: Float,
    cy: Float,
    progress: Float
) {
    val targetCenter = Offset(cx, cy - 14f)
    val snakeSpecs = listOf(
        // Left wall upper snake
        SnakeSpec(
            start = Offset(0f, h * 0.24f),
            ctrl1 = Offset(w * 0.22f, h * 0.14f),
            ctrl2 = Offset(w * 0.34f, h * 0.48f),
            end = Offset(targetCenter.x - 95f, targetCenter.y),
            color = HeroCyan.copy(alpha = 0.78f),
            strokeWidth = 2.6f
        ),
        // Left wall lower snake
        SnakeSpec(
            start = Offset(0f, h * 0.74f),
            ctrl1 = Offset(w * 0.18f, h * 0.84f),
            ctrl2 = Offset(w * 0.36f, h * 0.56f),
            end = Offset(targetCenter.x - 55f, targetCenter.y + 18f),
            color = HeroTextPrimary.copy(alpha = 0.42f),
            strokeWidth = 1.8f
        ),
        // Right wall upper snake
        SnakeSpec(
            start = Offset(w, h * 0.26f),
            ctrl1 = Offset(w * 0.78f, h * 0.16f),
            ctrl2 = Offset(w * 0.66f, h * 0.46f),
            end = Offset(targetCenter.x + 95f, targetCenter.y),
            color = HeroCyan.copy(alpha = 0.78f),
            strokeWidth = 2.6f
        ),
        // Right wall lower snake
        SnakeSpec(
            start = Offset(w, h * 0.76f),
            ctrl1 = Offset(w * 0.82f, h * 0.85f),
            ctrl2 = Offset(w * 0.64f, h * 0.54f),
            end = Offset(targetCenter.x + 55f, targetCenter.y + 18f),
            color = HeroTextPrimary.copy(alpha = 0.42f),
            strokeWidth = 1.8f
        ),
        // Top wall snake
        SnakeSpec(
            start = Offset(w * 0.50f, 0f),
            ctrl1 = Offset(w * 0.32f, h * 0.18f),
            ctrl2 = Offset(w * 0.68f, h * 0.30f),
            end = Offset(targetCenter.x, targetCenter.y - 46f),
            color = HeroTextPrimary.copy(alpha = 0.55f),
            strokeWidth = 2.0f
        ),
        // Bottom wall snake
        SnakeSpec(
            start = Offset(w * 0.50f, h),
            ctrl1 = Offset(w * 0.68f, h * 0.82f),
            ctrl2 = Offset(w * 0.34f, h * 0.68f),
            end = Offset(targetCenter.x, targetCenter.y + 52f),
            color = HeroTextPrimary.copy(alpha = 0.55f),
            strokeWidth = 2.0f
        )
    )

    val pathMeasure = PathMeasure()
    val fullPath = Path()
    val segmentPath = Path()

    snakeSpecs.forEachIndexed { idx, spec ->
        fullPath.reset()
        fullPath.moveTo(spec.start.x, spec.start.y)
        fullPath.cubicTo(
            spec.ctrl1.x, spec.ctrl1.y,
            spec.ctrl2.x, spec.ctrl2.y,
            spec.end.x, spec.end.y
        )
        pathMeasure.setPath(fullPath, false)
        val totalLen = pathMeasure.length
        if (totalLen <= 1f) return@forEachIndexed

        // Snake head advances from wall (0) to center (1); tail trails behind, then settles
        val headT = (progress * 1.15f - idx * 0.03f).coerceIn(0f, 1f)
        val tailT = ((progress - 0.18f) * 0.92f).coerceIn(0f, 0.72f).coerceAtMost(headT)

        segmentPath.reset()
        val startDist = tailT * totalLen
        val endDist = headT * totalLen
        if (endDist > startDist) {
            pathMeasure.getSegment(startDist, endDist, segmentPath, true)
            val fadeAlpha = (1f - ((progress - 0.85f) / 0.15f).coerceIn(0f, 0.45f))
            drawPath(
                path = segmentPath,
                color = spec.color.copy(alpha = spec.color.alpha * fadeAlpha),
                style = Stroke(width = spec.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Draw tiny glowing snake head dot while moving
            if (headT in 0.02f..0.98f) {
                val headPos = pathMeasure.getPosition(endDist)
                drawCircle(
                    color = HeroTextPrimary.copy(alpha = 0.9f),
                    radius = spec.strokeWidth * 1.35f,
                    center = headPos
                )
            }
        }
    }
}

private fun DrawScope.drawMinimalistSpider(
    origin: Offset,
    progress: Float
) {
    // Spider emerges from the 'o' of Studio, drops down slightly on a thin silk thread
    val dropDist = 34f * progress
    val spiderCenter = Offset(origin.x, origin.y + dropDist)
    val lineColor = HeroTextPrimary.copy(alpha = (progress * 1.4f).coerceIn(0f, 0.95f))
    val accentColor = HeroCyan.copy(alpha = (progress * 1.4f).coerceIn(0f, 0.95f))

    // Silk thread from inside the 'o'
    drawLine(
        color = HeroTextMuted.copy(alpha = 0.7f * progress),
        start = origin,
        end = spiderCenter,
        strokeWidth = 1.4f,
        cap = StrokeCap.Round
    )

    val bodyScale = (0.35f + 0.65f * progress).coerceIn(0.35f, 1f)

    // Minimalist abdomen & head
    drawCircle(
        color = HeroObsidian,
        radius = 6.5f * bodyScale,
        center = Offset(spiderCenter.x, spiderCenter.y - 3.5f * bodyScale)
    )
    drawCircle(
        color = lineColor,
        radius = 6.5f * bodyScale,
        center = Offset(spiderCenter.x, spiderCenter.y - 3.5f * bodyScale),
        style = Stroke(width = 1.8f)
    )
    drawCircle(
        color = accentColor,
        radius = 4.0f * bodyScale,
        center = Offset(spiderCenter.x, spiderCenter.y + 4.5f * bodyScale)
    )

    // 8 articulated minimalist spider legs unfurling cleanly (4 left, 4 right)
    val legAngles = listOf(-42f, -15f, 16f, 45f)
    val legUnfurl = ((progress - 0.15f) / 0.85f).coerceIn(0f, 1f)
    val wiggle = sin(progress * PI.toFloat() * 4f) * 2.5f * (1f - progress)

    legAngles.forEachIndexed { i, baseDeg ->
        val rad = Math.toRadians((baseDeg + wiggle * (if (i % 2 == 0) 1f else -1f)).toDouble())
        val len1 = (11f + i * 1.4f) * legUnfurl
        val len2 = (10f + i * 1.1f) * legUnfurl

        // Right leg
        val rKnee = Offset(
            spiderCenter.x + (cos(rad) * len1).toFloat(),
            spiderCenter.y + (sin(rad) * len1).toFloat() - 3f
        )
        val rFoot = Offset(
            rKnee.x + (cos(rad + 0.55) * len2).toFloat(),
            rKnee.y + (sin(rad + 0.75) * len2).toFloat() + 4f
        )
        val rightLeg = Path().apply {
            moveTo(spiderCenter.x + 2f, spiderCenter.y)
            lineTo(rKnee.x, rKnee.y)
            lineTo(rFoot.x, rFoot.y)
        }
        drawPath(
            path = rightLeg,
            color = lineColor,
            style = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Left leg (mirrored)
        val lKnee = Offset(
            spiderCenter.x - (cos(rad) * len1).toFloat(),
            spiderCenter.y + (sin(rad) * len1).toFloat() - 3f
        )
        val lFoot = Offset(
            lKnee.x - (cos(rad + 0.55) * len2).toFloat(),
            lKnee.y + (sin(rad + 0.75) * len2).toFloat() + 4f
        )
        val leftLeg = Path().apply {
            moveTo(spiderCenter.x - 2f, spiderCenter.y)
            lineTo(lKnee.x, lKnee.y)
            lineTo(lFoot.x, lFoot.y)
        }
        drawPath(
            path = leftLeg,
            color = lineColor,
            style = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private data class SnakeSpec(
    val start: Offset,
    val ctrl1: Offset,
    val ctrl2: Offset,
    val end: Offset,
    val color: Color,
    val strokeWidth: Float
)
