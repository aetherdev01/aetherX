package com.aether.x.ui.tweak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.kernel.KernelTrial
import com.aether.x.core.kernel.KernelTrialState
import com.aether.x.ui.components.slideSpring
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.theme.LocalAetherPalette

/** Hitung mundur uji coba. Mengambang di atas navbar supaya layar tetap bisa dipakai menguji. */
@Composable
fun KernelTrialBar(modifier: Modifier = Modifier, onKept: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val trial by KernelTrial.state.collectAsStateWithLifecycle()
    // Isi terakhir dipertahankan selama animasi keluar.
    val last = remember { arrayOf(KernelTrialState("", 0)) }
    trial?.let { last[0] = it }
    val shown = last[0]
    val fraction by animateFloatAsState(
        shown.secondsLeft / KernelTrial.SECONDS.toFloat(),
        tween(1_000, easing = LinearEasing),
        label = "trialCountdown",
    )

    AnimatedVisibility(
        visible = trial != null,
        modifier = modifier,
        enter = fadeIn() + slideInVertically(slideSpring(0.8f, Spring.StiffnessMediumLow)) { it },
        exit = fadeOut() + slideOutVertically { it },
    ) {
        Surface(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = palette.surfaceRaised,
            contentColor = palette.textPrimary,
            border = BorderStroke(1.dp, palette.stroke),
            shadowElevation = 10.dp,
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.trial_bar_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.trial_bar_detail, shown.label, shown.secondsLeft),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.accent,
                    trackColor = palette.accent.copy(alpha = 0.18f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidOutlinedButton(onClick = { KernelTrial.revert(context) }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.trial_revert))
                    }
                    LiquidButton(
                        onClick = {
                            KernelTrial.keep(context, onKept)
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.trial_keep)) }
                }
            }
        }
    }
}
