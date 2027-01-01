package zm.screenguide

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.os.Build
import android.view.Display
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import android.media.MediaPlayer
import android.net.wifi.WifiManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

// A scrolling box that grows with its text, up to a limit (a long reading stays inside the card).
class MaxScroll(c: Context, private val max: Int) : ScrollView(c) {
    override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST))
}

// A finger that slides upward, showing the swipe the person has to make (on the home screen and the app list).
// A floating piece that one finger can drag anywhere; a short tap still presses the button under the finger (or runs
// onTap on the piece itself). Asked for after the buttons and cards covered YouTube's editor tools.
class DragLayout(c: Context, private val onDrag: (Int, Int) -> Unit, private val onDrop: () -> Unit, private val onTap: (() -> Unit)? = null) : LinearLayout(c) {
    var onOutside: (() -> Unit)? = null   // v0.165: the screen was touched somewhere else (Android does not say where)
    companion object { @Volatile var lastDown = 0L }   // when one of our own boxes was touched
    private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop
    private var sx = 0f; private var sy = 0f; private var lx = 0f; private var ly = 0f; private var dragging = false
    private fun moved(e: android.view.MotionEvent) = Math.abs(e.rawX - sx) > slop || Math.abs(e.rawY - sy) > slop
    override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) lastDown = System.currentTimeMillis()
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; lx = sx; ly = sy; dragging = false }
            android.view.MotionEvent.ACTION_MOVE -> if (!dragging && moved(e)) { dragging = true; lx = e.rawX; ly = e.rawY }
        }
        return dragging
    }
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) { onOutside?.invoke(); return false }
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; lx = sx; ly = sy; dragging = false }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!dragging && moved(e)) dragging = true
                if (dragging) { onDrag((e.rawX - lx).toInt(), (e.rawY - ly).toInt()); lx = e.rawX; ly = e.rawY }
            }
            android.view.MotionEvent.ACTION_UP -> { if (dragging) onDrop() else onTap?.invoke(); dragging = false }
            android.view.MotionEvent.ACTION_CANCEL -> { if (dragging) onDrop(); dragging = false }
        }
        return true
    }
}

// down = true: the finger moves from the top edge downwards, to show how to pull down the panel with the torch.
class SwipeView(c: Context, private val down: Boolean = false) : View(c) {
    private val still = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; color = 0xFFFFA45B.toInt(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val trail = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = 0xFFFFA45B.toInt() }
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1500; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!still) anim.start() else t = 0.6f }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        if (down) { c.save(); c.scale(1f, -1f, width / 2f, height / 2f) }
        draw1(c)
        if (down) c.restore()
    }
    private fun draw1(c: Canvas) {
        val cx = width / 2f
        val bottom = height - 40f; val top = 100f
        val move = minOf(1f, t / 0.75f)
        val y = bottom - (bottom - top) * (1f - (1f - move) * (1f - move))   // starts quick, slows at the top
        val a = if (t < 0.85f) 1f else (1f - t) / 0.15f                      // fully visible, then a short fade
        // a short dotted trail behind the finger
        trail.style = Paint.Style.FILL
        for (k in 1..3) {
            val ty = y + 30f + k * 34f
            if (ty < bottom + 10f) { trail.alpha = ((200 - k * 55) * a).toInt(); c.drawCircle(cx, ty, 9f - k * 2f, trail) }
        }
        fill.alpha = (255 * a).toInt(); edge.alpha = (255 * a).toInt()
        c.drawCircle(cx, y, 30f, fill); c.drawCircle(cx, y, 30f, edge)
        // the arrow head above the finger
        val p = Path().apply { moveTo(cx, y - 86f); lineTo(cx - 36f, y - 46f); lineTo(cx + 36f, y - 46f); close() }
        c.drawPath(p, fill); c.drawPath(p, edge)
    }
}

class GuideService : AccessibilityService(), TextToSpeech.OnInitListener {
    private var wm: WindowManager? = null
    private var ring: RingView? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var spokenFor = -1
    private var mp: MediaPlayer? = null
    private var label: TextView? = null
    private var holdUntil = 0L
    private var findPkg: String? = null
    private var lastGuide: Guide? = null
    private val handler = Handler(Looper.getMainLooper())

    // The phone tells us when the torch turns on or off, so "Turn on the torch" finishes the moment the light comes on.
    @Volatile private var torchOn = false
    private val torchCb = object : android.hardware.camera2.CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchOn = enabled
            if (Guides.active?.doneWhen == "torch_on") { handler.removeCallbacks(refreshRun); handler.post(refreshRun) }
        }
    }

    override fun onServiceConnected() {
        Crash.install(this)
        if (!App.help) Guides.warmApps(applicationContext)   // v0.161: before the first guide needs them
        Server.initTester(this)
        PhoneCheck.load(getSharedPreferences("sg", MODE_PRIVATE).getString("phone_check", null))
        try { (getSystemService(CAMERA_SERVICE) as android.hardware.camera2.CameraManager).registerTorchCallback(torchCb, handler) } catch (_: Exception) {}
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        tts = Speech.create(this) { ok, google ->   // v0.104: Google's engine when the phone has it
            if (ok || !google) ttsReady = ok
            else { try { tts?.shutdown() } catch (_: Exception) {}; tts = Speech.fallback(this) { ttsReady = it } }   // v0.106: it did not start: the phone's own
        }
        Guides.load(this)
        getSharedPreferences("sg", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener)
        applyReadBubble()
        if (App.help) handler.postDelayed({ SwitchOn.back(this) }, 600)   // 0.6: from the switch back to our page
    }
    override fun onInit(s: Int) { ttsReady = s == TextToSpeech.SUCCESS }
    override fun onInterrupt() {}
    override fun onDestroy() {
        try { (getSystemService(CAMERA_SERVICE) as android.hardware.camera2.CameraManager).unregisterTorchCallback(torchCb) } catch (_: Exception) {}
        hide(); hideSwipe(); hideLabel(); hideControls(); hideTeachPill(); hideScamCard(); hideInfo()
        readBubble?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; readBubble = null; removeCloseX()
        try { getSharedPreferences("sg", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener) } catch (_: Exception) {}
        watchPictures(false); tts?.shutdown(); mp?.release(); super.onDestroy() }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) e.packageName?.toString()?.let { bubbleVisible(it) }
        if (Testing.active) testEvent(e)
        if (Server.tester && Guides.active != null && Build.VERSION.SDK_INT >= 30) staleEvent(e)
        if (!App.help) scamCheck(e)
        if (Live.id != null) { liveEvent(e); return }
        if (liveOn) liveStop(false)
        if (App.help) return   // v0.183: TapThere looks at the screen only while somebody helps
        errorCheck(e)
        if (Teach.on) { teachEvent(e); return }
        if (teachPill != null) hideTeachPill()
        // v0.134: no guide now, so the next one is a new start, even the same task again (lastGuide)
        val guide = Guides.active ?: run { lastGuide = null; watchPictures(false); hide(); hideControls(); return }
        watchPictures(guide.id == "screenshot")
        // v0.97: a screenshot taken with the side buttons: the phone's own screenshot bar or message says so. v0.125: also
        // what the phone says out loud for blind users (its announcement, and the descriptions of the small picture's buttons)
        if (guide.id == "screenshot" && Shade.screenshotTaken(e.packageName?.toString() ?: "",
                (e.text?.map { it.toString() } ?: emptyList()) + listOfNotNull(e.contentDescription?.toString()))) {
            Stats.inc(this, "screenshot_keys"); finish(guide); return
        }
        val clicked = e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && (e.packageName?.toString() != packageName || selfGuide)
        if (clicked) {
            bumpProgress()
            // The person tapped: the old ring must not linger on whatever moves into that spot (it landed on "Private DNS").
            hideRing()
            if (guide.id != "ai") quietUntil = System.currentTimeMillis() + 450
            else if (Guides.road != null) roadQuiet = System.currentTimeMillis() + 450   // v0.166: not the same step again while the page changes
            // v0.147 (#131): a tap while the step says to choose your own item (no ring): they may have chosen it
            if (guide.id == "ai" && Guides.aiStep?.match?.isEmpty() == true) chosenTapAt = System.currentTimeMillis()
            // v0.130: a tap on the step now is remembered, so the next step may be shown on this same screen (StepNav.holdNow)
            if (guide.id != "ai") e.source?.let { src -> guide.steps.getOrNull(Guides.index)?.let { if (tappedSwitch(src, it.match)) tappedStep = Guides.index } }
        }
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && e.packageName?.toString() != packageName) {
            anyScrollAt = System.currentTimeMillis()
            if (tapOpening) { handler.removeCallbacks(ringBack); handler.post(ringBack) }   // v0.165: they turned a page of the home screen, no app is opening
            if (ring != null) ringScrolled(e)
        }
        if (guide.id == "ai") {
            val other = e.packageName?.toString() != packageName
            // v0.95 (the owner's test, 8 Nov): "Tap Files" and its ring stayed 2 seconds over Files after it opened. Its own
            // window coming up ends the opening at once.
            if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && Guides.aiApp != null && !Guides.aiInApp &&
                !Guides.aiAppPkg.isNullOrEmpty() && e.packageName?.toString() == Guides.aiAppPkg) {
                hideRing(); if (openingDone(guide)) return
                if (label != null) waitLabel("Looking\u2026", false)   // v0.159: not "Tap YouTube" over YouTube's own opening page
                handler.removeCallbacks(refreshRun); handler.post(refreshRun)
            }
            if (other && e.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
                typingAt = System.currentTimeMillis(); bumpProgress()
                typedPkg = e.packageName?.toString() ?: ""   // v0.144: where it was typed
                val src = e.source
                val hint = listOf(if (Build.VERSION.SDK_INT >= 26) src?.hintText else null, src?.contentDescription, src?.viewIdResourceName, src?.text).joinToString(" ")
                typedSearch = hint.contains("search", true)
                typedText = if (e.isPassword || src?.isPassword == true) "" else (e.text?.joinToString(" ") ?: "").trim().take(40)
            }
            if (other && e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && System.currentTimeMillis() - screenAt > 1000) {
                val box = e.source?.let { val r = Rect(); it.getBoundsInScreen(r); r }
                // A page scroll moves a big list. Sliding banners and shelves (YouTube's Shorts row) do not count.
                if (box != null && box.height() >= resources.displayMetrics.heightPixels * 0.35) {
                    scrolledAt = System.currentTimeMillis(); scrollPending = true; scrollBox = box; bumpProgress()
                    scrollAtEnd = (e.itemCount > 0 && e.toIndex >= e.itemCount - 1) || (e.maxScrollY > 0 && e.scrollY >= e.maxScrollY)
                    // v0.165: or the list itself says it can only go back
                    if (!scrollAtEnd) e.source?.actionList?.let { l -> scrollAtEnd = l.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD } && l.none { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD } }
                }
            }
            // v0.165: they pressed and held something: it is ticked now, or a menu came up (StepNav.ticked). Look once it is there.
            if (other && e.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED && imeTop == null && Guides.aiPkg == e.packageName?.toString()) {
                bumpProgress(); Stats.inc(this, "held")
                handler.postDelayed({
                    if (Guides.active?.id == "ai" && (Guides.aiApp == null || Guides.aiInApp) && !Guides.aiThinking) { reask = true; if (nextNote.isEmpty()) nextNote = "They pressed and held something."; refresh() }
                }, 600)
            }
            if (clicked && nameTapped(e)) return   // v0.94: "Find XTheme": they tapped the icon with that name
            if (clicked) {
                // Keep the step if the tap landed on what we pointed at: that is the path to remember.
                val st = Guides.aiStep; val src = e.source
                if (st != null && st.match.isNotEmpty() && src != null && tappedSwitch(src, st.match, near = true)) {
                    Guides.aiTapped = true   // the watcher (developer phones) and known screens (every phone, server 0.84)
                    Breadcrumbs.add(Guides.aiPath, st.match.firstOrNull())
                    if (Guides.aiTrail.lastOrNull()?.match != st.match) Guides.aiTrail.add(st)
                }
                Guides.aiStep = null   // any tap is progress: ask for the next step
            }
            schedule(e); return
        }
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED && e.packageName?.toString() != packageName) guideTypedAt = System.currentTimeMillis()   // v0.181
        if (clicked && guide.doneWhen == "last_tap" && Guides.index == guide.steps.size - 1 && !guide.steps.last().toggle) {
            val src = e.source
            if (src != null && !(src.isEditable && StepNav.saysType(guide.steps.last().say["en"] ?: "")) && tappedSwitch(src, guide.steps.last().match)) { finish(guide); return }   // v0.182
        }
        // Final step: the person tapped the switch, so we are done.
        val last = guide.steps.last()
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && last.toggle && Guides.index == guide.steps.size - 1 && !stateKnown(guide)) {
            val src = e.source
            if (src != null) {
                val r = Rect(); src.getBoundsInScreen(r)
                val belowTitle = r.top > resources.displayMetrics.heightPixels * 0.12
                if (belowTitle && tappedSwitch(src, last.match, near = true)) { finish(guide); return }
            }
        }
        schedule(e)
    }

    private fun schedule(e: AccessibilityEvent) {
        val own = e.packageName?.toString() == packageName && !selfGuide
        // v0.163 (the owner's phone, 23 Dec): he opened ScreenGuide in the middle of a guide, and for a second the card, a ring and
        // the buttons lay over the chat: the phone still named the app before. Its own page is up: clear at once.
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val page = e.className?.toString() ?: ""
            if (own && page.startsWith("zm.screenguide.") && page.endsWith("Activity") && !(Testing.active && Testing.pkg == packageName)) {
                ownUpAt = System.currentTimeMillis(); hide(); hideLabel(); hideControls()
            } else if (!own && !(e.packageName?.toString() ?: "").contains("systemui", true) && !isKeyboard(e.packageName?.toString() ?: "")) ownUpAt = 0L
        }
        // v0.161: the keyboard coming up is not a new page (the ring blinked, and the card lay on the keys for 0.7 seconds)
        val keys = e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && isKeyboard(e.packageName?.toString() ?: "")
        val changed = e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !own && !keys
        // A new screen: drop the old ring at once. The card stays until the new screen replaces it, so it never blinks.
        if (changed) { hideRing(); bumpProgress(); screenAt = System.currentTimeMillis(); spotLooks = 0 }
        handler.removeCallbacks(refreshRun)
        handler.postDelayed(refreshRun, if (changed) 300L else if (keys) 40L else 150L)
        if (changed) { handler.removeCallbacks(lateRun); handler.postDelayed(lateRun, 800) }
    }

    private var ownUpAt = 0L; private val OWN_MS = 1500L
    private val refreshRun = Runnable { refresh() }
    private val lateRun = Runnable { refresh() }

    private fun refresh() {
        if (Guides.chatOpen) { hide(); hideLabel(); hideControls(); return }   // the Tell me panel is open: keep the screen clear
        if (Live.id != null) return   // v0.171: the ring is the helper's
        val guide = Guides.active ?: run { lastGuide = null; hide(); return }
        val root = rootInActiveWindow ?: run {
            if (classify() == "shade") { hide(); hideControls() }
            // v0.161: between two apps the phone names no window for a moment; if nothing moves after that, no one looked again
            else if (noRoot++ < 20) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 400) }
            return
        }
        noRoot = 0
        val front = root.packageName?.toString() ?: ""
        // v0.161: Help is taking them home, and the app they leave is still the one in front: look again, until it is not
        if (leaving.isNotEmpty() && front == leaving && System.currentTimeMillis() < leavingUntil) {
            handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 300); return
        }
        leaving = ""
        if (guide !== lastGuide && guide.id !in notTaught && Guides.all.none { it.id == guide.id }) {   // v0.161: the past papers guide
            placedInside = false
            // v0.176: made on a phone that calls its gallery (messages, files, clock) something else: the app of this phone
            Guides.keptApps(this).let { k -> SameApp.here(guide, k.apps, k.icons) }.let { h -> if (h !== guide) { Guides.active = h; Stats.inc(this, "guide_same_app"); refresh(); return } }
            val p = Teach.placed(guide) { w -> appNamed(w) }
            if (p !== guide) { Guides.active = p; Stats.inc(this, "guide_placed"); refresh(); return }
        }
        if (front != wrongPkg) wrongPkg = ""
        val pkg = if (guide.placed) seenAs(guide, front) else front
        if (guide.id == "ai" && lookAt(root.windowId) == RingWindow.OPENING) {   // v0.156: an app is opening over this page: point at nothing on it
            hideRing(); handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, RingWindow.AGAIN_MS); return
        }
        if (pkg == packageName && !selfGuide) { hide(); hideControls(); return }
        if (ownUpAt > 0L && !selfGuide && System.currentTimeMillis() - ownUpAt < OWN_MS) {   // v0.163: our page is opening over this app
            handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 300); return
        }
        // ScreenGuide's own menus say which row was tapped (their lists close as they are tapped, so Android does not)
        if (guide.id == "self") {
            val t = Guides.ownTap; Guides.ownTap = null
            if (Match.selfFinished(guide.steps.last().match.firstOrNull() ?: "", t)) { finish(guide); return }
        }
        surface = classify(); controlsOffKeyboard()
        // The notification panel is open: keep it clear, unless the task is done there (the torch).
        if (surface == "shade" && !guide.shade) { hide(); hideControls(); return }
        showControls()
        if (guide !== lastGuide) {
            lastGuide = guide; findPkg = null; WatchShots.clear(); lastRungAt = 0L; rungWeb = null; rungBefore = null; keyFor = -1
            workPkg = ""   // v0.163
            lookWords = emptySet(); pageAt = 0L; whiteAt = 0L; cameFor = 0L; listFor = null   // v0.164
            typingAt = 0L; scrollPending = false; scrollAsked = null; ringStep = null; aheadStep = null; reask = false; nextNote = ""
            wantPicture = false; aheadMisses = 0; practiceStart = 0L; labelY = null; endPeek(); stepNames.clear()
            hiddenOffered = ""; typedAllAt = 0L; troubleSaid = ""; nameRung = false; keysFor = null; searchSaid = ""; scrollUpFor = null
            tappedStep = -1; heldFor = -1; heldWords = emptySet()
            roadAns = null; roadStep = null; roadLostAt = 0L; roadQuiet = 0L   // v0.166
            Guides.road?.let { RoadCheck.start(it); saveCheck() }
            // How things were when the task started, so "done" means the person changed it now.
            fontAtStart = try { Settings.System.getFloat(contentResolver, Settings.System.FONT_SCALE, 1f) } catch (e: Exception) { 1f }
            startDone = guide.id != "ai" && guide.doneWhen != null && isDone(guide)
            // v0.134: already done before the guide began (the hotspot was on): say so, never "Well done!", never a skill learned,
            // and never "tap the switch" (that tap would turn it off)
            // v0.135: "Turn on mobile data" with Airplane mode on: there is no internet either way, so say that first
            if (guide.id != "ai") StepNav.planeFirst(guide.doneWhen, airplaneOn())?.let { t ->
                Stats.inc(this, "plane_first"); finish(Guide("plane", guide.title, mapOf("en" to t), guide.steps, emptyList())); return
            }
            if (startDone) StepNav.alreadyOn(guide.doneWhen)?.let { t ->
                Stats.inc(this, "already_on"); finish(Guide("already", guide.title, mapOf("en" to t), guide.steps, emptyList())); return
            }
            // v0.109: Check this phone. v0.134: after the "already on" check, so a task whose steps were not shown is not a try
            if (checked(guide)) { PhoneCheck.start(guide.id, guide.steps.size); saveCheck() }
        }
        // "Find an app" guide: finished once the person has left the screen where the icon was.
        if (guide.id == "find" && findPkg != null && pkg != findPkg && pkg.isNotEmpty() && !pkg.contains("systemui", true)) { findPkg = null; finish(guide); return }
        val nodes = withOtherWindows(popupNodes() + candidates(root))   // v0.107: Drive's scan page
        lastNodes = nodes
        val dm0 = resources.displayMetrics
        val dump = nodes.filter { !it.isPassword }.mapNotNull { n ->
            val t = (n.text ?: n.contentDescription)?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val r = Rect(); n.getBoundsInScreen(r)
            "$t@${r.top * 100 / dm0.heightPixels}%" + (n.className?.toString() ?: "").substringAfterLast('.')
        }.take(70).joinToString(" | ")
        Guides.seen.remove(pkg); Guides.seen[pkg] = "$pkg (h=${dm0.heightPixels}): $dump"
        while (Guides.seen.size > 3) Guides.seen.remove(Guides.seen.keys.first())
        if (showPeek(nodes, pkg)) return   // ◀ ▶ on the card: the step they asked to see, for a while
        if (otherAd(nodes, pkg)) return   // v0.93: another app's ad covers the screen: wait, or "Skip ad" only
        if (guide.id == "ai") { aiRefresh(guide, nodes, pkg); return }
        // v0.169 (the owner's phone, 28 Dec): YouTube was open, and the ring stood over its page for two seconds where its icon had been
        if (tapOpening && ringRest > 0L) { if (isHome(pkg)) return else hideRing() }
        // The phone itself says it is done (the torch is on, battery saver is on, the words got bigger): finish, wherever
        // the person did it. Not if it was already so at the start; then the switch step finishes it, as before.
        if (guide.doneWhen != null && !startDone && isDone(guide)) { finish(guide); return }
        if (tryAlone(guide, nodes, pkg)) return
        val wait = quietUntil - System.currentTimeMillis()
        if (wait > 0) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, wait + 30); return }   // let the screen change first
        // Show the LATEST step whose target is on screen. This skips steps a phone brand doesn't have.
        val titles = nodes.filter { isTitle(it) }.map { txt(it) }
        val rows = nodes.filter { !isTitle(it) }.map { txt(it) }   // v0.105: "Battery" on Samsung's "Device care" page
        // v0.110: a built-in task that ends by opening a page ("Check your phone's storage") is done once that page is
        // open. It used to wait for the phone to report the tap, which many phones do not (the owner's Teach test, 11 Nov).
        val lastStep = guide.steps.lastOrNull()
        if (lastStep != null && StepNav.arrived(guide.doneWhen, guide.shade, lastStep.toggle, checked(guide), titles, lastStep.match, rows)) { finish(guide); return }
        // v0.130: is the step now still on this same screen (StepNav.holdNow)? Only for guides that are not built in.
        val builtIn = Guides.all.any { it.id == guide.id }
        val shownWords = nodes.mapNotNull { txt(it).trim().takeIf { t -> t.isNotEmpty() } }.toSet()
        if (heldFor != Guides.index) { heldFor = Guides.index; heldWords = shownWords }   // the screen when this step began
        var sameScreen = StepNav.sameScreen(heldWords, shownWords)
        // v0.161: back on the home screen, in a guide whose app is not known: the step that opens it, again
        if (guide.placed && Teach.homeLike(pkg, isHome(pkg)) && guide.steps.getOrNull(Guides.index)?.app == Teach.INSIDE)
            Guides.index = (Guides.index downTo 0).firstOrNull { guide.steps[it].app != Teach.INSIDE } ?: 0
        if (!builtIn) Guides.index = StepNav.inItsApp(guide.steps.map { it.app }, Guides.index, pkg)   // v0.161: the app is open: on to its first step
        if (heldFor != Guides.index) { heldFor = Guides.index; heldWords = shownWords; sameScreen = true }   // v0.177: that step begins here
        // v0.181: "Tap “CHOOSE A LEVEL”, tap “LEVEL SEVEN”": the closed list shows LEVEL SEVEN now. It is chosen, not to be tapped again.
        if (!builtIn && StepNav.chosen(Guides.index, listStep, guide.steps.size, find(nodes, guide.steps.getOrNull(Guides.index) ?: guide.steps[0])?.let { isList(it) } == true)) {
            Guides.index++; listStep = -1; heldFor = Guides.index; heldWords = shownWords; sameScreen = true
        }
        val typedIt = !builtIn && StepNav.typed(guide.steps.getOrNull(Guides.index)?.say?.get("en"), nodes.firstOrNull { it.isEditable && it.isFocused && !it.isPassword }?.let { it.text.isNullOrBlank() || (Build.VERSION.SDK_INT >= 26 && it.isShowingHintText) || it.text.toString() == hint(it) })
        val nowShown = !builtIn && !typedIt && Guides.index in guide.steps.indices &&
            StepNav.mayLook(Guides.index, Guides.index, guide.steps[Guides.index].app, pkg, Teach.homeLike(pkg, isHome(pkg)), false) &&
            find(nodes, guide.steps[Guides.index]) != null
        val emptyBox = if (builtIn) null else nodes.firstOrNull { it.isEditable && it.isFocused && !it.isPassword }?.let { it.text.isNullOrBlank() || (Build.VERSION.SDK_INT >= 26 && it.isShowingHintText) || it.text.toString() == hint(it) }
        val sayNow = guide.steps.getOrNull(Guides.index)?.say?.get("en"); val pause = System.currentTimeMillis() - guideTypedAt
        val waits = StepNav.stillEmpty(sayNow, emptyBox) || (StepNav.typed(sayNow, emptyBox) && pause < TYPED_MS)   // v0.181: the next button waits until they have typed, and a moment more
        if (waits && emptyBox == false) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, TYPED_MS - pause + 50) }
        // v0.182 (the owner's phone, 29 Dec): what the step says to type is in the box: on to the key on the keyboard. And once that search has gone, on to the next step.
        val boxNow = if (builtIn) null else nodes.firstOrNull { it.isEditable && it.isFocused && !it.isPassword }
        val inApp = !builtIn && !Teach.homeLike(pkg, isHome(pkg)) && guide.steps.getOrNull(Guides.index)?.let { StepNav.mayLook(Guides.index, Guides.index, it.app, pkg, false, false) } == true
        val typedNow = inApp && boxNow != null && emptyBox == false && StepNav.typedAll(sayNow, txt(boxNow))
        val searched = inApp && !typedNow && imeTop == null && (keyFor == Guides.index && boxNow == null && !sameScreen ||
            nodes.any { it.isEditable && !it.isFocused && !it.isPassword && StepNav.typedThere(sayNow, txt(it)) })
        if (searched) {
            keyFor = -1; hideRing()
            if (Guides.index >= guide.steps.size - 1) { finish(guide); return }
            Guides.index++; heldFor = Guides.index; heldWords = shownWords; handler.removeCallbacks(refreshRun); handler.post(refreshRun); return
        }
        for (i in guide.steps.size - 1 downTo 0) {
            if (waits && i > Guides.index) continue
            if (typedNow && !waits && i == Guides.index && find(nodes, guide.steps[i])?.let { !it.isEditable } != true) { showKey(guide, boxNow!!, sayNow ?: "", nodes, pkg); return }
            val skip = guide.steps[i].skipIn
            if (skip != null && pkg.contains(skip, true)) continue
            if (i < guide.steps.size - 1 && StepNav.onPageOf(titles, guide.steps[i].match, rows)) continue   // v0.98: on its page, it is done
            if (!StepNav.mayLook(i, Guides.index, guide.steps[i].app, pkg, Teach.homeLike(pkg, isHome(pkg)), Guides.all.any { it.id == guide.id })) continue   // v0.118, v0.121
            if (StepNav.holdNow(i, Guides.index, guide.steps[i].app, builtIn, nowShown, tappedStep == Guides.index, sameScreen)) continue   // v0.130
            syntheticRect = null
            // v0.169: something of the teacher's own ("0:40", the length of one of their videos): here they tap their own, so no ring
            val theirs = if (builtIn) null else Teach.theirs(guide.steps[i], nodes.map { txt(it) })
            if (theirs == null && !builtIn && Teach.own(guide.steps[i].match.singleOrNull(), guide.steps[i].app) != null) continue
            if (theirs != null) {
                Guides.index = i; lostSince = 0L; hideRing(); hideSwipe()
                note("Step ${i + 1} of ${guide.steps.size}", "They choose their own here: no ring.", nodes, pkg)
                showLabel(theirs, true, false, "Step ${i + 1} of ${guide.steps.size}")
                if (spokenFor != i) { spokenFor = i; speak(Step(emptyList(), mapOf("en" to theirs), null)); buzz(false) }
                return
            }
            val node = find(nodes, guide.steps[i]) ?: continue
            matchedText?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }?.let { stepNames[i] = it }   // for ◀ ▶
            if (guide.id == "find") findPkg = pkg
            if (guide.steps[i].toggle && (node.isChecked || isDone(guide))) { finish(guide); return }
            // v0.145: a taught, shared or learned step that taps a box is done once the box is open: the next step's words
            // ("Type “Pap”, then tap “Past Papers ZM”.") show, with the ring on the open box. Needs no internet.
            val k = if (!builtIn && i < guide.steps.size - 1 && StepNav.boxOpened(node.isEditable, node.isFocused, imeTop != null, guide.steps[i].say["en"] ?: "")) i + 1 else i
            Guides.index = k; lostSince = 0L; hideSwipe(); Guides.pageAt = 0L; if (k != keyFor) keyFor = -1
            listStep = if (isList(node)) i else if (i == listStep + 1) listStep else -1
            if (i == guide.steps.size - 1) lastRungAt = System.currentTimeMillis()   // v0.115: for tasks that end with a tap
            if (!builtIn && i >= guide.steps.size - 2 && nodes.any { onWeb(it) }) webPage(nodes)?.let { p ->   // v0.182: the page with the last ring, and the one before it
                if (i == guide.steps.size - 1) { if (rungWeb?.let { TeachWeb.same(it, p) } == false) rungBefore = TeachWeb.key(rungWeb!!); rungWeb = if (rungWeb?.let { TeachWeb.same(it, p) } == true) TeachWeb.more(rungWeb!!, p) else p } else rungBefore = TeachWeb.key(p) }
            tapsAtOnce(i == guide.steps.size - 1 && !builtIn)   // v0.182: the last tap is told at once, before its page is gone
            if (checked(guide)) PhoneCheck.found(guide.id, i)
            val r = Rect(); node.getBoundsInScreen(r)
            syntheticRect?.let { r.set(it) }
            val on = txt(node).takeIf { it.isNotBlank() }
                ?: matchedText ?: (if (isSwitchLike(node)) "the switch" else "a button")
            note("Step ${k + 1} of ${guide.steps.size}", "Ring on \u201C$on\u201D, found by $foundHow." + (if (k != i) " The box is open: the next step." else ""), nodes, pkg, Rect(r))
            if (spokenFor == k) follow(r) else show(r)
            track(if (syntheticRect == null) node else null)
            val base = if (foundHow == "larger button" && guide.steps[i].match.firstOrNull() == "@slider")
                Step(guide.steps[i].match, mapOf("en" to StepNav.tapLarger(matchedText ?: "Make larger")), null)
                // v0.161: "Type “Pap”, then tap “Past Papers ZM”." with the ring on its icon already: only the tap is left
                else if (k == i && !node.isEditable && Teach.typedThenTap(guide.steps[k].say["en"])) Step(guide.steps[k].match, tapWords(matchedText?.takeIf { m -> guide.steps[k].match.any { norm(it) == norm(m) } } ?: guide.steps[k].match.first()), null, guide.steps[k].toggle)
                else guide.steps[k]
            val st = noted(named(base)).let { plain(it) }   // v0.130, #97: "Tap the back arrow." for "Navigate up"
            showLabel(st.say[Guides.lang] ?: st.say["en"] ?: "", r.centerY() > resources.displayMetrics.heightPixels / 2, false,
                "Step ${k + 1} of ${guide.steps.size}")
            if (spokenFor != k) { spokenFor = k; speak(st); buzz(false) }
            // On the last step, keep checking the real phone state until the task is done.
            if (guide.doneWhen != null && i == guide.steps.size - 1) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 700) }
            return
        }
        // v0.161: a box is open, and the step (or the next one) is to type: say so, with the ring on the box (StepNav.typeHere)
        val openBox = if (builtIn || imeTop == null) null else nodes.firstOrNull { it.isEditable && it.isFocused && !it.isPassword && area(it) > 0 }
        val typeAt = if (openBox == null || !StepNav.mayLook(Guides.index, Guides.index, guide.steps.getOrNull(Guides.index)?.app, pkg, Teach.homeLike(pkg, isHome(pkg)), false)) null
            else StepNav.typeHere(Guides.index, guide.steps.map { it.say["en"] }, spokenFor == Guides.index)
        if (openBox != null && typeAt != null) {
            Guides.index = typeAt; lostSince = 0L; hideSwipe()
            val r = Rect(); openBox.getBoundsInScreen(r)
            note("Step ${typeAt + 1} of ${guide.steps.size}", "A box is open: what to type.", nodes, pkg, Rect(r))
            if (spokenFor == typeAt) follow(r) else show(r)
            track(openBox)
            val st = guide.steps[typeAt]
            showLabel(st.say[Guides.lang] ?: st.say["en"] ?: "", r.centerY() > resources.displayMetrics.heightPixels / 2, false, "Step ${typeAt + 1} of ${guide.steps.size}")
            if (spokenFor != typeAt) { spokenFor = typeAt; speak(st); buzz(false) }
            return
        }
        hideRing()
        val home = isHome(pkg)
        // v0.182: the last button was on a website, and its page came
        if (!builtIn && guide.doneWhen == "last_tap" && Guides.index == guide.steps.size - 1) rungWeb?.let { was -> webPage(nodes)?.let { p -> if (TeachWeb.wentOn(was, p, guide.steps.last().match.first(), rungBefore)) { finish(guide); return } } }
        // v0.115: the last button was rung and the screen has moved on: done, even though the phone never reported the tap
        if (StepNav.lastTapDone(guide.doneWhen, guide.shade, guide.steps.lastOrNull()?.toggle == true, lastRungAt > 0L, screenAt > lastRungAt, home)) { finish(guide); return }
        if (guide.id == "find") {
            guide.hint?.let { showLabel(it[Guides.lang] ?: it["en"] ?: "", true) }
            if (home) showSwipe() else hideSwipe()
            return
        }
        if (guide.shade) { shadeHint(nodes, pkg); return }   // first the pull-down panel must open
        // Already on the page a step leads to (its name is this screen's title): the next row is further down the page.
        // Say "Scroll down to find Font size" and show the scroll, instead of pointing back at the title.
        val page = (guide.steps.size - 2 downTo 0).firstOrNull { i ->
            guide.steps[i].match.any { k -> nodes.any { n -> isTitle(n) && norm((n.text ?: n.contentDescription)?.toString()) == norm(k) } }
        }
        if (page != null) {
            val next = guide.steps[page + 1]
            Guides.index = page + 1
            val word = next.match.firstOrNull { !it.startsWith("@") }
            val l = Guides.lang
            // v0.126: further down, or above once the list is at its end (StepNav.scrollUp); the arrow shows that way too
            val (canDown, canUp) = scrollWays(nodes)
            val upKey = "${guide.id}:${page + 1}"
            val up = word != null && !next.toggle && StepNav.scrollUp(canDown, canUp, scrollUpFor == upKey)
            scrollUpFor = if (up) upKey else null
            val text = if (next.toggle || word == null) next.say[l] ?: next.say["en"] ?: "" else if (up) StepNav.scrollUpTo(word, l) else scrollTo(word, l)
            note("Step ${page + 2} of ${guide.steps.size}", if (up) "Already on this page; the list is at its end, so \u201C$word\u201D is above."
                else "Already on this page; \u201C${word ?: "the next step"}\u201D is further down.", nodes, pkg)
            showLabel(text, true, false, "Step ${page + 2} of ${guide.steps.size}")
            if (!next.toggle && word != null) showSwipe(down = up, mid = up) else hideSwipe()   // v0.99: never a scroll arrow for the slider step
            val said = -10 - page - (if (up) 100 else 0)
            if (spokenFor != said) { spokenFor = said; speak(Step(emptyList(), mapOf(l to text), null)); buzz(false) }
            return
        }
        // Nothing to point at on this screen: never leave the person with nothing. Say what to look for, and show how.
        val st = guide.steps.getOrNull(Guides.index) ?: guide.steps.firstOrNull() ?: return
        val now = System.currentTimeMillis()
        if (pkg != lostPkg) { lostPkg = pkg; lostSince = now }   // only a different app restarts the wait, not every small change
        val settling = if (home) 300L else 1200L   // v0.161: the home screen is there at once; an app may still be loading
        if (now - lostSince < settling) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, settling + 100); return }   // the screen may still be loading
        note("Step ${Guides.index + 1} of ${guide.steps.size}", "Looking for \u201C${st.match.firstOrNull() ?: ""}\u201D. It is not on this screen" +
            (if (home) ", so the swipe arrow is showing." else "."), nodes, pkg)
        if (checked(guide) && !home) PhoneCheck.lost(guide.id, Guides.index, st.match.firstOrNull { !it.startsWith("@") } ?: "the slider")
        // v0.161: another app than the guide's is open: say so, never look for its steps there
        if (!builtIn && !(guide.placed && placedInside)) StepNav.wrongApp(guide.steps.map { it.app }, Guides.index, front, Teach.homeLike(front, home), packageName) { hasIcon(it) }?.let { want ->
            wrongCard(front, iconName(want), "Step ${Guides.index + 1} of ${guide.steps.size}", nodes); spokenFor = -40; return
        }
        // v0.176: the step opens an app that this phone does not have: say so, never "Swipe up to find it" for ever
        val icon0 = st.match.firstOrNull { !it.startsWith("@") }
        // v0.182: what to type is said, and not where: the only box on the page is the one (never the browser's own, for a website)
        val first = if (inApp && boxNow == null) StepNav.boxFirst(st.say["en"]) else null
        if (first != null) {
            val onSite = nodes.any { onWeb(it) }
            nodes.filter { it.isEditable && !it.isPassword && area(it) > 0 && (!onSite || onWeb(it)) }.singleOrNull()?.let { box ->
                val r = Rect(); box.getBoundsInScreen(r); show(r); track(box); hideSwipe(); Guides.pageAt = 0L
                note("Step ${Guides.index + 1} of ${guide.steps.size}", "The only box on this page.", nodes, pkg, Rect(r))
                showLabel(first, r.centerY() > resources.displayMetrics.heightPixels / 2, false, "Step ${Guides.index + 1} of ${guide.steps.size}")
                if (spokenFor != -160 - Guides.index) { spokenFor = -160 - Guides.index; speak(Step(emptyList(), mapOf("en" to first), null)); buzz(false) }
                return
            }
        }
        // v0.182: ScreenGuide opened the website itself, and its page is not there yet
        if (Guides.pageAt > 0L) {
            if (Guides.index == 0 && !home && now - Guides.pageAt < TeachWeb.OPENING_MS) {
                showLabel(TeachWeb.OPENING, true, false, TeachWeb.opens(Guides.pageUrl)); handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 1500); return
            }
            if (!home) Guides.pageAt = 0L
        }
        val gone = if (home && !builtIn) SameApp.notHere(guide.steps.map { it.app }, Guides.index) { hasIcon(it) } else null
        if (gone != null && icon0 != null && !FindApp.isAppName(icon0, launcherNames())) {
            hideSwipe(); val text = SameApp.missing(icon0, gone)
            note("Step ${Guides.index + 1} of ${guide.steps.size}", "The guide's app is not on this phone.", nodes, pkg)
            showLabel(text, true, false, "Step ${Guides.index + 1} of ${guide.steps.size}")
            if (spokenFor != -41) { spokenFor = -41; Stats.inc(this, "app_not_here"); speak(Step(emptyList(), mapOf("en" to text), null)); buzz(false) }
            return
        }
        // v0.99 (the owner's phone, 8 Nov): "Tap Settings" on the home screen said "Not on this screen? Swipe up to find it",
        // while opening apps points at the phone's Search (the owner's choice, 6 Nov). In the list of all apps: the same.
        // v0.121: a step taught inside an app, while on the home screen (or its Search): first open that app. Its icon is
        // rung when it shows; otherwise the app's name is found the usual way below (the phone's Search).
        val openPkg = if (Teach.homeLike(pkg, home)) StepNav.appToOpen(guide.steps.map { it.app }, Guides.index) { packageManager.getLaunchIntentForPackage(it) != null } else null
        val openName = openPkg?.let { iconName(it) }?.takeIf { it.isNotBlank() && it != "Home screen" }
        if (openName != null) {
            val icon = nodes.firstOrNull { n -> norm(txt(n)) == norm(openName) && area(n) > 0 }
            if (icon != null) {
                val t = target(icon); val rr = Rect(); t.getBoundsInScreen(rr); show(rr); track(t); hideSwipe()
                val text = StepNav.openIt(openName)
                note("Step ${Guides.index + 1} of ${guide.steps.size}", "The step is inside \u201C$openName\u201D: its icon is rung.", nodes, pkg, Rect(rr))
                showLabel(text, rr.centerY() > resources.displayMetrics.heightPixels / 2, false, "Step ${Guides.index + 1} of ${guide.steps.size}")
                if (spokenFor != -30) { spokenFor = -30; speak(Step(emptyList(), mapOf("en" to text), null)); buzz(false) }
                return
            }
        }
        val word = openName ?: st.match.firstOrNull { !it.startsWith("@") }
        // v0.119: only for an app's name (a taught step's "Upload", a button in Drive, was searched for among the apps)
        var inList = false; var further = false   // v0.182: the list of all apps is open; the app is further up in it
        if (word != null && (home || searchSaid == word) && FindApp.isAppName(word, launcherNames())) {
            val shownWords = nodes.mapNotNull { n -> val rr = Rect(); n.getBoundsInScreen(rr); txt(n).takeIf { it.isNotEmpty() && !rr.isEmpty }?.let { rr to it } }
                .sortedWith(compareBy({ it.first.top }, { it.first.left })).map { it.second }
            inList = home && FindApp.isAppList(shownWords, launcherNames()); further = inList && FindApp.passed(word, shownWords, launcherNames())
            val searchNode = nodes.firstOrNull { n -> !(n.isEditable && n.isFocused) && area(n) > 0 && FindApp.isSearchBox(txt(n).ifEmpty { hint(n) }) }
            val edit = nodes.firstOrNull { it.isEditable && it.isFocused && area(it) > 0 }
                ?: if (searchSaid == word) nodes.firstOrNull { it.isEditable && area(it) > 0 } else null
            val way = FindApp.way(home, home && (FindApp.isAppList(shownWords, launcherNames()) || ownSearch(searchNode, pkg)), searchNode != null, edit != null, searchSaid == word)
            val ringOn = when (way) { FindApp.Way.SEARCH -> searchNode?.let { target(it) }; FindApp.Way.TYPE -> edit; else -> null }
            if (ringOn != null) {
                if (way == FindApp.Way.SEARCH) searchSaid = word
                val rr = Rect(); ringOn.getBoundsInScreen(rr); show(rr); track(ringOn); hideSwipe()
                val text = FindApp.say(way, word, searchNode?.let { txt(it).ifEmpty { hint(it) } }?.ifEmpty { null } ?: "Search")
                note("Step ${Guides.index + 1} of ${guide.steps.size}", "\u201C$word\u201D is not on this screen: the phone's Search, then its name.", nodes, pkg, rr)
                showLabel(text, rr.centerY() > resources.displayMetrics.heightPixels / 2, false, StepNav.findTitle("Step ${Guides.index + 1} of ${guide.steps.size}", text, word))
                if (spokenFor != -20 - way.ordinal) { spokenFor = -20 - way.ordinal; speak(Step(emptyList(), mapOf("en" to text), null)); buzz(false) }
                return
            }
        }
        val lostKey = "${guide.id}:${Guides.index}"
        val upLost = !home && scrollWays(nodes).let { (d, u) -> StepNav.scrollUp(d, u, scrollUpFor == lostKey) }   // v0.126
        if (!home) scrollUpFor = if (upLost) lostKey else null
        val where = if (home) (if (further) "Not on this screen? Scroll up to find it." else "Not on this screen? Swipe up to find it.") else if (upLost) "Not on this screen? Scroll up, or go back."
            else "Not on this screen? Scroll down, or go back."
        // v0.161: "Type “Set”, then tap “Settings”." on a home screen with nothing to type in: first the list of all apps
        val typeLater = home && openName == null && word != null && Teach.typedThenTap(st.say["en"]) && FindApp.isAppName(word, launcherNames())
        val laterSay = FindApp.say(if (inList) FindApp.Way.SCROLL else FindApp.Way.SWIPE, word ?: "", up = further)
        val shown = if (typeLater) Step(emptyList(), mapOf("en" to laterSay), null)
            else if (openName != null) Step(emptyList(), mapOf("en" to StepNav.openFirst(openName)), null) else noted(st)   // v0.121
        showLabel(shown.say[Guides.lang] ?: shown.say["en"] ?: "", true, false, if (typeLater) StepNav.findTitle("Step ${Guides.index + 1} of ${guide.steps.size}", laterSay, word ?: "") else where)
        if (spokenFor == NO_HELPER_SAY) { spokenFor = NO_HELPER_SAID; speak(shown) }   // back from Help with no helper: say it once
        else if (openName != null && spokenFor != -31) { spokenFor = -31; speak(shown) }   // v0.121: "First open Drive", said once
        if (home) showSwipe(further, mid = further) else hideSwipe()
    }

    private var keyFor = -1   // v0.182: the step whose card said to tap the key
    private fun showKey(guide: Guide, box: AccessibilityNodeInfo, say: String, nodes: List<AccessibilityNodeInfo>, pkg: String) {
        val key = goKey(); val up = imeTop != null; keyFor = Guides.index; lostSince = 0L; hideSwipe()
        val text = StepNav.keySay(say, up, key != null); val r = Rect()
        if (key != null) r.set(key.second) else if (!up) box.getBoundsInScreen(r)
        note("Step ${Guides.index + 1} of ${guide.steps.size}", "It is typed. " + (if (key != null) "Ring on the key." else "The key on the keyboard."), nodes, pkg, if (r.isEmpty) null else Rect(r))
        if (r.isEmpty) hideRing() else { show(r); track(null) }
        showLabel(text, false, false, "Step ${Guides.index + 1} of ${guide.steps.size}")
        val said = -60 - Guides.index - (if (up) 100 else 0)
        if (spokenFor != said) { spokenFor = said; speak(Step(emptyList(), mapOf("en" to text), null)); buzz(false) }
    }
    // The key that sends it off, when the keyboard tells its keys: (its word, where it is). Most keyboards tell nothing: then the card says it.
    private val sends = setOf("search", "go", "enter", "done", "next", "send")
    private fun goKey(): Pair<String, Rect>? {
        val root = try { windows.lastOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.root } catch (_: Exception) { null } ?: return null
        var n = 0; var hit: Pair<String, Rect>? = null
        fun look(x: AccessibilityNodeInfo?) {
            if (x == null || hit != null || ++n > 400) return
            val w = (x.contentDescription ?: x.text)?.toString()?.trim() ?: ""
            if (w.lowercase() in sends) { val r = Rect(); x.getBoundsInScreen(r); if (!r.isEmpty && r.width() < resources.displayMetrics.widthPixels / 2) { hit = w.replaceFirstChar { it.uppercase() } to r; return } }
            for (i in 0 until x.childCount) look(x.getChild(i))
        }
        try { look(root) } catch (_: Exception) {}
        return hit
    }

    // v0.161 (the owner's phone, 23 Dec): the guide went on inside a dictionary. Which app is this, and is it the right one?
    private val notTaught = setOf("ai", "find", "self", "then", "plane", "already", "screenshot")
    private var workPkg = ""                  // v0.163: the app this Smart guide has given steps in
    private var guideTypedAt = 0L; private val TYPED_MS = 1500L   // v0.181: when they last typed in a box, during a guide that is not a Smart guide
    private var listStep = -1                 // v0.181: the step whose ring was on a drop-down list
    private fun isList(n: AccessibilityNodeInfo) = n.className?.toString()?.contains("Spinner") == true
    private var placedInside = false          // a placed guide (Teach.placed): in its app since the last home screen
    private var noRoot = 0
    private var leaving = ""; private var leavingUntil = 0L   // the wrong app that Help is leaving
    private var wrongPkg = ""                 // the wrong app that is open now, once the card has said so: Help goes home
    private fun hasIcon(p: String) = try { packageManager.getLaunchIntentForPackage(p) != null } catch (_: Exception) { false }
    private fun appNamed(w: String): String? = Guides.keptApps(this).apps.filter { norm(it.first) == norm(w) }.map { it.second }.distinct().singleOrNull()
    private fun seenAs(g: Guide, front: String): String {
        val its = g.steps.firstOrNull { it.app != null && it.app != Teach.HOME && it.app != Teach.INSIDE }?.app
        if (its == null || front.isEmpty() || front == packageName || front.contains("systemui", true)) return front
        val (seen, inside) = StepNav.placedIn(front, Teach.homeLike(front, isHome(front)), its, placedInside)
        placedInside = inside
        return seen
    }
    private fun wrongCard(front: String, want: String, title: String, nodes: List<AccessibilityNodeInfo>) {
        hideRing(); hideSwipe()
        val text = FindApp.wrongApp(iconName(front), want)
        note(title, "The wrong app is open. Nothing is rung here; Help goes to the home screen.", nodes, front)
        showLabel(text, true, false, title)
        stuckChip?.background = pillBg(GuideLook.LIT)   // Help is the way out
        if (wrongPkg != front) { wrongPkg = front; Stats.inc(this, "wrong_app"); speak(Step(emptyList(), mapOf("en" to text), null)); buzz(false) }
    }
    // The keyboard's own windows and their top edge
    private fun isKeyboard(p: String) = p.isNotEmpty() && (p.contains("inputmethod", true) || p == (try { Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) } catch (_: Exception) { null })?.substringBefore('/'))

    // v0.130: the step now was tapped (its index), and the screen's words when the step now began (StepNav.holdNow)
    private var tappedStep = -1; private var heldFor = -1; private var heldWords: Set<String> = emptySet()
    // v0.126: which ways the page's list can still scroll (down, up), from the phone's own scroll actions on its biggest list
    private var scrollUpFor: String? = null
    private fun scrollWays(nodes: List<AccessibilityNodeInfo>): Pair<Boolean, Boolean> {
        val list = nodes.filter { it.isScrollable && area(it) > 0 }.maxByOrNull { area(it) } ?: return true to false
        val ids = list.actionList.map { it.id }
        return (AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD.id in ids) to
            (AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD.id in ids)
    }

    private fun scrollTo(w: String, l: String) = when (l) {
        "ny" -> "Pitani pansi kuti mupeze \u201C$w\u201D."
        "bem" -> "Ikeni pansi pa kusanga \u201C$w\u201D."
        else -> "Scroll down to find \u201C$w\u201D."
    }
    private var quietUntil = 0L
    private var screenAt = 0L
    private var fontAtStart = 1f
    private var startDone = false

    // ---- "Your turn": trying a task alone ----
    private val PRACTICE_MS = 15000L
    private var practiceStart = 0L
    private val yourTurn = mapOf("en" to "Your turn", "ny" to "Tsopano ndi inu", "bem" to "Nomba ni imwe")
    private val yourTurnHint = mapOf("en" to "Tap Help if you get stuck.", "ny" to "Dinani Help mukavutika.", "bem" to "Kandeni Help nga mwafilwa.")
    // True while the person is trying alone: no ring, only the goal. Help, or 15 quiet seconds, shows the way.
    private fun tryAlone(guide: Guide, nodes: List<AccessibilityNodeInfo>, pkg: String): Boolean {
        if (!Guides.practice || Guides.practiceHelped) return false
        val now = System.currentTimeMillis()
        if (practiceStart == 0L) practiceStart = now
        val left = PRACTICE_MS - (now - practiceStart)
        if (left <= 0) { Guides.practiceHelped = true; Stats.inc(this, "practice_timeout"); return false }
        hideRing(); hideSwipe()
        val l = Guides.lang
        val goal = guide.title[l] ?: guide.title["en"] ?: ""
        val turn = yourTurn[l] ?: yourTurn["en"] ?: ""
        showLabel(goal + "\n" + (yourTurnHint[l] ?: yourTurnHint["en"] ?: ""), true, false, turn)
        if (spokenFor != -2) { spokenFor = -2; speak(Step(emptyList(), mapOf(l to "$turn. $goal."), null)) }
        note("Your turn", "Trying alone: no ring for ${left / 1000} s more. Help shows the way.", nodes, pkg)
        handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, minOf(left + 50, 1000))
        return true
    }

    // ---- The pull-down panel (the torch lives there) ----
    private val transsion = Build.MANUFACTURER.lowercase().let { m -> listOf("infinix", "tecno", "itel", "transsion").any { m.contains(it) } }
    private val pullDown = mapOf("en" to "Swipe down from the top of the screen.", "ny" to "Kokani chala pansi kuchokera pamwamba pa sikilini.",
        "bem" to "Kululeni umunwe ukufuma pa muulu wa sikilini.")
    private val pullRight = mapOf("en" to "Swipe down from the top right corner of the screen.", "ny" to "Kokani chala pansi kuchokera pamwamba kumanja kwa sikilini.",
        "bem" to "Kululeni umunwe ukufuma pa muulu ku kulyo kwa sikilini.")
    private val pullMore = mapOf("en" to "Swipe down once more to see all the buttons.", "ny" to "Kokaninso pansi kuti muone mabatani onse.",
        "bem" to "Kululeni na kabili pa kumona amabatani yonse.")
    private val wrongPanel = mapOf("en" to "Swipe up to close this. Then swipe down from the top right corner.", "ny" to "Kokani mmwamba kuti mutseke. Kenako kokani pansi kuchokera pamwamba kumanja.",
        "bem" to "Kululeni pa muulu ukwisala. Elyo kululeni ukufuma pa muulu ku kulyo.")
    private val panelWords = setOf("wifi", "bluetooth", "airplanemode", "aeroplanemode", "mobiledata", "hotspot", "autorotate", "location", "donotdisturb", "data")
    // The task's button is not showing yet: show how to open (or widen) the panel. On Infinix, Tecno and itel the
    // buttons are in a panel pulled down from the right side; the left side shows messages.
    private var searchSaid = ""   // v0.99: a built-in step was told "Tap Search, then type …" for this word
    private var keysFor: String? = null   // v0.97: the screenshot is taken with the side buttons (no Screenshot button here)
    private fun shadeHint(nodes: List<AccessibilityNodeInfo>, pkg: String) {
        val open = surface == "shade"
        val id = Guides.active?.id ?: ""
        val task = Guides.active?.title?.get("en") ?: id
        val buttons = nodes.count { norm(txt(it)) in panelWords } >= 2
        // v0.97 (the owner's tablet): all the buttons show, and the task's is not one of them
        val full = open && Shade.fullyOpen(nodes.map { txt(it) })
        if (full && id == "screenshot") keysFor = id
        if (keysFor != null && keysFor == id) {   // closed again to take it: the same words, not "swipe down" again
            note("Step 1", "No Screenshot button in this panel: the side buttons.", nodes, pkg)
            showLabel(Shade.KEYS[Guides.lang] ?: Shade.KEYS["en"] ?: "", false); hideSwipe(); bumpProgress()
            if (spokenFor != -7) { spokenFor = -7; speak(Step(emptyList(), Shade.KEYS, null)); buzz(false) }
            return
        }
        if (full) {
            val m = Shade.missing(id)
            note("Step 1", "All the buttons show; \u201C$task\u201D is not one of them.", nodes, pkg)
            showLabel(m[Guides.lang] ?: m["en"] ?: "", false); hideSwipe()
            if (spokenFor != -8) { spokenFor = -8; speak(Step(emptyList(), m, null)); buzz(false) }
            return
        }
        val t = when { !open -> if (transsion) pullRight else pullDown; buttons || !transsion -> pullMore; else -> wrongPanel }
        note("Step 1", if (!open) "Showing how to pull the panel down." else if (buttons) "Panel open; no button for \u201C$task\u201D yet." else "Messages panel open, not the buttons.", nodes, pkg)
        showLabel(t[Guides.lang] ?: t["en"] ?: "", false)
        if (!open) showSwipe(down = true, right = transsion) else if (t === pullMore) showSwipe(down = true) else hideSwipe()
        val key = -3 - listOf(pullDown, pullRight, pullMore, wrongPanel).indexOf(t)
        if (spokenFor != key) { spokenFor = key; speak(Step(emptyList(), t, null)); buzz(false) }
    }
    // Typing and scrolling during a Smart guide (see aiRefresh)
    private var typingAt = 0L
    private var typedText = ""
    private var typedPkg = ""   // v0.144: the app it was typed in
    private var typedSearch = false
    private var scrolledAt = 0L
    private var scrollPending = false
    private var scrollBox: Rect? = null
    private var scrollAsked: Step? = null    // re-asked once already for this step after a scroll
    private var ringStep: Step? = null
    private val firstRect = Rect()           // where the ring first sat for ringStep
    private var nextNote = ""                // what the person just did, for the next AI question
    private var aheadStep: Step? = null      // "Scroll down to find Storage": Storage gets a ring as soon as it shows
    private var askStart = 0L
    private var stepAt = 0L                  // when the current Smart guide step arrived
    private var lookWords: Set<String> = emptySet(); private var pageAt = 0L   // v0.164: the words at the last look, and when they last became another page's
    private var whiteAt = 0L                 // v0.164: since when this web page is white
    private var cameFor = 0L                 // v0.164: the ask whose answer came too late for its page (once in a row)
    private var chosenTapAt = 0L             // v0.147: when they last tapped while the step said to choose their own item
    private var goneSince = 0L               // when what the step points at disappeared
    private var goneAsked: Step? = null      // asked again once already because its target disappeared
    private var goneAskedAt = 0L             // when (a new screen after it allows one more: see Recheck)
    private var wantPicture = false          // words were not enough (an icon with no name): send a screen picture next
    private var aheadMisses = 0              // scrolls that did not bring the looked-for item
    private var scrollAtEnd = false
    private var reask = false                // the screen is "new" for the AI even if most words stayed (scrolled, typed)
    private var waitTop = false
    private var blankAt = 0L                 // v0.157: since when the page has shared no words
    private var waitAsks = 0                 // v0.157: looks in a row after "One moment…"
    private var oldStep: Step? = null        // v0.156: the step of the page before, while the helper looks at the new one
    private var errStep: Step? = null
    private val swipeWords = Regex("swipe up|scroll down|see all your apps", RegexOption.IGNORE_CASE)
    private var lostPkg = ""
    private var matchedText: String? = null

    // "Tap the glowing row" names the row instead, using the words on this phone's own screen.
    private fun plain(st: Step): Step {
        if (Guides.lang != "en") return st
        val en = st.say["en"] ?: return st
        val p = StepNav.plainSay(en)
        return if (p == en) st else Step(st.match, st.say + ("en" to p), st.audio, st.toggle, st.skipIn, st.titles, st.app, st.icon)
    }

    private fun named(st: Step): Step {
        val w = matchedText?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 } ?: return st
        if (!(st.say["en"] ?: "").contains("glowing row")) return st
        val q = "\u201C$w\u201D"
        return Step(st.match, mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q."), st.audio, st.toggle, st.skipIn, st.titles)
    }

    private var lostSince = 0L
    private var homePkg: String? = null
    private fun isHome(pkg: String): Boolean {
        if (homePkg == null) homePkg = try {
            packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName ?: ""
        } catch (e: Exception) { "" }
        return pkg.isNotEmpty() && (pkg == homePkg || pkg.contains("launcher", true))
    }

    // ---- Live help: someone the person trusts sees the words on this screen (from a link) and points. They can never
    // tap. The screen goes as boxes of words, only when it changes; never password, bank or money screens, nor ScreenGuide.
    private var liveOn = false               // its buttons are up
    private var liveRunning = false
    private var liveBusy = false; private var liveHeld = false   // sending; waiting on the open line
    private var liveLastSent: String? = null
    private var livePoint: JSONObject? = null; private var livePointAt = 0L; private var liveSaid = ""   // what the helper pointed at or wrote
    private var liveOwnSaid = false; private var liveOwnNow = false; private var liveOnBox = false
    private var livePkg: String? = null; private var liveBoxIn = false; private var liveBoxBefore: Boolean? = null   // the app the ring is in; are they typing in the box it is on, and were they before?
    // 0.6: the window the ring is in; when they last scrolled; the names of the buttons and the size of the one with the ring, when the helper pointed and now; is it a picture without words?
    private var liveWin = -1; private var liveScrolledAt = 0L; private var liveWas: Set<String>? = null; private var liveNow: Set<String> = emptySet(); private var liveSized: Rect? = null; private var liveOpen = 0; private var liveIcon = false
    private var liveTaps: Boolean? = null   // what the helper meant can be tapped: the title "Display" of the next page is not it

    // v0.177: the screen as a picture (LiveShot), when they chose that
    @Volatile private var liveDirty = true; private var livePicBusy = false; private var liveShotAt = 0L; private var liveInARow = 0; private var liveFails = 0; private var liveHid = false; private var liveToldNo = false
    // 0.9: how the network is (how long the last picture took, how small they are now, since when one is on its way), and what of this page the helper has already
    @Volatile private var liveTook = 0L; private var liveSmall = LiveShot.FIRST; @Volatile private var liveUpAt = 0L; private val liveSeq = java.util.concurrent.atomic.AtomicInteger(); private var livePicSize = 0; private var livePicClean = false; private var liveDrawn: Set<String>? = null
    private var liveThumb: IntArray? = null; private var liveOurs = ""; private var livePicText: String? = null; private var livePlace: Set<String>? = null

    private fun liveEvent(e: AccessibilityEvent) {
        if (e.packageName?.toString() != packageName) { liveDirty = true; liveMovedAt = System.currentTimeMillis(); if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED || e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) { liveInARow = 0; liveFails = 0; if (liveRunning && Live.helper && livePics()) liveSoon(LiveShot.SOON_MS) } }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && LiveShot.seeThrough(e.packageName?.toString() ?: "")) { if (livePages.size > 40) livePages.clear(); livePages[e.windowId] = e.className?.toString() ?: "" }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) { if (Live.answering) { liveAway(); liveSoon(100) }; liveSide() }
        if (!liveRunning) { liveRunning = true; liveLastSent = null; handler.post(liveRun) }
        if (e.packageName?.toString() == packageName || livePoint == null) return
        when (e.eventType) {
            // They tapped what the helper meant: the ring has done its job. Another tap, or a new screen: is it still there?
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val words = (e.text?.map { it.toString() } ?: emptyList()) + listOfNotNull(e.contentDescription?.toString(), e.source?.let { txt(it) })   // a row says all its words
                val at = e.source?.let { s -> Rect().also { s.getBoundsInScreen(it) } }
                if (LiveLook.tapped(livePoint?.optString("label") ?: "", words, ring != null && at != null && at.contains(lastTarget.centerX(), lastTarget.centerY()))) liveClear() else liveLookSoon(900)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> liveLookSoon(700)
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> { liveScrolledAt = System.currentTimeMillis(); if (ring != null && ringRest == 0L) ringScrolled(e); liveLookSoon(250) }
        }
    }
    private fun liveClear() { livePoint = null; trackNode = null; handler.removeCallbacks(liveLook); hideRing(); hideLabel() }
    private fun liveLookSoon(ms: Long) { handler.removeCallbacks(liveLook); handler.postDelayed(liveLook, ms) }

    // The ring goes with its button when the page moves, waits out of sight while the button is off the screen, and goes away when
    // another page is there (v0.171: it stayed in its place, on something else)
    private var liveGone = 0; private var liveCardHere = true   // does the card say that it is on this screen?
    private val liveLook = object : Runnable {
        override fun run() {
            val p = livePoint ?: return
            if (Live.id == null) return
            if (Live.answering) { handler.removeCallbacks(this); handler.postDelayed(this, 400); return }   // v0.180: when they have finished answering
            if (System.currentTimeMillis() - livePointAt > (if (p.optInt("voice") > 0 && mp == null) LiveVoice.NOTE_MS else LiveLook.CARD_MS)) { liveClear(); return }
            if (p.has("x")) {
                val over = liveOver(); val r = if (over) null else liveFind(p); val still = System.currentTimeMillis() - liveScrolledAt > 3000; val was = liveWas ?: emptySet()
                val size = liveSized
                if (r != null && still && size != null && LiveLook.opened(was, liveNow, size.width(), size.height(), r.width(), r.height())) { if (++liveOpen >= 2) { liveClear(); return } } else liveOpen = 0
                if (r != null && LiveLook.inTheBox(liveBoxIn, liveBoxBefore, p.optString("say"))) { liveClear(); return }
                if (r != null) { liveGone = 0; livePkg = liveFront() ?: livePkg; ringRest = 0L; handler.removeCallbacks(ringBack); if (ring == null || r != lastTarget || ring?.visibility != View.VISIBLE) show(r); liveShown(p); if (!liveCardHere) { liveWas = liveNow; liveCard(p, r, false) } }   // 0.13: it is here now, so the card says so
                else { hideRing(); liveGone++; if (if (!liveCardHere) liveGone >= LiveLook.LOOK_FOR else LiveLook.left(liveGone, livePkg, if (over) null else liveFront(), packageName, over, still && LiveLook.otherPage(was, liveNow))) { liveClear(); return } }   // about five seconds, or at once when it opened another app
            }
            handler.removeCallbacks(this); handler.postDelayed(this, 400)
        }
    }
    private fun liveFront(): String? = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null }
    // Another window is where the ring was. From the phone's own list of windows: an app that is still opening does not answer yet, and asking it holds us up. The pull-down panel and our own pages are not meant.
    private fun liveOver(): Boolean {
        if (liveWin < 0) return false
        val ws = try { windows } catch (_: Exception) { return false }; if (ws.isEmpty()) return false
        val was = ws.firstOrNull { it.id == liveWin }
        if (was != null && ws.none { it.id != liveWin && it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive && it.layer > was.layer }) return false
        return liveFront().let { it != packageName && it != "com.android.systemui" }
    }
    // The words of a button are often only a part of it, and so is its picture. The whole button, when nothing else is written in it (0.13: what a badge adds is not something else) (0.6: a ring round the small picture in "Scan").
    private fun liveWhole(n: AccessibilityNodeInfo, own: Rect): Rect {
        if (n.isClickable || isBox(n) || isSwitchLike(n)) return own
        val name = LiveLook.clean(liveName(n)); if (name.isEmpty()) return own
        var c = n.parent
        repeat(3) {
            val b = c ?: return own
            if (b.isClickable) {
                val r = Rect().also { b.getBoundsInScreen(it) }; val (sw, sh) = liveSize()
                if (!LiveLook.inside(LiveLook.clean(txt(b)), name) || !r.contains(own.centerX(), own.centerY()) || r.width().toLong() * r.height() > sw.toLong() * sh / 4) return own
                val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(b); var seen = 0
                while (q.isNotEmpty() && seen < 30) {
                    val k = q.removeFirst(); seen++
                    if (seen > 1 && (isBox(k) || isSwitchLike(k) || k.isClickable)) return own
                    if (!LiveLook.inside(LiveLook.clean(txt(k)), name)) return own
                    for (i in 0 until k.childCount) k.getChild(i)?.let { q.add(it) }
                }
                return r
            }
            c = b.parent
        }
        return own
    }
    // A picture to tap, with a name that nobody sees. On the home screen a name is under each picture.
    private fun livePictured(n: AccessibilityNodeInfo, r: Rect): Boolean {
        val d = resources.displayMetrics.density
        if (!n.text.isNullOrBlank() || n.contentDescription.isNullOrBlank() || isBox(n) || maxOf(r.width(), r.height()) > 100 * d || r.width() > 2 * r.height() || r.height() > 2 * r.width() || isHome(n.packageName?.toString() ?: "")) return false
        fun written(k: AccessibilityNodeInfo, deep: Int): Boolean = !k.text.isNullOrBlank() || deep < 3 && (0 until minOf(k.childCount, 8)).any { i -> k.getChild(i)?.let { written(it, deep + 1) } == true }
        return !written(n, 0)
    }
    // Where on this screen is what the helper pointed at? null: not here
    private fun liveFind(p: JSONObject): Rect? {
        val root = rootInActiveWindow ?: return null; val (dw, dh) = liveSize()
        val nodes = (popupNodes() + candidates(root)).filter { it.isVisibleToUser }
        val taps = nodes.map { tappable(it) || isSwitchLike(it) }
        val rects = nodes.mapIndexed { k, n -> Rect().also { n.getBoundsInScreen(it) }.let { if (taps[k]) liveWhole(n, it) else it } }
        liveNow = nodes.indices.filter { taps[it] }.map { LiveLook.clean(liveName(nodes[it])) }.filter { it.isNotEmpty() }.toSet(); if (liveWas == null) liveWas = liveNow
        val x = (p.optDouble("x") * dw).toInt(); val y = (p.optDouble("y") * dh).toInt()
        if (p.optBoolean("spot")) {   // v0.177: a place on the picture that has no name: there, as long as this page is
            val now = nodes.indices.filter { tappable(nodes[it]) }.map { liveName(nodes[it]) + rects[it].toShortString() }.toSet()
            if (livePlace == null) livePlace = now
            if (liveWin < 0) liveWin = root.windowId
            return if (LiveShot.samePage(livePlace!!, now)) Rect(x, y, x + (p.optDouble("w") * dw).toInt(), y + (p.optDouble("h") * dh).toInt()) else null
        }
        val i = LiveLook.pick(nodes.mapIndexed { k, n -> LiveLook.Item(liveName(n), rects[k].left, rects[k].top, rects[k].right, rects[k].bottom, isBox(n), taps[k]) }, p.optString("label"),
            x, y, x + (p.optDouble("w") * dw).toInt(), y + (p.optDouble("h") * dh).toInt(), liveTaps ?: if (liveCardHere) null else true)   // found later: a button, not the title of another page
        if (i >= 0 && liveTaps == null) liveTaps = taps[i]
        if (i >= 0) { liveWin = nodes[i].windowId; liveIcon = livePictured(nodes[i], rects[i]); if (liveSized == null) liveSized = Rect(rects[i]) }
        liveOnBox = nodes.getOrNull(i)?.let { isBox(it) } == true
        liveBoxIn = liveOnBox && nodes[i].isFocused && (imeNow() ?: dh) < dh * 9 / 10; if (i >= 0 && liveBoxBefore == null) liveBoxBefore = liveBoxIn
        return rects.getOrNull(i)?.takeIf { !it.isEmpty && it.top < dh && it.bottom > 0 }?.let { LiveLook.room(it.left, it.top, it.right, it.bottom, dw, dh, resources.displayMetrics.density) }?.let { Rect(it[0], it[1], it[2], it[3]) }
    }
    private fun isBox(n: AccessibilityNodeInfo) = n.className?.toString()?.contains("EditText") == true
    private fun liveName(n: AccessibilityNodeInfo): String {
        val t = txt(n)
        if (!isBox(n)) return t
        val hint = if (Build.VERSION.SDK_INT >= 26) n.hintText?.toString()?.trim().orEmpty() else ""
        return if (Build.VERSION.SDK_INT >= 26 && n.isShowingHintText) t else hint.ifEmpty { if (t.isEmpty()) "" else LiveLook.TYPED }   // never what they typed; the box's own name if it has one
    }

    private val liveRun = object : Runnable {
        override fun run() {
            val lid = Live.id ?: run { liveStop(false); return }
            val since = System.currentTimeMillis() - Live.started
            if (since > 2 * 3600_000L) { liveStop(true, "Live help has ended."); return }
            if (!Live.came && since > LiveLook.NOBODY_MS) { liveStop(true, LiveLook.NOBODY); return }
            // v0.180: they are answering the helper, in our own panel. The line stays open; the helper keeps the last picture.
            if (Live.answering) {
                liveAway(); liveSide()
                if (!liveBusy && !liveHeld && System.currentTimeMillis() - liveAskedAt > LiveLook.HERE_MS) livePoll(lid, null)
                handler.removeCallbacks(this); handler.postDelayed(this, 300); return
            }
            liveBack(); liveSide(); liveKeys()
            // v0.177: a picture goes on its own, so a slow network never holds up what the helper points at
            val snap = if (!liveBusy || Live.pictures) try { liveSnapshot() } catch (e: Exception) { null } else null
            val text = snap?.toString()
            val pics = livePics() && Live.helper && snap != null && !snap.optBoolean("private") && liveFails < LiveShot.TRIES
            if (liveUpAt > 0 && System.currentTimeMillis() - liveUpAt > LiveShot.GIVE_UP) { liveUpAt = 0L; Server.giveUp() }
            if (pics) { liveWords(lid, snap!!); livePicture(lid, snap, text!!) }
            if (!liveBusy) {
                // v0.171: nothing leaves this phone, and no data is used for it, until somebody has opened the link
                val stuck = Live.helper && livePics() && liveStuckNow()
                val send = if (stuck) { liveToldWin = liveNewWin; liveNotShown(liveApp).also { if (snap == null) it.put("why", "root") } } else if (Live.helper && text != null && text != liveLastSent && !pics) snap else null
                if (send != null) {   // the picture before is not what the helper sees now
                    liveLastSent = text; livePicText = null; liveThumb = null; liveDrawn = null; livePicClean = false; liveHid = send.optBoolean("private") && !stuck; if (!stuck) liveSeen(liveFrontId())
                    if (liveHid) { liveBase = null; liveStuck = emptyList() }
                }
                if (send != null || !liveHeld || liveTold < Live.shown) livePoll(lid, send)   // a screen to send does not wait for the open line, nor does "they see your ring"
            }
            handler.removeCallbacks(this)
            handler.postDelayed(this, if (Live.helper && Live.pictures) LiveShot.EVERY_MS else if (Live.helper) LiveLook.HERE_MS else LiveLook.WAIT_MS)
        }
    }
    private fun liveSoon(ms: Long) { handler.removeCallbacks(liveRun); handler.postDelayed(liveRun, ms) }
    // Sends the words, if there are new ones, and gets what the helper points at. v0.179: with pictures the line stays open for it, and it is there at once.
    private fun livePoll(lid: String, send: JSONObject?) {
        val wait = if (livePics() && Live.helper && send == null && !(liveHeld && liveTold < Live.shown)) LiveShot.WAIT_S else 0.0
        liveAskedAt = System.currentTimeMillis(); liveTold = Live.shown
        if (wait > 0) liveHeld = true else liveBusy = true
        val key = Live.key; val last = Live.lastPoint; val iid = Server.installId(this); val from = System.currentTimeMillis(); val n = if (send != null) liveSeq.incrementAndGet() else 0
        Thread {
            val r = Server.liveScreen(lid, key, send, last, iid, wait = wait, seq = n)
            handler.post {
                if (wait > 0) liveHeld = false else liveBusy = false
                if (Live.id != lid) return@post
                if (r.ended) { liveStop(false, "Live help has ended."); return@post }
                if (!r.ok) { if (send != null) liveLastSent = null; liveTold = 0; return@post }
                if (r.helper != Live.helper) { Live.helper = r.helper; if (r.helper) { liveLastSent = null; livePicText = null; liveThumb = null; liveDrawn = null; livePicClean = false; liveHid = false; liveSoon(0) }; liveHere() }
                val p = r.point
                if (p != null && p.optInt("id") > Live.lastPoint) { Live.lastPoint = p.optInt("id"); showLivePoint(p) }
                if (wait > 0 && Live.helper && (p != null || System.currentTimeMillis() - from > LiveShot.HELD_MS)) livePoll(lid, null)   // an older server does not wait: at the next look, then
            }
        }.start()
    }

    // ---- v0.177: the screen itself, for the helper. A picture is taken only when something changed, checked before and after for what must
    // never be seen, painted over, made small, and sent with the words that belong to it. All off the thread that draws the ring. ----
    private fun liveSize(): Pair<Int, Int> {   // the whole screen, as in a picture of it
        if (Build.VERSION.SDK_INT >= 30) wm?.maximumWindowMetrics?.bounds?.let { return it.width() to it.height() }
        val d = android.util.DisplayMetrics(); @Suppress("DEPRECATION") wm?.defaultDisplay?.getRealMetrics(d)
        return if (d.widthPixels > 0) d.widthPixels to d.heightPixels else resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
    }
    // What was found on the screen. rects: to paint over; front: the parts that could be checked; full: that is the whole screen. no: no picture of it.
    private enum class LiveNo { PRIVATE, NOT_NOW }
    private class LiveSeen(val no: LiveNo?, val rects: List<Rect> = emptyList(), val front: List<Rect> = emptyList(), val full: Boolean = false, val loose: Map<Rect, List<Rect>> = emptyMap(), val page: Boolean = false, val known: Boolean = false) {   // page (0.14): one window, as large as the screen, of a part of Android that often only lies over an app; known: enough of it can be read
          // loose (0.7): only its words are painted over (LiveShot.ink), and what lies over it
        fun same(o: LiveSeen) = no == o.no && rects == o.rects && full == o.full && (full || front == o.front)
    }
    // Every window on the screen is checked. v0.179: an app that is just opening cannot be yet: not now, which is not "private".
    private fun liveCover(): LiveSeen {
        var pages = 0; var apps = 0; var known = false
        val out = ArrayList<Rect>(); val loose = HashMap<Rect, List<Rect>>(); val front = ArrayList<Rect>(); var full = false; val ws = try { windows } catch (_: Exception) { null } ?: return LiveSeen(LiveNo.NOT_NOW)
        if (ws.isEmpty()) return LiveSeen(LiveNo.NOT_NOW)
        val (sw, sh) = liveSize(); val all = Rect(0, 0, sw, sh); val dens = resources.displayMetrics.density
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val app = w.type == AccessibilityWindowInfo.TYPE_APPLICATION
            val root = w.root ?: if (app) return LiveSeen(LiveNo.NOT_NOW) else continue
            val pkg = root.packageName?.toString() ?: ""
            if (pkg == packageName) return LiveSeen(if (Live.answering || Live.closing) LiveNo.NOT_NOW else LiveNo.PRIVATE)
            val nodes = ArrayList<AccessibilityNodeInfo>(); val spot = ArrayList<Int>(); val tree = LiveTree(); val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root); tree.add(-1, 0, root); var at = 0
            while (q.isNotEmpty()) {
                if (nodes.size > LiveShot.MOST) return LiveSeen(LiveNo.NOT_NOW)
                val n = q.removeFirst(); if (n.isVisibleToUser) { nodes.add(n); spot.add(at) }
                for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it); tree.add(at, i, it) }
                at++
            }
            // The buttons that lie over this one, and are drawn after it
            fun over(k: Int, r: Rect): List<Rect> = nodes.indices.mapNotNull { j -> if (j != k && nodes[j].isClickable) Rect().also { nodes[j].getBoundsInScreen(it) }.takeIf { Rect.intersects(it, r) && it.width().toLong() * it.height() < sw.toLong() * sh / 4 && tree.later(spot[k], spot[j]) } else null }
            if (livePrivate(pkg, nodes, w, sh)) return LiveSeen(LiveNo.PRIVATE)
            val part = Rect(); root.getBoundsInScreen(part)
            if (app && !LiveShot.seeThrough(pkg) && LiveShot.wholeScreen(part.left, part.top, part.right, part.bottom, sw, sh)) { full = true; front.add(part) }
            else if (part.intersect(all)) {   // a menu, a pop-up, a question: only what it shows itself. Its window is wider, and the page shows through beside it.
                val own = Rect(); val r = Rect()
                for (n in nodes) if (!n.text.isNullOrBlank() || !n.contentDescription.isNullOrBlank() || n.isClickable) { n.getBoundsInScreen(r); if (r.width().toLong() * r.height() < sw.toLong() * sh * 85 / 100) own.union(r) }
                if (own.intersect(part)) front.add(own)
                if (app && LiveShot.seeThrough(pkg) && LiveShot.wholeScreen(part.left, part.top, part.right, part.bottom, sw, sh)) { pages++; known = LiveShot.known(nodes.count { !it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank() }, livePages[w.id] ?: "") }
            }
            if (app) apps++
            for ((k, n) in nodes.withIndex()) {
                val t = n.text?.toString() ?: ""; val r = Rect(); n.getBoundsInScreen(r); if (r.isEmpty) continue
                if (LiveShot.oneDigit(t, n.isEditable)) { out.add(r); continue }
                if (t.isNotEmpty()) for (at in LiveShot.cover(t, n.isEditable)) out.add(letters(n, at, t.length) ?: r.also { loose[it] = over(k, it) })
                else { val c = n.contentDescription?.toString() ?: ""; if (c.isNotEmpty() && n.childCount == 0 && LiveShot.cover(c).isNotEmpty() && !LiveShot.onlyIcon(r.width(), r.height(), dens)) { out.add(r); loose[r] = over(k, r) } }
            }
        }
        return LiveSeen(null, out, front, full, loose, pages == 1 && apps == 1, known)
    }
    // Which of two parts of a page is drawn later, and so lies over the other? Not when one is inside the other.
    private class LiveTree {
        private val up = ArrayList<Int>(); private val nr = ArrayList<Int>(); private val drawn = ArrayList<Int>(); private val deep = ArrayList<Int>()
        fun add(parent: Int, i: Int, n: AccessibilityNodeInfo) { up.add(parent); nr.add(i); drawn.add(n.drawingOrder); deep.add(if (parent < 0) 0 else deep[parent] + 1) }
        fun later(a: Int, b: Int): Boolean {
            var i = a; var j = b; while (deep[i] > deep[j]) i = up[i]; while (deep[j] > deep[i]) j = up[j]
            if (i == j) return false
            while (up[i] != up[j]) { i = up[i]; j = up[j] }
            return if (drawn[i] > 0 && drawn[j] > 0 && drawn[i] != drawn[j]) drawn[j] > drawn[i] else nr[j] > nr[i]
        }
    }
    // Where these letters are on the screen, when the app can say (Android 8 and later); null: the whole text is painted over
    private fun letters(n: AccessibilityNodeInfo, at: IntRange, all: Int): Rect? {
        if (Build.VERSION.SDK_INT < 26 || at.last - at.first + 1 >= all || AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY !in n.availableExtraData) return null
        return try {
            val a = android.os.Bundle(); a.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, at.first); a.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, at.last - at.first + 1)
            if (!n.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, a)) return null
            @Suppress("DEPRECATION") val rs = n.extras.getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY) ?: return null
            if (rs.size != at.last - at.first + 1 || rs.any { it == null }) return null   // some letters are not known: all of it
            val u = android.graphics.RectF(rs[0] as android.graphics.RectF); rs.forEach { u.union(it as android.graphics.RectF) }
            if (u.width() < 4 || u.height() < 4) null else Rect(u.left.toInt() - 6, u.top.toInt() - 4, u.right.toInt() + 7, u.bottom.toInt() + 5)
        } catch (_: Exception) { null }
    }
    private fun livePrivate(pkg: String, nodes: List<AccessibilityNodeInfo>, w: android.view.accessibility.AccessibilityWindowInfo?, sh: Int): Boolean {
        if (sensitive(pkg, nodes) || LiveShot.moneyPage(nodes.mapNotNull { (it.text ?: it.contentDescription)?.toString() })) return true
        // Newer Android may give a pop-up's window the size of the whole screen: the smaller of the two counts
        val r = Rect(); nodes.firstOrNull()?.getBoundsInScreen(r); val o = Rect(); w?.getBoundsInScreen(o); val h = if (w == null || r.height() in 1 until o.height()) r.height() else o.height()
        return LiveShot.networkMenu(pkg, h, sh, nodes.any { it.isCheckable })
    }
    // v0.179: the last checked picture of a whole screen (what is behind a menu is taken from it), and how the painted places looked
    private var liveBase: Bitmap? = null; private var liveStuck: List<Pair<Rect, IntArray>> = emptyList(); private var liveLoose: Set<Rect> = emptySet()
    private fun grey(px: IntArray) = IntArray(px.size) { i -> val x = px[i]; ((x shr 16 and 255) * 3 + (x shr 8 and 255) * 6 + (x and 255)) / 10 }
    private fun patch(b: Bitmap, r: Rect, f: Float): IntArray? {
        val l = (r.left * f).toInt().coerceIn(0, b.width - 2); val t = (r.top * f).toInt().coerceIn(0, b.height - 2); val w = (r.width() * f).toInt().coerceIn(1, b.width - l); val h = (r.height() * f).toInt().coerceIn(1, b.height - t)
        val px = IntArray(LiveShot.PW * LiveShot.PH); Bitmap.createScaledBitmap(Bitmap.createBitmap(b, l, t, w, h), LiveShot.PW, LiveShot.PH, true).getPixels(px, 0, LiveShot.PW, 0, 0, LiveShot.PW, LiveShot.PH); return grey(px)
    }
    private fun liveItems(o: JSONObject): List<String> = o.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { x -> x.optString("k") + "|" + x.optDouble("x") + "|" + x.optDouble("y") } } } ?: emptyList()
    private fun liveNames(o: JSONObject): Set<String> = o.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { x -> x.optString("t") + "|" + x.optDouble("x") + "|" + x.optDouble("y") } }.toSet() } ?: emptySet()
    // The words of the screen as it is at this moment, and where our own things are, asked from another thread
    private fun liveNow(): Pair<JSONObject, List<Rect>>? {
        val got = java.util.concurrent.LinkedBlockingQueue<java.util.Optional<Pair<JSONObject, List<Rect>>>>()
        handler.post { got.offer(java.util.Optional.ofNullable(try { liveSnapshot()?.let { it to liveOurs() } } catch (_: Exception) { null })) }
        return got.poll(2, java.util.concurrent.TimeUnit.SECONDS)?.orElse(null)
    }
    private fun onScreen(vs: List<View?>) = vs.filterNotNull().filter { it.isShown && it.width > 0 }.map { v -> val at = IntArray(2); v.getLocationOnScreen(at); Rect(at[0], at[1], at[0] + v.width, at[1] + v.height) }
    private fun liveOurs() = onScreen(listOf(labelBox, controls, infoCard))   // our card and buttons: they are a moment later in their place (the buttons make room for the card)
    // A menu or a pop-up is open: only that part is new. Behind it the last checked picture, darker; never what could not be checked.
    private fun livePart(c: android.graphics.Canvas, from: Bitmap, r: Rect, f: Float, round: Float) { val p = android.graphics.Path().apply { addRoundRect(android.graphics.RectF(r.left * f, r.top * f, r.right * f, r.bottom * f), round, round, android.graphics.Path.Direction.CW) }
        c.save(); c.clipPath(p); c.drawBitmap(from, 0f, 0f, null); c.restore() }
    // Our own card and buttons, whole: they lie over everything, also over the paint
    private fun liveOwnParts(c: android.graphics.Canvas, raw: Bitmap, own: List<Rect>, f: Float) = own.forEach { livePart(c, raw, it, f, minOf(minOf(it.width(), it.height()) / 2f, 34 * resources.displayMetrics.density) * f) }
    private fun liveCompose(now: Bitmap, base: Bitmap?, front: List<Rect>, ringAt: Rect?, f: Float): Bitmap {
        val o = Bitmap.createBitmap(now.width, now.height, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(o); val d = resources.displayMetrics.density * f
        if (base != null && base.width == now.width && base.height == now.height) { c.drawBitmap(base, 0f, 0f, null); c.drawColor(0x66000000) } else c.drawColor(0xFF2A3236.toInt())
        // Round it an edge in its own colour: what is really there could be the page behind it, which was not checked
        val edge = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        front.forEach { r -> edge.color = now.getPixel((r.left * f + 2).toInt().coerceIn(0, now.width - 1), (r.top * f + 2).toInt().coerceIn(0, now.height - 1)) or (0xFF shl 24)
            c.drawRoundRect(r.left * f - 8 * d, r.top * f - 8 * d, r.right * f + 8 * d, r.bottom * f + 8 * d, 14 * d, 14 * d, edge) }
        front.forEach { livePart(c, now, it, f, 0f) }
        if (ringAt != null) c.drawRoundRect(ringAt.left * f - 4 * d, ringAt.top * f - 4 * d, ringAt.right * f + 4 * d, ringAt.bottom * f + 4 * d, 12 * d, 12 * d, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE9A23B.toInt(); style = android.graphics.Paint.Style.STROKE; strokeWidth = 4 * d })
        return o
    }
    // 0.7: our own card, ring and buttons lay over what the helper looked for. Android 14 and newer can also give the app's own window, without them. It is only used for the places
    // under ours, and only when it is the same all round them; the picture of the whole screen, and all that is checked and painted in it, stay as they are. false: they stay in the picture.
    private fun liveWindow(): Pair<Bitmap, Rect>? {
        val w = try { windows } catch (_: Exception) { return null }.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.singleOrNull() ?: return null; val at = Rect(); w.getBoundsInScreen(at)
        Live.windowIs?.let { return it()?.let { b -> b to Rect(0, 0, liveSize().first, liveSize().second) } }
        if (Build.VERSION.SDK_INT < 34 || ScreenShare.on) return null
        val got = java.util.concurrent.LinkedBlockingQueue<java.util.Optional<Bitmap>>()
        try {
            takeScreenshotOfWindow(w.id, { it.run() }, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    val b = try { Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
                    try { result.hardwareBuffer.close() } catch (_: Exception) {}
                    got.offer(java.util.Optional.ofNullable(b))
                }
                override fun onFailure(errorCode: Int) { got.offer(java.util.Optional.empty()) }
            })
        } catch (_: Exception) { return null }
        val b = got.poll(2, java.util.concurrent.TimeUnit.SECONDS)?.orElse(null) ?: return null
        return if (Math.abs(b.width - at.width()) <= 2 && Math.abs(b.height - at.height()) <= 2) b to at else null
    }
    private fun liveWithout(s: Bitmap, window: Pair<Bitmap, Rect>, ours: List<Rect>, f: Float): Boolean {
        val app = Bitmap.createBitmap(s.width, s.height, Bitmap.Config.ARGB_8888); val to = window.second
        android.graphics.Canvas(app).drawBitmap(window.first, null, android.graphics.RectF(to.left * f, to.top * f, to.right * f, to.bottom * f), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val shade = (16 * resources.displayMetrics.density * f).toInt(); val edge = maxOf(4, shade / 2)
        val parts = ours.map { Rect((it.left * f).toInt() - shade, (it.top * f).toInt() - shade, (it.right * f).toInt() + shade, (it.bottom * f).toInt() + shade).apply { if (!intersect(0, 0, s.width, s.height)) setEmpty() } }.filter { !it.isEmpty }
        val a = ArrayList<Int>(); val b = ArrayList<Int>()
        for (r in parts) for (y in maxOf(0, r.top - edge) until minOf(s.height, r.bottom + edge) step 2) for (x in maxOf(0, r.left - edge) until minOf(s.width, r.right + edge) step 2) if (parts.none { it.contains(x, y) }) { a.add(s.getPixel(x, y)); b.add(app.getPixel(x, y)) }
        if (parts.isEmpty() || !LiveShot.matches(grey(a.toIntArray()), grey(b.toIntArray()))) return false
        val c = android.graphics.Canvas(s); parts.forEach { c.drawBitmap(app, it, it, null) }; return true
    }
    // Is this window solid, or does the page before show through it? Looked at all over, not under our own things and not at the bars of the phone
    private fun liveOpaque(s: Bitmap, window: Pair<Bitmap, Rect>, ours: List<Rect>, f: Float): Boolean {
        val at = window.second; val w = window.first; val m = (24 * resources.displayMetrics.density * f).toInt(); val own = ours.map { Rect((it.left * f).toInt() - m, (it.top * f).toInt() - m, (it.right * f).toInt() + m, (it.bottom * f).toInt() + m) }
        val alpha = ArrayList<Int>(); val a = ArrayList<Int>(); val b = ArrayList<Int>()
        for (gy in 2..37) for (gx in 1..23) { val x = s.width * gx / 24; val y = s.height * gy / 40; if (own.any { it.contains(x, y) }) continue
            val wx = (x / f).toInt() - at.left; val wy = (y / f).toInt() - at.top; if (wx !in 0 until w.width || wy !in 0 until w.height) continue
            val p = w.getPixel(wx, wy); alpha.add(p ushr 24); a.add(s.getPixel(x, y)); b.add(p) }
        return LiveShot.opaque(alpha.toIntArray(), grey(a.toIntArray()), grey(b.toIntArray()))
    }
    // Is the page we remember what is behind this window?
    private fun liveBehind(base: Bitmap, s: Bitmap, not: List<Rect>, f: Float): Boolean {
        if (base.width != s.width || base.height != s.height) return true
        val (sw, sh) = liveSize(); val was = ArrayList<IntArray>(); val now = ArrayList<IntArray>(); val m = (24 * resources.displayMetrics.density).toInt()
        for (gy in 1..18) for (gx in 0..3) { val r = Rect(sw * gx / 4, sh * gy / 20, sw * (gx + 1) / 4, sh * (gy + 1) / 20); if (not.any { Rect.intersects(Rect(it.left - m, it.top - m, it.right + m, it.bottom + m), r) }) continue
            was.add(patch(base, r, f) ?: continue); now.add(patch(s, r, f) ?: continue) }
        return LiveShot.behind(was, now)
    }
    // 0.14: the helper never sees an old page as if it were this one. Which window is in front, which one they last heard of, and why there was no picture of this one
    private var liveBlind = false; @Volatile private var liveBlindAt = 0L; @Volatile private var liveWhy = ""; private var liveSeenWin = -1; private var liveNewWin = -1; private var liveNewAt = 0L; private var liveToldWin = -1
    private val livePages = java.util.concurrent.ConcurrentHashMap<Int, String>(); private var liveApp = ""   // what the page in a window is called in its app, as the phone tells when it opens; the app they are in, also while a part of Android lies over it
    private fun liveFrontId(): Int = try { windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.let { l -> (l.firstOrNull { it.isActive } ?: l.maxByOrNull { it.layer })?.id ?: -1 } } catch (_: Exception) { -1 }
    private fun liveSeen(win: Int) { liveSeenWin = win; liveToldWin = -1 }
    private fun liveNotShown(app: String) = JSONObject().put("private", true).put("blind", true).put("app", app).put("why", liveWhy)
    private fun liveStuckNow(): Boolean {
        val front = liveFrontId(); val now = System.currentTimeMillis(); if (front < 0 || front == liveSeenWin || liveUpAt > 0) { liveNewWin = -1; return false }
        if (front != liveNewWin) { liveNewWin = front; liveNewAt = now; return false }
        return front != liveToldWin && now - liveNewAt > LiveShot.STUCK_MS
    }
    // One place to paint over: its words, or all of it
    private fun livePaint(c: android.graphics.Canvas, s: Bitmap, r: Rect, over: List<Rect>?, own: List<Rect>, f: Float, p: android.graphics.Paint) {
        val at = Rect((r.left * f).toInt(), (r.top * f).toInt(), (r.right * f).toInt() + 1, (r.bottom * f).toInt() + 1)
        if (over != null && at.intersect(0, 0, s.width, s.height)) {
            val px = IntArray(at.width() * at.height()); s.getPixels(px, 0, at.width(), at.left, at.top, at.width(), at.height())
            fun here(it: Rect, more: Int = 0) = intArrayOf((it.left * f).toInt() - at.left - more, (it.top * f).toInt() - at.top - more, (it.right * f).toInt() + 1 - at.left + more, (it.bottom * f).toInt() + 1 - at.top + more)
            val ours = own.map { here(it, (12 * resources.displayMetrics.density * f).toInt()) }; val ink = LiveShot.ink(px, at.width(), over.map { here(it) }, ours)   // with the shadow round ours
            if (ink != null) {
                val plain = android.graphics.Paint().apply { color = ink.back or (0xFF shl 24) }; c.save(); c.clipRect(at); ours.forEach { c.drawRect(at.left + it[0].toFloat(), at.top + it[1].toFloat(), at.left + it[2].toFloat(), at.top + it[3].toFloat(), plain) }; c.restore()
                ink.pieces.forEach { c.drawRoundRect(at.left + it[0] - 2f, at.top + it[1] - 2f, at.left + it[2] + 2f, at.top + it[3] + 2f, 5f, 5f, p) }; return }
        }
        c.drawRoundRect(r.left * f - 1, r.top * f - 1, r.right * f + 1, r.bottom * f + 1, 6f, 6f, p)
    }
    // 0.9: on a slow network the words of a new page go before its picture. Never from a private page, or a menu over one (liveHid): that is known only when a picture is made.
    private fun liveWords(lid: String, snap: JSONObject) {
        if (!Live.sameThere || liveHid) return
        val now = liveNames(snap); if (!LiveShot.wordsFirst(liveTook, liveDrawn, now)) return
        liveDrawn = now; livePicClean = false; val key = Live.key; val last = Live.lastPoint; val iid = Server.installId(this); val n = liveSeq.incrementAndGet()
        Thread {
            val r = Server.liveScreen(lid, key, snap, last, iid, coming = true, seq = n)
            handler.post { val p = r.point; if (Live.id == lid && p != null && p.optInt("id") > Live.lastPoint) { Live.lastPoint = p.optInt("id"); showLivePoint(p) } }
        }.start()
    }
    private fun livePicture(lid: String, snap: JSONObject, text: String) {
        val now = System.currentTimeMillis()
        val own = liveOurs(); val ours = "${Guides.onRing}|${Guides.onCard}|$own"; val words = text != livePicText
        val gap = if ((ours != liveOurs || words) && liveInARow < LiveShot.BUSY && Build.VERSION.SDK_INT != 30) LiveShot.HURRY_MS else LiveShot.gap(liveInARow)   // Android 11 itself gives one picture a second
        if (livePicBusy || now - liveShotAt < gap) return
        val better = liveThumb != null && liveSmall < livePicSize   // the network is quick after all: the same page once more, sharper
        if (!better && !liveDirty && !words && ours == liveOurs && now - liveShotAt < LiveShot.LOOK_MS) return
        livePicBusy = true; liveDirty = false; liveShotAt = now; val seq = liveSeq.incrementAndGet(); val prev = liveThumb; val wasClean = livePicClean; val small0 = liveSmall; val (wide, good) = LiveShot.SIZES[small0]; var sameShot = false; var took = 0L
        val (sw, sh) = liveSize(); val was = if (ours == liveOurs && !words) liveThumb else null
        val mine = onScreen(listOf(labelBox, controls, dbg, ring, swipe)).map { intArrayOf(it.left * LiveShot.TW / sw - 1, it.top * LiveShot.TH / sh - 1, it.right * LiveShot.TW / sw + 1, it.bottom * LiveShot.TH / sh + 1) }
        val ourAll = if (Live.ringThere) onScreen(listOf(labelBox, controls, dbg, ring, swipe, infoCard)) else null; val ringAt = Guides.onRing?.let { Rect(it) }
        val key = Live.key; val last = Live.lastPoint; val iid = Server.installId(this); val hid = liveHid; val base = liveBase; val stuck = liveStuck; val wasLoose = liveLoose; val wasBlind = liveBlind; val front = liveFrontId(); var nowLoose: Set<Rect>? = null
        Thread {
            var pic = ""; var thumb: IntArray? = null; var hidden = false; var same = false; var fresh = snap; var newBase: Bitmap? = null; var newStuck: List<Pair<Rect, IntArray>>? = null; var clean = false; var blind = false; var wait = false
            try {
                val before = liveCover(); if (before.no == LiveNo.PRIVATE) hidden = true
                else if (before.no != null) liveWhy = "windows" else (liveBitmap() ?: run { liveWhy = "picture"; null })?.let { b ->
                    val app = if (ourAll != null && before.full && ourAll.isNotEmpty() || before.page) liveWindow() else null
                    // Something moved while it was taken: a number could be beside its paint. Not this one, then.
                    val after = liveCover(); if (after.no == LiveNo.PRIVATE) { hidden = true; return@let }
                    val h = b.height * LiveShot.WIDTH / b.width; val s = Bitmap.createScaledBitmap(b, LiveShot.WIDTH, h, true).copy(Bitmap.Config.ARGB_8888, true); val f = LiveShot.WIDTH / sw.toFloat()   // from places on the screen to places in the picture
                    val around = (ourAll ?: own) + listOfNotNull(ringAt)
                    val solid = before.page && after.page && app != null && liveOpaque(s, app, around, f); val full = before.full || solid && before.known
                    if (!after.same(before) && !(full && !before.full && after.rects == before.rects)) { liveWhy = "moved"; return@let }
                    // A menu over a private page: Android tells only of the menu, and the page behind it is still private
                    if (!full && hid) { hidden = true; return@let }
                    // 0.14: a page of Google's own part of the phone, and not the one before behind it
                    val lie = !full && before.page && (solid || base != null && !liveBehind(base, s, before.front + around, f))
                    if (lie && before.front.sumOf { it.width().toLong() * it.height() } < sw.toLong() * sh * LiveShot.SMALL) {
                        if (liveBlindAt == 0L) liveBlindAt = now
                        liveWhy = if (solid) "unread" else "other"; if (now - liveBlindAt > LiveShot.BLIND_MS) { hidden = true; blind = true } else wait = true
                        return@let
                    }
                    liveBlindAt = 0L
                    val (then, ownNow) = liveNow() ?: run { liveWhy = "nothing"; return@let }
                    if (then.optBoolean("private")) { hidden = true; return@let }
                    if (ownNow != own) { liveWhy = "ours"; return@let }   // 0.7: half of our buttons was painted over, and it stayed so
                    if (!LiveShot.steady(liveItems(snap), liveItems(then))) { liveWhy = "unsteady"; return@let }   // the page was still moving: the buttons would not be where the picture has them
                    fresh = then
                    clean = ourAll != null && full && (ourAll.isEmpty() || app != null && liveWithout(s, app, ourAll, f))
                    // What was painted over a moment ago and looks the same now, though nobody told of it (it shows through a window over it)
                    val still = stuck.filter { (r, p) -> before.rects.none { Rect.intersects(it, r) } && patch(s, r, f)?.let { LiveShot.alike(p, it) } == true }
                    if (full) nowLoose = before.loose.keys + still.map { it.first }.filter { it in wasLoose }
                    if (full) newStuck = still + before.rects.take(60).mapNotNull { r -> patch(s, r, f)?.let { r to it } }
                    val out = s.copy(Bitmap.Config.ARGB_8888, true)
                    val c = android.graphics.Canvas(out); val p = android.graphics.Paint().apply { color = 0xFF3A4A4F.toInt() }
                    for (r in before.rects + still.map { it.first }) livePaint(c, s, r, if (r in before.loose) before.loose[r] else if (r in wasLoose) emptyList() else null, if (clean) emptyList() else own, f, p)
                    val show = if (full) out else liveCompose(out, if (lie) null else base, before.front, ringAt, f)
                    if (full) newBase = out.copy(Bitmap.Config.ARGB_8888, false)   // without our own card, which may be gone or elsewhere by then
                    if (!clean) liveOwnParts(android.graphics.Canvas(show), s, own, f)
                    val px = IntArray(LiveShot.TW * LiveShot.TH); Bitmap.createScaledBitmap(show, LiveShot.TW, LiveShot.TH, true).getPixels(px, 0, LiveShot.TW, 0, 0, LiveShot.TW, LiveShot.TH)
                    val t = grey(px); thumb = t
                    if (!better && !LiveShot.changed(was, t, mine)) { same = true; return@let }
                    if (!better && Live.sameThere && LiveShot.still(clean, wasClean, words, prev, t)) { sameShot = true; return@let }
                    val o = java.io.ByteArrayOutputStream(); val small = if (wide < LiveShot.WIDTH) Bitmap.createScaledBitmap(show, wide, show.height * wide / LiveShot.WIDTH, true) else show; small.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP, good, o)
                    pic = android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)
                }
            } catch (_: Exception) { liveWhy = "error" } catch (_: OutOfMemoryError) { liveWhy = "memory" }
            if (wait || blind && wasBlind || hidden && hid) same = true   // they know already
            // Without our own ring in the picture, the page is told where it is
            val send = if (!clean) fresh else JSONObject(fresh.toString()).put("clean", true).apply { ringAt?.let { put("ring", JSONArray().put(LiveShot.part(it.left / sw.toFloat())).put(LiveShot.part(it.top / sh.toFloat())).put(LiveShot.part(it.width() / sw.toFloat())).put(LiveShot.part(it.height() / sh.toFloat()))) } }
            val r = if (same) null else if (hidden) Server.liveScreen(lid, key, if (blind) liveNotShown(snap.optString("app")) else JSONObject().put("private", true).put("app", snap.optString("app")), last, iid, seq = liveSeq.incrementAndGet())
                else if (sameShot && Live.id == lid) Server.liveScreen(lid, key, send, last, iid, same = true, seq = seq)
                else if (pic.isNotEmpty() && Live.id == lid && Live.pictures) { val from = System.currentTimeMillis(); liveUpAt = from; Server.liveScreen(lid, key, send, last, iid, pic, seq = seq, took = liveTook).also { took = maxOf(1L, System.currentTimeMillis() - from); liveUpAt = 0L } } else null
            handler.post {
                livePicBusy = false
                if (Live.id != lid) return@post
                if (took > 0) { liveTook = if (r?.ok == true) took else maxOf(took, LiveShot.SLOW_NET + 1); liveSmall = LiveShot.size(liveSmall, liveTook); if (took > 2 * LiveShot.SLOW_NET) Server.race() }
                if (r?.again == true) { livePicClean = false; liveThumb = null; livePicText = null; liveDirty = true; liveSoon(LiveShot.HURRY_MS); return@post }
                if (same && !wait || r?.ok == true) liveSeen(front)
                if (hidden) { liveBase = null; liveStuck = emptyList() } else { newBase?.let { liveBase = it }; newStuck?.let { liveStuck = it }; nowLoose?.let { liveLoose = it } }
                if (same) { liveInARow = 0; liveFails = 0; return@post }
                if (r == null && Live.answering) { liveDirty = true; livePicText = null; return@post }   // v0.180: not a picture that did not work
                if (r == null || !r.ok) {   // not this time: soon again; the words, after a few that did not work
                    if (r?.ended == true) { liveStop(false, "Live help has ended."); return@post }
                    liveDirty = true; livePicText = null
                    if (r == null && ++liveFails == LiveShot.TRIES && !liveToldNo) { liveToldNo = true; liveNote(LiveShot.NO_PICTURES) }
                    liveSoon(LiveShot.HURRY_MS); return@post
                }
                liveHid = hidden && !blind; liveBlind = blind; liveFails = 0; liveInARow++; livePicText = if (hidden && !blind) null else fresh.toString(); liveThumb = thumb; liveOurs = ours; liveLastSent = null; if (took > 0) livePicSize = small0
                if (hidden || liveSeq.get() == seq) { livePicClean = clean && !hidden; liveDrawn = if (hidden) null else liveNames(fresh) } else livePicText = null   // the words of the next page went meanwhile: its picture now
                r.point?.let { p -> if (p.optInt("id") > Live.lastPoint) { Live.lastPoint = p.optInt("id"); showLivePoint(p) } }
            }
        }.start()
    }
    // A picture of the screen (Android 11 and later), waited for on this thread; null: the phone gave none
    private fun liveBitmap(): Bitmap? {
        if (ScreenShare.on) return ScreenShare.bitmap()
        if (Build.VERSION.SDK_INT < 30 || ScreenShare.force) return null
        val got = java.util.concurrent.LinkedBlockingQueue<java.util.Optional<Bitmap>>()
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, { it.run() }, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    val b = try { Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
                    try { result.hardwareBuffer.close() } catch (_: Exception) {}
                    got.offer(java.util.Optional.ofNullable(b))
                }
                override fun onFailure(errorCode: Int) { got.offer(java.util.Optional.empty()) }
            })
        } catch (_: Exception) { return null }
        return got.poll(4, java.util.concurrent.TimeUnit.SECONDS)?.orElse(null)
    }

    // 0.7: buttons that slide or grow into their place (the menu of Google Drive's "+") were remembered where they began, so the helper's tap on "Scan" went to the file behind it. While a
    // page moves, and once more after it, the phone asks again where everything is.
    private var liveMovedAt = 0L; private var liveFreshAt = 0L; private var liveFew = false
    private fun liveFresh() {
        val now = System.currentTimeMillis(); if (now - liveMovedAt > 3500 && !(liveFew && now - liveFreshAt > 2000) || now - liveFreshAt < 900) return   // liveFew (0.14): what we know of this page is so little that it may be from before it was ready
        liveFreshAt = now
        try { if (Build.VERSION.SDK_INT >= 33) clearCache() else rootInActiveWindow?.let { r -> candidates(r).filter { it.isClickable }.take(40).forEach { it.refresh() } } } catch (_: Exception) {}
    }
    // This screen as boxes of words, in fractions of the screen, for the helper's page.
    private fun liveSnapshot(): JSONObject? {
        if (Live.answering) return null   // v0.180: our panel is in front; what is behind it, a moment later
        liveFresh()
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString() ?: return null
        if (pkg == packageName && Live.closing) return null
        val name = if (LiveShot.seeThrough(pkg) && liveApp.isNotEmpty()) liveApp else screenName(pkg).also { liveApp = if (isHome(pkg)) "Home screen" else if (pkg == packageName) App.name else it }   // 0.14: Drive's scanner is not "Google Play services" to anybody
        val over = popupNodes(); val nodes = over + candidates(root); liveFew = nodes.count { !it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank() } < 4
        if (pkg == packageName) liveOwnNow = false
        if (pkg == packageName || sensitive(pkg, nodes)) return JSONObject().put("private", true).put("app", if (pkg == packageName) App.name else name)
        if (livePrivate(pkg, nodes, null, liveSize().second)) return JSONObject().put("private", true).put("app", name)   // v0.177: *115#, a page that asks for a PIN or shows a balance
        // v0.171: the link was opened on this phone itself: the screen would show inside itself, again and again
        liveOwnNow = LiveLook.ownPage(nodes.map { txt(it) }, nodes.filter { it.className?.toString()?.contains("WebView") == true }.map { txt(it) })
        if (!liveOwnNow) liveOwnSaid = false else { liveOwn(); return JSONObject().put("private", true).put("app", "your own page") }
        val sw = liveSize().first.toFloat(); val sh = liveSize().second.toFloat()
        val items = JSONArray(); val whole = HashMap<String, JSONObject>(); val d = resources.displayMetrics.density
        // 0.14: the buttons that can lie over others
        val lids = nodes.withIndex().filter { (_, n) -> n.isClickable }.map { (i, n) -> Triple(i, n, Rect().also { n.getBoundsInScreen(it) }) }.filter { (_, _, r) -> !r.isEmpty && r.width().toLong() * r.height() < (sw * sh / 8).toLong() }
        for ((at, n) in nodes.withIndex()) {
            if (items.length() >= 150) break
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.width() < 4 || r.height() < 4 || r.bottom <= 0 || r.top >= sh || r.right <= 0 || r.left >= sw) continue
            val box = n.className?.toString()?.contains("EditText") == true
            val sw0 = isSwitchLike(n)
            val t = liveName(n)
            if (t.isEmpty() && !box && !sw0) continue
            val k = when { sw0 -> if (n.isChecked) "on" else "off"; box -> "box"; tappable(n) -> "tap"; else -> "text" }
            var twin: JSONObject? = null; var place = ""
            if (k == "tap") {   // 0.6: the picture and the words of one button are one thing to tap. 0.13: also when one of them has the badge in its name; the short name is the one people see.
                r.set(liveWhole(n, r)); val c = LiveLook.clean(t, 120); place = r.toShortString(); twin = whole[place]
                if (twin != null && LiveLook.same(twin.optString("t"), c)) { if (c.length < twin.optString("t").length) twin.put("t", c); continue }
            }
            if (k != "text" && k != "box") {
                var left: IntArray? = intArrayOf(r.left, r.top, r.right, r.bottom)
                for ((j, o, c) in lids) { val now = left ?: break; if (j == at || c == r || !Rect.intersects(c, r)) continue
                    val rest = LiveLook.free(now, intArrayOf(c.left, c.top, c.right, c.bottom), (14 * d).toInt()); if (rest !== now && (j < over.size && at >= over.size || (j < over.size) == (at < over.size) && liesOver(o, n))) left = rest }
                val rest = left ?: continue; if (t.isNotEmpty()) r.set(rest[0], rest[1], rest[2], rest[3])   // one without a name is found again by its place
            }
            items.put(JSONObject().also { if (k == "tap" && twin == null) whole[place] = it }.put("t", LiveLook.clean(t, 120)).put("k", k)   // v0.176: long numbers do not leave the phone at all
                .put("x", LiveShot.part(r.left / sw)).put("y", LiveShot.part(r.top / sh)).put("w", LiveShot.part(r.width() / sw)).put("h", LiveShot.part(r.height() / sh)))
        }
        return JSONObject().put("app", if (isHome(pkg)) "Home screen" else name).put("ratio", (sh / sw).toDouble()).put("items", items)
    }

    // Is b drawn over a? Not when one is inside the other (as LiveTree.later, for a few buttons only)
    private fun liesOver(b: AccessibilityNodeInfo, a: AccessibilityNodeInfo): Boolean {
        fun line(n: AccessibilityNodeInfo): List<AccessibilityNodeInfo> { val l = ArrayList<AccessibilityNodeInfo>(); var c: AccessibilityNodeInfo? = n; while (c != null && l.size < 60) { l.add(c); c = c.parent }; return l.asReversed() }
        val x = line(a); val y = line(b); var i = 0; while (i < x.size && i < y.size && x[i] == y[i]) i++
        if (i == 0 || i >= x.size || i >= y.size) return false
        val p = x[i].drawingOrder; val q = y[i].drawingOrder; if (p > 0 && q > 0 && p != q) return q > p
        val up = x[i - 1]; for (k in 0 until up.childCount) { val c = up.getChild(k) ?: continue; if (c == x[i]) return true; if (c == y[i]) return false }
        return false
    }
    // quiet: the same again, after they answered: shown, but not said
    private fun showLivePoint(p: JSONObject, quiet: Boolean = false, tries: Int = 0) {
        if (!Live.came) { Live.came = true; Helpers.came(this) }   // only somebody who is there can point, write or speak
        if (Live.answering) { liveLater.add(p); return }   // v0.180: not in front of the panel, and no voice while they speak
        if (p.optInt("voice") > 0) { liveVoice(p, quiet); return }
        if (!quiet) { liveHeard = null; hush() }
        liveJoinCard = false; hideInfo(); livePlace = null; livePoint = p; livePointAt = System.currentTimeMillis(); liveGone = 0; liveTaps = null; livePkg = null; liveBoxIn = false; liveBoxBefore = null
        if (p.optBoolean("spot")) liveSnap(p)
        liveWin = -1; liveWas = null; liveNow = emptySet(); liveSized = null; liveOpen = 0; liveIcon = false; liveCardHere = true
        val at = if (p.has("x")) liveFind(p) else null
        if (at == null && p.has("x") && !quiet && tries < LiveLook.TRIES) {   // 0.13: not found at this moment is not yet "not on this screen"
            hideRing(); hideLabel(); handler.removeCallbacks(liveLook); handler.postDelayed({ if (livePoint === p && Live.id != null && !Live.answering) showLivePoint(p, false, tries + 1) }, LiveLook.TRY_MS); return
        }
        if (at != null) livePkg = liveFront()
        if (at == null) lastNodes = try { popupNodes() + (rootInActiveWindow?.let { candidates(it) } ?: emptyList()) } catch (_: Exception) { emptyList() }   // 0.6: the card goes where it covers fewer buttons ("Well done!" lay on the camera's)
        ringRest = 0L; handler.removeCallbacks(ringBack); imeTop = imeNow()
        if (at != null) show(at) else hideRing()
        liveCard(p, at, quiet)
        if (at != null || !p.has("x")) liveShown(p)
        liveLookSoon(400); if (livePics()) liveSoon(LiveShot.SOON_MS)   // v0.179: the helper sees the ring at once
    }
    // What the card says and where it lies both depend on whether the button is on this screen
    private fun liveCard(p: JSONObject, at: Rect?, quiet: Boolean) {
        val l = Guides.lang; liveCardHere = at != null || !p.has("x")
        val say = p.optString("say").trim().ifEmpty { LiveLook.say(p.optString("label"), liveOnBox || p.optString("label") == LiveLook.TYPED, at != null, l, liveIcon) }
        liveSaid = say; showLabel(say, at != null && at.centerY() > resources.displayMetrics.heightPixels / 2, false, liveWho())
        if (!quiet) { speak(Step(emptyList(), mapOf(l to say), null)); buzz(false) }
    }
    // 0.7: the helper tapped a place on the picture where their page knew of no button, but there is one now: the whole button, with its name
    private fun liveSnap(p: JSONObject) {
        val root = rootInActiveWindow ?: return; val (dw, dh) = liveSize(); val x = ((p.optDouble("x") + p.optDouble("w") / 2) * dw).toInt(); val y = ((p.optDouble("y") + p.optDouble("h") / 2) * dh).toInt()
        val (n, r) = (popupNodes() + candidates(root)).filter { it.isVisibleToUser && tappable(it) && LiveLook.named(liveName(it)) != null }.map { n -> n to liveWhole(n, Rect().also { n.getBoundsInScreen(it) }) }
            .filter { it.second.contains(x, y) && it.second.width().toLong() * it.second.height() < dw.toLong() * dh / 5 }.minByOrNull { it.second.width().toLong() * it.second.height() } ?: return
        p.remove("spot"); p.put("label", LiveLook.clean(liveName(n))).put("x", r.left / dw.toDouble()).put("y", r.top / dh.toDouble()).put("w", r.width() / dw.toDouble()).put("h", r.height() / dh.toDouble())
    }
    // It is on their screen now, or its voice has begun: the helper's page says so without waiting for the next picture (3.8 seconds in the owner's test)
    private fun liveShown(p: JSONObject) { if (p.optInt("id") > Live.shown) { Live.shown = p.optInt("id"); liveSoon(50) } }

    // ---- v0.180: both can speak (LiveVoice; AnswerActivity is the panel to answer) ----
    private var liveIsAway = false; private val liveLater = ArrayList<JSONObject>(); private var liveAskedAt = 0L; private var liveTold = 0
    private var liveHeard: JSONObject? = null; private var liveVoiceNo = 0   // the helper's newest voice note, if nothing came after it; which one is in the file
    private fun liveAnswer(type: Boolean) {
        if (Live.answering) return
        try { startActivity(Intent(this, AnswerActivity::class.java).putExtra(AnswerActivity.TYPE, type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
    private fun liveAway() { if (liveIsAway) return; liveIsAway = true; hush(); hideRing(); hideLabel() }
    private fun liveBack() {
        if (!liveIsAway) return
        liveIsAway = false; liveDirty = true; liveShotAt = 0L
        val came = liveLater.toList(); liveLater.clear()
        val voice = came.lastOrNull()?.takeIf { it.optInt("voice") > 0 }; val at = came.lastOrNull { it.optInt("voice") == 0 }
        if (at != null) showLivePoint(at, voice != null) else livePoint?.let { showLivePoint(it, true) }
        voice?.let { showLivePoint(it) }
    }
    // Neither our own voice nor the helper's: they are going to speak, or something newer came
    private fun hush() { try { tts?.stop() } catch (_: Exception) {}; try { mp?.release() } catch (_: Exception) {}; mp = null; liveFocus(false) }
    @Suppress("DEPRECATION") private fun liveFocus(on: Boolean) { val a = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        try { if (on) a.requestAudioFocus(null, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) else a.abandonAudioFocus(null) } catch (_: Exception) {} }
    private fun liveVoiceFile() = java.io.File(cacheDir, "live_voice")
    // The helper spoke. A ring that is up stays up: "tap this one" is about it.
    private fun liveVoice(p: JSONObject, quiet: Boolean) {
        liveJoinCard = false; hideInfo(); liveHeard = p
        if (livePoint?.has("x") != true || ring?.visibility != View.VISIBLE) { hideRing(); livePoint = p }
        livePointAt = System.currentTimeMillis(); liveLookSoon(400)
        liveSay(LiveVoice.NOTE); if (quiet) return
        buzz(false); val n = p.optInt("voice"); val lid = Live.id ?: return
        if (liveVoiceNo == n && liveVoiceFile().length() > 200) { livePlay(p); return }
        Thread {
            val b = Server.liveVoice(lid, n)
            handler.post {
                if (Live.id != lid || liveHeard !== p) return@post
                if (b == null || b.size <= 200) { liveSay(LiveVoice.NOT_HERE); return@post }
                try { liveVoiceFile().writeBytes(b); liveVoiceNo = n } catch (_: Exception) { liveSay(LiveVoice.NOT_HERE); return@post }
                livePlay(p)
            }
        }.start()
    }
    // v0.181 (the owner's tablet, 29 Dec): the keyboard is known here too, so a card never lies on its keys; when it opens, the card moves up
    private fun liveKeys() {
        val now = imeNow(); if (now == imeTop) return
        imeTop = now; controlsOffKeyboard()
        if (labelBox != null && Guides.onCard.isNotEmpty() && Guides.onCard == liveSaid) showLabel(liveSaid, ring?.visibility == View.VISIBLE && lastTarget.centerY() > resources.displayMetrics.heightPixels / 2, false, if (livePoint != null) liveWho() else "Live help")
    }
    private val liveVoiceGone = Runnable { val p = liveHeard; if (p != null && livePoint === p && mp == null && !Live.answering) liveClear() }   // the first side button still has it
    private fun liveSay(t: String) { liveSaid = t; imeTop = imeNow(); showLabel(t, ring?.visibility == View.VISIBLE && lastTarget.centerY() > resources.displayMetrics.heightPixels / 2, false, liveWho()) }
    private fun livePlay(p: JSONObject) {
        if (Live.answering) { liveLater.add(p); return }
        val a = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        if (a.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0) { liveSay(LiveVoice.NO_SOUND); return }
        hush(); liveFocus(true)
        val m = MediaPlayer()
        try {
            m.setDataSource(liveVoiceFile().absolutePath)
            m.setOnCompletionListener { if (mp === m) { hush(); val was = livePoint; if (was != null && was !== p && !Live.answering) showLivePoint(was, true) else { handler.removeCallbacks(liveVoiceGone); handler.postDelayed(liveVoiceGone, LiveVoice.CARD_MS) } } }   // the ring's own words again; or the card has done its job
            m.prepare(); m.start(); mp = m; liveShown(p)
        } catch (_: Exception) { m.release(); liveFocus(false); liveVoiceNo = 0; liveSay(LiveVoice.NOT_HERE) }
    }
    private fun liveWho() = mapOf("en" to "Your helper", "ny" to "Wokuthandizani", "bem" to "Uwamwafwa")[Guides.lang] ?: "Your helper"

    // v0.171: the same buttons at the side as in every guide, in place of a bar over the top of the app: who is there, say it again, stop.
    // moveControls keeps them off the ring and off the card, so Stop can always be reached.
    private var liveState: LinearLayout? = null
    // Not over ScreenGuide's own pages (they have their own Stop), nor over the list of people while they send the link (LiveLook.side)
    private fun liveSide() {
        val front = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null } ?: return
        if (liveJoinCard && front != packageName) { liveJoinCard = false; hideInfo() }   // they left ScreenGuide: it has done its job
        if (LiveLook.side(front == packageName || Live.answering, Live.helper, System.currentTimeMillis() - maxOf(Live.started, Live.sending))) showLive()
        else if (liveOn) { liveOn = false; liveState = null; hideControls() }
        infoCard?.let { if (liveOn) offThis(it) }
    }
    private fun showLive() {
        if (liveOn && controls != null) return
        val w = wm ?: return
        hideControls()
        val stop = GuideLook.sideButton(this, "close", "Stop", "Stop live help", GuideLook.RUST) { Stats.inc(this, "live_stopped"); liveStop(true) }
        val state = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; liveState = state
        val col = DragLayout(this, { dx, dy -> movePill(dx, dy) }, { dropPill() }).apply { GuideLook.side(this); addView(state); addView(stop) }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        val sp = getSharedPreferences("sg", MODE_PRIVATE); pillManual = sp.contains("pill_y")
        lp.gravity = (if (sp.getString("pill_side", "end") == "start") Gravity.START else Gravity.END) or Gravity.TOP
        lp.x = dp(6); lp.y = sp.getInt("pill_y", dp(150))
        try { w.addView(col, lp); controls = col; liveOn = true } catch (_: Exception) {}
        liveStateDraw()
    }
    private fun liveStateDraw() {
        val box = liveState ?: return; box.removeAllViews()
        val here = Live.helper
        box.addView(GuideLook.sideButton(this, "people", if (here) (if (livePics()) "Watching" else "Here") else "Waiting", if (here) (if (livePics()) "Your helper sees your screen" else "Your helper is here") + ". Tap to hear them again" else "Waiting for your helper", if (here) GuideLook.GREEN else GuideLook.INK) { liveAgain() })
        if (!here) return
        // TapThere 0.3 (the owner, 30 Dec, of Repeat: "is this button important, why can't it be replaced with a text icon, instead of clicking on the mic even if I want to send a text"):
        // two ways to answer, one tap each. What the helper said is heard again with a tap on their card, or on the first button.
        box.addView(GuideLook.sideButton(this, "mic", "Speak", LiveVoice.BY_VOICE, GuideLook.GREEN) { liveAnswer(false) })
        box.addView(GuideLook.sideButton(this, "keys", "Type", LiveVoice.BY_HAND, GuideLook.GREEN) { liveAnswer(true) })
    }
    // Somebody opened the link, or closed it
    private fun liveHere() {
        liveSide(); liveStateDraw()
        if (!Live.helper || liveOwnNow) return
        val first = !Live.came; Live.came = true; if (first) Helpers.came(this)   // v0.183: TapThere's list
        if (!first) return
        val inside = try { rootInActiveWindow?.packageName?.toString() == packageName } catch (_: Exception) { false }
        if (inside && App.help) { }   // v0.183: TapThere's own page says it, with the way to the home screen (HelpHome.here)
        else if (inside) {   // v0.176: the helper sees nothing here: say so, with the way out
            showInfo("Your helper is here", LiveLook.JOINED_HERE, GuideLook.GREEN, listOf("Home screen" to { liveJoinCard = false; hideInfo(); performGlobalAction(GLOBAL_ACTION_HOME); Unit }), false)
            liveJoinCard = true
        } else liveNote(liveJoined())
        speak(Step(emptyList(), mapOf("en" to if (inside) "Your helper is here. " + LiveLook.JOINED_HERE else liveJoined()), null)); buzz(false)
    }
    private fun livePics() = Live.pictures && (Build.VERSION.SDK_INT >= 30 || ScreenShare.on)   // v0.178: older phones by Android's own screen sharing
    private fun liveJoined() = if (livePics()) LiveShot.JOINED else LiveLook.JOINED
    private var liveJoinCard = false
    private fun liveTell() = liveNote(if (Live.helper) liveJoined() else "Waiting for your helper to open the link. You can go on using your phone.")
    private fun liveNote(t: String) {
        if (livePoint != null) return   // never over what the helper just said
        liveSaid = t; imeTop = imeNow(); showLabel(t, false, false, "Live help"); handler.removeCallbacks(liveNoteGone); handler.postDelayed(liveNoteGone, 8000)
    }
    private val liveNoteGone = Runnable { if (Live.id != null && livePoint == null) hideLabel() }
    private fun liveAgain() {
        val p = liveHeard ?: livePoint   // v0.180: their voice again, when that was the last thing they sent
        if (p != null) showLivePoint(p) else if (Live.helper && liveSaid.isNotEmpty()) { liveNote(liveSaid); speak(Step(emptyList(), mapOf(Guides.lang to liveSaid), null)) } else liveTell()
    }
    // The link on this phone itself: said once, with the way to send it
    private fun liveOwn() {
        if (liveOwnSaid) return
        liveOwnSaid = true; hideLabel()
        showInfo("Live help", LiveLook.OWN, GuideLook.GREEN, listOf("Send the link" to { hideInfo(); sendLive() }), false)
    }
    private fun sendLive() {
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Live.message()), "Share with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
    private fun liveStop(tellServer: Boolean, msg: String? = null) {
        val lid = Live.id; val key = Live.key
        if (tellServer && lid != null) { val iid = Server.installId(this); Thread { Server.liveEnd(lid, key, iid) }.start() }
        Live.stop()
        handler.removeCallbacks(liveRun); handler.removeCallbacks(liveLook); handler.removeCallbacks(liveNoteGone)
        if (liveOwnSaid || liveJoinCard) hideInfo()
        liveJoinCard = false
        liveBlind = false; liveBlindAt = 0L; liveWhy = ""; liveSeenWin = -1; liveNewWin = -1; liveToldWin = -1; liveApp = ""; liveFew = false
        liveTook = 0L; liveSmall = LiveShot.FIRST; liveUpAt = 0L; livePicSize = 0; livePicClean = false; liveDrawn = null
        livePicBusy = false; liveThumb = null; liveBase = null; liveStuck = emptyList(); livePicText = null; livePlace = null; liveOurs = ""; liveDirty = true; liveInARow = 0; liveFails = 0; liveShotAt = 0L; liveHid = false; liveToldNo = false
        liveRunning = false; liveBusy = false; liveHeld = false; liveLastSent = null; livePoint = null; liveSaid = ""; liveOwnSaid = false
        if (liveHeard != null) hush(); liveVoiceFile().delete()
        liveIsAway = false; liveLater.clear(); liveAskedAt = 0L; liveTold = 0; liveHeard = null; liveVoiceNo = 0
        if (liveOn) { liveOn = false; liveState = null; hideControls() }
        if (Guides.active == null) { hideRing(); hideLabel() }   // stopped in ScreenGuide a moment ago, and a guide has started since: the ring is the guide's
        if (msg != null) showInfo("Live help", msg, GuideLook.GREEN, emptyList(), false)
    }

    // ---- A card over any app: what a screen says, or what an error means. Buttons, then Close. ----
    private var infoCard: View? = null
    private fun showInfo(title: String, body: String, accent: Int, buttons: List<Pair<String, () -> Unit>>, speakIt: Boolean) {
        hideInfo()
        val w = wm ?: return
        fun btn(t: String, bgc: Int, fg: Int, f: () -> Unit) = TextView(this).apply {
            text = t; textSize = 15.5f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(dp(14), dp(11), dp(14), dp(11)); background = pillBg(bgc)
            setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); f() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(14))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(22).toFloat(); setStroke(dp(2), accent) }
            elevation = dp(10).toFloat()
            addView(TextView(context).apply { text = title; textSize = 18f; setTextColor(accent); typeface = Typeface.DEFAULT_BOLD })
            addView(MaxScroll(context, dp(260)).apply {
                addView(TextView(context).apply { text = body; textSize = 17f; setTextColor(0xFF1A1A1A.toInt()); setPadding(0, dp(8), 0, dp(12)); setLineSpacing(0f, 1.15f) })
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            (buttons + ("Close" to { hideInfo() })).forEachIndexed { i, (t, f) ->
                row.addView(btn(t, if (i == 0 && buttons.isNotEmpty()) accent else 0xFFEDE7DD.toInt(), if (i == 0 && buttons.isNotEmpty()) Color.WHITE else 0xFF1A1A1A.toInt(), f),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) leftMargin = dp(8) })
            }
            addView(row)
        }
        val wrap = FrameLayout(this).apply { setPadding(dp(12), 0, dp(12), dp(12)); addView(card) }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM; lp.y = dp(24)
        try { w.addView(wrap, lp); infoCard = wrap } catch (_: Exception) { return }
        if (liveOn) wrap.post { if (infoCard === wrap && liveOn) offThis(wrap) }   // v0.180 (GitHub's small phone): with Answer the side buttons are longer, and this card lay on Stop
        if (speakIt) speak(Step(emptyList(), mapOf(Guides.lang to body), null))
    }
    private fun hideInfo() { infoCard?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; infoCard = null; try { tts?.stop() } catch (_: Exception) {} }

    // ---- The Read button: a small round button the person can drag anywhere. It reads the screen to them in their
    // language: an English SMS, a form, a letter. Turned on in ScreenGuide's settings. Never on password, bank or money screens.
    private var readBubble: View? = null
    private var readBusy = false
    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "read_button") handler.post { applyReadBubble() }
    }
    private fun applyReadBubble() {
        val on = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("read_button", false)
        if (!on) { readBubble?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; readBubble = null; removeCloseX(); return }
        if (readBubble != null) return
        val w = wm ?: return
        val sp = getSharedPreferences("sg", MODE_PRIVATE)
        val b = DragLayout(this, { dx, dy -> moveBubble(dx, dy); showCloseX(bubbleOverX()) }, {
            hideCloseX()
            val lp = readBubble?.layoutParams as? WindowManager.LayoutParams
            if (bubbleOverX()) closeReadButton()
            else if (lp != null) sp.edit().putInt("read_x", lp.x).putInt("read_y", lp.y).apply()
        }, { readScreen() }).apply {
            gravity = Gravity.CENTER; contentDescription = "Read this screen to me"
            background = GradientDrawable().apply { setColor(0xFF145A3D.toInt()); shape = GradientDrawable.OVAL; setStroke(dp(2), Color.WHITE) }
            elevation = dp(6).toFloat(); alpha = 0.92f
            addView(IconView(context, "speaker", Color.WHITE).apply { layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)) })
        }
        val lp = WindowManager.LayoutParams(dp(52), dp(52), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = sp.getInt("read_x", resources.displayMetrics.widthPixels - dp(64)); lp.y = sp.getInt("read_y", resources.displayMetrics.heightPixels / 2)
        makeCloseX()
        try { w.addView(b, lp); readBubble = b } catch (_: Exception) {}
    }
    // Drag the Read button down to the round X to close it, like a chat head (6 Nov). Where the X is: CloseTarget.
    private var closeX: View? = null
    private fun bubbleOverX(): Boolean {
        val lp = readBubble?.layoutParams as? WindowManager.LayoutParams ?: return false
        val d = resources.displayMetrics
        return CloseTarget.over(lp.x, lp.y, dp(52), d.widthPixels, d.heightPixels, d.density)
    }
    // Made hidden just before the Read button, so the button is always drawn above it while it is dragged
    private fun makeCloseX() {
        val w = wm ?: return
        if (closeX != null) return
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(FrameLayout(context).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xCC1A1A1A.toInt()); setStroke(dp(2), Color.WHITE) }
                addView(IconView(context, "close", Color.WHITE).apply { layoutParams = FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER) })
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
            })
            addView(TextView(context).apply {
                text = "Drop here to close"; textSize = 13f; setTextColor(Color.WHITE); setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply { setColor(0xCC1A1A1A.toInt()); cornerRadius = dp(12).toFloat() }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            })
        }
        val d = resources.displayMetrics
        val (cx, cy) = CloseTarget.centre(d.widthPixels, d.heightPixels, d.density)
        val lp = WindowManager.LayoutParams(dp(160), ViewGroup.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START; lp.x = cx - dp(80); lp.y = cy - dp(32)
        try { w.addView(v, lp); closeX = v } catch (_: Exception) {}
    }
    private fun showCloseX(near: Boolean) {
        val x = closeX as? LinearLayout ?: return
        x.visibility = View.VISIBLE
        val ring = x.getChildAt(0) ?: return
        val k = if (near) 1.25f else 1f
        if (ring.scaleX != k) ring.animate().scaleX(k).scaleY(k).setDuration(120).start()
        (ring.background as? GradientDrawable)?.setColor(if (near) 0xEED32F2F.toInt() else 0xCC1A1A1A.toInt())
    }
    private fun hideCloseX() { closeX?.visibility = View.GONE }
    private fun removeCloseX() { closeX?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; closeX = null }
    private fun closeReadButton() {
        getSharedPreferences("sg", MODE_PRIVATE).edit().putBoolean("read_button", false).apply()   // the listener removes it
        Server.event(this, "extra", "read_off")
        android.widget.Toast.makeText(this, "Read button closed. To bring it back: ScreenGuide, menu, Settings and permissions, Read button.",
            android.widget.Toast.LENGTH_LONG).show()
    }
    private fun moveBubble(dx: Int, dy: Int) {
        val v = readBubble ?: return; val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val d = resources.displayMetrics
        lp.x = (lp.x + dx).coerceIn(0, d.widthPixels - dp(52)); lp.y = (lp.y + dy).coerceIn(dp(24), d.heightPixels - dp(76))
        try { wm?.updateViewLayout(v, lp) } catch (_: Exception) {}
    }
    // Hidden over ScreenGuide itself, and while a guide or a recording has its own buttons up.
    private fun bubbleVisible(pkg: String) {
        val v = readBubble ?: return
        val show = pkg != packageName && Guides.active == null && !Teach.on && Live.id == null
        v.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun readScreen() {
        if (readBusy) return
        val l = Guides.lang
        if (!getSharedPreferences("sg", MODE_PRIVATE).getBoolean("smart_ok", false) || !Server.configured) {
            showInfo("Read this screen", "Open ScreenGuide and turn on Smart guide (menu, Settings) to use the Read button.", 0xFF145A3D.toInt(), emptyList(), false); return
        }
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: ""
        if (pkg == packageName) return
        val nodes = candidates(root)
        if (sensitive(pkg, nodes)) {
            showInfo("Read this screen", "For your safety I don't read password, bank or mobile money screens. Ask someone you trust.", 0xFF145A3D.toInt(), emptyList(), true); return
        }
        // Words in reading order: top to bottom, then left to right. Long numbers never leave the phone.
        val seen = HashSet<String>()
        val words = nodes.filter { !it.isPassword }.mapNotNull { n ->
            val t = (n.text ?: n.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val r = Rect(); n.getBoundsInScreen(r); Triple(r.top / dp(12), r.left, t)
        }.sortedWith(compareBy<Triple<Int, Int, String>>({ it.first }, { it.second })).map { Numbers.hide(it.third, "[number]") }
            .filter { seen.add(it) }.take(120)
        if (words.isEmpty()) { showInfo("Read this screen", "I can't find any words on this screen.", 0xFF145A3D.toInt(), emptyList(), true); return }
        readBusy = true; Stats.inc(this, "screens_read")
        showInfo("Reading…", "Looking at the words on your screen.", 0xFF145A3D.toInt(), emptyList(), false)
        val app = screenName(pkg); val id = Server.installId(this)
        Thread {
            val r = Server.read(words, l, app, id)
            handler.post {
                readBusy = false
                if (r.first == null) { showInfo("Read this screen", r.second, 0xFF145A3D.toInt(), emptyList(), false); return@post }
                val text = r.first ?: ""
                showInfo("This screen says", text, 0xFF145A3D.toInt(), listOf("Read again" to { speak(Step(emptyList(), mapOf(Guides.lang to text), null)) }), true)
            }
        }.start()
    }

    // ---- Error messages explained (turned on in ScreenGuide's settings; on this phone only, nothing is sent) ----
    // Short words in a pop-up or a line on screen, matched here, never sent anywhere. Not in chats (a friend writing
    // "no internet" is not an error) and not inside money apps. Each one at most once every 6 hours.
    private class ErrorTip(val id: String, val rx: Regex, val say: Map<String, String>, val fixGuide: String? = null, val fixGoal: String? = null)
    private fun tip(id: String, rx: String, en: String, ny: String, bem: String, guide: String? = null, goal: String? = null) =
        ErrorTip(id, Regex(rx, RegexOption.IGNORE_CASE), mapOf("en" to en, "ny" to ny, "bem" to bem), guide, goal)
    private val errorTips = listOf(
        tip("storage", Trouble.STORAGE,   // the same words stop an install in a guide (Trouble.installProblem)
            "Your phone is full. Delete things you don't need, like old videos, to make space.",
            "Foni yanu yadzaza. Chotsani zinthu zimene simukuzifuna, monga makanema akale, kuti mupeze malo.",
            "Foni yenu naiisula. Fumyapo ifyo mushilefwaya, nga mavidiyo ya kale, pa kuti mwasanga incende.", goal = "Free up storage space on my phone"),
        tip("internet", Trouble.INTERNET,
            "The phone is not connected to the internet. Turn on mobile data or Wi-Fi, and check that you have bundles.",
            "Foni siyikulumikizidwa ku intaneti. Yatsani mobile data kapena Wi-Fi, ndipo onani ngati muli ndi mabandulo.",
            "Foni taileikatana na intaneti. Shikeni mobile data nangu Wi-Fi, kabili moneni nga muli na mabundles.", guide = "mobile_data"),
        // v0.142 (the owner's phone, 28 Nov): the built-in task, never a Smart guide: with no internet the helper cannot be
        // reached ("Waking up the helper" for 42 seconds), and the built-in one says first when Airplane mode is on
        tip("password", "(incorrect|wrong|invalid) (password|pin|passcode|code|otp)|password (is )?(incorrect|wrong)",
            "The password or PIN was not right. Type it again slowly. If you forgot it, look for Forgot password. Never tell anyone your PIN.",
            "Mawu achinsinsi kapena PIN sanali olondola. Lembaninso pang'onopang'ono. Ngati mwaiwala, yang'anani Forgot password. Musauze aliyense PIN yanu.",
            "Password nangu PIN tayali iyalungama. Lembeni na kabili panono panono. Nga mwalaba, fwayeni Forgot password. Mwilaeba umuntu PIN yenu."),
        tip("stuck", "isn'?t responding|is not responding|keeps stopping|has stopped",
            "This app is stuck. Tap Close app, then open it again. If it keeps happening, switch the phone off and on.",
            "Pulogalamuyi yakakamira. Dinani Close app, kenako itsegulenso. Ngati ipitirira, zimitsani foni ndi kuyatsanso.",
            "Iyi app naikakatila. Kandeni Close app, elyo muiisule na kabili. Nga ilecitika fye, shimyeni foni no kuishika na kabili."),
        tip("battery", "battery (is )?(low|running low)|low battery|connect (your |the )?charger",
            "The battery is low. Plug in the charger soon. Battery saver helps it last longer.",
            "Batire yatsala pang'ono. Lumikizani charger posachedwa. Battery saver imathandiza kuti ikhalitse.",
            "Batri yashala panono. Bikeni pa charger nomba line. Battery saver ilaafwa ukuti ikokole.", guide = "battery_saver"),
        tip("update", "update (is )?required|(please )?update (the|this) app|new version (is )?required|app (is )?out of date",   // v0.140: not "must update" (video titles)
            "This app needs a newer version. Update it in the Play Store, then open it again.",
            "Pulogalamuyi ikufunika mtundu watsopano. Ikonzeni mu Play Store, kenako itsegulenso.",
            "Iyi app ilefwaya ukupyanikwa. Ipyanikeni mu Play Store, elyo muiisule na kabili."),   // v0.139: its guide names the app (errorCheck)
        tip("tries", "too many (attempts|tries|requests)|temporarily (locked|blocked)|account (is |has been )?locked",
            "There were too many tries. Wait a while, maybe an hour, then try again slowly.",
            "Mwayesa kambiri. Dikirani kanthawi, mwina ola limodzi, kenako yesaninso pang'onopang'ono.",
            "Mwaesha imiku iingi. Lindeni panono, napamo insa imo, elyo eseshenipo na kabili panono panono."),
        tip("sim", "no sim( card)?|sim card (not detected|missing)|insert (a )?sim|emergency calls only|no service",
            "The phone cannot find the network. Check that the SIM card is in properly, or move to a place with better signal.",
            "Foni sikupeza netiweki. Onani ngati SIM khadi yalowa bwino, kapena pitani kumalo kumene kuli netiweki bwino.",
            "Foni tailesanga network. Moneni nga SIM card yaingila bwino, nangu yeni ku ncende iyo network iliko bwino."),
        tip("balance", "insufficient (balance|funds|airtime|credit)|not enough (balance|airtime|credit)",
            "There is not enough money or airtime for this. Top up first, then try again.",
            "Mulibe ndalama kapena airtime yokwanira. Onjezerani kaye, kenako yesaninso.",
            "Tamwakwata indalama nangu airtime iyakwana. Ikileni pantanshi, elyo eseshenipo na kabili."),
        tip("generic", "something went wrong|an error (has )?occurred|unexpected error",
            "Something did not work. Wait a little, check your internet, then try again.",
            "Chinachake sichinayende. Dikirani pang'ono, onani intaneti yanu, kenako yesaninso.",
            "Cimo tacabombele. Lindeni panono, moneni intaneti yenu, elyo eseshenipo na kabili."))
    private val chatApps = listOf("whatsapp", "telegram", "facebook", "instagram", "messaging", "mms", "messenger", "musically", "twitter", "snapchat", "imo")
    private var errAt = 0L
    private val errSnooze = HashMap<String, Long>()

    private fun errorCheck(e: AccessibilityEvent) {
        val t = e.eventType
        if (t != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && t != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || Guides.active != null || Teach.on || infoCard != null || scamCard != null) return
        if (blockedApps.any { pkg.contains(it, true) } || chatApps.any { pkg.contains(it, true) }) return
        if (!StepNav.errorHere(pkg, e.className?.toString())) return   // v0.140: YouTube, the browser...: pop-ups only
        val now = System.currentTimeMillis()
        if (now - errAt < 2000) return
        if (!getSharedPreferences("sg", MODE_PRIVATE).getBoolean("explain_errors", false)) return
        errAt = now
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        // Error messages are short. Long text is an article or a message about errors, not an error.
        // v0.140: only words really on the screen (a placeholder with no size, like YouTube's hidden "Something went wrong", is not)
        val lines = candidates(root).filter { n -> val r = Rect(); n.getBoundsInScreen(r); r.width() > 0 && r.height() > 0 }
            .mapNotNull { n -> (n.text ?: n.contentDescription)?.toString()?.trim()?.takeIf { it.length in 4..140 } }.take(200)
        val tip = errorTips.firstOrNull { tp -> now >= (errSnooze[tp.id] ?: 0L) && lines.any { tp.rx.containsMatchIn(it) } } ?: return
        errSnooze[tip.id] = now + 6 * 3600_000L
        Stats.inc(this, "error_explained_" + tip.id)
        val l = Guides.lang
        // v0.139: "update" names the app that asked, on the card and in its guide (never "this app": it read as ScreenGuide)
        val app = if (tip.id == "update") Guides.shownName(this, pkg) else null
        val goal = if (tip.id == "update") StepNav.updateGoal(app) else tip.fixGoal
        val fix = if (tip.fixGuide != null || goal != null) listOf("Show me how" to {
            hideInfo()
            try { startActivity(Intent(this, MainActivity::class.java).putExtra("fix_guide", tip.fixGuide).putExtra("fix_goal", goal)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } catch (_: Exception) {}
        }) else listOf("Read to me" to { speak(Step(emptyList(), tip.say, null)) })
        val said = if (tip.id == "update" && l == "en") StepNav.updateSay(app) else tip.say[l] ?: tip.say["en"] ?: ""
        showInfo("What this means", said, 0xFF8A3B05.toInt(), fix, false)
    }

    // ---- Teach: write down each button the person taps, so they can share the task as a guide ----
    private var teachPill: LinearLayout? = null
    private var teachCount: TextView? = null
    private var teachWhy: TextView? = null

    private fun teachEvent(e: AccessibilityEvent) {
        showTeachPill()
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (blockedApps.any { pkg.contains(it, true) }) {   // never in banking or money apps
            if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) { Teach.skipped++; Teach.seen++; Teach.note = Teach.MONEY; updateTeachPill() }
            return
        }
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                if (e.isPassword || e.source?.isPassword == true) return
                Teach.at = Teach.where(pkg, isHome(pkg))   // v0.121: a search screen is home too
                if (e.source?.let { Build.VERSION.SDK_INT >= 26 && it.isShowingHintText } == true) Teach.typedIn("", System.currentTimeMillis())
                else Teach.typedIn(e.text?.joinToString(" ") ?: "", System.currentTimeMillis())
                teachTapUsed = true
                teachClearOfBox()
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                teachClearOfBox()
                // v0.108: a new screen. Once it has settled: was a tap reported for it? If not, work it out (teachScreen).
                if (!pkg.contains("systemui", true) && !pkg.contains("inputmethod", true)) { handler.removeCallbacks(teachScreenRun); teachPending = true; handler.postDelayed(teachScreenRun, 600) }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->   // what is on the screen now (a menu that opened), at most once a second
                if (System.currentTimeMillis() - teachSnapAt > 1000 && !teachPending) teachLook()
                else if (!teachPending) { handler.removeCallbacks(teachLater); handler.postDelayed(teachLater, 1000) }   // v0.171: the last change too: a page that came within the second was never seen, and what they did on it was lost
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                Teach.seen++
                Teach.at = Teach.where(pkg, isHome(pkg))   // v0.118: where this step is (v0.121: a search screen is home too)
                if (System.currentTimeMillis() - teachAskAt < 900) Teach.dropLastAsk()   // the tap was reported after all, a little late
                teachListAsk(now = true)   // v0.169: a list closed a moment ago, and was not asked about yet
                teachTapAt = System.currentTimeMillis(); teachTapUsed = false; teachStepAt = teachTapAt
                Teach.page = web?.takeIf { webPkg == pkg }?.let { TeachWeb.key(it) }; Teach.web = web?.takeIf { webPkg == pkg }?.let { webAddress(it) }   // v0.181
                // v0.101: after a tap that changes the screen (opening an app), the button itself can no longer be read.
                // The tap was dropped then; now its own words are used (the phone sends them with the tap).
                val src = e.source
                if (e.isPassword || src?.isPassword == true) { Teach.note = Teach.SECRET; updateTeachPill(); return }
                val box = (src?.className ?: e.className)?.toString()?.contains("EditText") == true
                val word = if (src != null) teachWord(src, e, box)
                    else if (box) null else Teach.pickWord(null, null, e.text?.joinToString(" "), e.contentDescription?.toString())
                if (box || src != null && isSwitchLike(src)) teachTapUsed = true   // v0.169: these open no page
                if (word == null || Tidy.nothing(word)) { if (!box && web != null && webPkg == pkg) webBlank = e.className?.toString(); Teach.note = Teach.NO_WORDS; updateTeachPill(); if (box) teachClearOfBox(); return }
                if (pkg.contains("systemui", true)) Teach.shade = true
                // v0.120: a button whose only words are its name for TalkBack (an icon) is kept as one
                val icon = src != null && !box && src.text.isNullOrBlank() && word == src.contentDescription?.toString()?.trim()
                if (!box && !(src != null && isSwitchLike(src))) webTold = true   // v0.181: this tap opened the next page, if one comes
                if (Teach.tap(word, src != null && isSwitchLike(src), box, icon, System.currentTimeMillis())) {
                    teachShow()
                    try { teachPill?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) } catch (_: Exception) {}
                }
                updateTeachPill()
                if (box) teachClearOfBox()
            }
        }
    }

    // ---- v0.108: taps the phone does not report, worked out from the screen (the rules are in Teach) ----
    private var teachTapAt = 0L; private var teachAskAt = 0L; private var teachSnapAt = 0L
    private var teachPkg = ""; private var teachButtons: List<String> = emptyList(); private var teachSig = ""
    private val teachScreenRun = Runnable { teachScreen() }
    private fun teachRead(): Triple<String, List<AccessibilityNodeInfo>, Boolean>? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString() ?: return null
        if (pkg == packageName || blockedApps.any { pkg.contains(it, true) }) return null     // never in money apps
        val nodes = withOtherWindows(popupNodes() + candidates(root))
        return Triple(pkg, nodes, nodes.any { it.isPassword })
    }
    // Remember what can be tapped on this screen, for the question "What did you tap here?"
    private fun teachSnap(): Triple<String, List<AccessibilityNodeInfo>, Boolean>? {
        val now = teachRead() ?: return null
        teachSnapAt = System.currentTimeMillis()
        val old = Triple(teachPkg, teachButtons, teachSig)
        if (now.third) { teachPkg = now.first; teachButtons = emptyList(); teachSig = "secret"; teachPages.clear(); return now }   // a password screen: nothing kept
        teachPkg = now.first
        teachButtons = now.second.filter { tappable(it) }.map { txt(it) }.filter { it.isNotEmpty() && it.length <= 30 }.distinct().take(40)
        teachSig = now.first + "|" + teachButtons.take(12).joinToString("|")
        teachWebLook(now.first, now.second)
        if (old.third != teachSig) { teachBefore = old; teachNewAt = teachSnapAt }
        teachWindow()
        if (teachPages.lastOrNull() != teachButtons) { teachPages.add(teachButtons); while (teachPages.size > 6) teachPages.removeAt(0) }   // v0.169
        return now
    }
    private var teachPending = false
    // v0.169: the pages since the last step (their buttons); when that step was; whether the reported tap has explained a page
    private val teachPages = ArrayList<List<String>>(); private var teachStepAt = 0L; private var teachTapUsed = false
    // GitHub's phone, 28 Dec: the first words of a new page came in quietly before the phone said "a new screen", so nothing seemed to have
    // changed and the step was lost. The page before it is kept, and when the new one came.
    private var teachBefore = Triple("", emptyList<String>(), ""); private var teachNewAt = 0L
    // A small window with a list to choose from ("5 minutes"): it closes with the tap, and the phone reports nothing. Its buttons, until
    // it is gone: then the review page asks which one.
    private var teachList: List<String>? = null
    private fun teachSmall(): Boolean {
        val r = Rect(); (try { rootInActiveWindow } catch (_: Exception) { null } ?: return false).getBoundsInScreen(r)
        return r.height() > 0 && r.height() < resources.displayMetrics.heightPixels * 0.8
    }
    private val teachLater = Runnable { if (Teach.on && !teachPending) teachLook() }
    private var teachGoneAt = 0L; private var teachFull: List<String> = emptyList()   // the whole page under it
    private val teachListRun = Runnable { if (Teach.on && teachList != null) { if (teachGoneAt == 0L && !teachSmall()) teachLook() else teachListAsk(); teachListLook() } }   // nothing on the page need move when it closes: look until it is gone
    private fun teachListLook() { handler.removeCallbacks(teachListRun); if (teachList != null) handler.postDelayed(teachListRun, 600) }
    private fun teachWindow() {
        if (teachSmall()) { teachList = teachButtons; teachGoneAt = 0L; teachListLook(); return }
        val l = teachList; val under = teachFull; teachFull = teachButtons
        if (l == null || teachGoneAt > 0L) return
        if (System.currentTimeMillis() - teachTapAt < 1500 || !Teach.closed(l, listOf(under), teachButtons)) teachList = null else teachGoneAt = System.currentTimeMillis()
    }
    // Asked 2.5 seconds after it is gone: a menu closes too, a moment before the page it opens comes (teachScreen works that out). Or at
    // once, before the next tap is written down.
    private fun teachListAsk(now: Boolean = false) {
        val l = teachList ?: return
        if (teachGoneAt == 0L || !now && System.currentTimeMillis() - teachGoneAt < 2500) return
        teachList = null; teachGoneAt = 0L
        if (web != null && webPkg == teachPkg) {   // v0.181: a drop-down list on a website: what it shows now tells which one was chosen
            Teach.page = TeachWeb.key(web!!); Teach.web = webAddress(web!!); val p = teachRead()?.let { webPage(it.second) }
            if (p != null) TeachWeb.picked(webPicks, p.picks)?.let { (a, b) -> webPicks = p.picks; if (Teach.picked(a, b)) { teachStepped(); updateTeachPill(); teachShow() }; return }
        }
        if (Teach.unknown(l)) { teachStepped(); updateTeachPill(); teachShow() }
    }
    private fun teachStepped() { teachStepAt = System.currentTimeMillis(); if (!teachSmall()) { teachList = null; teachGoneAt = 0L }; while (teachPages.size > 1) teachPages.removeAt(0) }
    // v0.148 (Teach.newApp): another app in front goes through the screen check (was it opened from home?), not in quietly
    private fun teachLook() {
        val front = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null } ?: return
        if (front != packageName && Teach.newApp(teachPkg, front)) { handler.removeCallbacks(teachScreenRun); teachPending = true; handler.postDelayed(teachScreenRun, 300) }
        else teachSnap()
    }
    private fun teachScreen() {
        teachPending = false
        if (!Teach.on) return
        var was = teachPkg; var buttons = teachButtons; var sig = teachSig; val pages = ArrayList(teachPages)
        if (System.currentTimeMillis() - teachNewAt < 1500 && teachBefore.third.isNotEmpty() && teachBefore.third != "secret") {   // v0.169: it came in quietly a moment ago
            was = teachBefore.first; buttons = teachBefore.second; sig = teachBefore.third; if (pages.size > 1) pages.removeAt(pages.size - 1)
        }
        val now = teachSnap() ?: return
        if (web != null && webPkg == now.first && was == now.first) { teachBefore = Triple("", emptyList(), ""); if (teachList == null) teachStepped(); return }   // v0.181: websites have rules of their own (teachWebRun)
        Teach.page = null; Teach.web = null
        teachBefore = Triple("", emptyList(), "")                                                // looked at once: a second "new screen" for the same page is nothing new
        val pkg = now.first
        if (sig.isEmpty() || sig == teachSig || now.third || sig == "secret") return             // the first screen, or nothing changed
        val t = System.currentTimeMillis()
        if (t - teachTapAt < 1500) { teachTapUsed = teachButtons.size > 2; teachStepped() }   // two buttons or none: only a picture while it loads
        if (System.currentTimeMillis() - teachTapAt < 1500) return                               // the phone reported the tap: recorded already
        if (Teach.explains(t - teachTapAt, was != pkg, teachTapUsed)) { teachTapUsed = teachButtons.size > 2; teachStepped(); return }   // v0.169: also when the page is slow
        if (was == pkg && t - teachStepAt < Teach.FILL_MS && Teach.filled(buttons, teachButtons)) return                // v0.169: only still loading
        if (isHome(pkg)) return                                                                   // they went Home: not a step
        Teach.at = Teach.where(was, isHome(was))                                                  // v0.118: the tap was on the screen before
        val ok = when {
            was != pkg && Teach.openedFrom(was, isHome(was)) && packageManager.getLaunchIntentForPackage(pkg) != null -> Teach.opened(iconName(pkg))
            else -> Teach.sure(pages, now.second.map { txt(it) }, Teach.isPicker(was) && !Teach.isPicker(pkg))?.let { (w, say) -> Teach.surely(w, say) }   // v0.169
                ?: now.second.filter { isTitle(it) }.map { txt(it) }.let { titles -> Teach.guess(buttons, titles) ?: pages.reversed().firstNotNullOfOrNull { Teach.guess(it, titles) } }?.let { Teach.workedOut(it) }
                ?: Teach.unknown(Teach.offer(pages)).also { if (it) teachAskAt = System.currentTimeMillis() }
        }
        teachStepped(); if (ok) teachShow()
        if (ok) try { teachPill?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) } catch (_: Exception) {}
        updateTeachPill()
    }

    // v0.101: the bar never covers the box being typed in (it sat on Drive's file name box)
    private fun teachClearOfBox() {
        val v = teachPill ?: return; val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val f = try { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) } catch (_: Exception) { null } ?: return
        if (!f.isEditable || v.height == 0) return
        val r = Rect(); f.getBoundsInScreen(r); if (r.isEmpty) return
        val y = Teach.barY(lp.y, v.height, r.top, r.bottom, resources.displayMetrics.heightPixels, dp(24), dp(8))
        if (y != lp.y) { lp.y = y; try { wm?.updateViewLayout(v, lp) } catch (_: Exception) {} }
    }

    // The words that name what was tapped: its own words, else a child's, else (a switch) its row's. A box is named by
    // its hint ("Search apps & games"), never by what is typed in it.
    private fun teachWord(src: AccessibilityNodeInfo, e: AccessibilityEvent, box: Boolean): String? {
        fun own(n: AccessibilityNodeInfo?) = (n?.text ?: n?.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() && Tidy.word(it).length <= 50 }
        if (!box && onWeb(src)) return webWord(src).ifEmpty { null }   // v0.181: a link's heading, not its address
        if (box) {
            val hint = if (Build.VERSION.SDK_INT >= 26) src.hintText?.toString()?.trim() else null
            val showingHint = Build.VERSION.SDK_INT >= 26 && src.isShowingHintText
            return hint?.takeIf { it.isNotEmpty() && it.length <= 50 } ?: (if (showingHint) own(src) else null)
                ?: src.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 50 }
        }
        fun child(n: AccessibilityNodeInfo?, d: Int): String? {
            if (n == null || d > 2) return null
            for (i in 0 until n.childCount) { val c = n.getChild(i); own(c)?.let { return it }; child(c, d + 1)?.let { return it } }
            return null
        }
        // v0.120: a row's own words first (a chat's name), then a picture's name
        fun under(n: AccessibilityNodeInfo?, d: Int, out: MutableList<AccessibilityNodeInfo>) {
            if (n == null || d > 2) return
            for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue; out.add(c); under(c, d + 1, out) }
        }
        val kids = ArrayList<AccessibilityNodeInfo>(); under(src, 0, kids)
        val row = StepNav.rowWord(kids.map { it.text?.toString() }, kids.map { it.contentDescription?.toString() })
        if (!isSwitchLike(src)) return Teach.pickWord(own(src), row ?: child(src, 0), e.text?.joinToString(" "), e.contentDescription?.toString())
        var p = src.parent; var level = 0
        while (p != null && level < 3) {
            child(p, 0)?.takeIf { !it.equals("on", true) && !it.equals("off", true) }?.let { return it }
            p = p.parent; level++
        }
        return null
    }

    // ---- v0.181: websites (the rules are in TeachWeb) ----
    private var web: TeachWeb.Page? = null; private var webPkg = ""; private var webTold = false; private var webBlank: String? = null; private var webTries = 0; private var webList = false
    private val webSeen = ArrayList<String>(); private var webPicks: List<String> = emptyList()
    private fun extra(n: AccessibilityNodeInfo, k: String) = try { n.extras?.getCharSequence("AccessibilityNodeInfo.$k")?.toString() } catch (_: Exception) { null }
    private fun onWeb(n: AccessibilityNodeInfo) = extra(n, "chromeRole") != null || extra(n, "targetUrl") != null
    private fun kidsOf(n: AccessibilityNodeInfo?, d: Int = 0, out: ArrayList<AccessibilityNodeInfo> = ArrayList()): ArrayList<AccessibilityNodeInfo> {
        if (n != null && d < 5 && out.size < 40) for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue; out.add(c); kidsOf(c, d + 1, out) }
        return out
    }
    // The words of a link or a button on a website: its heading ("E-Statement System"), else its own words, else the first line in it that is no address
    private fun webWord(n: AccessibilityNodeInfo): String {
        val kids = kidsOf(n); fun fit(s: String) = s.length in 2..50 && !TeachWeb.isAddress(s) && !s.contains("://")
        kids.firstOrNull { extra(it, "chromeRole") == "heading" || extra(it, "roleDescription")?.startsWith("heading", true) == true || (Build.VERSION.SDK_INT >= 28 && it.isHeading) }?.let { txt(it) }?.takeIf { fit(it) }?.let { return it }
        return listOf(txt(n)).plus(kids.map { txt(it) }).firstOrNull { fit(it) } ?: ""
    }
    private fun webPage(nodes: List<AccessibilityNodeInfo>): TeachWeb.Page? {
        val view = nodes.firstOrNull { it.className?.toString()?.contains("WebView") == true && (extra(it, "chromeRole") != null || !it.text.isNullOrBlank()) } ?: return null
        val at = Rect(); view.getBoundsInScreen(at); val r = Rect(); val links = ArrayList<TeachWeb.Link>(); val picks = ArrayList<String>(); var url = ""
        for (n in nodes) {
            val cls = n.className?.toString() ?: ""
            if (n.isEditable) { n.getBoundsInScreen(r); if (url.isEmpty() && !onWeb(n) && r.top < at.top + dp(8)) txt(n).takeIf { TeachWeb.isAddress(it) }?.let { url = it }; continue }
            if (!n.isClickable || !onWeb(n)) { if (url.isEmpty() && !onWeb(n) && n.viewIdResourceName?.contains("url", true) == true) txt(n).takeIf { TeachWeb.isAddress(it) }?.let { url = it }; continue }
            if (cls.contains("Spinner")) { picks.add(txt(n)); continue }
            if (links.size < 120) webWord(n).takeIf { it.isNotEmpty() }?.let { links.add(TeachWeb.Link(it, extra(n, "targetUrl"), cls.contains("Button"))) }
        }
        return TeachWeb.Page(txt(view), url, links, picks)
    }
    // Every look at the screen: is another page of the website there? Then, once it has settled (a slow network: up to 20 looks), which tap opened it.
    private fun teachWebLook(pkg: String, nodes: List<AccessibilityNodeInfo>) {
        val p = webPage(nodes)
        if (p == null) { if (web != null && pkg != webPkg && !isHome(pkg)) { web = null; webPkg = ""; webSeen.clear() } else if (web != null && pkg == webPkg && teachSmall()) webList = true; return }   // a small window over the page: it is still there
        val was = web
        if (was == null || webPkg != pkg) {
            if (TeachWeb.loading(p)) return
            webPkg = pkg; web = p; webLink = null; webPicks = p.picks; webSeen.clear(); webBlank = null; webList = false
            if (Teach.typing() && TeachWeb.entered(p, Teach.typedNow())) { Teach.at = Teach.where(pkg, false); Teach.page = null; Teach.web = null; if (Teach.entered()) { updateTeachPill(); teachShow() } }   // typed in the browser's own box, and the go key
            webTold = false; return
        }
        if (TeachWeb.same(was, p)) {
            web = TeachWeb.more(was, p)
            // A drop-down list was open, and shows another thing now: both taps are known, whatever the phone said of them
            if (webList) TeachWeb.picked(webPicks, p.picks)?.let { (a, b) -> webList = false; webPicks = p.picks; teachList = null; teachGoneAt = 0L; Teach.at = Teach.where(pkg, false); Teach.page = TeachWeb.key(was); Teach.web = webAddress(was)
                if (Teach.picked(a, b)) { teachStepAt = System.currentTimeMillis(); updateTeachPill(); teachShow() } }
            return
        }
        webTries = 0; handler.removeCallbacks(teachWebRun); handler.postDelayed(teachWebRun, 600)
    }
    private val teachWebRun = object : Runnable { override fun run() {
        val was = web ?: return; if (!Teach.on) return
        val now = teachRead() ?: return; val p = webPage(now.second)
        if (now.first != webPkg) return
        if (p == null || TeachWeb.loading(p)) { if (++webTries < 20) handler.postDelayed(this, 600); return }
        if (TeachWeb.same(was, p)) { web = TeachWeb.more(was, p); return }
        val told = webTold; val blank = webBlank; val to = TeachWeb.key(p); val from = TeachWeb.key(was)
        val address = webAddress(was)   // before webLink is that of the new page
        web = p; webPicks = p.picks; webTold = false; webBlank = null; webList = false
        webLink = was.links.firstOrNull { l -> l.url != null && p.url.isNotEmpty() && TeachWeb.path(l.url) == TeachWeb.path(p.url) }?.url   // v0.182: with its https:// and www.
        if (!told) {
            Teach.at = Teach.where(webPkg, false); Teach.page = from; Teach.web = address
            val hit = TeachWeb.landed(was, p); val typed = Teach.typedNow()
            val ok = when {
                blank != null && (hit ?: TeachWeb.only(was, blank)) != null -> Teach.workedOut(hit ?: TeachWeb.only(was, blank)!!)
                blank == null && typed.isNotEmpty() && (TeachWeb.entered(p, typed) || hit == null) -> Teach.entered()
                blank == null && webSeen.lastOrNull() == to -> { Teach.wentBack(to); false }   // the phone's own back button
                hit != null -> Teach.workedOut(hit)
                else -> Teach.unknown(TeachWeb.offer(was)).also { if (it) teachAskAt = System.currentTimeMillis() }
            }
            if (ok) { teachShow(); try { teachPill?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) } catch (_: Exception) {} }
        }
        if (webSeen.lastOrNull() == to) webSeen.removeAt(webSeen.size - 1) else webSeen.add(from)
        teachStepped(); updateTeachPill()
    } }
    private var webLink: String? = null   // the whole address of the page now, as the link to it had it
    private fun webAddress(p: TeachWeb.Page) = TeachWeb.direct(p.url, webLink)
    private fun teachWebOff() { web = null; webLink = null; webPkg = ""; webTold = false; webBlank = null; webSeen.clear(); webPicks = emptyList(); handler.removeCallbacks(teachWebRun); handler.removeCallbacks(teachHide); teachStep = null; teachAsks = false; tapsAtOnce(false) }
    // While they teach, a tap is told at once, not 150 ms later: by then the page is often gone, and the button's words with it
    private fun tapsAtOnce(on: Boolean) { try { val i = serviceInfo ?: return; val ms = if (on) 0L else 150L; if (i.notificationTimeout != ms) serviceInfo = i.apply { notificationTimeout = ms } } catch (_: Exception) {} }

    // ---- v0.181 (the owner, 29 Dec: "an option asking to save step or register step ... so that no incorrect step is recorded"): under the bar, the step just written
    // down, with Keep and Remove. They go on with the task: it is kept. What the phone did not tell is asked here and now, not at the end.
    private var teachStep: LinearLayout? = null; private var teachAsks = false
    private val teachHide = Runnable { teachStep?.visibility = View.GONE; teachAsks = false; updateTeachPill() }
    private fun teachBtn(t: String, bgc: Int, fg: Int, f: () -> Unit) = TextView(this).apply {
        text = t; setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f); setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
        minHeight = dp(44); setPadding(dp(14), dp(6), dp(14), dp(6)); background = pillBg(bgc)
        setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); f() }
    }
    private fun teachShow(list: Boolean = false) {
        val box = teachStep ?: return; val say = Teach.lastSays() ?: return; val i = Teach.steps.size - 1; val ask = Teach.isAsk(Teach.steps[i])
        handler.removeCallbacks(teachHide); box.removeAllViews(); box.visibility = View.VISIBLE; teachAsks = ask
        val half = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        box.addView(TextView(this).apply { text = say; setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16f); setTextColor(0xFF1A1A1A.toInt()); typeface = Typeface.DEFAULT_BOLD; maxLines = 3; setPadding(dp(4), dp(4), dp(4), dp(8)) })
        fun gone(what: String) { Teach.remove(i); Teach.note = what; teachHide.run() }
        if (ask && list) {
            val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            Teach.choices(i).forEach { w -> rows.addView(teachBtn(w, 0xFFEAF3EE.toInt(), 0xFF145A3D.toInt()) { if (Teach.answer(i, w)) teachShow() else teachHide.run() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }) }
            box.addView(MaxScroll(this, dp(230)).apply { addView(rows) })
            box.addView(teachBtn("None of these", 0xFFEDE7DD.toInt(), 0xFF1A1A1A.toInt()) { teachHide.run() })
        } else box.addView(LinearLayout(this).apply {
            if (ask) { addView(teachBtn("I tapped nothing", 0xFFEDE7DD.toInt(), 0xFF1A1A1A.toInt()) { gone("removed") }, half); addView(teachBtn("Choose", 0xFF145A3D.toInt(), Color.WHITE) { teachShow(true) }, LinearLayout.LayoutParams(half).apply { leftMargin = dp(8) }) }
            else { addView(teachBtn("Remove", 0xFFEDE7DD.toInt(), 0xFF8A3B05.toInt()) { gone("removed by you") }, half); addView(teachBtn("Keep", 0xFF145A3D.toInt(), Color.WHITE) { teachHide.run() }, LinearLayout.LayoutParams(half).apply { leftMargin = dp(8) }) }
        })
        updateTeachPill()
        if (!ask) handler.postDelayed(teachHide, 7000)   // they went on: it is kept
        teachPill?.post { teachClearOfBox() }
    }

    private fun showTeachPill() {
        if (teachPill != null) return
        teachWebOff(); tapsAtOnce(true)
        val w = wm ?: return
        // v0.101 (the owner's phone, bigger words): the bar grew wider than the screen and "Done" was cut off. Its words are
        // sized to the screen, not to the phone's word size, and the count gives way (two lines) before a button does.
        val DIP = android.util.TypedValue.COMPLEX_UNIT_DIP
        fun btn(t: String, bgc: Int, fg: Int, f: () -> Unit) = TextView(this).apply {
            text = t; setTextSize(DIP, 15f); setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; maxLines = 1
            setPadding(dp(14), dp(9), dp(14), dp(9)); background = pillBg(bgc)
            setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); f() }
        }
        val roomForWords = maxOf(dp(80), resources.displayMetrics.widthPixels - dp(236))
        val count = TextView(this).apply { setTextSize(DIP, 14f); setTextColor(0xFF1A1A1A.toInt()); typeface = Typeface.DEFAULT_BOLD; maxLines = 2; maxWidth = roomForWords }
        teachCount = count
        val why = TextView(this).apply { setTextSize(DIP, 11f); setTextColor(0xFF534C45.toInt()); maxLines = 3; maxWidth = roomForWords; visibility = View.GONE }
        teachWhy = why
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply { text = "●"; setTextSize(DIP, 16f); setTextColor(0xFFD93025.toInt()); setPadding(0, 0, dp(6), 0) })
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(count); addView(why) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
            addView(btn("Cancel", 0xFFEDE7DD.toInt(), 0xFF1A1A1A.toInt()) { teachCancel() })
            addView(btn("Done", 0xFF145A3D.toInt(), Color.WHITE) { teachDone() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6) })
        }
        val under = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(0, dp(4), 0, dp(4)) }; teachStep = under
        val row = DragLayout(this, { _, dy -> moveTeach(dy) }, {}).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(6), dp(8), dp(6)); elevation = dp(6).toFloat()
            background = GradientDrawable().apply { setColor(0xF8FFFFFF.toInt()); cornerRadius = dp(28).toFloat(); setStroke(dp(2), 0xFFD93025.toInt()) }
            val full = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); addView(top, full); addView(under, LinearLayout.LayoutParams(full))
        }
        val lp = WindowManager.LayoutParams(minOf(resources.displayMetrics.widthPixels - dp(24), dp(420)), ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.y = dp(56)
        try { w.addView(row, lp); teachPill = row } catch (_: Exception) {}
        updateTeachPill()
    }
    private fun moveTeach(dy: Int) {
        val v = teachPill ?: return; val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        lp.y = (lp.y + dy).coerceIn(dp(24), maxOf(dp(24), resources.displayMetrics.heightPixels - v.height - dp(24)))
        try { wm?.updateViewLayout(v, lp) } catch (_: Exception) {}
    }
    private fun updateTeachPill() {
        teachCount?.text = Teach.barText(Teach.steps.size)
        // Test phones: how many taps the phone reported, and why the last one was or was not written down
        teachWhy?.let { it.visibility = if (Server.tester && teachStep?.visibility != View.VISIBLE) View.VISIBLE else View.GONE; if (Server.tester) it.text = Teach.testNote() }
    }
    private fun hideTeachPill() { teachPill?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; teachPill = null; teachCount = null; teachWhy = null; teachWebOff() }
    private fun teachDone() {
        Teach.tap("", false)   // text typed last goes into its box's step
        Teach.tidy()   // v0.181: without the try that went wrong; the review page says so, and can put it back
        try { getSharedPreferences("sg", MODE_PRIVATE).edit().putString("teach_pending", Teach.pending()).apply() } catch (_: Exception) {}   // v0.116
        Teach.on = false; hideTeachPill(); handler.removeCallbacks(teachScreenRun); teachPkg = ""; teachButtons = emptyList(); teachSig = ""; teachPages.clear(); teachBefore = Triple("", emptyList(), ""); teachList = null; teachGoneAt = 0L
        try { startActivity(Intent(this, MainActivity::class.java).putExtra("teach_review", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        catch (_: Exception) {}
    }
    private fun teachCancel() { Teach.on = false; Teach.reset(""); hideTeachPill(); teachPkg = ""; teachButtons = emptyList(); teachSig = ""; teachPages.clear() }

    // ---- Scam guard (the person turns it on; works on this phone only, nothing is sent) ----
    // Scammers phone people, talk them into installing an app that lets a stranger control the phone (AnyDesk,
    // TeamViewer...), then empty their mobile money. Warn when such an app opens or its Play Store page shows, more
    // strongly during a call.
    private val remoteApps = linkedMapOf("anydesk" to "AnyDesk", "quicksupport" to "TeamViewer QuickSupport", "teamviewer" to "TeamViewer",
        "rustdesk" to "RustDesk", "airdroid" to "AirDroid", "airmirror" to "AirMirror", "anyviewer" to "AnyViewer", "hoptodesk" to "HopToDesk",
        "zoho assist" to "Zoho Assist", "splashtop" to "Splashtop", "supremo" to "Supremo", "remotepc" to "RemotePC")
    private val remotePkgs = listOf("com.anydesk." to "AnyDesk", "com.teamviewer." to "TeamViewer", "com.carriez.flutter_hbb" to "RustDesk",
        "com.sand.airdroid" to "AirDroid", "com.sand.airmirror" to "AirMirror", "com.aomei.anyviewer" to "AnyViewer", "com.zoho.assist" to "Zoho Assist",
        "com.splashtop." to "Splashtop")
    private var scamCard: View? = null
    private var scamAt = 0L
    private val scamSnooze = HashMap<String, Long>()

    private fun scamCheck(e: AccessibilityEvent) {
        val t = e.eventType
        if (t != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && t != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || scamCard != null) return
        val remote = remotePkgs.firstOrNull { pkg.startsWith(it.first) }?.second
        val store = pkg == "com.android.vending"
        if (remote == null && !store) return
        if (!getSharedPreferences("sg", MODE_PRIVATE).getBoolean("scam_guard", false)) return
        val now = System.currentTimeMillis()
        if (now - scamAt < 1500) return   // pages change many times a second; looking once in a while is enough
        scamAt = now
        val name = remote ?: storeRemote() ?: return
        if (now < (scamSnooze[name] ?: 0L)) return
        Stats.inc(this, "scam_guard_warned")
        showScamCard(name)
    }

    // On a Play Store page: the remote-control app it shows, if its Install (or Open, Update) button is there too.
    private fun storeRemote(): String? {
        val root = rootInActiveWindow ?: return null
        if (root.packageName?.toString() != "com.android.vending") return null
        val words = ArrayList<String>()
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        while (q.isNotEmpty() && words.size < 300) {
            val n = q.removeFirst()
            (n.text ?: n.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { words.add(it.lowercase()) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
        }
        if (words.none { it == "install" || it == "update" || it == "open" || it.startsWith("installing") || it == "pending" }) return null
        val all = " " + words.joinToString(" ") + " "
        return remoteApps.entries.firstOrNull { (k, _) -> Regex("(?<![a-z])" + Regex.escape(k) + "(?![a-z])").containsMatchIn(all) }?.value
    }

    private fun inCall(): Boolean = try {
        (getSystemService(AUDIO_SERVICE) as android.media.AudioManager).mode.let { it == android.media.AudioManager.MODE_IN_CALL || it == android.media.AudioManager.MODE_IN_COMMUNICATION }
    } catch (e: Exception) { false }

    private fun scamText(name: String, call: Boolean): Map<String, String> = mapOf(
        "en" to "$name lets another person see and control your phone from far away. Scammers phone people and ask them to install it, then they take their money. " +
            (if (call) "You are on a call now. If the caller asked you to do this, hang up." else "Only use it if you asked for help from someone you know well."),
        "ny" to "$name imalola munthu wina kuona ndi kulamulira foni yanu ali kutali. Akuba amaimbira anthu foni ndi kuwauza kuti aike pulogalamuyi, kenako amatenga ndalama zawo. " +
            (if (call) "Muli pa foni tsopano. Ngati amene akuimbayo wakuuzani kuchita izi, dulani foni." else "Igwiritseni ntchito pokhapokha ngati munapempha thandizo kwa munthu amene mumamudziwa bwino."),
        "bem" to "$name ilenga umuntu umbi ukumona no kubomfya foni yenu ukwabula ukuba nenu. Abapupu balatumina abantu foni no kubeba ukwingisha iyi app, elyo basenda indalama shabo. " +
            (if (call) "Nomba muli pa foni. Nga ulelanda nenu emweba ukucita ici, lekeni ukulanda nankwe." else "Ibomfyeni fye nga mwaipusha ubwafwilisho ku muntu mwaishiba bwino."))

    private fun showScamCard(name: String) {
        val w = wm ?: return
        val call = inCall()
        val l = Guides.lang
        val say = scamText(name, call)
        fun btn(t: String, bgc: Int, fg: Int, f: () -> Unit) = TextView(this).apply {
            text = t; textSize = 16f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13)); background = pillBg(bgc)
            setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); f() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(16))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(22).toFloat(); setStroke(dp(3), 0xFFD93025.toInt()) }
            elevation = dp(10).toFloat()
            addView(TextView(context).apply { text = "⚠  Careful!"; textSize = 22f; setTextColor(0xFFB3261E.toInt()); typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(context).apply { text = say[l] ?: say["en"]; textSize = 17f; setTextColor(0xFF1A1A1A.toInt()); setPadding(0, dp(10), 0, dp(14)); setLineSpacing(0f, 1.15f) })
            addView(btn("Leave this app", 0xFFB3261E.toInt(), Color.WHITE) {
                scamSnooze[name] = System.currentTimeMillis() + 120_000; hideScamCard(); performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(btn("I know this person, continue", 0xFFEDE7DD.toInt(), 0xFF1A1A1A.toInt()) {
                scamSnooze[name] = System.currentTimeMillis() + 12 * 3600_000L; hideScamCard()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        val wrap = FrameLayout(this).apply { setPadding(dp(16), 0, dp(16), 0); addView(card) }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.CENTER; lp.dimAmount = 0.55f
        try { w.addView(wrap, lp); scamCard = wrap } catch (_: Exception) { return }
        speak(Step(emptyList(), say, null))
        try { wrap.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) } catch (_: Exception) {}
    }
    private fun hideScamCard() { scamCard?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; scamCard = null }

    // ---- Smart guide: the AI picks the next button from the words on screen ----
    private val blockedApps get() = Guides.blockedApps
    private fun sensitive(pkg: String, nodes: List<AccessibilityNodeInfo>) = blockedApps.any { pkg.contains(it, true) } || nodes.any { it.isPassword }

    // Names of apps on the phone (names only), minus banking, money and wallet apps. Sent once, only for "which app" questions.
    private fun installedApps(): List<String> = Guides.keptApps(this).names

    // The on/off switch that belongs to this word's row, if there is one (switches have no words of their own).
    private fun switchNear(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        fun walk(x: AccessibilityNodeInfo?, d: Int): AccessibilityNodeInfo? {
            if (x == null || d > 2) return null
            if (isSwitchLike(x) && x.isVisibleToUser) return x
            for (i in 0 until x.childCount) walk(x.getChild(i), d + 1)?.let { return it }
            return null
        }
        return walk(n, 0) ?: walk(n.parent, 1)
    }

    // v0.122: on or off, when the phone says (null: it does not)
    private fun switchOn(sw: AccessibilityNodeInfo?): Boolean? = sw?.takeIf { it.isCheckable }?.isChecked
    // v0.122: the switches on the screen that a word beside them may own (never ticks in a list or round choices)
    private fun rowSwitches(nodes: List<AccessibilityNodeInfo>) = nodes.filter { n ->
        val c = n.className?.toString() ?: ""
        isSwitchLike(n) && n.isVisibleToUser && !c.contains("CheckBox") && !c.contains("Radio")
    }
    private fun boxOf(n: AccessibilityNodeInfo): ScreenWords.Box { val r = Rect(); n.getBoundsInScreen(r); return ScreenWords.Box(r.left, r.top, r.right, r.bottom) }
    private fun rowSwitchOf(n: AccessibilityNodeInfo, sws: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? =
        if (sws.isEmpty()) null else sws.getOrNull(ScreenWords.rowSwitch(boxOf(n), sws.map { boxOf(it) }))

    private fun tappable(n: AccessibilityNodeInfo): Boolean {
        var c: AccessibilityNodeInfo? = n
        repeat(4) { if (c?.isClickable == true) return true; c = c?.parent }
        return false
    }

    // Words on screen, each tagged so the AI can tell switches and buttons from plain text.
    // here (v0.166): for the free guides only, on this phone: long lines and numbers too (never passwords). Never sent.
    private fun taggedLabels(nodes: List<AccessibilityNodeInfo>, here: Boolean = false): List<String> {
        val out = LinkedHashSet<String>()
        var boxAt = -1
        val sws = rowSwitches(nodes)   // v0.122: switches beside their words, and whether each is on
        for (n in nodes) {
            if (n.isPassword) continue
            // An empty text box shows its hint ("Search apps & games")
            val hint = if (Build.VERSION.SDK_INT >= 26 && n.isEditable) n.hintText else null
            // v0.166 (Contacts on GitHub's phone): an empty box can say "" as its text: its hint is its name
            val own = (n.text?.takeIf { it.isNotEmpty() && (n.isEditable || it.isNotBlank()) } ?: n.contentDescription ?: hint)?.toString()?.trim() ?: continue
            val t = ScreenWords.shareable(own, tappable(n)) ?: (if (here) own.take(120).ifEmpty { null } else null) ?: continue
            // [selected]: a tab already chosen ("Video" in Video | Short | Live), so the AI does not ask for it again.
            // Short words only: long titles can be "selected" just to scroll their text. [typing]: an open text box.
            val sw = switchNear(n) ?: rowSwitchOf(n, sws)
            val tag = ScreenWords.tag(sw != null, n.isSelected, t.length <= 20, tappable(n), n.isEditable, n.isFocused, switchOn(sw),
                choice = sw != null && ScreenWords.isChoice(sw.className?.toString()))   // v0.123: a round choice is chosen or not, never a switch
            if (n.isEditable && boxAt < 0 && out.add("$t $tag")) boxAt = out.size - 1 else out.add("$t $tag")
            if (out.size >= (if (here) 200 else 70)) break
        }
        if (out.none { it.startsWith(ScreenWords.ACCOUNT) } && accountNode(nodes) != null) out.add(ScreenWords.ACCOUNT + " [tap]")   // v0.161 (#154)
        // v0.115 (#73): the keyboard is up but no box says it is the one being typed in: mark it, so the step says what to type
        return ScreenWords.withKeyboard(out.toList(), if (boxAt >= 0) listOf(boxAt) else emptyList(), imeTop != null)
    }

    // v0.161 (#154): the profile picture of a Google app, by its place (ScreenWords.accountDisc). tops: what is in the top bar.
    private fun tops(nodes: List<AccessibilityNodeInfo>): List<Pair<AccessibilityNodeInfo, ScreenWords.Top>> {
        val d = resources.displayMetrics; val r = Rect()
        return nodes.mapNotNull { n ->
            n.getBoundsInScreen(r)
            if (r.isEmpty || r.top >= d.heightPixels * 0.16 || r.height() > d.heightPixels * 0.16) null
            else n to ScreenWords.Top((n.text?.takeIf { it.isNotBlank() } ?: n.contentDescription)?.toString()?.trim() ?: "", !n.isEditable && tappable(n), r.left, r.top, r.right, r.bottom)
        }
    }
    private fun accountNode(nodes: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
        val pkg = nodes.firstOrNull()?.packageName?.toString() ?: return null
        if (!pkg.startsWith("com.google.") && pkg != "com.android.vending") return null
        val t = tops(nodes); val d = resources.displayMetrics
        return t.getOrNull(ScreenWords.accountDisc(pkg, t.map { it.second }, d.widthPixels, d.heightPixels, d.density))?.first
    }
    // Test phones: the shapes of the names in the top bar that were left out (ScreenWords.shape), for the watcher's report
    private fun leftOut(nodes: List<AccessibilityNodeInfo>): List<String> = if (!Server.tester) emptyList() else
        tops(nodes).map { it.second }.filter { it.tap && it.name.isNotEmpty() && ScreenWords.shareable(it.name, true) == null }.map { ScreenWords.shape(it.name) }.distinct().take(4)

    // ---- Tester view: a thin strip at the top saying what ScreenGuide sees and why it chose that spot, so a screen
    // recording explains itself. On by default in test builds (the ones GitHub makes), off in a Play Store build.
    private var dbg: LinearLayout? = null
    private var dbgTitle: TextView? = null
    private var dbgStatus: TextView? = null
    private var dbgAi: TextView? = null
    private var dbgSees: TextView? = null
    private var aiNote = ""
    private var watchSeen = 0   // problems the watcher has seen in this guide (developer phones)
    private fun tester(): Boolean {
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return getSharedPreferences("sg", MODE_PRIVATE).getBoolean("tester", debuggable)
    }
    private val version: String by lazy { try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" } }

    // The app's own name for a screen ("Settings", "YouTube"), or "Home screen".
    private val appNames = HashMap<String, String>()
    private fun screenName(pkg: String): String {
        if (isHome(pkg)) return "Home screen"
        return appNames.getOrPut(pkg) {
            try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg.substringAfterLast('.') }
        }
    }

    // v0.182: the name under its icon, for what is looked for on the home screen and said on a card ("Files", not "Files by Google")
    private fun iconName(pkg: String): String = screenName(pkg).let { own -> if (isHome(pkg)) own else SameApp.iconOf(pkg, own, Guides.keptApps(this).icons) ?: own }

    // What can be tapped on this screen, without clutter (times, dates, page dots, plain text).
    private val noise = Regex("^(\\d{1,2}:\\d{2}|am|pm|\\d{1,2}|.{1}|home screen \\d+ of \\d+|(mon|tue|wed|thu|fri|sat|sun)\\w* .*\\d.*)$", RegexOption.IGNORE_CASE)
    private fun words(nodes: List<AccessibilityNodeInfo>): String =
        taggedLabels(nodes).filter { !it.endsWith("[text]") }
            .map { it.replace(Regex(" \\[switch( on| off)?\\]$"), " (switch$1)").replace(" [selected]", " (selected)").replace(" [tap]", "").trim() }
            .filter { !noise.matches(it) }.distinct().take(9).joinToString("  \u00B7  ")

    private var testerTop = true   // which edge the tester card is on; the instruction card makes room for it
    private fun testerHeight(): Int = dbg?.let { if (it.height > 0) it.height else dp(100) } ?: 0

    private fun note(step: String, status: String, nodes: List<AccessibilityNodeInfo>?, pkg: String, ring: Rect? = null) {
        if (!tester()) { hideDbg(); return }
        val w = wm ?: return
        val g = Guides.active
        val name = if (g?.id == "ai") "Smart guide" else (g?.title?.get("en") ?: g?.id ?: "")
        val box = dbg ?: run {
            fun line(sz: Float, c: Int, bold: Boolean = false, lines: Int = 2) = TextView(this).apply {
                textSize = sz; setTextColor(c); if (bold) typeface = Typeface.DEFAULT_BOLD
                maxLines = lines; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1.1f)
            }
            val title = line(12f, Color.WHITE, true, 1)
            val status = line(12.5f, 0xFFF2F4F5.toInt(), false, 2).apply { setPadding(0, dp(3), 0, 0) }
            val ai = line(11f, 0xFFF0C27A.toInt(), false, 1).apply { setPadding(0, dp(2), 0, 0) }
            val sees = line(11f, 0xFFADB5BA.toInt(), false, 2).apply { setPadding(0, dp(3), 0, 0) }
            val card = DragLayout(this, { _, dy -> moveDbg(dy) }, { }, { toggleCompact() }).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(9))
                background = GradientDrawable().apply { setColor(0xEB15191C.toInt()); cornerRadius = dp(14).toFloat(); setStroke(maxOf(1, dp(1)), 0x33FFFFFF) }
                elevation = dp(4).toFloat(); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                addView(LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(TextView(context).apply {
                        text = "TEST"; textSize = 9.5f; setTextColor(0xFF1A1A1A.toInt()); typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.08f
                        background = GradientDrawable().apply { setColor(0xFFF0A935.toInt()); cornerRadius = dp(6).toFloat() }
                        setPadding(dp(6), dp(1), dp(6), dp(1))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) }
                    })
                    addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                })
                addView(status); addView(ai); addView(sees)
            }
            val lp = WindowManager.LayoutParams(resources.displayMetrics.widthPixels - dp(20), ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,   // touchable: drag it, tap to shrink
                PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.y = dp(28)
            try { w.addView(card, lp) } catch (_: Exception) { return }
            dbg = card; dbgTitle = title; dbgStatus = status; dbgAi = ai; dbgSees = sees
            card
        }
        fun set(t: TextView?, v: String) { if (t != null && t.text.toString() != v) t.text = v; t?.visibility = if (v.isEmpty()) View.GONE else View.VISIBLE }
        set(dbgTitle, listOf("v$version", name, step, screenName(pkg)).filter { it.isNotEmpty() }.joinToString("  \u00B7  "))
        set(dbgStatus, status)
        val kb = kbHeight()
        set(dbgAi, if (g?.id == "ai" && kb == 0) aiNote else "")   // keyboard open: keep the card small
        set(dbgSees, if (nodes != null && kb == 0) words(nodes).let { if (it.isEmpty()) "" else "Sees:  $it" } else "")
        if (compact) { dbgStatus?.visibility = View.GONE; dbgAi?.visibility = View.GONE; dbgSees?.visibility = View.GONE }
        // Three things share the screen: the ring, the instruction card and this card. The instruction card sits away
        // from the ring; this card takes an edge the ring does not reach (never the bottom while the swipe arrow shows),
        // and if it must share an edge with the instruction card, the instruction card moves aside (see showLabel).
        val h = resources.displayMetrics.heightPixels
        val th = testerHeight()
        // v0.157: with no ring, the edge the card is not on (the strip lay over YouTube's "Upload Short", at the bottom, under the card)
        val labelTop = if (ring != null) ring.centerY() > h / 2 else cardOnTop() ?: true
        val swipeShowing = swipe != null || (ring == null && isHome(pkg) && g?.id != "ai")
        testerTop = when {
            swipeShowing -> !swipeDown || swipeMid   // a downward swipe is drawn at the top, so the card goes to the bottom
            labelTop -> ring != null && ring.bottom > h - kb - (dp(10) + th + dp(8))   // bottom, unless the ring is down there
            else -> ring?.let { it.top >= dp(28) + th + dp(8) } ?: true               // top, unless the ring is up there
        }
        val lp = box.layoutParams as? WindowManager.LayoutParams ?: return
        dbgY?.let { y ->   // where the person dragged it
            testerTop = y < h / 2
            val was = lp.width; val across = stripAcross(lp)
            if (lp.gravity != (Gravity.TOP or across) || lp.y != y || lp.width != was) { lp.gravity = Gravity.TOP or across; lp.y = y; try { w.updateViewLayout(box, lp) } catch (_: Exception) {} }
            stripOffRing()   // v0.143: even where it was dragged, never on the ring
            return
        }
        val was = lp.width
        val side = (if (testerTop) Gravity.TOP else Gravity.BOTTOM) or stripAcross(lp)
        val y = if (testerTop) dp(28) else kb + dp(10)   // never on top of the keyboard
        if (lp.gravity != side || lp.y != y || lp.width != was) { lp.gravity = side; lp.y = y; try { w.updateViewLayout(box, lp) } catch (_: Exception) {} }
        stripOffRing()
    }
    // v0.143 (the owner's phone, 28 Nov): the strip lay on YouTube's Upload button, the very button the ring was on (the
    // strip still showed the step before). Wherever it was put, or dragged, it moves to the other edge if it covers the ring.
    // v0.161: beside the side buttons, never over them (it covered Repeat or Stop in the owner's recordings of 23 Dec)
    private fun stripAcross(lp: WindowManager.LayoutParams): Int {
        val sw = resources.displayMetrics.widthPixels; val c = controls; val cl = c?.layoutParams as? WindowManager.LayoutParams
        if (c == null || cl == null || c.width <= 0) { lp.width = sw - dp(20); lp.x = 0; return Gravity.CENTER_HORIZONTAL }
        lp.width = sw - c.width - dp(6 + 6 + 8); lp.x = dp(8)
        return if ((cl.gravity and Gravity.END) == Gravity.END) Gravity.START else Gravity.END
    }
    private var ringAt: Rect? = null
    private fun stripOffRing() {
        val b = dbg ?: return; val r = ringAt ?: return
        val lp = b.layoutParams as? WindowManager.LayoutParams ?: return
        val h = resources.displayMetrics.heightPixels; val sh = if (b.height > 0) b.height else dp(100)
        val top = if ((lp.gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) h - lp.y - sh else lp.y
        val kb = kbHeight()
        when (StepNav.stripMove(top, top + sh, r.top, r.bottom, h)) {
            "top" -> { lp.gravity = Gravity.TOP or stripAcross(lp); lp.y = dp(28); testerTop = true }
            "bottom" -> { lp.gravity = Gravity.BOTTOM or stripAcross(lp); lp.y = kb + dp(10); testerTop = false }
            else -> return
        }
        dbgY = null
        try { wm?.updateViewLayout(b, lp) } catch (_: Exception) {}
    }
    private var dbgY: Int? = null
    private val compact get() = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("tester_compact", false)
    private fun moveDbg(dy: Int) {
        val b = dbg ?: return; val lp = b.layoutParams as? WindowManager.LayoutParams ?: return
        val y0 = dbgY ?: IntArray(2).also { b.getLocationOnScreen(it) }[1]
        val y = (y0 + dy).coerceIn(0, maxOf(0, resources.displayMetrics.heightPixels - b.height))
        dbgY = y; lp.gravity = Gravity.TOP or stripAcross(lp); lp.y = y
        try { wm?.updateViewLayout(b, lp) } catch (_: Exception) {}
    }
    private fun toggleCompact() {
        val now = !compact
        getSharedPreferences("sg", MODE_PRIVATE).edit().putBoolean("tester_compact", now).apply()
        val v = if (now) View.GONE else View.VISIBLE
        dbgStatus?.visibility = v; dbgAi?.visibility = v; dbgSees?.visibility = v
    }
    private fun hideDbg() {
        dbg?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        dbg = null; dbgTitle = null; dbgStatus = null; dbgAi = null; dbgSees = null
    }

    private var swipe: SwipeView? = null
    private var swipeDown = false
    private var swipeMid = false   // v0.182: down over the page itself, never from the top edge (that opens the notifications)
    private fun showSwipe(down: Boolean = false, right: Boolean = false, mid: Boolean = false) {
        if (Guides.chatOpen) return
        if (swipe != null && swipeDown == down && swipeMid == mid) return
        hideSwipe()
        val w = wm ?: return
        val d = resources.displayMetrics
        val lp = WindowManager.LayoutParams(dp(120), (d.heightPixels * 0.34).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        if (down && !mid) { lp.gravity = Gravity.TOP or (if (right) Gravity.END else Gravity.CENTER_HORIZONTAL); lp.y = 0; if (right) lp.x = dp(16) }
        else { lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; lp.y = swipeFrom(lp.height) ?: dp(70) }
        try { swipe = SwipeView(this, down).also { w.addView(it, lp); swipeDown = down; swipeMid = mid } } catch (_: Exception) {}
    }
    // v0.164: above the card, never on its words (StepNav.swipeUpFrom)
    private fun swipeFrom(h: Int): Int? {
        val b = labelBox; val at = b?.layoutParams as? WindowManager.LayoutParams
        if (labelY != null && b != null && b.isShown && b.height > 0) {   // v0.165: wherever they dragged it
            val loc = IntArray(2); b.getLocationOnScreen(loc)
            return StepNav.swipeClear(dp(70), loc[1], loc[1] + b.height, dp(8), h, resources.displayMetrics.heightPixels, dp(24))
        }
        val low = if (b != null && b.isShown && at != null && cardOnTop() == false) at.y else null
        return StepNav.swipeUpFrom(dp(70), low, b?.height ?: 0, dp(8), h, resources.displayMetrics.heightPixels, dp(96))
    }
    private fun swipeOffCard() {
        val s = swipe ?: return; if (swipeDown && !swipeMid) return
        val lp = s.layoutParams as? WindowManager.LayoutParams ?: return
        val y = swipeFrom(lp.height) ?: run { s.visibility = View.INVISIBLE; return }   // no room: no finger, never on the words
        s.visibility = View.VISIBLE
        if (lp.y != y) { lp.y = y; try { wm?.updateViewLayout(s, lp) } catch (_: Exception) {} }
    }
    private fun hideSwipe() { swipe?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; swipe = null }

    // v0.164: the page moves under the ring (StepNav.movedUnder)
    private var ringRest = 0L        // out of sight until then, or until its button is seen in another place
    // v0.165: they touched the screen, not our boxes: probably what the ring is on (StepNav.tapHides)
    private var touchAt = 0L; private var anyScrollAt = 0L
    private var tapOpening = false   // the touch was on the home screen's ringed app: it is opening
    private fun touchedOutside() {
        if (Live.id != null) { if (livePoint != null) liveLookSoon(900); return }   // v0.171: perhaps a tap the phone does not report
        if (Guides.active == null || ring == null || imeTop != null) return   // v0.169: every guide, not only a Smart guide
        touchAt = System.currentTimeMillis(); handler.removeCallbacks(touchRun); handler.postDelayed(touchRun, StepNav.TOUCH_LOOK_MS)
    }
    private val touchRun = Runnable {
        if (StepNav.tapHides(ring != null && ringRest == 0L, imeTop != null, touchAt, anyScrollAt, DragLayout.lastDown)) {
            tapOpening = (Guides.active?.id != "ai" || Guides.aiApp != null && !Guides.aiInApp) && isHome(trackNode?.packageName?.toString() ?: "")
            val ms = if (tapOpening) StepNav.OPEN_HIDE_MS else StepNav.TAP_HIDE_MS
            ringRest = System.currentTimeMillis() + ms; showRing(false)
            if (tapOpening && label != null) waitLabel("Looking\u2026", false)
            handler.removeCallbacks(ringBack); handler.postDelayed(ringBack, ms)
        }
    }
    private val ringBack = Runnable {
        ringRest = 0L; tapOpening = false
        if (ring != null) { if (trackNode?.let { it.refresh() && it.isVisibleToUser } == true) showRing(true); handler.removeCallbacks(refreshRun); handler.post(refreshRun) }
    }
    private fun showRing(on: Boolean) { ring?.visibility = if (on) View.VISIBLE else View.INVISIBLE; Guides.onRing = if (on && ring != null) Rect(lastTarget) else null }
    private fun ringScrolled(e: AccessibilityEvent) {
        val at = ringAt ?: return
        if (!StepNav.browser(e.packageName?.toString() ?: "") && !(e.className ?: "").contains("WebView")) return   // a web page: the others are never late
        val box = e.source?.let { s -> Rect().also { s.getBoundsInScreen(it) } } ?: return
        if (box.height() < resources.displayMetrics.heightPixels * 0.35 || !StepNav.movedUnder(box.left, box.top, box.right, box.bottom, at.left, at.top, at.right, at.bottom)) return
        // The phone's own lists say at once where the button went: the ring goes with it, as before
        val now = trackNode?.let { n -> if (n.refresh() && n.isVisibleToUser) Rect().also { n.getBoundsInScreen(it) } else null }
        if (now != null && now != lastTarget) { if (ringRest == 0L) return; ringRest = 0L; handler.removeCallbacks(ringBack); showRing(true); return }
        ringRest = System.currentTimeMillis() + StepNav.RING_REST_MS; showRing(false)
        handler.removeCallbacks(ringBack); handler.postDelayed(ringBack, StepNav.RING_REST_MS)
    }

    private fun hideRing() {
        ringRest = 0L; tapOpening = false; Guides.onRing = null; handler.removeCallbacks(ringBack); handler.removeCallbacks(touchRun)
        ringAt = null
        ringAnim?.cancel(); ringLp = null; trackNode = null; handler.removeCallbacks(trackRun)
        ring?.let { try { wm?.removeViewImmediate(it) } catch (_: Exception) {} }; ring = null   // v0.166: at once: on a busy phone it stayed over the next page for a second
    }

    private fun aiRefresh(guide: Guide, nodes: List<AccessibilityNodeInfo>, pkg: String) {
        if (askCard != null || capturing) { hideRing(); return }   // waiting for the person's answer, or taking the picture
        // v0.163: they left the app the guide is in; on the home screen, back to it (StepNav.backToApp)
        val atHome = Teach.homeLike(pkg, isHome(pkg))
        if (!atHome) { if (Guides.aiStep != null && Guides.aiStep !== errStep && Guides.aiPkg == pkg && StepNav.realApp(pkg, packageName) { hasIcon(it) }) workPkg = pkg }
        else if (workPkg.isNotEmpty() && (Guides.aiApp == null || Guides.aiInApp) && StepNav.backToApp(Guides.aiGoal, Guides.aiHistory.lastOrNull())) {
            Guides.aiApp = iconName(workPkg); Guides.aiAppPkg = workPkg; Guides.aiInApp = false; Guides.aiJustOpen = false; Guides.aiThen = null; Guides.aiBack = true
            appSaid = ""; nameRung = false; hideRing(); handler.removeCallbacks(waitRun); Stats.inc(this, "back_to_app")
        }
        if (openApp(guide, nodes, pkg)) return
        if (sensitive(pkg, nodes)) {   // nothing is sent from these screens
            hideRing(); showLabel("For your safety I cannot guide you on this screen. Please do it yourself, or ask someone you trust.", false); return
        }
        if (installTrouble(nodes, pkg)) return   // v0.86: the phone is full, offline, or waiting for Wi-Fi: said on the phone
        val now = nodes.mapNotNull { (it.text ?: it.contentDescription)?.toString() }.take(60).toSet()
        val t = System.currentTimeMillis()
        if (StepNav.newPage(lookWords, now)) pageAt = t
        if (now.any { it.isNotBlank() && !StepNav.browserBar(it) }) lookWords = now
        // Typing changes the screen with every key. Never ask the AI in the middle of a word ("st" gave "you are in the
        // wrong part of Settings"). A result that matches the word they were told to type gets a ring at once, on the phone.
        if (typingAt > 0 && !StepNav.typedHere(typedPkg, pkg)) { typingAt = 0L; typedText = "" }   // v0.144: typed in another app
        if (typingAt > 0 && pkg == Guides.aiPkg) {
            val want = if (Guides.road != null) null else typeWord()
            val hit = if (want != null) nodes.firstOrNull { n -> !n.isEditable && n.isVisibleToUser && area(n) > 0 && norm(txt(n)) == norm(want) } else null
            if (hit != null) {
                typingAt = 0L
                if (norm(Guides.aiStep?.match?.firstOrNull()) != norm(txt(hit))) { pointLocal(hit, pkg, now); return }
                Guides.aiLabels = now   // already pointing at it
            } else if (t - typingAt < 1500) {
                hideRing(); handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 1550)
                note(aiProgress() ?: "", "Typing" + (if (want != null) ", watching for \u201C$want\u201D in the results" else "") +
                    ". The AI is asked when they pause.", nodes, pkg)
                return
            } else {
                // They paused. Ask again only for a search or a word we told them to type, never while they write a message.
                if (typedText.isNotEmpty() && (typedSearch || want != null)) {
                    nextNote = if (typedSearch) "They typed \u201C$typedText\u201D in the search box." else "They typed in a box."
                    reask = true
                }
                typingAt = 0L
            }
        }
        if (Guides.road != null && roadLook(guide, nodes, pkg, now, t)) return   // v0.166: a free guide knows this page
        // Scrolling: once it stops, check the step still fits. If what we pointed at slid out of sight (or sits outside the
        // list, like a search box under the title bar), ask again once, so the AI can point at what shows now.
        if (scrollPending && pkg == Guides.aiPkg && !Guides.aiBusy) {
            if (t - scrolledAt < 700) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 720) }
            else {
                scrollPending = false
                val stp = Guides.aiStep
                val fresh = now.count { it !in Guides.aiLabels }
                if (stp != null && stp === aheadStep && find(nodes, stp) == null && (scrollAtEnd || ++aheadMisses >= 2)) {
                    // "Scroll down to find Storage", but it is not in this list (Samsung keeps it under Device care): ask again.
                    aheadMisses = 0; aheadStep = null; reask = true
                    nextNote = "They scrolled the list twice but \u201C${stp.match.firstOrNull() ?: ""}\u201D is not in it."
                }
                else if (stp != null && stp !== errStep && stp !== aheadStep && scrollAsked !== stp && fresh >= 3 && !choosing(stp, now)) {
                    val n = if (stp.match.isNotEmpty()) find(nodes, stp) else null
                    val r = n?.let { val rr = Rect(); it.getBoundsInScreen(rr); rr }
                    val box = scrollBox
                    val stillGood = n != null && r != null && n.isVisibleToUser && box != null && box.contains(r) &&
                        (ringStep !== stp || r.height() >= firstRect.height() * 0.8)
                    if (!stillGood) { scrollAsked = stp; reask = true; nextNote = "They scrolled the list." }
                }
            }
        }
        // Still the same screen as when we last asked? (same app, and most words unchanged). While they scroll to find what
        // we are looking for, the words change a lot but it is still the same step.
        val st = Guides.aiStep
        // v0.157: a page that stays without words is not the page we asked about; nor is one with words after one without
        val blank = now.isEmpty() && Guides.aiLabels.isNotEmpty()
        if (!blank) blankAt = 0L else if (blankAt == 0L) { blankAt = t; handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, StepNav.BLANK_MS + 50) }
        val other = (blank && t - blankAt >= StepNav.BLANK_MS) || (st != null && st !== errStep && Guides.aiLabels.isEmpty() && StepNav.wordsCame(Guides.aiLabels, taggedLabels(nodes).toSet()))
        val same = !reask && !other && pkg == Guides.aiPkg && ((st != null && st === aheadStep) ||
            (st != null && choosing(st, now)) ||         // v0.156: a scrolled list of their own photos is not a new one
            StepNav.sameWords(Guides.aiLabels, now)) &&   // v0.141: a much bigger screen is a new one (#116)
            !(Guides.aiBusy && st != null && st === oldStep)   // v0.156: never the last page's step again while the helper looks
        // v0.147 (#131): "Tap the video you want." stayed after they ticked their video in the phone's picker (only the count
        // changed, so it was "the same screen"). After their tap, the button that finishes choosing, with no helper.
        // v0.148: or once the count beside Done goes up, for pickers that never report the tap (StepNav.countChanged)
        if (st != null && same && st.match.isEmpty() && (chosenTapAt > stepAt || StepNav.countChanged(Guides.aiLabels, now))) {
            chosenTapAt = 0L
            if (st !== roadStep) StepNav.chosenNext(st.say["en"] ?: "", nodes.map { txt(it) })?.let { w -> nodes.firstOrNull { txt(it) == w }?.let { pointLocal(it, pkg, now); return } }
        }
        if (st != null && same) {
            val pr = pointRect
            if (st === pointFor && pr != null) {   // a button with no words, found in the screen picture
                // v0.137: only on the screen in that picture. Scrolled, a new page, or words now: look again.
                if (StepNav.spotMoved(stepAt, screenAt, scrolledAt, Guides.aiLabels.isEmpty(), now.isEmpty())) {
                    pointFor = null; pointRect = null; hideRing(); reask = true
                    nextNote = "The screen changed since the picture: they scrolled or opened another page."
                    aiRefresh(guide, nodes, pkg); return
                }
                // v0.161: or part of the page changed under it: the arrow they tapped is now a menu (StepNav.spotChanged)
                if (t - stepAt > 600 && spotLooks < StepNav.SPOT_LOOKS && StepNav.spotChanged(Guides.aiLabels, now, spotKb, imeTop != null)) {
                    spotLooks++; pointFor = null; pointRect = null; hideRing(); reask = true
                    nextNote = "Part of the screen changed since the picture: they tapped something."
                    aiRefresh(guide, nodes, pkg); return
                }
                show(Rect(pr))
                showLabel(st.say[Guides.lang] ?: st.say["en"] ?: "", pr.centerY() > resources.displayMetrics.heightPixels / 2, false, aiProgress())
                return
            }
            val node = if (st.match.isNotEmpty()) find(nodes, st) else null
            // What we pointed at is gone (they went back, or opened something else): drop the old card and ask again,
            // instead of leaving "Tap your video" on YouTube's home screen. A short grace covers screens still moving.
            val gone = node == null && st.match.isNotEmpty() && st !== aheadStep && st !== errStep && st !== roadStep &&
                Recheck.goneMayAsk(goneAsked, st, goneAskedAt, screenAt) && (ringStep === st || screenAt > stepAt + 300 ||
                    StepNav.lateAnswer(st.match.firstOrNull() ?: "", Guides.aiLabels, now))   // v0.157
            if (gone) {
                if (goneSince == 0L) goneSince = t
                if (t - goneSince >= 600) {
                    goneSince = 0L; goneAsked = st; goneAskedAt = t; reask = true; nextNote = "What we pointed at is gone: they went back or opened something else."
                    hideRing(); aiRefresh(guide, nodes, pkg); return
                }
                handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 650)
            } else goneSince = 0L
            // v0.157: "One moment…": look again by itself (StepNav.waitSay)
            if (st !== roadStep && st.match.isEmpty() && !Guides.aiBusy && waitAsks < StepNav.WAIT_ASKS && StepNav.waitSay(st.say["en"] ?: "")) {
                val left = StepNav.WAIT_MS - (t - stepAt)
                if (left <= 0) { waitAsks++; reask = true; nextNote = "They waited. Look at the screen again."; aiRefresh(guide, nodes, pkg); return }
                handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, left + 50)
            }
            val nodeRect = node?.let { val rr = Rect(); it.getBoundsInScreen(rr); rr }
            note(aiProgress() ?: "", when {
                st === roadStep -> "A free guide, no AI. " + (if (node != null) "Ring on \u201C${st.match[0]}\u201D, found by $foundHow." else if (st.match.isEmpty()) "Words only." else "\u201C${st.match[0]}\u201D is further down.")
                st.match.isEmpty() -> "The AI gave words only, nothing to point at."
                node != null -> "The AI chose \u201C${st.match[0]}\u201D. Ring on it, found by $foundHow."
                else -> "The AI chose \u201C${st.match[0]}\u201D, but it is not on this screen."
            }, nodes, pkg, nodeRect)
            if (node != null) {
                hideSwipe()
                val wantsSwitch = st.say.values.any { it.contains("switch", true) }
                // point at the real switch, not just its word (only when the step is about a switch)
                val rn = (if (wantsSwitch) switchFor(nodes, st.match) else null) ?: switchNear(node)
                    ?: (if (wantsSwitch) rowSwitchOf(node, rowSwitches(nodes)) else null) ?: tileOf(node)   // v0.122: a switch beside its word
                val r = Rect(); rn.getBoundsInScreen(r)
                // v0.122: test phones see when a switch step found no switch, so the next recording shows the cause
                if (wantsSwitch && !isSwitchLike(rn)) note(aiProgress() ?: "", "The step is about a switch, but no switch was found beside \u201C${st.match[0]}\u201D: the ring is on its word.", nodes, pkg, Rect(r))
                if (ringStep !== st) { ringStep = st; firstRect.set(r) }
                show(r); track(rn)
                val words = if (st === aheadStep) tapWords(txt(node)) else noted(st).say   // "Scroll down to find Storage" became "Tap Storage"
                showLabel(words[Guides.lang] ?: words["en"] ?: "", r.centerY() > resources.displayMetrics.heightPixels / 2, false, aiProgress())
            } else {
                hideRing(); showLabel(noted(st).let { it.say[Guides.lang] ?: it.say["en"] } ?: "", isHome(pkg), false, aiProgress())
                // Show the swipe only when the step says to swipe up or scroll down; never for an error or anything else.
                val wantsSwipe = st !== errStep && st.say.values.any { swipeWords.containsMatchIn(it) }
                // v0.164: they are choosing and have scrolled: they know how
                if (wantsSwipe && !(scrolledAt > stepAt && StepNav.choiceOf(st.say["en"] ?: "") != null) && !listEnd()) showSwipe() else hideSwipe()
            }
            return
        }
        // v0.164: they only scrolled the list they choose from, and it all changed: once it rests, the card stays while the helper looks
        if (!Guides.aiBusy && st != null && st !== errStep && st.match.isEmpty() && StepNav.choiceOf(st.say["en"] ?: "") != null &&
            scrolledAt > maxOf(Guides.aiLast, screenAt, maxOf(chosenTapAt, pageAt))) {
            if (t - scrolledAt < 700) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 720); return }
            if (nextNote.isEmpty()) nextNote = "They scrolled the list."
        }
        note(aiProgress() ?: "", if (Guides.aiBusy) "Waiting for the AI\u2026 ${(t - askStart) / 1000} s" + (if (t - askStart > 6000 && System.currentTimeMillis() - Server.lastOkAt > 10 * 60_000L) " (the server was asleep?)" else "")
            else if (reask) "They scrolled or typed. Asking the AI again." else "New screen. Asking the AI what to tap.", nodes, pkg)
        // A new screen, or no step yet: ask again, but not more often than every 2 seconds.
        hideRing(); hideSwipe(); waitTop = isHome(pkg)
        // v0.156: they scrolled or typed on the same page: the card stays as it is while the helper looks (StepNav.samePageNote)
        if (!Guides.aiThinking && st != null && st !== errStep && label != null && StepNav.samePageNote(nextNote)) oldStep = null
        else if (!Guides.aiThinking) {
            val slow = Guides.aiBusy && t - askStart >= 6000
            // v0.123: the last step's words only while its button is still here (Waiting.keepOldStep)
            val keep = st != null && Waiting.keepOldStep(Guides.aiPkg, pkg, st.match.isNotEmpty() && find(nodes, st) != null)
            oldStep = if (keep) null else st
            waitLabel(if (slow) waitText() else if (keep) st?.say?.get(Guides.lang) ?: st?.say?.get("en") ?: "Looking\u2026" else "Looking\u2026", waitTop, keep && !slow)
        }
        if (!Guides.aiBusy) {
            if (System.currentTimeMillis() - Guides.aiLast > 1200) askNext(guide, nodes, pkg)
            else { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 1300) }
        }
    }

    // ---- v0.166 (the owner, 24 Dec: no money for the AI): the free guides. Roads knows the pages of eleven everyday tasks; here its step
    // is put on the card like a Smart guide's, with no helper asked and nothing sent. A page it does not know: wait a moment (a page
    // may still be opening), then the helper looks, if they agreed to it and it can be reached; else plain words about what comes next.
    private var roadAns: Roads.Answer? = null
    private var roadStep: Step? = null
    private var roadLostAt = 0L; private var roadQuiet = 0L
    private var noHelperUntil = 0L
    private val ROAD_WAIT_MS = 2000L; private val NO_HELPER_REST_MS = 10 * 60_000L
    private fun helperMayLook(t: Long) = Server.configured && t >= noHelperUntil && getSharedPreferences("sg", MODE_PRIVATE).getBoolean("smart_ok", false)
    private fun lookAgain(ms: Long) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, ms) }

    // true: nothing more to do in this look. false: go on, with the step now (Guides.aiStep), or to ask the helper (no step).
    private fun roadLook(guide: Guide, nodes: List<AccessibilityNodeInfo>, pkg: String, now: Set<String>, t: Long): Boolean {
        val id = Guides.road ?: return false
        if (Guides.aiThinking || Guides.aiBusy || Guides.aiStuck) return false   // Help: the helper looks
        Guides.roadHold?.let { if (pkg == Guides.aiPkg && StepNav.sameWords(it, now)) return false; Guides.roadHold = null; roadLostAt = 0L }   // the helper's step, while its page stays
        if (nextNote.startsWith("They tapped Skip") && helperMayLook(t)) return false
        if (roadQuiet > t) { lookAgain(roadQuiet - t + 30); return true }
        Guides.roadMem["gps"] = if (locationOn()) "on" else "off"   // v0.173: for Maps and "Send your location"
        val known = Roads.next(id, taggedLabels(nodes, true), Guides.aiGoal, Guides.roadMem)
        if (known == null) {
            if (roadLostAt == 0L) roadLostAt = t
            if (t - roadLostAt < ROAD_WAIT_MS) { hideRing(); hideSwipe(); waitLabel("Looking\u2026", isHome(pkg)); lookAgain(400); return true }
            note(aiProgress() ?: "", "A free guide, but this page is not one it knows.", nodes, pkg)
            if (roadAns?.key != "lost") { Stats.inc(this, "road_lost"); RoadCheck.lost(id, Guides.roadAt); saveCheck() }
            if (helperMayLook(t)) {
                if (Guides.aiStep != null && Guides.aiStep === roadStep) { Guides.aiStep = null; reask = true; if (nextNote.isEmpty()) nextNote = "A page this guide does not know." }
                return false
            }
        } else roadLostAt = 0L
        val a = known ?: Roads.lost(id, Guides.roadAt)
        if (a.done) { Stats.inc(this, "road_done"); finish(Guide(guide.id, guide.title, mapOf("en" to a.say), emptyList(), emptyList())); return true }
        if (!a.same(roadAns)) {
            val lab = a.label
            val say = if (lab != null && a.say == "Tap \u201C$lab\u201D.") tapWords(lab) else mapOf("en" to a.say)
            val step = Step(if (lab != null) listOf(lab) else a.look?.let { StepNav.alsoCalled(it) } ?: emptyList(), say, null)
            roadAns = a; roadStep = step; stepAt = t; goneSince = 0L; aheadMisses = 0
            aheadStep = if (a.look != null) step else null; pointFor = null; pointRect = null
            if (Guides.aiHistory.lastOrNull() != a.say) Guides.aiHistory.add(a.say)   // what Help is told of the way so far
            StepNav.remember(Guides.aiShown, step); endPeek(); bumpProgress()
            if (known != null) { Guides.roadAt = a.at; RoadCheck.found(id, a.at); saveCheck() }
            speak(step); buzz(false)
        } else if (a.look != null) aheadStep = roadStep
        Guides.aiStep = roadStep; Guides.aiPkg = pkg; Guides.aiLabels = now; Guides.aiTapped = false
        reask = false; scrollPending = false; nextNote = ""
        if (StepNav.waitSay(a.say)) handler.postDelayed(lateRun, 2000)   // a download, "Please wait": look again by itself
        return false
    }
    // Help, or a page it does not know, and the helper could not be reached (no data, no credit): the free guide goes on by itself
    private fun roadNoHelper(asked: Boolean) {
        noHelperUntil = System.currentTimeMillis() + NO_HELPER_REST_MS
        if (asked) { Stats.inc(this, "help_no_helper"); helperNoteUntil = System.currentTimeMillis() + StepNav.NO_HELPER_MS; handler.postDelayed(lateRun, StepNav.NO_HELPER_MS + 100) }
        chatChip?.visibility = View.GONE; nextNote = ""; roadAns = null; errStep = null
        bumpProgress(); refresh()
    }

    // v0.156: still choosing their own photo, video or file in the same list (StepNav.stillChoosing)
    private fun choosing(st: Step, now: Set<String>) =
        st !== errStep && st.match.isEmpty() && pointFor !== st && !StepNav.ticked(Guides.aiLabels, now) && (StepNav.stillChoosing(st.say["en"] ?: "", Guides.aiLabels, now) || sameList(st, now))
    // v0.164: a web page's list, or any other with few fixed buttons (StepNav.sameList), compared with the last look at it
    private fun listEnd() = scrollAtEnd && scrolledAt > maxOf(screenAt, pageAt)   // v0.165: this page is scrolled to its end
    private var listFor: Step? = null; private var listSeen: Set<String> = emptySet(); private var listAt = 0L
    private fun sameList(st: Step, now: Set<String>): Boolean {
        if (listFor !== st) { listFor = st; listSeen = Guides.aiLabels; listAt = stepAt }
        if (!StepNav.sameList(st.say["en"] ?: "", listSeen, now, scrolledAt > listAt)) return false
        listSeen = now; listAt = System.currentTimeMillis()
        return true
    }

    private fun askNext(guide: Guide, nodes: List<AccessibilityNodeInfo>, pkg: String) {
        if (Guides.aiAsked >= 20) {
            Guides.active = null; hideRing(); lastCardFor(4000)
            showLabel("Let’s stop here. Ask me again if you still need help.", false); return
        }
        val labels = taggedLabels(nodes)
        val stuck = Guides.aiStuck
        val sp = getSharedPreferences("sg", MODE_PRIVATE)
        val pics = Build.VERSION.SDK_INT >= 30
        val auto = pics && sp.getBoolean("shot_ok", false) && sp.getBoolean("shot_auto", false)
        val sparse = labels.size < 3
        // Almost no words right after a screen opens: usually still loading (a splash screen). Wait a moment.
        if (sparse && !stuck && System.currentTimeMillis() - screenAt < 2000) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 700); return }
        // v0.164: a browser with nothing yet below its own bar: the page is on its way (StepNav.webPageEmpty)
        val white = !stuck && StepNav.webPageEmpty(pkg, nodes.mapNotNull { n ->
                val w = txt(n); if (w.isEmpty() || (n.className ?: "").contains("WebView")) null else w to Rect().also { n.getBoundsInScreen(it) }.centerY() }, resources.displayMetrics.heightPixels)
        if (!white) whiteAt = 0L else if (whiteAt == 0L) whiteAt = System.currentTimeMillis()
        if (white && System.currentTimeMillis() - whiteAt < StepNav.WHITE_MS) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 400); return }
        // Words are not enough: an app that draws its own buttons (Facebook Lite, games), or the AI asked to see an icon.
        val wordsShort = ScreenWords.wordsShort(labels) || wantPicture   // v0.117: icons only counts too
        wantPicture = false
        if (wordsShort && !stuck && pics && !sp.contains("shot_auto")) { reask = false; askShotConsent(auto = true); return }   // ask once, when it helps
        // After Help, or when words are not enough and the person agreed, a picture of the screen goes too.
        val wantShot = pics && sp.getBoolean("shot_ok", false) && (stuck || (wordsShort && auto))
        if (labels.isEmpty() && !wantShot) {
            reask = false; hideRing()
            note("Smart guide", ScreenWords.noWordsNote(nodes.size, windowsSeen), nodes, pkg)   // v0.107: test phones see why
            // v0.113: not the end any more. The helper is asked once for this screen, with no words: it says what people
            // usually tap here. Only when that was just asked do the old words show (and only if nothing better is showing).
            val key = ScreenWords.blindKey(pkg, screenAt); val nowMs = System.currentTimeMillis()
            val ask = ScreenWords.askBlind(key, blindKey, nowMs - blindAt)
            blindRow = ScreenWords.blindRow(blindRow, key != blindKey, false)
            if (ask) { if (key != blindKey) blindSay = ""; blindKey = key; blindAt = nowMs }
            // v0.114: asked already: the helper's words for this screen stay on the card (never "Looking…" over and over)
            else showLabel(ScreenWords.blindCard(blindSay, when {
                !pics -> "I cannot read the words in this app, so I cannot point here. Ask someone you trust, or tap Stop."
                sp.contains("shot_ok") && !sp.getBoolean("shot_ok", false) -> "I cannot read the words in this app. Turn on Screen pictures in ScreenGuide\u2019s settings, or ask someone you trust."
                else -> "I cannot read the words in this app. Tap Help, so I can look at a picture of the screen."
            }, Server.tester, ScreenWords.noWordsNote(nodes.size, windowsSeen)), false)
            if (!ask) return
        } else blindRow = ScreenWords.blindRow(blindRow, false, labels.isNotEmpty())
        // v0.159: a page with no words may still be loading: the phone looks by itself first (Flat), and asks once it is there
        if (labels.isEmpty() && wantShot && !stuck && flatLooks < Flat.LOOKS) {
            if (flatLooks >= 2 && Guides.lang == "en") waitLabel("One moment. This page is still loading.", waitTop)
            if (!flatBusy) looksLoading { loading ->
                flatLooks = if (loading) flatLooks + 1 else Flat.LOOKS
                handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, if (loading || Build.VERSION.SDK_INT <= 30) Flat.AGAIN_MS else 450)
            }
            return
        }
        flatLooks = 0
        Stats.inc(this, "ai_steps"); Guides.aiBusy = true; Guides.aiAsked++; Guides.aiPkg = pkg; Guides.aiLast = System.currentTimeMillis()
        askStart = Guides.aiLast; handler.removeCallbacks(waitRun); handler.postDelayed(waitRun, 6000); reask = false
        stale.asked(Guides.aiStep)   // looking again: the watcher must not call the old step "stayed" meanwhile
        val told = nextNote; nextNote = ""
        Guides.aiLabels = nodes.mapNotNull { (it.text ?: it.contentDescription)?.toString() }.take(60).toSet()
        Guides.aiStuck = false
        val tapped = Guides.aiTapped; Guides.aiTapped = false
        Server.held = leftOut(nodes)   // v0.161 (#154)
        val goal = Guides.aiGoal; val lang = Guides.lang; val hist = ArrayList(Guides.aiHistory); val plan = Guides.aiPlan
        if (pkg != Guides.aiPathPkg) { Guides.aiPathPkg = pkg; Breadcrumbs.add(Guides.aiPath, screenName(pkg)) }
        val path = ArrayList(Guides.aiPath)
        val apps = if (Guides.aiNeedsApps) { Guides.aiNeedsApps = false; installedApps() } else emptyList()
        val id = Server.installId(this)
        fun send(image: String) {
            if (image.isNotEmpty()) Stats.inc(this, "screen_pictures")
            Thread {
                val t0 = System.currentTimeMillis()
                val row = if (labels.isEmpty()) blindRow else 0
                if (labels.isEmpty()) Guides.aiUnseen = true   // v0.127: never kept as a learned task (Recipes.keep)
                val r = Server.unseen(row) { Server.next(goal, lang, id, labels, hist, stuck, apps, told, plan, image, level(), tapped, path) }
                val ms = System.currentTimeMillis() - t0
                handler.post {
                    if (Server.tester) {
                        if (r.watch > watchSeen) flashRed(); watchSeen = r.watch; if (r.watchStep > 0) watchShot(r.watchStep, true)
                        // As long as the phone waited, network included (3 Nov: 20 s, which the server's own clock missed)
                        if (r.ok && r.watchStep > 0 && ms > Watch.SLOW_MS) { val n = r.watchStep; Thread { reportSlow(id, n, ms) }.start() }
                    }
                    aiNote = (if (!r.ok) "Problem after ${ms / 100 / 10.0} s: ${Server.lastProblem.ifEmpty { r.say }.take(70)}" else Watch.answerNote(ms, r.strong, image.isNotEmpty())) +
                        "  \u00B7  Goal: " + goal.substringBefore(" (about:").take(50)
                    Guides.aiBusy = false; Guides.aiThinking = false; handler.removeCallbacks(thinkRun); handler.removeCallbacks(waitRun)
                    if (Guides.active !== guide) return@post
                    if (Guides.aiBack) { refresh(); return@post }   // v0.163: they left the app: this answer is for a page that is gone
                    if (!r.ok && backToGuide()) return@post   // v0.89: Help left a built-in guide; the helper could not be reached
                    if (Guides.road != null) { if (!r.ok) { roadNoHelper(stuck); return@post } else Guides.roadHold = Guides.aiLabels }   // v0.166
                    if (r.ok) { helpFrom = null; helpAi = null }   // the helper answered: the Smart guide goes on from here
                    // v0.136: the look at the end of a learned guide could not be had (no data, no credit): it ends as before
                    if (!r.ok && Guides.aiKnown > 0) endOf?.let { e -> finish(e); endOf = null; return@post }
                    if (!r.ok) {
                        val err = Step(emptyList(), mapOf(lang to r.say.trimEnd('.') + (if (r.limited) ". Or open ScreenGuide, tap Your plan, and watch a short ad for more."
                            else ". Tap Help to try again.")), null)
                        Guides.aiStep = err; errStep = err; pointFor = null; pointRect = null
                        speak(err); refresh(); return@post
                    }
                    // v0.164: it is about the page before its words had come (StepNav.pageCame): not said, not a step; look again
                    val late = if (stuck || image.isNotEmpty() || cameFor != 0L) false else rootInActiveWindow?.let { root ->
                        root.packageName?.toString() == pkg && StepNav.pageCame(Guides.aiLabels, candidates(root).mapNotNull { (it.text ?: it.contentDescription)?.toString() }.take(60).toSet()) } == true
                    if (late) {
                        cameFor = askStart; Stats.inc(this, "late_page"); reask = true
                        if (nextNote.isEmpty()) nextNote = told
                        refresh(); return@post
                    }
                    cameFor = 0L
                    if (labels.isEmpty() && image.isEmpty() && !r.done) blindSay = r.say   // v0.114: kept for as long as that screen stays
                    if (r.done) {
                        val trail = ArrayList(Guides.aiTrail)
                        if (trail.size > Guides.aiKnown && Recipes.keep(trail.size, Guides.aiJustOpen, trail.firstOrNull()?.match?.firstOrNull() == Guides.aiApp, Guides.aiUnseen)) {
                            val sw = trail.last().say.values.any { it.contains("switch", true) }
                            Recipes.save(this, Guides.aiGoal, trail, sw)
                            Server.learned(this, Guides.aiGoal, Recipes.stepsJson(trail), sw)   // the next phone of this kind can skip the AI
                            Stats.inc(this, "tasks_learned")
                        }
                        finish(Guide(guide.id, guide.title, mapOf(lang to r.say), emptyList(), emptyList()))
                        return@post
                    }
                    val say = tighten(r.say, r.label != null)
                    val prev = Guides.aiStep
                    if (prev != null && prev !== errStep && r.label != null && norm(prev.match.firstOrNull()) == norm(r.label)) {
                        refresh(); return@post   // a re-check gave the same answer: keep the step, its number and its ring
                    }
                    if (!StepNav.waitSay(say)) waitAsks = 0
                    // v0.157: the same words again, with nothing to point at (they scrolled, or waited): the step stays, not said aloud again
                    if (prev != null && prev !== errStep && prev !== aheadStep && prev.match.isEmpty() && pointFor == null && r.label == null &&
                        r.lookFor == null && r.x == null && !r.needPicture && prev.say[lang] == say) {
                        stepAt = System.currentTimeMillis(); refresh(); return@post
                    }
                    // v0.164: after a scroll, the same choice in other words ("tap the website you want", "choose the website you want")
                    if (prev != null && prev !== errStep && prev !== aheadStep && prev.match.isEmpty() && pointFor == null && r.label == null && r.x == null &&
                        !r.needPicture && told.startsWith("They scrolled") && StepNav.sameChoice(prev.say["en"] ?: "", say)) {
                        stepAt = System.currentTimeMillis(); listFor = null; refresh(); return@post
                    }
                    if (Guides.aiHistory.lastOrNull() != say) { Guides.aiHistory.add(say); if (Guides.aiHistory.size > 1 && !StepNav.counts(told, prev != null && prev !== errStep, scrolledAt, maxOf(stepAt, screenAt, StepNav.settled(pageAt)))) Guides.aiRestated++ }
                    bumpProgress()   // v0.164: a new step just came: Help does not light up on it after 4 seconds
                    val ahead = r.label == null && r.lookFor != null && r.x == null
                    val step = Step(if (r.label != null) listOf(r.label) else if (ahead) StepNav.alsoCalled(r.lookFor!!) else emptyList(), mapOf(lang to say), null)
                    Guides.aiStep = step; aheadStep = if (ahead) step else null; aheadMisses = 0; stepAt = System.currentTimeMillis(); goneSince = 0L
                    StepNav.remember(Guides.aiShown, step); endPeek()
                    // The AI named an icon it cannot point at from words (+, three dots): look at a picture next, if allowed.
                    if (r.needPicture && image.isEmpty() && Build.VERSION.SDK_INT >= 30) {
                        val sp = getSharedPreferences("sg", MODE_PRIVATE)
                        if (!sp.contains("shot_auto") || (sp.getBoolean("shot_ok", false) && sp.getBoolean("shot_auto", false))) { wantPicture = true; reask = true }
                    }
                    val rx = r.x; val ry = r.y
                    if (r.label == null && rx != null && ry != null && image.isNotEmpty() && shotW > 0) {
                        val cx = (rx * shotW).toInt(); val cy = (ry * shotH).toInt(); val half = dp(30)
                        pointFor = step; pointRect = Rect(cx - half, cy - half, cx + half, cy + half); spotKb = imeTop != null
                        // v0.157: the whole button, when its edges are clear in that picture (SpotBox)
                        val k = shotW / maxOf(1, spotW).toFloat()
                        spotPix?.let { SpotBox.find(it, spotW, spotH, (cx / k).toInt(), (cy / k).toInt()) }?.let { b ->
                            pointRect = Rect((b[0] * k).toInt(), (b[1] * k).toInt(), (b[2] * k).toInt(), (b[3] * k).toInt())
                        }
                    } else { pointFor = null; pointRect = null }
                    spotPix = null
                    speak(step); buzz(false)
                    refresh()
                }
            }.start()
        }
        if (wantShot) captureScreen { send(it) } else send("")
    }

    // v0.86 (the owner's list): an install stopped because the phone is full, offline, or waiting for Wi-Fi. Said on the
    // phone, with the words "Error messages explained" already has (Nyanja and Bemba too), and a ring on the store's own
    // button when it shows one. No AI is asked until the words go.
    private var troubleSaid = ""
    private fun installTrouble(nodes: List<AccessibilityNodeInfo>, pkg: String): Boolean {
        val lines = nodes.mapNotNull { txt(it).takeIf { s -> s.isNotEmpty() } }
        val kind = Trouble.installProblem(Guides.aiGoal, lines) ?: run { troubleSaid = ""; return false }
        val say = when (kind) {
            "storage" -> errorTips.first { it.id == "storage" }.say
            "internet" -> errorTips.first { it.id == "internet" }.say
            else -> mapOf("en" to Trouble.WIFI_WAIT)
        }
        val fix = nodes.firstOrNull { n -> !n.isEditable && area(n) > 0 && Trouble.isFix(kind, txt(n)) }
        hideSwipe()
        val r = fix?.let { val t = target(it); val rr = Rect(); t.getBoundsInScreen(rr); show(rr); track(t); rr }
        if (r == null) hideRing()
        note(aiProgress() ?: "", "Install problem on the screen ($kind). Said on the phone, no AI." + (if (r != null) " Ring on the store's own button." else ""), nodes, pkg, r)
        showLabel(say[Guides.lang] ?: say["en"] ?: "", r?.let { it.centerY() > resources.displayMetrics.heightPixels / 2 } ?: true, false, aiProgress())
        if (troubleSaid != kind) { troubleSaid = kind; Stats.inc(this, "install_trouble_$kind"); speak(Step(emptyList(), say, null)); buzz(false) }
        handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 1500)
        return true
    }

    // Stage one of a Smart guide: get into the app. Done on the phone, like the built-in guides: the icon gets a
    // ring at once, the swipe arrow shows when it is not on screen, and no AI is asked. True while still in this stage.
    private var appSaid = ""
    private var sayFind = ""
    // The apps' names, to recognise the list of all apps by its A-Z order. Read again every 10 minutes (new installs).
    private fun launcherNames(): List<String> = Guides.keptApps(this).names   // v0.161: kept (Guides.warmApps)
    private fun hint(n: AccessibilityNodeInfo) = if (Build.VERSION.SDK_INT >= 26) n.hintText?.toString()?.trim() ?: "" else ""
    private var hiddenOffered = ""
    private var typedAllAt = 0L
    private fun offerOpen(app: String, pkg: String) {
        Stats.inc(this, "app_hidden")
        showInfo(app, FindApp.hidden(app), 0xFF145A3D.toInt(), listOf("Open $app" to {
            hideInfo()
            packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { i ->
                try { startActivity(i) } catch (_: Exception) {}
            }
            Unit
        }), true)
    }
    // v0.94 (the owner's test, 8 Nov: XTheme is part of Infinix's home screen, not an app on the list): found by the name
    // under its icon only (no package). Done when they tap the icon with that name.
    private fun nameTapped(e: AccessibilityEvent): Boolean {
        val app = Guides.aiApp ?: return false
        if (Guides.aiAppPkg != "" || Guides.aiInApp || Guides.active?.id != "ai") return false
        val said = listOfNotNull(e.source?.text?.toString(), e.source?.contentDescription?.toString(), e.text?.joinToString(" "))
        if (said.none { FindApp.sameName(it, app) }) return false
        Stats.inc(this, "open_by_name_done")
        Guides.aiInApp = true
        val g = Guides.active ?: return false
        finish(Guide(g.id, g.title, mapOf("en" to "Well done! $app is open.", "ny" to "Zabwino! $app yatseguka.", "bem" to "Nawamya! $app yaisuka."), emptyList(), emptyList()))
        return true
    }

    private var spotKb = false; private var spotLooks = 0   // v0.161: was the keyboard up when that picture was taken; looks on this page
    private var nameRung = false   // v0.95: the icon of an app found by name only was rung

    // The app opened: done if that was all, the next step inside it if there is one (Safe folder in Files), or the helper
    // takes over inside it. Returns true when the opening guide is over.
    private fun openingDone(guide: Guide): Boolean {
        val app = Guides.aiApp ?: return false
        if (Guides.aiInApp) return false
        val q = "\u201C$app\u201D"
        Guides.aiInApp = true
        if (Guides.aiBack) {   // v0.163: not a new step: the helper goes on from the page they find there
            Guides.aiBack = false; Guides.aiStep = null; Guides.aiLast = 0L; Guides.aiLabels = emptySet(); hideRing(); return false
        }
        Guides.aiTrail.add(Step(listOf(app), mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q."), null)); Guides.aiHistory.add("Tap $q.")
        if (!Guides.aiJustOpen) { Guides.aiStep = null; Guides.aiLast = 0L; return false }   // now the AI helps inside the app
        val then = Guides.aiThen
        if (then != null) {   // v0.95 (the owner's test, 8 Nov): Safe folder: Files opened, now its row, with no helper
            val tq = "\u201C$then\u201D"
            Guides.active = Guide("then", mapOf("en" to "Open $then"), mapOf("en" to "Well done! $then is open."),
                listOf(Step(listOf(then), mapOf("en" to "Tap $tq."), null)), emptyList(), "last_tap")
            Guides.index = 0; spokenFor = -1
            handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 400)
            return true
        }
        finish(Guide(guide.id, guide.title, mapOf("en" to "Well done! $app is open.", "ny" to "Zabwino! $app yatseguka.",
            "bem" to "Nawamya! $app yaisuka."), emptyList(), emptyList()))
        return true
    }

    // The bottom of the list this is in (the list of all apps), or null when it is in none
    private fun listBottom(n: AccessibilityNodeInfo): Int? {
        var p = n.parent; var i = 0
        while (p != null && i++ < 6) { if (p.isScrollable) return Rect().also { r -> p?.getBoundsInScreen(r) }.bottom; p = p.parent }
        return null
    }

    private fun openApp(guide: Guide, nodes: List<AccessibilityNodeInfo>, pkg: String): Boolean {
        val app = Guides.aiApp ?: return false
        val appPkg = Guides.aiAppPkg ?: return false
        if (Guides.aiInApp) return false
        val lang = Guides.lang
        val q = "\u201C$app\u201D"
        val tap = Step(listOf(app), mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q."), null)
        if (pkg == appPkg) return openingDone(guide)
        if (tapOpening && ringRest > 0L) return true   // v0.165: they tapped its icon a moment ago: "Looking…", and no ring over the app that comes up
        val title = (if (Guides.aiBack) aiProgress() else null) ?: StepNav.firstTitle(Guides.aiPlan.size, Guides.aiJustOpen)   // v0.161: its bars from the first step on
        // v0.161: another app opened instead (they tapped the icon beside it): say so, never search inside it
        val homeNow = Teach.homeLike(pkg, isHome(pkg))
        if (!homeNow && appPkg.isNotEmpty() && appSaid.endsWith(app) && StepNav.realApp(pkg, packageName) { hasIcon(it) }) {
            val now = System.currentTimeMillis()
            if (pkg != lostPkg) { lostPkg = pkg; lostSince = now; hideRing() }
            if (now - lostSince < 1200) { handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 1300); return true }
            wrongCard(pkg, app, title, nodes); appSaid = "wrong$app"; return true
        }
        // v0.95 (the owner's test, 8 Nov: XTheme opened inside the home screen, and the card kept saying "Swipe up"): found
        // by name only, rung, and now a screen with no app names on it and nothing named like it to tap: it is open.
        if (appPkg.isEmpty() && nameRung) {
            val installed = launcherNames().map { it.lowercase() }.toSet()
            val apps = nodes.count { n -> txt(n).lowercase() in installed }
            val tappable = nodes.any { n -> !n.isEditable && norm(txt(n)) == norm(app) && (n.isClickable || n.parent?.isClickable == true) }
            val typing = nodes.any { it.isEditable && it.isFocused }
            if (FindApp.leftTheList(apps, tappable, typing)) {
                Stats.inc(this, "open_by_name_done"); Guides.aiInApp = true
                finish(Guide(guide.id, guide.title, mapOf("en" to "Well done! $app is open.", "ny" to "Zabwino! $app yatseguka.",
                    "bem" to "Nawamya! $app yaisuka."), emptyList(), emptyList()))
                return true
            }
        }
        // Never the search box with the name typed in it: the icon that comes up under it
        val icon = nodes.filter { !it.isEditable && norm((it.text ?: it.contentDescription)?.toString()) == norm(app) }.filter { area(it) > 0 }.minByOrNull { area(it) }
            ?: nodes.filter { !it.isEditable && area(it) > 0 && FindApp.isCut(txt(it), app) }.minByOrNull { area(it) }   // "Past Papers …"
        // v0.86: two copies of the app (App twin, Dual apps), one marked as the second: the person chooses
        fun names(n: AccessibilityNodeInfo) = listOfNotNull(n.text?.toString(), n.contentDescription?.toString())
        val mine = nodes.filter { n -> !n.isEditable && area(n) > 0 && names(n).any { FindApp.isCopyOf(it, app) } }
        val copies = if (mine.none { n -> names(n).any { FindApp.isTwin(it, app) } }) 1
            else FindApp.places(mine.map { n -> val rr = Rect(); n.getBoundsInScreen(rr); intArrayOf(rr.left, rr.top, rr.right, rr.bottom) })
        val iconRect = icon?.let { val rr = Rect(); it.getBoundsInScreen(rr); rr }
        // Found by name only: from now on, its name as written under the icon ("XTheme", not "Xtheme")
        if (appPkg.isEmpty() && icon != null) { nameRung = true; txt(icon).takeIf { it.isNotBlank() && it != app }?.let { Guides.aiApp = it } }
        note("Step 1", "Opening \u201C$app\u201D without the AI. " + (if (icon != null) "Ring on its icon" else "Icon not on this screen") +
            (if (Guides.aiJustOpen) ". Done when it opens." else ". The AI takes over inside it."), nodes, pkg, iconRect)
        val key: String
        if (icon != null) {
            val t = target(icon); val r = Rect(); t.getBoundsInScreen(r)
            val twins = copies >= 2
            val low = !twins && lang == "en" && listBottom(t)?.let { StepNav.cutOff(r.top, r.bottom, r.width(), it, resources.displayMetrics.widthPixels) } == true
            if (!low && appSaid == "tap$app" && oddLook(r)) { track(t); return true }   // v0.161: the ring waits for a second look
            if (low) { hideRing(); showSwipe() } else { hideSwipe(); show(r); track(t) }   // v0.156: only a slice of its icon shows
            val words = if (low) StepNav.swipeALittle(app) else if (twins) FindApp.twoCopies(app) else if (Guides.aiBack && lang == "en") StepNav.backSay(app)
                else tap.say[lang] ?: tap.say["en"] ?: ""
            showLabel(words, r.centerY() > resources.displayMetrics.heightPixels / 2, false, title)
            key = if (low) "low" else if (twins) "twins" else "tap"
            if (twins || low) sayFind = words
        } else {
            val home = isHome(pkg)
            // The list of all apps (FindApp.isAppList): its heading, the A-Z index down its side, or app names in A-Z order.
            val shown = nodes.mapNotNull { n -> val rr = Rect(); n.getBoundsInScreen(rr); txt(n).takeIf { it.isNotEmpty() && !rr.isEmpty }?.let { rr to it } }
                .sortedWith(compareBy({ it.first.top }, { it.first.left })).map { it.second }
            // The phone's own Search box (6 Nov, the owner's choice): tap it and type the name, instead of scrolling for it
            val searchNode = nodes.firstOrNull { n -> !(n.isEditable && n.isFocused) && area(n) > 0 && FindApp.isSearchBox(txt(n).ifEmpty { hint(n) }) }
            val list = home && (FindApp.isAppList(shown, launcherNames()) || ownSearch(searchNode, pkg))   // v0.105: Samsung's paged list
            val searched = (appSaid == "search$app" || appSaid == "type$app") && (homeNow || pkg.contains("quicksearchbox"))   // v0.161: the phone's own search only
            val edit = nodes.firstOrNull { it.isEditable && it.isFocused && area(it) > 0 } ?: if (searched) nodes.firstOrNull { it.isEditable && area(it) > 0 } else null
            val way = FindApp.way(home, list, searchNode != null, edit != null, searched)
            // v0.86: its icon is hidden (the A-Z list goes round it, or a search for its whole name finds nothing): offer to
            // open it. The person taps "Open"; ScreenGuide never taps for them.
            val now = System.currentTimeMillis()
            val typedAll = edit != null && FindApp.typedName(txt(edit), app)
            if (!typedAll) typedAllAt = 0L else if (typedAllAt == 0L) { typedAllAt = now; handler.postDelayed(refreshRun, 2600) }
            val hidden = (list && FindApp.hiddenHere(app, shown, launcherNames())) || (typedAll && now - typedAllAt > 2500)
            if (hidden && hiddenOffered != app && appPkg.isNotEmpty()) { hiddenOffered = app; offerOpen(app, appPkg) }
            val up = way == FindApp.Way.SCROLL && FindApp.passed(app, shown, launcherNames())   // v0.182
            val how = FindApp.say(way, app, searchNode?.let { txt(it).ifEmpty { hint(it) } }?.ifEmpty { null } ?: "Search", up)
            val ringOn = when (way) { FindApp.Way.SEARCH -> searchNode?.let { target(it) }; FindApp.Way.TYPE -> edit; else -> null }
            val rr = ringOn?.let { val r = Rect(); it.getBoundsInScreen(r); r }
            if (ringOn != null && rr != null) { show(rr); track(ringOn) } else hideRing()
            showLabel(how, rr?.let { it.centerY() > resources.displayMetrics.heightPixels / 2 } ?: true, false, StepNav.findTitle(title, how, app))
            if (way == FindApp.Way.SWIPE || way == FindApp.Way.SCROLL) showSwipe(up, mid = up) else hideSwipe()
            key = way.name.lowercase() + (if (up) "up" else "")
            sayFind = how
        }
        if (appSaid != key + app) {
            appSaid = key + app
            speak(if (key == "tap") tap else Step(emptyList(), mapOf("en" to sayFind), null))
            buzz(false)
        }
        return true
    }

    // A video length ("0:14") sits on its thumbnail: ring the whole picture, not the small number.
    private val durRx = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")
    private fun tileOf(n: AccessibilityNodeInfo): AccessibilityNodeInfo {
        if (!durRx.matches(txt(n))) return n
        val d = resources.displayMetrics
        val cap = d.widthPixels.toLong() * d.heightPixels / 4
        var c = n
        repeat(4) {
            val p = c.parent ?: return n
            val r = Rect(); p.getBoundsInScreen(r)
            if (r.width().toLong() * r.height() > cap) return n
            if (p.isClickable) return p
            c = p
        }
        return n
    }

    private fun txt(n: AccessibilityNodeInfo) = Tidy.plain((n.text ?: n.contentDescription)?.toString()?.trim() ?: "")   // v0.181: without the letters of icon fonts
    private fun tapWords(w: String): Map<String, String> { val q = "\u201C$w\u201D"; return mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q.") }

    // "Type the word storage." -> "storage". From this step, or the last two (the AI may already have moved on).
    private val typeRx = Regex("\\btype\\s+(?:the\\s+word\\s+|in\\s+)?[\"\u201C']?(\\p{L}[\\p{L}\\- ]{1,25}?)[\"\u201D']?\\s*(?:[.,!]|$|\\s(?:in|into|on)\\b)", RegexOption.IGNORE_CASE)
    private fun typeWord(): String? {
        val texts = listOfNotNull(Guides.aiStep?.say?.values?.joinToString(" ")) + Guides.aiHistory.takeLast(2).reversed()
        for (x in texts) typeRx.find(x)?.let { m -> m.groupValues[1].trim().takeIf { it.length >= 3 }?.let { return it } }
        return null
    }

    // Point at something without asking the AI: a search result that matches the word they typed.
    private fun pointLocal(n: AccessibilityNodeInfo, pkg: String, now: Set<String>) {
        val step = Step(listOf(txt(n)), tapWords(txt(n)), null)
        Guides.aiStep = step; Guides.aiPkg = pkg; Guides.aiLabels = now; stepAt = System.currentTimeMillis(); goneSince = 0L
        Guides.aiHistory.add(step.say["en"] ?: "")
        StepNav.remember(Guides.aiShown, step); endPeek()
        aheadStep = null; pointFor = null; pointRect = null
        speak(step); buzz(false)
        handler.removeCallbacks(refreshRun); handler.post(refreshRun)
    }

    // A free server sleeps when nobody has used it for a while; its first answer then takes up to a minute. Say so,
    // instead of "Looking…" with no end.
    private fun waitText(): String {
        val s = (System.currentTimeMillis() - askStart) / 1000
        val awake = System.currentTimeMillis() - Server.lastOkAt < 10 * 60_000L   // it answered a moment ago: not asleep
        return when {
            s >= 50 -> "Still waiting. Please check your internet."
            awake -> "Still looking at your screen. This step is taking longer."
            else -> "Waking up. The first answer can take up to a minute."
        }
    }
    private val waitRun = object : Runnable {
        override fun run() {
            if (!Guides.aiBusy || Guides.active?.id != "ai") return
            if (!Guides.aiThinking && askCard == null && !capturing && !Guides.chatOpen)
                waitLabel(Waiting.withExtra(waitText(), Waiting.extra(Guides.lang, Guides.aiPlan, Guides.aiHistory.size, System.currentTimeMillis() - askStart)), waitTop)
            handler.postDelayed(this, 1000)
        }
    }

    // "Step 2 of 4": from the AI's plan when there is one.
    private fun aiProgress(): String? {
        if (Guides.road != null && Guides.aiPlan.isNotEmpty()) return "Step ${Guides.roadAt} of ${Guides.aiPlan.size}"   // v0.166: its own place in its plan
        val k = Guides.aiHistory.size - Guides.aiRestated   // v0.164: a scroll is not a step done
        val m = Guides.aiPlan.size
        return if (k <= 0) null else if (m in k..12) "Step $k of $m" else if (m in 1 until k) "Almost there" else "Step $k"
    }

    // New users get the simplest words; confident users get very short ones. Worked out on the phone from counts only.
    private fun level(): String {
        when (Profile.str(this, "words", "auto")) { "simple" -> return "new"; "short" -> return "confident"; "normal" -> return "some" }
        val p = getSharedPreferences("stats", MODE_PRIVATE)
        val done = p.getInt("finished", 0); val stuck = p.getInt("stuck", 0)
        return if (done < 3 || stuck > done) "new" else if (done >= 10 && stuck * 3 < done) "confident" else "some"
    }

    // A light tick for each new step, a stronger one when the task is done. Follows the phone's touch-feedback setting.
    private fun buzz(done: Boolean) {
        if (!Profile.buzzOn(this)) return
        val v: View = label ?: ring ?: return
        val kind = if (!done) android.view.HapticFeedbackConstants.CLOCK_TICK
            else if (Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM
            else android.view.HapticFeedbackConstants.LONG_PRESS
        try { v.performHapticFeedback(kind) } catch (e: Exception) {}
    }

    // ---- A picture of the screen: only after "?", only if the person agreed, never on bank, money or password screens ----
    private var capturing = false
    private var spotPix: IntArray? = null    // v0.157: that picture, one dot per dp, until its answer comes (SpotBox)
    private var spotW = 0
    private var spotH = 0
    private var shotW = 0
    private var shotH = 0
    private var pointFor: Step? = null
    private var pointRect: Rect? = null
    private var askCard: LinearLayout? = null

    private var flatBusy = false
    private var flatLooks = 0                // v0.159: looks at a page still loading, before the helper is asked
    // Our card and buttons stay where they are (no blinking): they are only left out of the count
    private fun looksLoading(done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { done(false); return }
        flatBusy = true
        fun end(loading: Boolean) { flatBusy = false; if (Guides.active?.id == "ai") done(loading) }
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    var flat = false
                    try {
                        val hb = result.hardwareBuffer
                        val b = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                        hb.close()
                        if (b != null) {
                            val d = resources.displayMetrics.density; val w = (b.width / d).toInt(); val h = (b.height / d).toInt()
                            val px = IntArray(w * h); Bitmap.createScaledBitmap(b, w, h, true).getPixels(px, 0, w, 0, 0, w, h)
                            val ours = listOfNotNull(labelBox, controls, dbg, ring, swipe).filter { it.isShown && it.width > 0 }.map { v ->
                                val at = IntArray(2); v.getLocationOnScreen(at)
                                intArrayOf((at[0] / d).toInt() - 6, (at[1] / d).toInt() - 6, ((at[0] + v.width) / d).toInt() + 7, ((at[1] + v.height) / d).toInt() + 7)
                            }
                            flat = Flat.loading(px, w, h, ours)
                        }
                    } catch (_: Exception) { } catch (_: OutOfMemoryError) { }
                    end(flat)
                }
                override fun onFailure(errorCode: Int) { end(false) }
            })
        } catch (_: Exception) { end(false) }
    }

    private fun captureScreen(done: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { done(""); return }
        capturing = true
        // Keep our own drawings out of the picture. v0.146 (#132): the card and the ring were taken off the screen first, and
        // that is not at once on every phone: the helper read our own "Looking…" card in the picture ("Tap the white bar at
        // the bottom that says Looking..."). Made invisible at once, like the buttons and the test strip; taken off after.
        labelBox?.visibility = View.INVISIBLE; ring?.visibility = View.INVISIBLE
        controls?.visibility = View.INVISIBLE; dbg?.visibility = View.INVISIBLE
        fun finishShot(out: String) {
            capturing = false; hideRing(); hideLabel(); controls?.visibility = View.VISIBLE; dbg?.visibility = View.VISIBLE
            done(out)
        }
        handler.postDelayed({
            try {
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        var out = ""
                        try {
                            val hb = result.hardwareBuffer
                            val sw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                            hb.close()
                            if (sw != null) { shotW = sw.width; shotH = sw.height; out = encodeShot(sw); keepSpots(sw) }
                        } catch (e: Exception) {}
                        finishShot(out)
                    }
                    override fun onFailure(errorCode: Int) { finishShot("") }
                })
            } catch (e: Exception) { finishShot("") }
        }, StepNav.SHOT_WAIT_MS)
    }

    private fun keepSpots(b: Bitmap) {
        spotPix = null
        try {
            val d = resources.displayMetrics.density
            spotW = (b.width / d).toInt(); spotH = (b.height / d).toInt()
            val s = Bitmap.createScaledBitmap(b, spotW, spotH, true)
            spotPix = IntArray(spotW * spotH).also { s.getPixels(it, 0, spotW, 0, 0, spotW, spotH) }
        } catch (_: Exception) { } catch (_: OutOfMemoryError) { }
    }
    private fun encodeShot(b: Bitmap): String {
        val m = maxOf(b.width, b.height)
        val s = if (m > 1024) Bitmap.createScaledBitmap(b, b.width * 1024 / m, b.height * 1024 / m, true) else b
        val o = java.io.ByteArrayOutputStream()
        s.compress(Bitmap.CompressFormat.JPEG, 70, o)
        return android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)
    }

    // Asked once: the first time the person taps Help, or the first time a screen's words are not enough (an app that
    // draws its own buttons, an icon like +). The answer can be changed later in the app's settings.
    private fun askShotConsent(auto: Boolean = false) {
        val w = wm ?: return
        if (askCard != null) return
        Guides.aiThinking = false; handler.removeCallbacks(thinkRun); hideLabel(); hideRing()
        val prefs = getSharedPreferences("sg", MODE_PRIVATE)
        fun answer(ok: Boolean) {
            prefs.edit().putBoolean("shot_ok", ok).putBoolean("shot_auto", ok).apply()
            askCard?.let { try { w.removeView(it) } catch (_: Exception) {} }; askCard = null
            if (auto) { if (ok) { wantPicture = true; reask = true } }   // ask again, this time with the picture
            else {
                Guides.aiThinking = true; thinkFor = Guides.active; thinkDots = 0; thinkStart = System.currentTimeMillis()
                handler.removeCallbacks(thinkRun); handler.post(thinkRun)
            }
            handler.removeCallbacks(refreshRun); handler.post(refreshRun)
        }
        fun button(t: String, fill: Int, fg: Int, ok: Boolean) = TextView(this).apply {
            text = t; textSize = 16f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(fill); cornerRadius = dp(22).toFloat() }
            setPadding(dp(18), dp(12), dp(18), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) }
            setOnClickListener { answer(ok) }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(16), dp(14))
            background = GuideLook.panel(context, 28); elevation = dp(10).toFloat()
            addView(TextView(context).apply {
                text = "Can I look at a picture of your screen?"; textSize = 18f; setTextColor(0xFF1A1A1A.toInt()); typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(context).apply {
                text = if (auto) "Some buttons here have no words. A picture lets me find them. I look only when words are not enough, and never on bank, money or password screens."
                       else "It helps me find buttons that have no words. I look only when words are not enough, and never on bank, money or password screens."
                textSize = 15f; setTextColor(0xFF333333.toInt()); setPadding(0, dp(6), 0, dp(12))
            })
            addView(LinearLayout(context).apply {
                gravity = Gravity.END
                addView(button("No", 0x00000000, 0xFF333333.toInt(), false))
                addView(button("Yes, look", 0xFF145A3D.toInt(), Color.WHITE, true))
            })
        }
        val d = resources.displayMetrics
        val lp = WindowManager.LayoutParams(Wide.card(d.widthPixels, d.density, 0.92f), ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,   // touchable
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; lp.y = dp(96)
        // v0.117: a card that could not be shown is not a "no" (it was saved as one, and the question never came again)
        try { w.addView(card, lp); askCard = card } catch (e: Exception) {}
    }

    // ---- Window awareness, tracking and on-screen controls ----
    private var surface = "app"
    private var imeTop: Int? = null

    // What is on top: the app, a permission pop-up, a file or photo picker, or the notification shade.
    private fun classify(): String {
        imeTop = null
        var activePkg = ""
        try {
            for (w in windows) {
                val b = Rect(); w.getBoundsInScreen(b)
                if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) imeTop = b.top
                if (w.isActive) activePkg = w.root?.packageName?.toString() ?: activePkg
            }
        } catch (_: Exception) {}
        return when {
            activePkg.contains("permissioncontroller") -> "permission"
            activePkg.contains("providers.media") || activePkg.contains("photopicker") || activePkg.contains("documentsui") -> "picker"
            activePkg == "com.android.systemui" -> "shade"
            else -> "app"
        }
    }

    // v0.156: is the window with the ring still in front (RingWindow)?
    private val ringWindow = RingWindow()
    private fun lookAt(id: Int): Int {
        val f = try { windows.filter { it.isFocused }.map { it.id } } catch (_: Exception) { return RingWindow.HERE }
        return ringWindow.look(id, f, System.currentTimeMillis())
    }

    // Keep measuring the target so the ring follows scrolling and animations.
    private var trackNode: AccessibilityNodeInfo? = null
    private val trackRun = object : Runnable {
        override fun run() {
            val n = trackNode ?: return
            if (ring == null) return
            if (imeNow() != imeTop) { handler.removeCallbacks(refreshRun); handler.post(refreshRun) }   // v0.161: the keyboard came up, or went
            when (lookAt(n.windowId)) {   // v0.156
                RingWindow.OPENING -> {   // another app is opening over it
                    hideRing()
                    if (Guides.active?.id == "ai" && !Guides.aiThinking) waitLabel("Looking\u2026", false)
                    handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, RingWindow.AGAIN_MS); return
                }
                RingWindow.OTHER -> { handler.removeCallbacks(refreshRun); handler.post(refreshRun) }
            }
            if (n.refresh() && n.isVisibleToUser) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (!r.isEmpty) follow(r)
                handler.postDelayed(this, 100)
            } else { trackNode = null; handler.removeCallbacks(refreshRun); handler.post(refreshRun) }
        }
    }
    // v0.161: the ring goes with its button, but not on one odd look (StepNav.strayMove); the next look, 100 ms later, tells
    private var strayAt: Rect? = null
    private fun oddLook(r: Rect): Boolean {
        val odd = ring != null && r != lastTarget && r != strayAt && StepNav.strayMove(r.left - lastTarget.left, r.top - lastTarget.top, dp(12))
        strayAt = if (odd) Rect(r) else null
        return odd
    }
    private fun follow(r: Rect) { if (!oddLook(r) && (ring == null || r != lastTarget)) show(r) }
    private fun imeNow(): Int? = try { windows.lastOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.let { w -> Rect().also { w.getBoundsInScreen(it) }.top } } catch (_: Exception) { imeTop }
    // How much of the bottom of the screen the keyboard takes, as our own cards are placed from the bottom. The phone's
    // "height" can leave out the status bar: on the owner's Infinix the test strip lay on the keyboard's first row. frameH:
    // the real bottom, learned from a card once it is on the screen (settle).
    private var frameH = 0; private var frameFor = 0
    private fun kbHeight(): Int { val h = resources.displayMetrics.heightPixels; return imeTop?.let { (if (frameFor == h) frameH else h) - it }?.coerceAtLeast(0) ?: 0 }
    private fun track(n: AccessibilityNodeInfo?) {
        trackNode = n; handler.removeCallbacks(trackRun)
        if (n != null) handler.postDelayed(trackRun, 100)
    }

    // Keep each instruction short. With a ring, one action is enough (the ring shows where). With nothing to
    // point at, the words must carry everything, so keep up to three sentences (for example the safety message).
    private val actionWords = Regex("\\b(tap|press|swipe|scroll|choose|select|type|drag|open|turn|pick|hold|slide|dinani|kandeni|kokani|sankhani|lembani)\\b", RegexOption.IGNORE_CASE)
    private fun tighten(say: String, pointing: Boolean): String {
        val t = say.trim()
        if (pointing) {
            val parts = t.split(Regex("(?<=[.!?])\\s+"))
            val act = parts.firstOrNull { actionWords.containsMatchIn(it) } ?: parts.first()
            return StepNav.shorten(act, actionWords)   // v0.157: never in the middle of a phrase
        }
        return t.split(Regex("(?<=[.!?])\\s+")).take(3).joinToString(" ").split(" ").take(40).joinToString(" ")
    }

    private var controls: LinearLayout? = null
    private var stuckChip: View? = null
    private val stuckRun = object : Runnable {
        override fun run() {
            if (Guides.aiBusy) { handler.postDelayed(this, 3000); return }   // waiting for the AI is not being stuck
            stuckChip?.let { it.background = pillBg(GuideLook.LIT) }
        }
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun pillBg(c: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(24).toFloat() }

    // Any progress (a tap, a new screen) resets the quiet timer; after 9 seconds the "I'm stuck" button lights up.
    private fun bumpProgress() {
        stuckChip?.let { it.background = null }
        handler.removeCallbacks(stuckRun); handler.postDelayed(stuckRun, 9000)
        handler.removeCallbacks(idleRun); handler.postDelayed(idleRun, IDLE_MS)
    }

    // A guide left untouched (no taps, no new screens) for 4 minutes stops by itself, so an old guide never
    // talks over the next task.
    private val IDLE_MS = 4 * 60_000L
    private val idleRun = Runnable {
        val g = Guides.active
        if (g != null) {
            endRun(); Server.event(this, "stop", "idle_" + g.id); if (Testing.active) endTest(true) else afterGuide()
            Guides.active = null; Guides.aiStep = null; Guides.road = null; hide(); hideControls()
            lastCardFor(5000)
            showLabel("I stopped the guide because nothing happened for a while. Open ScreenGuide when you need help.", true)
        }
    }

    private fun speakCurrent() {
        if (Live.id != null) { liveAgain(); return }
        val g = Guides.active ?: return
        val st = peekShown ?: peek ?: if (g.id == "ai") Guides.aiStep else g.steps.getOrNull(Guides.index)
        if (st != null) speak(st, asked = true)
    }

    // ---- ◀ ▶ on the card (v0.83, StepNav): a step shown on request, until the screen changes or 8 seconds pass ----
    private var peek: Step? = null
    private var peekTitle = ""
    private var peekUntil = 0L
    private var peekPkg = ""
    private var peekWords: Set<String> = emptySet()
    private var peekAt = -1   // Smart guides: its place in Guides.aiShown
    private var peekIndex = -1   // numbered guides: which step it is
    private var peekShown: Step? = null   // its words as shown (and said by Repeat)
    private val stepNames = HashMap<Int, String>()   // numbered guides: the row each step lit up, by its words on this phone

    private fun endPeek() { peek = null; peekAt = -1; peekIndex = -1; peekShown = null; peekUntil = 0L }

    private fun namedAt(i: Int, st: Step, onScreen: String?): Step {
        val w = StepNav.rowName(st.say["en"] ?: "", onScreen, stepNames[i], st.match) ?: return st
        val q = "\u201C$w\u201D"
        return Step(st.match, mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q."), st.audio, st.toggle, st.skipIn, st.titles)
    }

    private fun showPeek(nodes: List<AccessibilityNodeInfo>, pkg: String): Boolean {
        val p = peek ?: return false
        val t = System.currentTimeMillis()
        val now = nodes.mapNotNull { (it.text ?: it.contentDescription)?.toString() }.take(60).toSet()
        val moved = pkg != peekPkg || (peekWords.isNotEmpty() && now.intersect(peekWords).size < 0.5 * minOf(now.size, peekWords.size))
        if (t > peekUntil || moved) { endPeek(); return false }
        hideSwipe()
        matchedText = null
        val node = if (p.match.isNotEmpty()) find(nodes, p) else null
        val r = node?.let { val rr = Rect(); it.getBoundsInScreen(rr); rr }
        val st = if (peekIndex >= 0) namedAt(peekIndex, p, if (node != null) matchedText else null) else p
        peekShown = st
        if (node != null && r != null) { show(r); track(node) } else hideRing()
        note(peekTitle, "Shown because \u25C0 or \u25B6 was tapped. " + (if (node != null) "Ring on it." else "It is not on this screen.") +
            " The guide goes on when the screen changes, or in ${StepNav.PEEK_MS / 1000} s.", nodes, pkg, r)
        showLabel(st.say[Guides.lang] ?: st.say["en"] ?: "", r?.let { it.centerY() > resources.displayMetrics.heightPixels / 2 } ?: true, false, peekTitle)
        handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, minOf(peekUntil - t + 50, 1500L))
        return true
    }

    private fun startPeek(s: Step, title: String, index: Int = -1) {
        peek = s; peekTitle = title; peekUntil = System.currentTimeMillis() + StepNav.PEEK_MS; peekIndex = index
        peekShown = if (index >= 0) namedAt(index, s, null) else s
        peekPkg = rootInActiveWindow?.packageName?.toString() ?: ""
        peekWords = lastNodes.mapNotNull { (it.text ?: it.contentDescription)?.toString() }.take(60).toSet()
        speak(peekShown ?: s, asked = true); buzz(false)
        handler.removeCallbacks(refreshRun); handler.post(refreshRun)
    }

    // Which arrows the card shows (back, next), or null for none: not while the app is still being opened, nor in
    // ScreenGuide's own menus, "find an app" or practice.
    private fun navState(): Pair<Boolean, Boolean>? {
        val g = Guides.active ?: return null
        if (g.id == "self" || g.id == "find" || Guides.practice) return null
        if (g.id == "ai") {
            if (Guides.aiApp != null && !Guides.aiInApp) return null
            return Pair(StepNav.before(aiAt()) != null, peek != null || Guides.aiStep != null)
        }
        return Pair(StepNav.back(Guides.index, g.steps.size) != null, StepNav.skip(Guides.index, g.steps.size) != null)
    }
    private fun aiAt(): Int = if (peek != null && peekAt >= 0) peekAt
        else Guides.aiShown.indexOfLast { it === Guides.aiStep }.let { if (it < 0) Guides.aiShown.size else it }

    // ◀: the instruction before. ScreenGuide never taps: it shows it again, with its ring if its button is here.
    private fun navBack() {
        val g = Guides.active ?: return
        Stats.inc(this, "nav_back"); bumpProgress()   // 7 Nov: Help lit up while the person went through the steps
        if (g.id == "ai") {
            val i = StepNav.before(aiAt()) ?: return
            startPeek(Guides.aiShown[i], "Before this"); peekAt = i
        } else {
            val i = StepNav.back(Guides.index, g.steps.size) ?: return
            Guides.index = i; spokenFor = i
            startPeek(g.steps[i], "Step ${i + 1} of ${g.steps.size}", i)
        }
    }

    // ▶: numbered guides show the next step. Smart guides: back from an earlier one to the step of now, or skip this one
    // (the AI is told, and gives the next step or another way).
    private fun navNext() {
        val g = Guides.active ?: return
        bumpProgress()   // using the arrows is not being stuck
        if (g.id == "ai") {
            if (peek != null) { endPeek(); spokenFor = -1; speakCurrent(); handler.removeCallbacks(refreshRun); handler.post(refreshRun); return }
            val st = Guides.aiStep ?: return
            if (Guides.aiBusy) return
            Stats.inc(this, "nav_skip")
            nextNote = StepNav.skipNote(st.say["en"] ?: st.say.values.firstOrNull() ?: ""); reask = true
            hideRing(); handler.removeCallbacks(refreshRun); handler.post(refreshRun)
        } else {
            val i = StepNav.skip(Guides.index, g.steps.size) ?: return
            Stats.inc(this, "nav_skip")
            Guides.index = i; spokenFor = i; Guides.pageAt = 0L; Runs.now?.skipped = true   // v0.182: a step that was passed over is not one that worked
            startPeek(g.steps[i], "Step ${i + 1} of ${g.steps.size}", i)
        }
    }

    // Asks the AI for a different way. Built-in guides switch to the Smart guide for the same goal.
    // A guide to ScreenGuide's own settings (MainActivity.startSelf): it runs inside ScreenGuide, with no AI
    private val selfGuide: Boolean get() = Guides.active?.id == "self"

    private fun onStuck() {
        Guides.active?.let { g -> if (checked(g)) { PhoneCheck.help(g.id); saveCheck() } }   // v0.109
        Guides.road?.let { RoadCheck.help(it); saveCheck() }   // v0.166
        val g = Guides.active ?: return
        // ScreenGuide's own menus: Help says the step again and shows the ring (the AI would read the person's chat)
        if (g.id == "self") { Stats.inc(this, "stuck"); spokenFor = -1; handler.removeCallbacks(refreshRun); handler.post(refreshRun); return }
        // Trying alone: Help first shows the way on the phone (the ring), before any AI.
        if (g.id != "ai" && Guides.practice && !Guides.practiceHelped) {
            Guides.practiceHelped = true; Stats.inc(this, "practice_help"); bumpProgress(); spokenFor = -1
            handler.removeCallbacks(refreshRun); handler.post(refreshRun); return
        }
        Stats.inc(this, "stuck")
        // v0.161: the wrong app is open, and the card said Help goes home: the guide goes on there, with no helper
        if (wrongPkg.isNotEmpty() && rootInActiveWindow?.packageName?.toString() == wrongPkg) {
            leaving = wrongPkg; leavingUntil = System.currentTimeMillis() + 6000
            wrongPkg = ""; spokenFor = -1; bumpProgress(); waitLabel("Going to your home screen\u2026", true); performGlobalAction(GLOBAL_ACTION_HOME)
            handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 300); return
        }
        // v0.166: a free guide still on the way to its app: the phone knows that way best; the step is said again
        if (Guides.road != null && g.id == "ai" && !Guides.aiInApp) { appSaid = ""; bumpProgress(); handler.removeCallbacks(refreshRun); handler.post(refreshRun); return }
        val ok = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("smart_ok", false)
        if (!Server.configured || !ok) { showLabel("Open ScreenGuide and agree to Smart guide to get help here.", false); return }
        if (g.id != "ai") {
            val goal = if (g.id == "find") "Open " + (g.title["en"] ?: "") else (g.title["en"] ?: g.id)
            Guides.aiReset(goal)
            if (g.id != "find") Guides.aiPlan = StepNav.helpPlan(g.steps, Guides.index, Guides.lang)   // v0.130: the maker's own steps
            helpFrom = g; helpFromIndex = Guides.index   // v0.89: if the helper cannot be reached, back to this guide
            Guides.active = Guide("ai", g.title, g.done, emptyList(), emptyList())
            helpAi = Guides.active
        }
        Guides.aiStep = null; Guides.aiLast = 0L; Guides.aiStuck = true
        if (Guides.aiBack) { workPkg = ""; Guides.aiBack = false }   // v0.163: Help on the home screen: the helper, not the same ring
        if (!Guides.aiInApp) Guides.aiApp = null   // could not find the app icon alone: let the AI help from here
        // Show that the AI is thinking, and offer a chat for the person's own words.
        Guides.aiThinking = true; thinkFor = Guides.active; thinkDots = 0; thinkStart = System.currentTimeMillis()
        handler.removeCallbacks(thinkRun); handler.post(thinkRun)
        chatChip?.visibility = View.VISIBLE
        handler.removeCallbacks(hideChatRun); handler.postDelayed(hideChatRun, 25000)
        bumpProgress()
        if (Build.VERSION.SDK_INT >= 30 && !getSharedPreferences("sg", MODE_PRIVATE).contains("shot_ok")) { askShotConsent(); return }
        handler.removeCallbacks(refreshRun); handler.post(refreshRun)
    }

    private var chatChip: View? = null
    private val hideChatRun = Runnable { chatChip?.visibility = View.GONE }

    // ---- v0.89 (the owner's choice, 7 Nov): Help in a built-in guide asks the helper (the AI). When it cannot be reached
    // (no data, no credit, the server down), the person went from a working guide with a ring to a card that only said
    // "Waking up the helper" and then "try again". Now the same guide comes back at the same step, with its ring, and says
    // "I can't reach the helper right now. Follow the ring."
    private var helpFrom: Guide? = null
    private var helpFromIndex = 0
    private var helpAi: Guide? = null
    private var helperNoteUntil = 0L
    private val NO_HELPER_SAY = -77; private val NO_HELPER_SAID = -78   // not a step number, nor the other markers (-1, -2, -10 - n)

    private fun backToGuide(): Boolean {
        val g = helpFrom ?: return false
        val ai = helpAi
        helpFrom = null; helpAi = null
        if (ai == null || Guides.active !== ai) return false   // another guide since: nothing to go back to
        Stats.inc(this, "help_no_helper")
        Guides.aiThinking = false; Guides.aiBusy = false; handler.removeCallbacks(thinkRun); handler.removeCallbacks(waitRun)
        chatChip?.visibility = View.GONE
        Guides.active = g; Guides.index = helpFromIndex
        bumpProgress()   // v0.91 (the owner's test, 7 Nov): Help must not light up right after "I can't reach the helper"
        helperNoteUntil = System.currentTimeMillis() + StepNav.NO_HELPER_MS
        spokenFor = NO_HELPER_SAY   // say the step again, with the note
        handler.removeCallbacks(refreshRun); handler.post(refreshRun)
        handler.postDelayed(refreshRun, StepNav.NO_HELPER_MS + 100)   // then the card shows the step alone
        return true
    }

    // v0.93 (the owner, 7 Nov: "What happens when you are using YouTube, and then an ad pops up?"). AdScreen has the rules.
    // While an ad covers the screen: no helper asked, nothing rung but the ad's own "Skip ad" or "Close ad", and waiting is
    // not being stuck. When it ends, the guide goes on where it was.
    private var adSaid = ""   // what was said aloud for this ad: "wait", then "tap Skip ad" once it appears
    private fun otherAd(nodes: List<AccessibilityNodeInfo>, pkg: String): Boolean {
        val words = nodes.mapNotNull { (it.text ?: it.contentDescription)?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }
        if (!AdScreen.covers(words)) { adSaid = ""; return false }
        bumpProgress()   // waiting for an ad is not being stuck: Help does not light up
        val skip = AdScreen.skipButton(words)
        val node = skip?.let { s -> nodes.firstOrNull { n -> area(n) > 0 && (n.text ?: n.contentDescription)?.toString()?.trim().equals(s, true) } }
        val say = AdScreen.say(if (node != null) skip else null)
        note("Ad", "Another app's ad covers the screen. " + (if (node != null) "Ring on \u201C$skip\u201D." else "Waiting; nothing rung."), nodes, pkg)
        if (node != null) { val r = Rect(); target(node).getBoundsInScreen(r); show(r); track(target(node)) } else hideRing()
        hideSwipe()
        showLabel(say, false)
        if (adSaid.isEmpty()) Stats.inc(this, "ad_on_screen")
        if (adSaid != say) { adSaid = say; speak(Step(emptyList(), mapOf(Guides.lang to say), null)) }
        handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 1000)   // "Skip ad" comes after a few seconds
        return true
    }

    private fun noted(st: Step): Step =
        if (System.currentTimeMillis() >= helperNoteUntil) st
        else if (Guides.onRing == null) Step(st.match, st.say.mapValues { (_, v) -> StepNav.NO_HELPER_LOST + "\n" + v }, null, st.toggle, st.skipIn, st.titles)   // v0.176: there is no ring to follow
        else Step(st.match, st.say.mapValues { (_, v) -> StepNav.NO_HELPER + "\n" + v }, null, st.toggle, st.skipIn, st.titles)
    private var thinkDots = 0
    private var thinkStart = 0L
    private var thinkFor: Any? = null   // the guide that asked; after Stop its "Looking…" must not come back
    private val thinkRun = object : Runnable {
        override fun run() {
            if (!Waiting.keepShowing(Guides.aiThinking, thinkFor, Guides.active)) { Guides.aiThinking = false; return }
            if (Guides.chatOpen) { hideLabel(); handler.postDelayed(this, 450); return }
            val waited = System.currentTimeMillis() - thinkStart
            if (rootInActiveWindow?.packageName?.toString() == packageName) { hideLabel(); handler.postDelayed(this, 450); return }   // our chat is open: it shows its own
            if (waited > 65000) {
                if (backToGuide()) return   // v0.89: no answer at all: back to the built-in guide Help left
                Guides.aiThinking = false
                showLabel("This is taking long. Check your internet, then tap Help to try again.", false)
                return
            }
            if (capturing || askCard != null) { handler.postDelayed(this, 450); return }
            thinkDots = (thinkDots + 1) % 4
            val slow = waited > 7000
            val awake = System.currentTimeMillis() - Server.lastOkAt < 10 * 60_000L   // it answered a moment ago: not asleep
            showLabel(Waiting.withExtra((if (!slow) "Looking at your screen" else if (awake) "Still looking at your screen. This is taking longer"
                       else "Waking up. The first answer can take up to a minute") + ".".repeat(thinkDots),
                Waiting.extra(Guides.lang, Guides.aiPlan, Guides.aiHistory.size, waited)), false, true)
            handler.postDelayed(this, 450)
        }
    }

    // The person wants to explain in their own words: open a small chat over the current app.
    private fun openChat() {
        val g = Guides.active ?: return
        val ok = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("smart_ok", false)
        if (!Server.configured || !ok) { showLabel("Open ScreenGuide and agree to Smart guide to chat here.", false); return }
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: ""
        val nodes = if (root != null) candidates(root) else emptyList()
        if (sensitive(pkg, nodes)) { showLabel("For your safety I cannot help on this screen. Please ask someone you trust.", false); return }
        Guides.chatLabels = taggedLabels(nodes)
        Guides.chatSet = nodes.mapNotNull { (it.text ?: it.contentDescription)?.toString() }.take(60).toSet()
        Guides.chatPkg = pkg
        Guides.chatGoal = if (g.id == "ai") Guides.aiGoal else if (g.id == "find") "Open " + (g.title["en"] ?: "") else (g.title["en"] ?: g.id)
        Guides.chatHistory = ArrayList(Guides.aiHistory)
        hideLabel(); hideRing()
        try { startActivity(Intent(this, HelpActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { showLabel("Open ScreenGuide to chat.", false) }
    }

    private fun showControls() {
        if (controls != null) return
        val w = wm ?: return
        // Each button has a picture and a short word under it (GuideLook). Help is green, Stop is rust.
        fun icon(kind: String, word: String, desc: String, color: Int = GuideLook.INK, onTap: () -> Unit) = GuideLook.sideButton(this, kind, word, desc, color, onTap)
        val repeat = icon("refresh", "Repeat", "Repeat the instruction") { speakCurrent() }
        val stuck = icon("help", "Help", "I am stuck, help me", GuideLook.GREEN) { onStuck() }
        val stop = icon("close", "Stop", "Stop the guide", GuideLook.RUST) {
            Stats.inc(this, "stopped"); endRun()
            Guides.active?.let { g -> if (checked(g)) { PhoneCheck.end(g.id, "stopped"); saveCheck() } }
            Guides.road?.let { RoadCheck.end(it, "stopped"); saveCheck() }   // v0.166
            val gid = Guides.road ?: Guides.active?.id ?: "unknown"; Guides.road = null
            Guides.active = null; Guides.aiStep = null; hide(); hideControls(); hideLabel()
            whyStopped(gid) { if (Testing.active) endTest(true) else afterGuide(stopped = true) }
        }
        val chat = icon("chat", "Tell me", "Tell me why I am stuck") { openChat() }
        chat.visibility = View.GONE; chatChip = chat
        // Developer phones: ask for a change to what is on the screen (point at it, then say it).
        val change = icon("edit", "Change", "Ask for a change to this screen") { startChange() }
        change.visibility = if (Server.tester) View.VISIBLE else View.GONE
        stuckChip = stuck
        val col = DragLayout(this, { dx, dy -> movePill(dx, dy) }, { dropPill() }).apply {
            GuideLook.side(this)
            addView(repeat); addView(stuck); addView(chat); addView(change); addView(stop)
        }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,   // touchable, unlike the ring
            PixelFormat.TRANSLUCENT)
        val sp = getSharedPreferences("sg", MODE_PRIVATE)
        pillManual = sp.contains("pill_y")   // where the person last dragged it
        lp.gravity = (if (sp.getString("pill_side", "end") == "start") Gravity.START else Gravity.END) or Gravity.TOP
        lp.x = dp(6); lp.y = sp.getInt("pill_y", dp(150))
        w.addView(col, lp); controls = col
        handler.removeCallbacks(stuckRun); handler.postDelayed(stuckRun, 9000)
        handler.removeCallbacks(idleRun); handler.postDelayed(idleRun, IDLE_MS)
    }

    // Keep the buttons on the side away from the target. Once the person has dragged them, their place wins, unless
    // it would cover what we point at.
    private var pillManual = false
    private fun moveControls(r: Rect) {
        val c = controls ?: return
        val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        val sw = resources.displayMetrics.widthPixels; val sh = resources.displayMetrics.heightPixels
        val sp = getSharedPreferences("sg", MODE_PRIVATE)
        val pw = if (c.width > 0) c.width else dp(72); val ph = if (c.height > 0) c.height else dp(260)
        val home = sp.getInt("pill_y", dp(150))   // their usual place: where the person put them, or the first one
        var side = if (StepNav.controlsEnd(r.left, r.right, sw, if (pillManual) sp.getString("pill_side", "end") != "start" else null)) Gravity.END else Gravity.START
        if (pillManual && r.width() <= sw * 6 / 10) {
            val px = if (side == Gravity.START) dp(6) else sw - dp(6) - pw
            if (Rect.intersects(Rect(px, home, px + pw, home + ph), r)) side = if (side == Gravity.START) Gravity.END else Gravity.START
        }
        // v0.150 (StepNav.controlsY): off the ring and its arrow (as show() draws them) and the step's card, if there is room
        val px = if (side == Gravity.START) dp(6) else sw - dp(6) - pw
        val ringPart = StepNav.ringInWay(px..(px + pw), r.left, r.top, r.right, r.bottom, 26, ARROW, dp(24), r.bottom + 26 + ARROW <= sh)
        val card = labelBox?.takeIf { it.isShown && it.height > 0 }?.let { b ->
            val loc = IntArray(2); b.getLocationOnScreen(loc)
            if (loc[0] < px + pw && loc[0] + b.width > px) loc[1]..(loc[1] + b.height) else null   // v0.161: a card beside them is not in their way
        }
        val y = StepNav.controlsPlace(home, ph, dp(24), sh - dp(24), imeTop, ringPart, card, dp(8))
        // v0.166 (GitHub's small phone, 24 Dec): a ring in the middle: only its glow reached into their column, and they stayed under the card
        val yRing = if (card == null || ringPart == null || y >= card.last || y + ph <= card.first) y
            else StepNav.controlsPlace(home, ph, dp(24), sh - dp(24), imeTop, StepNav.ringInWay(px..(px + pw), r.left, r.top, r.right, r.bottom, 4, ARROW, dp(24), r.bottom + 26 + ARROW <= sh), card, dp(8))
        val yFree = StepNav.offTheCard(yRing, home, ph, dp(24), sh - dp(24), imeTop, card, dp(8))   // v0.169
        val g = side or Gravity.TOP
        if (lp.gravity != g || lp.x != dp(6) || lp.y != yFree) { lp.gravity = g; lp.x = dp(6); lp.y = yFree; try { wm?.updateViewLayout(c, lp) } catch (_: Exception) {} }
        dbg?.let { b -> (b.layoutParams as? WindowManager.LayoutParams)?.let { l ->   // v0.161: and the test strip goes to their other side
            val was = l.gravity to l.width; l.gravity = (l.gravity and Gravity.VERTICAL_GRAVITY_MASK) or stripAcross(l)
            if (was != l.gravity to l.width) try { wm?.updateViewLayout(b, l) } catch (_: Exception) {}
        } }
    }
    // v0.154: the keyboard opened (or closed) with no ring to move the buttons: above its keys, and back after
    private var offKeys = false
    private fun controlsOffKeyboard() {
        val c = controls ?: return; val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        val kb = imeTop
        if (c.height <= 0 || (kb == null && !offKeys)) return
        if (kb == null) offKeys = false
        val home = getSharedPreferences("sg", MODE_PRIVATE).getInt("pill_y", dp(150))
        val y = when {
            kb == null -> if (ring == null) home else return   // with a ring, moveControls places them
            lp.y + c.height > kb -> StepNav.controlsPlace(lp.y, c.height, dp(24), resources.displayMetrics.heightPixels - dp(24), kb, null, null, dp(8)).also { offKeys = true }
            else -> return
        }
        if (lp.y != y) { lp.y = y; try { wm?.updateViewLayout(c, lp) } catch (_: Exception) {} }
    }
    private fun movePill(dx: Int, dy: Int) {
        val c = controls ?: return; val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        lp.x += if ((lp.gravity and Gravity.END) == Gravity.END) -dx else dx
        lp.y = (lp.y + dy).coerceIn(dp(24), maxOf(dp(24), resources.displayMetrics.heightPixels - c.height - dp(24)))
        try { wm?.updateViewLayout(c, lp) } catch (_: Exception) {}
    }
    // Let go: it settles at the nearer side, and stays there next time.
    private fun dropPill() {
        val c = controls ?: return; val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        val loc = IntArray(2); c.getLocationOnScreen(loc)
        val left = loc[0] + c.width / 2 < resources.displayMetrics.widthPixels / 2
        lp.gravity = (if (left) Gravity.START else Gravity.END) or Gravity.TOP; lp.x = dp(6)
        try { wm?.updateViewLayout(c, lp) } catch (_: Exception) {}
        pillManual = true; Stats.inc(this, "moved_buttons")
        getSharedPreferences("sg", MODE_PRIVATE).edit().putString("pill_side", if (left) "start" else "end").putInt("pill_y", lp.y).apply()
    }
    private fun hideControls() {
        controls?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        controls = null; stuckChip = null; chatChip = null; handler.removeCallbacks(stuckRun); handler.removeCallbacks(idleRun)
        hideDbg(); aiNote = ""
        askCard?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; askCard = null
    }

    // Phones draw switches differently; accept anything that looks like one.
    private fun isSwitchLike(n: AccessibilityNodeInfo?): Boolean {
        if (n == null) return false
        val c = n.className?.toString() ?: ""
        return n.isCheckable || c.contains("Switch") || c.contains("Toggle") || c.contains("CheckBox")
    }

    // Some phones will not tell us (hotspot is a hidden setting). Then a tap on the switch finishes the guide instead.
    private fun hotspotOn(): Boolean? = try {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val method = wm.javaClass.getDeclaredMethod("isWifiApEnabled"); method.isAccessible = true
        method.invoke(wm) as Boolean
    } catch (e: Throwable) { null }
    private fun airplaneOn() = try { Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 } catch (e: Exception) { false }
    private fun stateKnown(g: Guide) = when (g.doneWhen) { null -> false; "hotspot_on" -> hotspotOn() != null; else -> true }

    private fun locationOn() = try {
        if (Build.VERSION.SDK_INT >= 28) (getSystemService(LOCATION_SERVICE) as android.location.LocationManager).isLocationEnabled
        else @Suppress("DEPRECATION") (Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0)
    } catch (e: Exception) { false }

    // Ask Android itself whether the task is done, instead of guessing from the screen.
    private fun isDone(g: Guide): Boolean = when (g.doneWhen) {
        "wifi_on" -> try { (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled } catch (e: Exception) { false }
        "hotspot_on" -> hotspotOn() ?: false
        "bluetooth_on" -> try { Settings.Global.getInt(contentResolver, "bluetooth_on", 0) == 1 } catch (e: Exception) { false }
        "airplane_on" -> try { Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 } catch (e: Exception) { false }
        "torch_on" -> torchOn
        "battery_saver_on" -> try { (getSystemService(POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode } catch (e: Exception) { false }
        "data_saver_on" -> try {
            (getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).restrictBackgroundStatus == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        } catch (e: Exception) { false }
        // v0.110: the new offline tasks
        "location_on" -> locationOn()
        "mobile_data_on" -> try { Settings.Global.getInt(contentResolver, "mobile_data", 0) == 1 } catch (e: Exception) { false }
        "text_bigger" -> try { Settings.System.getFloat(contentResolver, Settings.System.FONT_SCALE, 1f) > fontAtStart + 0.01f } catch (e: Exception) { false }
        else -> false
    }

    // Developer phones: a small picture of the screen after each step, showing what the person saw (ring and card
    // included). Kept on the phone; sent only if the developer taps Allow after the guide. Never on bank, money or
    // password screens, and never of ScreenGuide itself.
    private fun watchShot(n: Int, guideStep: Boolean = false) {
        if (Build.VERSION.SDK_INT < 30) return
        if (!Server.tester) return
        handler.postDelayed({
            if (capturing || (Guides.active == null && !Testing.active)) return@postDelayed
            val key = if (guideStep) Guides.aiStep else null
            val root = rootInActiveWindow ?: return@postDelayed
            val pkg = root.packageName?.toString() ?: ""
            if ((pkg == packageName && !(Testing.active && Testing.pkg == packageName)) || sensitive(pkg, candidates(root))) return@postDelayed
            try {
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        try {
                            val hb = result.hardwareBuffer
                            val b = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                            hb.close()
                            if (b != null) WatchShots.add(n, smallShot(b))
                            if (b != null && key != null && key === Guides.aiStep) {
                                stale.step(key, System.currentTimeMillis()); stale.print(key, lowerPrint(b)); staleN = n
                            }
                        } catch (_: Exception) {}
                    }
                    override fun onFailure(errorCode: Int) {}
                })
            } catch (_: Exception) {}
        }, 1500)
    }

    // ---- Developer phones: the screen changed under a step that stayed (the logic is StaleWatch, in Testing.kt) ----
    private val stale = StaleWatch()
    private var staleN = 0
    private val staleRun = Runnable { staleCheck() }

    private fun staleEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || pkg.contains("systemui")) return
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && e.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val now = System.currentTimeMillis()
        stale.step(Guides.aiStep, now); stale.event(now)
        handler.removeCallbacks(staleRun); handler.postDelayed(staleRun, 1600)
    }

    // A tiny grey picture of the lower part of the screen, where an app's buttons are (a camera's moving picture is
    // mostly above it, and the phone's own navigation bar below is left out).
    private fun lowerPrint(b: Bitmap): IntArray {
        val y0 = (b.height * 0.55).toInt(); val h = maxOf(1, minOf((b.height * 0.37).toInt(), b.height - y0))
        val part = Bitmap.createBitmap(b, 0, y0, b.width, h)
        val small = Bitmap.createScaledBitmap(part, 12, 10, true)
        val px = IntArray(120); small.getPixels(px, 0, 12, 0, 0, 12, 10)
        return StaleWatch.grey(px)
    }

    private fun staleCheck() {
        if (Build.VERSION.SDK_INT < 30) return
        if (!Server.tester || Guides.active == null || capturing) return
        val key = Guides.aiStep
        val now = System.currentTimeMillis()
        stale.step(key, now)
        if (!stale.due(key, now)) { if (stale.waiting) handler.postDelayed(staleRun, 1000); return }
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: ""
        if (pkg == packageName || sensitive(pkg, candidates(root))) return
        val n = staleN
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    try {
                        val hb = result.hardwareBuffer
                        val b = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                        hb.close()
                        if (b == null) return
                        val t = System.currentTimeMillis()
                        if (stale.compared(key, lowerPrint(b), t)) reportStale(n, stale.secs(t), smallShot(b))
                        else if (stale.waiting) { handler.removeCallbacks(staleRun); handler.postDelayed(staleRun, 6100) }
                    } catch (_: Exception) {}
                }
                override fun onFailure(errorCode: Int) {}
            })
        } catch (_: Exception) {}
    }

    // Developer phones: a slow answer as the phone saw it goes to the watcher (it flashes red like any other problem)
    private fun reportSlow(id: String, n: Int, ms: Long) {
        val count = Server.watchSlow(id, n, ms)
        handler.post { if (count > watchSeen) flashRed(); watchSeen = maxOf(watchSeen, count) }
    }

    private fun reportStale(n: Int, secs: Int, jpg: String) {
        if (n <= 0) return
        val id = Server.installId(this)
        Thread {
            val (count, pic) = Server.watchStale(id, n, secs)
            if (pic > 0) WatchShots.add(pic, jpg)
            handler.post { if (count > watchSeen) flashRed(); watchSeen = maxOf(watchSeen, count) }
        }.start()
    }

    private fun smallShot(b: Bitmap): String {
        val w = 480
        val s = if (b.width > w) Bitmap.createScaledBitmap(b, w, maxOf(1, b.height * w / b.width), true) else b
        val o = java.io.ByteArrayOutputStream()
        s.compress(Bitmap.CompressFormat.JPEG, 55, o)
        return android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)
    }

    // ---- Developer phones: ask for a change. A picture of the screen (ScreenGuide's card and ring included), a tap on
    // the spot, then the words. It joins the list after the guide, next to the problems. ----
    private var pointView: View? = null

    private fun startChange() {
        if (!Server.tester) return
        val words = (if (Guides.active == null && Testing.active) testLabels else Guides.aiLabels.toList()).take(60)
        testPill?.visibility = View.INVISIBLE
        changeShot { shot -> testPill?.visibility = View.VISIBLE; askPoint(shot, words) }
    }

    private fun changeShot(done: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { done(null); return }
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: ""
        if (root == null || (pkg == packageName && !(Testing.active && Testing.pkg == packageName)) || sensitive(pkg, candidates(root))) { done(null); return }
        controls?.visibility = View.INVISIBLE   // the buttons just tapped are not part of the screen
        fun back(b: Bitmap?) { handler.post { controls?.visibility = View.VISIBLE; done(b) } }
        handler.postDelayed({
            try {
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        var b: Bitmap? = null
                        try {
                            val hb = result.hardwareBuffer
                            b = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, true)
                            hb.close()
                        } catch (_: Exception) {}
                        back(b)
                    }
                    override fun onFailure(errorCode: Int) { back(null) }
                })
            } catch (_: Exception) { back(null) }
        }, 180)
    }

    private fun askPoint(shot: Bitmap?, words: List<String>) {
        val w = wm ?: run { openChange(shot, -1f, -1f, words); return }
        val dm = resources.displayMetrics
        val fw = (shot?.width ?: dm.widthPixels).toFloat(); val fh = (shot?.height ?: dm.heightPixels).toFloat()
        val v = FrameLayout(this).apply {
            setBackgroundColor(0x40000000)
            addView(TextView(context).apply {
                text = "Tap what you want to change.\nOr tap here to skip pointing."
                textSize = 17f; setTextColor(0xFF1A1A1A.toInt()); gravity = Gravity.CENTER
                background = GuideLook.panel(context, 18)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(90) }
                setOnClickListener { closePoint(); openChange(shot, -1f, -1f, words) }
            })
            setOnTouchListener { _, e ->
                if (e.action == android.view.MotionEvent.ACTION_UP) {
                    closePoint(); openChange(shot, (e.rawX / fw).coerceIn(0f, 1f), (e.rawY / fh).coerceIn(0f, 1f), words)
                }
                true
            }
        }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        try { w.addView(v, lp); pointView = v } catch (_: Exception) { openChange(shot, -1f, -1f, words) }
    }

    private fun closePoint() { pointView?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; pointView = null }

    private fun openChange(shot: Bitmap?, x: Float, y: Float, words: List<String>) {
        ChangeDraft.set(shot, x, y, words)
        try { startActivity(Intent(this, ChangeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    // ---- Developer phones: "Test an app". Every screen of that app is read, and problems are spotted on the phone:
    // Android's crash and freeze messages, error text, taps that change nothing, long loading, buttons with no name or
    // too small. Each new screen gets a picture. Nothing goes to the AI fixer until the developer taps Allow. ----
    private var testPill: LinearLayout? = null
    private var testScreen = ""
    private var testSeen = 0
    private var testLabels: List<String> = emptyList()
    private val testTaps = Testing.TapWatch()
    private val testLoading = Testing.Loading()
    private var testSysAt = 0L
    private val testLookRun = Runnable { testLook() }
    private val testTickRun: Runnable = object : Runnable {
        override fun run() { if (Testing.active) { testLook(); handler.postDelayed(this, 3000) } }
    }

    private fun testEvent(e: AccessibilityEvent) {
        if (testPill == null) showTestPill()
        val pkg = e.packageName?.toString() ?: return
        val now = System.currentTimeMillis()
        if ((pkg == "android" || pkg.contains("systemui")) && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (now - testSysAt < 5000) return
            val texts = e.text.map { it.toString() } + (e.source?.let { s -> candidates(s).mapNotNull { (it.text ?: it.contentDescription)?.toString() } } ?: emptyList())
            Testing.systemMessage(texts, Testing.app)?.let { testSysAt = now; testReport(listOf(it), testLabels, false) }
            return
        }
        if (pkg != Testing.pkg) return
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val src = e.source
            val name = (src?.text ?: src?.contentDescription)?.toString()?.trim()?.take(40) ?: ""
            val key = (src?.viewIdResourceName ?: "") + "|" + name
            if (key != "|" && testTaps.tap(key, testScreen, now))
                testReport(listOf(Testing.Found("dead_tap", name.ifEmpty { "A button with no name" })), testLabels, false)
            return
        }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            handler.removeCallbacks(testLookRun); handler.postDelayed(testLookRun, 900)
        }
    }

    private fun hasWords(n: AccessibilityNodeInfo, depth: Int): Boolean {
        if (depth > 3) return false
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            if (!(c.text ?: c.contentDescription).isNullOrBlank() || hasWords(c, depth + 1)) return true
        }
        return false
    }

    private fun testLook() {
        if (!Testing.active) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg != Testing.pkg) return
        val nodes = candidates(root)
        if (sensitive(pkg, nodes)) return
        val d = resources.displayMetrics.density
        val parts = nodes.take(400).map { n ->
            val r = Rect(); n.getBoundsInScreen(r)
            val t = (n.text ?: n.contentDescription)?.toString() ?: ""
            Testing.Part(t, n.isClickable, n.isEditable, n.className?.toString()?.contains("ProgressBar") == true,
                (r.width() / d).toInt(), (r.height() / d).toInt(), t.isNotBlank() || hasWords(n, 0))
        }
        val labels = parts.map { it.text.trim() }.filter { it.isNotEmpty() }.distinct().take(60)
        val id = labels.sorted().joinToString("|").hashCode().toString()
        val found = ArrayList<Testing.Found>()
        testLoading.seen(parts.any { it.progress }, System.currentTimeMillis())?.let { found.add(Testing.Found("loading", "$it")) }
        val newScreen = id != testScreen
        if (newScreen) { testScreen = id; testLabels = labels; testTaps.screenChanged(id); found.addAll(Testing.look(parts)) }
        if (!newScreen && found.isEmpty()) return
        testReport(found, labels, newScreen)
    }

    private fun testReport(found: List<Testing.Found>, labels: List<String>, newScreen: Boolean) {
        val id = Server.installId(this)
        Thread {
            val (count, n) = Server.watchScreen(id, labels, found.map { it.kind to it.detail }, newScreen)
            handler.post { if (count > testSeen) flashRed(); testSeen = maxOf(testSeen, count); if (newScreen && n > 0) watchShot(n) }
        }.start()
    }

    private fun showTestPill() {
        val w = wm ?: return
        if (testPill != null) return
        fun chip(label: String, onTap: () -> Unit) = TextView(this).apply {
            text = label; textSize = 13.5f; setTextColor(0xFF1A1A1A.toInt()); typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(8), dp(12), dp(8)); minHeight = dp(40); gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(0x14000000); cornerRadius = dp(18).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(4) }
            setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); onTap() }
        }
        val pill = DragLayout(this, { dx, dy -> moveTestPill(dx, dy) }, { dropTestPill() }).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(5), dp(5), dp(5))
            background = GuideLook.panel(context, 24)
            elevation = dp(6).toFloat()
            addView(TextView(context).apply {
                text = "\u25CF Testing " + Testing.app.take(18); textSize = 13.5f; setTextColor(0xFFC62828.toInt()); typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, dp(6), 0)
            })
            addView(chip("Change") { startChange() })
            addView(chip("Stop") { endTest(false) })
        }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        val sp = getSharedPreferences("sg", MODE_PRIVATE)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = sp.getInt("test_pill_x", dp(6)); lp.y = sp.getInt("test_pill_y", (resources.displayMetrics.heightPixels * 0.38).toInt())
        try { w.addView(pill, lp); testPill = pill; testLp = lp } catch (_: Exception) { return }
        handler.removeCallbacks(testTickRun); handler.postDelayed(testTickRun, 3000)
    }

    private var testLp: WindowManager.LayoutParams? = null
    private fun moveTestPill(dx: Int, dy: Int) {
        val p = testPill ?: return; val lp = testLp ?: return
        val dm = resources.displayMetrics
        lp.x = (lp.x + dx).coerceIn(0, maxOf(0, dm.widthPixels - p.width)); lp.y = (lp.y + dy).coerceIn(0, maxOf(0, dm.heightPixels - p.height))
        try { wm?.updateViewLayout(p, lp) } catch (_: Exception) {}
    }
    private fun dropTestPill() {
        val lp = testLp ?: return
        getSharedPreferences("sg", MODE_PRIVATE).edit().putInt("test_pill_x", lp.x).putInt("test_pill_y", lp.y).apply()
    }

    // The developer tapped Stop (fromGuide = false), or the guide for the test's goal ended (true). Then the pop-up.
    private fun endTest(fromGuide: Boolean) {
        if (!Testing.active) return
        Testing.active = false
        testPill?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; testPill = null
        handler.removeCallbacks(testTickRun); handler.removeCallbacks(testLookRun)
        val g = Guides.active
        testScreen = ""; testSeen = 0; testLabels = emptyList(); testLp = null
        if (!fromGuide && g != null) {
            Guides.active = null; Guides.aiStep = null; hide(); hideControls(); hideLabel()
            whyStopped(g.id) { afterGuide(true, stopped = true) }
            return
        } else if (!fromGuide) Server.event(this, "stop", "test")
        afterGuide(true)
    }

    // Developer phones: Stop in the middle of a guide asks why. "Just testing" is not a problem for the watcher; "I was
    // stuck" (or no answer within 15 seconds) is. Seen 2 Nov: a Stop on purpose came back as "Stopped at step 1".
    private var whyCard: View? = null
    private fun whyStopped(gid: String, then: () -> Unit) {
        val w = wm
        if (!Server.tester || gid == "unknown" || w == null) { Server.event(this, "stop", gid); then(); return }
        whyCard?.let { try { w.removeView(it) } catch (_: Exception) {} }; whyCard = null
        var answered = false
        fun answer(stuck: Boolean) {
            if (answered) return
            answered = true
            whyCard?.let { try { w.removeView(it) } catch (_: Exception) {} }; whyCard = null
            Server.event(this, "stop", if (stuck) gid else "quit_$gid")
            then()
        }
        fun button(t: String, fill: Int, fg: Int, stuck: Boolean) = TextView(this).apply {
            text = t; textSize = 16f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(fill); cornerRadius = dp(22).toFloat() }
            setPadding(dp(18), dp(12), dp(18), dp(12)); minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(8) }
            setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); answer(stuck) }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(16), dp(14))
            background = GuideLook.panel(context, 28); elevation = dp(10).toFloat()
            addView(TextView(context).apply {
                text = "Why did you stop?"; textSize = 18f; setTextColor(0xFF1A1A1A.toInt()); typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(context).apply {
                text = "For the watcher (developer phones only). If you were stuck, it goes on the list of problems."
                textSize = 15f; setTextColor(0xFF333333.toInt()); setPadding(0, dp(6), 0, dp(12))
            })
            addView(LinearLayout(context).apply {
                addView(button("Just testing", 0x14000000, 0xFF1A1A1A.toInt(), false))
                addView(button("I was stuck", 0xFF145A3D.toInt(), Color.WHITE, true))
            })
        }
        val d = resources.displayMetrics
        val lp = WindowManager.LayoutParams(Wide.card(d.widthPixels, d.density, 0.92f), ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; lp.y = dp(96)
        try { w.addView(card, lp); whyCard = card } catch (e: Exception) { answer(true); return }
        handler.postDelayed({ answer(true) }, 15000)
    }

    // Developer phones: a short red flash around the screen when the watcher sees a problem in this guide.
    private fun flashRed() {
        val w = wm ?: return
        val v = View(this).apply {
            background = GradientDrawable().apply { setColor(0x22FF1744); setStroke(dp(8), 0xFFFF1744.toInt()) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val lp = WindowManager.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        try { w.addView(v, lp) } catch (_: Exception) { return }
        v.alpha = 0f
        v.animate().alpha(1f).setDuration(150).withEndAction {
            v.animate().alpha(0f).setDuration(650).withEndAction { try { w.removeView(v) } catch (_: Exception) {} }.start()
        }.start()
    }

    // Developer phones: after a guide or a test, the watcher's problems in a pop-up (what went wrong, how to fix it, Allow
    // or not). Each list is also kept in Past results on this phone, so it can be read again and still sent later.
    private fun afterGuide(fromTest: Boolean = false, stopped: Boolean = false) {
        watchSeen = 0
        if (!Server.tester) return
        val id = Server.installId(this)
        Thread {
            try { Thread.sleep(1500) } catch (_: InterruptedException) {}   // let "done" or "stop" reach the server first
            // The step pictures help the AI review see what was really on the screen (the owner agreed, 2 Nov): the server
            // says which ones it wants, then reviews with them. They are not kept unless Allow sends them.
            val shots = WatchShots.all()
            var rv = Server.watchReview(id, shots.map { it.first })
            if (rv.want.isNotEmpty()) rv = Server.watchReview(id, shots.map { it.first }, shots.filter { it.first in rv.want })
            if (rv.problems.isEmpty()) {
                // Always say how it went, after every guide and test (2 and 4 Nov: nothing appeared, was it working?)
                val msg = Watch.afterText(rv.error, rv.lost, stopped, fromTest)
                handler.post { android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show() }
                return@Thread
            }
            val arr = JSONArray()
            rv.problems.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("what", it.what).put("fix", it.fix).put("kind", it.kind)) }
            val title = rv.title.ifEmpty { if (fromTest) "Test" else "Guide" } + (if (rv.stopped > 0) " \u00B7 stopped at step ${rv.stopped}" else "")
            val rid = try { Results.add(this, title, arr, rv.saved, shots, rv.limits) } catch (e: Exception) { 0L }
            handler.postDelayed({
                try {
                    val i = Intent(this, WatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("fresh", true)
                        .putExtra("at", System.currentTimeMillis())   // v0.141: never shown long after, or during the next guide
                        .putExtra("stopped_at", rv.stopped)
                    // Kept in Past results: the pop-up reads it from there. If it could not be kept, it comes along.
                    if (rid != 0L) i.putExtra("result_id", rid) else i.putExtra("problems", arr.toString()).putExtra("saved", rv.saved)
                    startActivity(i)
                } catch (_: Exception) {}
            }, 1500)
        }.start()
    }

    // v0.109: Check this phone keeps how each built-in task went (PhoneCheck); never Smart guides or taught ones
    private fun checked(g: Guide) = g.id != "ai" && g.id != "find" && g.id != "taught" && Guides.all.any { it.id == g.id }
    // v0.182: a guide that did not come to its end (Runs.isTry: not when they only looked)
    private fun endRun() { tapsAtOnce(false); val r = Runs.now ?: return; Runs.now = null; if (Runs.isTry(Guides.index, System.currentTimeMillis() - r.at)) Runs.ended(this, r, false) }
    private fun saveCheck() { try { getSharedPreferences("sg", MODE_PRIVATE).edit().putString("phone_check", PhoneCheck.save()).apply() } catch (_: Exception) {} }
    // v0.125 (the owner's Infinix, 25 Nov): he tapped the panel's Screenshot button and the screenshot was taken, but the
    // phone never reported the tap, so the guide went back to "Swipe down". While the screenshot guide runs, the phone tells
    // ScreenGuide when a picture is added (no permission is needed for that, and nothing about the picture is read).
    private var pictures: android.database.ContentObserver? = null
    private var picturesSince = 0L
    private fun watchPictures(on: Boolean) {
        if (on == (pictures != null)) return
        if (!on) { try { pictures?.let { contentResolver.unregisterContentObserver(it) } } catch (_: Exception) {}; pictures = null; return }
        picturesSince = System.currentTimeMillis()
        val o = object : android.database.ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: android.net.Uri?) { picture(null) }
            @android.annotation.TargetApi(30)
            override fun onChange(selfChange: Boolean, uris: Collection<android.net.Uri>, flags: Int) {
                picture((flags and android.content.ContentResolver.NOTIFY_INSERT) != 0)
            }
        }
        try { contentResolver.registerContentObserver(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, o); pictures = o }
        catch (_: Exception) {}
    }
    private fun picture(insert: Boolean?) {
        val guide = Guides.active ?: return
        if (!Shade.newPicture(guide.id, System.currentTimeMillis() - picturesSince, insert)) return
        Stats.inc(this, "screenshot_picture"); finish(guide)
    }

    private fun finish(g: Guide) {
        // v0.136: a learned guide for a question ("Check which apps use data") ended with "Well done!" before the answer was
        // read. Its end is now one look by the Smart guide, which reads it from the screen like the first time.
        if (g.id == "learned" && endOf !== g && StepNav.asksAnswer(g.title["en"]) &&
            !Recipes.byPerson(this, g.title["en"] ?: "") && askEnding(g)) return
        if (g.id == "ai") endOf = null
        appSaid = ""; tapsAtOnce(false)
        watchPictures(false)
        if (checked(g)) { PhoneCheck.end(g.id, "finished"); saveCheck() }
        val road = if (g.id == "ai") Guides.road else null; Guides.road = null   // v0.166: a free guide counts as a lesson done
        if (road != null) { RoadCheck.end(road, "finished"); saveCheck(); Skills.record(this, road, false) }
        Stats.inc(this, "finished"); Progress.finished(this); Server.event(this, "done", road ?: g.id); if (Testing.active) endTest(true) else afterGuide()
        val task = g.id != "ai" && g.id != "find" && Guides.all.any { it.id == g.id }
        // v0.182 (Runs): a maker's own guide that came to its end may be posted; a shared one tells the server that it works
        val run = Runs.now; Runs.now = null; val smart = g.id == "ai"; val also = Runs.after(run, smart)
        if (run != null) { if (run.mine && !smart && !run.skipped) { Recipes.works(this, run.title); if (Teach.title == run.title) Teach.proved = true }; Runs.ended(this, run, true) }
        val alone = task && Guides.practice && !Guides.practiceHelped
        if (task) { Skills.record(this, g.id, alone); if (alone) Stats.inc(this, "done_alone") }
        Guides.practice = false; Guides.practiceHelped = false
        hide(); hideControls(); Guides.active = null; lastGuide = null; spokenFor = -1; say(g.done)
        val l = Guides.lang
        val extra = when {
            also != null -> "\n" + also
            !task && road == null -> ""
            road != null && RoadsMore.byId(road) != null -> ""   // v0.169: a task of Explore is not one of the lessons
            alone -> "\n" + (starLine[l] ?: starLine["en"])
            else -> "\n" + progressLine(l)
        }
        // A screenshot is taken just after the tap: nothing of ours may be on screen then, so the "Well done" waits.
        val later = if (g.id == "screenshot") { hideDbg(); 1800L } else 0L
        handler.postDelayed({
            lastCardFor(if (road != null || also != null) 9000L else 5000L)   // v0.166: these say what to look for: time to read it
            showLabel("\u2714 " + (g.done[l] ?: g.done["en"] ?: "") + extra, false)
            buzz(true)
        }, later)
    }
    // v0.136: the learned guide whose end the Smart guide is looking at (finish() then ends it as before, if needed)
    private var endOf: Guide? = null
    private fun askEnding(g: Guide): Boolean {
        val ok = getSharedPreferences("sg", MODE_PRIVATE).getBoolean("smart_ok", false)
        val goal = g.title["en"] ?: return false
        if (!Server.configured || !ok || g.steps.isEmpty()) return false
        Stats.inc(this, "learned_ending")
        Guides.aiReset(goal); g.steps.forEach { Guides.aiTrail.add(it) }; Guides.aiKnown = g.steps.size
        g.steps.forEach { st -> (st.say[Guides.lang] ?: st.say["en"])?.let { Guides.aiHistory.add(it) } }   // what was done
        Guides.aiLast = System.currentTimeMillis()   // the tap that ended it opens a new page: ask once that page is there (1.2 s)
        endOf = g
        Guides.active = Guide("ai", g.title, g.done, emptyList(), emptyList())
        Guides.aiThinking = true; thinkFor = Guides.active; thinkDots = 0; thinkStart = System.currentTimeMillis()
        handler.removeCallbacks(thinkRun); handler.post(thinkRun)
        handler.removeCallbacks(refreshRun); handler.post(refreshRun)
        return true
    }
    private val starLine = mapOf("en" to "\u2B50 You did it alone, with no help!", "ny" to "\u2B50 Mwachita nokha, popanda thandizo!",
        "bem" to "\u2B50 Mwacita nemwe bene, ukwabula ubwafwilisho!")
    private fun progressLine(l: String): String {
        val n = Skills.lessonsLearned(this); val m = Skills.lessons().size
        return when (l) { "ny" -> "Mwaphunzira $n mwa $m."; "bem" -> "Mwasambilila $n pali $m."; else -> "You have learned $n of $m phone skills." }
    }

    private fun norm(s: String?) = (s ?: "").lowercase().filter { it.isLetterOrDigit() }

    // Menus and drop-down lists open in a small window of their own, often not the "active" one, so their items were
    // invisible to the helper (YouTube's "Videos | All albums" list, the ⋮ menu in WhatsApp and Chrome). Read them first.
    // v0.107: no words at all in the usual place: the app's other windows are read too (ScreenWords.readOtherWindows)
    private var rungWeb: TeachWeb.Page? = null; private var rungBefore: String? = null   // v0.182
    private var lastRungAt = 0L   // v0.115: when the last step's button was last rung
    private var blindSay = ""; private var blindRow = 0   // v0.114: what the helper said for it, and how many such screens in a row
    private var blindKey = ""; private var blindAt = 0L   // v0.113: the screen with no words that the helper was last asked about
    private var windowsSeen = 1
    private fun withOtherWindows(first: List<AccessibilityNodeInfo>): List<AccessibilityNodeInfo> {
        if (!ScreenWords.readOtherWindows(first.count { txt(it).isNotEmpty() })) { windowsSeen = 1; return first }
        val out = ArrayList(first)
        try {
            val ws = windows; windowsSeen = ws.size
            val active = ws.firstOrNull { it.isActive }
            for (w in ws) {
                if (w.id == active?.id || w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val r = w.root ?: continue
                if (!ScreenWords.otherWindowOk(r.packageName?.toString(), packageName, blockedApps)) continue
                val more = candidates(r)
                if (more.any { it.isPassword }) continue
                out.addAll(more)
            }
        } catch (_: Exception) {}
        return out
    }
    private fun popupNodes(): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        try {
            val ws = windows
            val active = ws.firstOrNull { it.isActive } ?: return out
            for (w in ws) {
                if (w.id == active.id || w.type != AccessibilityWindowInfo.TYPE_APPLICATION || w.layer <= active.layer) continue
                val r = w.root ?: continue
                if (r.packageName?.toString() == packageName) continue
                out.addAll(candidates(r))
            }
        } catch (_: Exception) {}
        return out
    }

    // The screen's own name in its title bar ("Display & Brightness" once you are on that page): words to read, not a
    // button. A step must never point at it (it did, on Infinix, while the next row was further down the page).
    // v0.105: the home screen's own Search box, at the top (FindApp.ownSearchOnTop)
    private fun ownSearch(box: AccessibilityNodeInfo?, pkg: String): Boolean {
        if (box == null) return false
        val r = Rect(); box.getBoundsInScreen(r)
        return FindApp.ownSearchOnTop(box.packageName?.toString(), pkg, r.top, resources.displayMetrics.heightPixels)
    }
    // v0.105: the tablet was turned: the card's dragged place belongs to the other shape of screen; everything is placed afresh
    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c); labelY = null
        handler.removeCallbacks(refreshRun); handler.postDelayed(refreshRun, 400)
    }
    private fun isTitle(n: AccessibilityNodeInfo): Boolean {
        val r = Rect(); n.getBoundsInScreen(r)
        return r.top <= resources.displayMetrics.heightPixels * 0.3 && !tappable(n)
    }

    // Every visible node on screen, as a flat list.
    private fun candidates(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        var seen = 0
        while (q.isNotEmpty() && seen < 800) {
            val n = q.removeFirst(); seen++
            if (n.isVisibleToUser) out.add(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
        }
        return out
    }

    // Some phones never report certain rows (e.g. Airplane mode on Infinix). If the screen's title matches
    // but the row is missing, point at the empty band between the title bar and the next heading.
    private var syntheticRect: Rect? = null
    private fun gapRow(nodes: List<AccessibilityNodeInfo>, s: Step, h: Int): AccessibilityNodeInfo? {
        val tk = (s.titles ?: s.match).map { norm(it) }
        val title = nodes.firstOrNull { n ->
            val r = Rect(); n.getBoundsInScreen(r)
            r.top <= h * 0.12 && norm(n.text?.toString()) in tk
        } ?: return null
        val tr = Rect(); title.getBoundsInScreen(tr)
        val next = nodes.mapNotNull { n ->
            if (n.text.isNullOrBlank()) return@mapNotNull null
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.top > tr.bottom + h * 0.02) r.top else null
        }.minOrNull() ?: return null
        val top = tr.bottom + (h * 0.01).toInt()
        val bottom = next - (h * 0.01).toInt()
        if (bottom - top < h * 0.04) return null
        val mid = (top + bottom) / 2
        val half = minOf((bottom - top) / 2, (h * 0.045).toInt())
        val w = resources.displayMetrics.widthPixels
        syntheticRect = Rect((w * 0.03).toInt(), mid - half, (w * 0.97).toInt(), mid + half)
        return title
    }

    private fun area(n: AccessibilityNodeInfo): Long { val r = Rect(); n.getBoundsInScreen(r); return r.width().toLong() * r.height() }

    private var foundHow = ""
    private val accountKey by lazy { norm(ScreenWords.ACCOUNT) }
    private fun find(nodes: List<AccessibilityNodeInfo>, s: Step): AccessibilityNodeInfo? {
        foundHow = ""
        if (s.match.firstOrNull() == "@slider") {
            val h = resources.displayMetrics.heightPixels
            val ts = s.titles
            if (ts != null) {   // only on the "Font size" screen, never the brightness slider on the screen before it
                val tk = ts.map { norm(it) }
                if (nodes.none { n -> val r = Rect(); n.getBoundsInScreen(r); r.top <= h * 0.3 && norm(n.text?.toString()) in tk }) return null
            }
            matchedText = null; foundHow = "slider"
            return nodes.filter { it.rangeInfo != null || (it.className?.toString() ?: "").contains("SeekBar") }.maxByOrNull { area(it) }
                ?: nodes.firstOrNull { n -> area(n) > 0 && StepNav.largerButton(txt(n)) && tappable(n) }   // v0.99: Infinix's big A
                    ?.also { matchedText = txt(it); foundHow = "larger button" }
        }
        if (s.toggle) {
            matchedText = null
            switchFor(nodes, s.match)?.let { return it }
            // Fallback: the labelled row below the title bar (some phones hide the switch itself).
            val h = resources.displayMetrics.heightPixels
            val keys = s.match.map { norm(it) }
            // Only on the screen that is itself named "Wi-Fi" (label in the title bar), not on the Settings list.
            // Not on the main Settings list (its "Wi-Fi" row is a menu entry, not the switch).
            val onSettingsList = nodes.any { n ->
                val r = Rect(); n.getBoundsInScreen(r)
                r.top <= h * 0.12 && norm(n.text?.toString()) == "settings"
            }
            if (onSettingsList) return null
            val ts = s.titles
            if (ts != null) {   // only on the screen whose own title matches, not on the menu that leads to it
                val tk0 = ts.map { norm(it) }
                val okTitle = nodes.any { n -> val r = Rect(); n.getBoundsInScreen(r); r.top <= h * 0.12 && norm(n.text?.toString()) in tk0 }
                if (!okTitle) return null
            }
            val below = nodes.filter { n -> val r = Rect(); n.getBoundsInScreen(r); r.top > h * 0.12 }
            val cands = below.filter { n -> norm(n.text?.toString()) in keys || norm(n.contentDescription?.toString()) in keys }
            // Prefer a row that can be tapped over a plain heading (the ring once sat on the "Portable hotspot" heading).
            val row = cands.firstOrNull { switchNear(it) != null } ?: cands.filter { tappable(it) }.minByOrNull { area(it) } ?: cands.minByOrNull { area(it) }
                ?: below.filter { n -> keys.any { k -> norm(n.text?.toString()).startsWith(k) } }.minByOrNull { area(it) }
                ?: return gapRow(nodes, s, h).also { if (it != null) foundHow = "empty band under the title" }
            foundHow = if (switchNear(row) != null) "switch next to its words" else "row words (no switch seen)"
            return switchNear(row) ?: target(row)
        }
        val dm = resources.displayMetrics
        val maxArea = dm.widthPixels.toLong() * dm.heightPixels / 6   // ignore huge containers
        // v0.166 (Contacts on GitHub's phone): "Tap “Name”, then type…" had its ring on the little picture named Name beside the box. A step that
        // is to type: the box itself, by its words or by the hint in it.
        if (s === roadStep && s.say["en"]?.contains("type", true) == true) for (k in s.match) {
            val box = nodes.filter { it.isEditable && !it.isPassword && area(it) > 0 && norm(k) in listOf(norm(it.text?.toString()), norm(hint(it)), norm(it.contentDescription?.toString())) }.minByOrNull { area(it) } ?: continue
            matchedText = k; foundHow = "the box with this name"; return box
        }
        for (k in s.match) {
            val nk = norm(k)
            // Same words, ignoring odd hyphens and spacing. The smallest box is the most specific one.
            val same = StepNav.iconFirst(s.icon, nodes.filter { norm(it.text?.toString()) == nk || norm(it.contentDescription?.toString()) == nk ||
                    (nk == accountKey && ScreenWords.account((it.text ?: it.contentDescription)?.toString()) != null && tappable(it)) ||   // v0.155: the profile picture
                    (norm(ScreenWords.beforeNumber((it.text ?: it.contentDescription)?.toString())) == nk && nk.isNotEmpty() && tappable(it)) }   // v0.176: "Voice call, + 1 2 3 ..."
                .filter { area(it) in 1L..maxArea && !isTitle(it) }) { it.text.isNullOrBlank() && norm(it.contentDescription?.toString()) == nk }
                // v0.161: not what they typed in a box themselves ("pap"), when the same word is also a thing to tap ("Tap “pap”")
                .let { l -> l.filter { !(it.isEditable && norm(it.text?.toString()) == nk && !(Build.VERSION.SDK_INT >= 26 && it.isShowingHintText)) }.ifEmpty { l } }
            // v0.181: a box that is named only by the grey words in it ("Enter examination number")
            if (same.isEmpty() && s !== roadStep && nk.length >= 3) nodes.filter { it.isEditable && !it.isPassword && area(it) > 0 && norm(hint(it)) == nk }.minByOrNull { area(it) }?.let { foundHow = "the box with these grey words"; matchedText = k; return it }
            if (same.isEmpty() && nk == accountKey) accountNode(nodes)?.let { foundHow = "the round picture at the top right"; matchedText = ScreenWords.ACCOUNT; return target(it) }   // v0.161 (#154)
            var best = same.minByOrNull { area(it) } ?: continue
            foundHow = "same words"
            // The same button several times (an Install for every app): the one next to the name in the step
            if (same.size >= 2) {
                val names = Duplicates.names(s.say[Guides.lang] ?: s.say["en"] ?: "", if (Guides.active?.id == "ai") Guides.aiGoal else "", k)
                if (names.isNotEmpty()) {
                    fun box(n: AccessibilityNodeInfo): Duplicates.Box {
                        val r = Rect(); n.getBoundsInScreen(r)
                        return Duplicates.Box((n.text ?: n.contentDescription)?.toString() ?: "", r.left, r.top, r.right, r.bottom)
                    }
                    val others = nodes.filter { (it.text ?: it.contentDescription) != null && it !in same }
                    val i = Duplicates.pick(same.map { box(it) }, others.map { box(it) }, names)
                    if (i >= 0) { best = same[i]; foundHow = "same words, the one next to its name" }
                }
            }
            matchedText = (best.text ?: best.contentDescription)?.toString()?.let { ScreenWords.account(it) ?: it }?.let { ScreenWords.beforeNumber(it) ?: it }   // never the name or email, nor a number
            return target(best)
        }
        return null
    }

    // The on/off switch for a setting. Phones lay rows out differently: on Infinix the switch sits in its own box,
    // next to (not inside) the box with the setting's name. So: first a switch whose row (up to three levels up)
    // names the setting, then a switch on the same line as the name.
    private fun switchFor(nodes: List<AccessibilityNodeInfo>, keys: List<String>): AccessibilityNodeInfo? {
        val switches = nodes.filter { isSwitchLike(it) }
        if (switches.isEmpty()) return null
        var best: AccessibilityNodeInfo? = null
        var bestArea = Long.MAX_VALUE
        for (sw in switches) {
            var p: AccessibilityNodeInfo? = sw.parent
            var level = 0
            while (p != null && level < 3) {
                if (blob(p).length < 160 && matches(p, keys)) {
                    val a = area(p)
                    if (a < bestArea) { bestArea = a; best = sw }
                    break
                }
                p = p.parent; level++
            }
        }
        if (best != null) { foundHow = "switch in the same row"; return best }
        val nk = keys.map { norm(it) }
        val words = nodes.filter { n -> norm(n.text?.toString()).let { it.isNotEmpty() && it in nk } }.sortedBy { area(it) }
        for (wd in words) {
            val wr = Rect(); wd.getBoundsInScreen(wr)
            switches.firstOrNull { sw ->
                val r = Rect(); sw.getBoundsInScreen(r)
                kotlin.math.abs(r.centerY() - wr.centerY()) < dp(24) && r.left >= wr.left
            }?.let { foundHow = "switch on the same line"; return it }
        }
        return null
    }

    // Did this tap land on the switch for these words? (The switch itself has no words; its row does.)
    // v0.177 (GitHub's phone, 29 Dec): a tap on the tab "Stopwatch" counted as one on "Timer", because the row of tabs has both words; the guide
    // said "Well done" one step too early. What was tapped has words of its own: only those count. near: a switch, whose words are beside it.
    private fun tappedSwitch(src: AccessibilityNodeInfo, keys: List<String>, near: Boolean = false): Boolean {
        if (!near && !isSwitchLike(src)) wordsIn(src).let { if (it.isNotEmpty()) return StepNav.saysOne(it, keys) }
        var p: AccessibilityNodeInfo? = src; var level = 0
        while (p != null && level < 4) {
            if (blob(p).length < 160 && matches(p, keys)) return true
            p = p.parent; level++
        }
        val r = Rect(); src.getBoundsInScreen(r)
        return isSwitchLike(src) && !lastTarget.isEmpty && Rect.intersects(r, lastTarget)
    }

    // The tappable thing around the label, but never a huge container like a whole screen.
    private fun target(n: AccessibilityNodeInfo): AccessibilityNodeInfo {
        val nr = Rect(); n.getBoundsInScreen(nr)
        val d = resources.displayMetrics
        val limit = minOf(maxOf(1, nr.width() * nr.height()) * 4L, d.widthPixels.toLong() * d.heightPixels / 5)
        var c: AccessibilityNodeInfo = n
        repeat(3) {
            val p = c.parent ?: return n
            val pr = Rect(); p.getBoundsInScreen(pr)
            if (pr.width().toLong() * pr.height() > limit) return n
            if (p.isClickable) return p
            c = p
        }
        return n
    }

    private fun blob(n: AccessibilityNodeInfo?, d: Int = 0): String {
        if (n == null || d > 3) return ""
        var s = "${n.text} ${n.contentDescription} "
        for (i in 0 until n.childCount) s += blob(n.getChild(i), d + 1)
        return s
    }
    private fun wordsIn(n: AccessibilityNodeInfo?, d: Int = 0): List<String> = if (n == null || d > 3) emptyList() else
        listOfNotNull(n.text?.toString(), n.contentDescription?.toString()).filter { it.isNotBlank() } + (0 until n.childCount).flatMap { wordsIn(n.getChild(it), d + 1) }
    private fun matches(n: AccessibilityNodeInfo?, keys: List<String>): Boolean {
        val t = blob(n).lowercase()
        return keys.any { t.contains(it.lowercase()) }
    }

    private val ARROW = GuideLook.ARROW.toInt()
    private var ringLp: WindowManager.LayoutParams? = null
    private var ringAnim: ValueAnimator? = null
    private val lastTarget = Rect()

    private fun show(r: Rect) {
        val w = wm ?: return
        moveControls(r)
        ringAt = Rect(r); stripOffRing()   // v0.143: the test strip never covers what the ring is on
        val h = resources.displayMetrics.heightPixels
        val below = r.bottom + 26 + ARROW <= h   // arrow goes under the target, or above it near the bottom edge
        val lp = WindowManager.LayoutParams(r.width() + 52, r.height() + 52 + ARROW,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = r.left - 26
        lp.y = if (below) r.top - 26 else r.top - 26 - ARROW
        if (ringRest > 0L && r != lastTarget) { ringRest = 0L; handler.removeCallbacks(ringBack) }   // v0.164: its new place is known
        if (ringRest == 0L) ring?.visibility = View.VISIBLE
        lastTarget.set(r)
        if (ringRest == 0L) Guides.onRing = Rect(r)
        val v = ring
        if (v == null) {
            ring = RingView(this).also { it.arrowBelow = below; w.addView(it, lp) }
            ringLp = lp
            return
        }
        v.arrowBelow = below; v.invalidate()
        val from = ringLp
        ringAnim?.cancel()
        val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (from == null || still) { try { w.updateViewLayout(v, lp) } catch (_: Exception) {}; ringLp = lp; return }
        val fx = from.x; val fy = from.y; val tx = lp.x; val ty = lp.y
        ringLp = lp
        ringAnim = ValueAnimator.ofFloat(0f, 1f).apply {   // glide to the new spot instead of jumping
            duration = 120
            addUpdateListener { a ->
                val f = a.animatedFraction
                lp.x = (fx + (tx - fx) * f).toInt(); lp.y = (fy + (ty - fy) * f).toInt()
                try { w.updateViewLayout(v, lp) } catch (_: Exception) {}
            }
            start()
        }
    }

    // The last card of a guide ("Done. ...") stays for a while, then goes. v0.172 (GitHub's phone, 28 Dec): each guide had a timer of its own,
    // and when another task was started within those 9 seconds, the first one's timer took away the new task's card. Now there is one timer,
    // it starts again with each last card, and it never touches the card of a guide that is running.
    private val lastCardGone = Runnable { if (Guides.active == null && Live.id == null) hideLabel() }
    private fun lastCardFor(ms: Long) {
        holdUntil = System.currentTimeMillis() + ms
        handler.removeCallbacks(lastCardGone); handler.postDelayed(lastCardGone, ms)
    }

    private fun hide() {
        hideRing(); hideSwipe()
        if (System.currentTimeMillis() >= holdUntil) hideLabel()
    }

    // Instruction text on screen too, because many phones have no Chinyanja or Icibemba voice.
    // v0.156: the card while the helper looks: it stays where it is (StepNav.cardTop)
    private fun waitLabel(text: String, top: Boolean, dim: Boolean = false) = showLabel(text, top, dim, waiting = true)
    private fun showLabel(text: String, top: Boolean, dim: Boolean = false, step: String? = null, waiting: Boolean = false) {
        if (Guides.chatOpen) return
        val w = wm ?: return
        // With ◀ ▶ (a guide's step) they sit beside "Step 2 of 5"; its bars show how far they are (GuideLook).
        val nav = if (step != null) navState() else null
        val shown = text.removePrefix(GuideLook.DONE).trimStart()   // finished: a tick is drawn instead of "\u2714"
        val d = resources.displayMetrics
        // Touchable: one finger drags it out of the way, a tap says it again.
        val lp = WindowManager.LayoutParams(Wide.card(d.widthPixels, d.density), WindowManager.LayoutParams.WRAP_CONTENT,   // v0.105: readable on a tablet
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT)
        var atTop = top || surface == "permission" || ringUnderCard(labelBox?.height?.takeIf { it > 0 } ?: dp(110))   // v0.166
        val kb = kbHeight()   // keep the card above the keyboard
        // v0.165: in a list they scroll or choose from: at the bottom, and at the top once the list is at its end (StepNav.listEdge)
        val edge = if (ring == null && step != null && !top && imeTop == null && Guides.active?.id == "ai") (if (Guides.road != null && roadAns?.top == true) true else StepNav.listEdge(shown, listEnd())) else null
        if (edge != null && surface != "permission") atTop = edge
        // Nothing pointed at: sit on the edge that covers fewer buttons (YouTube's bottom bar, an editor's tools).
        else if (ring == null && swipe == null && labelY == null && surface != "permission") {
            val est = maxOf(dp(110), labelBox?.height ?: 0)   // v0.156: never the height of the small "Looking…" card
            fun busy(b: Rect) = lastNodes.count { n -> n.isClickable && Rect().also { n.getBoundsInScreen(it) }.let { Rect.intersects(it, b) } }
            val ct = busy(Rect(0, dp(96), d.widthPixels, dp(96) + est))
            val cb = busy(Rect(0, d.heightPixels - kb - dp(88) - est, d.widthPixels, d.heightPixels - kb - dp(88)))
            // v0.156: where the card is now counts, so it does not jump from edge to edge (StepNav.cardTop)
            val was = cardOnTop()
            atTop = StepNav.cardTop(atTop, ct, cb, was, waiting, label?.text?.toString() == shown)
        }
        placeCard(lp, atTop, labelBox?.height?.takeIf { it > 0 } ?: dp(110))
        // Where the person dragged it, unless that now covers what we point at.
        labelY?.let { y ->
            val lh = labelBox?.height?.takeIf { it > 0 } ?: dp(110)
            val covers = (ring != null && Rect.intersects(Rect(0, y, d.widthPixels, y + lh), lastTarget)) || imeTop?.let { y + lh > it } == true   // v0.161: nor on the keys
            if (!covers) { lp.width = Wide.card(d.widthPixels, d.density); lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.x = 0; lp.y = y }
        }
        val size = if (surface == "permission") Profile.cardSize(this) - 4f else Profile.cardSize(this)
        val card = card
        if (card == null) {
            val box = DragLayout(this, { _, dy -> moveLabel(dy) }, { Stats.inc(this, "moved_card"); swipeOffCard() }, { speakCurrent() })
            box.onOutside = { touchedOutside() }   // v0.165
            fun arrow(kind: String, desc: String, f: () -> Unit) = GuideLook.arrow(this, kind, desc, f)
            val prev = arrow("back", "Back a step") { navBack() }
            val next = arrow("next", "Skip this step") { navNext() }
            val made = GuideLook.Card(box, prev, next)
            made.fill(text, step, nav, Guides.aiPlan.size, size, waiting, dim)
            this.card = made; label = made.words; labelBox = box; Guides.onCard = shown; Guides.onStep = step ?: ""
            try { w.addView(box, lp) } catch (_: Exception) { this.card = null; label = null; labelBox = null; return }
            announce(made.words, text)
        } else {
            val new = card.words.text.toString() != shown
            card.fill(text, step, nav, Guides.aiPlan.size, size, waiting, dim)
            if (new) announce(card.words, text)
            Guides.onCard = shown; Guides.onStep = step ?: ""
            labelBox?.let { try { w.updateViewLayout(it, lp) } catch (_: Exception) {} }
        }
        labelBox?.let { b -> b.post { controlsOffCard(b) } }   // v0.157: once it has its new height
        handler.removeCallbacks(settleRun); handler.postDelayed(settleRun, 300)   // v0.166: and once it is in its new place: the side buttons stayed half under it
    }
    // Where the card goes: 96 dp from the top, or 88 dp above the bottom (or the keyboard), away from the apps' own bars. h: its height.
    // v0.161 (the owner's Infinix, 23 Dec): with the keyboard open and a ring, just above the keys, so the side buttons fit
    // between the ring and the card; where they still do not, the card goes beside them (StepNav.cardBeside). Not on a
    // message box that sits right above the keys.
    private fun placeCard(lp: WindowManager.LayoutParams, atTop: Boolean, h: Int) {
        val d = resources.displayMetrics; val kb = kbHeight(); val top = imeTop
        lp.width = Wide.card(d.widthPixels, d.density); lp.x = 0
        lp.gravity = (if (atTop) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
        val boxLow = top != null && lastNodes.any { n -> n.isEditable && n.isFocused && Rect().also { n.getBoundsInScreen(it) }.bottom > top - dp(100) }
        val gap = if (top != null && ring != null && !boxLow) dp(10) else dp(88)
        lp.y = if (atTop) dp(96) else kb + gap
        val th = testerHeight()
        if (th > 0 && atTop == testerTop) lp.y = maxOf(lp.y, (if (atTop) dp(28) else kb + dp(10)) + th + dp(8))   // below or above the tester card
        val c = controls ?: return; val cl = c.layoutParams as? WindowManager.LayoutParams ?: return
        if (atTop && top != null && ring != null && c.isShown && c.height > 0 && lp.y + h + c.height + dp(16) > top) {   // v0.166: no room for the side buttons under it: beside them
            lp.width = d.widthPixels - c.width - dp(6 + 8 + 10); lp.x = dp(10)
            lp.gravity = Gravity.TOP or (if ((cl.gravity and Gravity.END) != Gravity.END) Gravity.END else Gravity.START)
        }
        if (atTop || top == null || !c.isShown || c.height <= 0) return
        val start = (cl.gravity and Gravity.END) != Gravity.END
        val px = if (start) dp(6) else d.widthPixels - dp(6) - c.width
        val r = lastTarget
        val free = if (ring == null) null else StepNav.ringInWay(px..(px + c.width), r.left, r.top, r.right, r.bottom, 26, ARROW, dp(24), true)
        if (!StepNav.cardBeside(free?.last?.takeIf { it < top } ?: dp(24), top, h, lp.y - kb, c.height, dp(8))) return
        lp.width = d.widthPixels - c.width - dp(6 + 8 + 10); lp.x = dp(10)
        lp.gravity = Gravity.BOTTOM or (if (start) Gravity.END else Gravity.START)
    }
    private val settleRun = Runnable { labelBox?.let { controlsOffCard(it, false) } }
    // v0.166: the keyboard is open, and a card above its keys would lie on the ring (StepNav.cardToTop). h: the card's height.
    private fun ringUnderCard(h: Int): Boolean {
        val top = imeTop ?: return false
        if (ring == null || labelY != null) return false
        val low = lastNodes.any { n -> n.isEditable && n.isFocused && Rect().also { n.getBoundsInScreen(it) }.bottom > top - dp(100) }
        val th = testerHeight()
        val topY = if (th > 0 && testerTop) maxOf(dp(96), dp(28) + th + dp(8)) else dp(96)
        return StepNav.cardToTop(lastTarget.top, lastTarget.bottom, h, topY, top - (if (low) dp(88) else dp(10)) - h, dp(6))
    }
    // Once the card is on the screen: its true height and the true bottom are known; the side buttons go where it is not.
    private fun controlsOffCard(b: View, first: Boolean = true) {
        if (b !== labelBox || b.height <= 0) return
        val lp = b.layoutParams as? WindowManager.LayoutParams ?: return
        val at = IntArray(2); b.getLocationOnScreen(at)
        Guides.onCardAt = at[1]..(at[1] + b.height)
        if ((lp.gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) { frameH = at[1] + b.height + lp.y; frameFor = resources.displayMetrics.heightPixels }
        if (first && imeTop != null && labelY == null && surface != "permission" && ringUnderCard(b.height)) {   // v0.166: now that its height is known
            val was = listOf(lp.width, lp.x, lp.y, lp.gravity)
            placeCard(lp, true, b.height)
            if (listOf(lp.width, lp.x, lp.y, lp.gravity) != was) {
                try { wm?.updateViewLayout(b, lp) } catch (_: Exception) {}
                b.post { controlsOffCard(b, false) }; return
            }
        } else if (first && imeTop != null && labelY == null && cardOnTop() == false) {
            val was = listOf(lp.width, lp.x, lp.y, lp.gravity)
            placeCard(lp, false, b.height)
            if (listOf(lp.width, lp.x, lp.y, lp.gravity) != was) {
                try { wm?.updateViewLayout(b, lp) } catch (_: Exception) {}
                b.post { controlsOffCard(b, false) }; return
            }
        }
        swipeOffCard()
        if (first && labelY != null && stepAt > dragAt && ring != null) {   // v0.165: he dragged it for the last step; here it lies on the side buttons: its own place again
            moveControls(Rect(lastTarget))
            val c = controls; val cl = c?.layoutParams as? WindowManager.LayoutParams
            if (c != null && cl != null && c.isShown && at[1] < cl.y + c.height && at[1] + b.height > cl.y) { labelY = null; handler.removeCallbacks(refreshRun); handler.post(refreshRun); return }
        }
        if (ring != null) moveControls(Rect(lastTarget)) else buttonsOffCard(b)   // v0.161: with a ring too, now that the card has its place
    }
    private fun cardOnTop(): Boolean? = (labelBox?.layoutParams as? WindowManager.LayoutParams)?.let { (it.gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.TOP }
    // v0.157: with no ring (moveControls places them when there is one), the side buttons keep off the card
    private fun buttonsOffCard(b: View) {
        val c = controls ?: return; val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        if (ring != null || b !== labelBox || !b.isShown || !c.isShown || b.height <= 0 || c.height <= 0) return
        offThis(b)
    }
    private fun offThis(b: View) {
        val c = controls ?: return; val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        if (!b.isShown || !c.isShown || b.height <= 0 || c.height <= 0) return
        val at = IntArray(2); b.getLocationOnScreen(at)
        val cat = IntArray(2); c.getLocationOnScreen(cat)
        if (at[0] >= cat[0] + c.width || at[0] + b.width <= cat[0]) return   // v0.161: beside each other
        val y = StepNav.offCard(lp.y, c.height, dp(24), resources.displayMetrics.heightPixels - dp(24), imeTop, at[1]..(at[1] + b.height), dp(8)) ?: return
        lp.y = y; try { wm?.updateViewLayout(c, lp) } catch (_: Exception) {}
    }
    private var card: GuideLook.Card? = null
    private fun touchExploring(): Boolean =
        (getSystemService(ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager).isTouchExplorationEnabled
    @Suppress("DEPRECATION")   // still works on Android 16; TalkBack users hear each new card
    private fun announce(v: View, text: String) { if (touchExploring()) v.announceForAccessibility(text) }

    private fun hideLabel() { Guides.onCard = ""; labelBox?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; card = null; label = null; labelBox = null }
    private var labelBox: DragLayout? = null
    private var dragAt = 0L
    private var labelY: Int? = null          // where the person dragged the card (top of screen = 0), for this guide
    private var lastNodes: List<AccessibilityNodeInfo> = emptyList()
    private fun moveLabel(dy: Int) {
        val b = labelBox ?: return; val lp = b.layoutParams as? WindowManager.LayoutParams ?: return
        val y0 = labelY ?: IntArray(2).also { b.getLocationOnScreen(it) }[1]
        val y = (y0 + dy).coerceIn(dp(24), maxOf(dp(24), resources.displayMetrics.heightPixels - b.height - dp(16)))
        labelY = y; lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.y = y
        dragAt = System.currentTimeMillis(); if (!swipeDown || swipeMid) swipe?.visibility = View.INVISIBLE   // v0.165: back once they let go
        try { wm?.updateViewLayout(b, lp) } catch (_: Exception) {}
    }

    private fun speak(s: Step, asked: Boolean = false) {
        if (touchExploring()) return   // TalkBack already reads the card; do not talk over it
        if (!asked && !Profile.voiceOn(this)) return   // the person turned spoken steps off (Repeat still speaks)
        val l = Guides.lang
        val res = s.audio?.let { resources.getIdentifier("${it}_$l", "raw", packageName) } ?: 0
        if (res != 0) { mp?.release(); mp = MediaPlayer.create(this, res); mp?.start(); return }
        say(s.say)
    }
    // A recorded line ("Kandeni"), then the phone reads the button's name ("Create new") in its English voice.
    private fun playVoice(l: String, msg: String): Boolean {
        val m = Voices.match(this, l, msg) ?: return false
        return try {
            try { tts?.stop() } catch (_: Exception) {}
            mp?.release()
            mp = MediaPlayer().apply {
                setDataSource(m.first.absolutePath); prepare()
                setOnCompletionListener {
                    val name = m.second
                    if (name != null && ttsReady) {
                        tts?.let { Speech.tune(this@GuideService, it, "en"); it.speak(name, TextToSpeech.QUEUE_FLUSH, null, "sg_name") }
                    }
                }
                start()
            }
            true
        } catch (e: Exception) { false }
    }
    // Uses a voice for the chosen language if the phone has one; otherwise falls back to English.
    private fun say(texts: Map<String, String>) {
        val l = Guides.lang
        texts[l]?.let { msg -> if (playVoice(l, msg)) return }   // a person's recorded voice, where there is one
        if (!ttsReady) return
        val t = tts ?: return
        // v0.104: the most natural voice on the phone, a calmer pace, a breath between sentences (Speech.kt)
        val ok = Speech.tune(this, t, l)
        val msg = if (ok) texts[l] ?: texts["en"] else texts["en"] ?: texts[l]
        if (msg != null) Speech.say(t, msg, "sg")
    }
}
