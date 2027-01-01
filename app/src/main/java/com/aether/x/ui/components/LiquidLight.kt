package com.aether.x.ui.components

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Arah cahaya bawaan: dari kiri atas. */
private val RestLight = Offset(-0.447f, -0.894f)

/** Perubahan di bawah ini diabaikan supaya getaran tangan tidak memaksa kaca digambar ulang. */
private const val LIGHT_STEP = 0.05f
private const val SMOOTHING = 0.25f

/**
 * Arah datang cahaya pada kaca, mengikuti kemiringan HP. Sensor hanya menyala selama layar tampil,
 * dan mati saat "Kurangi animasi" aktif.
 */
@Composable
internal fun rememberLiquidLight(): State<Offset> {
    val light = remember { mutableStateOf(RestLight) }
    if (LocalReduceMotionEnabled.current) {
        light.value = RestLight
        return light
    }
    val context = LocalContext.current
    LifecycleResumeEffect(context) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            private var smooth = light.value

            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0] / SensorManager.GRAVITY_EARTH
                val y = event.values[1] / SensorManager.GRAVITY_EARTH
                // 0.6 kira-kira sudut HP saat dipegang biasa; di situ cahayanya kembali ke arah bawaan.
                val raw = Offset(RestLight.x + x * 1.3f, RestLight.y - (y - 0.6f) * 0.5f)
                smooth += (raw - smooth) * SMOOTHING
                val length = smooth.getDistance()
                if (length < 0.05f) return
                val next = smooth / length
                if ((next - light.value).getDistance() >= LIGHT_STEP) light.value = next
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { manager?.unregisterListener(listener) }
    }
    return light
}
