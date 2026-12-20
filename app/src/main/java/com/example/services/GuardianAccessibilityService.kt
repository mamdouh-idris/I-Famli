package com.example.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional, explicitly user-enabled AccessibilityService that allows a paired parent
 * to execute remote tap, swipe, and navigation gestures during an active live-view session.
 */
class GuardianAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connectedFlow.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally unused — we do not scrape text or monitor keystrokes.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _connectedFlow.value = false
        }
    }

    fun dispatchTap(normX: Double, normY: Double): Boolean {
        val dm = resources.displayMetrics
        val x = (normX.coerceIn(0.0, 1.0) * dm.widthPixels).toFloat()
        val y = (normY.coerceIn(0.0, 1.0) * dm.heightPixels).toFloat()
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun dispatchSwipe(
        startNormX: Double,
        startNormY: Double,
        endNormX: Double,
        endNormY: Double,
    ): Boolean {
        val dm = resources.displayMetrics
        val sx = (startNormX.coerceIn(0.0, 1.0) * dm.widthPixels).toFloat()
        val sy = (startNormY.coerceIn(0.0, 1.0) * dm.heightPixels).toFloat()
        val ex = (endNormX.coerceIn(0.0, 1.0) * dm.widthPixels).toFloat()
        val ey = (endNormY.coerceIn(0.0, 1.0) * dm.heightPixels).toFloat()
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun performHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun performRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    companion object {
        @Volatile
        private var instance: GuardianAccessibilityService? = null

        private val _connectedFlow = MutableStateFlow(false)
        val connectedFlow: StateFlow<Boolean> = _connectedFlow.asStateFlow()

        val isRunning: Boolean
            get() = instance != null

        fun tap(normX: Double, normY: Double): Boolean =
            instance?.dispatchTap(normX, normY) ?: false

        fun swipe(sx: Double, sy: Double, ex: Double, ey: Double): Boolean =
            instance?.dispatchSwipe(sx, sy, ex, ey) ?: false

        fun back(): Boolean = instance?.performBack() ?: false
        fun home(): Boolean = instance?.performHome() ?: false
        fun recents(): Boolean = instance?.performRecents() ?: false

        fun isGestureSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
    }
}
