package zm.screenguide

import org.junit.Assert.assertTrue
import org.junit.Test

class TeachTest {
    @Test fun recordedStepsAreSafeAndFollowable() {
        val bad = TeachCases.failures()
        assertTrue(bad.joinToString("\n", "${bad.size} failed:\n"), bad.isEmpty())
    }
    @Test fun recordedVoicesMatchTheRightInstructions() {
        val bad = VoiceCases.failures()
        assertTrue(bad.joinToString("\n", "${bad.size} failed:\n"), bad.isEmpty())
    }
    @Test fun crashReportsKeepOnlyWhereInTheCode() {
        val bad = CrashCases.failures()
        assertTrue(bad.joinToString("\n", "${bad.size} failed:\n"), bad.isEmpty())
    }
}
