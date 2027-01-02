package com.aether.x.ui.tweak

import android.os.SystemClock
import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.core.apps.CompileLevel
import com.aether.x.core.apps.GameOptimizer
import com.aether.x.core.apps.OptimizeResult
import com.aether.x.core.apps.OptimizeState
import com.aether.x.core.apps.OptimizeStep
import com.aether.x.core.locale.str
import com.aether.x.ui.components.GameIcon
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AetherMonoFamily
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** Proses kompilasi satu game, tahap demi tahap. Android tidak memberi persentase, jadi tidak ada angka karangan. */
@Composable
internal fun GameOptimizeSheet(state: OptimizeState, onPlay: (String) -> Unit) {
    val palette = LocalAetherPalette.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            GameOptimizer.dismiss()
            then()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { GameOptimizer.dismiss() },
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.bg,
        contentColor = palette.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.textMuted) },
    ) {
        val view = LocalView.current
        DisposableEffect(state.running) {
            view.keepScreenOn = state.running
            onDispose { view.keepScreenOn = false }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = PageEdge, end = PageEdge, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Hero(state)
                Group(enterIndex = -1) {
                    OptimizeStep.entries.forEach { StepRow(it, state) }
                }
                AnimatedVisibility(
                    state.result != null,
                    enter = expandVertically(spring(0.9f, Spring.StiffnessMediumLow)) + fadeIn(tween(240, 80)),
                    exit = fadeOut(),
                ) { Outcome(state) }
            }
            Actions(state, onHide = { close() }, onPlay = { close { onPlay(state.pkg) } })
        }
    }
}

@Composable
private fun Hero(state: OptimizeState) {
    val palette = LocalAetherPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TracedIcon(state)
        Text(
            state.label,
            Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val color by animateColorAsState(
            when (state.result) {
                OptimizeResult.SUCCESS -> palette.success
                OptimizeResult.FAILED -> palette.danger
                null -> palette.textSecondary
            },
            label = "optimizeStatus",
        )
        AnimatedContent(
            when (state.result) {
                OptimizeResult.SUCCESS -> R.string.optimize_done
                OptimizeResult.FAILED -> state.error ?: R.string.optimize_error_failed
                null -> R.string.optimize_running
            },
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
            label = "optimizeStatusText",
        ) {
            Text(str(it), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.Center)
        }
        Elapsed(state)
    }
}

/** Garis berjalan mengitari ikon selama proses, lalu menutup penuh saat selesai. */
@Composable
private fun TracedIcon(state: OptimizeState) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val color by animateColorAsState(
        when (state.result) {
            OptimizeResult.SUCCESS -> palette.success
            OptimizeResult.FAILED -> palette.danger
            null -> palette.accent
        },
        tween(350), label = "traceColor",
    )
    val length = remember { Animatable(if (state.running) 0.28f else 1f) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(state.result) {
        if (state.running) return@LaunchedEffect length.snapTo(0.28f)
        if (reduceMotion) return@LaunchedEffect length.snapTo(1f)
        length.animateTo(1f, tween(520))
        if (state.result == OptimizeResult.SUCCESS) {
            pop.animateTo(1.07f, tween(120))
            pop.animateTo(1f, spring(0.45f, Spring.StiffnessMediumLow))
        }
    }
    val head = if (state.running && !reduceMotion) {
        rememberInfiniteTransition(label = "trace").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "traceHead",
        )
    } else null
    Box(
        Modifier
            .size(112.dp)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .drawWithCache {
                val width = 4.dp.toPx()
                val outline = Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(width / 2, width / 2, size.width - width / 2, size.height - width / 2),
                            CornerRadius(size.width * 0.29f),
                        ),
                    )
                }
                val measure = PathMeasure().apply { setPath(outline, true) }
                val stroke = Stroke(width, cap = StrokeCap.Round)
                val segment = Path()
                onDrawBehind {
                    drawPath(outline, color.copy(alpha = 0.16f), style = stroke)
                    if (length.value >= 1f) {
                        drawPath(outline, color, style = stroke)
                    } else {
                        val total = measure.length
                        val from = (head?.value ?: 0f) * total
                        val to = from + length.value * total
                        segment.reset()
                        measure.getSegment(from, to.coerceAtMost(total), segment, true)
                        if (to > total) measure.getSegment(0f, to - total, segment, true)
                        drawPath(segment, color, style = stroke)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) { GameIcon(state.icon, 92.dp) }
}

@Composable
private fun Elapsed(state: OptimizeState) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.running, state.startedAtMs) {
        while (state.running) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val end = if (state.running) now else state.finishedAtMs
    val seconds = ((end - state.startedAtMs) / 1000).coerceAtLeast(0)
    Text(
        "%02d:%02d".format(seconds / 60, seconds % 60),
        style = MaterialTheme.typography.labelLarge, fontFamily = AetherMonoFamily,
        color = LocalAetherPalette.current.textMuted,
    )
}

private enum class StepStatus { WAITING, ACTIVE, DONE, FAILED }

