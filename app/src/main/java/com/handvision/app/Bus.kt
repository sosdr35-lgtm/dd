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
    @Volatile var cursorScale = 1.4f
    @Volatile var haptic = true
    @Volatile var appVisible = true
    @Volatile var practice = false
    @Volatile var bgMode = 1
    @Volatile var showGestureName = true
    @Volatile var curGesture = ""
    val gestureNames = mapOf("fist" to "قبضة", "palm" to "كف مفتوح", "point" to "سبابة", "peace" to "V",
        "pinch" to "قرص", "three" to "3 أصابع", "rock" to "روك", "shaka" to "شاكا", "pinky" to "خنصر",
        "thumbup" to "👍 إبهام لأعلى", "thumbdown" to "👎 إبهام لأسفل", "other" to "—")
    @Volatile var ripX = 0f
    @Volatile var ripY = 0f
    @Volatile var ripT = 0L
    @Volatile var swX1 = 0f
    @Volatile var swY1 = 0f
    @Volatile var swX2 = 0f
    @Volatile var swY2 = 0f
    @Volatile var swT = 0L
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
    fun ripple(x: Float, y: Float) { ripX = x; ripY = y; ripT = System.currentTimeMillis() }
    fun swipeFx(x1: Float, y1: Float, x2: Float, y2: Float) { swX1 = x1; swY1 = y1; swX2 = x2; swY2 = y2; swT = System.currentTimeMillis() }
    fun reset() { up = 0; down = 0; perClass = emptyMap() }
}
