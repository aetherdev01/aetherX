package com.aether.x.ui.tweak

import android.content.ClipData
import android.content.ClipboardManager
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.x.R
import com.aether.x.core.kernel.FlashPhase
import com.aether.x.core.kernel.FlashState
import com.aether.x.core.kernel.ModuleFlasher
import com.aether.x.core.locale.str
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.components.animatedFractionState
import com.aether.x.ui.components.pulseAlphaState
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AetherMonoFamily
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Satu bottom sheet dari unduhan, konfirmasi, sampai hasil pemasangan. */
@Composable
internal fun ModuleFlashSheet(state: FlashState, onOpenPower: () -> Unit) {
    // Memeriksa berkas hanya sebentar; tombol di halaman modul yang menunjukkannya.
    if (state.phase == FlashPhase.CHECKING) return

    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val scope = rememberCoroutineScope()
    val running = state.phase == FlashPhase.RUNNING
    val isRunning by rememberUpdatedState(running)
    // Gagal sebelum pemasangan dimulai tidak punya keluaran untuk ditampilkan.
    val console = running || state.phase == FlashPhase.SUCCESS || (state.phase == FlashPhase.FAILED && state.module != null)
    // Selama memasang, sheet yang digeser atau diketuk di luar kembali ke tempatnya.
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !isRunning },
    )
    val bodyHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp

    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            ModuleFlasher.close(context)
            then()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { ModuleFlasher.close(context) },
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.bg,
        contentColor = palette.textPrimary,
        dragHandle = {
            val handle by animateFloatAsState(if (running) 0f else 1f, label = "flashHandle")
            BottomSheetDefaults.DragHandle(Modifier.graphicsLayer { alpha = handle }, color = palette.textMuted)
        },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !running),
    ) {
        val view = LocalView.current
        DisposableEffect(state.busy) {
            view.keepScreenOn = state.busy
            onDispose { view.keepScreenOn = false }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = PageEdge, end = PageEdge, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FlashHero(state, compact = console)
            AnimatedContent(
                targetState = when {
                    console -> 2
                    state.phase == FlashPhase.READY -> 1
                    else -> 0
                },
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 8 }) togetherWith fadeOut(tween(140)) using
                        SizeTransform { _, _ -> spring(0.85f, Spring.StiffnessMediumLow) }
                },
                label = "flashBody",
            ) { body ->
                when (body) {
                    2 -> FlashConsole(state.lines, running, Modifier.height(bodyHeight))
                    1 -> FlashDetails(state, Modifier.heightIn(max = bodyHeight))
                    else -> Box(Modifier.fillMaxWidth())
                }
            }
            FlashActions(state, onClose = { close() }, onOpenPower = { close(onOpenPower) })
        }
    }
}

/** Sisa guliran log tidak diteruskan ke sheet, jadi membaca log tidak ikut menutupnya. */
private val KeepScrollInside = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

@Composable
private fun FlashHero(state: FlashState, compact: Boolean) {
    val palette = LocalAetherPalette.current
    val orb by animateDpAsState(
        if (compact) 76.dp else 112.dp, spring(0.75f, Spring.StiffnessMediumLow), label = "flashOrb",
    )
    val module = state.module
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatusOrb(state, orb)
        Text(
            module?.name ?: state.title.ifBlank { str(R.string.flash_failed) },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp, start = 12.dp, end = 12.dp),
        )
        val status = when (state.phase) {
            FlashPhase.DOWNLOADING -> str(R.string.flash_downloading)
            FlashPhase.RUNNING -> str(R.string.flash_running)
            FlashPhase.SUCCESS -> str(R.string.flash_success)
            FlashPhase.FAILED -> str(state.error ?: R.string.flash_error_failed)
            else -> {
                val version = module?.version.orEmpty()
                val old = state.installedVersion.orEmpty()
                listOf(if (old.isBlank()) version else "$old  →  $version", module?.author.orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" · ")
            }
        }
        val statusColor by animateColorAsState(
            when (state.phase) {
                FlashPhase.SUCCESS -> palette.success
                FlashPhase.FAILED -> palette.danger
                else -> palette.textSecondary
            },
            label = "flashStatusColor",
        )
        AnimatedContent(
            status,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
            label = "flashStatus",
        ) {
            Text(
                it, style = MaterialTheme.typography.bodyMedium, color = statusColor,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        if (compact) ElapsedTime(state)
    }
}

