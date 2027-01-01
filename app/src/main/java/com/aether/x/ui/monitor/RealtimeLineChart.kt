package com.aether.x.ui.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.pulseAlphaState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.aether.x.core.locale.str
import com.aether.x.R

/** Lightweight FPS history chart with a labeled Y axis and dashed guide lines. */
@Composable
fun RealtimeLineChart(
    values: List<Float>,
    maxValue: Float,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val safeMax = maxValue.coerceAtLeast(1f)
    val fractions = remember { listOf(1f, 0.75f, 0.5f, 0.25f, 0f) }

    val reduceMotion = LocalReduceMotionEnabled.current
    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(700)) }
    val pulse = pulseAlphaState(0.4f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.height(140.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                fractions.forEach { fraction ->
                    Text(
                        text = (safeMax * fraction).roundToInt().toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = labelColor,
                        fontWeight = if (fraction == 1f || fraction == 0f) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
            // Path dan garis bantu hanya dihitung saat data/ukuran berubah; denyut & reveal cukup menggambar ulang.
            Spacer(
                Modifier
                    .weight(1f)
                    .height(140.dp)
                    .drawWithCache {
                        val width = size.width
                        val height = size.height
                        val dashed = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                        val lineStroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val fill = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.32f), lineColor.copy(alpha = 0f)))

                        fun yFor(value: Float): Float = height * (1f - value.coerceIn(0f, safeMax) / safeMax)

                        // Titik dihubungkan kurva halus; grafik terbuka dari kiri saat pertama tampil.
                        val linePath = Path()
                        val fillPath = Path()
                        if (values.size > 1) {
                            val stepX = width / (values.size - 1)
                            linePath.moveTo(0f, yFor(values.first()))
                            for (index in 1..values.lastIndex) {
                                val midX = stepX * (index - 1) + stepX / 2f
                                val y = yFor(values[index])
                                linePath.cubicTo(midX, yFor(values[index - 1]), midX, y, stepX * index, y)
                            }
                            fillPath.addPath(linePath)
                            fillPath.lineTo(width, height)
                            fillPath.lineTo(0f, height)
                            fillPath.close()
                        }

                        onDrawBehind {
                            fractions.forEach { fraction ->
                                val y = height * (1f - fraction)
                                drawLine(gridColor, Offset(0f, y), Offset(width, y), 1.dp.toPx(), pathEffect = dashed)
                            }
                            // Subtle vertical guides make elapsed sample spacing easier to compare.
                            for (step in 1..3) {
                                val x = width * step / 4f
                                drawLine(
                                    gridColor.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, height),
                                    0.8.dp.toPx(), pathEffect = dashed,
                                )
                            }
                            if (values.isEmpty()) return@onDrawBehind
                            if (values.size == 1) {
                                drawCircle(lineColor, 4.dp.toPx(), Offset(width / 2f, yFor(values.first())))
                                return@onDrawBehind
                            }
                            clipRect(right = width * reveal.value) {
                                drawPath(fillPath, fill)
                                drawPath(linePath, lineColor, style = lineStroke)
                            }
                            if (reveal.value >= 1f) {
                                val p = pulse?.value ?: 1f
                                val end = Offset(width, yFor(values.last()))
                                drawCircle(lineColor.copy(alpha = 0.25f * p), 8.dp.toPx() * p, end)
                                drawCircle(lineColor, 3.5.dp.toPx(), end)
                            }
                        }
                    },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 44.dp, top = 4.dp, end = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(str(R.string.realtime_line_chart_awal), style = MaterialTheme.typography.labelSmall, color = labelColor)
            Text(str(R.string.realtime_line_chart_terbaru), style = MaterialTheme.typography.labelSmall, color = labelColor)
        }
    }
}
