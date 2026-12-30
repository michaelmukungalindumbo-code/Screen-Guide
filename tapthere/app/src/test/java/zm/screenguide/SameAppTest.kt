package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.176, the owner's phone (Infinix, 29 Dec, 0.175): "How to share pictures" from Shared tasks said "Tap “Gallery”." with AI Gallery on the
// screen, and went on saying it inside AI Gallery.
class SameAppTest {
    private val his = listOf("AI Gallery" to "com.gallery20", "Photos" to "com.google.android.apps.photos", "Files" to "com.google.android.apps.nbu.files", "Messages" to "com.google.android.apps.messaging",
        "Phone" to "com.sh.smart.caller", "Contacts" to "com.google.android.contacts", "Clock" to "com.transsion.deskclock", "Chrome" to "com.android.chrome", "WhatsApp" to "com.whatsapp", "Recorder" to "com.transsion.soundrecorder",
        "Phone Master" to "com.transsion.phonemaster", "Settings" to "com.android.settings", "Drive" to "com.google.android.apps.docs")
    private fun s(w: String, app: String? = null, say: String = "Tap \u201C$w\u201D.") = Step(listOf(w), mapOf("en" to say, "ny" to "Dinani \u201C$w\u201D."), null, app = app)
    private fun guide(vararg st: Step, shade: Boolean = false) = Guide("shared", mapOf("en" to "t"), mapOf("en" to "Well done!"), st.toList(), emptyList(), "last_tap", shade = shade)
    private val sec = "com.sec.android.gallery3d"

