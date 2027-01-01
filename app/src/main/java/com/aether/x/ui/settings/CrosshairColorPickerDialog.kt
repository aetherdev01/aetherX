package com.aether.x.ui.settings

import com.aether.x.ui.icons.RemixIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.theme.AccentBlue

@Composable
fun CrosshairColorPickerDialog(
    initialColorArgb: Long,
    onDismiss: () -> Unit,
    onColorConfirmed: (Long) -> Unit,
) {
    val initialHsv = remember(initialColorArgb) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColorArgb.toInt(), hsv)
        hsv
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }

    val currentColor = remember(hue, saturation, value) {
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))
    }

    PopupDialog(
        onDismissRequest = onDismiss,
        icon = RemixIcons.Palette,
        iconTint = AccentBlue,
        title = stringResource(R.string.crosshair_custom_color_title),
        confirmLabel = stringResource(R.string.crosshair_custom_color_apply),
        onConfirm = {
            val argb = 0xFF000000L or (currentColor.toArgb().toLong() and 0xFFFFFFL)
            onColorConfirmed(argb)
        },
        dismissLabel = stringResource(R.string.crosshair_custom_color_cancel),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SaturationValuePanel(
                hue = hue,
                saturation = saturation,
                value = value,
                onSaturationValueChange = { s, v -> saturation = s; value = v },
            )
            HueSlider(
                hue = hue,
                onHueChange = { hue = it },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(currentColor)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Text(
                    text = "#%06X".format(currentColor.toArgb() and 0xFFFFFF),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SaturationValuePanel(
    hue: Float,
    saturation: Float,
    value: Float,
    onSaturationValueChange: (saturation: Float, value: Float) -> Unit,
) {
    val panelHeight = 220.dp
    val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .clip(MaterialTheme.shapes.small)
            .background(hueColor)
            .background(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            .pointerInput(hue) {
                fun updateFromOffset(offset: Offset) {
                    val s = (offset.x / size.width).coerceIn(0f, 1f)
                    val v = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                    onSaturationValueChange(s, v)
                }

                trackTouch(::updateFromOffset)
            },
    ) {

        val indicatorColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))
        val offsetX = maxWidth * saturation
        val offsetY = maxHeight * (1f - value)
        Box(
            modifier = Modifier
                .offset(x = offsetX - 10.dp, y = offsetY - 10.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(indicatorColor)
                .border(2.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun HueSlider(
    hue: Float,
    onHueChange: (Float) -> Unit,
) {
    val hueColors = remember {
        (0..360 step 30).map { deg ->
            Color(android.graphics.Color.HSVToColor(floatArrayOf(deg.toFloat(), 1f, 1f)))
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                trackTouch { offset ->
                    val inset = size.height / 2f
                    onHueChange(((offset.x - inset) / (size.width - inset * 2f)).coerceIn(0f, 1f) * 360f)
                }
            },
    ) {
        val inset = size.height / 2f
        val track = 24.dp.toPx()
        drawRoundRect(
            Brush.horizontalGradient(hueColors, startX = inset, endX = size.width - inset),
            topLeft = Offset(0f, (size.height - track) / 2f),
            size = Size(size.width, track),
            cornerRadius = CornerRadius(track / 2f),
        )
        val thumb = Offset(inset + (size.width - inset * 2f) * hue / 360f, center.y)
        drawCircle(Color.White, 15.dp.toPx(), thumb)
        drawCircle(Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f), 11.dp.toPx(), thumb)
    }
}

/** Ketuk maupun geser langsung memindahkan penunjuk. */
private suspend fun PointerInputScope.trackTouch(onPosition: (Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    onPosition(down.position)
    drag(down.id) { change ->
        change.consume()
        onPosition(change.position)
    }
}
