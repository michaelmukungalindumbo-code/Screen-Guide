package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File

// v0.156, the owner's Infinix, 23 Dec (v0.153), "How to upload content on YouTube". The guide's steps were right, but:
// the ring for YouTube's icon stayed over a video for 2 seconds; the card went top, bottom, top, bottom, top; after
// "Looking…" the last page's step came back before the new one; every scroll in the photo picker asked the helper again;
// and YouTube's icon was only a thin slice at the end of the app list.
class SteadyCardTest {
    private fun src(f: String) = File("src/main/java/zm/screenguide/$f").readText()

    // ---- choosing in the photo picker ----
    private fun picker(from: Int, count: String = "10") = setOf("Photos", "Collections", "Preview", "Done", count, "Drag handle") +
        (from until from + 12).map { if (it % 3 == 0) "Video taken on Dec ${it % 28 + 1}, 2026 1:0${it % 10}:11 AM" else "Photo taken on Dec ${it % 28 + 1}, 2026 9:1${it % 10}:40 PM" }
    private val gallery = setOf("Close", "Upload from gallery", "Videos", "Settings", "Select more media", "Video", "Short", "Live", "0:45", "1:26", "0:07", "0:04", "0:21")

    @Test fun aScrolledPickerIsTheSameStep() {
        val say = "Tap the video you want, then tap Done."
        assertFalse(StepNav.sameWords(picker(0), picker(40)))          // the old rule: a new screen, so ask again
        assertTrue(StepNav.stillChoosing(say, picker(0), picker(40)))
        assertTrue(StepNav.stillChoosing("Tap the video you want.", picker(0), picker(40) + "December"))
        assertTrue(StepNav.stillChoosing(say, picker(0), picker(40, "11")))   // ticked one: still this page...
        assertTrue(StepNav.countChanged(picker(0), picker(40, "11")))         // ...and Done gets the ring at once
        assertEquals("Done", StepNav.chosenNext(say, picker(40, "11").toList()))
    }
    @Test fun anotherPageIsANewStep() {
        val say = "Tap the video you want, or tap + if it is not here."
        assertFalse(StepNav.stillChoosing(say, gallery, setOf("Back", "Next", "Trim", "Sound", "Text", "Close", "0:45")))
        assertFalse(StepNav.stillChoosing(say, gallery, picker(0)))
        assertTrue(StepNav.stillChoosing(say, gallery, gallery - setOf("0:45", "1:26", "0:07") + setOf("2:10", "3:31")))
        // not a step to choose something of theirs: as before
        assertFalse(StepNav.stillChoosing("Scroll down to find Storage.", picker(0), picker(40)))
        assertFalse(StepNav.stillChoosing("Tap the video you want.", emptySet(), picker(0)))
    }

    // ---- the card stays put ----
    @Test fun lookingNeverMovesTheCard() {
        for (was in listOf(true, false)) for (a in 0..6) for (b in 0..6)
            assertEquals(was, StepNav.cardTop(!was, a, b, was, waiting = true, sameWords = false))
    }
    @Test fun theSameWordsStayUnlessTheyCoverFarMore() {
        assertTrue(StepNav.cardTop(false, 3, 1, true, waiting = false, sameWords = true))    // jumped to the bottom before
        assertTrue(StepNav.cardTop(false, 3, 0, true, waiting = false, sameWords = true))
        assertFalse(StepNav.cardTop(false, 4, 0, true, waiting = false, sameWords = true))   // covers four buttons more: moves
        assertFalse(StepNav.cardTop(true, 1, 3, false, waiting = false, sameWords = true))
    }
    @Test fun newWordsGoWhereTheyCoverLess() {
        assertFalse(StepNav.cardTop(true, 3, 1, true, waiting = false, sameWords = false))
        assertTrue(StepNav.cardTop(false, 0, 2, null, waiting = false, sameWords = false))
        assertTrue(StepNav.cardTop(false, 2, 2, true, waiting = false, sameWords = false))   // no better place: where it is
        assertFalse(StepNav.cardTop(false, 2, 2, null, waiting = false, sameWords = false))  // the first card: the edge asked for
    }

