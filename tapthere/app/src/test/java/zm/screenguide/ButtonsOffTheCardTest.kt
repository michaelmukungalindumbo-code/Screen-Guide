package zm.screenguide

import org.junit.Assert.*
import org.junit.Test

// v0.169, GitHub's small phone (320 x 640): "Tap “Deny”." in Contacts permission. The row is as wide as the screen and in the middle, the
// card is above it, and nothing is free for the four side buttons: the card lay over "Repeat".
class ButtonsOffTheCardTest {
    private val card = 88..195; private val row = 322..400; private val h = 257
    private fun over(y: Int, r: IntRange) = y < r.last && y + h > r.first
    @Test fun neverUnderTheCard() {
        val y = StepNav.controlsPlace(150, h, 24, 616, null, row, card, 8); assertTrue("no place is free of both", over(y, card))
        val z = StepNav.offTheCard(y, 150, h, 24, 616, null, card, 8); assertFalse("$z", over(z, card)); assertTrue(z >= 24 && z + h <= 616)
    }
    @Test fun aFreePlaceStays() {
        assertEquals(300, StepNav.offTheCard(300, 150, h, 24, 616, null, card, 8)); assertEquals(150, StepNav.offTheCard(150, 150, h, 24, 616, null, null, 8))
        val low = 450..560; assertEquals(150, StepNav.offTheCard(150, 150, h, 24, 616, null, low, 8))   // the card is at the bottom: their usual place
    }
}
