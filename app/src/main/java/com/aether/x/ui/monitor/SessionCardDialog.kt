package com.aether.x.ui.monitor

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.core.apps.GameProfileCatalog
import com.aether.x.core.locale.str
import com.aether.x.core.monitor.GameSession
import com.aether.x.core.share.SessionCardRenderer
import com.aether.x.core.share.SessionCardSharer
import com.aether.x.ui.components.PopupDialogPanel
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pratinjau kartu hasil main. Gambar baru keluar dari aplikasi setelah pengguna menekan Bagikan. */
@Composable
fun SessionCardDialog(session: GameSession, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val scope = rememberCoroutineScope()
    var card by remember(session.id) { mutableStateOf<Bitmap?>(null) }
    var error by remember(session.id) { mutableStateOf<String?>(null) }
    var sharing by remember { mutableStateOf(false) }

    LaunchedEffect(session.id, palette) {
        try {
            val icon = GameProfileCatalog.loadIconForPackage(context, session.packageName)
            card = withContext(Dispatchers.Default) {
                SessionCardRenderer(context, palette).render(
                    session, icon?.asAndroidBitmap(), formatDate(session.startedAtMs), formatDuration(session.durationMs),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = str(R.string.session_card_render_failed)
        }
    }

    fun share(bitmap: Bitmap) {
        if (sharing) return
        sharing = true
        error = null
        scope.launch {
            try {
                val text = str(R.string.session_card_share_text, session.gameName, session.averageFps ?: 0)
                val intent = SessionCardSharer.createIntent(context, session, bitmap, text)
                context.startActivity(Intent.createChooser(intent, str(R.string.session_card_title)))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = str(R.string.session_card_share_failed)
            } finally {
                sharing = false
            }
        }
    }

    val ready = card
    PopupDialogPanel(
        onDismissRequest = onDismiss,
        title = str(R.string.session_card_title),
        icon = RemixIcons.Share,
        confirmLabel = if (ready != null) str(R.string.session_card_share) else null,
        onConfirm = ready?.let { bitmap -> { share(bitmap) } },
        dismissLabel = str(R.string.membership_logout_cancel),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.heightIn(max = 420.dp).aspectRatio(4f / 5f), contentAlignment = Alignment.Center) {
                if (ready != null) {
                    Image(
                        ready.asImageBitmap(), str(R.string.session_card_preview, session.gameName),
                        Modifier.clip(RoundedCornerShape(16.dp)),
                    )
                } else if (error == null) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.danger) }
        }
    }
}
