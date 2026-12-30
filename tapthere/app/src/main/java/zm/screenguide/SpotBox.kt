package zm.screenguide

import kotlin.math.abs

// v0.157 (the owner's phone, 23 Dec, YouTube's "Add details" page): on a page that shares no words, the helper finds the
// button in a picture of the screen and gives only its middle. The ring was a small square in the middle of the wide
// "Upload Short" button. Here the button's own edges are looked for in that same picture, on the phone: from the spot, as far
// as the button's colour goes. Only a clear button counts: 24 to 80 high, at least 40 wide, with the spot near its middle.
// Anything else (a plain page, a row with no edges, a photo) gives null: the square, as before.
// The picture is one dot per dp (w x h); px gives a dot's colour. Nothing is kept or sent.
object SpotBox {
    private fun near(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) <= 22 &&
        abs((a shr 8 and 255) - (b shr 8 and 255)) <= 22 && abs((a and 255) - (b and 255)) <= 22

    fun find(px: IntArray, w: Int, h: Int, cx: Int, cy: Int): IntArray? {   // left, top, right, bottom
        if (w < 40 || h < 40 || px.size < w * h || cx !in 0 until w || cy !in 0 until h) return null
        // The colour most of the dots around the spot have (the button's, not its letters')
        val count = HashMap<Int, Int>(); val sum = HashMap<Int, IntArray>()
        for (y in maxOf(0, cy - 10)..minOf(h - 1, cy + 10)) for (x in maxOf(0, cx - 16)..minOf(w - 1, cx + 16)) {
            val c = px[y * w + x]; val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            val k = (r shr 4 shl 8) or (g shr 4 shl 4) or (b shr 4)
            count[k] = (count[k] ?: 0) + 1
            sum.getOrPut(k) { IntArray(3) }.let { it[0] += r; it[1] += g; it[2] += b }
        }
        val k = count.maxByOrNull { it.value }?.key ?: return null
        val n = count.getValue(k); val s = sum.getValue(k)
        val base = (s[0] / n shl 16) or (s[1] / n shl 8) or (s[2] / n)
        fun row(y: Int, l: Int, r: Int): Int { var ok = 0; for (x in l..r) if (near(px[y * w + x], base)) ok++; return ok * 100 / (r - l + 1) }
        fun col(x: Int, t: Int, b: Int): Int { var ok = 0; for (y in t..b) if (near(px[y * w + x], base)) ok++; return ok * 100 / (b - t + 1) }
        // Up and down while a row is mostly the button's colour; its letters may break it for as much as `gap` rows
        fun tall(l: Int, r: Int, gap: Int): Pair<Int, Int> {
            val ends = IntArray(2)
            for ((i, step) in intArrayOf(-1, 1).withIndex()) {
                var y = cy; var last = cy; var miss = 0
                while (y + step in 0 until h && miss <= gap && abs(y - cy) <= 60) { y += step; if (row(y, l, r) >= 60) { last = y; miss = 0 } else miss++ }
                ends[i] = last
            }
            return ends[0] to ends[1]
        }
        var (t, b) = tall(maxOf(0, cx - 16), minOf(w - 1, cx + 16), 14)
        if (b - t !in 18..80) return null
        val sides = IntArray(2)
        for ((i, step) in intArrayOf(-1, 1).withIndex()) {
            var x = cx; var last = cx; var miss = 0
            while (x + step in 0 until w && miss <= 4) { x += step; if (col(x, t + 3, b - 3) >= 45) { last = x; miss = 0 } else miss++ }
            sides[i] = last
        }
        val (l, r) = sides[0] to sides[1]
        if (r - l < 40) return null
        tall(l, r, if (row(cy, l, r) >= 60) 3 else 14).let { t = it.first; b = it.second }
        val wide = r - l + 1; val high = b - t + 1
        if (high !in 24..80) return null
        if (abs(cx - (l + r) / 2) * 100 > wide * 22 || abs(cy - (t + b) / 2) * 100 > high * 35) return null   // the spot is the button's middle
        return intArrayOf(l, t, r + 1, b + 1)
    }
}
