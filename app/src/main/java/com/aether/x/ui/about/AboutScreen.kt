package com.aether.x.ui.about

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.FilledTonalButton
import android.content.ClipboardManager
import android.content.ClipData
import android.os.Build
import com.aether.x.ui.components.pressBounce
import com.aether.x.ui.components.heroSurface
import com.aether.x.ui.components.HeroChip
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.icons.RemixIcons
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.x.BuildConfig
import com.aether.x.R
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.components.withoutBottom
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing
import com.aether.x.core.locale.str

@Composable
fun AboutScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding.withoutBottom())
            .verticalScroll(rememberScrollState())
            .padding(
                start = Spacing.screen,
                end = Spacing.screen,
                top = Spacing.lg,
                bottom = Spacing.lg + contentPadding.calculateBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.section),
    ) {
        AboutPageHeading(modifier = Modifier.cardEnterAnimation(index = 0))
        AboutBrandHero(
            versionName = BuildConfig.VERSION_NAME,
            modifier = Modifier.cardEnterAnimation(index = 1),
        )
        AboutMaintainer(modifier = Modifier.cardEnterAnimation(index = 2))
        AboutCommunity(modifier = Modifier.cardEnterAnimation(index = 3))
        AboutDeviceInfo(modifier = Modifier.cardEnterAnimation(index = 4))
    }
}

@Composable
private fun AboutPageHeading(modifier: Modifier = Modifier) {
    PageHeader(
        title = stringResource(R.string.nav_about),
        subtitle = str(R.string.about_kenali_aplikasi_fitur_dan_pengembang),
        modifier = modifier,
    )
}

@Composable
private fun AboutBrandHero(versionName: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().heroSurface().padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xFF101014))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_aetherx_logo),
                contentDescription = str(R.string.about_logo_content_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(68.dp),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.line),
        ) {
            Text(
                text = "AETHERX",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp,
                color = colors.onSurface,
            )
            Text(
                text = str(R.string.about_product_descriptor),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.15.sp,
                color = colors.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            HeroChip(RemixIcons.Info, stringResource(R.string.about_version, versionName))
            if (versionName.contains("beta", ignoreCase = true)) HeroChip(RemixIcons.Build, "BETA")
        }
        Text(
            text = stringResource(R.string.about_app_tagline),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )
    }
}

/** Data yang biasanya ditanyakan saat melaporkan masalah; sekali ketuk untuk menyalin. */
@Composable
private fun AboutDeviceInfo(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val title = str(R.string.about_info_title)
    val copied = str(R.string.about_info_copied)
    val rows = listOf(
        str(R.string.about_info_version) to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        str(R.string.about_info_device) to "${Build.MANUFACTURER} ${Build.MODEL}",
        "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionLabel(title = title, subtitle = str(R.string.about_info_desc))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aetherCardSurface(RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        value,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            FilledTonalButton(
                modifier = Modifier.fillMaxWidth().pressBounce(),
                onClick = {
                    val text = "AetherX\n" + rows.joinToString("\n") { "${it.first}: ${it.second}" }
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(title, text))
                    // Android 13 ke atas sudah menampilkan pemberitahuan salin sendiri.
                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                },
            ) {
                Icon(RemixIcons.ContentCopy, null, Modifier.size(18.dp))
                Text(str(R.string.about_info_copy), Modifier.padding(start = Spacing.sm))
            }
        }
    }
}

@Composable
private fun AboutMaintainer(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val adminUrl = str(R.string.maintenance_telegram_url)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionLabel(
            title = str(R.string.about_di_balik_aetherx),
            subtitle = str(R.string.about_dikembangkan_dan_dirawat_secara_independ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClickLabel = str(R.string.admin_contact_title)) { openUrl(context, adminUrl) }
                .aetherCardSurface(shape = RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Image(
                painter = painterResource(R.drawable.dev),
                contentDescription = stringResource(R.string.about_maintainer_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = LocalAetherPalette.current.accent.copy(alpha = 0.42f),
                        shape = CircleShape,
                    ),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.about_maintainer_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.about_maintainer_role),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = str(R.string.admin_contact_desc),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun AboutCommunity(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionLabel(
            title = str(R.string.about_kanal_resmi),
            subtitle = str(R.string.about_ikuti_kabar_terbaru_dan_panduan),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            CommunityTile(
                modifier = Modifier.weight(1f),
                title = "Telegram",
                url = stringResource(R.string.about_link_telegram_url),
                iconRes = R.drawable.ic_social_telegram,
            )
            CommunityTile(
                modifier = Modifier.weight(1f),
                title = "YouTube",
                url = stringResource(R.string.about_link_youtube_url),
                iconRes = R.drawable.ic_social_youtube,
            )
        }
        GitHubTile()
    }
}

@Composable
private fun GitHubTile() {
    val context = LocalContext.current
    val url = stringResource(R.string.about_link_github_url)
    val title = stringResource(R.string.about_link_github_title)
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(source)
            .aetherCardSurface(shape = RoundedCornerShape(28.dp))
            .clickable(interactionSource = source, indication = null) { openUrl(context, url) }
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(45.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(colors.surfaceVariant.copy(alpha = 0.62f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_social_github), null, tint = colors.onSurface, modifier = Modifier.size(27.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
            Text(stringResource(R.string.about_link_github_desc), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(RemixIcons.OpenInNew, str(R.string.about_buka, title), tint = colors.onSurfaceVariant, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun CommunityTile(
    modifier: Modifier = Modifier,
    title: String,
    url: String,
    iconRes: Int,
) {
    val context = LocalContext.current
    val interactionSource = rememberPressScaleInteractionSource()
    Column(
        modifier = modifier
            .pressScale(interactionSource)
            .aetherCardSurface(shape = RoundedCornerShape(28.dp))
            .clickable(interactionSource = interactionSource, indication = null) {
                openUrl(context, url)
            }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(45.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(27.dp),
                )
            }
            Icon(
                imageVector = RemixIcons.OpenInNew,
                contentDescription = str(R.string.about_buka, title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SectionLabel(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Unit
        }
    }
}
