package com.handvision.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PointF
import android.media.AudioManager
import android.os.Build
import kotlin.math.abs

class GestureEngine(ctx: Context, private val sw: Float, private val sh: Float) {
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val hist = ArrayList<Triple<Long, Float, Float>>()
    private var pinchOn = false
    private var rawG = ""
    private var rawCnt = 0
    private var stableG = "none"
    private var holdG = ""
    private var holdStart = 0L
    private var holdX = 0f
    private var holdY = 0f
    private var lastFire = 0L
    private var lastRepeat = 0L
    private var cx = sw / 2
    private var cy = sh / 2
    private var pinching = false
    private var pinchT = 0L
    private var psx = 0f
    private var psy = 0f
    private var pcx = 0f
    private var pcy = 0f
    private var moved = false
    private var lastScroll = 0L
    private var twoStart = 0L
    private var lostT = 0L
    private var ovState = false

    private val needs = mapOf("fist" to 600L, "palm" to 900L, "peace" to 700L, "three" to 700L,
        "shaka" to 800L, "rock" to 1000L, "thumbup" to 350L, "thumbdown" to 350L)
    private val labels = mapOf("fist" to "رجوع", "palm" to "الرئيسية", "peace" to "التطبيقات الأخيرة",
        "three" to "الإشعارات", "shaka" to "الإعدادات السريعة", "rock" to "قفل الشاشة",
        "thumbup" to "رفع الصوت", "thumbdown" to "خفض الصوت")

    private fun d(a: PointF, b: PointF) = Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    fun classify(p: List<PointF>, primary: Boolean): Pair<Int, String> {
        val w = p[0]
        val s = d(p[0], p[9]).coerceAtLeast(0.001f)
        fun ext(t: Int, pip: Int) = d(p[t], w) > d(p[pip], w) * 1.12f
        val ix = ext(8, 6); val mx = ext(12, 10); val rx = ext(16, 14); val px = ext(20, 18)
        val th = d(p[4], p[5]) > 0.65f * s
        val n4 = listOf(ix, mx, rx, px).count { it }
        val pd = d(p[4], p[8]) / s
        val pinchNow = if (primary && pinchOn) pd < 0.42f else (pd < 0.28f && d(p[8], p[5]) > 0.5f * s)
        if (primary) pinchOn = pinchNow
        val name = when {
            pinchNow -> "pinch"
            n4 == 4 -> "palm"
            n4 == 0 -> when {
                th && p[4].y < p[3].y && p[3].y < p[2].y && (p[2].y - p[4].y) > 0.5f * s -> "thumbup"
                th && p[4].y > p[3].y && p[3].y > p[2].y && (p[4].y - p[2].y) > 0.5f * s -> "thumbdown"
                else -> "fist"
            }
            ix && !mx && !rx && !px -> "point"
            ix && mx && !rx && !px -> "peace"
            ix && mx && rx && !px -> "three"
            ix && px && !mx && !rx -> "rock"
            px && th && !ix && !mx && !rx -> "shaka"
            else -> "other"
        }
        return Pair(n4 + (if (th) 1 else 0), name)
    }

    private fun fire(now: Long, name: String, act: () -> Unit) {
        act()
        lastFire = now; holdStart = now; hist.clear()
        Bus.pending = ""; Bus.progress = 0f
        Bus.flash(name)
    }

    fun update(hs: List<Hand>, now: Long) {
        val svc = GestureAccessibility.inst
        if (svc != null && ovState != Bus.control) { ovState = Bus.control; svc.setOverlay(Bus.control) }
        val h = hs.firstOrNull()
        if (h == null) {
            if (now - lostT > 250) { hist.clear(); stableG = "none"; rawG = ""; holdG = ""; pinching = false; pinchOn = false; twoStart = 0 }
            if (now - lostT > 800) Bus.curVisible = false
            Bus.pending = ""; Bus.progress = 0f
            svc?.cursorView?.postInvalidate()
            return
        }
        lostT = now
        val c = h.pts[9]
        hist.add(Triple(now, c.x, c.y))
        while (hist.isNotEmpty() && now - hist[0].first > 300) hist.removeAt(0)
        if (h.gesture == rawG) rawCnt++ else { rawG = h.gesture; rawCnt = 1 }
        if (rawCnt >= 2) stableG = rawG
        val g = stableG
        if (!Bus.control) { Bus.curVisible = false; Bus.pending = ""; Bus.progress = 0f; return }
        if (svc == null) { Bus.flash("فعّل خدمة إمكانية الوصول من الإعدادات"); return }
        Bus.curVisible = true
        val sc = Bus.holdScale

        // يدان مفتوحتان = لقطة شاشة
        if (hs.size >= 2 && hs[0].gesture == "palm" && hs[1].gesture == "palm") {
            if (twoStart == 0L) twoStart = now
            val need = 1000 * sc
            Bus.pending = "لقطة شاشة"; Bus.progress = ((now - twoStart) / need).coerceIn(0f, 1f)
            if (now - twoStart >= need && now - lastFire > 800) {
                twoStart = 0
                fire(now, "📸 لقطة شاشة") { if (Build.VERSION.SDK_INT >= 28) svc.global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) }
            }
            svc.cursorView?.postInvalidate()
            return
        } else twoStart = 0

