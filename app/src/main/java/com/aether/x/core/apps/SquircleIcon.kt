package com.aether.x.core.apps

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Mengubah ikon aplikasi apa pun (adaptif, kotak, bulat) menjadi kotak membulat penuh seperti di iOS. */
internal object SquircleIcon {

    fun render(drawable: Drawable, size: Int): Bitmap {
        val art = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(art)
        if (drawable is AdaptiveIconDrawable) {
            // Lapisan ikon adaptif 1,5x lebih besar dari bagian yang terlihat.
            val inset = size / 4
            listOfNotNull(drawable.background, drawable.foreground).forEach {
                it.setBounds(-inset, -inset, size + inset, size + inset)
                it.draw(canvas)
            }
            if (!cornersOpaque(art)) onPlate(art, 1f)
        } else {
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            // Ikon lama yang sudah kotak dibesarkan sedikit supaya sudut bawaannya tidak terlihat.
            if (cornersOpaque(art)) redraw(art, 1.06f, null) else onPlate(art, 0.8f)
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(out).drawPath(squircle(size.toFloat()), paint)
        art.recycle()
        out.prepareToDraw()
        return out
    }

    private fun cornersOpaque(bitmap: Bitmap): Boolean {
        val near = (bitmap.width * 0.08f).toInt()
        val far = bitmap.width - 1 - near
        return listOf(near to near, far to near, near to far, far to far)
            .all { (x, y) -> Color.alpha(bitmap.getPixel(x, y)) > 240 }
    }

    private fun onPlate(art: Bitmap, scale: Float) = redraw(art, scale, plateColor(art))

    private fun redraw(art: Bitmap, scale: Float, plate: Int?) {
        val copy = art.copy(Bitmap.Config.ARGB_8888, false)
        art.eraseColor(plate ?: Color.TRANSPARENT)
        val center = art.width / 2f
        Canvas(art).apply {
            scale(scale, scale, center, center)
            drawBitmap(copy, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        copy.recycle()
    }

    /** Warna dominan ikon yang dicampur putih, untuk latar ikon yang bentuknya tidak kotak. */
    private fun plateColor(bitmap: Bitmap): Int {
        var r = 0; var g = 0; var b = 0; var count = 0
        val step = (bitmap.width / 24).coerceAtLeast(1)
        for (x in 0 until bitmap.width step step) for (y in 0 until bitmap.height step step) {
            val pixel = bitmap.getPixel(x, y)
            if (Color.alpha(pixel) > 200) {
                r += Color.red(pixel); g += Color.green(pixel); b += Color.blue(pixel); count++
            }
        }
        if (count == 0) return Color.WHITE
        fun mix(sum: Int) = (255 * 0.82f + sum / count * 0.18f).toInt().coerceIn(0, 255)
        return Color.rgb(mix(r), mix(g), mix(b))
    }

    private fun squircle(size: Float): Path {
        val half = size / 2f
        val steps = 160
        return Path().apply {
            for (i in 0 until steps) {
                val angle = 2 * PI * i / steps
                val x = half + half * curve(cos(angle))
                val y = half + half * curve(sin(angle))
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

    private fun curve(value: Double): Float = (sign(value) * abs(value).pow(2.0 / 5.0)).toFloat()
}
