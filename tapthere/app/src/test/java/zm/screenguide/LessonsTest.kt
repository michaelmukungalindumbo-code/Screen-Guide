package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File

// v0.158, the owner, 23 Dec, with 13 of 13 learned and the score and four tasks still filling his first page: "Why should I
// always be looking at these even after I have completed them. And can't there be a skip option ... Something like a tutorial".
class LessonsTest {
    private fun src(f: String) = File("src/main/java/zm/screenguide/$f").readText()

    @Test fun finishedLessonsLeaveHome() {
        assertTrue(Lessons.onHome(0, 13, false)); assertTrue(Lessons.onHome(12, 13, false))
        assertFalse(Lessons.onHome(13, 13, false))                 // his phone
        assertFalse(Lessons.onHome(14, 13, false))                 // a tablet without a torch learned one more before
    }
    @Test fun skippedLessonsLeaveHome() {
        assertFalse(Lessons.onHome(0, 13, true)); assertFalse(Lessons.onHome(5, 13, true))
    }
    @Test fun wellDoneOnce() {
        assertTrue(Lessons.wellDone(13, 13, skipped = false, seen = false))
        assertFalse(Lessons.wellDone(13, 13, skipped = false, seen = true))     // after OK, never again
        assertFalse(Lessons.wellDone(13, 13, skipped = true, seen = false))
        assertFalse(Lessons.wellDone(4, 13, skipped = false, seen = false)); assertFalse(Lessons.wellDone(0, 0, false, false))
    }
    @Test fun theNextLessonAfterOneTheyKnow() {
        val ids = listOf("hotspot", "battery_saver", "storage"); val has = hashSetOf("hotspot")
        assertEquals("battery_saver", Progress.next(ids, { it in has }, { true }))
        has.add("battery_saver")                                                 // "I already know this one"
        assertEquals("storage", Progress.next(ids, { it in has }, { true }))
        has.add("storage"); assertNull(Progress.next(ids, { it in has }, { true }))
    }
    @Test fun theGreetingNeverTouchesTheButton() {
        assertEquals(1f, Lessons.greetingScale(300f, 350f)!!, 0f)
        assertEquals(350f / 390f, Lessons.greetingScale(390f, 350f)!!, 0.001f)   // a little smaller
        assertNull(Lessons.greetingScale(450f, 350f))                            // too long: "Hello, Michael"
    }
    // v0.162: the page in the menu too, and no torch among the lessons
    @Test fun thePageInTheMenu() {
        val ids = listOf("hotspot", "storage", "wifi")
        assertEquals(listOf("storage") to listOf("hotspot", "wifi"), Lessons.split(ids) { it != "storage" })
        assertTrue(Lessons.intro(1, 12).startsWith("I can show you these")); assertEquals("Well done! You have learned all 12 lessons. For anything else, ask me in your own words.", Lessons.intro(0, 12))
        assertEquals("1 finished lesson", Lessons.finishedRow(1)); assertEquals("12 finished lessons", Lessons.finishedRow(12))
        val page = src("MainActivity.kt").substringAfter("private fun showLearn() {").substringBefore("private fun userBubble(")
        assertTrue(page.contains("grid(col, left.map { taskTile(it) })")); assertTrue(page.contains("visibility = View.GONE")); assertFalse(page.contains("Skills.tasks()"))
    }
    // v0.170 (the owner, 28 Dec, two recordings: Explore on the first page, then Learn your phone: "Here"; "Correct")
    @Test fun exploreLivesInLearnYourPhone() {
        val m = src("MainActivity.kt"); val learn = m.substringAfter("private fun showLearn() {").substringBefore("private fun userBubble(")
        assertTrue(learn.indexOf("exploreHere(col)") in 1 until learn.indexOf("section(\"Lessons\")"))
        // v0.172 (the owner, 28 Dec, a picture of the first page): the search is under Explore, the language in Settings, and the ideas can be cleared
        val explore = m.substringAfter("private fun exploreHere(").substringBefore("private fun groupTile("); assertTrue(explore.indexOf("section(\"Explore\")") in 1 until explore.indexOf("searchBar()")); assertTrue(explore.indexOf("searchBar()") < explore.indexOf("grid(col"))
        val settings = m.substringAfter("private fun showSettings()").substringBefore("private fun showCustomize()"); assertTrue(settings.contains("Row(\"globe\", \"Language\"") && settings.contains("\"Ideas on the first page\""))
        assertFalse("one place only", m.substringAfter("private fun showCustomize()").substringBefore("sheet(\"Customize ScreenGuide\"").contains("\"Language\""))
        val home = m.substringAfter("private fun welcome(col: LinearLayout) {").substringBefore("private fun lessonsHead(")
        assertFalse(home.contains("searchBar()")); assertFalse(home.contains("explore", true)); assertTrue(home.contains("if (!Lessons.ideasOff(this)) {") && home.contains("if (showIntro) langChip()"))
        assertEquals(listOf(0, 1, 6, 5, 5), listOf(0, 1, 6, 7, 16).map { Lessons.few(it) })
    }
    @Test fun theTorchIsNotALesson() {
        val was = Guides.all; val no = Guides.noTorch
        fun g(id: String) = Guide(id, mapOf("en" to id), emptyMap(), emptyList(), emptyList())
        try {
            Guides.all = listOf(g("torch"), g("wifi"), g("hotspot")); Guides.noTorch = false
            assertEquals(listOf("wifi", "hotspot"), Skills.lessons().map { it.id })
            assertEquals(listOf("torch", "wifi", "hotspot"), Skills.tasks().map { it.id })        // still in the app
        } finally { Guides.all = was; Guides.noTorch = no }
        assertTrue(src("ProgressActivity.kt").contains("Skills.lessons()")); assertFalse(src("ProgressActivity.kt").contains("Skills.tasks()"))
        val home = src("MainActivity.kt").substringBefore("if (Lessons.onHome(").takeLast(900)
        assertTrue(home.contains("val tasks = Skills.lessons(); val learned = Skills.lessonsLearned(this)"))
    }
    @Test fun theWiring() {
        val m = src("MainActivity.kt")
        assertTrue(m.contains("if (Lessons.onHome(learned, tasks.size, skipped))"))
        assertTrue(m.contains("filter { !Skills.has(this, it.id)"))
        assertTrue(m.contains("Lessons.skip(this, true); build()") && m.contains("Lessons.skip(this, false); learnDialog?.dismiss(); build()"))
        assertTrue(m.substringAfter("private fun showMenu()").contains("Row(\"check\", \"Learn your phone\", \"${'$'}{taskCount()} free tasks\") { showLearn() }"))   // still in the menu
        assertFalse(m.contains("section(\"Works without internet\")"))
        assertTrue(m.contains("suggestions() else suggestionList()"))
        assertTrue(src("Guides.kt").contains("fun learned(c: Context) = tasks().count { has(c, it.id) }"))
    }
}
