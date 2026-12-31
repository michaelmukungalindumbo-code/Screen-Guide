package zm.screenguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup

// 0.10 (the owner, 31 Dec, a red box around "They never see bank, PIN or password screens" and "They can never tap or type for you" on the front page: "Some of
// this information should be in the tutorial"). There was none. Three short pages, the first time Ngeya is opened, and in the menu for later. The front page is for asking.
object HowItWorks {
    class Page(val title: String, val under: String, val rows: List<Pair<String, String>> = emptyList())   // rows: an icon and what it says
    val PAGES = listOf(
        Page("Someone you trust shows you where to tap", "You send them a link. They see your screen, and put a ring where you should tap."),
        Page("You do every tap yourself", "They can never tap or type for you. When you tap Stop, they see nothing more."),
        Page("What your helper does not see", "", listOf("shield" to "They never see bank, PIN or password screens", "eyeoff" to "Long numbers are painted over", "lock" to "When nobody is helping you, nothing is sent")))
    private const val SEEN = "how_seen"
    fun seen(c: Context) = c.getSharedPreferences("sg", Context.MODE_PRIVATE).getBoolean(SEEN, false)
    fun done(c: Context) = c.getSharedPreferences("sg", Context.MODE_PRIVATE).edit().putBoolean(SEEN, true).apply()
}

