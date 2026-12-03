package com.aether.x.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import com.example.liquidglass.LiquidGlassToast

/** Prefer QWEA0's native glass toast; keep a safe system-toast fallback for wrapped/non-Activity contexts. */
fun Context.showAetherToast(message: String) {
    val activity = findActivity()
    if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
        val shown = runCatching {
            LiquidGlassToast.makeText(activity, message, LiquidGlassToast.LENGTH_SHORT).show()
        }.isSuccess
        if (shown) return
    }
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
