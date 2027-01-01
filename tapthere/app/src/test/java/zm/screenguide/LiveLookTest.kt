package zm.screenguide

import java.io.File
import org.junit.Assert.*
import org.junit.Test

// v0.171, the owner's recording of "Get help from someone" (28 Dec): "Are you sure the feature in this recording is polished?"
class LiveLookTest {
    private fun i(n: String, l: Int, t: Int, r: Int, b: Int, box: Boolean = false) = LiveLook.Item(n, l, t, r, b, box)
    private val now = listOf(i("Home", 0, 40, 60, 90), i("(typed)", 70, 40, 250, 90, true), i("Send", 260, 40, 310, 90), i("Send", 260, 600, 310, 640), i("Call 0977123456", 0, 200, 320, 260))

    // 0.14 (the owner's test, 1 Jan): Drive's "+" lay over the three dots of two files (the places are from his phone)
    @Test fun whatLiesUnderAnotherButton() {
        fun free(a: List<Int>, b: List<Int>) = LiveLook.free(a.toIntArray(), b.toIntArray(), 28)?.toList()
        val plus = listOf(525, 1270, 685, 1430); assertEquals("mostly under it: what is left below can still be tapped", listOf(596, 1430, 712, 1486), free(listOf(596, 1370, 712, 1486), plus)); assertEquals("only an edge is left: nothing", null, free(listOf(596, 1255, 700, 1371), plus))
        assertEquals("a row goes on beside it", listOf(0, 1250, 525, 1370), free(listOf(0, 1250, 720, 1370), plus)); val row = listOf(0, 300, 720, 420); assertEquals("its own button inside a row takes nothing away", row, free(row, listOf(600, 320, 700, 400))); assertEquals("not near", row, free(row, plus))
    }
    // Ngeya 0.13 (the owner's picture, 1 Jan): the button at the bottom of WhatsApp is called "Updates, New notification" while it has a badge
    @Test fun aBadgeIsNotAnotherButton() {
        assertTrue(LiveLook.same("Updates", "Updates, New notification") && LiveLook.same("Updates, New notification", "Updates") && LiveLook.same("Chats", "Chats")); assertFalse(LiveLook.same("Update", "Updates") || LiveLook.same("Updates", "Updates now") || LiveLook.same("", ""))
        assertTrue(LiveLook.inside("", "Updates") && LiveLook.inside("3", "Updates") && LiveLook.inside("99+", "Updates") && LiveLook.inside("Updates", "Updates")); assertFalse(LiveLook.inside("Good morning", "Mum") || LiveLook.inside("12:30", "Mum"))
        val tabs = listOf(i("Chats", 0, 600, 80, 640), i("Updates, New notification", 80, 600, 160, 640), i("Calls", 240, 600, 320, 640)); assertEquals("the badge came meanwhile", 1, LiveLook.pick(tabs, "Updates", 90, 620, 150, 638)); assertEquals("or went", 0, LiveLook.pick(tabs, "Chats, 2 new notifications", 0, 600, 80, 640))
        assertEquals("the very name first", 1, LiveLook.pick(listOf(i("Updates, New notification", 90, 620, 150, 638), i("Updates", 0, 0, 60, 20)), "Updates", 90, 620, 150, 638))
    }
    @Test fun theRingLeavesTheWordsFree() {
        assertEquals("a small word gets room on all sides", listOf(194, 1509, 340, 1591), LiveLook.room(210, 1525, 324, 1575, 720, 1600, 2f).toList().let { listOf(it[0], it[1], it[2], it[3]) })
        assertEquals("a wide row stays as it is", listOf(0, 300, 720, 420), LiveLook.room(0, 300, 720, 420, 720, 1600, 2f).toList()); val e = LiveLook.room(4, 1560, 60, 1598, 720, 1600, 2f); assertTrue("never off the screen: ${e.toList()}", e[0] >= 2 && e[3] <= 1598 && e[1] < 1560 && e[2] > 60)
    }
    @Test fun theCardAndTheRingAgree() {
        val g = java.io.File("src/main/java/zm/screenguide/GuideService.kt").readText()
        assertTrue("found later: the card is written again", g.contains("if (!liveCardHere) { liveWas = liveNow; liveCard(p, r, false) }")); assertTrue("it looks again before it says so", LiveLook.TRIES * LiveLook.TRY_MS in 900..1500 && g.contains("tries < LiveLook.TRIES")); assertEquals("only one place writes it", 1, Regex("LiveLook\\.say\\(p\\.optString").findAll(g).count())
    }

