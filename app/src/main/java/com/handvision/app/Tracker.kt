package com.handvision.app

import android.graphics.RectF

class Tracker {
    private class T(val id: Int, var cx: Float, var cy: Float, var seen: Long, var counted: Boolean, val label: String)
    private val ts = mutableListOf<T>()
    private var next = 1
    private val vehicles = setOf("car", "truck", "bus", "motorcycle")

    fun update(raw: List<Triple<String, Float, RectF>>, now: Long): List<Det> {
        val used = HashSet<T>()
        val out = ArrayList<Det>()
        for ((label, score, box) in raw) {
            val cx = box.centerX()
            val cy = box.centerY()
            var best: T? = null
            var bd = 0.15f
            for (t in ts) {
                if (t in used || t.label != label) continue
                val d = Math.hypot((t.cx - cx).toDouble(), (t.cy - cy).toDouble()).toFloat()
                if (d < bd) { bd = d; best = t }
            }
            val t = best ?: T(next++, cx, cy, now, false, label).also { ts.add(it) }
            used.add(t)
            if (label in vehicles && !t.counted) {
                val line = Bus.lineY
                if (t.cy < line && cy >= line) { Bus.down = Bus.down + 1; bump(label); t.counted = true }
                else if (t.cy > line && cy <= line) { Bus.up = Bus.up + 1; bump(label); t.counted = true }
            }
            t.cx = cx; t.cy = cy; t.seen = now
            out.add(Det(box, label, score, t.id))
        }
        ts.removeAll { now - it.seen > 1200 }
        return out
    }

    private fun bump(l: String) {
        val m = Bus.perClass.toMutableMap()
        m[l] = (m[l] ?: 0) + 1
        Bus.perClass = m
    }
}
