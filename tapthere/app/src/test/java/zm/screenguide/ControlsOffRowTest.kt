package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.150 (the owner's Infinix, 14 Dec, "Which app is using up my data?", 720 x 1600): Repeat, Help, Change and Stop lay
// over the start of the ringed row, "SIM & Network Settings" and then "Data Usage", where the row's words are. A row as
// wide as the screen is covered on either side: the buttons go right (its words start on the left), and up or down off
// the ring, its arrow and the step's card when there is room.
class ControlsOffRowTest {
    private val sw = 720

    @Test fun aWholeRowGetsTheButtonsOnTheRight() {
        assertTrue(StepNav.controlsEnd(24, 720, sw, null))           // the report: was the left, over "SIM & …"
        assertTrue(StepNav.controlsEnd(24, 720, sw, false))          // even where the person had put them on the left
        assertFalse(StepNav.controlsEnd(560, 660, sw, null))         // an icon on the right: the left, as before
        assertTrue(StepNav.controlsEnd(60, 160, sw, null))           // an icon on the left: the right, as before
        assertFalse(StepNav.controlsEnd(60, 160, sw, false))         // the person's side, as before
    }

    @Test fun offTheRingAndTheCardWhenThereIsRoom() {
        val card = 60..500                                            // the step's card at the top
        // "SIM & Network Settings": the buttons (620 to 1120) lay on the ring and its arrow (744 to 1004)
        val ring = (770 - 26)..(860 + 26 + 118)
        assertEquals(1020, StepNav.controlsY(620, 500, 48, 1552, listOf(card, ring), 16))   // below it: above is the card
        assertEquals(228, StepNav.controlsY(620, 500, 48, 1552, listOf(ring), 16))          // no card: the nearer place
        // nothing in the way: where they were
        assertEquals(620, StepNav.controlsY(620, 500, 48, 1552, listOf(card, (1200..1300)), 16))
        // no room anywhere ("Data Usage", low on the screen): where they were (on the right, away from the words)
        assertEquals(620, StepNav.controlsY(620, 500, 48, 1552, listOf(card, (1010 - 26)..(1100 + 26 + 118)), 16))
    }

    @Test fun theTipWhileLooking() {
        // "Tip: tap inside the ring" showed while ScreenGuide was still looking, with no ring on the screen
        assertTrue(Waiting.TIPS.none { it.startsWith("Tip: tap inside the ring") })
        assertTrue(Waiting.TIPS.contains("Tip: when you see a ring, tap inside it. The ring shows what to tap."))
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        val mc = g.substringAfter("private fun moveControls(r: Rect) {").substringBefore("private fun movePill(")
        assertTrue(mc.contains("StepNav.controlsEnd(r.left, r.right, sw, if (pillManual) sp.getString(\"pill_side\", \"end\") != \"start\" else null)"))
        assertTrue(mc.contains("val y = StepNav.controlsPlace(home, ph, dp(24), sh - dp(24), imeTop, ringPart, card, dp(8))"))
        assertTrue(mc.contains("lp.y = y"))
        val show = g.substringAfter("private fun show(r: Rect) {").substringBefore("ringAt = Rect(r)")
        assertTrue(show.contains("moveControls(r)"))
    }
}
