package com.handvision.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private lateinit var vv: VisionView
    private lateinit var bStart: Button
    private lateinit var bFlip: Button
    private lateinit var bThermal: Button
    private lateinit var bHands: Button
    private lateinit var bObj: Button
    private lateinit var bVeh: Button
    private lateinit var bCtl: Button
    private lateinit var bSpeed: Button
    private lateinit var bReg: Button
    private lateinit var bDwell: Button

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val sp = getSharedPreferences("hv_ui", MODE_PRIVATE)
        Bus.front = sp.getBoolean("front", true)
        Bus.thermal = sp.getBoolean("thermal", false)
        Bus.showHands = sp.getBoolean("hands", true)
        Bus.showObjects = sp.getBoolean("obj", true)
        Bus.vehiclesOnly = sp.getBoolean("veh", false)
        Bus.dwell = sp.getBoolean("dwell", false)
        Bus.holdScale = sp.getFloat("hold", 0.7f)
        Bus.region = sp.getFloat("region", 0.7f)
        Bus.lineY = sp.getFloat("line", 0.55f)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); fitsSystemWindows = true }
        vv = VisionView(this)
        root.addView(vv, FrameLayout.LayoutParams(-1, -1))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(8, 8, 8, 16) }
        bStart = btn { if (Bus.running) stopVision() else startVision() }
        bFlip = btn {
            Bus.front = !Bus.front
            if (Bus.running) startService(Intent(this, VisionService::class.java).setAction("FLIP"))
            refresh()
        }
        bCtl = btn {
            Bus.control = !Bus.control
            if (Bus.control && GestureAccessibility.inst == null) {
                Toast.makeText(this, "فعّل خدمة HandVision من إمكانية الوصول ثم ارجع", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } else if (Bus.control) {
                Toast.makeText(this, "اضغط Home — الكاميرا تعمل في الخلفية والمؤشر يظهر فوق التطبيقات", Toast.LENGTH_LONG).show()
            }
            refresh()
        }
        val bHelp = btn { showHelp() }
        bHelp.text = "📖 الإشارات"
        bSpeed = btn {
            Bus.holdScale = when {
                Bus.holdScale < 0.55f -> 0.7f
                Bus.holdScale < 0.85f -> 1.0f
                Bus.holdScale < 1.2f -> 1.4f
                else -> 0.45f
            }
            refresh()
        }
        bReg = btn {
            Bus.region = when {
                Bus.region < 0.6f -> 0.7f
                Bus.region < 0.78f -> 0.85f
                else -> 0.55f
            }
            refresh()
        }
        bDwell = btn { Bus.dwell = !Bus.dwell; refresh() }
        bThermal = btn { Bus.thermal = !Bus.thermal; refresh() }
        bHands = btn { Bus.showHands = !Bus.showHands; refresh() }
        bObj = btn { Bus.showObjects = !Bus.showObjects; refresh() }
        bVeh = btn { Bus.vehiclesOnly = !Bus.vehiclesOnly; refresh() }
        val bSnap = btn { snap() }
        bSnap.text = "📸 صورة"
        val bReset = btn { Bus.reset(); Bus.listener?.invoke() }
        bReset.text = "⟲ تصفير العدّاد"
        for (b in listOf(bStart, bFlip, bCtl, bHelp, bSpeed, bReg, bDwell, bThermal, bHands, bObj, bVeh, bSnap, bReset)) row.addView(b)
        val sc = HorizontalScrollView(this).apply { addView(row); isHorizontalScrollBarEnabled = false }
        root.addView(sc, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
        refresh()
    }

    private fun snap() {
        if (vv.width == 0 || vv.height == 0) return
        val bm = Bitmap.createBitmap(vv.width, vv.height, Bitmap.Config.ARGB_8888)
        vv.draw(Canvas(bm))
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
            Toast.makeText(this, "تم حفظ الصورة في المعرض", Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            Toast.makeText(this, "فشل الحفظ", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showHelp() {
        val t = """🖱 المؤشر والنقر
☝ سبابة فقط: تحريك المؤشر
🤏 قرص سريع (إبهام+سبابة): نقر
🤏 قرص مع تحريك اليد: سحب/تمرير مثل لمس الشاشة
🤏 قرص ثابت أكثر من 0.7 ثانية: ضغط مطوّل
⏱ زر "نقر بالتثبيت": ثبّت السبابة مكانها فينقر تلقائيًا

🧭 التنقل
🖐 كف مفتوح وحرّكه بسرعة: تمرير (4 اتجاهات)
🖐 كف مفتوح ثابت: الرئيسية
✊ قبضة: رجوع
✌ علامة V: التطبيقات الأخيرة
🤟 3 أصابع (سبابة+وسطى+بنصر): الإشعارات
🤙 إبهام+خنصر: الإعدادات السريعة
🤘 سبابة+خنصر: قفل الشاشة

🙌 باليدين
يدان مفتوحتان: لقطة شاشة
قبضتان: قائمة الإغلاق
قرص باليدين ثم تباعد/تقارب: تكبير/تصغير

🔊 الصوت
👍 إبهام لأعلى: رفع الصوت (يتكرر)
👎 إبهام لأسفل: خفض الصوت

🚗 السيارات: العدّاد يحسب العابرين للخط (اسحبه بإصبعك)، والرقم بجانب كل مركبة سرعة تقريبية.

⚡ السرعة: فوري/سريع/عادي/بطيء.  🎯 حساسية المؤشر: عالية = حركة يد أقل.
نصيحة: الكاميرا الأمامية، اليد على بعد 30-60 سم، وإضاءة جيدة. مؤشر GPU/CPU في أعلى الشاشة يبيّن التسريع."""
        AlertDialog.Builder(this).setTitle("دليل الإشارات").setMessage(t).setPositiveButton("تمام", null).show()
    }

    private fun btn(f: () -> Unit) = Button(this).apply {
        setTextColor(Color.WHITE); textSize = 13f; isAllCaps = false
        background = GradientDrawable().apply {
            cornerRadius = 48f; setColor(Color.argb(210, 14, 24, 52)); setStroke(3, Color.CYAN)
        }
        setOnClickListener { f() }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(8, 4, 8, 4) }
    }

    private fun onOff(b: Boolean) = if (b) "✓" else "✗"

    private fun refresh() {
        bStart.text = if (Bus.running) "⏹ إيقاف" else "▶ تشغيل"
        bFlip.text = "🔄 ${if (Bus.front) "أمامية" else "خلفية"}"
        bThermal.text = "🔥 حراري ${onOff(Bus.thermal)}"
        bHands.text = "✋ أيدي ${onOff(Bus.showHands)}"
        bObj.text = "🔍 أجسام ${onOff(Bus.showObjects)}"
        bVeh.text = "🚗 مركبات فقط ${onOff(Bus.vehiclesOnly)}"
        bCtl.text = "🎮 تحكم ${onOff(Bus.control)}"
        bDwell.text = "⏱ نقر بالتثبيت ${onOff(Bus.dwell)}"
        bSpeed.text = "⚡ ${if (Bus.holdScale < 0.55f) "فوري" else if (Bus.holdScale < 0.85f) "سريع" else if (Bus.holdScale < 1.2f) "عادي" else "بطيء"}"
        bReg.text = "🎯 ${if (Bus.region < 0.6f) "عالية" else if (Bus.region < 0.78f) "عادية" else "منخفضة"}"
        getSharedPreferences("hv_ui", MODE_PRIVATE).edit()
            .putBoolean("front", Bus.front).putBoolean("thermal", Bus.thermal)
            .putBoolean("hands", Bus.showHands).putBoolean("obj", Bus.showObjects)
            .putBoolean("veh", Bus.vehiclesOnly).putBoolean("dwell", Bus.dwell)
            .putFloat("hold", Bus.holdScale).putFloat("region", Bus.region)
            .putFloat("line", Bus.lineY).apply()
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun startVision() {
        val need = ArrayList<String>()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { requestPermissions(need.toTypedArray(), 1); return }
        launch()
    }

    private fun launch() {
        ContextCompat.startForegroundService(this, Intent(this, VisionService::class.java))
        Bus.running = true
        refresh()
    }

    private fun stopVision() {
        stopService(Intent(this, VisionService::class.java))
        Bus.running = false
        Bus.frame = null
        Bus.listener?.invoke()
        refresh()
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launch()
        else Toast.makeText(this, "الكاميرا مطلوبة", Toast.LENGTH_LONG).show()
    }
}