    @Test fun hisGuide() {
        val g = SameApp.here(guide(s("Gallery", Teach.HOME), s("Share", sec), s("WhatsApp", sec), s("Send", "com.whatsapp")), his)
        assertEquals(listOf("AI Gallery", "Share", "WhatsApp", "Send"), g.steps.map { it.match.single() }); assertEquals("Tap \u201CAI Gallery\u201D.", g.steps[0].say["en"]); assertEquals("Dinani \u201CAI Gallery\u201D.", g.steps[0].say["ny"])
        val apps = g.steps.map { it.app }; assertEquals(listOf(Teach.HOME, "com.gallery20", "com.gallery20", "com.whatsapp"), apps)
        assertEquals("he opened it himself: on to the first step inside it", 1, StepNav.inItsApp(apps, 0, "com.gallery20"))
        assertEquals("shared", g.id); assertEquals("last_tap", g.doneWhen); assertSame("once", g, SameApp.here(g, his))
    }
    // Made before steps kept their app, as his may have been
    @Test fun anOldGuide() {
        val g = SameApp.here(guide(s("Gallery"), s("Share"), s("WhatsApp")), his); assertEquals("AI Gallery", g.steps[0].match.single())
        val p = Teach.placed(g) { w -> his.firstOrNull { it.first == w }?.second }; assertEquals(listOf(Teach.HOME, "com.gallery20", "com.gallery20"), p.steps.map { it.app })
        val t = SameApp.here(guide(s("Search"), s("My Files", say = "Type \u201CMy f\u201D, then tap \u201CMy Files\u201D."), s("Images")), his)
        assertEquals("Type \u201CFiles\u201D, then tap \u201CFiles\u201D.", t.steps[1].say["en"]); assertEquals("Files", t.steps[1].match.single())
        // a word inside the app is never an app's name
        val inside = guide(s("WhatsApp"), s("Gallery"), s("Send")); assertSame(inside, SameApp.here(inside, his))
    }
    @Test fun otherMakers() {
        fun first(w: String, pkg: String) = SameApp.here(guide(s(w, Teach.HOME), s("One", pkg), s("Two", pkg)), his).let { it.steps[0].match.single() to it.steps[1].app }
        assertEquals("Files" to "com.google.android.apps.nbu.files", first("My Files", "com.sec.android.app.myfiles")); assertEquals("Messages" to "com.google.android.apps.messaging", first("Messages", "com.samsung.android.messaging"))
        assertEquals("Phone" to "com.sh.smart.caller", first("Phone", "com.samsung.android.dialer")); assertEquals("Contacts" to "com.google.android.contacts", first("Contacts", "com.samsung.android.app.contacts"))
        assertEquals("Clock" to "com.transsion.deskclock", first("Clock", "com.sec.android.app.clockpackage")); assertEquals("Recorder" to "com.transsion.soundrecorder", first("Voice Recorder", "com.sec.android.app.voicenote"))
        assertEquals("Chrome" to "com.android.chrome", first("Internet", "com.sec.android.app.sbrowser"))
        assertEquals("the same app, by another name", "Files" to "com.google.android.apps.nbu.files", first("Files by Google", "com.google.android.apps.nbu.files"))
        // the other way round: made on his phone, followed on a Samsung
        val samsung = listOf("Gallery" to sec, "My Files" to "com.sec.android.app.myfiles", "Photos" to "com.google.android.apps.photos")
        assertEquals("Gallery", SameApp.here(guide(s("AI Gallery", Teach.HOME), s("Share", "com.gallery20")), samsung).steps[0].match.single())
    }
    @Test fun nothingElseChanges() {
        for (g in listOf(guide(s("Photos", Teach.HOME), s("Share", "com.google.android.apps.photos")), guide(s("WhatsApp", Teach.HOME), s("New chat", "com.whatsapp")), guide(s("Wi-Fi"), s("Network")), guide(s("Gallery")),
            guide(s("Drive", Teach.HOME), s("Scan", "com.google.android.apps.docs"), s("Next", "com.google.android.gms"), s("Files", "com.google.android.documentsui")), guide(s("Gallery"), s("Torch"), shade = true),
            guide(s("Duolingo", Teach.HOME), s("Start", "com.duolingo")), guide(s("Phone Master", Teach.HOME), s("Clean", "com.transsion.phonemaster")))) assertSame(g.steps[0].match[0], g, SameApp.here(g, his))
        val none = guide(s("Gallery", Teach.HOME), s("Share", sec)); assertSame("no gallery at all", none, SameApp.here(none, listOf("Drive" to "x", "Clock" to "y"))); assertSame(none, SameApp.here(none, emptyList()))
    }
    @Test fun theAppIsNotHere() {
        val icon = { p: String -> his.any { it.second == p } }
        assertEquals("com.duolingo", SameApp.notHere(listOf(Teach.HOME, "com.duolingo"), 0, icon)); assertNull(SameApp.notHere(listOf(Teach.HOME, "com.whatsapp"), 0, icon)); assertNull(SameApp.notHere(listOf(null, null), 0, icon))
        assertNull(SameApp.notHere(listOf(Teach.HOME, Teach.HOME, "com.duolingo"), 0, icon)); assertNull(SameApp.notHere(listOf(Teach.HOME, "com.google.android.documentsui"), 0, icon)); assertNull(SameApp.notHere(listOf(Teach.HOME), 0, icon))
        assertEquals("\u201CDuolingo\u201D is not on this phone, and this guide needs it. Get it from the Play Store, then start this guide again.", SameApp.missing("Duolingo", "com.duolingo"))
        assertTrue(SameApp.missing("Bixby", "com.samsung.android.bixby.agent").endsWith("It was made on another kind of phone."))
    }
    // v0.182 (the owner's phone, 29 Dec, 0.181, his taught "How to empty y…"): on a real phone the list of apps has both names of an app, the one under its
    // icon and its own, and "Files by Google" was not changed to "Files": he scrolled past Files to the end of the list. (The test above had one name each.)
    @Test fun anAppHasTwoNames() {
        val files = "com.google.android.apps.nbu.files"; val yt = "com.google.android.apps.youtube.music"
        val icons = his + listOf("YT Music" to yt, "Play Store" to "com.android.vending", "Phone " to "com.two", "People" to "com.two", "AI CAM" to "com.transsion.camera")
        val apps = icons + listOf("Files by Google" to files, "YouTube Music" to yt, "Google Play Store" to "com.android.vending", "Camera" to "com.transsion.camera")
        val g = SameApp.here(guide(s("Files by Google", Teach.HOME, "Type \u201CFile\u201D, then tap \u201CFiles by Google\u201D."), s("Menu", files), s("Bin", files)), apps, icons)
        assertEquals("Type \u201CFile\u201D, then tap \u201CFiles\u201D.", g.steps[0].say["en"]); assertEquals("its own name too: the phone's Search shows it", listOf("Files", "Files by Google"), g.steps[0].match)
        assertEquals(listOf("Menu", "Bin"), g.steps.drop(1).map { it.match.single() }); assertSame("once", g, SameApp.here(g, apps, icons))
        // whatever app the next step was seen in, or when that is not known; and any app, not only the kinds above
        fun first(w: String, vararg next: String?) = SameApp.here(Guide("shared", mapOf("en" to "t"), mapOf("en" to "d"), listOf(s(w, if (next[0] == null) null else Teach.HOME)) + next.map { s("One", it) }, emptyList()), apps, icons).steps[0].match.first()
        assertEquals("Files", first("Files by Google", Teach.INSIDE)); assertEquals("Files", first("Files by Google", "com.google.android.permissioncontroller")); assertEquals("Files", first("Files by Google", Teach.HOME, files))
        assertEquals("Files", first("Files by Google", null, null)); assertEquals("YT Music", first("YouTube Music", yt)); assertEquals("YT Music", first("YouTube Music", null, null)); assertEquals("Play Store", first("Google Play Store", "com.android.vending"))
        assertEquals("AI CAM", first("Camera", "com.transsion.camera")); assertEquals("a Samsung's camera", "AI CAM", first("Camera", "com.sec.android.app.camera"))
        for (w in listOf("Files", "YT Music", "Chrome", "Menu", "Bin")) assertEquals("as it is", w, first(w, "com.whatsapp"))
        // the name for the cards and the ring
        assertEquals("Files", SameApp.iconOf(files, "Files by Google", icons)); assertEquals("People", SameApp.iconOf("com.two", "People", icons)); assertEquals("People", SameApp.iconOf("com.two", "People and calls", icons)); assertNull(SameApp.iconOf("com.none", "None", icons))
    }
    @Test fun theNameUnderTheIconEverywhere() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        for (w in listOf("openPkg?.let { iconName(it) }", "Guides.aiApp = iconName(workPkg)", "Teach.opened(iconName(pkg))", "wrongCard(front, iconName(want)", "FindApp.wrongApp(iconName(front), want)")) assertTrue(w, g.contains(w))
    }
    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue("before its places are worked out", g.indexOf("Guides.keptApps(this).let { k -> SameApp.here(guide, k.apps, k.icons) }") in 1 until g.indexOf("Teach.placed(guide)"))
        assertTrue(g.contains("if (Guides.onRing == null) Step(st.match, st.say.mapValues { (_, v) -> StepNav.NO_HELPER_LOST"))
    }
}
