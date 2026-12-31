package zm.screenguide

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

// TapThere's one page (the owner, 29 and 30 Dec: live help as an app of its own; he agreed to both first screens). It shows one of: how to switch it on; one big button; the people who
// helped before; waiting for the helper; the helper is here. Live help itself is the same code as ScreenGuide's (GuideService, LiveLook, LiveShot, LiveVoice).
class HelpHome : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private var drawn = ""
    private var panel: Dialog? = null
    private var busy = false; private var note = ""
    private var turn = 0; private var wanted: String? = null            // 0.8: which asking this is (Stop ends it), and the way they chose before the link was there
    private var pics = true                                             // "My screen" or "Only words": seen on the page, with what it means, each time
    private var asked: (() -> Unit)? = null                             // what they wanted before it was switched on
    private var onScreen: ((Int, Intent?) -> Unit)? = null
    private var howAt = -1                                              // 0.10: the page of the tutorial (HowItWorks), or -1

    private val dark: Boolean get() = when (Profile.str(this, "theme", "auto")) {
        "light" -> false; "dark" -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    private val ink: Int get() = if (dark) 0xFFF2F5F4.toInt() else 0xFF1F1A14.toInt()
    private val mute: Int get() = if (dark) 0xFFB9C4C3.toInt() else 0xFF534C45.toInt()
    private val card: Int get() = if (dark) 0xD9141A20.toInt() else 0xE6FFFFFF.toInt()
    private val line: Int get() = if (dark) 0x26FFFFFF else 0x1F1F1A14
    private val amber: Int get() = if (dark) 0xFFF2A93B.toInt() else 0xFFE8951E.toInt()
    private val onAmber = 0xFF231500.toInt()
    private val say: Int get() = if (dark) 0xFFF2A93B.toInt() else 0xFF8A4A00.toInt()   // amber words, dark enough to read
    private val soft: Int get() = if (dark) 0x2EF2A93B else 0x24E08A12
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---- small parts ----
    private fun tv(t: String, size: Float, c: Int, bold: Boolean = false) = TextView(this).apply { text = t; textSize = size; setTextColor(c); if (bold) typeface = Typeface.DEFAULT_BOLD; setLineSpacing(0f, 1.12f) }
    private fun shape(c: Int, r: Int, edge: Int = 0, thick: Int = 1) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat(); if (edge != 0) setStroke(dp(thick), edge) }
    private fun press(d: Drawable, r: Int): Drawable = RippleDrawable(android.content.res.ColorStateList.valueOf(if (dark) 0x33FFFFFF else 0x22000000), d, shape(Color.WHITE, r))
    private fun lp(top: Int = 0, w: Int = MATCH, h: Int = WRAP) = LinearLayout.LayoutParams(w, h).apply { topMargin = dp(top) }
    private fun asButton(v: View, label: String? = null) = v.apply {
        isClickable = true; isFocusable = true; if (label != null) contentDescription = label
        accessibilityDelegate = object : View.AccessibilityDelegate() { override fun onInitializeAccessibilityNodeInfo(h: View, i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(h, i); i.className = "android.widget.Button" } }
    }
    private fun chip(icon: String, c: Int = say) = IconView(this, icon, c).apply { setPadding(dp(10), dp(10), dp(10), dp(10)); background = shape(soft, 14); layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(14) }; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    private fun row(icon: String, t: String, under: String? = null, c: Int = say, f: (() -> Unit)? = null): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(60); setPadding(dp(14), dp(9), dp(14), dp(9))
        addView(chip(icon, c))
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f); addView(tv(t, 16.5f, ink)); if (under != null) addView(tv(under, 14f, mute).apply { setPadding(0, dp(2), 0, 0) }) })
        if (f != null) { addView(IconView(context, "next", mute).apply { layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }); background = press(ColorDrawable(Color.TRANSPARENT), 24); asButton(this); setOnClickListener { f() } }
    }
    private fun plate(vararg r: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = shape(card, 24, line); clipToOutline = true; layoutParams = lp(12)
        r.forEachIndexed { i, v -> if (i > 0) addView(View(context).apply { setBackgroundColor(line) }, LinearLayout.LayoutParams(MATCH, maxOf(1, dp(1))).apply { leftMargin = dp(70) }); addView(v) }
    }
    private fun wide(t: String, bg: Int, fg: Int, top: Int = 14, f: () -> Unit) = tv(t, 18f, fg, true).apply {
        gravity = Gravity.CENTER; minHeight = dp(58); setPadding(dp(18), dp(10), dp(18), dp(10)); background = press(shape(bg, 29), 29); layoutParams = lp(top); asButton(this); setOnClickListener { f() }
    }
    private fun head(t: String, under: String, middle: Boolean = true) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; layoutParams = lp(14); val g = if (middle) Gravity.CENTER_HORIZONTAL else Gravity.START
        addView(tv(t, 28f, ink, true).apply { gravity = g; layoutParams = lp(); if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
        addView(tv(under, 16.5f, mute).apply { gravity = g; layoutParams = lp(9) })
    }
    private fun space(min: Int = 12) = View(this).apply { minimumHeight = dp(min); layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f) }

    // ---- the page ----
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Crash.install(this); Crash.sendPending(this); Guides.load(this)
        root = FrameLayout(this); setContentView(root)
        howAt = b?.getInt("how", -1) ?: if (HowItWorks.seen(this)) -1 else 0
        if (Build.VERSION.SDK_INT >= 36) onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { if (!howBack()) finish() }
        bars()
        root.setOnApplyWindowInsetsListener { v, ins ->
            if (Build.VERSION.SDK_INT >= 30) ins.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()).let { v.setPadding(it.left, it.top, it.right, it.bottom) }
            ins
        }
    }
    // The clock and the battery: dark on the light page, light on the dark one. Again when the page is in front: the theme's own choice came after the first time (a phone in light, the app in dark).
    @Suppress("DEPRECATION") private fun bars() {
        if (Build.VERSION.SDK_INT < 30) { window.statusBarColor = MenuLook.glass(0.5f, 0f, dark); window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR; return }
        window.setDecorFitsSystemWindows(false); window.statusBarColor = Color.TRANSPARENT; window.navigationBarColor = Color.TRANSPARENT
        val both = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.insetsController?.setSystemBarsAppearance(if (dark) 0 else both, both)
    }
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on) bars() }
    override fun onResume() { super.onResume(); Server.race(); drawn = ""; tick.run(); if (enabled()) asked?.let { asked = null; it() }; if (BuildConfig.SELF_UPDATE) updates() }
    override fun onPause() { super.onPause(); ui.removeCallbacks(tick) }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("how", howAt) }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { @Suppress("DEPRECATION") if (!howBack()) super.onBackPressed() }
    override fun onDestroy() { panel?.dismiss(); ui.removeCallbacksAndMessages(null); super.onDestroy() }
    private val tick = object : Runnable { override fun run() { val now = state(); if (now != drawn) build(now); ui.removeCallbacks(this); ui.postDelayed(this, 700) } }
    private fun enabled() = (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").contains("$packageName/")
    private fun people() = Helpers.all(this)
    private fun state(): String = listOf(when { Live.id != null -> if (Live.helper) "here" else "wait"; busy -> "wait"; howAt >= 0 -> "how"; !enabled() -> "off"; people().isEmpty() -> "first"; else -> "people" }, Live.pictures, pics, busy, note, tried(), agreed(), Helpers.choosing, wanted, flight(), SwitchOn.step(this), howAt).joinToString("/")
    private fun again() { drawn = ""; tick.run() }

    private fun build(s: String) {
        drawn = s; val which = s.substringBefore('/')
        root.background = Skin("glass", dark, resources.displayMetrics.density, FloatArray(8))
        if (which == "how") { how(); return }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(6), dp(18), dp(18)) }
        col.addView(top())
        when (which) { "off" -> off(col); "first" -> first(col); "people" -> helpers(col); "wait" -> waiting(col); else -> here(col) }
        val old = root.getChildAt(0) as? ScrollView; val at = if (old?.tag == which) old.scrollY else 0
        val sc = ScrollView(this).apply { isFillViewport = true; tag = which; isVerticalScrollBarEnabled = false; addView(col, FrameLayout.LayoutParams(MATCH, WRAP)) }
        // Not as wide as a tablet: the page stays in the middle
        val most = dp(560); val w = resources.displayMetrics.widthPixels
        root.removeAllViews(); root.addView(sc, FrameLayout.LayoutParams(if (w > most) most else MATCH, MATCH, Gravity.CENTER_HORIZONTAL))
        if (at > 0 && note.isEmpty()) sc.post { sc.scrollTo(0, at) }   // something to read: from the top
    }
    // 0. How it works: one picture and one thing to know on each page. The button stays at the bottom, also with large letters.
    private fun how() {
        val page = HowItWorks.PAGES[howAt]; val last = howAt == HowItWorks.PAGES.lastIndex; val m = resources.displayMetrics
        val all = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(6), dp(18), dp(18)) }
        all.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; layoutParams = lp(0, MATCH, dp(56))
            addView(RingMark(context, amber), LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(12) })
            addView(tv(App.name, 21f, ink, true).apply { layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f) })
            if (!last) addView(tv("Skip", 16f, mute, true).apply { gravity = Gravity.CENTER; minWidth = dp(64); minHeight = dp(48); background = press(ColorDrawable(Color.TRANSPARENT), 24); asButton(this); setOnClickListener { howDone() } })
        })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // The drawing takes the room the words leave. The hand on their own phone, and the shield at the corner of the other one, stay where they belong at every size.
        val sign = when (howAt) {
            1 -> IconView(this, "hand", ink)
            2 -> IconView(this, "shield", onAmber).apply { val r = dp(9); setPadding(r, r, r, r); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(amber) } }
            else -> null
        }?.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        col.addView(HowBox(this, HowArt(this, howAt, dark, amber, ink, mute), sign, if (howAt == 1) 68f else 48f, 46f, if (howAt == 1) 48f else 62f), LinearLayout.LayoutParams(MATCH, dp(112), 1f))
        col.addView(tv(page.title, 26f, ink, true).apply { gravity = Gravity.CENTER_HORIZONTAL; layoutParams = lp(18); if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
        if (page.under.isNotEmpty()) col.addView(tv(page.under, 17f, mute).apply { gravity = Gravity.CENTER_HORIZONTAL; layoutParams = lp(10) })
        if (page.rows.isNotEmpty()) col.addView(plate(*page.rows.map { (i, t) -> row(i, t) }.toTypedArray()))
        all.addView(ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(col, FrameLayout.LayoutParams(MATCH, WRAP)) }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        all.addView(LinearLayout(this).apply {   // where they are: the long one
            gravity = Gravity.CENTER; layoutParams = lp(12); contentDescription = "Page ${howAt + 1} of ${HowItWorks.PAGES.size}"
            for (i in HowItWorks.PAGES.indices) addView(View(context).apply { background = shape(if (i == howAt) amber else line, 4) }, LinearLayout.LayoutParams(dp(if (i == howAt) 24 else 8), dp(8)).apply { leftMargin = dp(4); rightMargin = dp(4) })
        })
        all.addView(wide(if (last) "Start" else "Next", amber, onAmber) { if (last) howDone() else { howAt++; again() } })
        val most = dp(560); root.removeAllViews(); root.addView(all, FrameLayout.LayoutParams(if (m.widthPixels > most) most else MATCH, MATCH, Gravity.CENTER_HORIZONTAL))
    }
    private fun howDone() { HowItWorks.done(this); howAt = -1; again() }
    // The phone's own back: the page before; from the first one out, or to where they came from
    private fun howBack(): Boolean { if (howAt < 0 || Live.id != null || busy) return false; if (howAt == 0 && !HowItWorks.seen(this)) return false; howAt--; again(); return true }
    private fun top() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; layoutParams = lp(0, MATCH, dp(56))
        addView(RingMark(context, amber), LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(12) })
        addView(tv(App.name, 21f, ink, true).apply { layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f) })
        addView(asButton(IconView(context, "dots", ink).apply { setPadding(dp(12), dp(12), dp(12), dp(12)); background = press(shape(card, 16, line), 16) }, "Menu").apply { setOnClickListener { menu() } }, LinearLayout.LayoutParams(dp(48), dp(48)))
    }
    // What the helper will see, and what that means, before anything starts
    private fun choice() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; layoutParams = lp()
        addView(tv("Your helper will see", 15f, mute).apply { gravity = Gravity.CENTER; layoutParams = lp() })
        addView(LinearLayout(context).apply {
            background = shape(card, 20, line); setPadding(dp(5), dp(5), dp(5), dp(5)); layoutParams = lp(8)
            fun half(icon: String, t: String, on: Boolean, f: () -> Unit) = LinearLayout(context).apply {
                gravity = Gravity.CENTER; minimumHeight = dp(50); layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f); background = press(if (on) shape(soft, 15, amber, 2) else shape(Color.TRANSPARENT, 15), 15); isSelected = on
                addView(IconView(context, icon, if (on) say else mute).apply { layoutParams = LinearLayout.LayoutParams(dp(21), dp(21)).apply { rightMargin = dp(8) }; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
                addView(tv(t, 16f, if (on) say else mute, true)); asButton(this, t + if (on) ", chosen" else ""); setOnClickListener { f() }
            }
            addView(half("phone", "My screen", pics) { pics = true; again() }); addView(half("chat", "Only words", !pics) { pics = false; again() })
        })
        addView(tv(if (pics) "Pictures of your screen, also of photos and messages you open." + (if (ScreenShare.needed()) " " + LiveShot.ASK_FIRST else "") else "No pictures, only the words on your screen. Uses almost no data.", 14.5f, mute).apply { gravity = Gravity.CENTER; layoutParams = lp(8) })
    }
    // What is going on, or went wrong: near the button they tapped, never below the edge of the page
    private fun told(col: LinearLayout) { if (note.isNotEmpty()) col.addView(tv(note, 16f, say, true).apply { gravity = Gravity.CENTER; setPadding(dp(14), dp(10), dp(14), dp(10)); background = shape(card, 18, line); layoutParams = lp(12); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }) }
    private fun safe() = plate(row("shield", "They never see bank, PIN or password screens"), row("lock", "They can never tap or type for you"))

    // 1. Not switched on yet
    private fun tried() = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("tried_a11y", false)
    private fun agreed() = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("a11y_ok", false)
    private fun off(col: LinearLayout) {
        if (agreed() && SwitchOn.locked(this)) { unlock(col); return }
        col.addView(head(if (agreed()) "Switch ${App.name} on" else "One step before you start", "${App.name} uses Android\u2019s Accessibility service. It reads the words on your screen while someone is helping you, and sends them to that helper.", false))
        if (!tried()) col.addView(plate(row("hand", "A ring shows you where to tap", "It never taps or types for you"), row("shield", "Never bank, PIN or password screens"), row("lock", "When nobody is helping you, nothing is sent")))
        if (tried()) col.addView(plate(row("ringed", path()), row("gear", "Is the switch grey?", "Open App info, tap the three dots at the top, then tap Allow restricted settings.") { appInfo() }))
        col.addView(space())
        col.addView(wide(if (agreed()) "Open the switch" else "I agree, switch it on", amber, onAmber) { getSharedPreferences("sg", MODE_PRIVATE).edit().putBoolean("a11y_ok", true).putBoolean("tried_a11y", true).apply(); if (SwitchOn.locked(this)) go(0) else settings() })
        col.addView(privacy())
    }
    private fun privacy() = tv("Privacy policy", 16f, say, true).apply { gravity = Gravity.CENTER; minHeight = dp(48); layoutParams = lp(4); asButton(this); setOnClickListener { web(Server.privacyUrl) } }
    private fun appInfo() = try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
    private fun appList() = try { startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)); true } catch (_: Exception) { false }
    // 0.6: Android has locked the switch (SwitchOn): one step at a time, and the button always opens the right place
    private fun unlock(col: LinearLayout) {
        val now = SwitchOn.step(this)
        col.addView(head("Switch ${App.name} on", SwitchOn.WHY, false))
        col.addView(plate(*SwitchOn.STEPS.mapIndexed { i, s -> LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); setPadding(dp(14), dp(9), dp(14), dp(9))
            val round = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (i == now) amber else soft) }; val at = LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(14) }
            addView(if (i < now) IconView(context, "check", say).apply { setPadding(dp(8), dp(8), dp(8), dp(8)); background = round; contentDescription = "Done" } else tv("${i + 1}", 17f, if (i == now) onAmber else say, true).apply { gravity = Gravity.CENTER; background = round }, at)
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f); addView(tv(s.name, 16.5f, if (i == now) ink else mute, i == now)); if (i == now) addView(tv(s.how, 15f, ink).apply { setPadding(0, dp(3), 0, 0) }) })
            background = press(ColorDrawable(Color.TRANSPARENT), 24); asButton(this); setOnClickListener { go(i) }
        } }.toTypedArray()))
        col.addView(space()); col.addView(wide(SwitchOn.STEPS[now].button, amber, onAmber) { go(now) }); col.addView(privacy())
    }
    private fun go(step: Int) {
        SwitchOn.at(this, SwitchOn.after(step)); SwitchOn.asked(this)
        if (step == 1) { if (!SwitchOn.byList(Build.MANUFACTURER) || !appList()) appInfo() } else try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
        Toast.makeText(this, SwitchOn.STEPS[step].toast, Toast.LENGTH_LONG).show()
    }
    private fun path(): String {
        val m = Build.MANUFACTURER.lowercase(); val brand = Build.MANUFACTURER.trim().lowercase().replaceFirstChar { it.uppercase() }
        val list = when { m.contains("samsung") -> "Installed apps"; m.contains("huawei") || m.contains("honor") -> "Downloaded services"; else -> "Downloaded apps" }
        return "On your $brand: look for ${App.name} under $list. Turn on the switch, then tap Allow."
    }
    private fun settings() {
        var direct = false; SwitchOn.asked(this)
        if (Build.VERSION.SDK_INT >= 33) try { startActivity(Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(this, GuideService::class.java).flattenToString())); direct = true } catch (_: Exception) {}
        if (!direct) try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
        Toast.makeText(this, if (direct) "Turn on the switch, then tap Allow." else "Find ${App.name}, turn it on, then tap Allow.", Toast.LENGTH_LONG).show()
    }

    // 2. Nobody has helped yet: one big button
    private fun first(col: LinearLayout) {
        col.addView(head("Need help with your phone?", "Someone you trust sees your screen and shows you where to tap."))
        col.addView(space())
        val m = resources.displayMetrics; val size = minOf(dp(208), m.widthPixels * 56 / 100, m.heightPixels * 32 / 100)
        col.addView(FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(size + dp(44), size + dp(44)).apply { gravity = Gravity.CENTER_HORIZONTAL }
            addView(Pulse(context, amber, 1), FrameLayout.LayoutParams(MATCH, MATCH))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = press(GradientDrawable().apply { this.shape = GradientDrawable.OVAL; setColor(if (busy) soft else amber) }, 400)
                addView(IconView(context, "hand", if (busy) say else onAmber).apply { layoutParams = LinearLayout.LayoutParams(size * 28 / 100, size * 28 / 100); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
                addView(tv(if (busy) "One moment\u2026" else "Get help", if (busy) 17f else 24f, if (busy) say else onAmber, true).apply { gravity = Gravity.CENTER; setPadding(dp(6), dp(4), dp(6), 0) })
                asButton(this, "Get help"); setOnClickListener { who() }
            }, FrameLayout.LayoutParams(size - dp(40), size - dp(40), Gravity.CENTER))
        })
        told(col); col.addView(space()); col.addView(choice())
    }

    // 3. The people who helped before
    private val tints = intArrayOf(0xFF2F6FB3.toInt(), 0xFF7A4FB0.toInt(), 0xFF1F7F57.toInt(), 0xFFB0483C.toInt(), 0xFF8A6A12.toInt(), 0xFF3C6E7A.toInt())
    private fun face(o: Helpers.One, size: Int) = tv(Helpers.letter(o.name), size * 0.42f, Color.WHITE, true).apply { gravity = Gravity.CENTER; setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size * 0.42f)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(tints[Math.floorMod(o.number.filter { it.isDigit() }.takeLast(4).toIntOrNull() ?: 0, tints.size)]) }; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    private fun helpers(col: LinearLayout) {
        col.addView(head("Who can help you now?", "Tap Ask. They get a link, and show you where to tap.", false)); told(col)
        val now = System.currentTimeMillis()
        for (o in people()) col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(78); setPadding(dp(13), dp(11), dp(13), dp(11)); background = press(shape(card, 24, line), 24); layoutParams = lp(11)
            addView(face(o, 52), LinearLayout.LayoutParams(dp(52), dp(52)).apply { rightMargin = dp(13) })
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f); addView(tv(o.name, 18f, ink, true).apply { maxLines = 2 }); Helpers.line(o, Helpers.days(o.at, now)).let { if (it.isNotEmpty()) addView(tv(it, 14f, mute)) } })
            addView(tv("Ask", 16f, onAmber, true).apply { gravity = Gravity.CENTER; minHeight = dp(48); minWidth = dp(72); background = press(shape(amber, 24), 24); asButton(this, "Ask ${o.name}"); setOnClickListener { ask(o) } }, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(10) })
            asButton(this); setOnClickListener { person(o) }
        })
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(74); setPadding(dp(13), dp(10), dp(13), dp(10)); layoutParams = lp(11)
            background = press(GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dp(24).toFloat(); setStroke(dp(2), if (dark) 0x40FFFFFF else 0x401F1A14, dp(7).toFloat(), dp(6).toFloat()) }, 24)
            addView(IconView(context, "plus", say).apply { setPadding(dp(14), dp(14), dp(14), dp(14)); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(soft) }; layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { rightMargin = dp(13) } })
            addView(tv("Someone else", 17f, ink, true)); asButton(this, "Someone else"); setOnClickListener { who() }
        })
        col.addView(space()); col.addView(choice().apply { layoutParams = lp(14) })
    }
    private fun person(o: Helpers.One) = sheet(o.name) { d, col ->
        col.addView(plate(row("hand", "Ask ${Helpers.short(o.name)} to help") { d.dismiss(); ask(o) }, row("trash", "Take ${Helpers.short(o.name)} off this list", "Only here. Your contacts do not change.") { d.dismiss(); Helpers.keep(this, Helpers.without(people(), o.number)); again() }))
    }

    // 4. The link is on its way
    private fun askedOne(): Helpers.One? = Helpers.now.takeIf { it.isNotEmpty() }?.let { n -> people().firstOrNull { Helpers.same(it.number, n) } }
    private fun waiting(col: LinearLayout) {
        val o = askedOne(); val name = o?.let { Helpers.short(it.name) }
        // 0.8: first they say how it goes. The page is there at once; the link is made while they choose.
        if (Helpers.choosing) {
            col.addView(head("How do you want to send the link?", "${name ?: "Your helper"} gets it. Nothing is shown until ${name ?: "they"} ${if (name == null) "open" else "opens"} it."))
            col.addView(space()); col.addView(ways(o)); col.addView(stop()); return
        }
        col.addView(head("Waiting for ${name ?: "your helper"}", "Did you send the link? Nothing is shown until ${name ?: "your helper"} opens it."))
        col.addView(space())
        col.addView(FrameLayout(this).apply {
            val s = minOf(dp(210), resources.displayMetrics.heightPixels * 30 / 100); layoutParams = LinearLayout.LayoutParams(s, s).apply { gravity = Gravity.CENTER_HORIZONTAL }
            addView(Pulse(context, amber, 3), FrameLayout.LayoutParams(MATCH, MATCH)); val f = minOf(dp(80), s * 58 / 100)
            addView(if (o != null) face(o, (f / resources.displayMetrics.density).toInt()) else IconView(context, "people", onAmber).apply { setPadding(f / 4, f / 4, f / 4, f / 4); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(amber) } }, FrameLayout.LayoutParams(f, f, Gravity.CENTER))
        })
        col.addView(space()); col.addView(plate(row("share", "Send it again, or another way") { Helpers.choosing = true; again() })); col.addView(stop())
    }
    // Every way there is, always in the same places. under: what helps them to choose.
    private fun ways(o: Helpers.One?): View {
        fun one(way: String, icon: String, t: String, under: String? = null) = row(icon, t, if (wanted == way) "One moment\u2026" else under ?: if (o != null && o.last == way) "Last time" else null) { pick(way) }
        val l = ArrayList<View>()
        if (chats().isNotEmpty()) l.add(one(Helpers.WHATSAPP, "chat", "WhatsApp"))
        l.add(one(Helpers.SMS, "phone", "SMS", if (flight()) "Flight mode: it may not go" else null))
        l.add(one(Helpers.APP, "share", "Another app", if (o?.last == Helpers.APP) null else "Bluetooth, email and more"))
        l.add(one(Helpers.COPY, "copy", "Copy the link"))
        return plate(*l.toTypedArray())
    }
    private fun flight() = Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    // 5. They are here
    private fun here(col: LinearLayout) {
        val name = askedOne()?.let { Helpers.short(it.name) } ?: "Your helper"
        col.addView(head("$name is here", if (Live.pictures) "They see your screen. Now open the app you need help with. A ring shows you where to tap." else "They see the words on your screen. Now open the app you need help with. A ring shows you where to tap."))
        col.addView(wide("Go to my home screen", amber, onAmber, 20) { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
        val rows = arrayListOf(row("mic", LiveVoice.BY_VOICE) { startActivity(Intent(this, AnswerActivity::class.java)) }, row("keys", LiveVoice.BY_HAND) { startActivity(Intent(this, AnswerActivity::class.java).putExtra(AnswerActivity.TYPE, true)) })
        if (Live.pictures) rows.add(row("eyeoff", "Show only the words") { Live.pictures = false; ScreenShare.stop(); Toast.makeText(this, LiveShot.ONLY_WORDS, Toast.LENGTH_LONG).show(); again() })
        col.addView(plate(*rows.toTypedArray())); col.addView(stop()); col.addView(safe())
    }
    private fun stop() = wide("Stop", 0xFF8A3B05.toInt(), Color.WHITE) {
        val lid = Live.id; val key = Live.key; val iid = Server.installId(this)
        if (lid != null) Thread { Server.liveEnd(lid, key, iid) }.start()
        turn++; busy = false; wanted = null; Live.stop(); Helpers.now = ""; Helpers.choosing = false; again()
    }

    // ---- asking somebody ----
    private fun who() {
        if (busy) return
        note = ""
        sheet("Who should help you?") { d, col ->
            col.addView(plate(row("person", "Choose from my contacts", "Only the person you tap is given to ${App.name}. The name and number stay on this phone.") { d.dismiss()
                try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), PICK) } catch (_: Exception) { ask(null) } },
                row("share", "Without a contact", "You choose the person in WhatsApp or another app") { d.dismiss(); ask(null) }))
        }
    }
    private fun ask(o: Helpers.One?, agreed: Pair<Int, Intent>? = null) {
        if (busy) return
        if (!enabled()) { asked = { ask(o) }; again(); return }
        val show = pics
        if (show && ScreenShare.needed() && agreed == null) {   // older phones: Android asks first
            onScreen = { code, data -> if (code == RESULT_OK && data != null) ask(o, code to data) else { note = LiveShot.SAID_NO; again() } }
            try { @Suppress("DEPRECATION") startActivityForResult(ScreenShare.ask(this), SCREEN) } catch (_: Exception) { onScreen = null; note = LiveShot.NO_PICTURES; again() }
            return
        }
        busy = true; note = ""; wanted = null; Helpers.now = o?.number ?: ""; Helpers.choosing = true; val my = ++turn; again()
        Thread {
            Server.race(); val iid = Server.installId(this); val r = Server.liveStart(iid)
            runOnUiThread {
                if (my != turn) { if (r.ok) Thread { Server.liveEnd(r.id, r.key, iid) }.start(); return@runOnUiThread }   // they tapped Stop before it was made
                busy = false; note = if (r.ok) "" else r.message
                if (r.ok) {
                    Guides.active = null; Teach.on = false; Live.start(r.id, r.key, r.url, show); Live.ringThere = r.ring; Live.sameThere = r.same; Live.sending = System.currentTimeMillis()
                    if (agreed != null) try { ScreenShare.start(this, agreed.first, agreed.second) } catch (_: Exception) { Live.pictures = false }
                    Stats.inc(this, "live_started"); if (show) Stats.inc(this, "live_pictures")
                    if (!isFinishing) wanted?.let { send(it) }
                } else { Helpers.choosing = false; Helpers.now = "" }
                wanted = null
                if (!isFinishing && !isDestroyed) again()
            }
        }.start()
    }
    // They chose. The link may still be on its way (two seconds): then it goes as soon as it is here.
    private fun pick(way: String) { if (Live.id != null) send(way) else if (busy) { wanted = way; again() } }
    private fun whole(o: Helpers.One): String? { val tm = getSystemService(TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
        return Helpers.whole(o.number, tm?.simCountryIso?.ifEmpty { null } ?: tm?.networkCountryIso?.ifEmpty { null } ?: "zm") }
    private fun chats() = listOf("com.whatsapp", "com.whatsapp.w4b").filter { asIfWhatsApp || packageManager.getLaunchIntentForPackage(it) != null }
    // To this person, the way they chose; without a person, or when their country is not known, they choose the person there. They always tap Send themselves.
    private fun send(way: String) {
        val o = askedOne(); val text = Live.message(); Live.sending = System.currentTimeMillis(); Helpers.choosing = false
        if (o != null) Helpers.keep(this, Helpers.by(people(), o.number, way))
        fun go(i: Intent) = try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
        fun plain() = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        when (way) {
            Helpers.COPY -> { copy(); again(); return }
            Helpers.WHATSAPP -> { val n = o?.let { whole(it) }
                for (p in chats()) if (go((if (n != null) Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n?text=" + Uri.encode(text))) else plain()).setPackage(p))) return }
            Helpers.SMS -> if (go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(o?.number ?: ""))).putExtra("sms_body", Live.sms()))) return
        }
        if (!go(Intent.createChooser(plain(), "Send the link with"))) copy()
    }
    private fun copy() { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("link", Live.url)); Toast.makeText(this, "The link is copied. Paste it to your helper.", Toast.LENGTH_LONG).show() }
    @Deprecated("Deprecated in Java") override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, result, data)
        if (code == SCREEN) { val f = onScreen; onScreen = null; f?.invoke(result, data); return }
        if (code != PICK || result != RESULT_OK) return
        val got = try { contentResolver.query(data?.data ?: return, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { if (it.moveToFirst()) (it.getString(0) ?: "") to (it.getString(1) ?: "") else null } } catch (_: Exception) { null }
        if (got == null || got.second.count { it.isDigit() } < 6) { note = "That person has no number I can use. Send the link another way."; again(); return }
        val l = Helpers.with(people(), got.first.ifEmpty { got.second }, got.second); Helpers.keep(this, l); ask(l[0])
    }

    // ---- a new version (0.11, only in test versions: HelpUpdate) ----
    private var allowing: HelpUpdate.New? = null   // they went to "Allow from this source" for this one
    private fun sg() = getSharedPreferences("sg", MODE_PRIVATE)
    // Never while somebody helps, before the tutorial is read, or while the switch is off: an update would not open the lock, and the three steps are only shown for a version from a file
    private fun quiet() = enabled() && howAt < 0 && Live.id == null && !busy
    private fun mayInstall() = Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()
    private fun updates() {
        if (!quiet()) return
        sg().getString("update_failed", null)?.let { why -> sg().edit().remove("update_failed").apply(); allowing = null; tell("The update", why); return }   // Android's answer to the last try, said once
        allowing?.let { n -> allowing = null; if (mayInstall()) { update(n); return } }
        val now = System.currentTimeMillis(); if (!HelpUpdate.due(sg().getLong("update_checked", 0L), now) || Server.standIn != null && HelpUpdate.standIn == null) return
        sg().edit().putLong("update_checked", now).apply(); look(false)
    }
    // told: they asked, so they get an answer either way. Else a new version is shown by itself, once.
    private fun look(told: Boolean) = Thread {
        val (ok, n) = HelpUpdate.check(BuildConfig.VERSION_NAME)
        runOnUiThread {
            if (isFinishing || isDestroyed || !quiet()) return@runOnUiThread
            if (n != null && (told || sg().getString("update_offered", "") != n.found.version && panel?.isShowing != true)) { sg().edit().putString("update_offered", n.found.version).apply(); offer(n) }
            else if (told) tell(App.name, if (ok) HelpUpdate.NEWEST else HelpUpdate.NO_CHECK)
        }
    }.start()
    private fun tell(t: String, words: String) = sheet(t) { d, col -> col.addView(tv(words, 17f, ink).apply { setPadding(dp(4), dp(10), dp(4), dp(4)) }); col.addView(wide("OK", amber, onAmber) { d.dismiss() }) }
    private fun offer(n: HelpUpdate.New) = sheet(HelpUpdate.ready(n)) { d, col ->
        if (n.what.isNotEmpty()) col.addView(tv(n.what, 17f, ink).apply { setPadding(dp(4), dp(10), dp(4), 0) })
        col.addView(tv(HelpUpdate.size(n), 15.5f, mute).apply { setPadding(dp(4), dp(8), dp(4), dp(2)) })
        col.addView(wide("Update", amber, onAmber) { d.dismiss(); update(n) }); col.addView(wide("Later", soft, ink, 10) { d.dismiss() })
    }
    private fun update(n: HelpUpdate.New) {
        if (!mayInstall()) { sheet("One thing first") { d, col ->
            col.addView(tv(HelpUpdate.ALLOW, 17f, ink).apply { setPadding(dp(4), dp(10), dp(4), dp(2)) })
            col.addView(wide("Open the page", amber, onAmber) { d.dismiss(); allowing = n; try { if (Build.VERSION.SDK_INT >= 26) startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (_: Exception) { allowing = null } })
        }; return }
        val how = tv("Downloading\u2026", 17f, ink).apply { setPadding(dp(4), dp(10), dp(4), dp(10)); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        sheet("Updating ${App.name}") { d, col -> d.setCancelable(false); col.addView(how) }; val shown = panel
        Thread {
            val apk = if (HelpUpdate.noFile) null else Updater.download(this, n.found) { p -> runOnUiThread { how.text = "Downloading\u2026 $p%" } }
            if (apk != null) SwitchOn.asked(this)   // the service starts again with the new version, and brings this page back
            val going = apk != null && Updater.install(this, apk)
            runOnUiThread { if (isFinishing || isDestroyed) return@runOnUiThread; shown?.dismiss()
                if (going) Toast.makeText(this, "Updating\u2026 ${App.name} opens again by itself.", Toast.LENGTH_LONG).show() else tell("The update", if (apk == null) Updater.NO_DOWNLOAD else Updater.failed(-1)) }
        }.start()
    }

    // ---- the menu ----
    private fun menu() = sheet("Menu") { d, col ->
        val look = Profile.str(this, "theme", "auto")
        col.addView(plate(row("learn", "How ${App.name} works") { d.dismiss(); howAt = 0; again() }))
        col.addView(plate(row("palette", "Look", when (look) { "light" -> "Light"; "dark" -> "Dark"; else -> "Like my phone" }) { d.dismiss(); pick("Look", listOf("auto" to "Like my phone", "light" to "Light", "dark" to "Dark"), look) { Profile.set(this, "theme", it); recreate() } },
            row("speaker", "Language of the voice", mapOf("ny" to "Nyanja", "bem" to "Bemba")[Guides.lang] ?: "English") { d.dismiss(); pick("Language of the voice", listOf("en" to "English", "ny" to "Nyanja", "bem" to "Bemba"), Guides.lang) { Guides.setLang(this, it) } }))
        col.addView(plate(row("gear", "Switch ${App.name} on or off", if (enabled()) "It is on" else "It is off") { d.dismiss(); settings() }, row("shield", "Privacy policy") { d.dismiss(); web(Server.privacyUrl) }))
        if (BuildConfig.SELF_UPDATE && enabled()) col.addView(plate(row("refresh", "Check for updates", "You have ${BuildConfig.VERSION_NAME}") { d.dismiss(); look(true) }))
        col.addView(tv("${App.name} ${BuildConfig.VERSION_NAME}. No ads. Your helper only needs the link, not this app.", 14f, mute).apply { layoutParams = lp(12); gravity = Gravity.CENTER })
    }
    private fun pick(t: String, all: List<Pair<String, String>>, now: String, f: (String) -> Unit) = sheet(t) { d, col ->
        col.addView(plate(*all.map { (k, n) -> row(if (k == now) "check" else "ringed", n, if (k == now) "Chosen" else null) { d.dismiss(); f(k) } }.toTypedArray()))
    }
    private fun web(u: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (_: Exception) {} }
    private fun sheet(t: String, fill: (Dialog, LinearLayout) -> Unit) {
        panel?.dismiss()
        val d = Dialog(this, android.R.style.Theme_Material_NoActionBar); panel = d
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(20)) }
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(tv(t, 21f, ink, true).apply { layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f); setPadding(dp(4), 0, dp(8), 0) })
            addView(asButton(IconView(context, "close", ink).apply { setPadding(dp(13), dp(13), dp(13), dp(13)); background = press(shape(card, 16, line), 16) }, "Close").apply { setOnClickListener { d.dismiss() } }, LinearLayout.LayoutParams(dp(48), dp(48)))
        })
        fill(d, col)
        val r = dp(28).toFloat()
        val sc = MaxScroll(this, resources.displayMetrics.heightPixels * 88 / 100).apply { addView(col); background = Skin("glass", dark, resources.displayMetrics.density, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)); isVerticalScrollBarEnabled = false }
        d.setContentView(FrameLayout(this).apply { addView(sc, FrameLayout.LayoutParams(MATCH, WRAP)) })
        d.window?.apply { setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setLayout(minOf(resources.displayMetrics.widthPixels, dp(560)), WRAP); setGravity(Gravity.BOTTOM); addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND); setDimAmount(0.55f); setWindowAnimations(android.R.style.Animation_InputMethod) }
        d.setCanceledOnTouchOutside(true); d.show()
    }

    companion object {
        private const val PICK = 21; private const val SCREEN = 12
        @Volatile internal var asIfWhatsApp = false   // for TapThereTest: GitHub's phone has no WhatsApp. Always false in the app.
    }
}

