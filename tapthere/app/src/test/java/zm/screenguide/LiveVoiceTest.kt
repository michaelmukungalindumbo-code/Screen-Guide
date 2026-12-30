package zm.screenguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.180 (the owner, 29 Dec: "how can the person receiving instructions communicate", "voice notes can do")
class LiveVoiceTest {
    @Test fun theClock() {
        assertEquals("0:00", LiveVoice.time(0)); assertEquals("0:07", LiveVoice.time(7_900)); assertEquals("0:59", LiveVoice.time(59_999)); assertEquals("1:00", LiveVoice.time(LiveVoice.MOST_MS + 400)); assertEquals("0:00", LiveVoice.time(-5))
    }
    @Test fun quietSpeakingShowsToo() {
        assertFalse("a call has the microphone", LiveVoice.heard(0)); assertTrue(LiveVoice.heard(40))
        assertEquals(0f, LiveVoice.bar(0)); assertEquals(1f, LiveVoice.bar(32_767)); assertTrue(LiveVoice.bar(600) > 0.2f)
    }
    @Test fun aMinuteFits() {   // the server takes 500 KB of sound at most (1.28.5)
        assertTrue(LiveVoice.MOST_MS / 1000 * LiveVoice.BITS / 8 < 300_000)
    }
    @Test fun plainShortWords() {
        assertEquals(4, LiveVoice.QUICK.size); assertTrue(LiveVoice.QUICK.all { it.length <= 14 })
        for (t in listOf(LiveVoice.ABOUT, LiveVoice.HEARS, LiveVoice.FULL, LiveVoice.NOT_SENT, LiveVoice.NOT_SENT_TAP, LiveVoice.SILENT, LiveVoice.NO_MIC, LiveVoice.NOT_ALLOWED, LiveVoice.NOTE, LiveVoice.NO_SOUND, LiveVoice.NOT_HERE)) { assertTrue(t, t.length < 110); assertFalse(t, t.contains("\u2014")) }
        for (t in listOf(LiveLook.JOINED, LiveShot.JOINED)) assertTrue("they are told how to answer, with the words on the two buttons", t.contains("tap Speak or Type") && !t.contains("tap Answer"))
        // TapThere 0.3: Repeat gave its place to Type; the card itself plays it again
        for (t in listOf(LiveVoice.NOTE, LiveVoice.NO_SOUND, LiveVoice.NOT_HERE)) { assertTrue(t, t.contains("tap here", true)); assertFalse(t, t.contains("Repeat")) }
        assertTrue("time enough to tap the card", LiveVoice.CARD_MS in 6_000L..10_000L)
    }
    @Test fun onlyWhileThePanelIsOpen() {
        Live.panel = false; Live.panelGone = 0L; Live.id = null; assertFalse(Live.answering)
        Live.panel = true; assertFalse("no live help", Live.answering); Live.id = "x"; assertTrue(Live.answering)
        Live.panel = false; Live.panelGone = System.currentTimeMillis(); assertTrue("it is still going away", Live.answering); Live.panelGone -= LiveVoice.GONE_MS + 1; assertFalse(Live.answering); Live.id = null
    }
}
