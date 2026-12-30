package zm.screenguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View

// v0.153: the soft light behind ScreenGuide's glass cards (My progress, home and chat): three round glows, cheap to draw on
// any phone. Not a real blur, which needs Android 12. GlassTest: the words stay easy to read on the strongest part of each.
class GlowView(c: Context, val dark: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glows: List<Triple<Float, Float, RadialGradient>> = emptyList()
    private var r = 0f
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        r = maxOf(1f, maxOf(w, h) * 0.42f)
        val at = listOf(0.05f to 0.12f, 1.0f to 0.45f, 0.15f to 0.9f)
        glows = colors(dark).mapIndexed { i, col ->
            val x = w * at[i].first; val y = h * at[i].second
            Triple(x, y, RadialGradient(x, y, r, col, col and 0xFFFFFF, Shader.TileMode.CLAMP))
        }
    }
    override fun onDraw(cv: Canvas) { glows.forEach { (x, y, s) -> p.shader = s; cv.drawCircle(x, y, r, p) } }

    companion object {
        fun colors(dark: Boolean): List<Int> =
            if (dark) listOf(0x66125B4A, 0x40604A1C, 0x55115A6B) else listOf(0xCC93CFAC.toInt(), 0xB3F2D49B.toInt(), 0xB38CC9A8.toInt())
    }
}
