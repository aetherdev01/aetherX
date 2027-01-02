package com.aether.x.ui.membership

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aether.x.R
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.openExternalUrl
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing

/** Layar bayar penuh: halaman pembayaran di dalam aplikasi, lalu kode lisensinya setelah lunas. */
@Composable
internal fun PurchaseScreen(state: PurchaseState, deviceId: String, onRetry: () -> Unit, onClose: () -> Unit) {
    val palette = LocalAetherPalette.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        ),
    ) {
        Column(Modifier.fillMaxSize().background(palette.bg).systemBarsPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.screen, end = 8.dp).height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.membership_pro_title),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                TextButton(onClick = onClose, shape = CircleShape) { Text(stringResource(R.string.purchase_close)) }
            }
            AnimatedContent(
                targetState = state,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentKey = { it::class },
                transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(260), 0.97f)) togetherWith fadeOut(tween(140)) },
                label = "purchase",
            ) { current ->
                when (current) {
                    PurchaseState.Preparing -> Centered {
                        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                        Body(stringResource(R.string.purchase_preparing))
                    }
                    is PurchaseState.Paying -> Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                stringResource(R.string.purchase_waiting),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        Checkout(current.link, Modifier.weight(1f).fillMaxWidth())
                    }
                    is PurchaseState.Done -> Done(current.key, onClose)
                    is PurchaseState.Failed -> Centered {
                        Headline(RemixIcons.Warning, palette.warning, stringResource(R.string.purchase_failed))
                        Body(stringResource(current.message))
                        if (current.message == R.string.purchase_error_test_mode) {
                            // Selama pembayaran dalam aplikasi belum dibuka, pembeli tetap bisa memakai jalur lama.
                            val context = LocalContext.current
                            val storeUrl = stringResource(R.string.membership_pro_purchase_url)
                            WideButton(stringResource(R.string.purchase_open_store)) { openExternalUrl(context, storeUrl) }
                            CopyDeviceId(deviceId)
                        } else {
                            WideButton(stringResource(R.string.purchase_retry), onRetry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Done(key: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val copied = stringResource(R.string.purchase_key_copied)
    Centered {
        Headline(RemixIcons.CheckCircle, LocalAetherPalette.current.success, stringResource(R.string.purchase_done))
        Body(stringResource(R.string.purchase_done_desc))
        Text(
            key,
            Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = LocalAetherPalette.current.textPrimary,
        )
        WideButton(stringResource(R.string.purchase_copy_key)) {
            clipboard.setText(AnnotatedString(key))
            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
        }
        TextButton(onClick = onClose, shape = CircleShape) { Text(stringResource(R.string.purchase_finish)) }
    }
}

/** ID ini didaftarkan di server supaya HP boleh mencoba pembayaran uji coba. */
@Composable
private fun CopyDeviceId(deviceId: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    TextButton(
        onClick = {
            clipboard.setText(AnnotatedString(deviceId))
            Toast.makeText(context, R.string.membership_device_id_copied, Toast.LENGTH_SHORT).show()
        },
        shape = CircleShape,
    ) { Text(stringResource(R.string.membership_device_id_copy_cd)) }
}

@Composable
private fun Centered(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().padding(horizontal = 28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    content = content,
)

@Composable
private fun Headline(icon: ImageVector, tint: Color, text: String) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(56.dp))
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = LocalAetherPalette.current.textPrimary,
    )
}

@Composable
private fun Body(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    textAlign = TextAlign.Center,
    color = LocalAetherPalette.current.textSecondary,
)

@Composable
private fun WideButton(label: String, onClick: () -> Unit) =
    LiquidButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp), shape = CircleShape) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }

// Halaman bayar membutuhkan JavaScript. Tidak ada jembatan ke kode aplikasi dan berkas lokal ditutup.
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Checkout(link: String, modifier: Modifier) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(enabled = canGoBack) { web?.goBack() }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.url.scheme == "https") return false
                        // Hanya ketukan pengguna yang boleh membuka aplikasi e-wallet.
                        if (request.hasGesture()) openWallet(context, request.url)
                        return true
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                        canGoBack = view.canGoBack()
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        canGoBack = false
                        (view.parent as? ViewGroup)?.removeView(view)
                        return true
                    }
                }
                setDownloadListener { url, _, _, _, _ ->
                    if (url.startsWith("https://")) openWallet(context, Uri.parse(url))
                }
                loadUrl(link)
                web = this
            }
        },
        onRelease = {
            web = null
            it.destroy()
        },
    )
}

private fun openWallet(context: Context, uri: Uri) {
    val opened = runCatching {
        val intent = if (uri.scheme == "intent") Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, uri)
        // Halaman web tidak boleh menunjuk komponen tertentu, termasuk layar internal aplikasi ini.
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }.isSuccess
    if (!opened) Toast.makeText(context, R.string.purchase_wallet_missing, Toast.LENGTH_SHORT).show()
}
