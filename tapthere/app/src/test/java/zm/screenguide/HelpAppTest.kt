package zm.screenguide

import java.io.File
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.183 (the owner, 29 and 30 Dec): live help as an app of its own, TapThere, from the same source; and "just incase a user needs to type something instead of speaking".
class HelpAppTest {
    private fun file(p: String) = listOf(p, "app/$p").map { File(it) }.first { it.exists() }.readText()
    private fun src(f: String) = file("src/main/java/zm/screenguide/$f")

    // ---- typing ----
    @Test fun aCodeIsNeverTyped() {
        for (t in listOf("1234", "12 34", "482913", "4-8-2-9", "my pin is 1234", "PIN: 0000", "the password is Zambia1964", "The code they sent is 482913", "123.")) assertTrue(t, LiveVoice.secret(t))
        for (t in listOf("Yes", "I see two buttons", "It says 50", "Call 0977 000 111 for me", "My balance page is open", "Where is the blue one?", "5", "+260 977 000 111", "Step 2 is done")) assertFalse(t, LiveVoice.secret(t))
        val a = src("AnswerActivity.kt"); assertTrue(a.indexOf("if (LiveVoice.secret(t))") in 1 until a.indexOf("send(t, null, true)")); assertTrue("the server takes 160 letters", LiveVoice.MOST_LETTERS == 160 && a.contains("LengthFilter(LiveVoice.MOST_LETTERS)"))
    }

