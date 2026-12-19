package com.handvision.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class GestureAccessibility : AccessibilityService() {
    companion object { @Volatile var inst: GestureAccessibility? = null }

    @Volatile var cursorView: CursorView? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: Intent?): Boolean { setOverlay(false); inst = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun setOverlay(on: Boolean) {
        main.post {
            try {
                val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                if (on && cursorView == null) {
                    val v = CursorView(this)
                    val lp = WindowManager.LayoutParams(-1, -1,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                        PixelFormat.TRANSLUCENT)
                    wm.addView(v, lp)
                    cursorView = v
                } else if (!on) {
                    val v = cursorView
                    if (v != null) wm.removeView(v)
                    cursorView = null
                }
            } catch (e: Throwable) {}
        }
    }

    fun global(action: Int) { performGlobalAction(action) }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, dur: Long = 220) {
        val p = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, dur)).build(), null, null)
    }

    fun tap(x: Float, y: Float) {
        val p = Path().apply { moveTo(x, y) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 50)).build(), null, null)
    }

    fun longPress(x: Float, y: Float) {
        val p = Path().apply { moveTo(x, y) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 800)).build(), null, null)
    }

    fun zoom(x: Float, y: Float, from: Float, to: Float) {
        val p1 = Path().apply { moveTo(x - from, y); lineTo(x - to, y) }
        val p2 = Path().apply { moveTo(x + from, y); lineTo(x + to, y) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p1, 0, 250))
            .addStroke(GestureDescription.StrokeDescription(p2, 0, 250)).build(), null, null)
    }
}
