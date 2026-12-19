package com.handvision.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PointF
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.abs

class GestureEngine(private val ctx: Context, private val sw: Float, private val sh: Float) {
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vib: Vibrator? = ctx.getSystemService(Vibrator::class.java)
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
    private var twoName = ""
    private var twoStart = 0L
    private var zoomRef = 0f
    private var lastZoom = 0L
    private var dwellStart = 0L
    private var dwX = 0f
    private var dwY = 0f
    private var dwellDone = false
    private var lostT = 0L
    private var ovState = false

    private val needs = mapOf("fist" to 400L, "palm" to 600L, "peace" to 450L, "three" to 450L,
        "shaka" to 550L, "rock" to 700L, "pinky" to 500L, "thumbup" to 250L, "thumbdown" to 250L)
    private val labels = mapOf("fist" to "رجوع", "palm" to "الرئيسية", "peace" to "التطبيقات الأخيرة",
        "three" to "الإشعارات", "shaka" to "الإعدادات السريعة", "rock" to "قفل الشاشة", "pinky" to "الفلاش",
        "thumbup" to "رفع الصوت", "thumbdown" to "خفض الصوت")

    private fun d(a: PointF, b: PointF) = Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
    private fun mid(h: Hand) = PointF((h.pts[4].x + h.pts[8].x) / 2, (h.pts[4].y + h.pts[8].y) / 2)
    private fun buzz() { if (!Bus.haptic) return; try { vib?.vibrate(VibrationEffect.createOneShot(22, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (e: Throwable) {} }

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
            px && !th && !ix && !mx && !rx -> "pinky"
            else -> "other"
        }
        return Pair(n4 + (if (th) 1 else 0), name)
    }

    private fun fire(now: Long, name: String, act: () -> Unit) {
        act(); buzz()
        lastFire = now; holdStart = now; hist.clear()
        Bus.pending = ""; Bus.progress = 0f
        Bus.flash(name)
    }

    private fun swipeFx(svc: GestureAccessibility, x1: Float, y1: Float, x2: Float, y2: Float, dur: Long) {
        svc.swipe(x1, y1, x2, y2, dur); Bus.swipeFx(x1, y1, x2, y2)
    }

    private fun click(svc: GestureAccessibility, now: Long, x: Float, y: Float) {
        svc.tap(x, y); buzz(); Bus.ripple(x, y)
        Bus.clickUntil = now + 250; Bus.curState = 1; Bus.flash("👆 نقر", 700)
    }

    fun update(hs: List<Hand>, now: Long) {
        val svc = GestureAccessibility.inst
        if (svc != null && ovState != Bus.control) { ovState = Bus.control; svc.setOverlay(Bus.control) }
        val h = hs.firstOrNull()
        if (h == null) {
            if (now - lostT > 250) {
                hist.clear(); stableG = "none"; rawG = ""; holdG = ""
                pinching = false; pinchOn = false; twoStart = 0; twoName = ""; zoomRef = 0f; dwellStart = 0
            }
            if (now - lostT > 800) { Bus.curVisible = false; Bus.curGesture = "" }
            Bus.pending = ""; Bus.progress = 0f
            svc?.cursorView?.tick()
            return
        }
        lostT = now
        val c = h.pts[9]
        hist.add(Triple(now, c.x, c.y))
        while (hist.isNotEmpty() && now - hist[0].first > 250) hist.removeAt(0)
        if (h.gesture == rawG) rawCnt++ else { rawG = h.gesture; rawCnt = 1 }
        if (rawCnt >= 2) stableG = rawG
        val g = stableG
        if (!Bus.control || Bus.practice) { Bus.curVisible = false; Bus.pending = ""; Bus.progress = 0f; return }
        if (svc == null) { Bus.flash("فعّل خدمة إمكانية الوصول من الإعدادات"); return }
        Bus.curVisible = true
        Bus.curGesture = Bus.gestureNames[g] ?: ""
        val sc = Bus.holdScale

        // أوامر اليدين
        if (hs.size >= 2) {
            val a = hs[0].gesture; val b = hs[1].gesture
            val combo = if (a == "palm" && b == "palm") "shot" else if (a == "fist" && b == "fist") "power" else ""
            if (combo != "") {
                pinching = false
                if (twoName != combo) { twoName = combo; twoStart = now }
                val need = 900 * sc
                Bus.pending = if (combo == "shot") "لقطة شاشة" else "قائمة الإغلاق"
                Bus.progress = ((now - twoStart) / need).coerceIn(0f, 1f)
                if (now - twoStart >= need && now - lastFire > 800) {
                    twoStart = now
                    if (combo == "shot") fire(now, "📸 لقطة شاشة") { if (Build.VERSION.SDK_INT >= 28) svc.global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) }
                    else fire(now, "⏻ قائمة الإغلاق") { svc.global(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG) }
                }
                svc.cursorView?.tick()
                return
            }
            if (a == "pinch" && b == "pinch") {
                pinching = false
                val m0 = mid(hs[0]); val m1 = mid(hs[1])
                val dist = d(m0, m1)
                if (zoomRef == 0f) zoomRef = dist
                if (now - lastZoom > 450 && abs(dist - zoomRef) > 0.08f) {
                    if (dist > zoomRef) { svc.zoom(sw / 2, sh / 2, sw * 0.08f, sw * 0.30f); Bus.flash("🔍 تكبير") }
                    else { svc.zoom(sw / 2, sh / 2, sw * 0.30f, sw * 0.08f); Bus.flash("🔎 تصغير") }
                    zoomRef = dist; lastZoom = now; buzz()
                }
                Bus.pending = ""; Bus.progress = 0f
                svc.cursorView?.tick()
                return
            }
        }
        twoName = ""; twoStart = 0; zoomRef = 0f

        // المؤشر
        if (g == "point") {
            val t = h.pts[8]
            val rg = Bus.region
            val tx = ((t.x - (1f - rg) / 2f) / rg).coerceIn(0f, 1f) * sw
            val ty = ((t.y - 0.1f) / (rg * 0.9f)).coerceIn(0f, 1f) * sh
            val dist = Math.hypot((tx - cx).toDouble(), (ty - cy).toDouble()).toFloat()
            val a = (0.5f + dist / sw * 6f).coerceAtMost(0.95f)
            cx += (tx - cx) * a; cy += (ty - cy) * a
            Bus.curX = cx; Bus.curY = cy
        }
        if (!pinching) Bus.curState = if (now < Bus.clickUntil) 1 else 0

        // القرص
        if (g == "pinch") {
            val mp = mid(h)
            if (!pinching) {
                pinching = true; pinchT = now; psx = mp.x; psy = mp.y; pcx = cx; pcy = cy; moved = false
                Bus.curX = cx; Bus.curY = cy; Bus.curState = 3
            } else {
                val dx = (mp.x - psx) * sw * 2.6f
                val dy = (mp.y - psy) * sh * 2.6f
                if (abs(dx) > sw * 0.07f || abs(dy) > sh * 0.07f) {
                    moved = true; Bus.curState = 2
                    if (now - lastScroll > 160) {
                        val x2 = (pcx + dx).coerceIn(5f, sw - 5f)
                        val y2 = (pcy + dy).coerceIn(5f, sh - 5f)
                        swipeFx(svc, pcx, pcy, x2, y2, 130)
                        lastScroll = now; psx = mp.x; psy = mp.y
                    }
                }
            }
            Bus.pending = ""; Bus.progress = 0f
            svc.cursorView?.tick()
            return
        }
        if (pinching) {
            pinching = false; Bus.curState = 0
            if (!moved) {
                if (now - pinchT > 700) { svc.longPress(pcx, pcy); buzz(); Bus.ripple(pcx, pcy); Bus.flash("👆 ضغط مطوّل") }
                else click(svc, now, pcx, pcy)
            }
        }

        // أوامر الثبات
        if (g != holdG) { holdG = g; holdStart = now; holdX = c.x; holdY = c.y }
        if (g == "palm" && Math.hypot((c.x - holdX).toDouble(), (c.y - holdY).toDouble()) > 0.07) {
            holdStart = now; holdX = c.x; holdY = c.y
        }
        val base = needs[g]
        if (base != null && now - lastFire > 450) {
            val need = (base * sc).toLong().coerceAtLeast(120)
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
                "pinky" -> fire(now, if (!Torch.on) "🔦 تشغيل الفلاش" else "🔦 إطفاء الفلاش") {
                    if (!Torch.toggle(ctx)) Bus.flash("الفلاش غير متاح")
                }
                "thumbup" -> if (now - lastRepeat > 350) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    lastRepeat = now; Bus.flash("🔊 رفع الصوت", 600)
                }
                "thumbdown" -> if (now - lastRepeat > 350) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    lastRepeat = now; Bus.flash("🔉 خفض الصوت", 600)
                }
            }
        } else { Bus.pending = ""; Bus.progress = 0f }

        // النقر بالتثبيت
        if (g == "point" && Bus.dwell) {
            if (dwellStart == 0L || Math.hypot((cx - dwX).toDouble(), (cy - dwY).toDouble()) > sw * 0.035) {
                dwellStart = now; dwX = cx; dwY = cy; dwellDone = false
            } else if (!dwellDone) {
                val need = 900 * sc
                Bus.pending = "نقر بالتثبيت"; Bus.progress = ((now - dwellStart) / need).coerceIn(0f, 1f)
                if (now - dwellStart >= need) { click(svc, now, cx, cy); dwellDone = true; Bus.pending = "" }
            }
        } else dwellStart = 0

        // تمرير بالكف المفتوح
        if (g == "palm" && hist.size > 3 && now - lastFire > 350) {
            val f = hist.first(); val l = hist.last()
            val dx = l.second - f.second; val dy = l.third - f.third
            val thr = 0.14f
            if (abs(dx) > thr && abs(dx) > 1.6f * abs(dy)) {
                if (dx > 0) fire(now, "➡ تمرير يمين") { swipeFx(svc, sw * 0.2f, sh * 0.5f, sw * 0.8f, sh * 0.5f, 120) }
                else fire(now, "⬅ تمرير يسار") { swipeFx(svc, sw * 0.8f, sh * 0.5f, sw * 0.2f, sh * 0.5f, 120) }
            } else if (abs(dy) > thr && abs(dy) > 1.6f * abs(dx)) {
                if (dy < 0) fire(now, "⬆ تمرير لأعلى") { swipeFx(svc, sw * 0.5f, sh * 0.7f, sw * 0.5f, sh * 0.3f, 120) }
                else fire(now, "⬇ تمرير لأسفل") { swipeFx(svc, sw * 0.5f, sh * 0.3f, sw * 0.5f, sh * 0.7f, 120) }
            }
        }
        svc.cursorView?.tick()
    }
}