    // ---- the ring goes when another app opens ----
    @Test fun anAppOpeningOverTheRing() {
        val w = RingWindow()
        assertEquals(RingWindow.HERE, w.look(5, listOf(5), 1000))
        assertEquals(RingWindow.OPENING, w.look(5, emptyList(), 1100))      // YouTube is starting: nobody has the focus
        assertEquals(RingWindow.OPENING, w.look(5, emptyList(), 3000))
        assertEquals(RingWindow.OTHER, w.look(5, listOf(9), 3100))          // YouTube is ready: look again, once
        assertEquals(RingWindow.HERE, w.look(5, listOf(9), 3200))
    }
    @Test fun aMenuOrAPhoneThatNeverSays() {
        val w = RingWindow()
        assertEquals(RingWindow.HERE, w.look(5, emptyList(), 0))            // never seen with the focus: nothing changes
        assertEquals(RingWindow.HERE, w.look(5, listOf(8), 100))
        w.look(5, listOf(5), 200)
        assertEquals(RingWindow.OTHER, w.look(5, listOf(6), 300))           // the app's own menu opened: not hidden, looked at
        w.look(5, listOf(5), 400)
        assertEquals(RingWindow.OPENING, w.look(5, emptyList(), 500))
        assertEquals(RingWindow.HERE, w.look(5, emptyList(), 500 + RingWindow.MAX_MS))   // the ring comes back after 4 seconds
        assertEquals(RingWindow.HERE, w.look(-1, emptyList(), 500))
    }

    // ---- an icon cut off by the end of its list ----
    @Test fun aSliceOfAnIcon() {
        assertTrue(StepNav.cutOff(1570, 1600, 170, 1600, 720))    // the recording
        assertFalse(StepNav.cutOff(1400, 1600, 170, 1600, 720))   // the whole icon
        assertFalse(StepNav.cutOff(1300, 1330, 170, 1600, 720))   // a name in the middle of the list
        assertFalse(StepNav.cutOff(1540, 1600, 660, 1600, 720))   // a whole row (the search results)
        assertEquals("Swipe up a little to see \u201CYouTube\u201D.", StepNav.swipeALittle("YouTube"))
    }

    // ---- only on the same page do the words stay while the helper looks ----
    @Test fun samePage() {
        assertTrue(StepNav.samePageNote("They scrolled the list."))
        assertTrue(StepNav.samePageNote("They typed in a box."))
        assertFalse(StepNav.samePageNote(""))
        assertFalse(StepNav.samePageNote("What we pointed at is gone: they went back or opened something else."))
    }
    @Test fun theHintGivesWay() {
        assertTrue(Predict.hintFits(200f, 180f, 500f)); assertFalse(Predict.hintFits(260f, 250f, 500f))
    }
    @Test fun allOfItIsUsed() {
        val g = src("GuideService.kt")
        assertTrue(g.contains("fresh >= 3 && !choosing(stp, now)"))
        assertTrue(g.contains("(st != null && choosing(st, now)) ||"))
        assertTrue(g.contains("!(Guides.aiBusy && st != null && st === oldStep)"))
        assertTrue(g.contains("StepNav.cardTop(atTop, ct, cb, was, waiting,"))
        assertTrue(g.contains("when (lookAt(n.windowId))"))
        assertTrue(g.contains("if (guide.id == \"ai\" && lookAt(root.windowId) == RingWindow.OPENING)"))
        assertTrue(g.contains("if (low) { hideRing(); showSwipe() } else { hideSwipe(); show(r); track(t) }"))
        assertTrue(src("MainActivity.kt").contains("Predict.hintFits("))
    }
}
