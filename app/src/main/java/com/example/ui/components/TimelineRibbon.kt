package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.asm.model.RamTelemetryPoint
import com.example.ui.theme.JetBrainsMonoFontFamily

private val TimelineCyan = Color(0xFF00E5FF)
private val TimelineAmber = Color(0xFFFBBF24)
private val TimelineGreen = Color(0xFF4ADE80)

@Composable
fun TimelineRibbon(
    ramHistory: List<RamTelemetryPoint>,
    activeLine: Int?,
    isSpanish: Boolean,
    onSelectLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (ramHistory.isEmpty()) return

    val listState = rememberLazyListState()
    LaunchedEffect(ramHistory.size) {
        if (ramHistory.isNotEmpty()) {
            listState.animateScrollToItem(ramHistory.lastIndex)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("timeline_ribbon")
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isSpanish) "TIMELINE" else "TIMELINE",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = TimelineCyan
                )
                LazyRow(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(ramHistory, key = { idx, pt -> "${idx}_${pt.cycle}" }) { idx, point ->
                        val isLatest = idx == ramHistory.lastIndex
                        val isCurrentLine = point.lineNumber != null && point.lineNumber == activeLine
                        val scale by animateFloatAsState(
                            targetValue = if (isLatest || isCurrentLine) 1.04f else 1f,
                            animationSpec = spring(),
                            label = "timeline_node_scale"
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { point.lineNumber?.let(onSelectLine) },
                                enabled = point.lineNumber != null,
                                shape = RoundedCornerShape(6.dp),
                                color = if (isLatest) {
                                    TimelineCyan.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isLatest -> TimelineCyan
                                        point.writesInStep > 0 -> TimelineAmber.copy(alpha = 0.65f)
                                        else -> MaterialTheme.colorScheme.outline
                                    }
                                ),
                                modifier = Modifier
                                    .scale(scale)
                                    .heightIn(min = 34.dp)
                                    .testTag("timeline_node_${point.cycle}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isLatest -> TimelineCyan
                                                    point.writesInStep > 0 -> TimelineAmber
                                                    else -> TimelineGreen.copy(alpha = 0.75f)
                                                }
                                            )
                                    )
                                    Text(
                                        text = if (point.lineNumber != null) {
                                            "C${point.cycle}·L${point.lineNumber}"
                                        } else {
                                            "C${point.cycle}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (isLatest) TimelineCyan else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (idx < ramHistory.lastIndex) {
                                Spacer(Modifier.width(2.dp))
                                Box(
                                    modifier = Modifier
                                        .width(8.dp)
                                        .height(1.dp)
                                        .background(MaterialTheme.colorScheme.outline)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
