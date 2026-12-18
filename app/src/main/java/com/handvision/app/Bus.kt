package com.handvision.app

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF

class Hand(val pts: List<PointF>, val label: String, val fingers: Int, val speed: Float, val gesture: String)
class Det(val box: RectF, val label: String, val score: Float, val id: Int)

object Bus {
    @Volatile var frame: Bitmap? = null
    @Volatile var hands: List<Hand> = emptyList()
    @Volatile var dets: List<Det> = emptyList()
    @Volatile var perClass: Map<String, Int> = emptyMap()
    @Volatile var up = 0
    @Volatile var down = 0
    @Volatile var fps = 0
    @Volatile var running = false
    @Volatile var thermal = false
    @Volatile var showHands = true
    @Volatile var showObjects = true
    @Volatile var control = false
    @Volatile var front = true
    @Volatile var lastAction = ""
    @Volatile var lineY = 0.55f
    @Volatile var listener: (() -> Unit)? = null
    fun reset() { up = 0; down = 0; perClass = emptyMap() }
}
