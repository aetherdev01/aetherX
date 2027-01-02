package com.aether.x.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import com.aether.x.ui.icons.RemixIcons

/**
 * Ikon game di semua layar. Bentuk kotak membulatnya sudah dicetak ke bitmap oleh GameProfileCatalog,
 * jadi di sini tidak ada clip yang harus dihitung ulang saat digulir atau dianimasikan.
 */
@Composable
fun GameIcon(icon: ImageBitmap?, size: Dp, description: String? = null, modifier: Modifier = Modifier) {
    if (icon != null) Image(icon, description, modifier.size(size))
    else IconBadge(RemixIcons.SportsEsports, size = size, shape = RoundedCornerShape(size * 0.26f))
}
