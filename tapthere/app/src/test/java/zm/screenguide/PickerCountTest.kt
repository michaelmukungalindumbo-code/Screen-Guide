package zm.screenguide

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.148 (the owner's Infinix, 9 Dec): newer screens never report a tap; his Teach test said "0 taps seen" through Drive,
// its scanner and the home screen. v0.147 (#131) moved the ring to Done "after their tap" in the phone's photo picker, so
// on such a picker it may never come. Choosing shows on the screen anyway: the count beside Done went from 9 to 10.
class PickerCountTest {
    private val asked = setOf("Photos", "Collections", "9", "Preview", "Done")

    @Test fun theCountWentUp() {
        assertTrue(StepNav.countChanged(asked, setOf("Photos", "Collections", "10", "Preview", "Done")))   // the report (#131)
        assertTrue(StepNav.countChanged(setOf("Recent", "Done"), setOf("Recent", "Done (1)")))
        assertTrue(StepNav.countChanged(setOf("Recent", "Select"), setOf("Recent", "1 selected", "Select")))
    }

    @Test fun nothingChosen() {
        assertFalse(StepNav.countChanged(asked, asked))                                                    // the same
        assertFalse(StepNav.countChanged(asked, setOf("Photos", "Collections", "8", "Preview", "Done")))    // one unticked
        assertFalse(StepNav.countChanged(asked, setOf("Photos", "Collections", "Preview", "Done")))         // no count shown
        assertFalse(StepNav.countChanged(setOf("Video", "0:45"), setOf("Video", "1:26", "December")))      // scrolled: times, no count
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        val ai = g.substringAfter("private fun aiRefresh(").substringBefore("private fun askNext(")
        assertTrue(ai.contains("if (st != null && same && st.match.isEmpty() && (chosenTapAt > stepAt || StepNav.countChanged(Guides.aiLabels, now))) {"))
    }
}
