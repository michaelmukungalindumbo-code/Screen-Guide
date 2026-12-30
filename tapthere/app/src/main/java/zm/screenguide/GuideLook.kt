package zm.screenguide

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// v0.160 (the owner chose this look from pictures, 22 Dec; 23 Dec: "Just start the new guide card design"): what ScreenGuide
// draws over other apps during a guide. The step's card: white, how far they are as bars, the words in the middle. The side
// buttons: Help in green, Stop in rust. The ring: a stronger, plainer line with a soft halo. All of it is built here, without
// the service, so its pictures can be taken and looked at (ScreensTest.guideLook).
object GuideLook {
    const val PAPER = 0xFFFFFFFF.toInt()     // solid: words behind it showed through at 97 of 100, and Android draws no shadow then
    const val INK = 0xFF1F1A14.toInt()
    const val GREEN = 0xFF145A3D.toInt()
    const val LINE = 0xFFD4E1DC.toInt()      // the green at 18 of 100 on white; solid too: a see-through edge also takes the shadow away
    const val RUST = 0xFF8A3B05.toInt()
    const val RING = 0xFFE9A23B.toInt()
    const val LIT = 0xFFF7C15F.toInt()       // Help, after a quiet while
    private const val TRACK = 0x2E145A3D     // a bar still to come

    private fun dp(c: Context, v: Float) = (v * c.resources.displayMetrics.density).toInt()
    fun panel(c: Context, radius: Int): GradientDrawable = GradientDrawable().apply {
        setColor(PAPER); cornerRadius = dp(c, radius.toFloat()).toFloat(); setStroke(maxOf(1, dp(c, 1f)), LINE)
    }
    fun still(c: Context) = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    // "Step 2 of 5": 2 bars of 5 are full. "Almost there" (more steps than the plan had): all but half of the last one.
    // No bars when there is no number to show ("Step 1"), or too many to tell apart.
    class Parts(val full: Float, val of: Int)
    fun parts(step: String?, plan: Int): Parts? {
        if (step == null) return null
        val m = Regex("(\\d+) of (\\d+)").find(step)
        if (m != null) {
            val k = m.groupValues[1].toInt(); val n = m.groupValues[2].toInt()
            return if (n in 2..12 && k in 1..n) Parts(k.toFloat(), n) else null
        }
        return if (step == "Almost there" && plan in 2..12) Parts(plan - 0.5f, plan) else null
    }
    // The width of one bar, in dp: 34 when there is room, narrower for many steps
    fun barWidth(n: Int, room: Float, gap: Float = 5f): Float = minOf(34f, (room - gap * (n - 1)) / n)
    // Short words are a little larger: "Tap “Wi-Fi”" is the whole step
    fun wordsSize(base: Float, words: String): Float = if (words.length <= 24 && base < 24f) base + 2f else base

