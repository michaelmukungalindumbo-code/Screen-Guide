package zm.screenguide

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.182 (the owner, 29 Dec, about teaching and sharing: "I'm talking about the whole feature"; he chose plan A): a guide is tried by its maker before others see it; a
// guide on a website opens the page itself; how many finish it is counted, and one that most cannot finish leaves the list. And his two recordings of that day.
class PlanATest {
    private val chrome = "com.android.chrome"; private val ecz = "https://www.exams-council.org.zm/results"
    private fun s(w: String, app: String? = chrome, say: String = "Tap \u201C$w\u201D.", web: String? = null) = Step(listOf(w), mapOf("en" to say), null, app = app, web = web)
    private fun g(vararg st: Step) = Guide("learned", mapOf("en" to "t"), mapOf("en" to "Well done!"), st.toList(), emptyList(), "last_tap")
    private fun src(f: String) = listOf("src/main/java/zm/screenguide/$f", "app/src/main/java/zm/screenguide/$f").map { File(it) }.first { it.exists() }.readText()

    // ---- his second recording: "ecz results" was typed, and the card went on saying to type it ----
    @Test fun whatIsTypedIsTyped() {
        val his = "Type \u201Cecz results\u201D, then tap \u201Cecz results\u201D."
        assertTrue(StepNav.typedAll(his, "ecz results")); assertTrue("capitals and spaces", StepNav.typedAll(his, " ECZ  Results")); assertFalse("still typing", StepNav.typedAll(his, "ecz res")); assertFalse(StepNav.typedAll(his, "")); assertFalse(StepNav.typedAll(his, null))
        val key = "Type \u201Cecz results\u201D, then tap the search key on the keyboard."; assertTrue(StepNav.typedAll(key, "ecz results")); assertTrue(StepNav.typedAll("Tap the box, type \u201Cjobs\u201D, then tap the go key on the keyboard.", "jobs"))
        val own = "Tap \u201CNumber\u201D, type yours, then tap the go key on the keyboard."; assertTrue("their own number", StepNav.typedAll(own, "12")); assertFalse("the address bar has words of its own in it", StepNav.typedThere(own, "example.org")); assertTrue(StepNav.typedThere(his, "ecz results"))
        for (no in listOf("Tap \u201Cecz results\u201D.", "Tap the box and type \u201Cecz results\u201D.", "Tap \u201CEnter number\u201D, then type yours.")) assertFalse(no, StepNav.typedAll(no, "ecz results"))
        assertEquals("Now tap the search key on the keyboard. It is at the bottom right.", StepNav.keySay(his, true, false)); assertEquals("Now tap the key in the ring.", StepNav.keySay(key, true, true))
        assertEquals("Tap the box. Then tap the search key on the keyboard.", StepNav.keySay(his, false, false))
        assertEquals("Now tap the key in the ring, then tap \u201CTiktok Lite\u201D.", StepNav.keySay("Type \u201Cvideos\u201D, then tap \u201CTiktok Lite\u201D.", true, true))
    }
    @Test fun theBoxHadNoName() {
        assertEquals("Tap the box, type \u201Cecz results\u201D, then tap the search key on the keyboard.", StepNav.boxFirst("Type \u201Cecz results\u201D, then tap the search key on the keyboard.")); assertNull(StepNav.boxFirst("Tap \u201CSearch\u201D.")); assertNull(StepNav.boxFirst(null)); assertNull(StepNav.boxFirst("Tap the box, type \u201Cx\u201D, then tap the go key on the keyboard."))
    }
    // The same words typed and tapped: the key, on every phone. An app's icon on the home screen stays an icon.
    @Test fun theKeyInPlaceOfASuggestion() {
        val his = "Type \u201Cecz results\u201D, then tap \u201Cecz results\u201D."
        val t = Tidy.guide(g(s("Search", chrome), s("ecz results", chrome, his), s("ECZ", chrome))); assertEquals("Type \u201Cecz results\u201D, then tap the search key on the keyboard.", t.steps[1].say["en"]); assertSame("once", t, Tidy.guide(t))
        for (at in listOf(Teach.HOME, Teach.INSIDE, null, "com.transsion.hilauncher")) assertEquals(at, his, Tidy.byKey(s("ecz results", at, his)).say["en"])
        val other = "Type \u201CPap\u201D, then tap \u201CPast Papers\u201D."; assertEquals(other, Tidy.byKey(s("Past Papers", chrome, other)).say["en"])
    }

