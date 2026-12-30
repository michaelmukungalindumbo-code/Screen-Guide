package zm.screenguide

// v0.159 (the owner's phone, 23 Dec 13:56): YouTube's "Add details" page shares no words, so the helper looks at a picture. The
// picture was taken while the page was still loading (a dark page with a small spinner), so the step was "Wait a moment, the
// Add details page is still loading." for 10 seconds after it had loaded. The phone can see that by itself, before asking: a
// page still loading is almost all one colour (99.6 to 100 of 100 dots in his recordings; a loaded one 21 to 89).
// Nothing leaves the phone for this look, and nothing is kept.
object Flat {
    const val SHARE = 985                    // of 1000 dots
    const val LOOKS = 6                      // then the helper is asked anyway (a page can really be this empty)
    const val AGAIN_MS = 1100L               // Android allows one picture a second
    // px: the screen, one dot per dp. skip: our own card and buttons (left, top, right, bottom), left out of the count.
    fun loading(px: IntArray, w: Int, h: Int, skip: List<IntArray>): Boolean {
        if (w < 40 || h < 40 || px.size < w * h) return false
        val count = IntArray(4096); var n = 0
        for (y in h * 12 / 100 until h * 96 / 100 step 2) for (x in 0 until w step 2) {   // not the status bar, the title or the bottom edge
            if (skip.any { x >= it[0] && x < it[2] && y >= it[1] && y < it[3] }) continue
            val c = px[y * w + x]
            count[(c shr 20 and 15 shl 8) or (c shr 12 and 15 shl 4) or (c shr 4 and 15)]++; n++
        }
        return n >= 2000 && count.max() * 1000L >= n * SHARE.toLong()
    }
}
