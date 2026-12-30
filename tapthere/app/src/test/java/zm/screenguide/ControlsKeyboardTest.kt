package zm.screenguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.154 (the owner's Infinix, 23 Dec, "How do I cancel a payment subscription for an app", 720 x 1600): the keyboard opened
// in the app search and the side buttons lay over P, L, M, backspace and the search key. "Change" got pressed instead.
class ControlsKeyboardTest {
    private val ring = 60..240            // the search box, its ring and arrow
    private val card = 740..890
    private fun at(y0: Int = 610, h: Int = 516, kb: Int?, ring: IntRange? = null, card: IntRange? = null) =
        StepNav.controlsPlace(y0, h, 48, 1552, kb, ring, card, 16)

    @Test fun neverOnTheKeys() {
        val y = at(kb = 1032, ring = ring)
        assertTrue("$y", y >= 240 && y + 516 <= 1032)                        // the report: above the keys, off the ring
        assertTrue(at(kb = 1032, ring = ring, card = card) + 516 <= 1032)     // no room beside the card too: still off the keys
        assertTrue(at(kb = 1032) + 516 <= 1032)
        assertEquals(48, at(kb = 400))                                        // almost no room (sideways): the top
        assertEquals(300, at(y0 = 300, kb = 1032))                            // not in the way: they stay
    }

    @Test fun keyboardClosedAsBefore() {
        for (c in listOf(null, card)) assertEquals(StepNav.controlsY(610, 516, 48, 1552, listOfNotNull(ring, c), 16), at(kb = null, ring = ring, card = c))
    }
}
