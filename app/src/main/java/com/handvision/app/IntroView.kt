package com.handvision.app

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class IntroView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dn = c.resources.displayMetrics.density
    private val t0 = System.currentTimeMillis()
    private var bg: Shader? = null
    private val polys = arrayOf(
        floatArrayOf(54f, 80f, 40f, 66f, 28f, 52f),
        floatArrayOf(44f, 54f, 42f, 43f, 40f, 32f),
        floatArrayOf(54f, 50f, 54f, 39f, 54f, 28f),
        floatArrayOf(64f, 54f, 66f, 43f, 68f, 32f),
        floatArrayOf(72f, 62f, 75f, 53f, 78f, 44f),
        floatArrayOf(40f, 66f, 44f, 54f, 54f, 50f, 64f, 54f, 72f, 62f, 54f, 80f))
    private val joints = arrayOf(floatArrayOf(54f, 80f), floatArrayOf(40f, 66f), floatArrayOf(44f, 54f),
        floatArrayOf(54f, 50f), floatArrayOf(64f, 54f), floatArrayOf(72f, 62f), floatArrayOf(42f, 43f),
        floatArrayOf(54f, 39f), floatArrayOf(66f, 43f), floatArrayOf(75f, 53f))
    private val tips = arrayOf(floatArrayOf(28f, 52f), floatArrayOf(40f, 32f), floatArrayOf(54f, 28f),
        floatArrayOf(68f, 32f), floatArrayOf(78f, 44f))
    private val pa = FloatArray(30) { it * 0.2094f }
    private val pr = FloatArray(30) { 0.26f + 0.24f * ((it * 37) % 10) / 10f }
    private val ps = FloatArray(30) { 0.25f + 0.55f * ((it * 53) % 10) / 10f }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg = RadialGradient(w / 2f, h * 0.34f, maxOf(w, h) * 0.85f,
            intArrayOf(Color.rgb(26, 48, 120), Color.rgb(9, 14, 40), Color.rgb(3, 5, 16)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = (System.currentTimeMillis() - t0) / 1000f
        p.style = Paint.Style.FILL; p.shader = bg
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null

        // شبكة متحركة
        p.style = Paint.Style.STROKE; p.strokeWidth = dn; p.color = Color.argb(24, 0, 229, 255)
        val gs = 48 * dn; val off = (t * 14 * dn) % gs
        var x = -off
        while (x < w) { cv.drawLine(x, 0f, x, h, p); x += gs }
        var y = off - gs
        while (y < h) { cv.drawLine(0f, y, w, y, p); y += gs }

        val cx = w / 2f; val cy = h * 0.34f; val sc = w * 0.0115f
        fun fx(v: Float) = cx + (v - 53f) * sc
        fun fy(v: Float) = cy + (v - 54f) * sc

        // موجات
        p.strokeWidth = 2.5f * dn
        for (k in 0..2) {
            val f = ((t * 0.5f) + k / 3f) % 1f
            p.color = Color.argb((120 * (1f - f)).toInt(), 0, 229, 255)
            cv.drawCircle(cx, cy, (50 + 190 * f) * dn, p)
        }

        // جسيمات
        p.style = Paint.Style.FILL
        for (i in pa.indices) {
            val a = pa[i] + t * ps[i]
            val px = cx + cos(a) * pr[i] * w * 1.3f
            val py = cy + sin(a) * pr[i] * w * 0.9f
            val al = (80 + 120 * (0.5f + 0.5f * sin(t * 2f + i))).toInt()
            p.color = if (i % 3 == 0) Color.argb(al, 255, 61, 127) else Color.argb(al, 0, 229, 255)
            cv.drawCircle(px, py, (1.8f + (i % 3)) * dn, p)
        }

        // رسم اليد تدريجيًا
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        for ((k, poly) in polys.withIndex()) {
            val n = poly.size / 2
            for (j in 0 until n - 1) {
                val st = 0.2f + 0.12f * k + 0.1f * j
                val f = ((t - st) / 0.28f).coerceIn(0f, 1f)
                if (f <= 0f) continue
                val x1 = fx(poly[j * 2]); val y1 = fy(poly[j * 2 + 1])
                val x2 = fx(poly[j * 2 + 2]); val y2 = fy(poly[j * 2 + 3])
                val ex = x1 + (x2 - x1) * f; val ey = y1 + (y2 - y1) * f
                p.strokeWidth = 14 * dn; p.color = Color.argb(50, 0, 229, 255)
                cv.drawLine(x1, y1, ex, ey, p)
                p.strokeWidth = 4.2f * dn; p.color = Color.rgb(0, 229, 255)
                cv.drawLine(x1, y1, ex, ey, p)
            }
        }
        p.style = Paint.Style.FILL
        for ((i, jt) in joints.withIndex()) {
            val s = ((t - (0.7f + 0.04f * i)) / 0.3f).coerceIn(0f, 1f)
            if (s <= 0f) continue
            p.color = Color.WHITE
            cv.drawCircle(fx(jt[0]), fy(jt[1]), 1.8f * sc * s, p)
        }
        for ((i, tp) in tips.withIndex()) {
            val s = ((t - (1.0f + 0.08f * i)) / 0.3f).coerceIn(0f, 1f)
            if (s <= 0f) continue
            val pulse = 1f + 0.18f * sin(t * 4f + i)
            p.color = Color.argb(70, 255, 61, 127)
            cv.drawCircle(fx(tp[0]), fy(tp[1]), 4.6f * sc * s * pulse, p)
            p.color = Color.rgb(255, 61, 127)
            cv.drawCircle(fx(tp[0]), fy(tp[1]), 2.8f * sc * s, p)
        }

        // خط المسح
        val sy = ((t * 0.5f) % 1f) * h
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f * dn; p.color = Color.argb(60, 0, 229, 255)
        cv.drawLine(0f, sy, w, sy, p)

        // العنوان
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD
        val name = "HandVision"
        val n = ((t - 1.5f) / 0.07f).toInt().coerceIn(0, name.length)
        if (n > 0) {
            p.textSize = 40 * dn; p.color = Color.WHITE
            p.setShadowLayer(24f, 0f, 0f, Color.rgb(0, 229, 255))
            cv.drawText(name.substring(0, n), cx, h * 0.62f, p)
            p.clearShadowLayer()
        }
        val ta = ((t - 2.2f) / 0.6f).coerceIn(0f, 1f)
        if (ta > 0f) {
            p.textSize = 18 * dn; p.color = Color.argb((255 * ta).toInt(), 200, 225, 255)
            cv.drawText("تحكّم بهاتفك بإشارات يدك", cx, h * 0.62f + 40 * dn, p)
            p.textSize = 14 * dn; p.color = Color.argb((190 * ta).toInt(), 0, 229, 255)
            cv.drawText("بدون لمس  •  بالذكاء الاصطناعي  •  على جهازك فقط", cx, h * 0.62f + 68 * dn, p)
        }
        postInvalidateOnAnimation()
    }
}
