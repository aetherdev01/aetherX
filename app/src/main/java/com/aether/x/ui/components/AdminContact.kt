package com.aether.x.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette

/** Buka tautan di aplikasi lain. Kalau tidak ada yang bisa membukanya, alamatnya ditampilkan. */
fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}

/** Baris "Hubungi admin" untuk dipakai di dalam [Group]. */
@Composable
fun AdminContactItem() {
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    val url = str(R.string.maintenance_telegram_url)
    GroupItem(onClick = { openExternalUrl(context, url) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(R.drawable.ic_social_telegram), null, Modifier.size(28.dp).clip(CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(str(R.string.admin_contact_title), style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(str(R.string.admin_contact_desc), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
            Icon(RemixIcons.OpenInNew, null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
        }
    }
}
