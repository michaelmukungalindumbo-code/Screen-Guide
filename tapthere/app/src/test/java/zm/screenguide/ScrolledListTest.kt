package zm.screenguide

import java.io.File
import org.junit.Assert.*
import org.junit.Test

// v0.164, the owner's Infinix, 23 Dec (v0.163), looking for a job in Chrome. On Google's list of jobs he only scrolled, and:
// the helper was asked after every scroll (four cards in ten seconds, other words each time, from step 4 to "Almost there");
// the ring stayed where the search box had been while the page moved under it; the finger that shows the scroll lay on the
// card's words; and before that, "Tap New tab" came for a page that was still white.
class ScrolledListTest {
    private fun src(f: String) = File("src/main/java/zm/screenguide/$f").readText()
    private val his = "Look at the results below and tap the company's official website that you want."
    private val bar = setOf("Open the home page", "Connection is secure", "google.com/search?q=jobs", "New tab", "11 open tabs, tap to switch tabs", "Customize and control Google Chrome")
    private val head = setOf("AI Mode", "All", "Jobs", "News", "Images", "Date posted", "Job type", "Choose area", "Job postings", "Saved jobs")
    // the page as he scrolls it: about six jobs on the screen, each with a few words of its own and some that all have
    private fun list(from: Int) = setOf("Full-time", "Save", "Share") + (from until from + 6).flatMap { listOf("Job $it", "Company $it", "Town ${it % 3}", "via Site ${it % 4}") }

    @Test fun whatTheyChoose() {
        assertEquals("website", StepNav.choiceOf(his))
        assertEquals("website", StepNav.choiceOf("Scroll down the results and tap the company's official website you want."))
        assertEquals("website", StepNav.choiceOf("Keep scrolling to see more results. Choose the company's own website if you see it."))
        assertEquals("job", StepNav.choiceOf("Tap the job you want. Scroll down to see more jobs."))
        assertNull(StepNav.choiceOf("Tap \u201CJobs\u201D to see job results from your search."))
        assertNull(StepNav.choiceOf("Scroll down to find Storage."))
        assertTrue(StepNav.sameChoice(his, "Scroll down the results and tap the company's official website you want."))
        assertFalse(StepNav.sameChoice(his, "Choose the job you want, then tap it."))   // another thing: its words are shown
        assertFalse(StepNav.sameChoice("Tap Next.", "Tap Next."))                        // not a choice at all
    }

    @Test fun aLongScrollIsTheSameStep() {
        val first = bar + head + list(0)
        assertFalse(StepNav.sameWords(first, list(12)))                                  // the old rule: a new screen, so ask again
        assertFalse(StepNav.stillChoosing(his, first, list(12)))                         // and the photo picker's rule needs its fixed buttons
        var seen = first
        for (k in 2..40 step 3) { val now = list(k); assertTrue("job $k", StepNav.sameList(his, seen, now, true)); seen = now }
        assertTrue(StepNav.sameList(his, seen, seen, false))                             // resting: nothing moved
    }
    @Test fun anotherPageIsANewStep() {
        assertFalse(StepNav.sameList(his, list(0), setOf("Close", "Job 2", "Company 2", "Town 2", "via Site 2", "Full-time", "Save", "Share", "Apply on Site 2"), true))   // a job is open
        assertFalse(StepNav.sameList(his, list(0), setOf("Apply on Site 2", "Job 2", "Company 2", "Save", "Share", "Full-time"), true))
        assertFalse(StepNav.sameList(his, bar + list(0), bar + setOf("Careers", "About us", "Contact"), true))   // only Chrome's own buttons are the same
        assertFalse(StepNav.sameList(his, list(0), list(20), false))                     // all other words, and nothing was scrolled
        assertFalse(StepNav.sameList("Tap \u201CJobs\u201D.", list(0), list(2), true))   // not a choice
        assertFalse(StepNav.sameList(his, list(0), emptySet(), true)); assertFalse(StepNav.sameList(his, emptySet(), list(0), true))
    }

    // LiveGuideTest: they tapped a job, Chrome did not say so, and the next step had the same number as the list
    @Test fun aPageOpenedWithNoTapSeen() {
        val one = setOf("This job", "What the work is.", "Apply on Site 3")
        assertTrue(StepNav.newPage(bar + list(8), bar + one))
        assertTrue(StepNav.newPage(list(8), setOf("Job 9", "Company 9", "via Site 1", "Full-time", "Save", "Share", "Close")))   // over the list, with a way out
        assertFalse(StepNav.newPage(bar + head + list(0), list(2)))
        assertFalse(StepNav.newPage(list(0), list(40)))                                   // flung far: "Full-time", "Save" and "Share" are still there
        assertFalse(StepNav.newPage(list(0), list(20) + setOf("Next", "More results")))   // the end of the list
        assertFalse(StepNav.newPage(emptySet(), list(0))); assertFalse(StepNav.newPage(list(0), bar))   // the first look; or nothing of the page to be read
    }

