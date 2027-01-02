package com.aether.x.ui.membership

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.ui.components.AdminContactItem
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.InfoItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.openExternalUrl
import com.aether.x.ui.components.withoutBottom
import com.aether.x.ui.dashboard.DailyBonusCard
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AccentAmber
import com.aether.x.ui.theme.AccentBlue
import com.aether.x.ui.theme.AccentGreen
import com.aether.x.ui.theme.AccentRed
import com.aether.x.ui.theme.AetherViolet
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Halaman Keanggotaan: daftar berkelompok yang sama dengan Pengaturan, tanpa kartu hias. */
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
    val purchase by viewModel.purchase.collectAsStateWithLifecycle()
    purchase?.let { PurchaseScreen(it, viewModel.deviceId, onRetry = viewModel::buy, onClose = viewModel::closePurchase) }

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

    val active = shown == MembershipUiStatus.ACTIVE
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
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        PageHeader(title = stringResource(R.string.membership_headline))

        Box {
            Group(enterIndex = 0) { StatusItem(shown, expiresAtMillis) }
            if (!LocalReduceMotionEnabled.current) ConfettiBurst(celebrate, Modifier.matchParentSize())
        }

        if (active) {
            LicenseGroup(maskedKey, viewModel.deviceId, viewModel::logout)
        } else {
            Group(title = stringResource(R.string.membership_key_title), enterIndex = 1) {
                GroupItem {
                    KeyField(keyInput, viewModel::setKeyInput, enabled = !isSubmitting, isError = errorMessage != null)
                    errorMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = AccentRed)
                    }
                    ActivateButton(isSubmitting, activationStage, viewModel::activate)
                }
            }
        }

        Group(title = stringResource(R.string.membership_pro_title), enterIndex = 2) {
            if (viewModel.canPayInApp) PriceItem(renew = active, onBuy = viewModel::buy) else if (!active) PriceItem()
            GroupItem {
                BENEFITS.forEach { (icon, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(icon, null, tint = LocalAetherPalette.current.accent, modifier = Modifier.size(22.dp))
                        Text(
                            stringResource(text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalAetherPalette.current.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Group(title = stringResource(R.string.membership_help_title), enterIndex = 3) { AdminContactItem() }

        // Tunggu status membership selesai diperiksa; bonus hanya untuk non-VIP.
        if (shown == MembershipUiStatus.INACTIVE || shown == MembershipUiStatus.EXPIRED) {
            DailyBonusCard(modifier = Modifier.cardEnterAnimation(index = 4))
        }
    }
}

private val BENEFITS: List<Pair<ImageVector, Int>>
    get() = listOf(
        RemixIcons.Bolt to R.string.membership_benefit_1,
        RemixIcons.RocketLaunch to R.string.membership_benefit_2,
        RemixIcons.People to R.string.membership_benefit_3,
        RemixIcons.Block to R.string.membership_benefit_4,
    )

@Composable
private fun StatusItem(status: MembershipUiStatus, expiresAtMillis: Long?) {
    val palette = LocalAetherPalette.current
    val active = status == MembershipUiStatus.ACTIVE
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MINUTE_MS)
            value = System.currentTimeMillis()
        }
    }
    GroupItem {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (status == MembershipUiStatus.CHECKING) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
            } else {
                Icon(
                    if (active) RemixIcons.CheckCircle else RemixIcons.WorkspacePremium,
                    contentDescription = null,
                    tint = when (status) {
                        MembershipUiStatus.ACTIVE -> palette.accent
                        MembershipUiStatus.EXPIRED -> palette.warning
                        else -> palette.textSecondary
                    },
                    modifier = Modifier.size(28.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    statusHeadline(status),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    statusSubtitle(status, expiresAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            if (active && expiresAtMillis != null) {
                Text(
                    remainingLabel(expiresAtMillis - now),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
            }
        }
    }
}

@Composable
private fun KeyField(value: String, onValueChange: (String) -> Unit, enabled: Boolean, isError: Boolean) {
    val palette = LocalAetherPalette.current
    var visible by remember { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.membership_key_placeholder), maxLines = 1) },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) RemixIcons.VisibilityOff else RemixIcons.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.membership_key_hide_cd else R.string.membership_key_show_cd,
                    ),
                )
            }
        },
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = palette.surfaceAlt,
            unfocusedContainerColor = palette.surfaceAlt,
            disabledContainerColor = palette.surfaceAlt,
            errorContainerColor = palette.surfaceAlt,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun ActivateButton(isSubmitting: Boolean, activationStage: ActivationStage, onClick: () -> Unit) {
    LiquidButton(
        onClick = onClick,
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = CircleShape,
    ) {
        Crossfade(isSubmitting to activationStage, label = "membershipActivate") { (submitting, stage) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (submitting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    stringResource(
                        when {
                            !submitting -> R.string.membership_activate_button
                            stage == ActivationStage.CHECKING_GUARD -> R.string.membership_activate_stage_checking_guard
                            stage == ActivationStage.CONNECTING -> R.string.membership_activate_stage_connecting
                            else -> R.string.membership_activate_stage_verifying
                        },
                    ),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Satu-satunya paket: Rp15.000 per bulan. */
@Composable
private fun PriceItem(renew: Boolean = false, onBuy: (() -> Unit)? = null) {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val purchaseUrl = stringResource(R.string.membership_pro_purchase_url)
    GroupItem {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.membership_pro_plan_monthly_price),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    stringResource(R.string.membership_pro_plan_price_unit),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            LiquidButton(onClick = onBuy ?: { openExternalUrl(context, purchaseUrl) }, modifier = Modifier.height(48.dp), shape = CircleShape) {
                Text(stringResource(if (renew) R.string.purchase_renew else R.string.membership_pro_cta), fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            stringResource(
                when {
                    renew -> R.string.purchase_renew_desc
                    onBuy != null -> R.string.purchase_desc
                    else -> R.string.membership_pro_description
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun LicenseGroup(maskedKey: String?, deviceId: String, onLogout: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val clipboard = LocalClipboardManager.current
    val copied = stringResource(R.string.membership_device_id_copied)
    var confirmLogout by remember { mutableStateOf(false) }

    Group(title = stringResource(R.string.membership_key_label), enterIndex = 1) {
        InfoItem(stringResource(R.string.membership_key_label), maskedKey ?: "\u2022\u2022\u2022\u2022", RemixIcons.VpnKey)
        InfoItem(stringResource(R.string.membership_device_label), "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}", RemixIcons.PhoneAndroid)
        ActionItem(RemixIcons.ContentCopy, stringResource(R.string.membership_device_id_copy_cd), palette.accent) {
            clipboard.setText(AnnotatedString(deviceId))
            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
        }
        ActionItem(RemixIcons.Logout, stringResource(R.string.membership_logout_button), AccentRed) { confirmLogout = true }
    }

    if (confirmLogout) {
        PopupDialog(
            onDismissRequest = { confirmLogout = false },
            icon = RemixIcons.Logout,
            iconTint = AccentRed,
            title = stringResource(R.string.membership_logout_confirm_title),
            message = stringResource(R.string.membership_logout_confirm_message),
            confirmLabel = stringResource(R.string.membership_logout_confirm_action),
            onConfirm = {
                confirmLogout = false
                onLogout()
            },
            confirmIsDestructive = true,
            dismissLabel = stringResource(R.string.membership_logout_cancel),
        )
    }
}

@Composable
private fun ActionItem(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    GroupItem(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tint)
        }
    }
}

private const val MINUTE_MS = 60_000L

@Composable
private fun remainingLabel(millis: Long): String {
    val minutes = (millis / MINUTE_MS).coerceAtLeast(0L).toInt()
    return when {
        minutes >= 1_440 -> stringResource(R.string.membership_days_left, minutes / 1_440)
        minutes >= 60 -> stringResource(R.string.membership_hours_left, minutes / 60)
        else -> stringResource(R.string.membership_minutes_left, minutes)
    }
}

/** Letupan confetti singkat saat lisensi baru diaktifkan. Tidak menangkap sentuhan. */
@Composable
private fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    var seed by remember { mutableIntStateOf(0) }
    val colors = listOf(AccentGreen, AetherViolet, AccentBlue, AccentAmber, Color.White)

    LaunchedEffect(trigger) {
        if (trigger > 0) {
            seed = trigger
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1600, easing = LinearOutSlowInEasing))
        }
    }

    Canvas(modifier = modifier) {
        val p = progress.value
        if (p <= 0f || p >= 1f) return@Canvas
        val rnd = Random(seed)
        val cx = size.width / 2f
        val cy = size.height * 0.38f
        repeat(40) { i ->
            val angle = rnd.nextFloat() * 2f * PI.toFloat()
            val speed = (0.30f + rnd.nextFloat() * 0.70f) * size.width * 0.62f
            val dist = speed * p
            val gravity = size.height * 0.45f * p * p
            val x = cx + cos(angle) * dist
            val y = cy + sin(angle) * dist + gravity
            val a = (1f - p).coerceIn(0f, 1f)
            val s = 5.dp.toPx() * (0.6f + rnd.nextFloat() * 0.8f)
            val spin = rnd.nextFloat() * 360f + p * 540f
            rotate(degrees = spin, pivot = Offset(x, y)) {
                drawRect(
                    color = colors[i % colors.size].copy(alpha = a),
                    topLeft = Offset(x - s / 2f, y - s / 4f),
                    size = Size(s, s / 2f),
                )
            }
        }
    }
}

@Composable
private fun statusHeadline(status: MembershipUiStatus): String = when (status) {
    MembershipUiStatus.CHECKING -> stringResource(R.string.membership_status_checking)
    MembershipUiStatus.ACTIVE -> stringResource(R.string.membership_status_active)
    MembershipUiStatus.INACTIVE -> stringResource(R.string.membership_status_inactive)
    MembershipUiStatus.EXPIRED -> stringResource(R.string.membership_status_expired)
}

@Composable
private fun statusSubtitle(status: MembershipUiStatus, expiresAtMillis: Long?): String = when (status) {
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
