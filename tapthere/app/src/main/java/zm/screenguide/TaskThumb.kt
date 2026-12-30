package zm.screenguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.View

// v0.181 (the owner, 29 Dec: "thumbnails for shared guide or tasks"): a picture for every taught or shared task, drawn on this phone: the app it is about,
// a small phone, and the ring on one of its buttons. Never a picture of the maker's own screen: everybody sees a shared task, and a screen can show
// a name, a number or a message. Nothing is downloaded for it. The rules are in Thumb, without Android.
object Thumb {
    const val GREEN = 0xFF145A3D.toInt()

    // The colour behind the picture, from the app's own icon: its strongest colour, dark enough for the white phone on it. No colour in it: ScreenGuide's green.
    fun tint(px: IntArray): Int {
        val sum = DoubleArray(3); val bins = DoubleArray(12); val by = Array(12) { DoubleArray(4) }
        for (p in px) {
            if (p ushr 24 < 128) continue
            val r = (p shr 16 and 255) / 255.0; val g = (p shr 8 and 255) / 255.0; val b = (p and 255) / 255.0
            val hi = maxOf(r, g, b); val lo = minOf(r, g, b); val sat = if (hi <= 0) 0.0 else (hi - lo) / hi
            if (sat < 0.35 || hi < 0.25) continue
            val hue = when (hi) { r -> ((g - b) / (hi - lo) + 6) % 6; g -> (b - r) / (hi - lo) + 2; else -> (r - g) / (hi - lo) + 4 }
            val k = (hue * 2).toInt().coerceIn(0, 11); val w = sat * hi
            bins[k] += w; by[k][0] += r * w; by[k][1] += g * w; by[k][2] += b * w; by[k][3] += w
        }
        val best = bins.indices.maxByOrNull { bins[it] * (if (it in 1..2) 0.3 else 1.0) } ?: return GREEN   // yellow made dark is a dull brown (Chrome): only when there is nothing else
        if (bins[best] <= px.size * 0.02) return GREEN
        for (i in 0..2) sum[i] = by[best][i] / by[best][3]
        val bright = 0.2126 * sum[0] + 0.7152 * sum[1] + 0.0722 * sum[2]; val f = if (bright > 0.38) 0.38 / bright else 1.0
        fun c(v: Double) = (v * f * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c(sum[0]) shl 16) or (c(sum[1]) shl 8) or c(sum[2])
    }
    fun mix(c: Int, to: Int, part: Float): Int {
        fun m(s: Int) = ((c shr s and 255) + ((to shr s and 255) - (c shr s and 255)) * part).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    // What to draw when the app is not known, or not on this phone: from the task's own name
    private val kinds = listOf("scan" to "scan", "photo|picture|video|camera|screenshot|gallery" to "photo", "whatsapp|message|sms|chat|group" to "chat", "email|gmail|mail" to "mail",
        "wi-?fi|internet|hotspot|data|network" to "wifi", "exam|results?|school|ecz|papers?|lesson|learn" to "learn", "call|phone number|contact" to "handset", "music|song" to "music",
        "pdf|document|file|cv|form" to "file", "map|place|location" to "pin", "setting|sound|battery|screen" to "gear", "job|website|google|search|online" to "globe")
    fun kind(title: String): String = kinds.firstOrNull { Regex("\\b(?:${it.first})", RegexOption.IGNORE_CASE).containsMatchIn(title) }?.second ?: "hand"
    // The app of a task that does not say it: one on this phone whose name is in the title ("How to use WhatsApp")
    fun named(title: String, apps: List<Pair<String, String>>): String? = apps.filter { it.first.trim().length >= 4 && Regex("(?<![\\p{L}\\d])" + Regex.escape(it.first.trim()) + "(?![\\p{L}\\d])", RegexOption.IGNORE_CASE).containsMatchIn(title) }
        .maxByOrNull { it.first.length }?.second

    // The words on the drawn phone: three buttons of the task, the ring on the second. Short ones first of all: a long one cannot be read there.
    fun rows(says: List<String>): List<String> {
        val names = Tidy.says(says).mapNotNull { s -> Regex("\u201C([^\u201D]{2,28})\u201D[^\u201C]*$").find(s)?.groupValues?.get(1)?.trim() }.distinct()
        return if (names.size <= 3) names else listOf(names[1], names[names.size / 2], names[names.size - 1]).distinct()
    }
}

class TaskThumb(c: Context, private val icon: Drawable?, private val glyph: View?, words: List<String>, private val big: Boolean) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val tint: Int = icon?.let { of(it) } ?: Thumb.GREEN
    private val r = RectF(); private val clip = Path()
    var words: List<String> = words
        set(v) { field = v; invalidate() }