    @Test fun aScrollIsNotAStepDone() {
        assertFalse(StepNav.counts("They scrolled the list.")); assertFalse(StepNav.counts("They waited. Look at the screen again."))
        assertTrue(StepNav.counts("")); assertTrue(StepNav.counts("They typed in a box."))
        val gone = "What we pointed at is gone: they went back or opened something else."
        assertTrue(StepNav.counts(gone))
        // found by LiveGuideTest: they scrolled the step's button out of sight, and "Scroll up to see Jobs" was a step more
        assertFalse(StepNav.counts(gone, true, 5000, 3000)); assertFalse(StepNav.counts("", true, 5000, 3000))
        assertTrue(StepNav.counts(gone, true, 2000, 3000))                  // a scroll before this step, or before this page
        assertTrue(StepNav.counts("", false, 5000, 3000))                   // they tapped: a step done, however much they scrolled
        assertTrue(StepNav.counts("They typed in a box.", true, 5000, 3000))
        // v0.172: a page opened at 3000, and Chrome's own "scrolled" came at 3300: a step done. A scroll at 5000 is the person's.
        assertTrue(StepNav.counts("", true, 3300, StepNav.settled(3000))); assertFalse(StepNav.counts("", true, 5000, StepNav.settled(3000)))
        assertEquals(0L, StepNav.settled(0L))
    }

    @Test fun aWhitePageIsWaitedFor() {
        val h = 1600; val chrome = "com.android.chrome"
        val top = bar.map { it to 140 }
        assertTrue(StepNav.webPageEmpty(chrome, top, h))
        assertTrue(StepNav.webPageEmpty(chrome, top + ("google.com/search" to 800), h))     // the address, wherever it is drawn
        assertTrue(StepNav.webPageEmpty(chrome, top + ("Web View" to 900), h))              // Chrome's own name for the place of the page (LiveGuideTest)
        assertFalse(StepNav.webPageEmpty(chrome, top + ("Sponsored Results" to 580), h))
        assertFalse(StepNav.webPageEmpty("com.google.android.youtube", top, h))           // only in a browser
        assertFalse(StepNav.webPageEmpty(chrome, emptyList(), h))                          // no words at all has its own rule
        for (w in listOf("View site information", "Your connection to this site is not private", "example.com", "Search or type web address", "Home")) assertTrue(w, StepNav.browserBar(w))
        for (w in listOf("Jobs", "Home loans", "Apply now", "Share", "job search", "News")) assertFalse(w, StepNav.browserBar(w))
    }
    @Test fun anAnswerForThePageBeforeItCame() {
        assertTrue(StepNav.pageCame(bar, bar + head + list(0)))
        assertFalse(StepNav.pageCame(bar + head + list(0), list(6)))                       // a full page, scrolled: as before
        assertFalse(StepNav.pageCame(bar, bar + setOf("a", "b", "c")))                     // a few more words are not a page
        assertFalse(StepNav.pageCame(emptySet(), list(0)))                                 // asked with a picture: its own rule (spotMoved)
    }

    @Test fun theRingWhileThePageMoves() {
        // the page (below Chrome's bar) moved; the search box was at the top of it
        assertTrue(StepNav.movedUnder(0, 190, 720, 1600, 130, 330, 500, 390))
        assertFalse(StepNav.movedUnder(0, 190, 720, 1600, 560, 100, 660, 170))             // a button in Chrome's own bar stays
    }

    @Test fun theFingerIsAboveTheCard() {
        // his phone: 1600 high, density 2; the card's bottom 176 from the bottom, 300 high; the finger's box 544 high
        assertEquals(176 + 300 + 16, StepNav.swipeUpFrom(140, 176, 300, 16, 544, 1600, 192))
        assertEquals(140, StepNav.swipeUpFrom(140, null, 0, 16, 544, 1600, 192))           // the card is at the top
        assertEquals(140, StepNav.swipeUpFrom(140, 176, 900, 16, 544, 1600, 192))          // no room above it: where it was
    }

    @Test fun theWiring() {
        val g = src("GuideService.kt")
        assertTrue(g.contains("StepNav.stillChoosing(st.say[\"en\"] ?: \"\", Guides.aiLabels, now) || sameList(st, now))"))
        assertTrue(g.contains("val k = Guides.aiHistory.size - Guides.aiRestated"))
        assertTrue(g.contains("if (!StepNav.browser(e.packageName?.toString() ?: \"\") && !(e.className ?: \"\").contains(\"WebView\")) return"))
        val late = g.indexOf("if (late) {"); assertTrue(late in 1 until g.indexOf("if (r.done) {"))   // before anything is said, done or counted
        assertTrue(g.indexOf("val white = !stuck && StepNav.webPageEmpty(") in 1 until g.indexOf("Stats.inc(this, \"ai_steps\"); Guides.aiBusy = true"))
        assertTrue(src("Server.kt").contains("internal var standIn: ((String, JSONObject?) -> Pair<Int, String>?)? = null"))
        for (f in File("src/main/java/zm/screenguide").listFiles()!!) assertFalse(f.name, f.readText().contains("standIn ="))   // only a phone test ever sets it
    }
}
