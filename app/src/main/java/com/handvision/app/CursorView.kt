package com.handvision.app

import android.content.Context
import android.graphics.*
import android.view.View

class CursorView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dn = c.resources.displayMetrics.density

    override fun onDraw(cv: Canvas) {
        if (!Bus.curVisible) return
        val now = System.currentTimeMillis()
        val col = when (Bus.curState) {
            1 -> Color.rgb(0, 255, 120)
            2 -> Color.rgb(255, 170, 0)
            3 -> Color.rgb(255, 70, 90)
            else -> Color.CYAN
        }
        val r = (if (Bus.curState == 3) 16f else 24f) * dn
        p.style = Paint.Style.FILL
        p.color = Color.argb(60, Color.red(col), Color.green(col), Color.blue(col))
        cv.drawCircle(Bus.curX, Bus.curY, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f * dn; p.color = col
        cv.drawCircle(Bus.curX, Bus.curY, r, p)
        p.style = Paint.Style.FILL
        cv.drawCircle(Bus.curX, Bus.curY, 4f * dn, p)

        if (Bus.pending.isNotEmpty()) {
            val cx = width / 2f; val cy = height - 170 * dn; val rr = 34 * dn
            p.style = Paint.Style.STROKE; p.strokeWidth = 7f * dn; p.strokeCap = Paint.Cap.ROUND
            p.color = Color.argb(90, 255, 255, 255)
            cv.drawCircle(cx, cy, rr, p)
            p.color = Color.YELLOW
            cv.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), -90f, 360f * Bus.progress, false, p)
            txt(cv, Bus.pending, cx, cy + rr + 24 * dn, 16f, Color.YELLOW)
        }
        if (now < Bus.flashUntil && Bus.flash.isNotEmpty()) {
            val w = width / 2f
            p.style = Paint.Style.FILL; p.color = Color.argb(190, 5, 10, 25)
            cv.drawRoundRect(RectF(w - 130 * dn, 60 * dn, w + 130 * dn, 100 * dn), 24f, 24f, p)
            txt(cv, Bus.flash, w, 87 * dn, 16f, Color.WHITE)
        }
    }

    private fun txt(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size * dn
        p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD
        cv.drawText(s, x, y, p)
    }
}
