package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.TimeZone

// v0.167 (the owner, 26 Dec: "Redesign these as well", "Textured skin"): the ⋮ menu in groups, each row its own picture, and chats
// whose first words tell them apart.
class MenuLookTest {
    private fun src(n: String) = listOf("src/main/java/zm/screenguide/$n", "app/src/main/java/zm/screenguide/$n").map { File(it) }.first { it.exists() }.readText()
    private val menu = src("MainActivity.kt").substringAfter("private fun showMenu()").substringBefore("menuSheet(rows)")
    private val rows = Regex("Row\\((?:if \\(incognito\\) \"eyeoff\" else )?\"([a-z]+)\", \"([^\"]+)\"").findAll(menu).map { it.groupValues[2] to it.groupValues[1] }.toList()

    @Test fun nothingIsLostFromTheMenu() {
        val names = rows.map { it.first }; assertEquals(15, names.size)   // v0.170: Explore tasks is in Learn your phone; v0.176: the chats are behind the button on the left, and Share ScreenGuide is here
        for (t in listOf("New chat", "Chats", "Incognito")) assertFalse(t, names.contains(t)); assertTrue(names.contains("Share ScreenGuide"))
        assertEquals(names.sorted(), MenuLook.groups(names).flatten().sorted())
        // a row somebody adds later is there too, at the end
        assertEquals("Something new", MenuLook.groups(names + "Something new").last().last())
        // no row: no empty place for it
        assertFalse(MenuLook.groups(names - "Your taught tasks").flatten().contains("Your taught tasks"))
        assertEquals(listOf("Learn your phone", "My progress", "Shared tasks", "Teach a task"), MenuLook.groups(names)[MenuLook.TILES])
        // v0.170 (the owner, 28 Dec, two pictures of the same tiles in the menu and in the Chats panel: "Menu"): they are here, and only here
        val panel = src("MainActivity.kt").substringAfter("private fun showChats()").substringBefore("private fun showMenu()")
        // v0.175 (29 Dec, the same question about the account: "Menu")
        for (t in listOf("Learn your phone", "Shared tasks", "showLearn()", "showStatus()", "showAccount()", "Your account", "Account.")) assertFalse("$t is still in the Chats panel", panel.contains(t))
    }
    @Test fun everyRowHasItsOwnPicture() {
        val pics = rows.map { (t, i) -> MenuLook.icon(t, i) }
        assertEquals("the same picture twice: ${rows.map { it.first }.zip(pics)}", pics.size, pics.toSet().size)
        val drawn = src("MainActivity.kt").substringAfter("class IconView(")
        for (p in pics + listOf("app", "logo", "panes", "search", "bag", "pin")) assertTrue("no picture \"$p\"", drawn.contains("\"$p\" ->") || drawn.contains("\"$p\", \"") || drawn.contains(", \"$p\" ->"))
        assertEquals("", MenuLook.icon("English", "")); assertNull(MenuLook.icon("Blue", null))   // a list to choose from: no picture put there
    }
    @Test fun longValuesGoUnderTheName() {
        assertTrue(MenuLook.below("Michelangelo Buonarroti")); assertTrue(MenuLook.below("Free \u00B7 13 left today")); assertFalse(MenuLook.below("12 of 23")); assertFalse(MenuLook.below(null))
        assertEquals(true, MenuLook.switch("On")); assertEquals(false, MenuLook.switch("Off")); assertNull(MenuLook.switch("Normal")); assertNull(MenuLook.switch(null))
    }
    @Test fun aSmallPhoneOrLargeWordsPutThePictureAboveTheName() {
        assertFalse(MenuLook.stack(360, 1f)); assertFalse(MenuLook.stack(360, 1.15f)); assertFalse(MenuLook.stack(316, 1f))   // the usual phone: the menu, the Chats panel
        assertTrue(MenuLook.stack(316, 1.15f)); assertTrue(MenuLook.stack(281, 1f)); assertTrue(MenuLook.stack(320, 1.3f))
    }
    @Test fun texturesHaveNamesAndAnUnknownOneIsTheUsual() {
        assertEquals("glass", MenuLook.texture("")); assertEquals("print", MenuLook.texture("print")); assertEquals("Glass", MenuLook.textureName("weave"))   // the basket is gone
        assertEquals(4, MenuLook.textures.map { it.second }.toSet().size)
    }