/** Cincin status: persen unduhan, berputar saat memasang, lalu penuh hijau atau merah. */
@Composable
private fun StatusOrb(state: FlashState, size: Dp) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val phase = state.phase
    val color by animateColorAsState(
        when (phase) {
            FlashPhase.SUCCESS -> palette.success
            FlashPhase.FAILED -> palette.danger
            else -> palette.accent
        },
        tween(350), label = "orbColor",
    )
    val spinning = phase == FlashPhase.RUNNING || (phase == FlashPhase.DOWNLOADING && state.progress == null)
    val sweepState = animatedFractionState(
        when {
            phase == FlashPhase.DOWNLOADING && state.progress != null -> state.progress
            spinning -> 0.28f
            phase == FlashPhase.READY -> 0f
            else -> 1f
        },
    )
    val angle = if (spinning && !reduceMotion) {
        rememberInfiniteTransition(label = "orb").animateFloat(
            0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "orbAngle",
        )
    } else null
    val glow = if (spinning) pulseAlphaState(0.4f) else null

    // Berhasil: memantul sekali. Gagal: bergetar ke samping.
    val pop = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(phase) {
        if (reduceMotion) return@LaunchedEffect
        when (phase) {
            FlashPhase.SUCCESS -> {
                pop.snapTo(0.8f)
                pop.animateTo(1f, spring(0.35f, Spring.StiffnessMediumLow))
            }
            FlashPhase.FAILED -> listOf(-12f, 10f, -7f, 4f, 0f).forEach { shake.animateTo(it, tween(65)) }
            else -> Unit
        }
    }

    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                translationX = shake.value.dp.toPx()
            }
            .drawBehind {
                val sweep = sweepState.value.coerceIn(0f, 1f)
                val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                val corner = Offset(line.width / 2, line.width / 2)
                val arc = Size(this.size.width - line.width, this.size.height - line.width)
                drawCircle(color.copy(alpha = 0.14f * (glow?.value ?: 1f)), radius = this.size.minDimension / 2 - line.width * 2)
                drawArc(color.copy(alpha = 0.16f), 0f, 360f, false, corner, arc, style = line)
                if (sweep > 0.005f) drawArc(color, (angle?.value ?: 0f) - 90f, 360f * sweep, false, corner, arc, style = line)
            },
        contentAlignment = Alignment.Center,
    ) {
        val progress = state.progress
        if (phase == FlashPhase.DOWNLOADING && progress != null) {
            Text(
                "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary,
            )
        } else {
            AnimatedContent(
                phase,
                transitionSpec = {
                    (scaleIn(spring(0.5f, Spring.StiffnessMedium), 0.3f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.5f) + fadeOut())
                },
                label = "orbIcon",
            ) {
                Icon(
                    when (it) {
                        FlashPhase.DOWNLOADING -> RemixIcons.Download
                        FlashPhase.RUNNING -> RemixIcons.Bolt
                        FlashPhase.SUCCESS -> RemixIcons.Check
                        FlashPhase.FAILED -> RemixIcons.Warning
                        else -> RemixIcons.Layers
                    },
                    contentDescription = null, tint = color, modifier = Modifier.size(size * 0.36f),
                )
            }
        }
    }
}

@Composable
private fun ElapsedTime(state: FlashState) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.phase) {
        while (state.phase == FlashPhase.RUNNING) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val end = if (state.finishedAtMs > 0) state.finishedAtMs else now
    val seconds = ((end - state.startedAtMs) / 1000).coerceAtLeast(0)
    Text(
        "%02d:%02d".format(seconds / 60, seconds % 60),
        style = MaterialTheme.typography.labelLarge, fontFamily = AetherMonoFamily,
        color = LocalAetherPalette.current.textMuted,
    )
}

@Composable
private fun FlashDetails(state: FlashState, modifier: Modifier) {
    val palette = LocalAetherPalette.current
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(palette.warningContainer).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(RemixIcons.WarningAmber, contentDescription = null, tint = palette.warning, modifier = Modifier.size(22.dp))
            Text(str(R.string.flash_confirm_warning), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        }
        state.module?.description?.takeIf { it.isNotBlank() }?.let { DetailBlock(str(R.string.flash_about), it) }
        state.changelog?.let { DetailBlock(str(R.string.flash_changelog), it) }
    }
}