    private fun of(i: Drawable): Int = try {
        val b = android.graphics.Bitmap.createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888); val was = i.copyBounds(); i.setBounds(0, 0, 24, 24); i.draw(Canvas(b)); i.bounds = was
        Thumb.tint(IntArray(576).also { b.getPixels(it, 0, 24, 0, 0, 24, 24) })
    } catch (_: Exception) { Thumb.GREEN }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); if (w <= 0 || h <= 0) return
        val round = if (big) 22 * d else 13 * d
        clip.reset(); r.set(0f, 0f, w, h); clip.addRoundRect(r, round, round, Path.Direction.CW); cv.save(); cv.clipPath(clip)
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, 0f, w, h, Thumb.mix(tint, 0xFFFFFFFF.toInt(), 0.12f), Thumb.mix(tint, 0xFF0B1512.toInt(), 0.45f), Shader.TileMode.CLAMP); cv.drawRect(r, p); p.shader = null
        p.color = 0x14FFFFFF; cv.drawCircle(w * 0.2f, h * 1.02f, h * 0.62f, p); cv.drawCircle(w * 0.98f, 0f, h * 0.5f, p)
        phone(cv, w, h)
        // The app, on the left
        val s = h * (if (big) 0.42f else 0.56f); val x = if (big) w * 0.17f - s * 0.1f else w * 0.09f; val y = (h - s) / 2
        if (icon != null) { icon.setBounds(x.toInt(), y.toInt(), (x + s).toInt(), (y + s).toInt()); icon.draw(cv) }
        else {
            p.color = 0xFFFFFFFF.toInt(); r.set(x, y, x + s, y + s); cv.drawRoundRect(r, s * 0.27f, s * 0.27f, p)
            glyph?.let { g -> val q = (s * 0.62f).toInt(); g.measure(MeasureSpec.makeMeasureSpec(q, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(q, MeasureSpec.EXACTLY)); g.layout(0, 0, q, q)
                cv.save(); cv.translate(x + (s - q) / 2, y + (s - q) / 2); g.draw(cv); cv.restore() }
        }
        cv.restore()
    }
    // A small phone that comes up from below, with three buttons: the ring is on the second
    private fun phone(cv: Canvas, w: Float, h: Float) {
        val pw = if (big) minOf(w * 0.46f, h * 1.02f) else h * 0.68f; val left = w - pw - (if (big) w * 0.09f else w * 0.09f); val top = h * 0.14f; val edge = pw * 0.05f
        cv.save(); cv.rotate(-5f, left + pw / 2, h)
        p.color = 0x33000000; r.set(left + edge * 0.6f, top + edge, left + pw + edge * 0.6f, h * 1.5f); cv.drawRoundRect(r, pw * 0.13f, pw * 0.13f, p)
        p.color = 0xFF182226.toInt(); r.set(left, top, left + pw, h * 1.5f); cv.drawRoundRect(r, pw * 0.13f, pw * 0.13f, p)
        p.color = 0xFFFAFBFA.toInt(); r.set(left + edge, top + edge, left + pw - edge, h * 1.5f); cv.drawRoundRect(r, pw * 0.09f, pw * 0.09f, p)
        val rows = 3; val gap = (h - top) * (if (big) 0.075f else 0.09f); val y0 = top + edge + gap; val rh = (h * 1.0f - y0 - gap * rows) / rows
        for (i in 0 until rows) {
            val y = y0 + i * (rh + gap); r.set(left + edge * 2.4f, y, left + pw - edge * 2.4f, y + rh)
            p.color = if (i == 1) Thumb.mix(tint, 0xFFFFFFFF.toInt(), 0.82f) else 0xFFE9EDEB.toInt(); cv.drawRoundRect(r, rh * 0.34f, rh * 0.34f, p)
            val say = words.getOrNull(i)
            if (big && say != null) {
                t.color = 0xFF1F2A2E.toInt(); t.textSize = minOf(rh * 0.42f, 14.5f * d); val room = r.width() - rh * 0.6f
                val cut = TextUtils.ellipsize(say, t, room, TextUtils.TruncateAt.END).toString(); cv.drawText(cut, r.left + rh * 0.3f, r.centerY() - (t.ascent() + t.descent()) / 2, t)
            } else { p.color = if (i == 1) Thumb.mix(tint, 0xFFFFFFFF.toInt(), 0.35f) else 0xFFC3CCC8.toInt(); val m = rh * 0.3f; val x1 = r.left + r.width() * (if (i == 1) 0.72f else if (i == 0) 0.58f else 0.8f)
                r.set(r.left + rh * 0.35f, r.centerY() - m / 2, x1, r.centerY() + m / 2); cv.drawRoundRect(r, m / 2, m / 2, p) }
            if (i == 1) {   // ScreenGuide's ring
                val o = edge * 0.7f; r.set(left + edge * 2.4f - o, y - o, left + pw - edge * 2.4f + o, y + rh + o); p.style = Paint.Style.STROKE
                p.color = 0x55F7C15F; p.strokeWidth = maxOf(3.4f * d, rh * 0.3f).coerceAtMost(9 * d); cv.drawRoundRect(r, rh * 0.45f, rh * 0.45f, p)
                p.color = GuideLook.RING; p.strokeWidth = maxOf(1.8f * d, rh * 0.13f).coerceAtMost(4.5f * d); cv.drawRoundRect(r, rh * 0.45f, rh * 0.45f, p); p.style = Paint.Style.FILL
            }
        }
        cv.restore()
    }
}
