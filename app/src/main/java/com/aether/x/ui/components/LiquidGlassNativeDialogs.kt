package com.aether.x.ui.components

import android.app.Activity
import android.content.DialogInterface
import androidx.appcompat.app.AlertDialog
import com.example.liquidglass.LiquidGlassDialogBuilder

/** Native View-system dialog helper for screens/components implemented with Android Views. */
fun Activity.showAetherLiquidGlassDialog(
    title: CharSequence,
    message: CharSequence,
    positiveLabel: CharSequence,
    onPositive: () -> Unit,
    negativeLabel: CharSequence? = null,
    onNegative: (() -> Unit)? = null,
): AlertDialog {
    val builder = LiquidGlassDialogBuilder(this)
        .setTitle(title)
        .setMessage(message)
        .setPositiveButton(positiveLabel) { dialog: DialogInterface, _ ->
            onPositive()
            dialog.dismiss()
        }

    if (negativeLabel != null) {
        builder.setNegativeButton(negativeLabel) { dialog: DialogInterface, _ ->
            onNegative?.invoke()
            dialog.dismiss()
        }
    }
    return builder.show()
}
