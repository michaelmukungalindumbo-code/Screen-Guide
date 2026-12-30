package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.161 (the owner's Infinix, 23 Dec, v0.160, 720 x 1600, density 2, the keyboard's top at 1013): in the app search the card
// lay over Help, Change and Stop; after he tapped "Photos" the ring flew to "Phone" and back; and a ring on a spot in a
// picture stayed 10 seconds on an arrow that had become a menu.
class KeyboardRoomTest {
    private val kb = 1013; private val col = 564..708                                   // the side buttons, 144 wide, 520 high
    private fun ringPart(l: Int, t: Int, r: Int, b: Int) = StepNav.ringInWay(col, l, t, r, b, 26, 118, 48, true)

    @Test fun cardButtonsAndRingFit() {
        val before = StepNav.controlsPlace(610, 520, 48, 1552, kb, 69..325, 737..913, 16)
        assertTrue("the fault: over the card", before < 913 && before + 520 > 737)
        val search = ringPart(40, 95, 608, 181)!!                                         // the search box: its arrow is far from the buttons
        assertEquals(69..207, search)
        val card = (kb - 20 - 176)..(kb - 20)                                             // now 10 dp above the keys
        assertFalse(StepNav.cardBeside(search.last, kb, 176, 20, 520, 16))
        val y = StepNav.controlsPlace(610, 520, 48, 1552, kb, search, card, 16)
        assertTrue("$y", y >= search.last && y + 520 <= card.first)
        assertNull(ringPart(350, 190, 500, 420))                                          // an icon in the third column: not in their column
        assertEquals((400 - 26)..(500 + 26 + 118), ringPart(600, 400, 700, 500))          // its arrow is under them: that too
        assertEquals((1400 - 26 - 118)..(1500 + 26), StepNav.ringInWay(col, 600, 1400, 700, 1500, 26, 118, 48, false))
    }

    @Test fun noRoomGoesBeside() {
        assertTrue(StepNav.cardBeside(207, kb, 260, 20, 520, 16))                         // three lines of words
        assertTrue(StepNav.cardBeside(207, kb, 176, 106, 520, 16))                        // the test strip is under it too
        assertTrue(StepNav.cardBeside(160, 700, 176, 20, 400, 16))                        // a small phone
        // Beside each other: the buttons keep off the ring and the keys, and the card is not counted
        val y = StepNav.controlsPlace(610, 520, 48, 1552, kb, 69..207, null, 16)
        assertTrue("$y", y >= 207 && y + 520 <= kb)
    }

    @Test fun oneOddLookDoesNotMoveTheRing() {
        assertTrue(StepNav.strayMove(-320, -100, 24))                                     // Photos to Phone
        assertFalse(StepNav.strayMove(0, -300, 24)); assertFalse(StepNav.strayMove(4, 180, 24))   // a list being scrolled
        assertFalse(StepNav.strayMove(-320, 0, 24)); assertFalse(StepNav.strayMove(10, 10, 24))
    }

    @Test fun theSpotIsLookedAtAgain() {
        val list = setOf("Word of the day", "History", "Bookmarks", "Index of words", "Random word")
        assertTrue(StepNav.spotChanged(list + "Enter the word to search for", list + "English" + "Search", true, false))   // the report
        assertTrue(StepNav.spotChanged(list + "Enter the word to search for", list + "English", false, false))
        assertTrue(StepNav.spotChanged(list, list, true, false)); assertFalse(StepNav.spotChanged(list, list, true, true))
        assertFalse(StepNav.spotChanged(list + "0:14", list + "0:15", false, false))       // a video's time
        assertFalse(StepNav.spotChanged(list, list + "Notes", false, false))              // more of the same page came
        assertFalse(StepNav.spotChanged(emptySet(), emptySet(), false, false))
    }

    // The names of all the apps are read off the drawing thread, before a guide needs them
    @Test fun theAppsAreReadBeforeTheyAreNeeded() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue(g.substringAfter("override fun onServiceConnected() {").substringBefore("wm = getSystemService").contains("Guides.warmApps("))
        assertFalse(g.contains("Guides.installedNames(")); assertFalse(g.contains("Guides.launcherApps("))
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        val settle = g.substringAfter("private fun controlsOffCard(").substringBefore("private fun cardOnTop()")
        assertTrue(settle.contains("if (ring != null) moveControls(Rect(lastTarget)) else buttonsOffCard(b)"))
        assertTrue(settle.indexOf("placeCard(lp, false, b.height)") in 1 until settle.indexOf("moveControls("))
        val track = g.substringAfter("private val trackRun = object").substringBefore("// Keep each instruction short.")
        assertTrue(track.contains("if (!r.isEmpty) follow(r)") && track.contains("imeNow() != imeTop"))
        assertTrue(g.substringAfter("private fun schedule(").substringBefore("private val refreshRun").contains("&& !own && !keys"))
    }
}
