package com.aether.x.ui.tweak

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.DisposableEffect
import com.aether.x.R
import com.aether.x.core.kernel.FlashPhase
import com.aether.x.core.kernel.FlashState
import com.aether.x.core.kernel.ModuleFlasher
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AetherMonoFamily
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing

/** Konfirmasi isi .zip, lalu konsol layar penuh yang menampilkan keluaran pemasang secara langsung. */
@Composable
internal fun ModuleFlashDialog(state: FlashState, onOpenPower: () -> Unit) {
    val context = LocalContext.current
    val module = state.module
    when {
        state.phase == FlashPhase.CHECKING -> Unit
        state.phase == FlashPhase.READY && module != null -> PopupDialog(
            onDismissRequest = { ModuleFlasher.close(context) },
            icon = RemixIcons.Layers,
            title = module.name,
            message = listOf(
                listOf(module.version, module.author).filter { it.isNotBlank() }.joinToString(" · "),
                module.description,
                stringResource(R.string.flash_confirm_warning),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            confirmLabel = stringResource(R.string.flash_install),
            onConfirm = { ModuleFlasher.install(context) },
            dismissLabel = stringResource(R.string.membership_logout_cancel),
        )
        // Gagal sebelum pemasangan dimulai: tidak ada keluaran untuk ditampilkan.
        module == null -> PopupDialog(
            onDismissRequest = { ModuleFlasher.close(context) },
            icon = RemixIcons.Warning,
            title = stringResource(R.string.flash_failed),
            message = state.error?.let { stringResource(it) }.orEmpty(),
            confirmLabel = stringResource(R.string.flash_close),
            onConfirm = { ModuleFlasher.close(context) },
        )
        else -> FlashConsole(state, module.name, onOpenPower)
    }
}

@Composable
private fun FlashConsole(state: FlashState, name: String, onOpenPower: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val running = state.phase == FlashPhase.RUNNING

    Dialog(
        onDismissRequest = { ModuleFlasher.close(context) },
        properties = DialogProperties(
            dismissOnBackPress = !running,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(running) {
            view.keepScreenOn = running
            onDispose { view.keepScreenOn = false }
        }
        Surface(Modifier.fillMaxSize(), color = palette.bg, contentColor = palette.textPrimary) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(Spacing.screen),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).animateContentSize()) {
                        Text(name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = when (state.phase) {
                                FlashPhase.SUCCESS -> stringResource(R.string.flash_success)
                                FlashPhase.FAILED -> stringResource(state.error ?: R.string.flash_error_failed)
                                else -> stringResource(R.string.flash_running)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = when (state.phase) {
                                FlashPhase.SUCCESS -> palette.success
                                FlashPhase.FAILED -> palette.danger
                                else -> palette.textSecondary
                            },
                        )
                    }
                    IconButton(
                        enabled = state.lines.isNotEmpty(),
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("log", state.lines.joinToString("\n")))
                        },
                    ) { Icon(RemixIcons.ContentCopy, stringResource(R.string.flash_copy_log)) }
                }
                if (running) LinearProgressIndicator(Modifier.fillMaxWidth(), color = palette.accent)

                FlashOutput(state.lines, Modifier.weight(1f).fillMaxWidth())

                if (!running) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        LiquidOutlinedButton(
                            onClick = { ModuleFlasher.close(context) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.flash_close)) }
                        if (state.phase == FlashPhase.SUCCESS) {
                            LiquidButton(
                                onClick = {
                                    ModuleFlasher.close(context)
                                    onOpenPower()
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.modules_open_power)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashOutput(lines: List<String>, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    LaunchedEffect(lines) {
        // Ikuti baris terbaru, kecuali pengguna sedang menggulir sendiri ke atas.
        val lastVisible = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        val drawn = list.layoutInfo.totalItemsCount
        if (lines.isNotEmpty() && !list.isScrollInProgress && lastVisible >= drawn - 3) {
            list.scrollToItem(lines.lastIndex)
        }
    }
    SelectionContainer(modifier.aetherCardSurface(RoundedCornerShape(20.dp))) {
        LazyColumn(Modifier.fillMaxSize().padding(Spacing.md), state = list) {
            items(lines) { line ->
                Text(line, style = TextStyle(fontFamily = AetherMonoFamily, fontSize = 12.sp, lineHeight = 17.sp))
            }
        }
    }
}