// The app's sign: the ring the helper points with
class RingMark(c: Context, private val color: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = this@RingMark.color }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height).toFloat(); p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.14f; cv.drawCircle(width / 2f, height / 2f, s * 0.43f, p)
        p.style = Paint.Style.FILL; cv.drawCircle(width / 2f, height / 2f, s * 0.15f, p)
    }
}
// Rings that go out slowly from the middle. rings 1: one strong ring with a soft edge, for the big button. Still when the phone's animations are off.
class Pulse(c: Context, private val color: Int, private val rings: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var t = 0f
    private val run = ValueAnimator.ofFloat(0f, 1f).apply { duration = 2600; repeatCount = ValueAnimator.INFINITE; interpolator = android.view.animation.LinearInterpolator(); addUpdateListener { t = it.animatedValue as Float; invalidate() } }
    private val moves = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (moves) run.start() }
    override fun onDetachedFromWindow() { run.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(cv: Canvas) {
        val x = width / 2f; val y = height / 2f; val most = minOf(width, height) / 2f; val d = resources.displayMetrics.density; p.color = color
        if (rings == 1) {
            val b = (1f - Math.cos(t * 2 * Math.PI).toFloat()) / 2f
            p.strokeWidth = 11f * d; p.alpha = 38 + (30 * b).toInt(); cv.drawCircle(x, y, most - 7f * d, p)
            p.strokeWidth = 9f * d; p.alpha = 255; cv.drawCircle(x, y, most - 17f * d, p)
            return
        }
        val from = 48f * d
        for (i in 0 until rings) { val k = ((i + (if (moves) t else 0.4f)) / rings) % 1f; p.strokeWidth = (5f - 3.4f * k) * d; p.alpha = (255 * (1f - k) * minOf(1f, k * 6f + 0.35f)).toInt().coerceIn(0, 255); cv.drawCircle(x, y, from + (most - from - 3f * d) * k, p) }
    }
}
