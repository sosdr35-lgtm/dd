package com.handvision.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var bStart: Button
    private lateinit var bFlip: Button
    private lateinit var bThermal: Button
    private lateinit var bHands: Button
    private lateinit var bObj: Button
    private lateinit var bCtl: Button
    private lateinit var bSpeed: Button

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); fitsSystemWindows = true }
        root.addView(VisionView(this), FrameLayout.LayoutParams(-1, -1))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(8, 8, 8, 16) }
        bStart = btn { if (Bus.running) stopVision() else startVision() }
        bFlip = btn {
            Bus.front = !Bus.front
            if (Bus.running) startService(Intent(this, VisionService::class.java).setAction("FLIP"))
            refresh()
        }
        bThermal = btn { Bus.thermal = !Bus.thermal; refresh() }
        bHands = btn { Bus.showHands = !Bus.showHands; refresh() }
        bObj = btn { Bus.showObjects = !Bus.showObjects; refresh() }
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
        bSpeed = btn {
            Bus.holdScale = when {
                Bus.holdScale > 1.1f -> 1.0f
                Bus.holdScale > 0.85f -> 0.7f
                else -> 1.4f
            }
            refresh()
        }
        val bHelp = btn { showHelp() }
        bHelp.text = "📖 الإشارات"
        val bReset = btn { Bus.reset(); Bus.listener?.invoke() }
        bReset.text = "⟲ تصفير العدّاد"
        for (b in listOf(bStart, bFlip, bCtl, bHelp, bSpeed, bThermal, bHands, bObj, bReset)) row.addView(b)
        val sc = HorizontalScrollView(this).apply { addView(row); isHorizontalScrollBarEnabled = false }
        root.addView(sc, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
        refresh()
    }

    private fun showHelp() {
        val t = """🖱 المؤشر والنقر
☝ سبابة فقط: تحريك المؤشر
🤏 قرص سريع (إبهام+سبابة): نقر
🤏 قرص مع تحريك اليد: سحب/تمرير مثل لمس الشاشة
🤏 قرص ثابت أكثر من 0.7 ثانية: ضغط مطوّل

🧭 التنقل
🖐 كف مفتوح وحرّكه سريعًا (يمين/يسار/أعلى/أسفل): تمرير
🖐 كف مفتوح ثابت: الرئيسية
✊ قبضة: رجوع
✌ علامة V: التطبيقات الأخيرة
🤟 3 أصابع (سبابة+وسطى+بنصر): الإشعارات
🤙 شاكا (إبهام+خنصر): الإعدادات السريعة
🤘 روك (سبابة+خنصر): قفل الشاشة
🙌 يدان مفتوحتان: لقطة شاشة

🔊 الصوت
👍 إبهام لأعلى: رفع الصوت (يتكرر)
👎 إبهام لأسفل: خفض الصوت

نصائح: استخدم الكاميرا الأمامية، ويدك على بعد 30-60 سم وإضاءة جيدة. حلقة الصفراء تظهر تقدّم الأمر. زر ⚡ يغيّر سرعة الاستجابة."""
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

    private fun refresh() {
        bStart.text = if (Bus.running) "⏹ إيقاف" else "▶ تشغيل"
        bFlip.text = "🔄 ${if (Bus.front) "أمامية" else "خلفية"}"
        bThermal.text = "🔥 حراري ${if (Bus.thermal) "✓" else "✗"}"
        bHands.text = "✋ أيدي ${if (Bus.showHands) "✓" else "✗"}"
        bObj.text = "🚗 أجسام ${if (Bus.showObjects) "✓" else "✗"}"
        bCtl.text = "🎮 تحكم ${if (Bus.control) "✓" else "✗"}"
        bSpeed.text = "⚡ ${if (Bus.holdScale > 1.1f) "بطيء" else if (Bus.holdScale > 0.85f) "عادي" else "سريع"}"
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
