package com.handvision.app

import android.Manifest
import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private lateinit var vv: VisionView
    private lateinit var statusText: TextView
    private lateinit var statusDot: View
    private lateinit var pill: LinearLayout
    private lateinit var orb: Button
    private lateinit var ringA: View
    private lateinit var ringB: View
    private lateinit var ctlBtn: Button
    private lateinit var ctlLabel: TextView
    private lateinit var thermalBtn: Button
    private lateinit var objBtn: Button
    private lateinit var torchBtn: Button
    private lateinit var shutter: View
    private lateinit var dockBox: FrameLayout
    private lateinit var sideCol: LinearLayout
    private val ui = Handler(Looper.getMainLooper())
    private val anims = ArrayList<Animator>()
    private var fxState = -1
    private var pendingA11y = false
    private var autoTried = false
    private var autostart = true
    private val tick = object : Runnable {
        override fun run() { refresh(false); ui.postDelayed(this, 1000) }
    }

    private val glass = Color.argb(240, 16, 28, 66)
    private val cyan = Color.rgb(0, 229, 255)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun camOk() = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun ovalBg(fill: Int, stroke: Int, sw: Int = 2) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL; setColor(fill); setStroke(dp(sw), stroke)
    }
    private fun roundBg(fill: Int, stroke: Int, r: Int, sw: Int = 2) = GradientDrawable().apply {
        cornerRadius = dp(r).toFloat(); setColor(fill); setStroke(dp(sw), stroke)
    }

    private fun pressFx(v: View) {
        v.setOnTouchListener { x, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> x.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    x.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(OvershootInterpolator(3f)).start()
            }
            false
        }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Torch.init(this)
        val sp = getSharedPreferences("hv_ui", MODE_PRIVATE)
        Bus.front = sp.getBoolean("front", true)
        Bus.thermal = sp.getBoolean("thermal", false)
        Bus.showHands = sp.getBoolean("hands", true)
        Bus.showObjects = sp.getBoolean("obj", true)
        Bus.vehiclesOnly = sp.getBoolean("veh", false)
        Bus.dwell = sp.getBoolean("dwell", false)
        Bus.haptic = sp.getBoolean("haptic", true)
        Bus.holdScale = sp.getFloat("hold", 0.7f)
        Bus.region = sp.getFloat("region", 0.7f)
        Bus.cursorScale = sp.getFloat("cscale", 1.4f)
        Bus.lineY = sp.getFloat("line", 0.55f)
        Bus.bgMode = sp.getInt("bgmode", 1)
        Bus.showGestureName = sp.getBoolean("gname", true)
        autostart = sp.getBoolean("auto", true)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); fitsSystemWindows = true; clipChildren = false }
        vv = VisionView(this)
        root.addView(vv, FrameLayout.LayoutParams(-1, -1))

        // أزرار جانبية سريعة
        sideCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        val snapBtn = circleBtn("📸", 54, 22f, glass, cyan) { snap() }
        thermalBtn = circleBtn("🔥", 54, 22f, glass, cyan) { Bus.thermal = !Bus.thermal; refresh(true) }
        objBtn = circleBtn("🔍", 54, 22f, glass, cyan) { Bus.showObjects = !Bus.showObjects; refresh(true) }
        torchBtn = circleBtn("🔦", 54, 22f, glass, cyan) {
            if (!Torch.toggle(this)) Toast.makeText(this, "الفلاش غير متاح", Toast.LENGTH_SHORT).show()
            refresh(false)
        }
        for (b in listOf(snapBtn, torchBtn, thermalBtn, objBtn))
            sideCol.addView(b, LinearLayout.LayoutParams(dp(54), dp(54)).apply { setMargins(0, dp(7), 0, dp(7)) })
        root.addView(sideCol, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = dp(10) })

        // شريط الحالة
        statusDot = View(this).apply { background = ovalBg(Color.RED, Color.TRANSPARENT, 0) }
        statusText = TextView(this).apply {
            textSize = 15f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            maxLines = 2; maxWidth = resources.displayMetrics.widthPixels - dp(90)
        }
        pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(18), dp(10))
            background = roundBg(Color.argb(238, 8, 14, 34), Color.argb(150, 0, 229, 255), 24)
        }
        pill.addView(statusDot, LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(10) })
        pill.addView(statusText)
        root.addView(pill, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(182) })

        // الشريط السفلي
        dockBox = FrameLayout(this).apply { clipChildren = false }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = roundBg(Color.argb(244, 7, 12, 32), Color.argb(150, 0, 229, 255), 44)
            setPadding(dp(8), 0, dp(8), 0)
        }
        val itHelp = dockItem("🖐", "إشارات") { showHelp() }
        val itCtl = dockItem("🎮", "تحكم") { toggleControl() }
        val itSet = dockItem("⚙", "إعدادات") { showSettings() }
        val itFlip = dockItem("🔄", "كاميرا") { flip() }
        ctlBtn = itCtl.second; ctlLabel = itCtl.third
        panel.addView(itHelp.first); panel.addView(itCtl.first)
        panel.addView(View(this), LinearLayout.LayoutParams(dp(108), 1))
        panel.addView(itSet.first); panel.addView(itFlip.first)
        dockBox.addView(panel, FrameLayout.LayoutParams(-1, dp(88), Gravity.BOTTOM).apply { setMargins(dp(10), 0, dp(10), dp(12)) })

        ringA = View(this).apply { alpha = 0f }
        ringB = View(this).apply { alpha = 0f }
        dockBox.addView(ringA, orbLp()); dockBox.addView(ringB, orbLp())
        orb = Button(this).apply {
            textSize = 17f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; isAllCaps = false
            includeFontPadding = false; setPadding(0, 0, 0, 0)
            minWidth = 0; minHeight = 0; minimumWidth = 0; minimumHeight = 0
            stateListAnimator = null; elevation = dp(10).toFloat()
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); primary() }
        }
        pressFx(orb)
        dockBox.addView(orb, orbLp())
        root.addView(dockBox, FrameLayout.LayoutParams(-1, dp(170), Gravity.BOTTOM))

        // وميض الصورة
        shutter = View(this).apply { setBackgroundColor(Color.WHITE); alpha = 0f; isClickable = false }
        root.addView(shutter, FrameLayout.LayoutParams(-1, -1))

        setContentView(root)
        refresh(false)

        // حركة الدخول
        dockBox.translationY = dp(240).toFloat()
        pill.alpha = 0f
        sideCol.alpha = 0f; sideCol.translationX = dp(90).toFloat()
        dockBox.animate().translationY(0f).setStartDelay(150).setDuration(750).setInterpolator(OvershootInterpolator(1.0f)).start()
        pill.animate().alpha(1f).setStartDelay(600).setDuration(500).start()
        sideCol.animate().alpha(1f).translationX(0f).setStartDelay(450).setDuration(600).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun orbLp() = FrameLayout.LayoutParams(dp(104), dp(104), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(24) }

    private fun circleBtn(emoji: String, size: Int, ts: Float, fill: Int, stroke: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            text = emoji; textSize = ts; setTextColor(Color.WHITE); isAllCaps = false
            includeFontPadding = false; setPadding(0, 0, 0, 0)
            minWidth = 0; minHeight = 0; minimumWidth = 0; minimumHeight = 0
            stateListAnimator = null
            background = ovalBg(fill, stroke)
            layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() }
            pressFx(this)
        }

    private fun dockItem(emoji: String, label: String, onClick: () -> Unit): Triple<LinearLayout, Button, TextView> {
        val b = circleBtn(emoji, 54, 24f, glass, cyan, onClick)
        val t = TextView(this).apply {
            text = label; textSize = 12f; setTextColor(Color.argb(235, 200, 225, 255))
            gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
            setOnClickListener { b.performClick() }
        }
        box.addView(b, LinearLayout.LayoutParams(dp(54), dp(54)))
        box.addView(t, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
        return Triple(box, b, t)
    }

    private fun wideBtn(text: String, fill: Int, stroke: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text; textSize = 19f; setTextColor(Color.WHITE); isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD; stateListAnimator = null
            minHeight = 0; minimumHeight = 0
            background = roundBg(fill, stroke, 28)
            layoutParams = LinearLayout.LayoutParams(-1, dp(62)).apply { setMargins(dp(4), dp(8), dp(4), dp(8)) }
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() }
            pressFx(this)
        }

    // ---------- المؤثرات ----------
    private fun startFx() {
        stopFx()
        val col = if (Bus.running) cyan else Color.rgb(60, 255, 160)
        ringA.background = ovalBg(Color.TRANSPARENT, col, 3)
        ringB.background = ovalBg(Color.TRANSPARENT, col, 3)
        val rings = if (Bus.running) listOf(ringA, ringB) else listOf(ringA)
        for ((i, r) in rings.withIndex()) {
            val a = ObjectAnimator.ofPropertyValuesHolder(r,
                PropertyValuesHolder.ofFloat("scaleX", 1f, 1.5f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.5f),
                PropertyValuesHolder.ofFloat("alpha", 0.7f, 0f))
            a.duration = if (Bus.running) 1800 else 2400
            a.repeatCount = ObjectAnimator.INFINITE
            a.startDelay = i * 900L
            a.interpolator = DecelerateInterpolator()
            a.start(); anims.add(a)
        }
    }

    private fun stopFx() {
        for (a in anims) a.cancel()
        anims.clear()
        ringA.alpha = 0f; ringB.alpha = 0f
        ringA.scaleX = 1f; ringA.scaleY = 1f; ringB.scaleX = 1f; ringB.scaleY = 1f
    }

    // ---------- الإجراءات ----------
    private fun primary() {
        if (Bus.running) { stopVision(); return }
        Bus.control = true
        startVision(true)
    }

    private fun toggleControl() {
        Bus.control = !Bus.control
        if (Bus.control && GestureAccessibility.inst == null) openA11y()
        else if (Bus.control) Toast.makeText(this, "اضغط Home — المؤشر يظهر فوق كل التطبيقات", Toast.LENGTH_LONG).show()
        refresh(true)
    }

    private fun openA11y() {
        Toast.makeText(this, "فعّل «HandVision» من القائمة ثم ارجع", Toast.LENGTH_LONG).show()
        try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Throwable) {}
    }

    private fun flip() {
        Bus.front = !Bus.front
        if (Bus.running) startService(Intent(this, VisionService::class.java).setAction("FLIP"))
        Toast.makeText(this, if (Bus.front) "الكاميرا الأمامية" else "الكاميرا الخلفية", Toast.LENGTH_SHORT).show()
        refresh(true)
    }

    private fun startVision(openA11y: Boolean) {
        val need = ArrayList<String>()
        if (!camOk()) need.add(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { pendingA11y = openA11y; requestPermissions(need.toTypedArray(), 1); return }
        launch(openA11y)
    }

    private fun launch(openA11y: Boolean) {
        try {
            ContextCompat.startForegroundService(this, Intent(this, VisionService::class.java))
            Bus.running = true
        } catch (e: Throwable) {
            Toast.makeText(this, "تعذّر تشغيل الخدمة: ${e.message}", Toast.LENGTH_LONG).show()
        }
        refresh(true)
        if (openA11y && Bus.running && Bus.control && GestureAccessibility.inst == null) openA11y()
    }

    private fun stopVision() {
        stopService(Intent(this, VisionService::class.java))
        Bus.running = false
        Bus.frame = null
        Bus.listener?.invoke()
        refresh(true)
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        if (camOk()) launch(pendingA11y) else Toast.makeText(this, "الكاميرا مطلوبة", Toast.LENGTH_LONG).show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP && (event?.repeatCount ?: 0) == 0) { primary(); return true }
        return super.onKeyDown(keyCode, event)
    }

    // ---------- الحالة ----------
    private fun statusLine(): String {
        val acc = GestureAccessibility.inst != null
        return when {
            !camOk() -> "① اضغط الزر الأخضر ثم اسمح بالكاميرا"
            !Bus.running -> "جاهز ✓  اضغط الزر الأخضر للبدء"
            Bus.control && !acc -> "② فعّل خدمة HandVision من إمكانية الوصول ثم ارجع"
            Bus.control -> "التحكم يعمل — حرّك سبابتك أمام الكاميرا"
            else -> "الكاميرا تعمل • التحكم متوقف (اضغط 🎮)"
        }
    }

    private fun orbDrawable(running: Boolean) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        if (running) intArrayOf(Color.rgb(255, 100, 120), Color.rgb(170, 25, 55))
        else intArrayOf(Color.rgb(50, 240, 160), Color.rgb(0, 150, 95))).apply {
        shape = GradientDrawable.OVAL; setStroke(dp(4), Color.argb(235, 255, 255, 255))
    }

    private fun refresh(save: Boolean) {
        val acc = GestureAccessibility.inst != null
        val level = when { !Bus.running || !camOk() -> 0; Bus.control && !acc -> 1; else -> 2 }
        statusText.text = statusLine()
        (statusDot.background as GradientDrawable).setColor(
            when (level) { 0 -> Color.rgb(255, 80, 90); 1 -> Color.rgb(255, 190, 40); else -> Color.rgb(60, 255, 150) })
        orb.text = if (Bus.running) "⏹\nإيقاف" else "▶\nابدأ"
        orb.background = orbDrawable(Bus.running)
        ctlLabel.text = if (Bus.control) "تحكم ✓" else "تحكم"
        (ctlBtn.background as GradientDrawable).setColor(if (Bus.control) Color.rgb(0, 130, 90) else glass)
        (thermalBtn.background as GradientDrawable).setColor(if (Bus.thermal) Color.rgb(200, 80, 20) else glass)
        (objBtn.background as GradientDrawable).setColor(if (Bus.showObjects) Color.rgb(0, 110, 160) else glass)
        (torchBtn.background as GradientDrawable).setColor(if (Torch.on) Color.rgb(230, 170, 20) else glass)
        val want = if (Bus.running) 1 else 0
        if (want != fxState) { fxState = want; startFx() }
        if (save) getSharedPreferences("hv_ui", MODE_PRIVATE).edit()
            .putBoolean("front", Bus.front).putBoolean("thermal", Bus.thermal)
            .putBoolean("hands", Bus.showHands).putBoolean("obj", Bus.showObjects)
            .putBoolean("veh", Bus.vehiclesOnly).putBoolean("dwell", Bus.dwell)
            .putBoolean("haptic", Bus.haptic).putBoolean("auto", autostart)
            .putFloat("hold", Bus.holdScale).putFloat("region", Bus.region)
            .putFloat("cscale", Bus.cursorScale).putFloat("line", Bus.lineY)
            .putInt("bgmode", Bus.bgMode).putBoolean("gname", Bus.showGestureName).apply()
    }

    override fun onResume() {
        super.onResume()
        Bus.appVisible = true
        rebind()
        refresh(false)
        ui.postDelayed(tick, 1000)
        if (autostart && !autoTried && !Bus.running && camOk()) {
            autoTried = true
            Bus.control = true
            launch(false)
        }
    }

    override fun onPause() {
        Bus.appVisible = false
        rebind()
        ui.removeCallbacks(tick)
        stopFx(); fxState = -1
        getSharedPreferences("hv_ui", MODE_PRIVATE).edit().putFloat("line", Bus.lineY).apply()
        super.onPause()
    }

    // ---------- الإعدادات ----------
    private fun speedLabel() = if (Bus.holdScale < 0.55f) "فوري" else if (Bus.holdScale < 0.85f) "سريع" else if (Bus.holdScale < 1.2f) "عادي" else "بطيء"
    private fun regionLabel() = if (Bus.region < 0.6f) "عالية" else if (Bus.region < 0.78f) "عادية" else "منخفضة"
    private fun cursorLabel() = if (Bus.cursorScale < 1.2f) "صغير" else if (Bus.cursorScale < 1.9f) "كبير" else "ضخم"
    private fun bgLabel() = when (Bus.bgMode) { 0 -> "خفيف"; 2 -> "سريع"; else -> "متوازن" }
    private fun onOff(b: Boolean) = if (b) "مفعّل" else "متوقف"

    private fun header(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text; textSize = 14f; setTextColor(cyan); typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(16), dp(8), dp(4))
        })
    }

    private fun addRow(parent: LinearLayout, label: String, value: () -> String, isOn: (() -> Boolean)?, act: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(68); setPadding(dp(16), dp(10), dp(12), dp(10))
            background = roundBg(Color.rgb(16, 26, 58), Color.argb(100, 0, 229, 255), 20)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(5), dp(4), dp(5)) }
        }
        val lab = TextView(this).apply { text = label; textSize = 17f; setTextColor(Color.WHITE) }
        val pillV = TextView(this).apply {
            textSize = 15f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(9), dp(16), dp(9)); gravity = Gravity.CENTER
        }
        fun upd() {
            pillV.text = value()
            val on = isOn?.invoke()
            pillV.background = roundBg(when (on) { true -> Color.rgb(0, 150, 95); false -> Color.rgb(70, 78, 100); null -> Color.rgb(20, 90, 150) }, Color.TRANSPARENT, 18, 0)
        }
        upd()
        row.addView(lab, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(pillV, LinearLayout.LayoutParams(-2, -2))
        row.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            act(); upd(); refresh(true)
        }
        pressFx(row)
        parent.addView(row)
    }

    private fun fullDialog(title: String, onClose: (() -> Unit)? = null, body: (LinearLayout) -> Unit) {
        val d = Dialog(this, android.R.style.Theme_Material_NoActionBar)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(8, 12, 28))
            setPadding(dp(12), dp(10), dp(12), dp(10)); fitsSystemWindows = true
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = title; textSize = 24f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(circleBtn("✕", 56, 22f, Color.rgb(150, 35, 60), Color.rgb(255, 120, 140)) { d.dismiss() },
            LinearLayout.LayoutParams(dp(56), dp(56)))
        col.addView(top)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body(list)
        col.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        col.addView(wideBtn("✕  إغلاق", Color.rgb(120, 30, 50), Color.rgb(255, 90, 110)) { d.dismiss() })
        d.setContentView(col)
        d.setOnDismissListener { onClose?.invoke() }
        d.window?.setWindowAnimations(android.R.style.Animation_Dialog)
        d.show()
        d.window?.setLayout(-1, -1)
    }

    private fun showSettings() = fullDialog("⚙ الإعدادات") { l ->
        header(l, "التحكم")
        addRow(l, "⚡ سرعة الاستجابة", { speedLabel() }, null) {
            Bus.holdScale = when {
                Bus.holdScale < 0.55f -> 0.7f; Bus.holdScale < 0.85f -> 1.0f
                Bus.holdScale < 1.2f -> 1.4f; else -> 0.45f
            }
        }
        addRow(l, "🎯 حساسية المؤشر", { regionLabel() }, null) {
            Bus.region = when { Bus.region < 0.6f -> 0.7f; Bus.region < 0.78f -> 0.85f; else -> 0.55f }
        }
        addRow(l, "🔵 حجم المؤشر", { cursorLabel() }, null) {
            Bus.cursorScale = when { Bus.cursorScale < 1.2f -> 1.4f; Bus.cursorScale < 1.9f -> 2.2f; else -> 1.0f }
        }
        addRow(l, "⏱ النقر بالتثبيت", { onOff(Bus.dwell) }, { Bus.dwell }) { Bus.dwell = !Bus.dwell }
        addRow(l, "📳 الاهتزاز عند التنفيذ", { onOff(Bus.haptic) }, { Bus.haptic }) { Bus.haptic = !Bus.haptic }
        addRow(l, "🏷 اسم الإشارة تحت المؤشر", { onOff(Bus.showGestureName) }, { Bus.showGestureName }) { Bus.showGestureName = !Bus.showGestureName }
        addRow(l, "🔋 أداء الخلفية (للتصفح بسلاسة)", { bgLabel() }, null) { Bus.bgMode = (Bus.bgMode + 1) % 3 }
        header(l, "الكاميرا والعرض")
        addRow(l, "🔄 الكاميرا", { if (Bus.front) "أمامية" else "خلفية" }, null) {
            Bus.front = !Bus.front
            if (Bus.running) startService(Intent(this, VisionService::class.java).setAction("FLIP"))
        }
        addRow(l, "✋ هيكل اليد", { onOff(Bus.showHands) }, { Bus.showHands }) { Bus.showHands = !Bus.showHands }
        addRow(l, "🔍 كشف الأجسام", { onOff(Bus.showObjects) }, { Bus.showObjects }) { Bus.showObjects = !Bus.showObjects }
        addRow(l, "🚗 مركبات فقط", { onOff(Bus.vehiclesOnly) }, { Bus.vehiclesOnly }) { Bus.vehiclesOnly = !Bus.vehiclesOnly }
        addRow(l, "🔥 العرض الحراري", { onOff(Bus.thermal) }, { Bus.thermal }) { Bus.thermal = !Bus.thermal }
        addRow(l, "🔦 الفلاش", { onOff(Torch.on) }, { Torch.on }) {
            if (!Torch.toggle(this)) Toast.makeText(this, "الفلاش غير متاح", Toast.LENGTH_SHORT).show()
        }
        header(l, "عام")
        addRow(l, "🚀 تشغيل تلقائي عند الفتح", { onOff(autostart) }, { autostart }) { autostart = !autostart }
        addRow(l, "⟲ تصفير عدّاد السيارات", { "اضغط" }, null) { Bus.reset(); Bus.listener?.invoke() }
        addRow(l, "♿ إعدادات إمكانية الوصول", { "فتح" }, null) { openA11y() }
        addRow(l, "🩺 فحص الحالة", { "اضغط" }, null) { diagnose() }
    }

    private fun diagnose() {
        val acc = GestureAccessibility.inst != null
        val t = "الكاميرا: ${if (camOk()) "مسموحة ✓" else "غير مسموحة ✗"}\n" +
            "خدمة الوصول: ${if (acc) "متصلة ✓" else "غير مفعّلة ✗"}\n" +
            "التشغيل: ${if (Bus.running) "يعمل ✓" else "متوقف"}\n" +
            "التسريع (يد/أجسام): ${Bus.accel}\n" +
            "الإطارات: ${Bus.fps} في الثانية\n\n" +
            "إذا كانت الخدمة غير مفعّلة: إعدادات الهاتف ← إمكانية الوصول ← HandVision ← تشغيل."
        AlertDialog.Builder(this).setTitle("🩺 فحص الحالة").setMessage(t).setPositiveButton("تمام", null).show()
    }

    private fun rebind() {
        if (Bus.running) try { startService(Intent(this, VisionService::class.java).setAction("REBIND")) } catch (e: Throwable) {}
    }

    private class GInfo(val key: String, val name: String, val action: String, val pose: IntArray,
                        val pinch: Boolean = false, val thumbUp: Boolean = false, val flip: Boolean = false)

    private fun showHelp() {
        Bus.practice = true
        val cards = ArrayList<Pair<String, LinearLayout>>()
        val icons = ArrayList<Pair<String, GestureIcon>>()
        val liveTv = TextView(this).apply {
            textSize = 20f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(dp(12), dp(16), dp(12), dp(16)); setTextColor(Color.rgb(255, 200, 80))
            background = roundBg(Color.rgb(12, 22, 52), Color.argb(150, 0, 229, 255), 22, 2)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(10), dp(4), dp(6)) }
        }
        val tick = object : Runnable {
            override fun run() {
                val h = Bus.hands.firstOrNull()
                val cur = h?.gesture
                liveTv.text = when {
                    !Bus.running -> "▶ ابدأ الكاميرا أولًا ثم جرّب إشاراتك"
                    h == null -> "ضع يدك أمام الكاميرا ✋"
                    else -> "أراها الآن:  ${Bus.gestureNames[cur] ?: "—"}"
                }
                liveTv.setTextColor(if (h != null && Bus.running) Color.rgb(60, 255, 150) else Color.rgb(255, 200, 80))
                for ((k, c) in cards) {
                    val on = k == cur
                    (c.background as GradientDrawable).setStroke(dp(if (on) 3 else 1), if (on) Color.rgb(60, 255, 150) else Color.argb(90, 0, 229, 255))
                }
                for ((k, ic) in icons) ic.active = (k == cur)
                ui.postDelayed(this, 150)
            }
        }
        val list = listOf(
            GInfo("point", "سبابة فقط", "تحريك المؤشر", intArrayOf(0, 1, 0, 0, 0)),
            GInfo("pinch", "قرص (إبهام + سبابة)", "نقر سريع • سحب • ضغط مطوّل", intArrayOf(0, 0, 1, 1, 1), pinch = true),
            GInfo("palm", "كف مفتوح يتحرك بسرعة", "تمرير بالاتجاهات الأربعة", intArrayOf(1, 1, 1, 1, 1)),
            GInfo("palm", "كف مفتوح ثابت", "الرئيسية", intArrayOf(1, 1, 1, 1, 1)),
            GInfo("fist", "قبضة", "رجوع", intArrayOf(0, 0, 0, 0, 0)),
            GInfo("peace", "علامة V", "التطبيقات الأخيرة", intArrayOf(0, 1, 1, 0, 0)),
            GInfo("three", "ثلاث أصابع", "الإشعارات", intArrayOf(0, 1, 1, 1, 0)),
            GInfo("shaka", "إبهام + خنصر", "الإعدادات السريعة", intArrayOf(1, 0, 0, 0, 1)),
            GInfo("rock", "سبابة + خنصر", "قفل الشاشة", intArrayOf(0, 1, 0, 0, 1)),
            GInfo("pinky", "خنصر فقط", "تشغيل / إطفاء الفلاش 🔦", intArrayOf(0, 0, 0, 0, 1)),
            GInfo("thumbup", "إبهام لأعلى", "رفع الصوت", intArrayOf(1, 0, 0, 0, 0), thumbUp = true),
            GInfo("thumbdown", "إبهام لأسفل", "خفض الصوت", intArrayOf(1, 0, 0, 0, 0), thumbUp = true, flip = true))
        fullDialog("🖐 دليل الإشارات", { Bus.practice = false; ui.removeCallbacks(tick) }) { l ->
            l.addView(liveTv)
            l.addView(TextView(this).apply {
                text = "جرّب كل إشارة: تضيء بطاقتها بالأخضر عندما أراها. لا تُنفَّذ الأوامر أثناء التجربة."
                textSize = 14f; setTextColor(Color.rgb(150, 175, 215)); setPadding(dp(8), 0, dp(8), dp(4))
            })
            for (g in list) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(14), dp(10))
                    background = roundBg(Color.rgb(16, 26, 58), Color.argb(90, 0, 229, 255), 20, 1)
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(5), dp(4), dp(5)) }
                }
                val ic = GestureIcon(this, g.pose, g.pinch, g.thumbUp, g.flip)
                card.addView(ic, LinearLayout.LayoutParams(dp(84), dp(84)))
                val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
                tx.addView(TextView(this).apply { text = g.name; textSize = 18f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD })
                tx.addView(TextView(this).apply { text = g.action; textSize = 15f; setTextColor(Color.rgb(120, 230, 255)) })
                card.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
                l.addView(card)
                cards.add(Pair(g.key, card)); icons.add(Pair(g.key, ic))
            }
            l.addView(TextView(this).apply {
                text = "🙌 باليدين\nيدان مفتوحتان: لقطة شاشة\nقبضتان: قائمة الإغلاق\nقرص باليدين ثم تباعدهما أو تقاربهما: تكبير / تصغير"
                textSize = 16f; setTextColor(Color.WHITE); setLineSpacing(0f, 1.25f)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = roundBg(Color.rgb(16, 26, 58), Color.argb(90, 0, 229, 255), 20, 1)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(8), dp(4), dp(8)) }
            })
            ui.post(tick)
        }
    }

    // ---------- لقطة ----------
    private fun snap() {
        if (vv.width == 0 || vv.height == 0) return
        val bm = Bitmap.createBitmap(vv.width, vv.height, Bitmap.Config.ARGB_8888)
        vv.draw(Canvas(bm))
        shutter.alpha = 0.85f
        shutter.animate().alpha(0f).setDuration(320).start()
        try {
            val name = "HandVision_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/HandVision")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
                contentResolver.openOutputStream(uri)!!.use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } else {
                FileOutputStream(File(getExternalFilesDir(null), name)).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            Toast.makeText(this, "تم حفظ الصورة في المعرض 📸", Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            Toast.makeText(this, "فشل الحفظ", Toast.LENGTH_SHORT).show()
        }
    }
}
