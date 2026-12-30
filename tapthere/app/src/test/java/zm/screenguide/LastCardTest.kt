package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.172: "Done. ..." of one task and the next task's card share one timer (LiveGuideTest's robot checks that the last card stays)
class LastCardTest {
    private val src = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()

    @Test fun noTimerTakesAwayAnotherGuidesCard() {
        assertFalse("a timer that does not ask whose card it is", src.contains("postDelayed({ hideLabel() }"))
        assertTrue(src.contains("Runnable { if (Guides.active == null && Live.id == null) hideLabel() }"))
        val timer = src.substringAfter("private fun lastCardFor(").substringBefore("\n    }")
        assertTrue("the old timer goes first", timer.indexOf("removeCallbacks(lastCardGone)") in 1 until timer.indexOf("postDelayed(lastCardGone"))
        assertEquals("done, stopped by itself, and enough asked", 3, Regex("(?<!fun )lastCardFor\\(").findAll(src).count())
    }
}
