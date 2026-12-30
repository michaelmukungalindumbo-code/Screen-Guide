package zm.screenguide

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View

// v0.167 (the owner, 26 Dec: "Textured skin"), v0.168 (glass): what the menus lie on.
// One small tile, drawn once and repeated by the phone's own drawing: nothing to download, no file, no work while scrolling.
// Faint on purpose: words are on plates over it, and the few that are not must stay easy to read in sunlight.
class Skin(kind: String, dark: Boolean, d: Float, private val radii: FloatArray) : Drawable() {
    private val base = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val over = Paint(Paint.ANTI_ALIAS_FLAG).apply { tile(kind, dark, d)?.let { shader = BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) } }
    private val path = Path()
    private val colors = if (dark) intArrayOf(0xFF0F2B30.toInt(), 0xFF0D1416.toInt(), 0xFF16130D.toInt()) else intArrayOf(0xFFCFE8D8.toInt(), 0xFFEEF2E4.toInt(), 0xFFF8EBD3.toInt())
    private val pane: Bitmap? = if (MenuLook.texture(kind) == "glass") glass(dark) else null
    override fun onBoundsChange(b: Rect) {
        // v0.168: the glass is worked out once, small, and stretched by the phone's own drawing: its colours change slowly, so it stays smooth
        if (pane != null) base.shader = BitmapShader(pane, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply { setScale(b.width() / pane.width.toFloat(), b.height() / pane.height.toFloat()); postTranslate(b.left.toFloat(), b.top.toFloat()) }) }
        else base.shader = LinearGradient(b.left.toFloat(), b.top.toFloat(), b.left + b.width() * 0.2f, b.bottom.toFloat(), colors, floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        path.reset(); path.addRoundRect(RectF(b), radii, Path.Direction.CW)
    }
    override fun draw(c: Canvas) { c.drawPath(path, base); if (over.shader != null) c.drawPath(path, over) }
    override fun setAlpha(a: Int) { base.alpha = a; over.alpha = a }
    override fun setColorFilter(f: ColorFilter?) { base.colorFilter = f; over.colorFilter = f }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        private var kept: Pair<String, Bitmap>? = null
        private val panes = arrayOfNulls<Bitmap>(2)
        private fun glass(dark: Boolean): Bitmap = panes[if (dark) 1 else 0] ?: run {
            val w = 72; val h = 158
            Bitmap.createBitmap(IntArray(w * h) { MenuLook.glass((it % w) / (w - 1f), (it / w) / (h - 1f), dark) }, w, h, Bitmap.Config.ARGB_8888).also { panes[if (dark) 1 else 0] = it }
        }
        private fun tile(kind: String, dark: Boolean, d: Float): Bitmap? {
            val k = MenuLook.texture(kind); if (k == "plain" || k == "glass") return null
            val key = "$k/$dark/$d"; kept?.let { if (it.first == key) return it.second }
            val size = when (k) { "print" -> 44; else -> 150 }
            val px = maxOf(8, Math.round(size * d))
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(b).apply { scale(px / size.toFloat(), px / size.toFloat()) }
            when (k) { "print" -> print(c, dark); else -> paper(c, dark, size.toFloat()) }
            kept = key to b
            return b
        }
        private fun pen(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = w; this.color = color }
        // Diamonds in diamonds, as on printed cloth
        private fun print(c: Canvas, dark: Boolean) {
            val g = if (dark) 0x2218C3DA else 0x1A145A3D; val o = if (dark) 0x1FF0A935 else 0x26C88228
            fun diamond(r: Float) = Path().apply { moveTo(22f, 22f - r); lineTo(22f + r, 22f); lineTo(22f, 22f + r); lineTo(22f - r, 22f); close() }
            c.drawPath(diamond(19f), pen(g, 2f)); c.drawPath(diamond(10f), pen(o, 2f).apply { style = Paint.Style.FILL }); c.drawCircle(22f, 22f, 2.6f, pen(g, 1f).apply { style = Paint.Style.FILL })
            val corner = pen(o, 2.5f)
            c.drawLine(0f, 7f, 7f, 0f, corner); c.drawLine(37f, 0f, 44f, 7f, corner); c.drawLine(44f, 37f, 37f, 44f, corner); c.drawLine(7f, 44f, 0f, 37f, corner)
        }
        // Many thin fibres, always the same ones. A fibre that runs over an edge comes back on the other side, so no seam shows.
        private fun paper(c: Canvas, dark: Boolean, size: Float) {
            val r = java.util.Random(4)
            repeat(420) {
                val x = r.nextFloat() * size; val y = r.nextFloat() * size; val l = 8f + r.nextFloat() * 26f; val t = (r.nextFloat() - 0.5f) * 5f
                val light = r.nextInt(3) == 0; val a = if (dark) 5 + r.nextInt(9) else if (light) 34 + r.nextInt(56) else 5 + r.nextInt(11)
                val p = pen((a shl 24) or (if (dark || light) 0xFFFFFF else 0x52452E), 0.5f + r.nextFloat() * 1.1f)
                for (dx in floatArrayOf(-size, 0f, size)) for (dy in floatArrayOf(-size, 0f, size)) c.drawLine(x + dx, y + dy, x + dx + l, y + dy + t, p)
            }
        }
    }
}

// On or off, as on the phone's own settings. Only a picture: the whole row is the button, and says "On" or "Off".
class SwitchMark(c: Context, private val on: Boolean, private val track: Int, private val knob: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
        p.color = track; cv.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
        p.color = knob; cv.drawCircle(if (on) w - r else r, r, r * 0.78f, p)
    }
}
