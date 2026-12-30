package zm.screenguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SelfGuideTest {
    private val customize = listOf("Menu", "Customize ScreenGuide")

    // v0.79, 6 Nov: "change my ScreenGuide chat background" went home, rang ScreenGuide's icon, and round again. The owner
    // chose: Show me works inside ScreenGuide too. Its menus are known, so the way there needs no AI.
    @Test fun theWayToScreenGuidesOwnSettings() {
        assertEquals(customize + "Chat background", Match.selfPath("Change the chat background in ScreenGuide"))
        assertEquals(customize + "Chat background", Match.selfPath("change my Screen Guide chat background"))
        assertEquals(customize + "Chat background", Match.selfPath("Make ScreenGuide's chat background dark"))
        assertEquals(listOf("Menu", "Settings and permissions", "Language"), Match.selfPath("Change the language of ScreenGuide"))   // v0.172 (the owner: "Language should be under setting")
        assertEquals(listOf("Menu", "Settings and permissions", "Ideas on the first page"), Match.selfPath("Bring back the ideas in ScreenGuide"))
        assertEquals(customize + "Speak the steps", Match.selfPath("Turn off ScreenGuide's voice"))
        assertEquals(customize + "Record a real voice for the steps", Match.selfPath("Record my own voice for ScreenGuide"))
        assertEquals(customize + "Colours", Match.selfPath("Use dark mode in ScreenGuide"))
        assertEquals(listOf("Menu", "Settings and permissions", "Read button: reads any screen to you"),
            Match.selfPath("Turn on the Read button in ScreenGuide"))
        assertEquals(listOf("Menu", "Your account"), Match.selfPath("Sign in to ScreenGuide"))
        for (q in listOf("Open Learn your phone in ScreenGuide", "Explore tasks in ScreenGuide", "Show all tasks in ScreenGuide")) assertEquals(q, listOf("Menu", "Learn your phone"), Match.selfPath(q))   // v0.170
        assertEquals(listOf("Menu", "Shared tasks"), Match.selfPath("Open Shared tasks in ScreenGuide")); assertEquals(listOf("Menu", "Open a shared guide"), Match.selfPath("Open a shared guide in ScreenGuide"))
        // v0.176 (the owner, 29 Dec): the chats and Incognito are behind the button on the left only; and the app itself can be shared
        assertEquals(listOf("Chats", "Incognito chat"), Match.selfPath("Turn on incognito in ScreenGuide")); assertEquals(listOf("Chats"), Match.selfPath("Find my old chats in ScreenGuide"))
        assertEquals(listOf("Menu", "Share ScreenGuide"), Match.selfPath("Share ScreenGuide with my friend")); assertEquals(listOf("Menu", "Share ScreenGuide"), Match.selfPath("How do I share ScreenGuide")); assertEquals("a task, not the app", listOf("Menu"), Match.selfPath("Share a task I taught in ScreenGuide"))
        assertEquals(listOf("Menu"), Match.selfPath("Change something in ScreenGuide"))      // not sure what: open the menu
    }

    @Test fun otherAppsAreNotScreenGuide() {
        assertNull(Match.selfPath("Change my WhatsApp chat background"))
        assertNull(Match.selfPath("Turn on dark mode"))
        assertNull(Match.selfPath("Change the language of my phone"))
    }

    @Test fun whatToDoAtTheEnd() {
        assertEquals("Now tap a colour, or Your photo for a picture from your gallery.", Match.selfDone("Chat background"))   // v0.80
        assertEquals("Now tap your language.", Match.selfDone("Language"))
        assertNull(Match.selfDone("Incognito chat"))
        assertEquals("Now tap Sign out, or Sign in with Google.", Match.selfDone("Your account"))   // v0.80: "How do I log out"
        assertEquals(listOf("Menu", "Your account"), Match.selfPath("Log out of ScreenGuide"))
    }

    // v0.80, 6 Nov: on the colour list, whose title is also "Chat background", the guide kept saying "Tap Chat background".
    // ScreenGuide's own lists close as they are tapped, and Android drops the tap with them. Now the menus tell the guide.
    @Test fun theLastTapIsHeardFromTheMenus() {
        assertTrue(Match.selfFinished("Chat background", "Chat background"))
        assertTrue(Match.selfFinished("Language", "Language"))          // the language button of the first visit works too
        assertFalse(Match.selfFinished("Chat background", "Customize ScreenGuide"))
        assertFalse(Match.selfFinished("Chat background", null))
    }

    // Every name on the way is really in ScreenGuide's menus: a renamed row would leave the ring with nothing to find
    @Test fun everyNameIsInTheMenus() {
        val src = listOf("src/main/java/zm/screenguide/MainActivity.kt", "app/src/main/java/zm/screenguide/MainActivity.kt")
            .map { File(it) }.first { it.exists() }.readText()
        for (row in Match.selfRows()) assertTrue("\"$row\" is not in MainActivity", src.contains("\"$row\""))
        assertTrue(Match.selfRows().size >= 20)
    }
}