    @Test fun theSameThingEvenWhenItMoved() {
        assertEquals(3, LiveLook.pick(now, "Send", 255, 560, 310, 600)); assertEquals(2, LiveLook.pick(now, "Send", 255, 60, 310, 110))   // two with that name: the nearest
        assertEquals(4, LiveLook.pick(now, "Call \u2022\u2022\u2022\u2022", 0, 210, 320, 270))                                        // the helper sees no long numbers
        assertEquals(-1, LiveLook.pick(now, "Upload", 0, 0, 50, 50)); assertEquals(-1, LiveLook.pick(emptyList(), "Send", 0, 0, 1, 1))
        assertEquals(1, LiveLook.pick(now, "(typed)", 72, 42, 250, 90)); assertEquals(-1, LiveLook.pick(now, "(typed)", 72, 400, 250, 450))   // a box with no name: only in its place
        assertEquals(1, LiveLook.pick(now, "", 70, 40, 250, 90))
    }
    // GitHub's phone: they tapped "Display", and the ring went to the title "Display" of the page that opened
    @Test fun theTitleOfTheNextPageIsNotTheButton() {
        val page = listOf(LiveLook.Item("Back", 0, 24, 56, 80), LiveLook.Item("Display", 72, 38, 136, 66, false, false), LiveLook.Item("Dark theme", 240, 153, 320, 242))
        assertEquals(1, LiveLook.pick(page, "Display", 60, 300, 260, 340)); assertEquals(-1, LiveLook.pick(page, "Display", 60, 300, 260, 340, true)); assertEquals(1, LiveLook.pick(page, "Display", 60, 30, 136, 70, false))
        assertTrue(LiveLook.tapped("Display", listOf("Display", "Wallpaper, sleep, font size"), false)); assertTrue(LiveLook.tapped("(typed)", emptyList(), true)); assertFalse(LiveLook.tapped("Display", listOf("Battery"), false)); assertFalse(LiveLook.tapped("", listOf(""), false))
    }
    @Test fun theButtonsAreNotInTheWayWhileTheySendTheLink() {
        assertFalse(LiveLook.side(false, false, 3000)); assertTrue(LiveLook.side(false, false, 21000)); assertTrue("the helper is here: Stop is there at once", LiveLook.side(false, true, 1000))
        assertFalse("ScreenGuide's own page has its own Stop", LiveLook.side(true, true, 60000))
    }
    @Test fun wordsAPersonUnderstands() {
        assertEquals("Tap the box where you type.", LiveLook.say("(typed)", true, true, "en"))           // it said: Tap “(typed)”.
        assertEquals("Tap \u201CDisplay\u201D.", LiveLook.say("Display", false, true, "en")); assertEquals("Dinani \u201CDisplay\u201D.", LiveLook.say("Display", false, true, "ny")); assertEquals("Kandeni apa.", LiveLook.say("", true, true, "bem"))
        assertEquals("Tap here.", LiveLook.say("switch", false, true, "en"))
        assertTrue(LiveLook.say("Display", false, false, "en").startsWith("Look for \u201CDisplay\u201D.")); assertTrue(LiveLook.say("", false, false, "en").contains("point again"))
        // v0.176: both say what to do next
        assertTrue(LiveLook.JOINED.contains("Open the app you need help with")); assertTrue(LiveLook.JOINED_HERE.contains("open the app you need help with"))
        for (t in listOf(LiveLook.OWN, LiveLook.JOINED, LiveLook.JOINED_HERE, LiveLook.NOBODY)) { assertFalse(t.contains("\u2014")); assertTrue(t.length < 140) }
    }
    @Test fun theLinkOpenedOnTheSamePhone() {
        assertTrue(LiveLook.ownPage(listOf("Open the home page", "Help on their phone (ScreenGuide)")))
        assertTrue(LiveLook.ownPage(listOf("Help on their phone", "This is their screen, drawn as boxes with words. Tap the green box they should tap")))
        assertFalse(LiveLook.ownPage(listOf("Help on their phone (ScreenGuide)".lowercase()))); assertFalse(LiveLook.ownPage(listOf("Help", "Messages")))
        assertFalse("the message in a chat is not the page", LiveLook.ownPage(listOf("Please help me with my phone. Open this link on your phone")))
    }
    // Ngeya 0.6, the first whole task with a helper (30 Dec): the words stayed 7 and 12 seconds after it was done, and "Toggle menu" is written nowhere
    @Test fun itIsDoneWhenTheScreenSaysSo() {
        val own = "zm.tapthere"
        assertTrue("another window, and the new app does not answer yet", LiveLook.left(2, "the.launcher", null, own, over = true)); assertFalse("one look can be wrong", LiveLook.left(1, "the.launcher", null, own, over = true))
        assertTrue("another page of the same app", LiveLook.left(3, "a.b", "a.b", own, page = true)); assertFalse(LiveLook.left(2, "a.b", "a.b", own, page = true))
        val files = setOf("Search", "File 1", "File 2", "File 3", "Toggle menu"); val menu = files + setOf("Slides", "Sheets", "Docs", "Scan")
        assertTrue("the button became smaller, and there is a menu", LiveLook.opened(files, menu, 80, 80, 56, 56)); assertFalse("only new rows", LiveLook.opened(files, menu, 80, 80, 80, 80)); assertFalse("only smaller", LiveLook.opened(files, files, 80, 80, 56, 56))
        assertTrue(LiveLook.otherPage(files, setOf("Close", "Take a picture"))); assertFalse("most are still there", LiveLook.otherPage(files, menu)); assertFalse("still opening", LiveLook.otherPage(files, emptySet())); assertFalse("too few to know", LiveLook.otherPage(setOf("OK"), setOf("Close")))
    }
    @Test fun aNameNobodySees() {
        assertEquals("Tap here.", LiveLook.say("Toggle menu", false, true, "en", icon = true)); assertEquals("Dinani apa.", LiveLook.say("Toggle menu", false, true, "ny", icon = true)); assertEquals("Tap \u201CToggle menu\u201D.", LiveLook.say("Toggle menu", false, true, "en"))
        assertEquals("everybody calls it that", "Tap \u201CSearch\u201D.", LiveLook.say("Search", false, true, "en", icon = true)); assertTrue("not on the screen now: the name helps", LiveLook.say("Toggle menu", false, false, "en", icon = true).startsWith("Look for \u201CToggle menu\u201D."))
    }
    // TapThere 0.2, the first test with a real helper (30 Dec)
    @Test fun theLinkInAChatIsNotThePage() {
        val chat = listOf("Back", "A friend", "Help on their phone (ScreenGuide)", "example.org", "Text message", "Send")   // the chat shows the page's name under the link
        assertFalse("the chat with the link in it", LiveLook.ownPage(chat, emptyList())); assertFalse(LiveLook.ownPage(chat.map { it.replace("ScreenGuide", "Ngeya") }, listOf("News of today")))
        assertTrue("a web page of that name", LiveLook.ownPage(chat, listOf("Help on their phone (Ngeya)"))); assertTrue("its own words", LiveLook.ownPage(listOf("Help on their phone", "Their screen", "List of buttons"), emptyList()))
    }
    @Test fun whatTheyDidIsNotSaidAgain() {
        val own = "zm.tapthere"
        assertTrue("it opened another app", LiveLook.left(2, "the.launcher", "com.android.settings", own)); assertFalse("one look can be wrong", LiveLook.left(1, "the.launcher", "com.android.settings", own))
        assertFalse("the same app: the page may be moving", LiveLook.left(5, "a.b", "a.b", own)); assertTrue("five seconds", LiveLook.left(LiveLook.MISSES, "a.b", "a.b", own))
        assertFalse("the pull-down panel", LiveLook.left(3, "a.b", "com.android.systemui", own)); assertFalse("our own page", LiveLook.left(3, "a.b", own, own)); assertFalse("not known", LiveLook.left(3, "a.b", null, own)); assertFalse("it was never on the screen: \u201CLook for\u2026\u201D stays", LiveLook.left(3, null, "a.b", own))
        assertTrue("they are in the box now", LiveLook.inTheBox(true, false, "")); assertFalse("they already were", LiveLook.inTheBox(true, true, "")); assertFalse(LiveLook.inTheBox(true, null, "")); assertFalse(LiveLook.inTheBox(false, false, "")); assertFalse("the helper's own words stay", LiveLook.inTheBox(true, false, "Type your name here"))
    }
    @Test fun theWiring() {
        fun src(n: String) = listOf("src/main/java/zm/screenguide/$n", "app/src/main/java/zm/screenguide/$n").map { File(it) }.first { it.exists() }.readText()
        val g = src("GuideService.kt"); val live = g.substringAfter("// ---- Live help: someone the person trusts").substringBefore("// ---- A card over any app")
        assertTrue("nothing is sent before somebody opened the link", live.contains("else if (Live.helper && text != null") && live.contains("val stuck = Live.helper && livePics() && liveStuckNow()") && live.contains("val send = if (stuck) {"))
        assertTrue(live.contains("\"Stop live help\"")); assertFalse("no bar over the top of the app", g.contains("liveBar"))
        assertTrue(live.contains("if (pkg == packageName || sensitive(pkg, nodes)) return JSONObject().put(\"private\", true)"))   // as before
        assertTrue("never what they typed", live.contains("hint.ifEmpty { if (t.isEmpty()) \"\" else LiveLook.TYPED }"))
        val m = src("MainActivity.kt").substringAfter("private fun startLive()").substringBefore("private fun liveIsOn()")
        assertTrue(m.contains("panel(\"Get help from someone\")") && m.contains("\"Try again\"")); assertFalse(m.contains("AlertDialog"))
    }
}
