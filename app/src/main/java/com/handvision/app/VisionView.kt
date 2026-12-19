package com.handvision.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View

class VisionView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val dn = c.resources.displayMetrics.density
    private val trail = ArrayList<PointF>()
    private var ox = 0f; private var oy = 0f; private var dw = 0f; private var dh = 0f
    private val dash = DashPathEffect(floatArrayOf(22f, 14f), 0f)
    private val conn = arrayOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,
        0 to 5, 5 to 6, 6 to 7, 7 to 8,
        5 to 9, 9 to 10, 10 to 11, 11 to 12,
        9 to 13, 13 to 14, 14 to 15, 15 to 16,
        13 to 17, 17 to 18, 18 to 19, 19 to 20,
        0 to 17)
    private val cols = intArrayOf(
        Color.rgb(255, 170, 0), Color.rgb(0, 255, 120), Color.rgb(0, 220, 255),
        Color.rgb(255, 60, 200), Color.rgb(255, 240, 0), Color.WHITE)
    private val names = mapOf("fist" to "قبضة", "palm" to "كف مفتوح", "point" to "إشارة",
        "peace" to "V", "pinch" to "قرص", "three" to "3 أصابع", "rock" to "روك",
        "shaka" to "شاكا", "thumbup" to "👍", "thumbdown" to "👎")

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Bus.listener = { postInvalidate() } }
    override fun onDetachedFromWindow() { Bus.listener = null; super.onDetachedFromWindow() }

    private fun fx(x: Float) = ox + x * dw
    private fun fy(y: Float) = oy + y * dh
    private fun alpha(col: Int, a: Int) = (col and 0x00FFFFFF) or (a shl 24)

    private fun txt(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
                    align: Paint.Align = Paint.Align.LEFT, bold: Boolean = false) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size * dn; p.textAlign = align
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        p.setShadowLayer(5f, 0f, 0f, Color.BLACK)
        cv.drawText(s, x, y, p)
        p.clearShadowLayer()
    }

    private fun pill(cv: Canvas, s: String, cx: Float, y: Float, size: Float, fg: Int, bg: Int) {
        p.style = Paint.Style.FILL; p.textSize = size * dn; p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        val w = p.measureText(s); val h = size * dn
        p.color = bg
        cv.drawRoundRect(RectF(cx - w / 2 - 9 * dn, y - h - 3 * dn, cx + w / 2 + 9 * dn, y + 7 * dn), 14 * dn, 14 * dn, p)
        p.color = fg
        cv.drawText(s, cx, y, p)
    }

    private fun drawIdle(cv: Canvas, now: Long) {
        val cx = width / 2f; val cy = height * 0.36f
        val t = (now % 2400) / 2400f
        p.style = Paint.Style.STROKE; p.strokeWidth = 3 * dn
        for (k in 0..2) {
            val f = (t + k / 3f) % 1f
            p.color = Color.argb((170 * (1f - f)).toInt(), 0, 229, 255)
            cv.drawCircle(cx, cy, (44 + 120 * f) * dn, p)
        }
        txt(cv, "🖐", cx, cy + 24 * dn, 68f, Color.WHITE, Paint.Align.CENTER)
        txt(cv, "HandVision", cx, cy + 130 * dn, 30f, Color.CYAN, Paint.Align.CENTER, true)
        txt(cv, if (Bus.running) "جارٍ تحميل النماذج..." else "اضغط الزر الأخضر بالأسفل للبدء",
            cx, cy + 166 * dn, 16f, Color.WHITE, Paint.Align.CENTER)
        postInvalidateDelayed(33)
    }

    private fun brackets(cv: Canvas, l: Float, t: Float, r: Float, b: Float) {
        val a = 30 * dn
        p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f * dn; p.strokeCap = Paint.Cap.ROUND
        p.color = Color.argb(210, 0, 229, 255)
        cv.drawLine(l, t, l + a, t, p); cv.drawLine(l, t, l, t + a, p)
        cv.drawLine(r, t, r - a, t, p); cv.drawLine(r, t, r, t + a, p)
        cv.drawLine(l, b, l + a, b, p); cv.drawLine(l, b, l, b - a, p)
        cv.drawLine(r, b, r - a, b, p); cv.drawLine(r, b, r, b - a, p)
    }

    override fun onDraw(cv: Canvas) {
        cv.drawColor(Color.rgb(8, 10, 18))
        val now = System.currentTimeMillis()
        val bmp = Bus.frame
        if (bmp == null) { drawIdle(cv, now); return }
        val s = minOf(width / bmp.width.toFloat(), height / bmp.height.toFloat())
        dw = bmp.width * s; dh = bmp.height * s
        ox = (width - dw) / 2f; oy = (height - dh) / 2f
        cv.drawBitmap(bmp, null, RectF(ox, oy, ox + dw, oy + dh), p)

        // تأثير المسح والإطار
        val sy = oy + dh * ((now % 2600) / 2600f)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f * dn; p.color = Color.argb(70, 0, 229, 255)
        cv.drawLine(ox, sy, ox + dw, sy, p)
        brackets(cv, ox + 6 * dn, oy + 6 * dn, ox + dw - 6 * dn, oy + dh - 6 * dn)

        if (Bus.showObjects) {
            val ly = fy(Bus.lineY)
            p.style = Paint.Style.STROKE; p.strokeWidth = 7f * dn; p.color = Color.argb(50, 0, 229, 255)
            cv.drawLine(ox, ly, ox + dw, ly, p)
            p.pathEffect = dash; p.strokeWidth = 2.5f * dn; p.color = Color.CYAN
            cv.drawLine(ox, ly, ox + dw, ly, p)
            p.pathEffect = null
            pill(cv, "⇕ خط العدّ", ox + 62 * dn, ly - 8 * dn, 12f, Color.CYAN, Color.argb(190, 5, 10, 25))
            for (d in Bus.dets) {
                val col = Color.HSVToColor(floatArrayOf(((d.label.hashCode() and 0x7fffffff) % 360).toFloat(), 0.8f, 1f))
                val r = RectF(fx(d.box.left), fy(d.box.top), fx(d.box.right), fy(d.box.bottom))
                p.style = Paint.Style.FILL; p.color = alpha(col, 30)
                cv.drawRoundRect(r, 10f, 10f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * dn; p.color = col
                cv.drawRoundRect(r, 10f, 10f, p)
                val sp = if (d.kmh > 0) " ~${d.kmh.toInt()} كم/س" else ""
                pill(cv, "${d.label} #${d.id} ${(d.score * 100).toInt()}%$sp",
                    (r.left + r.right) / 2f, r.top - 6 * dn, 12f, col, Color.argb(200, 5, 10, 25))
            }
        }

        if (Bus.showHands) {
            val hs = Bus.hands
            for (h in hs) {
                p.strokeCap = Paint.Cap.ROUND; p.style = Paint.Style.STROKE
                for ((i, c) in conn.withIndex()) {
                    val a = h.pts[c.first]; val b = h.pts[c.second]
                    p.strokeWidth = 10f * dn; p.color = alpha(cols[i / 4], 60)
                    cv.drawLine(fx(a.x), fy(a.y), fx(b.x), fy(b.y), p)
                    p.strokeWidth = 3.5f * dn; p.color = cols[i / 4]
                    cv.drawLine(fx(a.x), fy(a.y), fx(b.x), fy(b.y), p)
                }
                p.style = Paint.Style.FILL
                for ((i, pt) in h.pts.withIndex()) {
                    val tip = i == 4 || i == 8 || i == 12 || i == 16 || i == 20
                    if (tip) { p.color = Color.argb(80, 0, 229, 255); cv.drawCircle(fx(pt.x), fy(pt.y), 12f * dn, p) }
                    p.color = if (tip) Color.WHITE else Color.rgb(255, 60, 90)
                    cv.drawCircle(fx(pt.x), fy(pt.y), (if (tip) 6.5f else 4f) * dn, p)
                }
                val w = h.pts[0]
                val g = Bus.gestureNames[h.gesture] ?: ""
                pill(cv, "${h.label} • ${h.fingers} أصابع • $g • ${"%.1f".format(h.speed)}/ث",
                    fx(w.x), fy(w.y) + 30 * dn, 13f, Color.WHITE, Color.argb(180, 5, 10, 25))
            }
            if (hs.isNotEmpty()) {
                val t = hs[0].pts[8]
                trail.add(PointF(t.x, t.y)); if (trail.size > 25) trail.removeAt(0)
            } else trail.clear()
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            for (i in 1 until trail.size) {
                p.strokeWidth = 6f * dn * i / trail.size
                p.color = Color.argb(60 + 190 * i / trail.size, 0, 255, 200)
                cv.drawLine(fx(trail[i - 1].x), fy(trail[i - 1].y), fx(trail[i].x), fy(trail[i].y), p)
            }
        }

        // لوحة المعلومات
        p.style = Paint.Style.FILL; p.color = Color.argb(150, 5, 10, 25)
        cv.drawRoundRect(RectF(8 * dn, 8 * dn, 232 * dn, 78 * dn), 18f, 18f, p)
        val fc = if (Bus.fps >= 24) Color.rgb(0, 255, 140) else if (Bus.fps >= 15) Color.YELLOW else Color.rgb(255, 90, 90)
        txt(cv, "FPS ${Bus.fps}  ${Bus.accel}  •  ${if (Bus.front) "أمامية" else "خلفية"}${if (Bus.thermal) " • حراري" else ""}", 16 * dn, 29 * dn, 13f, fc, bold = true)
        txt(cv, "أيدي ${Bus.hands.size}  •  أجسام ${Bus.dets.size}", 16 * dn, 49 * dn, 13f, Color.WHITE)
        val live = Bus.dets.groupingBy { it.label }.eachCount().entries.take(3).joinToString(" • ") { "${it.key} ${it.value}" }
        txt(cv, live, 16 * dn, 69 * dn, 12f, Color.rgb(160, 220, 255))

        val lines = ArrayList<String>()
        lines.add("🚗 المجموع: ${Bus.up + Bus.down}")
        lines.add("↑ ${Bus.up}    ↓ ${Bus.down}")
        for ((k, v) in Bus.perClass) lines.add("$k: $v")
        val ph = (14 + 20 * lines.size) * dn
        p.style = Paint.Style.FILL; p.color = Color.argb(150, 5, 10, 25)
        cv.drawRoundRect(RectF(width - 150 * dn, 8 * dn, width - 8 * dn, 8 * dn + ph), 18f, 18f, p)
        for ((i, l) in lines.withIndex())
            txt(cv, l, width - 16 * dn, (30 + 20 * i) * dn, 13f, if (i == 0) Color.YELLOW else Color.WHITE, Paint.Align.RIGHT, i == 0)

        if (Bus.pending.isNotEmpty()) {
            val cx = width / 2f; val cy = height - 300 * dn; val rr = 30 * dn
            p.style = Paint.Style.STROKE; p.strokeWidth = 6f * dn; p.strokeCap = Paint.Cap.ROUND
            p.color = Color.argb(90, 255, 255, 255); cv.drawCircle(cx, cy, rr, p)
            p.color = Color.YELLOW
            cv.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), -90f, 360f * Bus.progress, false, p)
            txt(cv, Bus.pending, cx, cy + rr + 22 * dn, 14f, Color.YELLOW, Paint.Align.CENTER, true)
        }
        if (now < Bus.flashUntil && Bus.flash.isNotEmpty())
            txt(cv, Bus.flash, width / 2f, height - 345 * dn, 16f, Color.rgb(255, 230, 0), Paint.Align.CENTER, true)
    }

    private var dragLine = false

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> dragLine = dh > 0 && Bus.showObjects && Math.abs(e.y - fy(Bus.lineY)) < 56 * dn
            MotionEvent.ACTION_MOVE -> if (dragLine) { Bus.lineY = ((e.y - oy) / dh).coerceIn(0.1f, 0.9f); invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragLine = false
        }
        return true
    }
}
