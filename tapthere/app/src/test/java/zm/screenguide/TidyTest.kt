package zm.screenguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.181: the owner's own "How to check ECZ results", as it was shared on 29 Dec, and what others get of it now
class TidyTest {
    private fun s(w: String, say: String = "Tap \u201C$w\u201D.", app: String? = "com.android.chrome") = Step(listOf(w), mapOf("en" to say), null, app = app)
    private fun g(vararg s: Step) = Guide("shared", mapOf("en" to "How to check ECZ results"), mapOf("en" to "Well done!"), s.toList(), emptyList(), "last_tap")
    private val his = g(s("Chrome", "Type \u201CChrome\u201D, then tap \u201CChrome\u201D.", Teach.HOME), s("New tab"), s("Search Google or type URL"), s("ecz results Refine: ecz results"), s("Proceed to Results Slip \uF138"),
        s("GRADE 7 (PRIMARY SCHOOL LEAVING EXAMINATION)"), s("Enter examination number"), s("\uF52ASearch"), s("\uF12FBack to Search"), s("Enter examination number"), s("Web View"))

    @Test fun hisSharedGuide() {
        assertEquals(listOf("Type \u201CChrome\u201D, then tap \u201CChrome\u201D.", "Tap \u201CNew tab\u201D.", "Tap \u201CSearch Google or type URL\u201D.", "Type \u201Cecz results\u201D, then tap the search key on the keyboard.",   // v0.182: his list had no "ecz results" to tap
            "Tap \u201CProceed to Results Slip\u201D.", "Tap \u201CGRADE 7 (PRIMARY SCHOOL LEAVING EXAMINATION)\u201D.", "Tap \u201CEnter examination number\u201D.", "Tap \u201CSearch\u201D."), Tidy.guide(his).steps.map { it.say["en"] })
        val t = Tidy.guide(his); assertEquals(listOf("ecz results"), t.steps[3].match); assertEquals(Teach.HOME, t.steps[0].app); assertEquals("last_tap", t.doneWhen); assertEquals("shared", t.id)
        assertEquals("mended once is mended", t.steps.map { it.say }, Tidy.guide(t).steps.map { it.say })
        assertEquals("Tap \u201CProceed to Results Slip\u201D.", Tidy.say("Tap \u201CProceed to Results Slip \uF138\u201D."))
    }
    @Test fun aGoodGuideIsNotTouched() {
        val good = g(s("Drive", app = Teach.HOME), s("Create new"), s("Back"), s("Scan"), s("Next")); assertSame(good, Tidy.guide(good))
        assertEquals("caf\u00E9 \u2192 \uD83D\uDE00", Tidy.plain("caf\u00E9 \u2192 \uD83D\uDE00"))   // letters, arrows and emoji stay
        assertNull(Tidy.suggestion("Refine search")); assertEquals("View", Tidy.word("View")); assertFalse(Tidy.nothing("View")); assertTrue(Tidy.nothing("Web View") && Tidy.nothing("\uF138"))
    }
    @Test fun theTryThatFailedIsLeftOut() {
        val q = Teach.ASK
        // with the pages known: the first try had one step nobody knows, the second none: the second stays
        assertEquals((1..4).toSet(), Tidy.detour(listOf("Start", q, "Number", "Search", "Back to Search", "LEVEL SEVEN", "Number", "Search", "Print"), listOf("a", "f", "f", "f", "n", "f", "f", "f", "slip")))
        // the second try has more unknown steps, and nothing the first does not have: the first stays, and what came after the second
        assertEquals((3..6).toSet(), Tidy.detour(listOf("LEVEL SEVEN", "Number", "Search", "Try again", "Number", q, q, "Print"), listOf("f", "f", "f", "n", "f", "f", "f", "slip")))
        // each has something of its own: nothing is left out
        assertEquals(emptySet<Int>(), Tidy.detour(listOf("Start", "Red", "Search", "Back", "Blue", "Search"), listOf("a", "f", "f", "n", "f", "f")))
        // "Back" on the way through an app, and nothing twice: a step like any other
        assertEquals(emptySet<Int>(), Tidy.detour(listOf("Settings", "Wi-Fi", "Back", "Display"), null)); assertEquals(emptySet<Int>(), Tidy.detour(listOf("Back"), null))
    }
}