    class StepBar(c: Context) : View(c) {
        private var parts: Parts? = null
        private var wait = false
        private var t = 0.3f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        private val d = c.resources.displayMetrics.density
        private var anim: ValueAnimator? = null
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        fun show(x: Parts?, waiting: Boolean) {
            parts = x; wait = waiting; visibility = if (x != null || waiting) VISIBLE else GONE
            if (waiting) start() else stop()
            requestLayout(); invalidate()
        }
        private fun start() {
            if (anim != null || !isAttachedToWindow || still(context)) return
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                addUpdateListener { t = it.animatedValue as Float; invalidate() }; start()
            }
        }
        private fun stop() { anim?.cancel(); anim = null; t = 0.3f }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); if (wait) start() }
        override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
        override fun onMeasure(ws: Int, hs: Int) {
            val room = if (MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED) 200f else MeasureSpec.getSize(ws) / d
            val n = parts?.of ?: 0
            val w = if (n > 0) barWidth(n, room) * n + 5f * (n - 1) else minOf(96f, room)
            setMeasuredDimension((w * d + 0.5f).toInt(), (6 * d + 0.5f).toInt())
        }
        override fun onDraw(cv: Canvas) {
            val h = height.toFloat(); val x = parts
            if (x == null) {
                if (!wait) return
                val seg = width * 0.36f; val at = (width - seg) * t
                p.color = TRACK; r.set(0f, 0f, width.toFloat(), h); cv.drawRoundRect(r, h / 2, h / 2, p)
                p.color = GREEN; r.set(at, 0f, at + seg, h); cv.drawRoundRect(r, h / 2, h / 2, p)
                return
            }
            val gap = 5 * d; val bw = (width - gap * (x.of - 1)) / x.of
            for (i in 0 until x.of) {
                val l = i * (bw + gap)
                p.color = TRACK; r.set(l, 0f, l + bw, h); cv.drawRoundRect(r, h / 2, h / 2, p)
                val part = (x.full - i).coerceIn(0f, 1f)
                if (part > 0f) { p.color = GREEN; r.set(l, 0f, l + maxOf(h, bw * part), h); cv.drawRoundRect(r, h / 2, h / 2, p) }
            }
        }
    }

    // ◀ or ▶ beside "Step 2 of 5": big enough to hit, and each says what it does to TalkBack
    fun arrow(c: Context, kind: String, desc: String, f: () -> Unit): View = IconView(c, kind, GREEN).apply {
        layoutParams = LinearLayout.LayoutParams(dp(c, 48f), dp(c, 48f)); setPadding(dp(c, 13f), dp(c, 13f), dp(c, 13f), dp(c, 13f))
        contentDescription = desc; isClickable = true; isFocusable = true
        setOnClickListener { b -> b.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); f() }
    }

    // The step's card, built inside `box` (in the service: a box one finger can drag)
    class Card(val box: LinearLayout, private val prev: View, private val next: View) {
        private val c = box.context
        val words = TextView(c)
        private val title = TextView(c)
        private val bar = StepBar(c)
        private val waitBar = StepBar(c)
        private val row = LinearLayout(c)
        private val tick = IconView(c, "check", 0xFFFFFFFF.toInt())
        init {
            box.orientation = LinearLayout.VERTICAL; box.background = panel(c, 28); box.elevation = dp(c, 10f).toFloat()
            title.apply { setTextColor(GREEN); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; maxLines = 3 }
            val mid = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(c, 6f) })
            }
            row.apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(c, 4f), dp(c, 5f), dp(c, 4f), 0)
                addView(prev); addView(mid, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); addView(next)
            }
            box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            tick.apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(GREEN) }
                setPadding(dp(c, 9f), dp(c, 9f), dp(c, 9f), dp(c, 9f)); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            box.addView(tick, LinearLayout.LayoutParams(dp(c, 40f), dp(c, 40f)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(c, 14f) })
            words.apply { setTextColor(INK); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setLineSpacing(0f, 1.15f) }
            box.addView(words, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            box.addView(waitBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(c, 16f)
            })
        }
        // text: the words as they are said ("✔ ..." when it is finished). step: "Step 2 of 5" or null. nav: which arrows have
        // somewhere to go (one with nowhere to go keeps its place, so the title stays in the middle); null: no arrows. plan: how many steps were planned.
        fun fill(text: String, step: String?, nav: Pair<Boolean, Boolean>?, plan: Int, size: Float, waiting: Boolean, dim: Boolean) {
            val done = text.startsWith(DONE)
            val shown = text.removePrefix(DONE).trimStart()
            if (words.text.toString() != shown) words.text = shown
            words.textSize = wordsSize(size, shown); words.alpha = if (dim) 0.55f else 1f
            tick.visibility = if (done) View.VISIBLE else View.GONE
            row.visibility = if (step != null) View.VISIBLE else View.GONE
            title.text = step ?: ""; title.textSize = size * 0.72f
            fun seen(on: Boolean?) = if (on == null) View.GONE else if (on) View.VISIBLE else View.INVISIBLE
            prev.visibility = seen(nav?.first); next.visibility = seen(nav?.second)
            title.minHeight = if (nav == null) dp(c, 30f) else 0
            bar.show(parts(step, plan), false)
            waitBar.show(null, waiting)
            val side = dp(c, 18f)
            words.setPadding(side, dp(c, if (step != null) 4f else if (done) 8f else 16f), side, dp(c, if (waiting) 10f else 17f))
        }
    }
    const val DONE = "\u2714"

    // One side button: a picture and a short word under it, so nobody has to guess what it does
    fun sideButton(c: Context, kind: String, word: String, desc: String, color: Int, f: () -> Unit): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = desc
        layoutParams = LinearLayout.LayoutParams(dp(c, 64f), dp(c, 62f))
        addView(IconView(c, kind, color).apply { layoutParams = LinearLayout.LayoutParams(dp(c, 24f), dp(c, 24f)) })
        addView(TextView(c).apply {
            text = word; textSize = 12f; setTextColor(color); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(c, 3f), 0, 0); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // TapThere 0.2 (the owner's phone, 30 Dec, with larger letters: "Watchin"): a long word is made to fit, whole
            val room = dp(c, 60f); val wide = paint.measureText(word); if (wide > room) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSize * room / wide)
        })
        setOnClickListener { v -> v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); f() }
    }
    fun side(col: LinearLayout) = col.apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(context, 4f), dp(context, 6f), dp(context, 4f), dp(context, 6f))
        background = panel(context, 32); elevation = dp(context, 8f).toFloat()
    }

    // The ring's own box: MARGIN around the target (its line, halo and glow), and ARROW on one side (as show() lays it out)
    const val MARGIN = 26f
    const val ARROW = 118f
}

