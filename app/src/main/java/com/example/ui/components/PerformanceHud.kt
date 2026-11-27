package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HeroCyan
import com.example.ui.theme.HeroEmerald
import com.example.ui.theme.HeroRose
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

data class ReadPerformanceMetrics(
    val lastReadLatencyMs: Double = 0.0,
    val lastReadThroughputMbPerSec: Double = 0.0,
    val lastAssembleMs: Long = 0L,
    val lastHighlightMicros: Long = 0L,
    val bytesRead: Int = 0
)

@Composable
fun PerformanceHud(
    metrics: ReadPerformanceMetrics,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    var fps by remember { mutableIntStateOf(60) }
    var frameTimeMs by remember { mutableDoubleStateOf(16.6) }
    var demandPercent by remember { mutableIntStateOf(12) }
    var expanded by remember { mutableStateOf(false) }

    // Real Choreographer-backed frame pacing measurement
    LaunchedEffect(Unit) {
        var lastFrameNs = 0L
        var frameCount = 0
        var windowStartNs = 0L
        var accumWorkNs = 0L

        while (true) {
            withFrameNanos { frameTimeNs ->
                if (lastFrameNs != 0L) {
                    val deltaNs = (frameTimeNs - lastFrameNs).coerceAtLeast(1L)
                    accumWorkNs += deltaNs
                    frameCount++

                    if (frameTimeNs - windowStartNs >= 500_000_000L && frameCount > 0) {
                        val avgFrameNs = accumWorkNs.toDouble() / frameCount
                        val avgMs = avgFrameNs / 1_000_000.0
                        val measuredFps = (1_000_000_000.0 / avgFrameNs).toInt().coerceIn(1, 240)
                        fps = measuredFps
                        frameTimeMs = avgMs
                        // Demand ratio relative to 16.67ms (60Hz) budget
                        demandPercent = ((avgMs / 16.67) * 100.0).toInt().coerceIn(5, 100)
                        frameCount = 0
                        accumWorkNs = 0L
                        windowStartNs = frameTimeNs
                    }
                } else {
                    windowStartNs = frameTimeNs
                }
                lastFrameNs = frameTimeNs
            }
        }
    }

    val fpsColor = when {
        fps >= 50 -> HeroEmerald
        fps >= 30 -> HeroCyan
        else -> HeroRose
    }

    val readLabel = remember(metrics) {
        when {
            metrics.lastReadThroughputMbPerSec >= 1.0 ->
                String.format(Locale.US, "%.1f MB/s", metrics.lastReadThroughputMbPerSec)
            metrics.lastReadThroughputMbPerSec > 0.0 ->
                String.format(Locale.US, "%.0f KB/s", metrics.lastReadThroughputMbPerSec * 1024.0)
            else ->
                String.format(Locale.US, "%.2f ms", metrics.lastReadLatencyMs)
        }
    }

    Surface(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 2.dp,
        modifier = modifier.testTag("performance_hud_pill")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = if (isSpanish) "Monitor de rendimiento" else "Performance monitor",
                    tint = fpsColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "$fps FPS",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fpsColor
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = readLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        text = if (isEsLabel(isSpanish))
                            String.format(Locale.US, "Frame: %.1f ms · Demanda: %d%%", frameTimeMs, demandPercent)
                        else
                            String.format(Locale.US, "Frame: %.1f ms · Load: %d%%", frameTimeMs, demandPercent),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isSpanish)
                            String.format(Locale.US, "Lectura: %.2f ms (%d B)", metrics.lastReadLatencyMs, metrics.bytesRead)
                        else
                            String.format(Locale.US, "Read: %.2f ms (%d B)", metrics.lastReadLatencyMs, metrics.bytesRead),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isSpanish)
                            "Sintaxis: ${metrics.lastHighlightMicros} µs · Compil.: ${metrics.lastAssembleMs} ms"
                        else
                            "Parse: ${metrics.lastHighlightMicros} µs · Build: ${metrics.lastAssembleMs} ms",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun isEsLabel(isSpanish: Boolean): Boolean = isSpanish
