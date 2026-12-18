package com.handvision.app

import android.accessibilityservice.AccessibilityService
import kotlin.math.abs

class GestureEngine(private val sw: Float, private val sh: Float) {
    private val hist = ArrayList<Triple<Long, Float, Float>>()
    private var holdG = ""
    private var holdStart = 0L
    private var lastFire = 0L

    private fun fire(now: Long, name: String, act: () -> Unit) {
        act(); lastFire = now; holdStart = now; hist.clear(); Bus.lastAction = name
    }

    fun update(h: Hand?, now: Long) {
        if (h == null) { hist.clear(); holdG = ""; return }
        val c = h.pts[9]
        hist.add(Triple(now, c.x, c.y))
        while (hist.isNotEmpty() && now - hist[0].first > 350) hist.removeAt(0)
        if (!Bus.control) return
        val svc = GestureAccessibility.inst
        if (svc == null) { Bus.lastAction = "فعّل خدمة إمكانية الوصول"; return }
        if (now - lastFire < 900) return
        if (h.gesture != holdG) { holdG = h.gesture; holdStart = now }
        val held = now - holdStart
        when {
            holdG == "fist" && held > 1000 -> fire(now, "✊ رجوع") { svc.global(AccessibilityService.GLOBAL_ACTION_BACK) }
            holdG == "palm" && held > 1800 -> fire(now, "🖐 الرئيسية") { svc.global(AccessibilityService.GLOBAL_ACTION_HOME) }
            holdG == "peace" && held > 1200 -> fire(now, "✌ التطبيقات الأخيرة") { svc.global(AccessibilityService.GLOBAL_ACTION_RECENTS) }
            holdG == "pinch" && held > 300 -> {
                val t = h.pts[8]
                fire(now, "🤏 نقر") { svc.tap(t.x * sw, t.y * sh) }
            }
        }
        if (hist.size > 3 && (h.gesture == "palm" || h.gesture == "point")) {
            val f = hist.first(); val l = hist.last()
            val dx = l.second - f.second; val dy = l.third - f.third
            if (abs(dx) > 0.25f && abs(dx) > 2 * abs(dy)) {
                if (dx > 0) fire(now, "➡ سحب يمين") { svc.swipe(sw * 0.2f, sh * 0.5f, sw * 0.8f, sh * 0.5f) }
                else fire(now, "⬅ سحب يسار") { svc.swipe(sw * 0.8f, sh * 0.5f, sw * 0.2f, sh * 0.5f) }
            } else if (abs(dy) > 0.25f && abs(dy) > 2 * abs(dx)) {
                if (dy < 0) fire(now, "⬆ تمرير للأعلى") { svc.swipe(sw * 0.5f, sh * 0.7f, sw * 0.5f, sh * 0.3f) }
                else fire(now, "⬇ تمرير للأسفل") { svc.swipe(sw * 0.5f, sh * 0.3f, sw * 0.5f, sh * 0.7f) }
            }
        }
    }
}
