package com.aether.x.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.LocalAetherStyle

/** Native Compose switch; no per-control backdrop capture or lens shader. */
@Composable
fun LiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalAetherPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = palette.accent,
            checkedBorderColor = palette.accent,
            uncheckedThumbColor = palette.textSecondary,
            uncheckedTrackColor = palette.surfaceAlt,
            uncheckedBorderColor = palette.stroke,
        ),
    )
}

/** Material 3 button wrapper. Kept under the old name to avoid screen-wide API changes. */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = androidx.compose.material3.MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: BorderStroke? = null,
    @Suppress("UNUSED_PARAMETER") isInteractive: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        contentPadding = contentPadding,
        colors = colors,
        border = border,
        content = content,
    )
}

@Composable
fun LiquidOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = androidx.compose.material3.MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outline),
    @Suppress("UNUSED_PARAMETER") isInteractive: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        contentPadding = contentPadding,
        colors = colors,
        border = border,
        content = content,
    )
}

/** Material 3 slider with the same function-value API and step behavior as before. */
@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    @Suppress("UNUSED_PARAMETER") visibilityThreshold: Float = 0.001f,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    activeColor: Color? = null,
    inactiveColor: Color? = null,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val palette = LocalAetherPalette.current
    val style = LocalAetherStyle.current
    val current = value().coerceIn(valueRange.start, valueRange.endInclusive)
    Slider(
        value = current,
        onValueChange = { raw ->
            val clamped = raw.coerceIn(valueRange.start, valueRange.endInclusive)
            if (steps <= 0) {
                onValueChange(clamped)
            } else {
                val intervals = (steps + 1).coerceAtLeast(1)
                val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
                val fraction = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)
                val snapped = (fraction * intervals + 0.5f).toInt().coerceIn(0, intervals)
                onValueChange((valueRange.start + snapped / intervals.toFloat() * span).coerceIn(valueRange))
            }
        },
        modifier = modifier,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(
            thumbColor = activeColor ?: palette.accent,
            activeTrackColor = activeColor ?: palette.accent,
            inactiveTrackColor = inactiveColor ?: palette.stroke.copy(alpha = 0.7f),
            activeTickColor = palette.onAccent,
            inactiveTickColor = palette.textMuted,
        ),
    )
}
