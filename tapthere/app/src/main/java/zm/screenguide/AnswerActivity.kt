package zm.screenguide

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

// v0.180: the person being helped answers, over the app they are in: a voice note, or one tap. It is an activity, not a card of the guide,
// because Android gives the microphone only to what is open in front, and only an activity can ask for it. See LiveVoice.
class AnswerActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private var rec: MediaRecorder? = null
    private var from = 0L; private var loudest = 0
    private var asking = false                       // Android's own question about the microphone is in front
    private var ready: ByteArray? = null             // recorded, not sent yet
    private var busy = false
    private lateinit var speak: View
    private lateinit var row: LinearLayout
    private lateinit var quick: LinearLayout
    private lateinit var about: TextView
    private lateinit var time: TextView
    private lateinit var input: EditText                // v0.183: or typed
    private lateinit var typing: LinearLayout
    private lateinit var voice: FrameLayout
    private lateinit var level: Level
    private val file: File get() = File(cacheDir, "answer.m4a")

    companion object {
        const val TYPE = "type"   // they tapped Type: the box and the keyboard are open at once
        // For LiveGuideTest: GitHub's phone has no microphone, so there silence counts as a voice. Always false in the app.
        @Volatile internal var silenceCounts = false
    }

    private val dark: Boolean get() = when (Profile.str(this, "theme", "auto")) {
        "light" -> false; "dark" -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    private val bgc: Int get() = if (dark) 0xFF14181B.toInt() else Color.WHITE
    private val ink: Int get() = if (dark) 0xFFF2F4F5.toInt() else 0xFF1F1A14.toInt()
    private val mute: Int get() = if (dark) 0xFFADB5BA.toInt() else 0xFF534C45.toInt()
    private val accent: Int get() = if (App.help) (if (dark) 0xFFF2A93B.toInt() else 0xFFE8951E.toInt()) else if (dark) 0xFF18C3DA.toInt() else 0xFF145A3D.toInt()
    private val onAccent: Int get() = if (App.help) 0xFF231500.toInt() else if (dark) 0xFF06262C.toInt() else Color.WHITE
    private val soft: Int get() = if (dark) 0xFF1E2428.toInt() else 0xFFF1EADD.toInt()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun box(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Live.id == null) { finish(); return }
        window.setGravity(Gravity.BOTTOM); window.setLayout(MATCH, WRAP)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        setFinishOnTouchOutside(true)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(18))
            background = GradientDrawable().apply { setColor(bgc); val r = dp(24).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(words(LiveVoice.TITLE, 20f, ink, true).apply { layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f) })
            addView(IconView(context, "close", ink).apply {
                setPadding(dp(13), dp(13), dp(13), dp(13)); contentDescription = "Close"; isClickable = true
                background = GradientDrawable().apply { setColor(soft); shape = GradientDrawable.OVAL }
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)); setOnClickListener { finish() }
            })
        })
        about = words(LiveVoice.ABOUT, 15f, mute, false).apply { setPadding(0, dp(2), 0, dp(12)); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; minLines = 2 }
        root.addView(about)
        // The big button, and what takes its place while they speak: nothing else moves, so a finger never lands on something new
        speak = LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = box(accent, 32); isClickable = true; contentDescription = LiveVoice.SPEAK
            addView(IconView(context, "mic", onAccent).apply { layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)) })
            addView(words(LiveVoice.SPEAK, 19f, onAccent, true).apply { setPadding(dp(10), 0, 0, 0); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            setOnClickListener { start() }
        }
        time = words("0:00", 18f, ink, true); level = Level(this, accent)
        row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; visibility = View.INVISIBLE
            addView(time)
            addView(level, LinearLayout.LayoutParams(0, dp(36), 1f).apply { leftMargin = dp(10); rightMargin = dp(10) })
            addView(pill("Cancel", soft, ink) { drop(); idle(LiveVoice.ABOUT) })
            addView(pill("Send", accent, onAccent) { sendVoice() }.apply { (layoutParams as LinearLayout.LayoutParams).leftMargin = dp(8) })
        }
        voice = FrameLayout(this).apply { addView(speak, FrameLayout.LayoutParams(MATCH, dp(64))); addView(row, FrameLayout.LayoutParams(MATCH, dp(64))) }
        root.addView(voice)
        // v0.183: typed. While they type, only the box and Send are there: the panel stays above the keyboard on a small phone too
        input = object : EditText(this) {
            override fun onKeyPreIme(code: Int, e: android.view.KeyEvent): Boolean { if (code == android.view.KeyEvent.KEYCODE_BACK && e.action == android.view.KeyEvent.ACTION_UP) clearFocus(); return super.onKeyPreIme(code, e) }
        }.apply {
            hint = LiveVoice.TYPE; textSize = 17f; setTextColor(ink); setHintTextColor(mute); background = box(soft, 27); setPadding(dp(18), dp(8), dp(18), dp(8))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setHorizontallyScrolling(false); maxLines = 3; minHeight = dp(54)   // after inputType, which makes it one line; so a long message is seen whole, and the keyboard still has its Send key
            filters = arrayOf(android.text.InputFilter.LengthFilter(LiveVoice.MOST_LETTERS))
            setOnEditorActionListener { _, a, _ -> if (a == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { sendWords(); true } else false }
            setOnFocusChangeListener { _, on -> typed(on) }
        }
        typing = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) }; isFocusableInTouchMode = true   // so the box is not in focus when the panel opens
            addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(IconView(context, "send", onAccent).apply {
                setPadding(dp(15), dp(15), dp(15), dp(15)); contentDescription = "Send what you typed"; isClickable = true; background = GradientDrawable().apply { setColor(accent); shape = GradientDrawable.OVAL }
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)).apply { leftMargin = dp(8) }; setOnClickListener { sendWords() }
            })
        }
        root.addView(typing)
        quick = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, 0) }
        LiveVoice.QUICK.chunked(2).forEachIndexed { k, two ->
            quick.addView(LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { if (k > 0) topMargin = dp(8) }
                two.forEachIndexed { i, w -> addView(pill(w, soft, ink) { send(w, null) }.apply { layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i > 0) leftMargin = dp(8) } }) }
            })
        }
        root.addView(quick)
        typeFirst = b == null && intent.getBooleanExtra(TYPE, false)
        if (typeFirst) { typed(true); window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE) }
        setContentView(root)
        if (typeFirst) input.requestFocus()
    }
    private var typeFirst = false
    // The keyboard comes only to a window that is in front: some phones do not open it before
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on && typeFirst) { typeFirst = false; input.post { keyboard() } } }
    private fun keyboard() { input.requestFocus(); (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(input, 0) }

    private fun words(t: String, size: Float, c: Int, bold: Boolean) = TextView(this).apply { text = t; textSize = size; setTextColor(c); if (bold) typeface = Typeface.DEFAULT_BOLD }
    private fun pill(t: String, bg: Int, fg: Int, f: () -> Unit) = words(t, 17f, fg, true).apply {
        gravity = Gravity.CENTER; background = box(bg, 27); minHeight = dp(54); setPadding(dp(16), dp(8), dp(16), dp(8)); isClickable = true
        layoutParams = LinearLayout.LayoutParams(WRAP, WRAP); setOnClickListener { if (!busy) f() }
    }
    private fun tell(t: String) { about.text = t; about.setTextColor(if (t == LiveVoice.ABOUT || t == LiveVoice.TYPING) mute else ink); about.setOnClickListener(null); about.isClickable = false }
    private fun idle(t: String) { busy = false; row.visibility = View.INVISIBLE; speak.visibility = View.VISIBLE; rest(false); tell(t) }
    // The short answers rest while a voice note is being made or sent
    private fun rest(on: Boolean) { quick.alpha = if (on) 0.35f else 1f; typing.alpha = quick.alpha; input.isEnabled = !on; speak.alpha = quick.alpha; for (i in 0 until quick.childCount) (quick.getChildAt(i) as LinearLayout).let { r -> for (k in 0 until r.childCount) r.getChildAt(k).isEnabled = !on }; setFinishOnTouchOutside(!on) }

    @Suppress("DEPRECATION")   // MediaRecorder() without a context, for Android 11 and older
    private fun start() {
        if (busy || rec != null) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            asking = true; requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 7); return
        }
        file.delete(); ready = null; loudest = 0; quiet(true)
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1); r.setAudioSamplingRate(LiveVoice.RATE); r.setAudioEncodingBitRate(LiveVoice.BITS)
            r.setOutputFile(file.absolutePath); r.prepare(); r.start()
        } catch (_: Exception) { r.release(); quiet(false); idle(LiveVoice.NO_MIC); return }
        rec = r; from = System.currentTimeMillis(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        speak.visibility = View.INVISIBLE; row.visibility = View.VISIBLE; rest(true); tell(LiveVoice.HEARS); time.text = LiveVoice.time(0); level.clear()
        row.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        ui.post(tick); speaking(true)
    }
    private val tick = object : Runnable {
        override fun run() {
            val r = rec ?: return
            val loud = try { r.maxAmplitude } catch (_: Exception) { 0 }
            loudest = maxOf(loudest, loud); level.add(LiveVoice.bar(loud))
            val ms = System.currentTimeMillis() - from; time.text = LiveVoice.time(ms)
            if (ms >= LiveVoice.MOST_MS) { if (end()) tell(LiveVoice.FULL); return }
            ui.postDelayed(this, 100)
        }
    }
    // Stops the recording and keeps it in `ready`. false: there is nothing to send, and it says why.
    private fun end(): Boolean {
        val r = rec ?: return ready != null
        rec = null; ui.removeCallbacks(tick); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ok = try { r.stop(); true } catch (_: Exception) { false }   // too short: Android makes no file
        r.release(); quiet(false)
        val sound = if (ok && file.length() > 200) try { file.readBytes() } catch (_: Exception) { null } else null
        file.delete()
        if (sound == null || !LiveVoice.heard(loudest) && !silenceCounts) { speaking(false); idle(if (sound == null) LiveVoice.NO_MIC else LiveVoice.SILENT); return false }
        ready = sound; return true
    }
    private fun drop() { val was = rec != null; val had = ready != null; rec?.let { try { it.stop() } catch (_: Exception) {}; it.release() }; rec = null; ui.removeCallbacks(tick); file.delete(); ready = null; window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (was) quiet(false); if (was || had) speaking(false) }

    private fun typed(on: Boolean) { val v = if (on) View.GONE else View.VISIBLE; voice.visibility = v; quick.visibility = v
        input.hint = if (on) LiveVoice.TYPE_NOW else LiveVoice.TYPE; if (!busy && (about.text.toString() == LiveVoice.ABOUT || about.text.toString() == LiveVoice.TYPING)) tell(if (on) LiveVoice.TYPING else LiveVoice.ABOUT) }
    private fun sendWords() {
        if (busy || rec != null) return
        val t = input.text.toString().replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) { keyboard(); return }
        if (LiveVoice.secret(t)) { tell(LiveVoice.NO_SECRET); about.setTextColor(ink); return }
        send(t, null, true)
    }
    private fun sendVoice() {
        if (rec != null && System.currentTimeMillis() - from < LiveVoice.FIRST_MS) return
        if (end()) send("", ready)
    }
    private fun send(say: String, sound: ByteArray?, byHand: Boolean = false) {
        val lid = Live.id ?: run { over(LiveVoice.ENDED); return }
        busy = true; rest(true); tell(LiveVoice.SENDING)
        val key = Live.key; val iid = Server.installId(this)
        Thread {
            val r = Server.liveAnswer(lid, key, iid, say, sound)
            ui.post {
                if (isFinishing || isDestroyed) return@post
                if (r == true) { Stats.inc(this, "live_answers"); ready = null; over("\u2713 " + LiveVoice.SENT) }
                else if (r == null) over(LiveVoice.ENDED)
                else if (byHand) { busy = false; rest(false); tell(LiveVoice.NOT_SENT) }   // what they typed is still in the box
                else if (sound != null) { busy = false; tell(LiveVoice.NOT_SENT) }   // it is still here: Send tries again
                else idle(LiveVoice.NOT_SENT_TAP)
            }
        }.start()
    }
    private fun over(t: String) { busy = true; rest(true); tell(t); about.typeface = Typeface.DEFAULT_BOLD; ui.postDelayed({ finish() }, 1200) }
    // The helper's page says "They are speaking to you", so the helper waits
    private fun speaking(on: Boolean) { val lid = Live.id ?: return; val key = Live.key; val iid = Server.installId(this); Thread { Server.liveAnswer(lid, key, iid, speaking = on) }.start() }
    // The video or the music behind waits while they speak
    @Suppress("DEPRECATION") private fun quiet(on: Boolean) { val a = getSystemService(AUDIO_SERVICE) as AudioManager
        try { if (on) a.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE) else a.abandonAudioFocus(null) } catch (_: Exception) {} }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, got: IntArray) {
        super.onRequestPermissionsResult(code, names, got); asking = false
        if (got.isEmpty()) { idle(LiveVoice.ABOUT); return }   // they went away from the question
        if (got.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) { start(); return }
        idle(LiveVoice.NOT_ALLOWED)
        about.setOnClickListener { try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    }
    override fun onStart() { super.onStart(); if (Live.id != null) Live.panel = true }
    private fun gone() { if (Live.panel) { Live.panel = false; Live.panelGone = System.currentTimeMillis() } }
    // TapThere 0.2 (the owner's phone, 30 Dec: the side buttons came back 4 seconds after the panel had closed): Android may call onStop much later, up to ten
    // seconds, when a new page is slow to rest. It is over as soon as we close; the microphone too.
    override fun onPause() { super.onPause(); if (isFinishing) { drop(); gone() } }
    // Another app came in front, or the screen went off: what was not sent is thrown away
    override fun onStop() { super.onStop(); gone(); if (!asking) { drop(); if (!isFinishing) finish() } }
    override fun onDestroy() { drop(); ui.removeCallbacksAndMessages(null); gone(); super.onDestroy() }

    // The voice as it comes in: they see that the phone hears them
    private class Level(c: Context, color: Int) : View(c) {
        private val a = FloatArray(18); private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        fun clear() { a.fill(0f); invalidate() }
        fun add(v: Float) { System.arraycopy(a, 1, a, 0, a.size - 1); a[a.size - 1] = v; invalidate() }
        override fun onDraw(cv: Canvas) {
            val s = width / a.size.toFloat(); val w = s * 0.55f; val low = minOf(w, height.toFloat())
            for (i in a.indices) { val h = maxOf(low, height * a[i]); val x = i * s + (s - w) / 2; cv.drawRoundRect(x, (height - h) / 2, x + w, (height + h) / 2, w / 2, w / 2, p) }
        }
    }
}
