package zm.screenguide

import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

// v0.169, the owner's phone (28 Dec, Infinix, 0.168): he taught "How to upload content on YouTube". Of ten steps, five were
// "What did you tap here?", and one said "Tap “0:40”", the length of his own video. The pages below are from that recording.
class TeachSlowPagesTest {
    private val player = listOf("Minimize", "Settings", "Previous video", "Play video", "Next video", "Enter fullscreen", "Subscribe", "Like", "Share", "Comments")
    private val home = listOf("Search", "Notifications", "Home", "Shorts", "Create", "You", "Expand miniplayer", "Play video", "Close miniplayer")
    private val loading = listOf("Video", "Short", "Live", "Close", "Settings")
    private val gallery = listOf("Close", "Settings", "Select more media", "0:29", "0:15", "0:45", "1:26", "Video", "Short", "Live")
    private val picker = listOf("Photos", "Collections", "Preview", "Done")
    private val editor = listOf("Exit editor", "Add sound", "Volume", "Text", "Effects", "Filters", "Stickers", "Captions", "More", "Edit", "Next")
    private val details = listOf("Navigate up", "Caption your Short", "Visibility", "Select audience", "Show more", "Upload Short")
    private val channel = listOf("Navigate up", "Search", "More options", "Analytics", "Edit channel", "Shorts", "Posts", "Home", "Create", "You")
    private fun says() = Teach.steps.map { it.say["en"] }
    @After fun clean() { Teach.reset(""); Teach.at = null }

    @Test fun aSlowPageIsNotATap() {
        assertTrue(Teach.explains(900, false, false)); assertTrue(Teach.explains(900, false, true))        // as before
        assertTrue(Teach.explains(2300, true, false))                                                      // the picker came 2.3 seconds after his tap
        assertTrue(Teach.explains(3000, false, false)); assertFalse(Teach.explains(4000, false, false)); assertFalse(Teach.explains(7000, true, false))
        assertFalse(Teach.explains(2300, false, true))                                                     // that tap has opened a page already: this one is another tap
        assertTrue(Teach.filled(loading, loading + gallery))                                               // Create: the page filled up
        assertFalse(Teach.filled(loading, picker)); assertFalse(Teach.filled(loading, loading))
        assertFalse(Teach.filled(home, home + listOf("Upload", "Scan", "Folder")))                         // a full page and a menu on it: a tap
        assertFalse(Teach.filled(listOf("Navigate up"), gallery))
    }

    @Test fun whatWasTappedForSure() {
        assertEquals("Minimize" to null, Teach.sure(listOf(player), home + "Home", false))
        assertEquals("Upload Short" to null, Teach.sure(listOf(details), channel + "Preparing 10%", false))
        assertEquals("Upload Short" to null, Teach.sure(listOf(editor, details, channel), channel + "Sending file", false))   // the channel came in quietly first
        assertEquals("Done" to Teach.CHOOSE, Teach.sure(listOf(picker), gallery, true))
        assertNull(Teach.sure(listOf(picker), gallery, false)); assertNull(Teach.sure(listOf(details), channel, false))        // nothing says it was sent
        assertNull(Teach.sure(listOf(listOf("Send", "Post", "Next")), listOf("Uploading"), false))                             // two could be it: ask
        assertNull(Teach.sure(emptyList(), home, false)); assertNull(Teach.sure(listOf(player), editor, false))
        assertTrue(Teach.isPicker("com.google.android.providers.media.module") && Teach.isPicker("com.android.documentsui")); assertFalse(Teach.isPicker("com.google.android.youtube"))
        assertEquals(listOf("Upload Short", "Next", "Text"), Teach.offer(listOf(listOf("Next", "Text"), listOf("Upload Short", "Next"))))
    }

    // A list to choose from closes with the tap, and the phone says nothing ("Screen timeout", then "5 minutes")
    @Test fun aListThatClosed() {
        val display = listOf("Navigate up", "Brightness level", "Dark theme", "Wallpaper", "Screen timeout", "Auto-rotate screen"); val times = listOf("15 seconds", "30 seconds", "5 minutes", "Cancel")
        assertTrue(Teach.closed(times, listOf(display, times), display))
        assertFalse("another page came: that is worked out as before", Teach.closed(times, listOf(display, times), editor))
        assertFalse("nothing to choose", Teach.closed(listOf("0971234567"), listOf(display), display)); assertFalse(Teach.closed(times, listOf(times), display))
    }