// The drawing with a sign on it: side, x and y in the drawing's own measure (HowArt.unit), from its middle
class HowBox(c: Context, private val art: View, private val sign: View?, private val side: Float, private val x: Float, private val y: Float) : ViewGroup(c) {
    init { addView(art); if (sign != null) addView(sign) }
    override fun onMeasure(w: Int, h: Int) {
        val wide = MeasureSpec.getSize(w); val high = MeasureSpec.getSize(h); setMeasuredDimension(wide, high)
        art.measure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(high, MeasureSpec.EXACTLY))
        val s = (side * HowArt.unit(wide, high)).toInt(); sign?.measure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY))
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l; val h = b - t; art.layout(0, 0, w, h); val u = HowArt.unit(w, h); val s = sign ?: return
        val m = s.measuredWidth; val at = (w / 2 + x * u).toInt() - m / 2; val down = (h / 2 + y * u).toInt() - m / 2; s.layout(at, down, at + m, down + m)
    }
}
// The picture of each page, drawn here so that it is sharp on every phone and fits the light and the dark look
class HowArt(c: Context, private val page: Int, private val dark: Boolean, private val amber: Int, private val ink: Int, private val mute: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glass = if (dark) 0xFF10161B.toInt() else Color.WHITE
    private val rim = if (dark) 0xFF56656B.toInt() else 0xFF3A3F42.toInt()
    private val bar = if (dark) 0xFF3A464C.toInt() else 0xFFD9D3C8.toInt()
    private val tile = if (dark) 0xFF2B7D5C.toInt() else 0xFF2E8B66.toInt()
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    companion object { fun unit(w: Int, h: Int) = minOf(w / 290f, h / 196f, 1.5f * android.content.res.Resources.getSystem().displayMetrics.density) }   // not huge on a tablet
    private fun box(cv: Canvas, l: Float, t: Float, r: Float, b: Float, round: Float, c: Int) { p.style = Paint.Style.FILL; p.color = c; cv.drawRoundRect(RectF(l, t, r, b), round, round, p) }
    private fun edge(cv: Canvas, l: Float, t: Float, r: Float, b: Float, round: Float, c: Int, thick: Float) { p.style = Paint.Style.STROKE; p.strokeWidth = thick; p.color = c; cv.drawRoundRect(RectF(l, t, r, b), round, round, p) }
    // A phone with five lines of an app on it; hidden: the lines that are painted over. Gives the box of one line.
    private fun phone(cv: Canvas, x: Float, y: Float, w: Float, h: Float, u: Float, hidden: Set<Int> = emptySet()): (Int) -> RectF {
        box(cv, x, y, x + w, y + h, 13 * u, glass); edge(cv, x, y, x + w, y + h, 13 * u, rim, 3 * u)
        box(cv, x + w / 2 - 9 * u, y + 7 * u, x + w / 2 + 9 * u, y + 9.5f * u, 2 * u, rim)
        val top = y + 19 * u; val step = (h - 28 * u) / 5
        val at = { i: Int -> RectF(x + 8 * u, top + i * step, x + w - 8 * u, top + (i + 1) * step) }
        for (i in 0..4) at(i).let { r ->
            val m = r.centerY(); val s = step * 0.27f
            if (i in hidden) box(cv, r.left + 2 * u, m - s, r.right - 2 * u, m + s, 3.5f * u, if (dark) 0xFF63737A.toInt() else 0xFF3B474C.toInt())
            else { box(cv, r.left + 3 * u, m - s, r.left + 3 * u + 2 * s, m + s, 3 * u, if (i % 2 == 0) tile else 0xFF5B7FB8.toInt()); box(cv, r.left + 9 * u + 2 * s, m - 2.6f * u, r.right - (if (i % 2 == 0) 6 else 16) * u, m + 2.6f * u, 2.6f * u, bar) }
        }
        return at
    }
    private fun ring(cv: Canvas, r: RectF, u: Float) { edge(cv, r.left - 2 * u, r.top, r.right + 2 * u, r.bottom, 8 * u, (amber and 0xFFFFFF) or 0x44000000, 8 * u); edge(cv, r.left - 2 * u, r.top, r.right + 2 * u, r.bottom, 8 * u, amber, 3.4f * u) }
    private fun finger(cv: Canvas, x: Float, y: Float, u: Float) { p.style = Paint.Style.FILL; p.color = (amber and 0xFFFFFF) or 0x55000000; cv.drawCircle(x, y, 14 * u, p); p.color = amber; cv.drawCircle(x, y, 7.5f * u, p) }
    private fun name(cv: Canvas, t: String, x: Float, y: Float, u: Float) { p.style = Paint.Style.FILL; p.color = mute; p.textSize = 13.5f * u; p.textAlign = Paint.Align.CENTER; p.typeface = android.graphics.Typeface.DEFAULT_BOLD; cv.drawText(t, x, y, p) }
    override fun onDraw(cv: Canvas) {
        val u = unit(width, height); val x = width / 2f; val y = (height - 190 * u) / 2
        when (page) {
            0 -> {   // the helper points on theirs, the ring is on yours
                val a = phone(cv, x - 128 * u, y + 4 * u, 90 * u, 160 * u, u); val b = phone(cv, x + 38 * u, y + 4 * u, 90 * u, 160 * u, u)
                ring(cv, b(2), u); a(2).let { ring(cv, it, u); finger(cv, it.right - 14 * u, it.centerY() + 5 * u, u) }
                val m = b(2).centerY(); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 3.4f * u; p.color = amber; p.pathEffect = DashPathEffect(floatArrayOf(1 * u, 9 * u), 0f); cv.drawLine(x - 22 * u, m, x + 14 * u, m, p); p.pathEffect = null
                cv.drawLine(x + 14 * u, m - 7 * u, x + 21 * u, m, p); cv.drawLine(x + 14 * u, m + 7 * u, x + 21 * u, m, p)
                name(cv, "Your helper", x - 83 * u, y + 184 * u, u); name(cv, "You", x + 83 * u, y + 184 * u, u)
            }
            1 -> { val a = phone(cv, x - 53 * u, y + 2 * u, 106 * u, 186 * u, u); ring(cv, a(2), u) }   // the hand is a sign over it (HowBox)
            else -> phone(cv, x - 53 * u, y + 2 * u, 106 * u, 186 * u, u, setOf(1, 3))   // and the shield
        }
    }
}
