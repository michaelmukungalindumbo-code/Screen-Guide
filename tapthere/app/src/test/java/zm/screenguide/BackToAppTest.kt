package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.163, the owner's phone (23 Dec, looking for a job in Chrome): he left Chrome in the middle of the guide; in the phone's app
// search, with Chrome's icon there, the helper said "Keep typing what you want to search for, for example the word jobs.". Then
// he opened ScreenGuide, and for a second a card and a ring lay over the chat.
class BackToAppTest {
    private fun src(n: String) = listOf("src/main/java/zm/screenguide/$n", "app/src/main/java/zm/screenguide/$n").map { File(it) }.first { it.exists() }.readText()

    @Test fun backToTheAppOfTheGuide() {
        val goal = "Apply for a job online in Chrome"
        for (last in listOf("These are ads. Scroll down to find real search results, not the ads.", "Tap \u201CJob Search Zambia: Jobs in Zambia\u201D to open a real job site.", "Tap the search bar."))
            assertTrue(last, StepNav.backToApp(goal, last))
        assertEquals("Tap \u201CChrome\u201D to go back to it.", StepNav.backSay("Chrome"))
    }
    @Test fun notWhenTheyWereSentOut() {
        val goal = "Share a photo on WhatsApp"
        for (last in listOf("Press Home, then open WhatsApp.", "Go to your home screen.", "Photo saved. Open WhatsApp.", "Open WhatsApp", "Now go to Settings.", "Tap the recent apps button."))
            assertFalse(last, StepNav.backToApp(goal, last))
        assertFalse(StepNav.backToApp(goal, null))
    }
    @Test fun notForTasksOnTheHomeScreen() {
        for (g in listOf("Change my wallpaper", "Add a clock widget", "Put Chrome on my home screen", "Uninstall Facebook", "Remove an app I do not use", "Make a folder for games"))
            assertFalse(g, StepNav.backToApp(g, "Tap \u201CNext\u201D."))
    }
    @Test fun theWiring() {
        val g = src("GuideService.kt")
        val ai = g.substringAfter("private fun aiRefresh(").substringBefore("if (openApp(guide, nodes, pkg)) return")
        assertTrue(ai.contains("StepNav.backToApp(Guides.aiGoal, Guides.aiHistory.lastOrNull())") && ai.contains("Guides.aiBack = true"))
        val done = g.substringAfter("private fun openingDone(").substringBefore("Guides.aiTrail.add(")
        assertTrue("not counted as a new step", done.contains("if (Guides.aiBack)") && done.contains("return false"))
        assertTrue("a late answer for the page they left", g.contains("if (Guides.aiBack) { refresh(); return@post }"))
        assertTrue(g.substringAfter("private fun onStuck() {").substringBefore("Guides.aiThinking = true").contains("if (Guides.aiBack) { workPkg = \"\"; Guides.aiBack = false }"))
        val sched = g.substringAfter("private fun schedule(").substringBefore("private val refreshRun")
        assertTrue("our own page: clear at once", sched.contains("ownUpAt = System.currentTimeMillis(); hide(); hideLabel(); hideControls()"))
    }
    // Shared tasks: "what if I don't want a shared task on my screen, how can I remove it"
    @Test fun sharedTasksCanGo() {
        fun it(id: String) = Status.Item(id, "Task $id", 3, "", "", 0, false)
        val all = listOf(it("A"), it("B"), it("C"))
        assertEquals(listOf("A", "C"), Status.shown(all, setOf("B", "gone")).map { it.id }); assertEquals(3, Status.shown(all, emptySet()).size)
        assertEquals("Show the 1 task you removed", Status.hiddenRow(1)); assertEquals("Show the 2 tasks you removed", Status.hiddenRow(2))   // v0.181: an X, not a crossed-out eye ("it needs an x to remove guides I'm not interested in")
        val m = src("MainActivity.kt"); val list = m.substringAfter("private fun statusSheet(").substringBefore("private fun pickToPost(")
        assertTrue(list.contains(".end(\"trash\", \"Remove \" + m.title) { removeMine(m) }") && m.contains(".end(\"close\", \"Not interested in \" + o.title) { hideStatus(o) }"))
        assertTrue(m.substringAfter("private fun removeMine(").substringBefore("private fun hideStatus(").contains("setNegativeButton(\"Keep\", null)"))   // it asks first
    }
}
