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
import android.util.DisplayMetrics
import android.util.Size
import android.view.WindowManager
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
    private lateinit var detExec: ExecutorService
    @Volatile private var alive = true
    private var hl: HandLandmarker? = null
    private var provider: ProcessCameraProvider? = null
    private lateinit var gest: GestureEngine
    private val prev = arrayOfNulls<PointF>(2)
    private val sm = arrayOfNulls<List<PointF>>(2)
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
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        gest = GestureEngine(this, dm.widthPixels.toFloat(), dm.heightPixels.toFloat())
        exec = Executors.newSingleThreadExecutor()
        detExec = Executors.newSingleThreadExecutor()
        exec.execute {
            try {
                hl = HandLandmarker.createFromOptions(this,
                    HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                        .setRunningMode(RunningMode.IMAGE).setNumHands(2).build())
            } catch (e: Throwable) { Bus.flash("خطأ نموذج اليد: ${e.message}", 5000) }
            Handler(Looper.getMainLooper()).post { startCamera() }
        }
        detExec.execute { detLoop() }
    }

    private fun detLoop() {
        val tracker = Tracker()
        var odr: ObjectDetector? = null
        try {
            odr = ObjectDetector.createFromOptions(this,
                ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet_lite0.tflite").build())
                    .setRunningMode(RunningMode.IMAGE).setMaxResults(15).setScoreThreshold(0.4f).build())
        } catch (e: Throwable) { Bus.flash("خطأ نموذج الأجسام: ${e.message}", 5000) }
        var last: Bitmap? = null
        while (alive) {
            if (odr == null || !Bus.showObjects) {
                if (Bus.dets.isNotEmpty()) Bus.dets = emptyList()
                Thread.sleep(80); continue
            }
            val src = Bus.detSrc
            if (src == null || src === last) { Thread.sleep(15); continue }
            last = src
            try {
                val r = odr.detect(BitmapImageBuilder(src).build())
                val w = src.width.toFloat(); val h = src.height.toFloat()
                val rawD = r.detections().mapNotNull { det ->
                    val c = det.categories().firstOrNull() ?: return@mapNotNull null
                    val bb = det.boundingBox()
                    Triple(c.categoryName(), c.score(), RectF(bb.left / w, bb.top / h, bb.right / w, bb.bottom / h))
                }
                Bus.dets = tracker.update(rawD, System.currentTimeMillis())
            } catch (e: Throwable) {}
        }
        odr?.close()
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

    private fun analyze(img: ImageProxy) {
        try {
            val raw = img.toBitmap()
            val m = Matrix()
            m.postRotate(img.imageInfo.rotationDegrees.toFloat())
            if (Bus.front) m.postScale(-1f, 1f)
            val b = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            val now = System.currentTimeMillis()
            val dt = (now - prevT).coerceAtLeast(1) / 1000f
            val hlr = hl

            if ((Bus.showHands || Bus.control) && hlr != null) {
                val r = hlr.detect(BitmapImageBuilder(b).build())
                val list = ArrayList<Hand>()
                val n = minOf(r.landmarks().size, 2)
                for (i in 0 until n) {
                    val old = sm[i]
                    val pts = r.landmarks()[i].mapIndexed { k, l ->
                        val o = old?.getOrNull(k)
                        if (o == null) PointF(l.x(), l.y())
                        else PointF(o.x + (l.x() - o.x) * 0.65f, o.y + (l.y() - o.y) * 0.65f)
                    }
                    sm[i] = pts
                    val cat = r.handedness().getOrNull(i)?.firstOrNull()?.categoryName() ?: ""
                    val label = if (cat == "Left") "يسار" else if (cat == "Right") "يمين" else ""
                    val (cnt, g) = gest.classify(pts, i == 0)
                    val w = pts[0]
                    val pr = prev[i]
                    val speed = if (pr != null) Math.hypot((w.x - pr.x).toDouble(), (w.y - pr.y).toDouble()).toFloat() / dt else 0f
                    prev[i] = w
                    list.add(Hand(pts, label, cnt, speed, g))
                }
                for (i in n until 2) { sm[i] = null; prev[i] = null }
                Bus.hands = list
                gest.update(list, now)
            } else {
                Bus.hands = emptyList()
                gest.update(emptyList(), now)
            }

            Bus.detSrc = b
            Bus.frame = if (Bus.thermal) thermal(b) else b
            prevT = now
            frames++
            if (now - fpsT >= 1000) { Bus.fps = frames; frames = 0; fpsT = now }
            Bus.listener?.invoke()
        } catch (e: Throwable) {
            Bus.flash("خطأ: ${e.message}", 3000)
        } finally { img.close() }
    }

    private fun thermal(src: Bitmap): Bitmap {
        val w = 240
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
        alive = false
        provider?.unbindAll()
        exec.execute { hl?.close() }
        exec.shutdown()
        detExec.shutdown()
        Bus.running = false
        Bus.curVisible = false
        Bus.listener?.invoke()
        super.onDestroy()
    }
}
