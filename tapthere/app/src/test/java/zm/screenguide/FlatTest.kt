package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File

// v0.159, the owner's Infinix, 23 Dec 13:56: on YouTube's "Add details" page (no words) the helper was sent a picture of the
// spinner, and "Wait a moment, the Add details page is still loading." stayed for 10 seconds after the page had loaded.
class FlatTest {
    private val w = 360; private val h = 800
    private fun page(bg: Int = 0x0F0F0F) = IntArray(w * h) { bg }
    private fun box(p: IntArray, l: Int, t: Int, r: Int, b: Int, c: Int) = p.also { for (y in t until b) for (x in l until r) it[y * w + x] = c }
    private fun spinner() = page().also { p -> for (y in 420 until 460) for (x in 160 until 200) { val d = (x - 180) * (x - 180) + (y - 440) * (y - 440); if (d in 260..400) p[y * w + x] = 0x3EA6FF } }

    @Test fun aSpinnerIsStillLoading() {
        assertTrue(Flat.loading(spinner(), w, h, emptyList()))
        assertTrue("its title does not count", Flat.loading(box(spinner(), 60, 50, 180, 75, 0xFFFFFF), w, h, emptyList()))
        assertTrue("a white page too", Flat.loading(page(0xFFFFFF), w, h, emptyList()))
    }
    @Test fun ourOwnCardAndButtonsDoNotCount() {
        val p = box(box(spinner(), 18, 650, 342, 710, 0xF6F4EE), 283, 300, 353, 560, 0xE9E7E0)
        assertFalse(Flat.loading(p, w, h, emptyList()))
        assertTrue(Flat.loading(p, w, h, listOf(intArrayOf(12, 644, 348, 717), intArrayOf(277, 294, 360, 567))))
    }
    @Test fun aLoadedPageIsNot() {
        val details = page().also { p ->
            box(p, 15, 100, 95, 230, 0xE8E0D0); box(p, 15, 460, 345, 508, 0x2D2D2D)                    // its picture, Show more
            for (line in listOf(120, 290, 312, 360, 385, 425, 540, 560, 580, 600)) for (x in 20 until 300) if (x % 4 < 2) for (y in line until line + 10) p[y * w + x] = 0xDDDDDD
        }
        assertFalse(Flat.loading(details, w, h, emptyList()))
        assertFalse("one wide button is enough", Flat.loading(box(page(), 14, 700, 346, 748, 0xF4F4F4), w, h, emptyList()))
    }
    @Test fun notSureMeansNotLoading() {
        assertFalse(Flat.loading(IntArray(5), w, h, emptyList()))
        assertFalse("nothing left to look at", Flat.loading(page(), w, h, listOf(intArrayOf(0, 0, w, h))))
        assertTrue(Flat.LOOKS * Flat.AGAIN_MS <= 8000)   // a page that is really this empty: the helper is asked soon anyway
    }

    private val acts = Regex("\\b(tap|press|swipe|scroll|choose|select|type|open|go)\\b", RegexOption.IGNORE_CASE)
    @Test fun neverEndsInTheMiddleOfAnAction() {
        assertEquals("Tap \"Exit editor\" to leave the video editor.",
            StepNav.shorten("Tap \"Exit editor\" to leave the video editor and go to the gallery to choose another video.", acts))   // was "... and go."
        assertEquals("This subscription is already cancelled, so tap the arrow to go back.",
            StepNav.shorten("This subscription is already cancelled, so tap the arrow to go back to your subscriptions list.", acts))
    }
    @Test fun allOfItIsUsed() {
        val g = File("src/main/java/zm/screenguide/GuideService.kt").readText()
        assertTrue(g.contains("if (labels.isEmpty() && wantShot && !stuck && flatLooks < Flat.LOOKS)"))
        assertTrue(g.contains("flat = Flat.loading(px, w, h, ours)"))
        assertTrue(g.contains("if (label != null) waitLabel(\"Looking\\u2026\", false)"))
    }
}
