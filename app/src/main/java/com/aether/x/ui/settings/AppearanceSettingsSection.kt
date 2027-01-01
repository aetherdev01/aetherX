package com.aether.x.ui.settings

import com.aether.x.ui.icons.RemixIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aether.x.data.DarkModePref
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.components.TweakSlider
import com.aether.x.ui.theme.Spacing
import com.aether.x.core.locale.str
import com.aether.x.R

/**
 * Pengaturan "Tampilan": mode terang/gelap, intensitas blur, dan level Liquid Glass.
 * Tipografi memakai SF Pro Text/Display secara konsisten. Semua perubahan tersimpan di DataStore
 * dan langsung diterapkan lewat AetherXTheme di MainActivity.
 */
@Composable
fun AppearanceSettingsSection(
    darkModePref: DarkModePref,
    blurStrength: Int,
    liquidGlassLevel: Int,
    onDarkModeChange: (DarkModePref) -> Unit,
    onBlurChange: (Int) -> Unit,
    onLiquidGlassLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = str(R.string.settings_section_appearance),
        watermarkIcon = RemixIcons.Palette,
        modifier = modifier,
        canCollapse = false,
    ) {
        SettingGroup(label = str(R.string.appearance_settings_mode)) {
            // Kapsul bergerak lebih dulu, tema menyusul setelah kapsul hampir sampai.
            val effectiveDark = when (darkModePref) {
                DarkModePref.LIGHT -> false
                DarkModePref.DARK -> true
                DarkModePref.SYSTEM -> LocalAetherPalette.current.isDark
            }
            LiquidPillTabs(
                options = listOf(
                    LiquidPillOption(str(R.string.settings_appearance_light), RemixIcons.LightMode),
                    LiquidPillOption(str(R.string.settings_appearance_dark), RemixIcons.DarkMode),
                ),
                selectedIndex = if (effectiveDark) 1 else 0,
                onSelect = { index ->
                    val target = if (index == 1) DarkModePref.DARK else DarkModePref.LIGHT
                    if (target != darkModePref) onDarkModeChange(target)
                },
            )
        }

        SettingGroup(label = str(R.string.appearance_blur_intensity)) {
            LevelSlider(
                label = str(R.string.appearance_settings_kekuatan_blur),
                description = str(R.string.appearance_settings_mengatur_seberapa_kuat_konten_di),
                value = blurStrength,
                levelNames = listOf(str(R.string.appearance_settings_mati), str(R.string.appearance_settings_lembut), str(R.string.kernel_preset_balanced), str(R.string.appearance_settings_kuat), str(R.string.appearance_settings_ultra)),
                onValueChange = onBlurChange,
            )
        }

        SettingGroup(label = str(R.string.appearance_liquid_glass_level)) {
            LevelSlider(
                label = str(R.string.appearance_settings_intensitas_kaca),
                description = str(R.string.appearance_settings_mengatur_transparansi_tint_warna_dan),
                value = liquidGlassLevel,
                levelNames = listOf(str(R.string.appearance_settings_jernih), str(R.string.appearance_settings_tipis), str(R.string.kernel_preset_balanced), str(R.string.appearance_settings_pekat), str(R.string.appearance_glass_solid)),
                onValueChange = onLiquidGlassLevelChange,
            )
        }
    }
}


@Composable
private fun LevelSlider(
    label: String,
    description: String,
    value: Int,
    levelNames: List<String>,
    onValueChange: (Int) -> Unit,
) {
    val normalized = ((value.coerceIn(0, 100) + 12) / 25).coerceIn(0, 4) * 25
    var sliderValue by remember(value) { mutableFloatStateOf(normalized.toFloat()) }
    var lastApplied by remember(value) { mutableIntStateOf(normalized) }
    LaunchedEffect(value) {
        sliderValue = ((value.coerceIn(0, 100) + 12) / 25).coerceIn(0, 4).times(25).toFloat()
        lastApplied = sliderValue.toInt()
    }
    val level = (sliderValue.toInt() / 25).coerceIn(0, 4)
    TweakSlider(
        label = label,
        description = description,
        valueText = "",
        value = sliderValue,
        range = 0f..100f,
        steps = 3,
        onValueChange = { raw ->
            val snapped = (raw / 25f).roundToInt().coerceIn(0, 4) * 25
            sliderValue = snapped.toFloat()
            if (snapped != lastApplied) {
                lastApplied = snapped
                onValueChange(snapped)
            }
        },
        onValueChangeFinished = {
            val snapped = (sliderValue / 25f).roundToInt().coerceIn(0, 4) * 25
            sliderValue = snapped.toFloat()
            if (snapped != lastApplied) {
                lastApplied = snapped
                onValueChange(snapped)
            }
        },
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        levelNames.forEachIndexed { index, name ->
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (index == level) FontWeight.Bold else FontWeight.Normal,
                color = if (index == level) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun SettingGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}