        // المؤشر: السبابة
        if (g == "point") {
            val t = h.pts[8]
            val tx = ((t.x - 0.15f) / 0.7f).coerceIn(0f, 1f) * sw
            val ty = ((t.y - 0.12f) / 0.65f).coerceIn(0f, 1f) * sh
            cx += (tx - cx) * 0.55f; cy += (ty - cy) * 0.55f
            Bus.curX = cx; Bus.curY = cy
        }
        if (!pinching) Bus.curState = if (now < Bus.clickUntil) 1 else 0

        // القرص: نقر / سحب / ضغط مطوّل
        if (g == "pinch") {
            val mid = PointF((h.pts[4].x + h.pts[8].x) / 2, (h.pts[4].y + h.pts[8].y) / 2)
            if (!pinching) {
                pinching = true; pinchT = now; psx = mid.x; psy = mid.y; pcx = cx; pcy = cy; moved = false
                Bus.curX = cx; Bus.curY = cy; Bus.curState = 3
            } else {
                val dx = (mid.x - psx) * sw * 2.4f
                val dy = (mid.y - psy) * sh * 2.4f
                if (abs(dx) > sw * 0.08f || abs(dy) > sh * 0.08f) {
                    moved = true; Bus.curState = 2
                    if (now - lastScroll > 220) {
                        val x2 = (pcx + dx).coerceIn(5f, sw - 5f)
                        val y2 = (pcy + dy).coerceIn(5f, sh - 5f)
                        svc.swipe(pcx, pcy, x2, y2, 180)
                        lastScroll = now; psx = mid.x; psy = mid.y
                    }
                }
            }
            Bus.pending = ""; Bus.progress = 0f
            svc.cursorView?.postInvalidate()
            return
        }
        if (pinching) {
            pinching = false; Bus.curState = 0
            if (!moved) {
                if (now - pinchT > 700) { svc.longPress(pcx, pcy); Bus.flash("👆 ضغط مطوّل") }
                else { svc.tap(pcx, pcy); Bus.clickUntil = now + 250; Bus.curState = 1; Bus.flash("👆 نقر", 700) }
            }
        }

        // أوامر الثبات
        if (g != holdG) { holdG = g; holdStart = now; holdX = c.x; holdY = c.y }
        if (g == "palm" && Math.hypot((c.x - holdX).toDouble(), (c.y - holdY).toDouble()) > 0.07) {
            holdStart = now; holdX = c.x; holdY = c.y
        }
        val base = needs[g]
        if (base != null && now - lastFire > 600) {
            val need = (base * sc).toLong()
            val held = now - holdStart
            Bus.pending = labels[g] ?: ""
            Bus.progress = (held.toFloat() / need).coerceIn(0f, 1f)
            if (held >= need) when (g) {
                "fist" -> fire(now, "✊ رجوع") { svc.global(AccessibilityService.GLOBAL_ACTION_BACK) }
                "palm" -> fire(now, "🖐 الرئيسية") { svc.global(AccessibilityService.GLOBAL_ACTION_HOME) }
                "peace" -> fire(now, "✌ التطبيقات الأخيرة") { svc.global(AccessibilityService.GLOBAL_ACTION_RECENTS) }
                "three" -> fire(now, "🔔 الإشعارات") { svc.global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
                "shaka" -> fire(now, "⚙ الإعدادات السريعة") { svc.global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) }
                "rock" -> fire(now, "🔒 قفل الشاشة") { if (Build.VERSION.SDK_INT >= 28) svc.global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) }
                "thumbup" -> if (now - lastRepeat > 400) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    lastRepeat = now; Bus.flash("🔊 رفع الصوت", 600)
                }
                "thumbdown" -> if (now - lastRepeat > 400) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    lastRepeat = now; Bus.flash("🔉 خفض الصوت", 600)
                }
            }
        } else { Bus.pending = ""; Bus.progress = 0f }

        // تمرير بالكف المفتوح
        if (g == "palm" && hist.size > 3 && now - lastFire > 450) {
            val f = hist.first(); val l = hist.last()
            val dx = l.second - f.second; val dy = l.third - f.third
            val thr = 0.17f
            if (abs(dx) > thr && abs(dx) > 1.6f * abs(dy)) {
                if (dx > 0) fire(now, "➡ تمرير يمين") { svc.swipe(sw * 0.2f, sh * 0.5f, sw * 0.8f, sh * 0.5f, 180) }
                else fire(now, "⬅ تمرير يسار") { svc.swipe(sw * 0.8f, sh * 0.5f, sw * 0.2f, sh * 0.5f, 180) }
            } else if (abs(dy) > thr && abs(dy) > 1.6f * abs(dx)) {
                if (dy < 0) fire(now, "⬆ تمرير لأعلى") { svc.swipe(sw * 0.5f, sh * 0.7f, sw * 0.5f, sh * 0.3f, 180) }
                else fire(now, "⬇ تمرير لأسفل") { svc.swipe(sw * 0.5f, sh * 0.3f, sw * 0.5f, sh * 0.7f, 180) }
            }
        }
        svc.cursorView?.postInvalidate()
    }
}
