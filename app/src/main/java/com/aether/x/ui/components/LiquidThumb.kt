package com.aether.x.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Tombol geser sakelar dan slider. Saat ditekan ia membesar melewati jalurnya dan menjadi kaca;
 * alasnya sewarna jalur ([body]) sehingga tonjolannya terlihat menyatu dengan jalur.
 */
internal fun DrawScope.drawLiquidThumb(center: Offset, thumb: Size, body: Color, solid: Color, press: Float) {
    val p = press.coerceIn(0f, 1f)
    val topLeft = Offset(center.x - thumb.width / 2f, center.y - thumb.height / 2f)
    val radius = CornerRadius(minOf(thumb.width, thumb.height) / 2f)
    if (p > 0f) drawRoundRect(body, topLeft, thumb, radius)
    drawRoundRect(solid.copy(alpha = solid.alpha * (1f - 0.72f * p)), topLeft, thumb, radius)
    if (p > 0f) {
        val stroke = 1.dp.toPx()
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.75f * p), Color.White.copy(alpha = 0.12f * p), Color.White.copy(alpha = 0.4f * p)),
                startY = topLeft.y,
                endY = topLeft.y + thumb.height,
            ),
            topLeft = topLeft + Offset(stroke / 2f, stroke / 2f),
            size = Size(thumb.width - stroke, thumb.height - stroke),
            cornerRadius = radius,
            style = Stroke(stroke),
        )
    }
}
