package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.asm.model.RamTelemetryPoint
import com.example.ui.theme.HeroAmber
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

private enum class RamChartSeriesMode {
    ALL,
    ACTIVE_ONLY,
    STACK_ONLY
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RamUsageChartCard(
    ramHistory: List<RamTelemetryPoint>,
    totalRamBytes: Int,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    var seriesMode by remember { mutableStateOf(RamChartSeriesMode.ALL) }
    var inspectedIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(ramHistory.size) {
        val idx = inspectedIndex
        if (idx != null && idx !in ramHistory.indices) {
            inspectedIndex = null
        }
    }

    val latest = ramHistory.lastOrNull()
    val inspected = inspectedIndex?.let { ramHistory.getOrNull(it) }
    val displayPoint = inspected ?: latest
    val peakActive = remember(ramHistory) {
        (ramHistory.maxOfOrNull { maxOf(it.activeBytes, it.stackBytes) } ?: 0).coerceAtLeast(16)
    }

    HeroGlassCard(
        borderColor = HeroCyan.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ram_usage_chart_card")
    ) {
        // Header + Live RAM Readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSpanish) "Uso de Memoria RAM en Tiempo Real" else "Real-Time RAM Usage",
                    style = MaterialTheme.typography.titleMedium
                )
                val pct = if (displayPoint != null && totalRamBytes > 0) {
                    (displayPoint.activeBytes.toFloat() / totalRamBytes.toFloat()) * 100f
                } else {
                    0f
                }
                Text(
                    text = if (displayPoint != null) {
                        "${displayPoint.activeBytes} B / ${totalRamBytes / 1024} KB (%.2f%%) · Stack ${displayPoint.stackBytes} B".format(pct)
                    } else {
                        if (isSpanish) "Sin datos de ejecución" else "No runtime samples"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = HeroCyan
                )
            }
            if (inspected != null) {
                Surface(
                    onClick = { inspectedIndex = null },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, HeroCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("ram_chart_live_reset")
                ) {
                    Text(
                        text = if (isSpanish) "En vivo" else "Live",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeroCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Series Mode Filter Chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = seriesMode == RamChartSeriesMode.ALL,
                onClick = { seriesMode = RamChartSeriesMode.ALL },
                label = { Text(if (isSpanish) "Todo" else "All") },
                modifier = Modifier.testTag("ram_series_all")
            )
            FilterChip(
                selected = seriesMode == RamChartSeriesMode.ACTIVE_ONLY,
                onClick = { seriesMode = RamChartSeriesMode.ACTIVE_ONLY },
                label = { Text(if (isSpanish) "RAM Activa" else "Active RAM") },
                modifier = Modifier.testTag("ram_series_active")
            )
            FilterChip(
                selected = seriesMode == RamChartSeriesMode.STACK_ONLY,
                onClick = { seriesMode = RamChartSeriesMode.STACK_ONLY },
                label = { Text("Stack") },
                modifier = Modifier.testTag("ram_series_stack")
            )
        }

        // Interactive Tooltip Box (Recharts-style)
        if (displayPoint != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(
                    1.dp,
                    if (inspected != null) HeroCyan.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${if (isSpanish) "Ciclo" else "Cycle"} #${displayPoint.cycle}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "RAM: ${displayPoint.activeBytes} B",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = HeroCyan
                    )
                    Text(
                        text = "Stack: ${displayPoint.stackBytes} B",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = HeroEmerald
                    )
                    Text(
                        text = "${if (isSpanish) "Escrito" else "Writes"}: ${displayPoint.writesInStep} B",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = HeroAmber
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Recharts-style AreaChart Canvas with Y-axis + CartesianGrid + Crosshair
        val yCeiling = remember(peakActive, seriesMode) {
            val rawMax = when (seriesMode) {
                RamChartSeriesMode.STACK_ONLY -> (ramHistory.maxOfOrNull { it.stackBytes } ?: 16).coerceAtLeast(16)
                else -> peakActive
            }
            ((rawMax * 1.25f).roundToInt()).coerceAtLeast(32)
        }
        val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Y-Axis Labels
            Column(
                modifier = Modifier
                    .height(156.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${yCeiling}B",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = axisLabelColor
                )
                Text(
                    text = "${yCeiling / 2}B",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = axisLabelColor
                )
                Text(
                    text = "0B",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = axisLabelColor
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(156.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .pointerInput(ramHistory) {
                            detectTapGestures { offset ->
                                if (ramHistory.isNotEmpty() && size.width > 0) {
                                    val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val idx = (ratio * (ramHistory.size - 1)).roundToInt()
                                        .coerceIn(0, ramHistory.lastIndex)
                                    inspectedIndex = idx
                                }
                            }
                        }
                        .pointerInput(ramHistory) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (ramHistory.isNotEmpty() && size.width > 0) {
                                    val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val idx = (ratio * (ramHistory.size - 1)).roundToInt()
                                        .coerceIn(0, ramHistory.lastIndex)
                                    inspectedIndex = idx
                                }
                            }
                        }
                        .testTag("ram_usage_canvas")
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    // Horizontal CartesianGrid lines
                    for (step in 0..4) {
                        val y = h * (step / 4f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f,
                            pathEffect = dashEffect
                        )
                    }
                    // Vertical CartesianGrid lines
                    for (step in 0..4) {
                        val x = w * (step / 4f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.45f),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 1f,
                            pathEffect = dashEffect
                        )
                    }

                    if (ramHistory.isEmpty()) return@Canvas

                    val count = ramHistory.size
                    fun xFor(i: Int): Float =
                        if (count == 1) w else (i.toFloat() / (count - 1).toFloat()) * w

                    fun yFor(value: Int): Float {
                        val norm = (value.toFloat() / yCeiling.toFloat()).coerceIn(0f, 1f)
                        return h - (norm * h)
                    }

                    // Write-bytes impulse bars along bottom axis
                    if (seriesMode == RamChartSeriesMode.ALL) {
                        val barW = (w / count.coerceAtLeast(12)).coerceIn(3f, 10f)
                        ramHistory.forEachIndexed { idx, pt ->
                            if (pt.writesInStep > 0) {
                                val barH = ((pt.writesInStep.toFloat() / 16f).coerceIn(0.15f, 1f)) * (h * 0.28f)
                                val bx = (xFor(idx) - barW / 2f).coerceIn(0f, w - barW)
                                drawRect(
                                    color = HeroAmber.copy(alpha = 0.65f),
                                    topLeft = Offset(bx, h - barH),
                                    size = Size(barW, barH)
                                )
                            }
                        }
                    }

                    // Helper to draw area + curve
                    fun drawSeries(values: List<Int>, lineColor: Color) {
                        val linePath = Path()
                        val areaPath = Path()
                        values.forEachIndexed { i, v ->
                            val x = xFor(i)
                            val y = yFor(v)
                            if (i == 0) {
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, h)
                                areaPath.lineTo(x, y)
                            } else {
                                val prevX = xFor(i - 1)
                                val prevY = yFor(values[i - 1])
                                val midX = (prevX + x) / 2f
                                linePath.cubicTo(midX, prevY, midX, y, x, y)
                                areaPath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                        }
                        val lastX = xFor(values.lastIndex)
                        areaPath.lineTo(lastX, h)
                        areaPath.close()

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = 0.28f),
                                    lineColor.copy(alpha = 0.02f)
                                ),
                                startY = 0f,
                                endY = h
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    if (seriesMode == RamChartSeriesMode.ALL || seriesMode == RamChartSeriesMode.ACTIVE_ONLY) {
                        drawSeries(ramHistory.map { it.activeBytes }, HeroCyan)
                    }
                    if (seriesMode == RamChartSeriesMode.ALL || seriesMode == RamChartSeriesMode.STACK_ONLY) {
                        drawSeries(ramHistory.map { it.stackBytes }, HeroEmerald)
                    }

                    // Crosshair & active point highlight
                    val targetIdx = inspectedIndex ?: ramHistory.lastIndex
                    val targetPt = ramHistory[targetIdx]
                    val tx = xFor(targetIdx)

                    if (inspectedIndex != null) {
                        drawLine(
                            color = axisLabelColor.copy(alpha = 0.85f),
                            start = Offset(tx, 0f),
                            end = Offset(tx, h),
                            strokeWidth = 1.5f
                        )
                    }

                    if (seriesMode == RamChartSeriesMode.ALL || seriesMode == RamChartSeriesMode.ACTIVE_ONLY) {
                        val ty = yFor(targetPt.activeBytes)
                        drawCircle(color = HeroCyan.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = Offset(tx, ty))
                        drawCircle(color = HeroCyan, radius = 3.5.dp.toPx(), center = Offset(tx, ty))
                    }
                    if (seriesMode == RamChartSeriesMode.ALL || seriesMode == RamChartSeriesMode.STACK_ONLY) {
                        val sy = yFor(targetPt.stackBytes)
                        drawCircle(color = HeroEmerald.copy(alpha = 0.28f), radius = 6.dp.toPx(), center = Offset(tx, sy))
                        drawCircle(color = HeroEmerald, radius = 3.dp.toPx(), center = Offset(tx, sy))
                    }
                }
            }
        }

        // X-Axis Cycle Range + Legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 34.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val firstCycle = ramHistory.firstOrNull()?.cycle ?: 0L
            val lastCycle = ramHistory.lastOrNull()?.cycle ?: 0L
            val midCycle = (firstCycle + lastCycle) / 2L
            Text(
                text = "C$firstCycle",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = axisLabelColor
            )
            Text(
                text = "C$midCycle",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = axisLabelColor
            )
            Text(
                text = "C$lastCycle",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = axisLabelColor
            )
        }

        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChartLegendItem(
                color = HeroCyan,
                label = if (isSpanish) "RAM Activa" else "Active RAM"
            )
            ChartLegendItem(
                color = HeroEmerald,
                label = "Stack"
            )
            ChartLegendItem(
                color = HeroAmber,
                label = if (isSpanish) "Escrituras/ciclo" else "Writes/cycle"
            )
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