// The ring around what to tap, with an arrow that bobs toward it
class RingView(c: Context) : View(c) {
    var arrowBelow = true
    private val d = c.resources.displayMetrics.density
    private val line = minOf(5f * d, 18f)                                          // its line
    private val halo = minOf(5f * d, GuideLook.MARGIN - line / 2 - 2f)             // the softer line around it
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = line; color = GuideLook.RING }
    private val haloP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = halo; color = GuideLook.RING }
    private val glowP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = line + halo; color = 0x99E9A23B.toInt(); maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
    }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = GuideLook.RING }
    private val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(4f, 2f * d); color = 0xFFFFFFFF.toInt(); strokeJoin = Paint.Join.ROUND }
    private val path = Path(); private val box = RectF(); private val out = RectF()
    private val still = GuideLook.still(c)
    private var t = 0f
    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }   // needed for the soft glow
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1200; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!still) anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        val a = GuideLook.ARROW; val m = GuideLook.MARGIN
        val top = if (arrowBelow) 0f else a
        val bottom = height - (if (arrowBelow) a else 0f)
        val wave = if (still) 0.5f else (kotlin.math.sin(t * 6.2831855f) + 1f) / 2f
        box.set(m, top + m, width - m, bottom - m)
        val rad = minOf(18f * d, minOf(box.width(), box.height()) / 2f)
        c.drawRoundRect(box, rad, rad, glowP)
        val o = line / 2 + halo / 2
        out.set(box.left - o, box.top - o, box.right + o, box.bottom + o)
        haloP.alpha = (255 * (0.22f + 0.26f * wave)).toInt()   // it breathes, so the eye finds it
        c.drawRoundRect(out, rad + o, rad + o, haloP)
        c.drawRoundRect(box, rad, rad, p)
        val bob = if (still) 0f else 14f * kotlin.math.sin(t * 6.2831855f)
        val cx = width / 2f
        val s = if (arrowBelow) 1f else -1f
        val tip = if (arrowBelow) bottom - m + 16f - bob else top + m - 16f + bob
        path.reset(); path.moveTo(cx, tip)
        path.lineTo(cx - 34f, tip + s * 42f); path.lineTo(cx - 14f, tip + s * 42f)
        path.lineTo(cx - 14f, tip + s * 78f); path.lineTo(cx + 14f, tip + s * 78f)
        path.lineTo(cx + 14f, tip + s * 42f); path.lineTo(cx + 34f, tip + s * 42f); path.close()
        c.drawPath(path, edgeP); c.drawPath(path, fillP)
    }
}
