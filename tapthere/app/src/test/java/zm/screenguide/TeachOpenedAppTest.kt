package zm.screenguide

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.148 (the owner's Infinix, 9 Dec, Teach a task "How to scan documents using Google drive", on 0.145): he typed "Drive"
// in the phone's app search and tapped it. That phone reports no taps there (the test line said "0 taps seen"), so opening
// Drive is worked out from the screen since 0.119 ("Type “Drive”, then tap “Drive”."). This time it became "What did you
// tap here?": Drive showed its "Google Workspace" picture for two seconds, the screen check ran then and still read the
// search screen ("nothing changed"), and Drive's first words came in quietly as "the screen before". So the change of app
// was never seen. Another app now in front goes through the screen check; the same app only refreshes its buttons.
class TeachOpenedAppTest {
    @Test fun anotherAppInFrontIsANewScreen() {
        assertTrue(Teach.newApp("com.transsion.XOSLauncher", "com.google.android.apps.docs"))   // the report: search, then Drive
        assertTrue(Teach.newApp("com.google.android.apps.docs", "com.google.android.gms"))      // Drive opens Google's scanner
        assertFalse(Teach.newApp("com.google.android.apps.docs", "com.google.android.apps.docs"))   // the same app: a menu opened
        assertFalse(Teach.newApp("", "com.google.android.apps.docs"))                               // the first screen
        assertFalse(Teach.newApp("com.google.android.apps.docs", "com.google.android.inputmethod.latin"))   // the keyboard
        assertFalse(Teach.newApp("com.google.android.apps.docs", "com.android.systemui"))         // the pull-down panel
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        val ev = g.substringAfter("private fun teachEvent(").substringBefore("private var teachTapAt")
        assertTrue(ev.contains("if (System.currentTimeMillis() - teachSnapAt > 1000 && !teachPending) teachLook()"))
        val look = g.substringAfter("private fun teachLook() {").substringBefore("private fun teachScreen() {")
        assertTrue(look.contains("if (front != packageName && Teach.newApp(teachPkg, front)) { handler.removeCallbacks(teachScreenRun); teachPending = true; handler.postDelayed(teachScreenRun, 300) }"))
        assertTrue(look.contains("else teachSnap()"))
    }
}