@Composable
private fun DetailBlock(title: String, text: String) {
    val palette = LocalAetherPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(palette.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
    }
}

@Composable
private fun FlashConsole(lines: List<String>, running: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    // Ikuti baris terbaru sampai pengguna menggulir sendiri; lanjut lagi saat kembali ke bawah.
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(dragged, list.isScrollInProgress) {
        if (dragged) follow = false else if (!list.isScrollInProgress && !list.canScrollForward) follow = true
    }
    LaunchedEffect(lines, follow) {
        if (follow && lines.isNotEmpty()) list.scrollToItem(lines.size)
    }
    var newest by remember { mutableIntStateOf(-1) }

    Column(
        modifier.fillMaxWidth().nestedScroll(KeepScrollInside).clip(RoundedCornerShape(24.dp)).background(palette.surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(RemixIcons.Terminal, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
            Text(
                str(R.string.flash_log_lines, lines.size),
                style = MaterialTheme.typography.labelLarge, color = palette.textSecondary, modifier = Modifier.weight(1f),
            )
            IconButton(
                enabled = lines.isNotEmpty(),
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("log", lines.joinToString("\n")))
                },
            ) { Icon(RemixIcons.ContentCopy, str(R.string.flash_copy_log), modifier = Modifier.size(20.dp)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            SelectionContainer {
                LazyColumn(
                    Modifier.fillMaxSize(), state = list,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(lines) { index, line ->
                        // Hanya baris yang baru datang yang beranimasi, bukan saat digulir ulang.
                        val fresh = remember { index > newest }
                        LaunchedEffect(Unit) { newest = maxOf(newest, index) }
                        LogLine(line, fresh)
                    }
                    item { if (running) Cursor() }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !follow,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                FilledIconButton(
                    onClick = {
                        scope.launch { list.animateScrollToItem(lines.size) }
                        follow = true
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(palette.accent, palette.onAccent),
                ) { Icon(RemixIcons.ExpandMore, str(R.string.flash_jump_latest)) }
            }
        }
    }
}

private val ErrorLine = Regex("""^\s*!|\b(error|failed|failure|abort(ed)?)\b""", RegexOption.IGNORE_CASE)
private val WarningLine = Regex("""\bwarn(ing)?\b""", RegexOption.IGNORE_CASE)
private val BannerLine = Regex("""^[\s*=#\-_~+|]+$""")

@Composable
private fun LogLine(line: String, fresh: Boolean) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val enter = remember { Animatable(if (fresh && !reduceMotion) 0f else 1f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(200)) }
    val color: Color = when {
        ErrorLine.containsMatchIn(line) -> palette.danger
        WarningLine.containsMatchIn(line) -> palette.warning
        BannerLine.matches(line) -> palette.textMuted
        else -> palette.textPrimary
    }
    Text(
        line,
        style = TextStyle(fontFamily = AetherMonoFamily, fontSize = 12.sp, lineHeight = 17.sp),
        color = color,
        modifier = Modifier.fillMaxWidth().graphicsLayer {
            alpha = enter.value
            translationX = (1f - enter.value) * -10.dp.toPx()
        },
    )
}

@Composable
private fun Cursor() {
    val blink = pulseAlphaState(0.1f)
    Box(
        Modifier.padding(top = 2.dp).size(width = 8.dp, height = 14.dp).graphicsLayer { alpha = blink?.value ?: 1f }
            .clip(CircleShape).background(LocalAetherPalette.current.accent),
    )
}

@Composable
private fun FlashActions(state: FlashState, onClose: () -> Unit, onOpenPower: () -> Unit) {
    val context = LocalContext.current
    AnimatedVisibility(visible = state.phase != FlashPhase.RUNNING) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val before = state.phase == FlashPhase.READY || state.phase == FlashPhase.DOWNLOADING
            LiquidOutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(1f),
            ) { Text(str(if (before) R.string.membership_logout_cancel else R.string.flash_close)) }
            when (state.phase) {
                FlashPhase.READY -> LiquidButton(
                    onClick = { ModuleFlasher.install(context) },
                    modifier = Modifier.weight(1f),
                ) { Text(str(R.string.flash_install)) }
                FlashPhase.SUCCESS -> LiquidButton(
                    onClick = onOpenPower,
                    modifier = Modifier.weight(1f),
                ) { Text(str(R.string.modules_open_power)) }
                else -> Unit
            }
        }
    }
}
