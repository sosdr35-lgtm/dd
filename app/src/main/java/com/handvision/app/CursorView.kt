package com.handvision.app

import android.content.Context
import android.graphics.*
import android.view.View

class CursorView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dn = c.resources.displayMetrics.density

    private var key = 0

    fun tick() {
        val now = System.currentTimeMillis()
        val anim = now - Bus.ripT < 520 || now - Bus.swT < 520 || now < Bus.flashUntil + 120
        var k = Bus.curX.toInt() * 31 + Bus.curY.toInt()
        k = k * 31 + Bus.curState
        k = k * 31 + (Bus.progress * 20).toInt()
        k = k * 31 + Bus.pending.hashCode()
        k = k * 31 + Bus.curGesture.hashCode()
        k = k * 31 + (if (Bus.curVisible) 1 else 0)
        if (anim || k != key) { key = k; postInvalidate() }
    }

    override fun onDraw(cv: Canvas) {
        if (!Bus.curVisible) return
        val now = System.currentTimeMillis()

        // أثر السحب
        val se = now - Bus.swT
        if (se in 0L..450L) {
            val f = se / 450f
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = (3f + 10f * (1f - f)) * dn
            p.color = Color.argb((220 * (1f - f)).toInt(), 255, 200, 0)
            cv.drawLine(Bus.swX1, Bus.swY1, Bus.swX2, Bus.swY2, p)
            p.style = Paint.Style.FILL
            cv.drawCircle(Bus.swX2, Bus.swY2, (10f + 22f * f) * dn, p)
        }
        // موجة النقر
        val re = now - Bus.ripT
        if (re in 0L..450L) {
            val f = re / 450f
            p.style = Paint.Style.STROKE; p.strokeWidth = 4f * dn
            p.color = Color.argb((210 * (1f - f)).toInt(), 0, 255, 140)
            cv.drawCircle(Bus.ripX, Bus.ripY, (18f + 70f * f) * dn, p)
        }

        val col = when (Bus.curState) {
            1 -> Color.rgb(0, 255, 120)
            2 -> Color.rgb(255, 170, 0)
            3 -> Color.rgb(255, 70, 90)
            else -> Color.CYAN
        }
        val r = (if (Bus.curState == 3) 16f else 24f) * dn * Bus.cursorScale
        p.style = Paint.Style.FILL
        p.color = Color.argb(60, Color.red(col), Color.green(col), Color.blue(col))
        cv.drawCircle(Bus.curX, Bus.curY, r * 1.35f, p)
        p.color = Color.argb(90, Color.red(col), Color.green(col), Color.blue(col))
        cv.drawCircle(Bus.curX, Bus.curY, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f * dn; p.color = col
        cv.drawCircle(Bus.curX, Bus.curY, r, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE
        cv.drawCircle(Bus.curX, Bus.curY, 4f * dn, p)
        if (Bus.showGestureName && Bus.curGesture.isNotEmpty()) {
            p.textSize = 14 * dn; p.typeface = Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.CENTER
            val tw = p.measureText(Bus.curGesture)
            val ty = Bus.curY + r * 1.35f + 24 * dn
            p.style = Paint.Style.FILL; p.color = Color.argb(190, 5, 10, 25)
            cv.drawRoundRect(RectF(Bus.curX - tw / 2 - 10 * dn, ty - 16 * dn, Bus.curX + tw / 2 + 10 * dn, ty + 8 * dn), 12 * dn, 12 * dn, p)
            p.color = col
            cv.drawText(Bus.curGesture, Bus.curX, ty, p)
        }

        if (Bus.pending.isNotEmpty()) {
            val cx = width / 2f; val cy = height - 190 * dn; val rr = 36 * dn
            p.style = Paint.Style.FILL; p.color = Color.argb(150, 5, 10, 25)
            cv.drawCircle(cx, cy, rr + 10 * dn, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 7f * dn; p.strokeCap = Paint.Cap.ROUND
            p.color = Color.argb(90, 255, 255, 255)
            cv.drawCircle(cx, cy, rr, p)
            p.color = Color.YELLOW
            cv.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), -90f, 360f * Bus.progress, false, p)
            txt(cv, Bus.pending, cx, cy + rr + 30 * dn, 17f, Color.YELLOW)
        }
        if (now < Bus.flashUntil && Bus.flash.isNotEmpty()) {
            val w = width / 2f
            p.style = Paint.Style.FILL; p.color = Color.argb(200, 5, 10, 25)
            cv.drawRoundRect(RectF(w - 140 * dn, 60 * dn, w + 140 * dn, 104 * dn), 26f, 26f, p)
            txt(cv, Bus.flash, w, 90 * dn, 17f, Color.WHITE)
        }
    }

    private fun txt(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size * dn
        p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD
        cv.drawText(s, x, y, p)
    }
}
