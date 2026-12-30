package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.176: a phone number never leaves the phone, however an app writes it. The numbers here are invented.
class NumbersTest {
    private val ways = listOf("Voice call, + 1 2 3 4 5 6 7 8 9 0 1 2", "Send message, + 1 2 3 4 5 6 7 8 9 0 1 2", "Phone + 1 2 3 4 5 6 7 8 9 0 1 2, Double tap to call.", "+123 45 6789012", "+123456789012", "0123 456 789", "0123-456-789", "(012) 345 6789",
        "01\u00A023\u00A045\u00A067\u00A089", "0\u200B1\u200B2\u200B3\u200B4\u200B5\u200B6", "012\u2011345\u2011678", "012.345.6789", "Call 1, 2, 3, 4, 5, 6, 7, 8", "Your code is 123 456")

    @Test fun howeverItIsWritten() {
        for (w in ways) {
            assertTrue(w, Numbers.has(w, 5)); val h = Numbers.hide(w)
            assertTrue("$w became $h", h.contains("\u2022\u2022\u2022\u2022") && h.count { it.isDigit() } == 0)
            assertEquals("hidden once is hidden", h, Numbers.hide(h))
            assertTrue("not in a taught or shared task: $w", Teach.personal(w)); assertFalse("not sent to the AI: $w", ScreenWords.shareable(w, true).orEmpty().any { it.isDigit() }); assertNull(w, ScreenWords.shareable(w, false))
        }
        assertEquals("Voice call, + \u2022\u2022\u2022\u2022", Numbers.hide(ways[0])); assertEquals("Phone + \u2022\u2022\u2022\u2022, Double tap to call.", Numbers.hide(ways[2]))
        assertEquals("Your code is [number].", Numbers.hide("Your code is 482913.", "[number]")); assertEquals("PIN \u2022\u2022\u2022\u2022", Numbers.hide("PIN 1234"))
    }
    // The number stays on the phone, and a guide can still point at the button
    @Test fun aGuideStillKnowsTheCallButton() {
        assertEquals("Voice call", ScreenWords.shareable(ways[0], true)); assertEquals("Send message", ScreenWords.shareable(ways[1], true)); assertEquals("Phone", ScreenWords.shareable(ways[2], true))
        for (w in listOf("Voice call", "Call 0977123456", "Hello, 3 new messages", "Tuesday, 29 December 2026", "December, 2026", "Alarm, 06:30", "0977123456", "+123 45 6789012", "", null)) assertNull("$w", ScreenWords.beforeNumber(w))
    }
    // What a helper, or the AI, needs to see is still there
    @Test fun ordinaryNumbersStay() {
        for (w in listOf("Page 1 of 2", "18:51", "24\u00B0", "3 new messages", "12.5 GB of 64 GB", "Step 3 of 5", "10 min", "Wi-Fi 5", "28/12 18:51", "Android 14", "29", "10:30 to 11:45", "Version 1.2.3", "1 2 3")) {
            assertEquals(w, Numbers.hide(w)); assertFalse(w, Numbers.has(w, 5)); assertNotNull(w, ScreenWords.shareable(w, true)) }
        assertEquals("a day in a calendar", "\u2022\u2022\u2022\u2022-12-29", Numbers.hide("2026-12-29")); assertEquals("29/12/\u2022\u2022\u2022\u2022", Numbers.hide("29/12/2026")); 
        // Photos in a gallery and days in a calendar are named by their date: the AI still gets them
        for (w in listOf("2026-12-29", "Photo taken on Dec 29, 2026 18:51:02", "Tuesday, December 29 2026", "29 Dec 2026 18:51", "Video, 29/12/2026 18:51")) assertNotNull(w, ScreenWords.shareable(w, true))
        assertEquals("Photo taken on Dec 29, \u2022\u2022\u2022\u2022 18:51:02", Numbers.hide("Photo taken on Dec 29, 2026 18:51:02"))
    }
    // The helper's page sends the hidden name back, and the phone still finds the right button
    @Test fun theHelperCanStillPointAtIt() {
        val call = "Voice call, + 1 2 3 4 5 6 7 8 9 0 1 2"; val msg = "Send message, + 1 2 3 4 5 6 7 8 9 0 1 2"
        val now = listOf(LiveLook.Item(msg, 0, 0, 50, 50), LiveLook.Item(call, 60, 0, 110, 50))
        assertEquals(1, LiveLook.pick(now, Numbers.hide(call), 60, 0, 110, 50)); assertEquals(0, LiveLook.pick(now, Numbers.hide(msg), 0, 0, 50, 50))
        assertEquals("not as an older version sent it either", 1, LiveLook.pick(now, call, 60, 0, 110, 50))
        assertFalse("nor is it said or shown", LiveLook.say(call, false, true, "en").any { it.isDigit() })
    }
    // What a screen reader adds is not the button's name
    @Test fun noDoubleTap() {
        assertEquals("Phone + \u2022\u2022\u2022\u2022", LiveLook.clean("Phone + 1 2 3 4 5 6 7 8 9 0 1 2, Double tap to call."))
        assertEquals("December, \u2022\u2022\u2022\u2022", LiveLook.clean("December, 2026, Double tap to go to another date")); assertEquals("Weather, Updated 28/12 18:51", LiveLook.clean("Weather, Updated 28/12 18:51, Double tap for more"))
        assertEquals("Folder", LiveLook.clean("Folder:")); for (w in listOf("Double tap to like", "Double tap to wake", "Settings", "18:51")) assertEquals(w, LiveLook.clean(w))
        assertEquals("Tap \u201CDecember\u201D.", LiveLook.say("December, 2026, Double tap to go to another date", false, true, "en")); assertEquals("Tap \u201CVoice call\u201D.", LiveLook.say("Voice call, + \u2022\u2022\u2022\u2022", false, true, "en"))
        assertEquals("Tap here.", LiveLook.say("+\u2022\u2022\u2022\u2022", false, true, "en")); assertEquals("Tap \u201C\u2022\u2022\u2022\u2022 sold\u201D.", LiveLook.say("1500 sold", false, true, "en"))
    }
    @Test fun hiddenBeforeItIsSent() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue(g.substringAfter("private fun liveSnapshot()").substringBefore("private fun showLivePoint").contains("put(\"t\", LiveLook.clean(t, 120))"))
        assertTrue(g.contains("Numbers.hide(it.third, \"[number]\")"))
        assertTrue("the button is found by that name", g.contains("norm(ScreenWords.beforeNumber((it.text ?: it.contentDescription)?.toString())) == nk"))
        for (f in File(if (File("src/main/java").exists()) "src/main/java/zm/screenguide" else "app/src/main/java/zm/screenguide").listFiles()!!.filter { it.name.endsWith(".kt") && it.name != "Numbers.kt" })
            assertFalse("${f.name} hides numbers with a rule of its own", Regex("replace\\(Regex\\(\"\\\\\\\\d\\{\\d,\\}\"\\)").containsMatchIn(f.readText().replace("fun clean(msg: String)", "").lines().filter { !it.contains("[email]") }.joinToString("\n")))
    }
}
