package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File

// v0.160: the new guide card (the owner chose it from pictures on 22 Dec). What it shows, and that every word on it is easy to read.
class GuideLookTest {
    @Test fun theBarsSayHowFar() {
        GuideLook.parts("Step 2 of 5", 5)!!.let { assertEquals(2f, it.full, 0f); assertEquals(5, it.of) }
        GuideLook.parts("Step 5 of 5", 5)!!.let { assertEquals(5f, it.full, 0f) }
        GuideLook.parts("Almost there", 5)!!.let { assertEquals(4.5f, it.full, 0f); assertEquals(5, it.of) }   // never full before the end
        assertNull(GuideLook.parts("Step 1", 0))                                  // no total: no bars
        assertNull(GuideLook.parts("Step 3: find \u201CHotspot\u201D", 5))
        assertNull(GuideLook.parts("Step 6 of 5", 5)); assertNull(GuideLook.parts("Step 3 of 20", 20))   // nothing false, nothing too fine to see
        assertNull(GuideLook.parts("Almost there", 0)); assertNull(GuideLook.parts(null, 5))
    }
    @Test fun theBarsFitBetweenTheArrows() {
        assertEquals(34f, GuideLook.barWidth(4, 220f), 0f)
        for (n in 2..12) for (room in listOf(140f, 200f, 230f)) {
            val w = GuideLook.barWidth(n, room)
            assertTrue("$n in $room: $w", w >= 6f && w * n + 5f * (n - 1) <= room + 0.01f)
        }
    }
    @Test fun shortWordsAreLarger() {
        assertEquals(22f, GuideLook.wordsSize(20f, "Tap \u201CWi-Fi\u201D."), 0f)
        assertEquals(20f, GuideLook.wordsSize(20f, "Tap the video you want, or tap + if it is not here."), 0f)
        assertEquals(24f, GuideLook.wordsSize(24f, "Tap \u201CWi-Fi\u201D."), 0f)   // extra large text: as they set it
    }

    private fun lum(c: Int): Double {
        fun f(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255)
    }
    private fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    // What the card really looks like over the app behind it, if it were not solid
    private fun over(paper: Int, behind: Int): Int {
        val a = (paper ushr 24) / 255.0
        fun m(s: Int): Int = ((paper shr s and 255) * a + (behind shr s and 255) * (1 - a)).toInt()
        return (m(16) shl 16) or (m(8) shl 8) or m(0)
    }
    @Test fun everythingIsEasyToRead() {
        for (behind in listOf(0x000000, 0xFFFFFF, 0x0F0F0F)) {
            val card = over(GuideLook.PAPER, behind)
            for (c in listOf(GuideLook.INK, GuideLook.GREEN, GuideLook.RUST)) assertTrue("%06X".format(c and 0xFFFFFF), contrast(c, card) >= 7.0)
        }
        assertEquals("solid, or there is no shadow", 0xFF, GuideLook.PAPER ushr 24)
        assertEquals("its edge too", 0xFF, GuideLook.LINE ushr 24)
        assertTrue(contrast(GuideLook.GREEN, GuideLook.LIT) >= 4.5)       // Help, lit after a quiet while
        assertTrue(contrast(GuideLook.RING, 0x0F0F0F) >= 3.0)             // the ring on a dark app; on a white one its halo and arrow help
    }

    @Test fun theServiceUsesIt() {
        val g = File("src/main/java/zm/screenguide/GuideService.kt").readText()
        assertTrue(g.contains("GuideLook.Card(box, prev, next)")); assertTrue(g.contains("GuideLook.side(this)"))
        assertTrue(g.contains("private val ARROW = GuideLook.ARROW.toInt()"))   // the ring is laid out and drawn with the same number
        assertFalse(g.contains("0xF5F2F2F2")); assertFalse(g.contains("0xF0F7F5F0"))   // one look for every card over an app
    }
}
