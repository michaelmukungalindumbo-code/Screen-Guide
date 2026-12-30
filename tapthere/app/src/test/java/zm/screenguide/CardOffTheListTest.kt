package zm.screenguide

import java.io.File
import org.junit.Assert.*
import org.junit.Test

// v0.165, the owner's Infinix, 24 Dec (v0.164), deleting a WhatsApp group: the ring for WhatsApp's icon stayed two seconds after
// WhatsApp opened; "Tap the group you want" lay on his group, the first row; he pressed and held it, and nothing noticed; "Scroll
// down to find Exit group" went on with "Leave group" on the screen, under the card, until he dragged the card away.
class CardOffTheListTest {
    private fun src(f: String) = File("src/main/java/zm/screenguide/$f").readText()

    @Test fun theCardLeavesTheListFree() {
        assertEquals(false, StepNav.listEdge("Tap the group you want to delete.", false))               // his group is the first row: the card goes to the bottom
        assertEquals(true, StepNav.listEdge("Tap the group you want to delete.", true))                 // at the end the last rows cannot go higher
        assertEquals(false, StepNav.listEdge("Scroll down to find \u201CLeave group\u201D.", false))
        assertEquals(true, StepNav.listEdge("Scroll down to find \u201CLeave group\u201D.", true))
        for (s in listOf("Tap \u201CNext\u201D.", "Tap the video you want.", "Choose the photos you want.", "One moment. This page is still loading.", "Looking\u2026")) assertNull(s, StepNav.listEdge(s, true))
    }

    @Test fun aTapTakesTheRingAway() {
        assertTrue(StepNav.tapHides(true, false, 10_000, 9_000, 0))
        assertFalse(StepNav.tapHides(false, false, 10_000, 9_000, 0))                                   // no ring
        assertFalse(StepNav.tapHides(true, true, 10_000, 9_000, 0))                                     // a key of the keyboard
        assertFalse(StepNav.tapHides(true, false, 10_000, 10_150, 0))                                   // a scroll
        assertFalse(StepNav.tapHides(true, false, 10_000, 9_000, 10_002)); assertFalse(StepNav.tapHides(true, false, 10_000, 9_000, 9_990))   // our own Repeat or Help
        assertTrue(StepNav.OPEN_HIDE_MS > 2300)                                                         // his phone took 2.3 seconds to say WhatsApp was open
    }

    @Test fun pressedAndHeld() {
        val list = setOf("WhatsApp", "Camera", "More options", "All", "Unread", "Favorites", "Groups", "Chats", "Updates", "Communities", "Calls", "New chat")
        val held = list - "WhatsApp" - "Camera" + setOf("1", "Pin chat", "Delete chat", "Mute notifications", "Archive chat")
        assertTrue(StepNav.stillChoosing("Tap the group you want to delete.", list, held))               // why it stayed: the list is still there
        assertTrue(StepNav.ticked(list, held))
        assertFalse(StepNav.ticked(list, list + setOf("Job 1", "Delete chat")))                         // one such word alone can be anything
        assertFalse(StepNav.ticked(list, list + setOf("Copy of the letter to all parents and teachers", "Moved to Friday", "Pinned")))   // names of chats and files
        assertFalse(StepNav.ticked(held, held))                                                        // asked about already
    }

    @Test fun twoNamesForOneThing() {
        assertEquals(listOf("Exit group", "leave group"), StepNav.alsoCalled("Exit group"))
        assertTrue("about phone" in StepNav.alsoCalled("My Phone") && "bin" in StepNav.alsoCalled("Trash"))
        assertEquals(listOf("Storage"), StepNav.alsoCalled("Storage"))
    }

    @Test fun theFingerKeepsOffADraggedCard() {
        // his phone: 1600 high; the finger's box 544; the card 420 high
        assertEquals(140, StepNav.swipeClear(140, 200, 620, 16, 544, 1600, 48))                         // dragged to the top: its usual place
        assertEquals(1600 - 1100 + 16, StepNav.swipeClear(140, 1100, 1520, 16, 544, 1600, 48))          // at the bottom: above it
        assertNull(StepNav.swipeClear(140, 560, 1150, 16, 544, 1600, 48))                               // in the middle: no room
        for (top in 48..1150 step 50) StepNav.swipeClear(140, top, top + 420, 16, 544, 1600, 48)?.let { y ->
            assertTrue("card at $top", 1600 - y <= top || 1600 - y - 544 >= top + 420) }
    }

    @Test fun theWiring() {
        val g = src("GuideService.kt")
        assertTrue(File("src/main/res/xml/accessibility_config.xml").readText().contains("typeViewLongClicked"))
        assertTrue(g.contains("WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH") && g.contains("box.onOutside = { touchedOutside() }"))
        assertTrue(g.contains("if (tapOpening && ringRest > 0L) return true"))
        assertTrue(g.contains("StepNav.alsoCalled(r.lookFor!!)"))
        assertTrue(g.contains("!StepNav.ticked(Guides.aiLabels, now) && (StepNav.stillChoosing("))
        assertTrue(g.contains("nextNote = \"They pressed and held something.\""))                        // the server knows these words (_group_road)
    }
}