    // ---- the page itself ----
    @Test fun theAddressToOpen() {
        fun d(bar: String, link: String? = null) = TeachWeb.direct(bar, link)
        assertEquals("https://exams-council.org.zm/results", d("exams-council.org.zm/results")); assertEquals("as the link had it", ecz, d("exams-council.org.zm/results", ecz)); assertEquals(ecz, d("", ecz))
        assertEquals("through Google's own address", ecz, d("exams-council.org.zm/results", "https://www.google.com/url?q=https://www.exams-council.org.zm/results&sa=U")); assertEquals("the link led to another page", "https://exams-council.org.zm/login", d("exams-council.org.zm/login", ecz))
        val real = "https://estatements.exams-council.org.zm:8000"; assertEquals("ECZ's results page, as the browser shows it", real, d("estatements.exams-council.org.zm:8000")); assertEquals("$real/", d("estatements.exams-council.org.zm:8000", "$real/")); assertEquals("Opens estatements.exams-council.org.zm", TeachWeb.opens(real))
        assertEquals("$real/", TeachWeb.with(g(s("One"), s("Two")), 1 to "$real/").steps[1].web)
        assertEquals("only a tracker", "https://a.gov.zm/x", d("a.gov.zm/x?utm_source=g&gclid=1")); assertEquals("a year is no code", "https://a.gov.zm/2026/news", d("a.gov.zm/2026/news")); assertEquals("http://127.0.0.1:8080/find", d("127.0.0.1:8080/find"))
        for (no in listOf("", "google.com/search?q=ecz", "www.google.co.zm", "bing.com/search", "a.gov.zm/slip?no=12", "a.gov.zm/pupil/20261234", "natsave.co.zm/login", "mybank.com", "me@a.gov.zm", "ecz results", "New tab")) assertNull(no, d(no))
    }
    @Test fun aTaughtWebsiteOpensThere() {
        Teach.reset("Check results")
        fun at(app: String, web: String?, f: () -> Unit) { Teach.at = app; Teach.page = web; Teach.web = web; f() }
        at(Teach.HOME, null) { Teach.tap("Chrome", false) }; at(chrome, null) { Teach.tap("Search Google or type URL", false, isBox = true); Teach.typedIn("ecz results"); Teach.entered() }; at(chrome, null) { Teach.tap("Examinations Council", false) }
        at(chrome, ecz) { Teach.tap("E-Statement", false) }; at(chrome, "https://www.exams-council.org.zm/form") { Teach.tap("Search", false) }
        assertEquals(3 to ecz, Teach.opens()); val g = Teach.guide()!!; assertEquals("at one step", listOf(null, null, null, ecz, null), g.steps.map { it.web })
        val (short, url) = TeachWeb.straight(g)!!; assertEquals(ecz, url); assertEquals(listOf("E-Statement", "Search"), short.steps.map { it.match[0] }); assertEquals("last_tap", short.doneWhen)
        // it survives being put away and taken out again
        val kept = Teach.pending(); Teach.reset(""); assertNull(Teach.opens()); assertTrue(Teach.restore(kept)); assertEquals(3 to ecz, Teach.opens())
        // a step taken out before it; the maker wants the way shown; something else was done first
        Teach.remove(0); assertEquals(2 to ecz, Teach.opens()); Teach.theWay = true; assertTrue(Teach.guide()!!.steps.all { it.web == null }); assertNull(TeachWeb.straight(Teach.guide()!!))
        Teach.reset("x"); at(Teach.HOME, null) { Teach.tap("Notes", false) }; at("com.notes", null) { Teach.tap("Copy", false) }; at(Teach.HOME, null) { Teach.tap("Chrome", false) }; at(chrome, ecz) { Teach.tap("Paste", false) }; assertNull("Copy in Notes is a part of the task", Teach.opens())
        Teach.reset("")
    }
    // The last button is on a website: the browser tells nothing, the page that came does
    @Test fun theEndOnAWebsite() {
        fun l(w: String, u: String?) = TeachWeb.Link(w, u, u == null)
        fun p(t: String, u: String, vararg l: TeachWeb.Link) = TeachWeb.Page(t, u, l.toList(), emptyList())
        val was = p("Read first", "a.gov.zm/start", l("Proceed", "https://a.gov.zm/form"), l("Help", "https://a.gov.zm/help"), l("Search", null))
        fun end(now: TeachWeb.Page, w: String = "Proceed") = TeachWeb.wentOn(was, now, w, "a.gov.zm/list")
        assertTrue(end(p("Form", "a.gov.zm/form"))); assertTrue("sent on to another page", end(p("Sign in", "b.gov.zm/login"))); assertTrue("a button", end(p("Results", "a.gov.zm/go"), "Search")); assertTrue("its address out of sight", end(p("Form", "")))
        assertFalse("another link", end(p("Help", "a.gov.zm/help"))); assertFalse("back", end(p("List", "a.gov.zm/list"))); assertFalse("the same page", end(p("Read first", "a.gov.zm/start"))); assertFalse("still loading", end(p("", "a.gov.zm/form")))
    }
    @Test fun aSharedOneToo() {
        val got = g(s("Chrome", Teach.HOME), s("Results"), s("Level")); val w = TeachWeb.with(got, 1 to ecz); assertEquals(listOf(null, ecz, null), w.steps.map { it.web })
        for (bad in listOf(null, 9 to ecz, 1 to "https://www.google.com/", 1 to "javascript:x", 1 to "https://mybank.com/", 1 to "intent://x", 1 to "https://a.gov.zm/?q=1")) assertSame("$bad", got, TeachWeb.with(got, bad))
        val says = listOf("Tap \u201CChrome\u201D.", "Tap \u201CResults\u201D.", "Tap \u201CLevel\u201D."); assertEquals(listOf("1. Opens exams-council.org.zm by itself.", "2. Tap \u201CResults\u201D.", "3. Tap \u201CLevel\u201D."), Status.numbered(says, 1 to ecz)); assertEquals(3, Status.numbered(says).size)
        // kept on the phone, and nothing on the way loses it
        val o = JSONObject().put("t", "x").put("by", Recipes.ME).put("ok", true).put("sid", "ABC").put("st", JSONArray().put(JSONObject().put("m", JSONArray(listOf("Results"))).put("s", JSONObject().put("en", "Tap \u201CResults\u201D.")).put("a", chrome).put("w", ecz)))
        val k = Recipes.parse(JSONArray().put(o)).single(); assertEquals(ecz, k.guide.steps[0].web); assertTrue(k.ok); assertEquals("ABC", k.sid)
        assertEquals(ecz, SameApp.here(w, listOf("Internet" to "com.sec.android.app.sbrowser")).steps[1].web); assertEquals("com.sec.android.app.sbrowser", SameApp.here(w, listOf("Internet" to "com.sec.android.app.sbrowser")).steps[1].app)
        assertFalse("never sent with the steps", Status.stepsJson(w.steps).toString().contains("exams")); assertFalse(Recipes.stepsJson(w.steps).toString().contains("exams"))
    }