    // ---- the people who help ----
    private val day = 86_400_000L
    @Test fun theListOfHelpers() {
        var l = Helpers.with(emptyList(), " Mutale Banda ", "0977 000 111"); l = Helpers.with(l, "Chanda", "0966000222"); assertEquals(listOf("Chanda", "Mutale Banda"), l.map { it.name })
        l = Helpers.helped(l, "+260977000111", 5 * day); assertEquals("the one who helped last comes first", listOf("Mutale Banda", "Chanda"), l.map { it.name }); assertEquals(1, l[0].count)
        l = Helpers.with(l, "Mutale B", "+260 977 000 111"); assertEquals("the same phone, once, and what it did stays", 2, l.size); assertEquals("Mutale B", l[0].name); assertEquals(1, l[0].count)
        assertEquals("kept and read again", l.map { listOf(it.name, it.number, it.count, it.at) }, Helpers.parse(Helpers.text(l)).map { listOf(it.name, it.number, it.count, it.at) })
        assertEquals(listOf("Chanda"), Helpers.without(l, "0977000111").map { it.name }); assertEquals("nobody of that number", 2, Helpers.helped(l, "0955", 1L).size)
        for (bad in listOf(null, "", "not json", "{}", "[1,2]", "[{\"n\":\"x\"}]")) assertTrue("$bad", Helpers.parse(bad).isEmpty())
        var many = emptyList<Helpers.One>(); for (i in 0..9) many = Helpers.with(many, "P$i", "097700010$i"); assertEquals(Helpers.MOST, many.size); assertEquals("P9", many[0].name)
    }
    // TapThere 0.2 (30 Dec): the helper had no WhatsApp. Reached by SMS once, so by SMS the next time too.
    @Test fun theWayTheyAreReached() {
        var l = Helpers.with(Helpers.with(emptyList(), "Chanda", "0966000222"), "Mutale", "0977000111"); assertTrue(l.none { it.sms })
        l = Helpers.by(l, "+260 977 000 111", true); assertEquals("only this one, in the same place", listOf("Mutale" to true, "Chanda" to false), l.map { it.name to it.sms })
        assertEquals("kept and read again", listOf(true, false), Helpers.parse(Helpers.text(l)).map { it.sms }); assertTrue(Helpers.helped(l, "0977000111", 5L)[0].sms); assertTrue(Helpers.with(l, "Mutale B", "0977000111")[0].sms)
        assertFalse("and back", Helpers.by(l, "0977000111", false)[0].sms); assertFalse("a list from before", Helpers.parse("[{\"n\":\"x\",\"p\":\"0977000111\"}]")[0].sms); assertFalse(src("HelpHome.kt").contains("asIfWhatsApp = true"))
    }
    // 0.5 (the owner, 30 Dec): Ask went to WhatsApp by itself, and this helper has none. Asked the first time, then the way that worked.
    @Test fun nobodyIsTakenToWhatsAppOnAGuess() {
        fun of(l: List<Helpers.One>, wa: Boolean = true) = Helpers.way(l[0], wa)
        val new = Helpers.with(emptyList(), "Mutale", "0977000111"); assertEquals(Helpers.ASK, of(new)); assertEquals("this phone has no WhatsApp: only one way", Helpers.SMS, of(new, false))
        assertEquals("an SMS always works", Helpers.SMS, of(Helpers.by(new, "0977000111", true))); assertEquals("WhatsApp was tried, nobody came", Helpers.ASK, of(Helpers.by(new, "0977000111", false)))
        val came = Helpers.helped(new, "0977000111", 5L, true); assertEquals("they came from there", Helpers.WHATSAPP, of(came)); assertEquals("came by a copied link", Helpers.ASK, of(Helpers.helped(new, "0977000111", 5L)))
        assertEquals("kept and read again", Helpers.WHATSAPP, of(Helpers.parse(Helpers.text(came)))); assertEquals("once is enough", Helpers.WHATSAPP, of(Helpers.helped(came, "0977000111", 6L))); assertEquals("chosen again from the contacts", Helpers.WHATSAPP, of(Helpers.with(came, "Mutale B", "+260977000111")))
        val sms = Helpers.by(came, "0977000111", true); assertEquals("they said SMS now", Helpers.SMS, of(sms)); assertEquals("and back", Helpers.WHATSAPP, of(Helpers.by(sms, "0977000111", false)))
        assertEquals("a list from before", Helpers.ASK, of(Helpers.parse("[{\"n\":\"x\",\"p\":\"0977000111\",\"c\":2}]")))
    }
    @Test fun oneSmsNotTwo() {
        val link = "https://screen-guide-server.onrender.com/live/" + "x".repeat(16)   // as the server makes it
        for (pics in listOf(true, false)) { Live.start("x", "k", link, pics); val t = Live.sms(); assertTrue("${t.length} letters", t.length <= 160 && t.endsWith("\n$link") && t.all { it.code in 10..126 }) }
        Live.id = null; Live.url = ""; Live.pictures = false; assertTrue(src("HelpHome.kt").contains("putExtra(\"sms_body\", Live.sms())"))
    }
    @Test fun thePanelIsOverWhenItCloses() {
        val a = src("AnswerActivity.kt"); assertTrue("not when Android gets to onStop", a.contains("override fun onPause() { super.onPause(); if (isFinishing) { drop(); gone() } }"))
        Live.panelGone = 0L; assertFalse(Live.closing); Live.panelGone = System.currentTimeMillis(); assertTrue(Live.closing); Live.panelGone -= LiveVoice.CLOSED_MS + 1; assertFalse(Live.closing); Live.panelGone = 0L; assertTrue(LiveVoice.CLOSED_MS > LiveVoice.GONE_MS)
    }
    @Test fun whatIsSaidOfThem() {
        fun o(c: Int) = Helpers.One("x", "0977000111", c, 0)
        assertEquals("of somebody new, nothing", "", Helpers.line(o(0), 0)); assertEquals("Helped you today", Helpers.line(o(3), 0)); assertEquals("Helped you yesterday", Helpers.line(o(1), 1)); assertEquals("Helped you once", Helpers.line(o(1), 9)); assertEquals("Helped you 4 times", Helpers.line(o(4), 9))
        val z = TimeZone.getTimeZone("Africa/Lusaka"); val eve = 10 * day + 20 * 3_600_000L; assertEquals("late last night is yesterday", 1, Helpers.days(eve, eve + 4 * 3_600_000L, z)); assertEquals(0, Helpers.days(eve, eve + 3_600_000L, z))
        assertEquals("Mutale", Helpers.short("Mutale Banda")); assertEquals("Mr Banda", Helpers.short("Mr Banda John")); assertEquals("Aunt Mary", Helpers.short("Aunt Mary")); assertEquals("M", Helpers.letter("mutale")); assertEquals("?", Helpers.letter("  "))
    }
    @Test fun theNumberWhatsAppWants() {
        assertEquals("260977000111", Helpers.whole("0977 000 111", "zm")); assertEquals("260977000111", Helpers.whole("+260 977-000-111", "")); assertEquals("260977000111", Helpers.whole("00260977000111", "za")); assertEquals("260977000111", Helpers.whole("260977000111", "ZM")); assertEquals("260977000111", Helpers.whole("977000111", "zm"))
        assertEquals("27821234567", Helpers.whole("082 123 4567", "za")); assertNull("a country we do not know: never a guess", Helpers.whole("0977000111", "xx")); assertNull(Helpers.whole("115", "zm"))
    }

