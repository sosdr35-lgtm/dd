package com.handvision.app

import android.content.Context
import android.graphics.*
import android.view.View

class GestureIcon(c: Context, private val pose: IntArray, private val pinch: Boolean = false,
                  private val thumbUp: Boolean = false, private val flip: Boolean = false) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    var active: Boolean = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height) / 100f
        cv.save()
        if (flip) cv.rotate(180f, width / 2f, height / 2f)
        cv.translate((width - 100f * s) / 2f, (height - 100f * s) / 2f)
        cv.scale(s, s)
        val col = if (active) Color.rgb(60, 255, 150) else Color.rgb(0, 229, 255)
        val dim = if (active) Color.argb(150, 60, 255, 150) else Color.argb(120, 0, 229, 255)
        p.style = Paint.Style.FILL
        p.color = Color.argb(if (active) 80 else 45, Color.red(col), Color.green(col), Color.blue(col))
        cv.drawRoundRect(RectF(30f, 56f, 78f, 96f), 12f, 12f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = dim
        cv.drawRoundRect(RectF(30f, 56f, 78f, 96f), 12f, 12f, p)

        val xs = floatArrayOf(38f, 48f, 58f, 68f)
        val len = floatArrayOf(36f, 40f, 36f, 28f)
        for (i in 0..3) {
            if (pinch && i == 0) continue
            p.style = Paint.Style.STROKE; p.strokeWidth = 6f
            if (pose[i + 1] == 1) {
                p.color = col
                cv.drawLine(xs[i], 56f, xs[i], 56f - len[i], p)
                p.style = Paint.Style.FILL; p.color = Color.WHITE
                cv.drawCircle(xs[i], 56f - len[i], 3f, p)
            } else {
                p.color = dim
                cv.drawLine(xs[i], 56f, xs[i], 49f, p)
            }
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f
        if (pinch) {
            p.color = col
            path.reset(); path.moveTo(38f, 56f); path.lineTo(37f, 40f); path.lineTo(29f, 35f)
            cv.drawPath(path, p)
            path.reset(); path.moveTo(32f, 84f); path.lineTo(18f, 64f); path.lineTo(28f, 38f)
            cv.drawPath(path, p)
            p.style = Paint.Style.FILL
            p.color = Color.argb(160, Color.red(col), Color.green(col), Color.blue(col))
            cv.drawCircle(28f, 36f, 7f, p)
            p.color = Color.WHITE
            cv.drawCircle(28f, 36f, 3f, p)
        } else if (pose[0] == 1) {
            p.color = col
            if (thumbUp) {
                cv.drawLine(34f, 68f, 30f, 22f, p)
                p.style = Paint.Style.FILL; p.color = Color.WHITE; cv.drawCircle(30f, 22f, 3f, p)
            } else {
                cv.drawLine(32f, 84f, 10f, 62f, p)
                p.style = Paint.Style.FILL; p.color = Color.WHITE; cv.drawCircle(10f, 62f, 3f, p)
            }
        } else {
            p.color = dim
            cv.drawLine(32f, 84f, 40f, 76f, p)
        }
        cv.restore()
    }
}
