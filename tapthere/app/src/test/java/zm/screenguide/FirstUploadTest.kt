package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File

// v0.157, the owner's Infinix, 23 Dec 02:28 (#147, #148, #149): the first YouTube upload that went all the way. On the way:
// "Tap Next" stayed on the "Add details" page (which has no Next and shares no words) until he pressed Help; a sentence was
// cut in half; the waiting card lay over Change and Stop; the test strip lay over "Upload Short"; and that button's ring was
// a small square in its middle.
class FirstUploadTest {
    private fun src(f: String) = File("src/main/java/zm/screenguide/$f").readText()
    private val editor = setOf("Edit", "Next", "Add sound", "Filters", "Text", "Effects", "Swipe up to edit")
    private val acts = Regex("\\b(tap|press|swipe|scroll|choose|select|type|open|go)\\b", RegexOption.IGNORE_CASE)

    @Test fun anAnswerForThePageBefore() {
        assertTrue(StepNav.lateAnswer("Next", editor, emptySet()))                                    // the report: a page with no words
        assertTrue(StepNav.lateAnswer("Next", editor, setOf("Add details", "Visibility", "Show more")))
        assertFalse(StepNav.lateAnswer("Next", editor, setOf("Edit", "Next")))                        // still here
        assertFalse(StepNav.lateAnswer("Upload", editor, setOf("Edit")))                              // never was: as before
        assertFalse(StepNav.lateAnswer("", editor, emptySet()))
    }
    @Test fun wordsAfterAPageWithout() {
        assertTrue(StepNav.wordsCame(emptySet(), setOf("Home", "Create", "You")))
        assertFalse(StepNav.wordsCame(emptySet(), setOf("Back")))
        assertFalse(StepNav.wordsCame(setOf("Home"), setOf("Home", "Create", "You")))
        assertTrue("a page has no words for a moment while it opens", StepNav.BLANK_MS in 1000L..3000L)
    }

    @Test fun sentencesAreNeverCutInHalf() {
        assertEquals("Tap \"Close\" to close this menu and go back to the plus button.",
            StepNav.shorten("Tap \"Close\" to close this menu and go back to the plus button.", acts))      // was "… to the plus"
        assertEquals("This subscription is already cancelled, so tap the arrow to go back.",
            StepNav.shorten("This subscription is already cancelled, so tap the arrow to go back to your subscriptions list.", acts))
        assertEquals("Tap \u201CNext\u201D.", StepNav.shorten("Tap \u201CNext\u201D.", acts))
        val long = StepNav.shorten("Tap the \u201CPrivacy and safety and security settings\u201D row near the bottom of this long page and then wait for it.", acts)
        assertTrue(long, long.contains("security settings\u201D") && long.split(" ").size <= 12)       // never inside a button's name
        // no good place to end: as before
        assertEquals(12, StepNav.shorten((1..20).joinToString(" ") { "tap$it" }, acts).split(" ").size)
    }

    @Test fun waiting() {
        assertTrue(StepNav.waitSay("One moment. Your videos are still loading."))
        assertTrue(StepNav.waitSay("The page is loading. Wait a moment, then tap Next if it appears."))
        assertFalse(StepNav.waitSay("Tap the video you want, then tap Done."))
        assertTrue(StepNav.samePageNote("They waited. Look at the screen again."))   // the card stays while it looks
    }

    @Test fun theSideButtonsKeepOffTheCard() {
        val h = 520; val max = 1552
        assertNull(StepNav.offCard(610, h, 48, max, null, 1250..1420, 16))                // the usual card: they stay
        val y = StepNav.offCard(610, h, 48, max, null, 1010..1420, 16)!!                  // the tall waiting card
        assertTrue("$y", y + h <= 1010 - 16 && y >= 48)
        assertNull(StepNav.offCard(610, h, 48, max, null, 150..350, 16))                  // a card at the top
    }

    // ---- the ring goes round the whole button ----
    private val w = 360; private val hh = 800
    private fun page(bg: Int = 0x101010, draw: (IntArray) -> Unit = {}) = IntArray(w * hh) { bg }.also(draw)
    private fun box(p: IntArray, l: Int, t: Int, r: Int, b: Int, c: Int) { for (y in t until b) for (x in l until r) p[y * w + x] = c }
    private fun letters(p: IntArray, l: Int, r: Int, cy: Int, c: Int) { for (x in l until r) if (x % 5 < 2) for (y in cy - 6..cy + 6) p[y * w + x] = c }
    @Test fun uploadShort() {
        val p = page { box(it, 14, 748, 346, 788, 0xF4F4F4); letters(it, 125, 235, 768, 0x101010) }
        assertArrayEquals(intArrayOf(14, 748, 346, 788), SpotBox.find(p, w, hh, 180, 768))
        assertNotNull(SpotBox.find(p, w, hh, 150, 762))                                   // not exactly the middle
        assertNull(SpotBox.find(p, w, hh, 40, 768))                                       // far from the middle: not sure
    }
    @Test fun aGreenPillBesideOthers() {
        val p = page(0x333434) { box(it, 245, 703, 331, 745, 0x82D694); letters(it, 268, 308, 724, 0x0B3A1C) }
        assertArrayEquals(intArrayOf(245, 703, 331, 745), SpotBox.find(p, w, hh, 288, 724))
    }
    @Test fun notAButton() {
        assertNull(SpotBox.find(page(), w, hh, 180, 400))                                                 // a plain page
        assertNull(SpotBox.find(page { letters(it, 60, 200, 400, 0xEEEEEE) }, w, hh, 130, 400))           // a row with no edges
        assertNull(SpotBox.find(page { box(it, 170, 390, 190, 410, 0xFFFFFF) }, w, hh, 180, 400))         // too small
        assertNull(SpotBox.find(page { box(it, 0, 200, 360, 700, 0x445566) }, w, hh, 180, 450))           // a picture
        assertNull(SpotBox.find(IntArray(10), w, hh, 180, 450)); assertNull(SpotBox.find(page(), w, hh, -1, 900))
    }
    @Test fun atTheEdges() { SpotBox.find(page { box(it, 0, 770, 360, 800, 0xFFFFFF) }, w, hh, 180, 799); SpotBox.find(page(), w, hh, 0, 0) }

    @Test fun allOfItIsUsed() {
        val g = src("GuideService.kt")
        assertTrue(g.contains("StepNav.lateAnswer(st.match.firstOrNull() ?: \"\", Guides.aiLabels, now))"))
        assertTrue(g.contains("val same = !reask && !other && pkg == Guides.aiPkg"))
        assertTrue(g.contains("return StepNav.shorten(act, actionWords)"))
        assertTrue(g.contains("labelBox?.let { b -> b.post { controlsOffCard(b) } }"))
        assertTrue(g.contains("SpotBox.find(it, spotW, spotH"))
        assertTrue(g.contains("ring.centerY() > h / 2 else cardOnTop() ?: true"))
    }
}