    // ---- two apps, one source ----
    @Test fun whichAppThisIs() {
        assertEquals(BuildConfig.HELP_APP, App.help); assertEquals(if (App.help) "Ngeya" else "ScreenGuide", App.name); assertTrue(LiveLook.JOINED_HERE.contains(App.name)); assertTrue(LiveVoice.NOT_ALLOWED.startsWith(App.name))
        assertTrue("its page is known to both", LiveLook.ownPage(listOf("Help on their phone (Ngeya)")) && LiveLook.ownPage(listOf("Help on their phone (ScreenGuide)")))
    }
    // 0.4 (the owner, 30 Dec): TapThere became Ngeya. The phone shows the name from the manifest, our pages from App.kt: they must be the same word, and the old one is nowhere
    @Test fun oneNameEverywhere() {
        val m = file("src/help/AndroidManifest.xml"); assertEquals("on the home screen and in Accessibility", listOf("Ngeya", "Ngeya"), Regex("android:label=\"([^\"]*)\"").findAll(m).map { it.groupValues[1] }.toList())
        assertTrue(file("src/help/res/values/strings.xml").contains(">Ngeya lets someone you trust"))
        for (f in listOf("App.kt", "HelpHome.kt", "Helpers.kt", "LiveLook.kt", "LiveShot.kt", "LiveVoice.kt", "ScreenShare.kt", "AnswerActivity.kt", "GuideService.kt", "Guides.kt", "Server.kt"))
            assertFalse("the old name in words of $f", src(f).lines().any { it.substringBefore("//").contains("TapThere") })
    }
    // 0.6 (the owner's recording, 30 Dec): 41 of 101 seconds went to the switch that Android had locked
    @Test fun theLockedSwitch() {
        for (s in 3..4) { assertTrue(SwitchOn.locked(33, s)); assertTrue(SwitchOn.locked(36, s)); assertFalse("no such lock before Android 13", SwitchOn.locked(32, s)) }; for (s in 0..2) assertFalse("from a store", SwitchOn.locked(36, s))
        assertEquals(3, SwitchOn.STEPS.size); assertEquals(1, SwitchOn.after(0)); assertEquals(2, SwitchOn.after(1)); assertEquals("the last stays", 2, SwitchOn.after(2)); assertEquals(null, SwitchOn.asIfFile)
        for (s in SwitchOn.STEPS) assertTrue("Android cuts a longer one: ${s.toast}", s.toast.length <= 50)
        for (t in Regex("Toast.makeText\\(this, if \\(direct\\) \"([^\"]*)\" else \"([^\"]*)\"").find(src("HelpHome.kt"))!!.groupValues.drop(1)) assertTrue(t, t.replace("\${App.name}", "Ngeya").length <= 50)
        assertTrue(SwitchOn.soon(1000L, 1000L + SwitchOn.BACK_MS)); assertFalse("long after", SwitchOn.soon(1000L, 1001L + SwitchOn.BACK_MS)); assertFalse("never asked: the phone was started", SwitchOn.soon(0L, 5L)); assertFalse("the clock was changed", SwitchOn.soon(9000L, 5L))
    }
    @Test fun whatTapThereMayDo() {
        val m = file("src/help/AndroidManifest.xml")
        for (no in listOf("REQUEST_INSTALL", "READ_CONTACTS", "gms.ads", "LOCATION", "READ_MEDIA", "SYSTEM_ALERT", ".MainActivity", ".TestActivity", "CAMERA")) assertFalse(no, m.contains(no))
        assertTrue("the helpers' numbers are not in a backup", m.contains("android:allowBackup=\"false\"")); assertTrue(m.contains(".HelpHome") && m.contains(".AnswerActivity") && m.contains(".ShareService") && m.contains(".GuideService"))
        val g = file("build.gradle.kts"); assertTrue("no ads and no sign-in in it", g.contains("val google = if (help) \"compileOnly\" else \"implementation\"") && Regex("add\\(google, \"").findAll(g).count() == 4)
        val s = src("GuideService.kt"); assertTrue("it looks only while somebody helps", s.indexOf("if (App.help) return   // v0.183") in 1 until s.indexOf("errorCheck(e)\n"))
        val h = src("HelpHome.kt"); assertFalse("a helper's name or number is never sent", Regex("Server\\.\\w+\\([^)]*(?:number|name)").containsMatchIn(h)); assertTrue(h.contains("It never taps or types for you"))
        for (f in listOf("ScreenShare.kt", "LiveLook.kt", "LiveVoice.kt", "AnswerActivity.kt", "HelpHome.kt", "Helpers.kt")) for (w in Regex("\"[^\"\n]*\"").findAll(src(f)).map { it.value }) if (!w.contains("Help on their phone") && !w.contains("(ScreenGuide)")) assertFalse("$f says ScreenGuide in $w", w.contains("ScreenGuide"))
    }
}
