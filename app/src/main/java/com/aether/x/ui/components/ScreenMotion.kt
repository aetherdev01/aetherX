package com.aether.x.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset

/**
 * Pegas untuk geseran transisi, selesai begitu sisanya di bawah satu piksel. Tanpa ambang ini pegas
 * terus berjalan tak terlihat dan layar lama ikut tertahan di komposisi.
 */
internal fun slideSpring(dampingRatio: Float, stiffness: Float): FiniteAnimationSpec<IntOffset> =
    spring(dampingRatio, stiffness, IntOffset.VisibilityThreshold)

/** Layar masuk. [direction] 1 = maju (dari kanan), -1 = kembali (dari kiri). */
internal fun screenEnter(direction: Int, reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(70))
    } else {
        fadeIn(tween(220, delayMillis = 30)) +
            slideInHorizontally(slideSpring(0.92f, 420f)) { direction * it / 9 } +
            scaleIn(spring(0.92f, 420f, 0.0005f), initialScale = 0.975f)
    }

/** Layar keluar: memudar sedikit lebih lama dari jeda masuk supaya tidak ada kedipan kosong. */
internal fun screenExit(direction: Int, reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(60))
    } else {
        fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -direction * it / 14 }
    }
