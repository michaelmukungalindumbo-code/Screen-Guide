package zm.screenguide

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// v0.181 (the owner's phone, 29 Dec, "How to check ECZ results"): what is written down while they teach
class TeachStepsTest {
    @Before fun on() { Teach.reset("Check results"); Teach.at = "com.android.chrome" }
    @After fun off() { Teach.reset(""); Teach.at = null }
    private fun says() = Teach.steps.map { it.say["en"] }
    private fun tap(w: String, box: Boolean = false, now: Long = 0L) = Teach.tap(w, false, box, now = now)

    @Test fun aSuggestionUnderTheBox() {
        tap("Search Google or type URL", box = true); Teach.typedIn("ecz", 1000); Teach.typedIn("", 5000)   // the box is emptied as the page opens, before the tap is told
        assertTrue(tap("ecz results Refine: ecz results", now = 5100))
        assertEquals(listOf("Tap \u201CSearch Google or type URL\u201D.", "Type \u201Cecz results\u201D, then tap \u201Cecz results\u201D."), says()); assertEquals(listOf("ecz results"), Teach.steps.last().match)
    }
    @Test fun whatTheyTypedIsKeptWhenTheAppEmptiesTheBox() {
        tap("Chrome"); Teach.typedIn("bus times", 1000); Teach.typedIn("google.com/search?q=bus+times", 5000); tap("Bus times today", now = 5200)
        assertEquals("Type \u201Cbus times\u201D, then tap \u201CBus times today\u201D.", says().last())
        Teach.typedIn("red", 9000); Teach.typedIn("", 9500); tap("Home", now = 20000); assertEquals("they emptied it themselves", "Tap \u201CHome\u201D.", says().last())
    }
    @Test fun theirOwnNumber() {
        tap("Enter examination number", box = true); Teach.typedIn("55512345678"); tap("\uF52A Search")
        assertEquals(listOf("Tap \u201CEnter examination number\u201D, then type yours.", "Tap \u201CSearch\u201D."), says()); assertFalse(Teach.pending().contains("555"))
        assertFalse("a year in a list is no secret", Teach.personal("2026")); assertTrue(Teach.personal("1234") && Teach.personal("2150") && Teach.personal("20261"))
    }
    @Test fun theGoKey() {
        tap("Search the web", box = true); Teach.typedIn("bus times"); assertTrue(Teach.entered()); assertEquals(listOf("Tap the box, type \u201Cbus times\u201D, then tap the go key on the keyboard."), says())
        assertFalse("nothing typed since", Teach.entered()); tap("Menu"); Teach.typedIn("maps"); assertTrue(Teach.entered()); assertEquals("Type \u201Cmaps\u201D, then tap the go key on the keyboard.", says().last())
    }
    @Test fun aNameThatIsNoWord() { assertFalse(tap("Web View")); assertEquals(Teach.NO_WORDS, Teach.note); assertFalse(tap("\uF138")); assertTrue(Teach.steps.isEmpty()) }
    @Test fun aListToChooseFrom() {
        tap("Start"); Teach.unknown(listOf("CHOOSE A LEVEL", "Search")); assertTrue(Teach.picked("CHOOSE A LEVEL", "LEVEL SEVEN")); assertEquals(listOf("Tap \u201CStart\u201D.", "Tap \u201CCHOOSE A LEVEL\u201D.", "Tap \u201CLEVEL SEVEN\u201D."), says()); assertEquals(0, Teach.open())
        assertTrue("the phone told of the second tap", tap("2025") && Teach.picked("2026", "2025")); assertEquals(listOf("Tap \u201C2026\u201D.", "Tap \u201C2025\u201D."), says().takeLast(2))
    }
    @Test fun theBarSaysTheStep() {
        assertEquals(null, Teach.lastSays()); tap("Search"); assertEquals("1. Tap \u201CSearch\u201D.", Teach.lastSays()); Teach.unknown(listOf("Red", "Blue")); assertEquals("2. What did you tap?", Teach.lastSays())
        assertTrue(Teach.answer(1, "Blue")); assertEquals("2. Tap \u201CBlue\u201D.", Teach.lastSays()); Teach.remove(1); assertEquals("1. Tap \u201CSearch\u201D.", Teach.lastSays())
    }
    @Test fun aTryThatWentWrong() {
        fun on(p: String, vararg w: String) { Teach.page = p; w.forEach { tap(it) } }
        on("a/find", "E-Statement System"); on("a/form", "CHOOSE A LEVEL", "LEVEL SEVEN", "Search"); on("a/none", "Back to Search"); on("a/form", "CHOOSE A LEVEL", "LEVEL SEVEN", "Enter number", "Search"); on("a/slip", "Print")
        Teach.tidy(); assertEquals(listOf("E-Statement System", "CHOOSE A LEVEL", "LEVEL SEVEN", "Enter number", "Search", "Print"), Teach.steps.map { it.match.first() }); assertEquals(4, Teach.left.size); assertEquals("I left out 4 steps: you went back and tried again", Teach.leftText())
        Teach.putBack(); assertEquals(10, Teach.steps.size); assertEquals("Back to Search", Teach.steps[4].match.first()); assertTrue(Teach.left.isEmpty())
    }
    @Test fun backWithThePhonesOwnButton() {
        Teach.page = "a/find"; tap("Past papers"); Teach.wentBack("a/find"); tap("E-Statement System"); Teach.page = "a/start"; tap("Proceed"); Teach.tidy()
        assertEquals(listOf("E-Statement System", "Proceed"), Teach.steps.map { it.match.first() }); assertEquals("I left out 1 step: you went back and tried again", Teach.leftText())
        // They removed that step on the bar themselves: nothing more is left out
        Teach.reset("x"); Teach.page = "a/find"; tap("Past papers"); Teach.wentBack("a/find"); Teach.remove(0); tap("E-Statement System"); Teach.tidy(); assertEquals(1, Teach.steps.size); assertTrue(Teach.left.isEmpty())
    }
}
