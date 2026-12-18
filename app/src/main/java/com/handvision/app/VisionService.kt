package com.handvision.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class VisionService : LifecycleService() {
    private lateinit var exec: ExecutorService
    private var hl: HandLandmarker? = null
    private var od: ObjectDetector? = null
    private var provider: ProcessCameraProvider? = null
    private val tracker = Tracker()
    private lateinit var gest: GestureEngine
    private val prev = arrayOfNulls<PointF>(2)
    private var prevT = System.currentTimeMillis()
    private var frames = 0
    private var fpsT = System.currentTimeMillis()

    private val lut = IntArray(256) { i ->
        val t = i / 255f
        val r = minOf(1f, t * 2.2f)
        val g = ((t - 0.35f) * 2.4f).coerceIn(0f, 1f)
        val b = (if (t < 0.4f) t * 2.2f else (1f - (t - 0.4f) * 3f).coerceIn(0f, 1f) + ((t - 0.85f) * 6f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        (0xFF shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
    }

    override fun onCreate() {
        super.onCreate()
        startFg()
        val dm = resources.displayMetrics
        gest = GestureEngine(dm.widthPixels.toFloat(), dm.heightPixels.toFloat())
        exec = Executors.newSingleThreadExecutor()
        exec.execute {
            try {
                hl = HandLandmarker.createFromOptions(this,
                    HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                        .setRunningMode(RunningMode.IMAGE).setNumHands(2).build())
                od = ObjectDetector.createFromOptions(this,
                    ObjectDetector.ObjectDetectorOptions.builder()
                        .setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet_lite0.tflite").build())
                        .setRunningMode(RunningMode.IMAGE).setMaxResults(15).setScoreThreshold(0.4f).build())
            } catch (e: Throwable) { Bus.lastAction = "خطأ تحميل النماذج: ${e.message}" }
            Handler(Looper.getMainLooper()).post { startCamera() }
        }
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("vision", "HandVision", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "vision")
            .setContentTitle("HandVision يعمل")
            .setContentText("الكاميرا نشطة لتتبع الإشارات")
            .setSmallIcon(android.R.drawable.ic_menu_camera).build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        else startForeground(1, n)
    }

    private fun startCamera() {
        val f = ProcessCameraProvider.getInstance(this)
        f.addListener({ provider = f.get(); bind() }, ContextCompat.getMainExecutor(this))
    }

    private fun bind() {
        val p = provider ?: return
        p.unbindAll()
        val ia = ImageAnalysis.Builder()
            .setTargetResolution(Size(640, 480))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        ia.setAnalyzer(exec) { analyze(it) }
        val sel = if (Bus.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        p.bindToLifecycle(this, sel, ia)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == "FLIP") bind()
        return START_NOT_STICKY
    }

    private fun d(a: PointF, b: PointF) = Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    private fun gesture(p: List<PointF>): Pair<Int, String> {
        val w = p[0]
        val ext = BooleanArray(5)
        ext[0] = d(p[4], p[17]) > d(p[2], p[17]) * 1.05f
        val tips = intArrayOf(8, 12, 16, 20); val pips = intArrayOf(6, 10, 14, 18)
        for (i in 0..3) ext[i + 1] = d(p[tips[i]], w) > d(p[pips[i]], w) * 1.15f
        val n = ext.count { it }
        val name = when {
            d(p[4], p[8]) < 0.35f * d(p[0], p[9]) -> "pinch"
            n == 0 -> "fist"
            n >= 4 -> "palm"
            n == 1 && ext[1] -> "point"
            n == 2 && ext[1] && ext[2] -> "peace"
            else -> "n$n"
        }
        return Pair(n, name)
    }

    private fun analyze(img: ImageProxy) {
        try {
            val raw = img.toBitmap()
            val m = Matrix()
            m.postRotate(img.imageInfo.rotationDegrees.toFloat())
            if (Bus.front) m.postScale(-1f, 1f)
            val b = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            val now = System.currentTimeMillis()
            val dt = (now - prevT).coerceAtLeast(1) / 1000f
            val hlr = hl; val odr = od

            if (Bus.showHands && hlr != null) {
                val r = hlr.detect(BitmapImageBuilder(b).build())
                val list = ArrayList<Hand>()
                for (i in r.landmarks().indices) {
                    val pts = r.landmarks()[i].map { PointF(it.x(), it.y()) }
                    val cat = r.handedness().getOrNull(i)?.firstOrNull()?.categoryName() ?: ""
                    val label = if (cat == "Left") "يسار" else if (cat == "Right") "يمين" else ""
                    val (n, g) = gesture(pts)
                    val w = pts[0]
                    val pr = if (i < 2) prev[i] else null
                    val speed = if (pr != null) d(w, pr) / dt else 0f
                    if (i < 2) prev[i] = w
                    list.add(Hand(pts, label, n, speed, g))
                }
                for (i in list.size until 2) prev[i] = null
                Bus.hands = list
                gest.update(list.firstOrNull(), now)
            } else { Bus.hands = emptyList(); gest.update(null, now) }

            if (Bus.showObjects && odr != null) {
                val r = odr.detect(BitmapImageBuilder(b).build())
                val rawD = r.detections().mapNotNull { det ->
                    val c = det.categories().firstOrNull() ?: return@mapNotNull null
                    val bb = det.boundingBox()
                    Triple(c.categoryName(), c.score(),
                        RectF(bb.left / b.width, bb.top / b.height, bb.right / b.width, bb.bottom / b.height))
                }
                Bus.dets = tracker.update(rawD, now)
            } else Bus.dets = emptyList()

            Bus.frame = if (Bus.thermal) thermal(b) else b
            prevT = now
            frames++
            if (now - fpsT >= 1000) { Bus.fps = frames; frames = 0; fpsT = now }
            Bus.listener?.invoke()
        } catch (e: Throwable) {
            Bus.lastAction = "خطأ: ${e.message}"
        } finally { img.close() }
    }

    private fun thermal(src: Bitmap): Bitmap {
        val w = 320
        val h = src.height * w / src.width
        val s = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        s.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val y = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
            px[i] = lut[y]
        }
        val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        o.setPixels(px, 0, w, 0, 0, w, h)
        return o
    }

    override fun onBind(intent: Intent): IBinder? { super.onBind(intent); return null }

    override fun onDestroy() {
        provider?.unbindAll()
        exec.shutdown()
        hl?.close(); od?.close()
        Bus.running = false
        Bus.listener?.invoke()
        super.onDestroy()
    }
}
