package com.aether.x.ui.settings

import com.aether.x.ui.icons.RemixIcons
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.aether.x.R
import com.aether.x.core.locale.AppLanguage
import com.aether.x.core.locale.LocaleManager
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import kotlinx.coroutines.delay

/**
 * Pilihan bahasa aplikasi: Indonesia / English.
 *
 * Nama bahasa selalu ditampilkan dalam bahasa aslinya (bukan diterjemahkan)
 * agar pengguna tetap bisa menemukan pilihannya walau UI sedang memakai
 * bahasa yang tidak dipahami. Setelah dipilih, Activity di-recreate supaya
 * seluruh teks langsung berganti tanpa perlu membuka ulang aplikasi.
 *
 * App language picker. Language names are shown in their own language so the
 * option stays findable. The activity is recreated so every string refreshes.
 */
@Composable
fun LanguageSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(LocaleManager.current(context)) }

    // Activity baru dibuat ulang setelah kapsul selesai bergeser, supaya animasinya tidak terpotong.
    LaunchedEffect(selected) {
        if (selected != LocaleManager.current(context)) {
            delay(420)
            LocaleManager.set(context, selected)
            context.findActivity()?.recreate()
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_language_title),
        watermarkIcon = RemixIcons.Translate,
        modifier = modifier,
        canCollapse = false,
    ) {
        LiquidPillTabs(
            options = AppLanguage.entries.map { LiquidPillOption(it.nativeName) },
            selectedIndex = AppLanguage.entries.indexOf(selected),
            onSelect = { index -> selected = AppLanguage.entries[index] },
        )
        Text(
            text = stringResource(R.string.settings_language_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
