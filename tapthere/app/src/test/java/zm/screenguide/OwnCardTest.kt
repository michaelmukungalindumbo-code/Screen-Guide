package zm.screenguide

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.146 (#132, the owner's Infinix, 9 Dec, "How do I upload content on YouTube?"): on YouTube's editor and its "Add
// details" page (no words ScreenGuide could read, so a picture of the screen went to the helper), the helper said
// "Look at the screen. Tap the white bar in the middle at the bottom that says Looking... Wait a moment for it to finish,
// then tap Next." and later "The screen says Looking... Wait a moment for it to finish, then tell me what you see."
// The white bar saying "Looking…" was ScreenGuide's own card: it was still in the picture. The card and the ring were
// taken off the screen 180 ms before the picture, and taking a window off is not at once on every phone. Now they are made
// invisible at once (as the buttons and the test strip already were), the picture waits a little longer, and they are
// taken off after it.
class OwnCardTest {
    @Test fun thePictureWaits() {
        assertTrue(StepNav.SHOT_WAIT_MS >= 300)
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        val cap = g.substringAfter("private fun captureScreen(done: (String) -> Unit) {").substringBefore("private fun encodeShot(")
        val start = cap.substringBefore("fun finishShot(")
        assertTrue(start.contains("labelBox?.visibility = View.INVISIBLE; ring?.visibility = View.INVISIBLE"))
        assertFalse(start.contains("hideLabel()"))      // never taken off before the picture: not at once on every phone
        assertTrue(cap.substringAfter("fun finishShot(").substringBefore("done(out)").contains("hideRing(); hideLabel()"))
        assertTrue(cap.contains("}, StepNav.SHOT_WAIT_MS)"))
    }
}
