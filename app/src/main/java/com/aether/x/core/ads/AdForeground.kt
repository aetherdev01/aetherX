package com.aether.x.core.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Layar mana yang sedang dipakai. Iklan hanya dimuat dan ditampilkan saat aplikasi terlihat. */
object AdForeground : Application.ActivityLifecycleCallbacks {

    private var started = 0

    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    /** Dikosongkan saat onPause, jadi tidak menahan Activity yang sudah ditutup. */
    private val _resumed = MutableStateFlow<Activity?>(null)
    val resumed: StateFlow<Activity?> = _resumed.asStateFlow()

    fun install(app: Application) = app.registerActivityLifecycleCallbacks(this)

    override fun onActivityStarted(activity: Activity) {
        started++
        _visible.value = true
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        _visible.value = started > 0
    }

    override fun onActivityResumed(activity: Activity) {
        _resumed.value = activity
    }

    override fun onActivityPaused(activity: Activity) {
        if (_resumed.value === activity) _resumed.value = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
