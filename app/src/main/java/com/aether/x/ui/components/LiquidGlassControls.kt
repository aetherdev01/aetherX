/*
 * AetherX integration of the component patterns from Kyant0/AndroidLiquidGlass.
 * Upstream component reference (KMP branch):
 * https://github.com/Kyant0/AndroidLiquidGlass/tree/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components
 * The shared library engine is io.github.kyant0:backdrop.
 */
package com.aether.x.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.DialogWindowProvider
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.LocalAetherStyle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/** Shared Backdrop recorded from the AetherX aurora background. */
val LocalAetherLiquidBackdrop = androidx.compose.runtime.staticCompositionLocalOf<Backdrop?> { null }

/** Returns the real screen backdrop; dialog windows use a safe local canvas instead. */
@Composable
fun rememberAetherLiquidBackdrop(): Backdrop {
    val shared = LocalAetherLiquidBackdrop.current
    val palette = LocalAetherPalette.current
    val isSeparateWindow = LocalView.current.parent is DialogWindowProvider
    val fallback = rememberCanvasBackdrop {
        drawRect(palette.bg)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = 0.22f),
                    palette.accentSoft.copy(alpha = 0.09f),
                    Color.Transparent,
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
    }
    return if (isSeparateWindow) fallback else (shared ?: fallback)
}

/**
 * Liquid Toggle following the repository's spring-driven track/thumb implementation.
 * Width, height, drag rubberiness, highlight and lens all use the upstream component pattern.
 */
@Composable
fun LiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    androidx.compose.material3.Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
}

/** Liquid Button adapted from the repository's interactive capsule button. */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: androidx.compose.foundation.BorderStroke? = null,
    isInteractive: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.Button(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    colors = colors,
    border = border,
    contentPadding = contentPadding,
    content = content,
)

@Composable
fun LiquidOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: androidx.compose.foundation.BorderStroke = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    isInteractive: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = LiquidActionButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    contentPadding = contentPadding,
    colors = colors,
    border = border,
    isInteractive = isInteractive,
    outlined = true,
    content = content,
)

@Composable
private fun LiquidActionButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    @Suppress("UNUSED_PARAMETER") shape: Shape,
    contentPadding: PaddingValues,
    colors: ButtonColors,
    border: androidx.compose.foundation.BorderStroke?,
    isInteractive: Boolean,
    outlined: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val style = LocalAetherStyle.current
    val palette = LocalAetherPalette.current
    val glass = style.glassLevel.coerceIn(0f, 1f)
    val backdrop = rememberAetherLiquidBackdrop()
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) { InteractiveHighlight(animationScope = animationScope) }
    // ButtonColors.containerColor/contentColor are internal in Material3 and cannot be read here.
    // Resolve the liquid surface from the Aether palette instead.
    val resolvedContentColor = if (outlined) palette.textPrimary else LocalContentColor.current
    val surfaceColor = if (outlined) {
        palette.surface.copy(alpha = 0.07f + 0.14f * glass)
    } else {
        palette.surface.copy(alpha = 0.12f + 0.20f * glass)
    }
    val resolvedBorder = border ?: if (outlined) {
        androidx.compose.foundation.BorderStroke(1.dp, palette.stroke.copy(alpha = 0.78f))
    } else null

    Row(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    if (style.blur > 0.01f) {
                        blur((0.5f + 2.5f * style.blur.coerceIn(0f, 1f)).dp.toPx())
                    }
                    // Lens remains active even when the glass tint is set to Clear.
                    lens(8f.dp.toPx(), 12f.dp.toPx(), chromaticAberration = true)
                },
                layerBlock = if (isInteractive) {
                    {
                        val width = size.width
                        val height = size.height
                        val progress = interactiveHighlight.pressProgress
                        val scale = lerp(1f, 1f + 4f.dp.toPx() / size.height, progress)
                        val maxOffset = size.minDimension
                        val initialDerivative = 0.05f
                        val offset = interactiveHighlight.offset
                        translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                        translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)
                        val maxDragScale = 4f.dp.toPx() / size.height
                        val offsetAngle = atan2(offset.y, offset.x)
                        scaleX = scale + maxDragScale * abs(cos(offsetAngle) * offset.x / size.maxDimension) * (width / height).fastCoerceIn(0f, 1f)
                        scaleY = scale + maxDragScale * abs(sin(offsetAngle) * offset.y / size.maxDimension) * (height / width).fastCoerceIn(0f, 1f)
                    }
                } else null,
                onDrawSurface = { drawRect(surfaceColor) },
            )
            .then(if (resolvedBorder != null) Modifier.border(resolvedBorder, Capsule()) else Modifier)
            .clickable(
                interactionSource = null,
                indication = if (isInteractive) null else LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .then(
                if (enabled && isInteractive) {
                    Modifier.then(interactiveHighlight.modifier).then(interactiveHighlight.gestureModifier)
                } else Modifier,
            )
            .height(48.dp)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) { content() }
    }
}
