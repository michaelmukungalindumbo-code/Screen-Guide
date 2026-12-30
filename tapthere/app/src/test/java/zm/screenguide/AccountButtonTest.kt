package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.155 (#108; the owner's phone, 23 Dec): "Tap your profile picture" in the Play Store and Photos had no ring. The
// button's name holds an email, so it was left out. Only "Account and settings" is sent, never the name or the email.
class AccountButtonTest {
    @Test fun onlyThePlainName() {
        for (n in listOf("Signed in as A Person person@example.com\nAccount and settings.", "Signed in as A Person. Account and settings", "A Person, person@example.com, Account and settings"))
            assertEquals("Account and settings", ScreenWords.shareable(n, true))
        assertNull(ScreenWords.shareable("Signed in as person@example.com", false))   // plain text on a page: left out, as before
    }

    @Test fun otherWordsAsBefore() {
        assertNull(ScreenWords.shareable("person@example.com", true))
        assertNull(ScreenWords.shareable("Write to person@example.com", true))
        assertNull(ScreenWords.shareable("Call 0977123456", true))
        assertNull(ScreenWords.shareable("x".repeat(51), true)); assertNull(ScreenWords.shareable("", true))
        assertEquals("Manage apps & device", ScreenWords.shareable("Manage apps & device", true))
        assertNull(ScreenWords.account("Manage your account and settings"))
    }

    // v0.161 (#154, Google Photos, 23 Dec): the button's name could not be used, whatever it is, so it was not sent
    private val photos = "com.google.android.apps.photos"
    private fun top(n: String, l: Int, t: Int, w: Int, h: Int = w, tap: Boolean = true) = ScreenWords.Top(n, tap, l, t, l + w, t + h)
    private fun disc(name: String, pkg: String = photos, extra: List<ScreenWords.Top> = emptyList()) =
        ScreenWords.accountDisc(pkg, listOf(top("Backup complete", 24, 96, 300, 80), top("Create", 430, 96, 80), top("Notifications", 520, 96, 80), top(name, 612, 96, 80)) + extra, 720, 1532, 2f)

    @Test fun foundByItsPlace() {
        assertEquals(3, disc("Backup is complete, A Person, person@example.com"))
        assertEquals(3, disc("Google One member, A Person With A Long Name, backup complete"))
        assertEquals(3, disc("person@example.com", extra = listOf(top("A", 616, 100, 72))))       // the letter inside it
        assertEquals(-1, disc("More options")); assertEquals(-1, disc("Search"))                  // a button that says what it is
        assertEquals(-1, disc("person@example.com", pkg = "com.whatsapp"))                        // not a Google app
        assertEquals(-1, disc("Signed in as A Person person@example.com"))                        // known by its name already
        assertEquals(-1, ScreenWords.accountDisc(photos, listOf(top("person@example.com", 40, 100, 640, 90)), 720, 1532, 2f))   // a wide row
        assertEquals(-1, ScreenWords.accountDisc(photos, emptyList(), 720, 1532, 2f))
        assertEquals("Account and settings", ScreenWords.account("A Person. Account & settings"))
        assertEquals("Account and settings", ScreenWords.account("Backup complete. Signed in as person@example.com"))
    }

    @Test fun onlyTheShapeOfAName() {
        assertEquals("signed in as \u2026 account and settings", ScreenWords.shape("Signed in as A Person person@example.com. Account and settings."))
        assertEquals("\u2026", ScreenWords.shape("Michael 0977123456 x@y.z"))
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue(g.substringAfter("private fun taggedLabels(").substringBefore("return ScreenWords.withKeyboard").contains("ScreenWords.shareable("))
        assertTrue(g.contains("nk == accountKey && ScreenWords.account("))
        assertTrue(g.contains("?.let { ScreenWords.account(it) ?: it }"))
    }
}