@Composable
private fun StepRow(step: OptimizeStep, state: OptimizeState) {
    val palette = LocalAetherPalette.current
    val context = LocalContext.current
    val status = when {
        step < state.step || state.result == OptimizeResult.SUCCESS -> StepStatus.DONE
        step > state.step -> StepStatus.WAITING
        state.running -> StepStatus.ACTIVE
        else -> StepStatus.FAILED
    }
    val titleColor by animateColorAsState(
        if (status == StepStatus.WAITING) palette.textMuted else palette.textPrimary, label = "stepTitle",
    )
    GroupItem {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AnimatedContent(
                status,
                transitionSpec = {
                    (scaleIn(spring(0.55f, Spring.StiffnessMedium), 0.4f) + fadeIn(tween(160))) togetherWith fadeOut(tween(100))
                },
                label = "stepIcon",
            ) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    when (it) {
                        StepStatus.WAITING -> Box(Modifier.size(18.dp).border(2.dp, palette.textMuted.copy(alpha = 0.5f), CircleShape))
                        StepStatus.ACTIVE -> CircularProgressIndicator(Modifier.size(20.dp), color = palette.accent, strokeWidth = 2.5.dp)
                        StepStatus.DONE -> Icon(RemixIcons.CheckCircle, null, Modifier.size(24.dp), tint = palette.success)
                        StepStatus.FAILED -> Icon(RemixIcons.WarningAmber, null, Modifier.size(24.dp), tint = palette.danger)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    str(
                        when (step) {
                            OptimizeStep.CHECK -> R.string.optimize_step_check
                            OptimizeStep.COMPILE -> R.string.optimize_step_compile
                            OptimizeStep.VERIFY -> R.string.optimize_step_verify
                        },
                    ),
                    style = MaterialTheme.typography.titleSmall, color = titleColor,
                )
                val detail = when {
                    step == OptimizeStep.CHECK && state.apkCount > 0 ->
                        str(R.string.optimize_apk_summary, state.apkCount, Formatter.formatShortFileSize(context, state.apkBytes))
                    step == OptimizeStep.COMPILE && status == StepStatus.ACTIVE ->
                        state.load?.file?.let { str(R.string.optimize_compiling_file, it) } ?: str(R.string.optimize_waiting_compiler)
                    step == OptimizeStep.VERIFY && status == StepStatus.DONE && state.levelAfter == null ->
                        str(R.string.optimize_status_unreadable)
                    else -> null
                }
                if (detail != null) Text(
                    detail, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (step == OptimizeStep.COMPILE) AnimatedVisibility(
            status == StepStatus.ACTIVE && state.load != null,
            enter = expandVertically(spring(0.9f, Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            val processors = remember { Runtime.getRuntime().availableProcessors() }
            Row(Modifier.fillMaxWidth().padding(start = 38.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Reading(
                    str(R.string.optimize_cpu_used),
                    state.load?.cores?.let { str(R.string.optimize_cores, String.format(Locale.getDefault(), "%.1f", it), processors) } ?: "–",
                    Modifier.weight(1f),
                )
                Reading(
                    str(R.string.optimize_ram_used),
                    state.load?.ramBytes?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) } ?: "–",
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Reading(label: String, value: String, modifier: Modifier) {
    val palette = LocalAetherPalette.current
    Column(modifier) {
        RollingText(value, MaterialTheme.typography.titleMedium, palette.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}

@Composable
private fun Outcome(state: OptimizeState) {
    val palette = LocalAetherPalette.current
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.levelAfter != null) Group(enterIndex = -1) {
            BeforeAfter(
                str(R.string.optimize_compiled_code),
                state.levelBefore?.let { str(it.label) } ?: "–",
                str(state.levelAfter.label),
            )
            if (state.codeBytesAfter > 0) BeforeAfter(
                str(R.string.optimize_code_size),
                Formatter.formatShortFileSize(context, state.codeBytesBefore),
                Formatter.formatShortFileSize(context, state.codeBytesAfter),
            )
        }
        if (state.result == OptimizeResult.SUCCESS) Text(
            str(R.string.optimize_note),
            Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
        )
        if (state.errorDetail.isNotBlank()) Text(
            state.errorDetail,
            Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodySmall, fontFamily = AetherMonoFamily, color = palette.textSecondary,
            maxLines = 6, overflow = TextOverflow.Ellipsis,
        )
    }
}

private val CompileLevel.label: Int
    get() = when (this) {
        CompileLevel.NONE -> R.string.optimize_level_none
        CompileLevel.PARTIAL -> R.string.optimize_level_partial
        CompileLevel.FULL -> R.string.optimize_level_full
    }

@Composable
private fun BeforeAfter(label: String, before: String, after: String) {
    val palette = LocalAetherPalette.current
    GroupItem {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(before, style = MaterialTheme.typography.titleSmall, color = palette.textMuted)
            Icon(RemixIcons.ArrowForward, str(R.string.optimize_becomes), Modifier.size(16.dp), tint = palette.textMuted)
            Text(after, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
        }
    }
}

@Composable
private fun Actions(state: OptimizeState, onHide: () -> Unit, onPlay: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LiquidOutlinedButton(onClick = onHide, modifier = Modifier.weight(1f)) {
            Text(str(if (state.running) R.string.optimize_hide else R.string.flash_close))
        }
        when (state.result) {
            OptimizeResult.SUCCESS -> LiquidButton(onClick = onPlay, modifier = Modifier.weight(1f)) {
                Text(str(R.string.optimize_play))
            }
            OptimizeResult.FAILED -> LiquidButton(
                onClick = { GameOptimizer.start(state.pkg, state.label, state.icon) },
                modifier = Modifier.weight(1f),
            ) { Text(str(R.string.optimize_retry)) }
            null -> Unit
        }
    }
}
