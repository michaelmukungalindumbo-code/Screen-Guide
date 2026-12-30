package zm.screenguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteTest {
    // The address of every release so far: .../releases/download/v0.175/ScreenGuide-0.175.apk
    @Test fun theLinkIsTheFileItself() {
        assertEquals("https://github.com/michaelmukungalindumbo-code/Screen-Guide/releases/download/v0.176/ScreenGuide-0.176.apk", Invite.link("0.176", true, "zm.screenguide"))
        assertTrue("from the same place as an update", Invite.link("0.176", true, "zm.screenguide").startsWith(Updater.FROM))
        assertEquals("https://play.google.com/store/apps/details?id=zm.screenguide", Invite.link("1.0", false, "zm.screenguide"))
    }
    @Test fun whatTheFriendReads() {
        val m = Invite.message("https://example.org/a.apk", true)
        assertTrue(m.contains("https://example.org/a.apk\n")); assertTrue(m.contains("tap Install")); assertFalse(m.contains("\u2014")); assertTrue(m.length < 320)
        assertFalse("nothing to install by hand from the Play Store", Invite.message("x", false).contains("Install"))
    }
}
