package com.aether.x.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette

internal val LocalLiquidBottomTabScale = compositionLocalOf { { 1f } }
internal val LocalLiquidBottomTabSelectionProgress =
    compositionLocalOf<(Int) -> Float> { { 0f } }

/** Bottom tabs Compose-only: tinted surface and lightweight animated selection capsule. */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    barHeight: Dp = 60.dp,
    content: @Composable RowScope.() -> Unit,
) {
    if (tabsCount <= 0) return
    val palette = LocalAetherPalette.current
    var activeIndex by remember(tabsCount) {
        mutableIntStateOf(selectedTabIndex().coerceIn(0, tabsCount - 1))
    }
    val selected = selectedTabIndex().coerceIn(0, tabsCount - 1)
    if (activeIndex != selected) activeIndex = selected

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(RoundedCornerShape(50.dp))
            .background(palette.surface.copy(alpha = 0.88f))
            .pointerInput(tabsCount) {
                detectTapGestures { point ->
                    val index = (point.x / size.width * tabsCount).toInt()
                        .coerceIn(0, tabsCount - 1)
                    activeIndex = index
                    onTabSelected(index)
                }
            }
            .pointerInput(tabsCount) {
                var dragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragX = it.x },
                    onHorizontalDrag = { change, amount ->
                        dragX = (dragX + amount).coerceIn(0f, size.width.toFloat())
                        val index = (dragX / size.width * tabsCount).toInt()
                            .coerceIn(0, tabsCount - 1)
                        if (index != activeIndex) {
                            activeIndex = index
                            onTabSelected(index)
                        }
                        change.consume()
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val indicatorOffset by animateDpAsState(
            targetValue = (maxWidth / tabsCount) * activeIndex,
            animationSpec = spring(stiffness = 520f, dampingRatio = 0.82f),
            label = "bottom_tab_indicator",
        )
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .fillMaxWidth(1f / tabsCount)
                .fillMaxHeight()
                .padding(4.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(palette.accent.copy(alpha = 0.16f)),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .semantics { role = Role.Tab }
            .fillMaxHeight()
            .weight(1f)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
fun Modifier.liquidTabTint(index: Int, to: Color): Modifier = this
