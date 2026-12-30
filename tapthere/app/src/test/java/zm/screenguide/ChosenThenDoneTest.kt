package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.147 (#131, the owner's Infinix, 9 Dec, "How do I upload content on YouTube?"): in the phone's own photo picker the
// card said "Tap the video you want." (no ring: the person chooses). He tapped his video; it was ticked, and the count
// beside Done went up by one. The screen's words hardly changed, so ScreenGuide took it for the same screen and kept
// "Tap the video you want." until he pressed Help ("Tap “Done” to add it."). Now a tap on a screen where the step says to
// choose your own item moves on at once, with no helper: the ring on the screen's Done (or Add, or Select).
class ChosenThenDoneTest {
    @Test fun theButtonAfterChoosing() {
        val picker = listOf("Photos", "Collections", "10", "Preview", "Done")
        assertEquals("Done", StepNav.chosenNext("Tap the video you want.", picker))   // the report
        assertEquals("Done", StepNav.chosenNext("Tap the file you want to upload.", picker))
        assertEquals("Add", StepNav.chosenNext("Tap the photo you want.", listOf("Photos", "Albums", "Add")))
        assertEquals("Select (1)", StepNav.chosenNext("Tap your picture.", listOf("Recent", "Select (1)")))
        assertNull(StepNav.chosenNext("Tap the video you want.", listOf("Video", "Short", "Live", "0:45", "1:26")))   // no Done: ask as before
        assertNull(StepNav.chosenNext("Scroll down to find Battery.", picker))   // not a step to choose your own
        assertNull(StepNav.chosenNext("Tap “Done”.", picker))           // already the Done step
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue(g.contains("if (guide.id == \"ai\" && Guides.aiStep?.match?.isEmpty() == true) chosenTapAt = System.currentTimeMillis()"))
        val ai = g.substringAfter("private fun aiRefresh(").substringBefore("private fun askNext(")
        assertTrue(ai.contains("if (st != null && same && st.match.isEmpty() && (chosenTapAt > stepAt || StepNav.countChanged(Guides.aiLabels, now))) {"))   // v0.148: or the count went up
        assertTrue(ai.contains("StepNav.chosenNext(st.say[\"en\"] ?: \"\", nodes.map { txt(it) })?.let { w -> nodes.firstOrNull { txt(it) == w }?.let { pointLocal(it, pkg, now); return } }"))
    }
}
