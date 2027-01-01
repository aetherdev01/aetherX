package com.aether.x.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette

/** Satu opsi pada [LiquidPillTabs]. */
data class LiquidPillOption(val label: String, val icon: ImageVector? = null)

/**
 * Tab bar pill untuk memilih satu opsi. Memakai [LiquidBottomTabs] yang sama dengan navbar
 * bawah, sehingga kapsul kaca, geseran, dan efek tekannya identik.
 * [selectedIndex] -1 berarti tidak ada opsi yang cocok: kapsulnya memudar.
 */
@Composable
fun LiquidPillTabs(
    options: List<LiquidPillOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val palette = LocalAetherPalette.current
    val selectedState = rememberUpdatedState(selectedIndex.coerceIn(0, options.lastIndex))
    val selectedReader = remember { { selectedState.value } }
    val backdrop = rememberAetherLiquidBackdrop()
    val capsuleAlpha = animateFloatAsState(if (selectedIndex in options.indices) 1f else 0f, label = "pillCapsule")
    val dim by animateFloatAsState(if (enabled) 1f else 0.6f, label = "pillDim")

    Box(modifier.fillMaxWidth().padding(vertical = 2.dp).height(height).graphicsLayer { alpha = dim }) {
        LiquidBottomTabs(
            selectedTabIndex = selectedReader,
            onTabSelected = onSelect,
            backdrop = backdrop,
            tabsCount = options.size,
            modifier = Modifier.fillMaxSize(),
            barHeight = height,
            yieldToVerticalScroll = true,
            capsuleAlpha = { capsuleAlpha.value },
        ) {
            options.forEachIndexed { index, option ->
                LiquidBottomTab(onClick = { if (enabled) onSelect(index) }) {
                    Row(
                        modifier = Modifier.liquidTabTint(index, palette.accent.copy(alpha = 1f)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        option.icon?.let {
                            Icon(
                                imageVector = it,
                                contentDescription = null,
                                tint = palette.textSecondary.copy(alpha = 1f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = option.label,
                            color = palette.textSecondary.copy(alpha = 1f),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        // Lapisan teratas menelan sentuhan, jadi pill tidak bisa digeser saat nonaktif.
        if (!enabled) {
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                },
            )
        }
    }
}
