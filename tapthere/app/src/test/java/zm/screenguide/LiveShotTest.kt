package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.177: what a helper never sees in a picture of the screen, and when a picture is sent. All numbers here are invented.
class LiveShotTest {
    @Test fun theNetworksOwnMenuIsPrivate() {   // *115#: mobile money without an app
        assertTrue(LiveShot.networkMenu("com.android.phone", 700, 1600, false)); assertTrue(LiveShot.networkMenu("com.android.stk", 1600, 1600, true))
        assertFalse("Mobile networks fills the screen", LiveShot.networkMenu("com.android.phone", 1500, 1600, false)); assertFalse("a list to choose from: 4G or 3G", LiveShot.networkMenu("com.android.phone", 700, 1600, true))
        assertFalse(LiveShot.networkMenu("com.google.android.dialer", 700, 1600, false)); assertFalse(LiveShot.networkMenu("com.android.phone", 0, 1600, false))
    }
    @Test fun pagesAboutMoneyArePrivate() {
        for (w in listOf("Enter your PIN", "Enter PIN to confirm", "Enter 4 digit PIN", "Confirm your new password", "Type the OTP we sent", "Available balance", "Your account balance is K20", "Card number", "CVV", "One-time PIN", "Enter verification code"))
            assertTrue(w, LiveShot.moneyPage(listOf("Home", w)))
        for (w in listOf("Pin chat", "Pinned messages", "Balance your day", "New group", "Password settings", "Passwords & accounts", "Colour balance", "Camera", "Code of conduct", "Enter your name", "Pinterest")) assertFalse(w, LiveShot.moneyPage(listOf(w)))
    }
    @Test fun whatIsPaintedOver() {
        fun hidden(t: String) = LiveShot.cover(t).joinToString("|") { t.substring(it) }
        assertEquals("+123 45 6789012".drop(1), hidden("+123 45 6789012")); assertEquals("0123456789", hidden("Call me on 0123456789 today").split("|").first())
        for (t in listOf("Your code is 482", "G-123456 is your verification code", "New balance: K1,250.00", "PIN 12")) assertEquals("all of it", t, hidden(t))
        for (t in listOf("Good morning", "18:51", "29/12/2026", "2026-12-29", "3 new messages", "Page 1 of 2", "Dec 29, 2026 18:51", "QR code")) assertEquals(t, "", hidden(t))
        assertTrue(LiveShot.oneDigit("4", true)); assertFalse(LiveShot.oneDigit("4", false)); assertFalse(LiveShot.oneDigit("44", true)); assertFalse(LiveShot.oneDigit("", true))
        assertTrue("a call button shows no number", LiveShot.onlyIcon(100, 96, 2f)); assertFalse(LiveShot.onlyIcon(500, 96, 2f))
    }
    @Test fun codesAreHiddenInTheWordsToo() {
        assertEquals("Your code is \u2022\u2022\u2022\u2022", LiveLook.clean("Your code is 482")); assertFalse(LiveLook.clean("New balance: K1,250.00").any { it.isDigit() })
        for (t in listOf("Your code is 482", "New balance: K1,250.00", "QR code", "Good morning")) assertEquals("hidden once is hidden", LiveLook.clean(t), LiveLook.clean(LiveLook.clean(t)))
    }
    @Test fun onlyWhenSomethingChanged() {
        val a = IntArray(LiveShot.TW * LiveShot.TH) { 200 }; val b = a.copyOf()
        assertTrue("the first one", LiveShot.changed(null, a, emptyList())); assertFalse(LiveShot.changed(a, b, emptyList()))
        for (i in 0 until 4) b[i] = 0; assertFalse("a cursor that blinks", LiveShot.changed(a, b, emptyList())); for (i in 0 until 9) b[i] = 0; assertTrue(LiveShot.changed(a, b, emptyList()))
        assertFalse("our own ring", LiveShot.changed(a, b, listOf(intArrayOf(0, 0, 10, 2)))); for (i in a.indices) b[i] = 210; assertFalse("a little darker", LiveShot.changed(a, b, emptyList()))
        assertEquals(LiveShot.EVERY_MS, LiveShot.gap(3)); assertEquals("a video", LiveShot.SLOW_MS, LiveShot.gap(13))
    }
    @Test fun thePlaceIsStillThere() {
        val p = (1..10).map { "b$it" }.toSet()
        assertTrue(LiveShot.samePage(p, p)); assertTrue("one row more", LiveShot.samePage(p, p + "new" - "b1")); assertFalse(LiveShot.samePage(p, setOf("b1", "b2"))); assertTrue(LiveShot.samePage(emptySet(), emptySet())); assertFalse(LiveShot.samePage(emptySet(), p))
    }
    // v0.179 (the owner's test, 29 Dec): "Dec 2026" had a grey patch, and what is behind an open menu was not checked
    @Test fun aYearIsNoSecret() {
        for (t in listOf("Dec 2026", "December, 2026", "2026", "Grade 12 2024 papers", "\u00A9 2025", "2024/2025")) assertTrue(t, LiveShot.cover(t).isEmpty())
        for (t in listOf("1234", "2150", "0977 2012 345", "2012 345 678", "+260 1990 2000", "PIN 1990", "Your code is 2026")) assertFalse(t, LiveShot.cover(t).isEmpty())
        assertFalse("typed in a box: it can be a code", LiveShot.cover("1990", true).isEmpty())
    }
    @Test fun whatIsBehindAMenu() {
        assertTrue(LiveShot.wholeScreen(0, 0, 1200, 1824, 1200, 1920)); assertTrue("under the bar at the top", LiveShot.wholeScreen(0, 60, 720, 1504, 720, 1600))
        assertFalse("a menu", LiveShot.wholeScreen(800, 60, 1200, 960, 1200, 1920)); assertFalse("a question in the middle", LiveShot.wholeScreen(60, 600, 660, 1000, 720, 1600)); assertFalse("half a screen", LiveShot.wholeScreen(0, 0, 720, 780, 720, 1600)); assertFalse(LiveShot.wholeScreen(0, 0, 0, 0, 720, 1600))
        for (p in listOf("android", "com.android.systemui", "com.google.android.permissioncontroller", "com.android.intentresolver", "com.google.android.gms")) assertTrue(p, LiveShot.seeThrough(p))
        for (p in listOf("com.sec.android.gallery3d", "com.whatsapp", "com.android.settings", "com.android.chrome")) assertFalse(p, LiveShot.seeThrough(p))
    }
    @Test fun aNumberThatShowsThrough() {
        val a = IntArray(LiveShot.PW * LiveShot.PH) { if (it * 7 % 5 < 2) 20 else 235 }
        assertTrue(LiveShot.alike(a, a)); assertTrue("darker, behind a question", LiveShot.alike(a, IntArray(a.size) { a[it] * 4 / 10 })); assertFalse("other words there", LiveShot.alike(a, IntArray(a.size) { if (it * 3 % 7 < 3) 20 else 235 }))
        assertFalse("nothing there", LiveShot.alike(a, IntArray(a.size) { 235 })); assertFalse(LiveShot.alike(IntArray(a.size) { 200 }, IntArray(a.size) { 200 })); assertFalse(LiveShot.alike(a, IntArray(3)))
    }
    @Test fun wordsAndPictureBelongTogether() {
        val p = (1..20).map { "tap|0.1|0.$it" }
        assertTrue(LiveShot.steady(p, p)); assertTrue("a clock that ticks", LiveShot.steady(p, p.drop(1) + "text|0.5|0.5")); assertFalse("the page moved", LiveShot.steady(p, p.map { it + "5" })); assertFalse("more came", LiveShot.steady(p, p + p.map { it + "x" })); assertTrue(LiveShot.steady(emptyList(), emptyList())); assertFalse(LiveShot.steady(emptyList(), p))
    }
    // v0.178: older phones, by Android's own screen sharing
    @Test fun olderPhones() {
        assertEquals("the owner's tablet, 1200 x 1920", 864, LiveShot.tall(1200, 1920)); assertEquals(1200, LiveShot.tall(720, 1600)); assertEquals(0, LiveShot.tall(1080, 2221) % 2); assertEquals("turned round", 336, LiveShot.tall(1920, 1200)); assertEquals(1080, LiveShot.tall(0, 0))
        fun src(f: String) = listOf("src/main/$f", "app/src/main/$f").map { File(it) }.first { it.exists() }.readText()
        val k = "java/zm/screenguide/"
        val s = src(k + "ScreenShare.kt"); val g = src(k + "GuideService.kt"); val m = src(k + "MainActivity.kt")
        assertTrue("Android 11 and later never need it", s.contains("fun needed() = Build.VERSION.SDK_INT < 30 || force"))
        assertTrue("the same checks and paint for both ways", g.substringAfter("private fun liveBitmap()").substringBefore("private fun liveSnapshot()").contains("if (ScreenShare.on) return ScreenShare.bitmap()"))
        assertEquals("the only one that asks for the shared screen", 1, Regex("ScreenShare\\.bitmap\\(\\)").findAll(g + m).count())
        assertTrue("the phone asks each time", m.contains("if (pics && old && agreed == null) {") && m.contains("startActivityForResult(ScreenShare.ask(this), 12)"))
        assertTrue("it ends with live help", src(k + "Guides.kt").contains("fun stop() { id = null; pictures = false; ScreenShare.stop();"))
        assertTrue(src("AndroidManifest.xml").contains("<service android:name=\".ShareService\" android:exported=\"false\" android:foregroundServiceType=\"mediaProjection\"/>"))
    }
    // Ngeya 0.7 (the owner's two pictures of the helper's page, 30 Dec): a row that is one name with a number in it was painted over whole, and with it the "+" that lay on it
    private fun page(w: Int, h: Int, back: Int, vararg parts: IntArray) = IntArray(w * h) { i -> val x = i % w; val y = i / w; (parts.lastOrNull { x >= it[0] && y >= it[1] && x < it[2] && y < it[3] }?.get(4) ?: back) or (0xFF shl 24) }
    private fun hid(o: List<IntArray>, x: Int, y: Int) = o.any { x >= it[0] && y >= it[1] && x < it[2] && y < it[3] }
    @Test fun onlyTheWordsArePaintedOver() {
        val row = page(540, 84, 0x111314, intArrayOf(22, 12, 78, 68, 0x222527), intArrayOf(95, 16, 300, 40, 0xE1E4E6), intArrayOf(95, 48, 220, 64, 0xA0A6AA), intArrayOf(420, 30, 510, 84, 0x005620), intArrayOf(455, 50, 475, 70, 0xAAF0BE))
        val plus = intArrayOf(420, 30, 510, 120); val o = LiveShot.ink(row, 540, listOf(plus))!!.pieces
        for (y in 0 until 84) for (x in 0 until 540) { val c = row[y * 540 + x] and 0xFFFFFF; if (c != 0x111314 && x < 400) assertTrue("$x $y can be read", hid(o, x, y)) }
        assertFalse("the plus is there to see", hid(o, 465, 60) || hid(o, 430, 40)); assertFalse("the plain place between them", hid(o, 360, 20) || hid(o, 360, 60))
        assertTrue("a button with no colour of its own: painted over", LiveShot.ink(row, 540, listOf(intArrayOf(90, 10, 310, 70)))!!.pieces.let { hid(it, 200, 25) })
        assertTrue("nobody said that a button lies there", hid(LiveShot.ink(row, 540)!!.pieces, 465, 60))
        // Our own buttons over the end of the row: the words are one piece, and not all of the row to its end. Under ours nothing is known, so it gets the plain colour.
        val mine = page(540, 84, 0x111314, intArrayOf(95, 16, 300, 40, 0xE1E4E6), intArrayOf(290, 0, 540, 84, 0xFFFFFF)); val q = LiveShot.ink(mine, 540, emptyList(), listOf(intArrayOf(290, -20, 560, 200)))!!
        assertEquals(0x111314, q.back); assertEquals(1, q.pieces.size); assertTrue(hid(q.pieces, 200, 25)); assertFalse(hid(q.pieces, 400, 40) || hid(q.pieces, 200, 60))
        // Nearly all of the row is under our card: what is left of it has a plain background too
        assertTrue(LiveShot.ink(mine, 540, emptyList(), listOf(intArrayOf(20, 0, 540, 84))) != null)
        // A round button: a digit in its corner is painted over, the button is not, and there is no line beside it (its edge is a mix of both colours)
        val round = IntArray(540 * 84) { i -> val x = i % 540; val y = i / 540; val dx = maxOf(0, maxOf(340 - x, x - 460)); val dy = y - 42; val r = Math.sqrt((dx * dx + dy * dy).toDouble())
            (0xFF shl 24) or if (r <= 40) 0x005620 else if (r < 41.5) 0x083B1A else if (x in 302..312 && y in 4..14) 0xE1E4E6 else 0x111314 }
        val b = LiveShot.ink(round, 540, listOf(intArrayOf(300, 2, 500, 82)))!!; for (y in 4..14) for (x in 302..312) assertTrue("$x $y can be read", hid(b.pieces, x, y))
        assertFalse("the round button is there to see", hid(b.pieces, 400, 42) || hid(b.pieces, 440, 20) || hid(b.pieces, 499, 42)); assertEquals("only the digit: ${b.pieces.map { it.toList() }}", 1, b.pieces.size)
        // Darker behind a menu: hard to read is not hidden
        val dim = page(540, 84, 0x0A0B0C, intArrayOf(95, 16, 300, 40, 0x141516)); assertTrue(hid(LiveShot.ink(dim, 540)!!.pieces, 200, 25))
        // A picture, colours that run into each other, or a button over nearly all of it: all of it is painted over
        assertNull(LiveShot.ink(IntArray(540 * 84) { i -> (0xFF shl 24) or (i % 540 / 3 shl 16) or (i / 540 * 2) }, 540)); assertNull(LiveShot.ink(row, 540, listOf(intArrayOf(0, 0, 500, 84)))); assertNull(LiveShot.ink(IntArray(6), 3))
        assertEquals("a line of the next row at its edge is no word", 0, LiveShot.ink(page(300, 80, 0xBFD8CC, intArrayOf(0, 0, 300, 1, 0xFFFFFF), intArrayOf(0, 78, 300, 80, 0xFFFFFF)), 300)!!.pieces.size)
        val tight = LiveShot.ink(page(300, 40, 0xFFFFFF, intArrayOf(0, 0, 60, 40, 0x000000)), 300)!!.pieces.single(); assertTrue("words up to the edge: ${tight.toList()}", tight[0] - 2 <= 0 && tight[1] - 2 <= 0 && tight[3] + 2 >= 40)
        assertEquals("nothing there", 0, LiveShot.ink(page(200, 40, 0xFFFFFF), 200)!!.pieces.size)
    }
    // 0.14 (the owner's test, 1 Jan): Drive's scanner was taken for a small window over Drive, and the helper saw Drive's old menu for more than a minute
    @Test fun aWholePageOfGoogles() {
        val n = 400; val page = IntArray(n) { it * 37 % 255 }; val solid = IntArray(n) { 255 }
        assertTrue(LiveShot.opaque(solid, page, page)); assertTrue("a camera's picture moves", LiveShot.opaque(solid, page, IntArray(n) { if (it % 4 == 0) 255 - page[it] else page[it] }))
        assertFalse("the page before shows through", LiveShot.opaque(IntArray(n) { if (it < 120) 255 else 0 }, page, page)); assertFalse("through a dark film", LiveShot.opaque(IntArray(n) { if (it < 300) 255 else 150 }, page, page))
        assertFalse("not what is on the screen", LiveShot.opaque(solid, page, IntArray(n) { 0 })); assertFalse("too little seen of it", LiveShot.opaque(IntArray(40) { 255 }, IntArray(40), IntArray(40)))
        fun words(k: Int) = (0 until 12).map { i -> IntArray(144) { x -> if ((x * (k + 3) + i * 7) % 11 < 4) 220 else 20 } }
        val a = words(1); val dark = a.map { p -> IntArray(p.size) { p[it] * 2 / 5 } }
        assertTrue("the same page, darker", LiveShot.behind(a, dark)); assertFalse("another page", LiveShot.behind(a, words(5))); assertTrue("nothing to compare", LiveShot.behind(a.map { IntArray(144) { 9 } }, words(5))); assertTrue(LiveShot.behind(emptyList(), emptyList()))
        assertTrue("enough of it can be read", LiveShot.known(4, "")); assertFalse("it could be a password", LiveShot.known(2, "com.google.android.gms.auth.uiflows.Sign")); assertTrue("the scanner says little", LiveShot.known(1, "com.google.android.gms.mlkit.docscan.ui.Page"))
        for (f in java.io.File("src/main/java/zm/screenguide").listFiles()!!) assertFalse("only a phone test sets it: ${f.name}", f.readText().contains("LiveShot.alsoThrough ="))
    }
    // 0.9 (the owner, 30 Dec, MTN and Airtel: "the response time is taking forever")
    @Test fun asSmallAsTheNetworkNeeds() {
        assertEquals("good enough: it stays", 1, LiveShot.size(1, 1500)); assertEquals("quick: a better picture", 0, LiveShot.size(1, 400)); assertEquals(0, LiveShot.size(0, 400))
        assertEquals("slow", 2, LiveShot.size(1, 3000)); assertEquals("very slow: two at once", 3, LiveShot.size(1, 9000)); assertEquals(3, LiveShot.size(3, 60000)); assertEquals("not known yet", 1, LiveShot.FIRST)
        assertTrue("each one is smaller, and the words can still be read", LiveShot.SIZES.zipWithNext().all { (a, b) -> a.first > b.first && a.second > b.second } && LiveShot.SIZES.last().first >= 260); assertEquals(LiveShot.WIDTH, LiveShot.SIZES[0].first)
    }
    @Test fun theWordsGoFirst() {
        val a = (1..10).map { "row $it" }.toSet(); val b = (1..10).map { "other $it" }.toSet()
        assertTrue("nothing is known of the network yet", LiveShot.wordsFirst(0, null, a)); assertTrue("slow, and a new page", LiveShot.wordsFirst(3000, a, b))
        assertFalse("a quick network: the picture is there as soon", LiveShot.wordsFirst(1200, a, b)); assertFalse("the same page: they have its picture", LiveShot.wordsFirst(3000, a, a - "row 1" + "row one")); assertFalse("no words", LiveShot.wordsFirst(3000, a, emptySet()))
    }
    @Test fun noNewPictureForOurOwnRing() {
        val t = IntArray(LiveShot.TW * LiveShot.TH) { it % 200 }; val moved = IntArray(t.size) { t[(it + 70) % t.size] }
        assertTrue(LiveShot.still(true, true, false, t, t.copyOf())); assertFalse("another page", LiveShot.still(true, true, false, t, moved)); assertFalse("a word changed, too small to see here", LiveShot.still(true, true, true, t, t.copyOf()))
        assertFalse("our ring is in the picture", LiveShot.still(false, true, false, t, t.copyOf())); assertFalse("it was in the one before", LiveShot.still(true, false, false, t, t.copyOf())); assertFalse("none before", LiveShot.still(true, true, false, null, t))
    }
    @Test fun placesAreShort() { assertEquals("0.0472", LiveShot.part(34f / 720f).toString()); assertEquals("1.0", LiveShot.part(1.2f).toString()); assertEquals("0.0", LiveShot.part(-3f).toString()) }
    @Test fun theSamePlaceSeenTwice() {
        val a = IntArray(400) { it % 200 }; assertTrue(LiveShot.matches(a, a.copyOf())); assertTrue("a little lighter", LiveShot.matches(a, IntArray(400) { a[it] + 4 }))
        assertFalse("the page moved in between", LiveShot.matches(a, IntArray(400) { a[(it + 60) % 400] })); assertFalse(LiveShot.matches(a, IntArray(399))); assertFalse(LiveShot.matches(IntArray(0), IntArray(0)))
    }
    // The order in the service: checked, taken, checked again, painted, and only then made into what is sent
    @Test fun theWiring() {
        fun src(f: String) = listOf("src/main/java/zm/screenguide/$f", "app/src/main/java/zm/screenguide/$f").map { File(it) }.first { it.exists() }.readText()
        val g = src("GuideService.kt"); val p = g.substringAfter("private fun livePicture(").substringBefore("private fun liveBitmap()")
        val order = listOf("val before = liveCover()", "(liveBitmap() ?: run", "val after = liveCover()", "if (after.no == LiveNo.PRIVATE) { hidden = true; return@let }", "val full = before.full || solid && before.known", "if (!after.same(before) && !(full && !before.full && after.rects == before.rects)) {", "if (!full && hid) { hidden = true; return@let }", "liveNow() ?: run", "if (then.optBoolean(\"private\")) { hidden = true; return@let }", "if (ownNow != own) {", "liveWithout(s, app, ourAll, f)", "livePaint(c, s, r,", "if (full) out else liveCompose(out, if (lie) null else base, before.front, ringAt, f)", "liveOwnParts(android.graphics.Canvas(show), s, own, f)", "LiveShot.still(clean, wasClean, words, prev, t)", "val small = if (wide < LiveShot.WIDTH) Bitmap.createScaledBitmap(show, wide", "small.compress(", "Server.liveScreen(lid, key, send, last, iid, same = true", "Server.liveScreen(lid, key, send, last, iid, pic,").map { p.indexOf(it) }
        assertTrue("$order", order.all { it > 0 } && order == order.sorted())
        assertTrue("the app's own window is taken between the two checks too", p.indexOf("liveWindow()") in p.indexOf("val before = liveCover()")..p.indexOf("val after = liveCover()"))
        assertTrue("solid: only what the window's own picture says, and it was looked at twice", p.contains("val solid = before.page && after.page && app != null && liveOpaque(s, app, around, f)"))
        val c = g.substringAfter("private fun liveCover()").substringBefore("private fun letters("); assertTrue("every window is checked", c.contains("for (w in ws)") && c.contains("if (livePrivate(pkg, nodes, w, sh)) return LiveSeen(LiveNo.PRIVATE)"))
        assertTrue("an app that is opening is not private", c.contains("w.root ?: if (app) return LiveSeen(LiveNo.NOT_NOW)")); assertTrue("a private page leaves nothing behind", p.contains("if (hidden) { liveBase = null; liveStuck = emptyList() }"))
        assertTrue("words first: only where pictures go, and never from a menu over a private page", g.contains("if (pics) { liveWords(lid, snap!!); livePicture(") && g.contains("if (!Live.sameThere || liveHid) return") && g.contains("snap != null && !snap.optBoolean(\"private\")"))
        assertTrue("beside a menu the page behind it shows through: only the menu's own parts are taken", c.contains("if (own.intersect(part)) front.add(own)") && g.contains("front.forEach { livePart(c, now, it, f, 0f) }"))
        assertTrue("the words too", g.substringAfter("private fun liveSnapshot()").substringBefore("private fun showLivePoint").contains("livePrivate(pkg, nodes, null"))
        val live = src("Guides.kt").substringAfter("object Live {").substringBefore("object Voices"); assertTrue("chosen each time", live.contains("pics: Boolean = false") && live.contains("fun stop() { id = null; pictures = false;"))
    }
}
