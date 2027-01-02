package com.aether.x.ui.membership

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.heroSurface
import com.aether.x.ui.components.HeroChip
import com.aether.x.ui.components.SectionHeading
import com.aether.x.ui.components.IconBadge
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.withoutBottom
import com.aether.x.ui.dashboard.DailyBonusCard
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AccentRed
import com.aether.x.ui.theme.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MembershipScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: MembershipViewModel = viewModel(),
) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val expiresAtMillis by viewModel.expiresAtMillis.collectAsStateWithLifecycle()
    val keyInput by viewModel.keyInput.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val activationStage by viewModel.activationStage.collectAsStateWithLifecycle()
    val maskedKey by viewModel.maskedKey.collectAsStateWithLifecycle()

    // Tahan status ACTIVE selama pengecekan ulang singkat (ACTIVE -> CHECKING -> ACTIVE) supaya
    // kartu & animasinya tidak hilang-muncul. Confetti hanya saat INACTIVE/EXPIRED -> ACTIVE.
    var shown by remember { mutableStateOf(status) }
    LaunchedEffect(status) {
        if (!(status == MembershipUiStatus.CHECKING && shown == MembershipUiStatus.ACTIVE)) shown = status
    }
    var celebrate by remember { mutableIntStateOf(0) }
    var previousShown by remember { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        if (shown == MembershipUiStatus.ACTIVE &&
            (previousShown == MembershipUiStatus.INACTIVE || previousShown == MembershipUiStatus.EXPIRED)
        ) {
            celebrate++
        }
        previousShown = shown
    }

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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageHeader(
            title = stringResource(R.string.membership_headline),
            subtitle = stringResource(R.string.membership_subtitle),
        )

        MembershipPassCard(
            status = shown,
            expiresAtMillis = expiresAtMillis,
            maskedKey = maskedKey,
            headline = statusHeadline(shown),
            subtitle = statusSubtitle(shown, expiresAtMillis),
            celebrate = celebrate,
            modifier = Modifier.cardEnterAnimation(index = 0),
        )

        if (shown == MembershipUiStatus.ACTIVE) {
            DeviceFingerprintCard(
                deviceId = viewModel.deviceId,
                onLogout = viewModel::logout,
                modifier = Modifier.cardEnterAnimation(index = 1),
            )
        }

        if (shown != MembershipUiStatus.ACTIVE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardEnterAnimation(index = 1)
                    .aetherCardSurface(RoundedCornerShape(28.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBadge(RemixIcons.VpnKey, size = 46.dp, shape = RoundedCornerShape(16.dp))
                    Text(
                        stringResource(R.string.membership_key_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                var isKeyVisible by remember { mutableStateOf(false) }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = viewModel::setKeyInput,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            stringResource(R.string.membership_key_placeholder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    singleLine = true,
                    enabled = !isSubmitting,

                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    visualTransformation = if (isKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                            Icon(
                                imageVector = if (isKeyVisible) {
                                    RemixIcons.VisibilityOff
                                } else {
                                    RemixIcons.Visibility
                                },
                                contentDescription = stringResource(
                                    if (isKeyVisible) {
                                        R.string.membership_key_hide_cd
                                    } else {
                                        R.string.membership_key_show_cd
                                    },
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    isError = errorMessage != null,
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        errorBorderColor = AccentRed,
                    ),
                )

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = AccentRed,
                    )
                }

                LiquidButton(
                    onClick = viewModel::activate,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = MaterialTheme.shapes.large,
                ) {

                    Crossfade(
                        targetState = isSubmitting to activationStage,
                        label = "membership_activate_button_state",
                    ) { (submitting, stage) ->
                        if (submitting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = stringResource(
                                        when (stage) {
                                            ActivationStage.CHECKING_GUARD -> R.string.membership_activate_stage_checking_guard
                                            ActivationStage.CONNECTING -> R.string.membership_activate_stage_connecting
                                            ActivationStage.VERIFYING -> R.string.membership_activate_stage_verifying
                                        },
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.membership_activate_button),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        if (shown != MembershipUiStatus.ACTIVE) {
            MembershipProCard(modifier = Modifier.cardEnterAnimation(index = 2))
        }

        // Tunggu status membership selesai diperiksa; bonus hanya untuk non-VIP.
        if (shown == MembershipUiStatus.INACTIVE || shown == MembershipUiStatus.EXPIRED) {
            DailyBonusCard(modifier = Modifier.cardEnterAnimation(index = 3))
        }

        SectionHeading(stringResource(R.string.membership_benefits_title))
        BenefitPair(
            index = 4,
            RemixIcons.Bolt to R.string.membership_benefit_1,
            RemixIcons.RocketLaunch to R.string.membership_benefit_2,
        )
        BenefitPair(
            index = 5,
            RemixIcons.People to R.string.membership_benefit_3,
            RemixIcons.Block to R.string.membership_benefit_4,
        )
    }
}

/**
 * v3.6 — langganan HANYA satu opsi: Rp15.000 / bulan. Paket mingguan dan
 * pilihan paket dihapus total; tidak ada lagi state "selectedPlan".
 */
@Composable
private fun MembershipProCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val purchaseUrl = stringResource(R.string.membership_pro_purchase_url)

    Column(
        modifier = modifier.fillMaxWidth().heroSurface().padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.membership_pro_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = stringResource(R.string.membership_pro_plan_monthly_price),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.membership_pro_plan_price_unit),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.xs, bottom = 6.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            HeroChip(RemixIcons.WorkspacePremium, stringResource(R.string.membership_pro_plan_monthly_label))
            HeroChip(RemixIcons.CardGiftcard, stringResource(R.string.membership_pro_plan_monthly_badge))
        }
        Text(
            text = stringResource(R.string.membership_pro_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LiquidButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(purchaseUrl))
                try {
                    context.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    Unit
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    imageVector = RemixIcons.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.membership_pro_cta),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Dua keuntungan berdampingan dengan tinggi yang sama. */
@Composable
private fun BenefitPair(index: Int, vararg items: Pair<ImageVector, Int>) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).cardEnterAnimation(index),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        items.forEach { (icon, text) ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .aetherCardSurface(RoundedCornerShape(28.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                IconBadge(icon, size = 46.dp, shape = RoundedCornerShape(16.dp))
                Text(
                    text = stringResource(text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun statusHeadline(status: MembershipUiStatus): String = when (status) {
    MembershipUiStatus.CHECKING -> stringResource(R.string.membership_status_checking)
    MembershipUiStatus.ACTIVE -> stringResource(R.string.membership_status_active)
    MembershipUiStatus.INACTIVE -> stringResource(R.string.membership_status_inactive)
    MembershipUiStatus.EXPIRED -> stringResource(R.string.membership_status_expired)
}

@Composable
internal fun statusSubtitle(status: MembershipUiStatus, expiresAtMillis: Long?): String = when (status) {
    MembershipUiStatus.CHECKING -> stringResource(R.string.membership_status_checking_desc)
    MembershipUiStatus.ACTIVE -> expiresAtMillis?.let {
        stringResource(R.string.membership_status_active_desc, formatDate(it))
    } ?: stringResource(R.string.membership_status_active_desc_no_date)
    MembershipUiStatus.INACTIVE -> stringResource(R.string.membership_status_inactive_desc)
    MembershipUiStatus.EXPIRED -> expiresAtMillis?.let {
        stringResource(R.string.membership_status_expired_desc, formatDate(it))
    } ?: stringResource(R.string.membership_status_expired_desc_no_date)
}

private fun formatDate(millis: Long): String {
    val formatter = SimpleDateFormat("d MMMM yyyy", Locale.getDefault())
    return formatter.format(Date(millis))
}