    // ---- tried first ----
    @Test fun itsMakerFollowsItFirst() {
        fun run(mine: Boolean, sid: String = "") = Runs.Run("t", sid, mine, 0L)
        assertEquals(Status.PROVED, Runs.after(run(true), false)); assertEquals(Status.SKIPPED, Runs.after(run(true).apply { skipped = true }, false)); assertEquals(Status.HELPED, Runs.after(run(true), true)); assertNull(Runs.after(run(false, "A"), false)); assertNull(Runs.after(null, false))
        // another step in it, or one less: to be tried again
        Teach.reset("x"); Teach.at = null; Teach.tap("One", false); Teach.tap("Two", false); Teach.proved = true; Teach.remove(0); assertFalse(Teach.proved); Teach.proved = true; Teach.tap("Three", false); assertFalse(Teach.proved); Teach.reset("")
        val m = src("MainActivity.kt"); val post = m.substringAfter("private fun postKept(k: Recipes.Kept) {").substringBefore("private fun postNow("); assertTrue(post.indexOf("if (!k.ok) {") in 1 until post.indexOf("postNow(k, name)")); assertTrue(m.contains("Recipes.ME, ok = Teach.proved)"))
        val s = src("GuideService.kt"); assertTrue(s.contains("if (run.mine && !smart && !run.skipped) { Recipes.works(this, run.title)")); assertTrue("Stop", s.contains("Stats.inc(this, \"stopped\"); endRun()"))
    }
    // ---- the results decide ----
    @Test fun howManyFinished() {
        fun item(tried: Int, done: Int, weak: Boolean = false, gets: Int = 3) = Status.items(JSONArray().put(JSONObject().put("id", "A").put("title", "T").put("steps", 4).put("by", "Mutale").put("gets", gets))).single()
            .with(JSONObject().put("likes", 2).put("tried", tried).put("done", done).put("weak", weak).put("web", JSONObject().put("at", 2).put("url", ecz)))
        assertEquals("4 of 5 finished it", Status.finished(item(5, 4))); assertEquals("4 of 5 finished it \u00B7 2 likes \u00B7 4 steps \u00B7 Mutale", Status.line(item(5, 4))); assertEquals("nobody followed it yet", "Mutale \u00B7 4 steps \u00B7 2 likes \u00B7 3 people got it", Status.line(item(0, 0)))
        assertEquals(2 to ecz, item(1, 1).web); val liked = item(5, 4, true).liked(true); assertEquals(listOf(3, 5, 4, true, 2 to ecz), listOf(liked.likes, liked.tried, liked.done, liked.weak, liked.web))
        assertEquals(listOf(false), Status.good(listOf(item(5, 1, true), item(5, 4))).map { it.weak }); assertTrue(Status.weakWhy(item(4, 1, true)).startsWith("Only 1 of 4 finished it."))
        assertFalse("only looked", Runs.isTry(0, 5000)); assertTrue(Runs.isTry(1, 5000)); assertTrue(Runs.isTry(0, 30000))
        assertEquals("an end reached is never taken back", true, JSONObject(Runs.with(Runs.with(null, "A", true), "A", false)).getBoolean("A")); assertEquals(2, JSONObject(Runs.with(Runs.with("not json", "A", false), "B", true)).length())
        val m = src("MainActivity.kt"); assertEquals("everywhere others' tasks come in", 2, Regex("Status\\.good\\(Status\\.withLikes\\(").findAll(m).count())
    }
}