    // His whole task, as the phone told it, with what is worked out now: no question is left
    @Test fun hisYouTubeUpload() {
        Teach.reset("How to upload content on YouTube"); val yt = "com.google.android.youtube"
        Teach.at = Teach.HOME; assertTrue(Teach.opened("YouTube"))
        Teach.at = yt; Teach.sure(listOf(player), home, false)!!.let { assertTrue(Teach.surely(it.first, it.second)) }
        Teach.tap("Create", false, isIcon = true); Teach.tap("Select more media", false, isIcon = true)
        Teach.at = "com.google.android.providers.media.module"; Teach.sure(listOf(picker), gallery, true)!!.let { assertTrue(Teach.surely(it.first, it.second)) }
        Teach.at = yt; Teach.tap("0:40", false); Teach.tap("Next", false)
        Teach.sure(listOf(details), channel + "Preparing 10%", false)!!.let { assertTrue(Teach.surely(it.first, it.second)) }
        assertEquals(listOf("Tap “YouTube”.", "Tap “Minimize”.", "Tap “Create”.", "Tap “Select more media”.", "Choose yours, then tap “Done”.", "Tap the video you want.", "Tap “Next”.", "Tap “Upload Short”."), says())
        assertEquals(0, Teach.open()); assertEquals(8, Teach.guide()!!.steps.size)
    }

    // Following it on another phone: their videos have other lengths
    @Test fun otherPeopleHaveOtherVideos() {
        val own = Step(listOf("0:40"), mapOf("en" to "Tap “0:40”."), null, app = "com.google.android.youtube")   // taught before 0.169, or shared
        assertEquals("Tap the video you want.", Teach.theirs(own, gallery)); assertNull(Teach.theirs(own, editor)); assertNull(Teach.theirs(own, picker + "Video taken on Dec 24, 2026"))
        val done = Step(listOf("Done"), mapOf("en" to "Choose yours, then tap “Done”."), null)
        assertEquals("Choose yours, then tap “Done”.", Teach.theirs(done, listOf("Photos", "Collections", "Video taken on Dec 24, 2026")))
        assertNull(Teach.theirs(done, picker + "Video taken on Dec 24, 2026"))                                  // Done is there: the ring goes on it
        assertNull(Teach.theirs(Step(listOf("Next"), mapOf("en" to "Tap “Next”."), null), gallery))
        assertEquals("Tap the photo you want.", Teach.own("Photo taken on Nov 20, 2026")); assertNull(Teach.own("Next")); assertNull(Teach.own(null)); assertNull(Teach.own("Version 1:20 beta"))
        assertNull(Teach.own("6:30", "com.google.android.deskclock"))                                          // a time, not a video
    }

    @Test fun theWiring() {
        fun src(n: String) = listOf("src/main/java/zm/screenguide/$n", "app/src/main/java/zm/screenguide/$n").map { File(it) }.first { it.exists() }.readText()
        val g = src("GuideService.kt"); val scr = g.substringAfter("    private fun teachScreen() {").substringBefore("    // v0.101: the bar never covers")
        assertTrue(scr.contains("Teach.explains(t - teachTapAt, was != pkg, teachTapUsed)") && scr.contains("Teach.filled(buttons, teachButtons)) return"))
        assertTrue(scr.contains("Teach.sure(pages, ") && scr.contains("Teach.unknown(Teach.offer(pages))"))
        assertTrue(g.contains("teachSig = \"secret\"; teachPages.clear()"))                                    // a password screen: nothing kept, of the pages before either
        // The ring leaves with the tap in every guide, and never stands over the app that opened
        assertTrue(g.contains("if (Guides.active == null || ring == null || imeTop != null) return"))
        assertTrue(g.contains("if (tapOpening && ringRest > 0L) { if (isHome(pkg)) return else hideRing() }"))
        assertTrue(src("MainActivity.kt").contains("val have = Roads.byId(Roads.choose(t))"))                  // "I know this one already"
        assertEquals("yt_upload", Roads.choose("How to upload content on YouTube"))
    }
}