    // v0.168: the headings that stand on the glass itself can be read at every place of it (4.5 to 1, as the web's rules ask for small words)
    private fun lum(c: Int): Double { fun f(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255) }
    private fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    @Test fun wordsOnTheGlassAreEasyToRead() {
        var last = 0
        for (dark in listOf(false, true)) for (i in 0..20) for (j in 0..60) {
            val c = MenuLook.glass(i / 20f, j / 60f, dark); val word = if (dark) 0xF2F4F5 else 0x534C45
            assertTrue("dark $dark at $i, $j: ${contrast(c, word)}", contrast(c, word) >= 4.5); assertEquals(0xFF, c ushr 24)
            if (j > 0) for (k in listOf(16, 8, 0)) assertTrue("a step in the colour at $i, $j", Math.abs((c shr k and 255) - (last shr k and 255)) < 14)   // it melts, no edges
            last = c
        }
        assertTrue(src("MainActivity.kt").contains("list.addView(tv(g, 13f, if (dark) ink else mute, 0, true)"))
    }
    // v0.168: the owner's own list showed "Make a WhatsApp group for paren"
    @Test fun longTitlesAreNotCutInAWord() {
        val q = "How do I make a WhatsApp group for parents?"; val old = q.take(40)
        assertEquals("How do I make a WhatsApp group for paren", old); assertEquals(q, ChatLook.whole(old, q)); assertEquals(q, ChatLook.whole(old, "\uD83D\uDCCE $q"))
        assertEquals("Parents", ChatLook.whole("Parents", q)); assertEquals(old, ChatLook.whole(old, "Something else that is long enough to be a question")); assertEquals(old, ChatLook.whole(old, null))   // a name they gave it stays
        assertEquals(q, ChatLook.cut("  $q ")); val long = "Please show me how to " + "send a very long message ".repeat(8)
        val c = ChatLook.cut(long); assertTrue(c, c.length <= ChatLook.LONG + 1 && c.endsWith("\u2026") && long.contains(c.dropLast(1) + " "))
        assertEquals(c, ChatLook.whole(long.trim().take(40), long)); assertEquals(q, ChatStore.parse(ChatStore.write(listOf(Conv(1L, old, arrayListOf(Msg(true, q)))))).first().title)
    }

    @Test fun theWordsThatTellChatsApartComeFirst() {
        assertEquals("Make a WhatsApp group for parents", ChatLook.short("How do I make a WhatsApp group for parents?"))
        assertEquals("Turn on hotspot", ChatLook.short("Can you please show me how to turn on hotspot"))
        assertEquals("Find my lost phone", ChatLook.short("help me find my lost phone")); assertEquals("Scan my certificates", ChatLook.short("How can I scan my certificates?"))
        assertEquals("Send a photo", ChatLook.short("I want to send a photo"))
        for (t in listOf("My phone storage is full", "Upload a video", "Why is my screen dark?", "What is a hotspot?", "How do I?", "Help me")) assertEquals(t, ChatLook.short(t))   // nothing to take away
        assertEquals("Chat", ChatLook.short("  "))
    }
    @Test fun aPictureOfWhatTheChatIsAbout() {
        assertEquals("bag", ChatLook.icon("How do I send my CV on WhatsApp?")); assertEquals("chat", ChatLook.icon("Make a WhatsApp group")); assertEquals("photo", ChatLook.icon("Send a photo on WhatsApp"))
        assertEquals("wifi", ChatLook.icon("Turn on Wi-Fi")); assertEquals("pin", ChatLook.icon("Find my lost phone")); assertEquals("storage", ChatLook.icon("My phone is full")); assertEquals("chat", ChatLook.icon("Hello"))
        assertEquals("chat", ChatLook.icon("Shopping"))   // "pin" is a word of its own
    }
    @Test fun whenTheChatWas() {
        val tz = TimeZone.getTimeZone("Africa/Lusaka"); val now = 1798268400000L   // Saturday 26 December 2026, 9:00 in Lusaka
        val h = 3600000L
        assertEquals("8:00 AM", ChatLook.day(now - h, now, tz)); assertEquals("9:00 PM", ChatLook.day(now - 12 * h, now, tz))   // today, yesterday: the time
        assertEquals("Today, 8:00 AM", ChatLook.day(now - h, now, tz, true)); assertEquals("Yesterday, 9:00 PM", ChatLook.day(now - 12 * h, now, tz, true)); assertEquals("6 December", ChatLook.day(now - 480 * h, now, tz, true))   // starred
        assertEquals("Wednesday", ChatLook.day(now - 72 * h, now, tz)); assertEquals("6 December", ChatLook.day(now - 480 * h, now, tz)); assertEquals("21 November 2025", ChatLook.day(now - 400 * 24 * h, now, tz))
    }
    @Test fun searchShowsTheWordsThatWereFound() {
        assertNull(ChatLook.found("Make a group", listOf("x"), "")); assertNull(ChatLook.found("Make a group", listOf("a group"), "GROUP"))
        assertEquals("\u2026then tap the paperclip to attach", ChatLook.found("Send a photo", listOf("Hi", "Open the chat with your friend and then tap the paperclip to attach"), "paperclip"))
        assertEquals("Tap Send", ChatLook.found("A photo", listOf("Tap\nSend"), "send"))
        assertEquals("C", ChatLook.initial(" chimwemwe")); assertNull(ChatLook.initial("+260"))
    }

    // Switching something opens the panel again; every panel has a way out; what is touched is still named for the guides about ScreenGuide
    @Test fun thePanels() {
        val m = src("MainActivity.kt")
        assertTrue(m.substringAfter("private fun menuRow(").substringBefore("private fun sheet(").contains("onTap { Guides.ownTap = r.text; d.dismiss(); r.f() }"))
        assertTrue(m.substringAfter("private fun menuSheet(").substringBefore("private fun ").contains("Guides.ownTap = r.text; d.dismiss(); r.f()"))
        assertTrue(m.substringAfter("private fun panel(").contains("panelHead(title, d, back)")); assertEquals(listOf("Menu", "Customize ScreenGuide", "Menu texture"), Match.selfPath("Change the ScreenGuide menu texture"))
    }
}
