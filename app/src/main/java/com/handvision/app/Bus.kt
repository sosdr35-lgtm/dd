package com.handvision.app

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF

class Hand(val pts: List<PointF>, val label: String, val fingers: Int, val speed: Float, val gesture: String)
class Det(val box: RectF, val label: String, val score: Float, val id: Int, val kmh: Float = 0f)

object Bus {
    @Volatile var frame: Bitmap? = null
    @Volatile var detSrc: Bitmap? = null
    @Volatile var hands: List<Hand> = emptyList()
    @Volatile var dets: List<Det> = emptyList()
    @Volatile var perClass: Map<String, Int> = emptyMap()
    @Volatile var up = 0
    @Volatile var down = 0
    @Volatile var fps = 0
    @Volatile var accel = "..."
    @Volatile var running = false
    @Volatile var thermal = false
    @Volatile var showHands = true
    @Volatile var showObjects = true
    @Volatile var vehiclesOnly = false
    @Volatile var control = false
    @Volatile var dwell = false
    @Volatile var front = true
    @Volatile var lineY = 0.55f
    @Volatile var holdScale = 0.7f
    @Volatile var region = 0.7f
    @Volatile var curX = 0f
    @Volatile var curY = 0f
    @Volatile var curState = 0
    @Volatile var curVisible = false
    @Volatile var clickUntil = 0L
    @Volatile var pending = ""
    @Volatile var progress = 0f
    @Volatile var flash = ""
    @Volatile var flashUntil = 0L
    @Volatile var listener: (() -> Unit)? = null
    fun flash(s: String, ms: Long = 1500) { flash = s; flashUntil = System.currentTimeMillis() + ms }
    fun reset() { up = 0; down = 0; perClass = emptyMap() }
}
