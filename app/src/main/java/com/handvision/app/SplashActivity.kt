package com.handvision.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.*

class SplashActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var bottom: LinearLayout
    private lateinit var enterBtn: Button
    private lateinit var barFill: View
    private lateinit var hint: TextView
    private lateinit var pageHost: FrameLayout
    private lateinit var dots: LinearLayout
    private lateinit var nextBtn: Button
    private lateinit var backBtn: Button
    private var camPill: TextView? = null
    private var accPill: TextView? = null
    private var went = false
    private var page = 0
    private val cyan = Color.rgb(0, 229, 255)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun roundBg(fill: Int, stroke: Int, r: Int, sw: Int = 2) = GradientDrawable().apply {
        cornerRadius = dp(r).toFloat(); setColor(fill); setStroke(dp(sw), stroke)
    }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false, center: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            if (center) gravity = Gravity.CENTER
        }

    private fun bigBtn(text: String, fill: Int, stroke: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text; textSize = 19f; setTextColor(Color.WHITE); isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD; stateListAnimator = null
            minHeight = 0; minimumHeight = 0
            background = roundBg(fill, stroke, 30)
            setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() }
        }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val sp = getSharedPreferences("hv_ui", MODE_PRIVATE)
        val first = !sp.getBoolean("onboarded", false)
        root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(3, 5, 16)) }
        root.addView(IntroView(this), FrameLayout.LayoutParams(-1, -1))

        bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), 0, dp(28), dp(44))
        }
        enterBtn = bigBtn(if (first) "ابدأ الإعداد ✨" else "دخول ▶", Color.rgb(0, 170, 100), Color.rgb(120, 255, 190)) {
            if (first) showOnboarding() else go()
        }
        enterBtn.alpha = 0f; enterBtn.scaleX = 0.8f; enterBtn.scaleY = 0.8f
        bottom.addView(enterBtn, LinearLayout.LayoutParams(-1, dp(64)))
        hint = tv(if (first) "أول مرة؟ سنجهّز كل شيء في 3 خطوات سريعة" else "جارٍ تجهيز المحرّك...", 14f, Color.rgb(170, 200, 235), false, true)
        bottom.addView(hint, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })
        val track = FrameLayout(this).apply { background = roundBg(Color.argb(60, 255, 255, 255), Color.TRANSPARENT, 4, 0) }
        barFill = View(this).apply { background = roundBg(cyan, Color.TRANSPARENT, 4, 0); pivotX = 0f; scaleX = 0f }
        track.addView(barFill, FrameLayout.LayoutParams(-1, -1))
        bottom.addView(track, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(12) })
        root.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)

        if (first) {
            barFill.animate().scaleX(1f).setDuration(2400).start()
            ui.postDelayed({ reveal() }, 2400)
        } else {
            barFill.animate().scaleX(1f).setDuration(3000).start()
            ui.postDelayed({ reveal() }, 2200)
            ui.postDelayed({ go() }, 3300)
            root.setOnClickListener { go() }
        }
    }

    private fun reveal() {
        if (went) return
        hint.text = "جاهز ✓"
        enterBtn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(2f)).start()
    }

    private fun go() {
        if (went) return
        went = true
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    private fun finishOnboarding() {
        getSharedPreferences("hv_ui", MODE_PRIVATE).edit().putBoolean("onboarded", true).apply()
        go()
    }

    override fun onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy() }

    override fun onResume() { super.onResume(); refreshStatus() }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        refreshStatus()
    }

    private fun refreshStatus() {
        val cam = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val acc = GestureAccessibility.inst != null
        camPill?.let {
            it.text = if (cam) "✓ مسموحة" else "✗ مطلوبة"
            it.background = roundBg(if (cam) Color.rgb(0, 150, 95) else Color.rgb(170, 50, 70), Color.TRANSPARENT, 16, 0)
        }
        accPill?.let {
            it.text = if (acc) "✓ مفعّلة" else "✗ غير مفعّلة"
            it.background = roundBg(if (acc) Color.rgb(0, 150, 95) else Color.rgb(170, 50, 70), Color.TRANSPARENT, 16, 0)
        }
    }

    // ---------- الإعداد ----------
    private fun showOnboarding() {
        bottom.visibility = View.GONE
        val h = (resources.displayMetrics.heightPixels * 0.8f).toInt()
        val r = dp(32).toFloat()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(18))
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Color.argb(247, 8, 12, 34)); setStroke(dp(2), Color.argb(140, 0, 229, 255))
            }
        }
        pageHost = FrameLayout(this)
        panel.addView(pageHost, LinearLayout.LayoutParams(-1, 0, 1f))
        dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        for (i in 0..2) dots.addView(View(this), LinearLayout.LayoutParams(dp(10), dp(10)).apply { setMargins(dp(5), dp(10), dp(5), dp(10)) })
        panel.addView(dots, LinearLayout.LayoutParams(-1, -2))
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        backBtn = bigBtn("◀ السابق", Color.rgb(30, 40, 80), Color.argb(120, 0, 229, 255)) { if (page > 0) showPage(page - 1) }
        nextBtn = bigBtn("التالي ▶", Color.rgb(0, 170, 100), Color.rgb(120, 255, 190)) {
            if (page < 2) showPage(page + 1) else finishOnboarding()
        }
        nav.addView(backBtn, LinearLayout.LayoutParams(0, dp(62), 1f).apply { marginEnd = dp(8) })
        nav.addView(nextBtn, LinearLayout.LayoutParams(0, dp(62), 2f))
        panel.addView(nav, LinearLayout.LayoutParams(-1, -2))
        root.addView(panel, FrameLayout.LayoutParams(-1, h, Gravity.BOTTOM))
        panel.translationY = h.toFloat()
        panel.animate().translationY(0f).setDuration(520).setInterpolator(OvershootInterpolator(0.9f)).start()
        showPage(0)
    }

    private fun showPage(i: Int) {
        page = i
        pageHost.removeAllViews()
        val v = when (i) { 0 -> page1(); 1 -> page2(); else -> page3() }
        pageHost.addView(ScrollView(this).apply { addView(v) }, FrameLayout.LayoutParams(-1, -1))
        v.alpha = 0f
        v.animate().alpha(1f).setDuration(280).start()
        for (k in 0..2) {
            dots.getChildAt(k).background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(if (k == i) cyan else Color.argb(80, 255, 255, 255))
            }
        }
        backBtn.visibility = if (i == 0) View.INVISIBLE else View.VISIBLE
        nextBtn.text = if (i == 2) "ادخل التطبيق ✓" else "التالي ▶"
        refreshStatus()
    }

    private fun feature(emoji: String, text: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundBg(Color.rgb(16, 26, 58), Color.argb(90, 0, 229, 255), 18)
        addView(tv(emoji, 26f, Color.WHITE))
        addView(tv(text, 17f, Color.WHITE).apply { setPadding(dp(12), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
    }

    private fun page1(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        addView(tv("👋", 56f, Color.WHITE, false, true))
        addView(tv("مرحبًا بك في HandVision", 24f, Color.WHITE, true, true), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
        addView(tv("حوّل يدك إلى مؤشر وأوامر تتحكم بها بهاتفك بدون لمس الشاشة.", 17f, Color.rgb(190, 210, 240), false, true),
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) })
        addView(feature("☝", "حرّك المؤشر بسبابتك"))
        addView(feature("🤏", "انقر واسحب بقرص إبهامك وسبابتك"))
        addView(feature("🔦", "شغّل الفلاش والصوت والتنقل بإشارة"))
    }

    private fun permRow(emoji: String, title: String, desc: String, btnText: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val pillV = tv("", 14f, Color.WHITE, true, true).apply { setPadding(dp(14), dp(7), dp(14), dp(7)) }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(tv("$emoji $title", 19f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(pillV)
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundBg(Color.rgb(16, 26, 58), Color.argb(90, 0, 229, 255), 20)
            addView(top)
            addView(tv(desc, 15f, Color.rgb(170, 200, 235)), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
            addView(bigBtn(btnText, Color.rgb(20, 90, 150), cyan) { onClick() }, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) })
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        return Pair(card, pillV)
    }

    private fun page2(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(tv("🔐 الأذونات", 24f, Color.WHITE, true, true), LinearLayout.LayoutParams(-1, -2))
        addView(tv("الصور تُعالَج على جهازك فقط ولا تُحفَظ ولا تُرسَل.", 15f, Color.rgb(190, 210, 240), false, true),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        val cam = permRow("📷", "الكاميرا", "لرؤية يدك وتتبّع حركتها.", "السماح بالكاميرا") {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        }
        val acc = permRow("♿", "خدمة إمكانية الوصول", "لتنفيذ النقر والتمرير والرجوع نيابةً عنك. اختر HandVision ثم شغّله.", "فتح الإعدادات") {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Throwable) {}
        }
        camPill = cam.second; accPill = acc.second
        addView(cam.first); addView(acc.first)
        addView(tv("يمكنك إكمال هذه الخطوات لاحقًا من داخل التطبيق.", 14f, Color.rgb(150, 175, 215), false, true),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
    }

    private fun gcell(name: String, action: String, ic: GestureIcon): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8), dp(12), dp(8), dp(12))
        background = roundBg(Color.rgb(16, 26, 58), Color.argb(90, 0, 229, 255), 20)
        addView(ic, LinearLayout.LayoutParams(dp(90), dp(90)))
        addView(tv(name, 16f, Color.WHITE, true, true))
        addView(tv(action, 14f, Color.rgb(120, 230, 255), false, true))
    }

    private fun page3(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(tv("🎓 أهم الإشارات", 24f, Color.WHITE, true, true), LinearLayout.LayoutParams(-1, -2))
        addView(tv("ستجد الدليل الكامل مع تجربة حيّة داخل التطبيق.", 15f, Color.rgb(190, 210, 240), false, true),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(8) })
        val r1 = LinearLayout(this@SplashActivity).apply { orientation = LinearLayout.HORIZONTAL }
        val r2 = LinearLayout(this@SplashActivity).apply { orientation = LinearLayout.HORIZONTAL }
        fun lp() = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }
        r1.addView(gcell("سبابة", "تحريك المؤشر", GestureIcon(this@SplashActivity, intArrayOf(0, 1, 0, 0, 0))), lp())
        r1.addView(gcell("قرص", "نقر وسحب", GestureIcon(this@SplashActivity, intArrayOf(0, 0, 1, 1, 1), true)), lp())
        r2.addView(gcell("كف مفتوح", "تمرير / الرئيسية", GestureIcon(this@SplashActivity, intArrayOf(1, 1, 1, 1, 1))), lp())
        r2.addView(gcell("قبضة", "رجوع", GestureIcon(this@SplashActivity, intArrayOf(0, 0, 0, 0, 0))), lp())
        addView(r1); addView(r2)
    }
}
