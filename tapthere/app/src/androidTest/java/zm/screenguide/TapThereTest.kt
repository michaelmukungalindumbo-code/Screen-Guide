package zm.screenguide

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import java.util.regex.Pattern
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

// v0.183 (the owner, 29 and 30 Dec): TapThere's own page, on a phone, from the first time it is opened. Only in a build with whichApp=tapthere.
// All names and numbers are made up.
@RunWith(AndroidJUnit4::class)
class TapThereTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private val ctx = ins.targetContext; private lateinit var dev: UiDevice
    private fun sh(c: String) = dev.executeShellCommand(c)
    private fun shot(name: String) { Thread.sleep(500); sh("mkdir -p /data/local/tmp/screens"); sh("screencap -p /data/local/tmp/screens/tt-$name.png") }
    private fun forget() { try { ins.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).let { it.serviceInfo = it.serviceInfo } } catch (_: Exception) {} }
    private fun has(s: BySelector) = try { dev.hasObject(s) } finally { forget() }
    private fun waitHas(s: BySelector, ms: Long = 9000): Boolean { val t = System.currentTimeMillis(); while (!has(s)) { if (System.currentTimeMillis() - t > ms) return false; Thread.sleep(120) }; return true }
    private fun box(s: BySelector): Rect? { for (i in 1..8) try { return dev.findObject(s)?.visibleBounds } catch (_: Exception) { Thread.sleep(150) } finally { forget() }; return null }
    private fun must(what: String, s: BySelector, ms: Long = 9000) { if (!waitHas(s, ms)) { shot("problem"); fail("$what: $s is not there") } }
    private fun find(s: BySelector): Rect {   // it may be further down
        for (i in 1..6) { box(s)?.let { if (it.height() >= 14 && it.bottom <= dev.displayHeight - 8) return it }; sh("input swipe ${dev.displayWidth / 2} ${dev.displayHeight * 70 / 100} ${dev.displayWidth / 2} ${dev.displayHeight * 45 / 100} 400"); Thread.sleep(900) }
        shot("problem"); fail("$s is not on the page"); return Rect()
    }
    private fun tap(s: BySelector) { val r = find(s); sh("input tap ${r.centerX()} ${r.centerY()}"); Thread.sleep(700) }
    private fun until(what: String, ms: Long = 12000, ok: () -> Boolean) { val t = System.currentTimeMillis(); while (!ok()) { if (System.currentTimeMillis() - t > ms) { shot("problem"); fail(what) }; Thread.sleep(80) } }
    private fun service(on: Boolean) {
        if (on) { sh("settings put secure enabled_accessibility_services ${ctx.packageName}/zm.screenguide.GuideService"); sh("settings put secure accessibility_enabled 1"); for (i in 1..40) { if (sh("dumpsys accessibility").contains(Regex("Bound services:\\{Service\\[label=${App.name}"))) break; Thread.sleep(250) } }
        else { sh("settings delete secure enabled_accessibility_services"); Thread.sleep(1500) }
    }
    private fun launch() = ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    private fun open() { launch(); must("the page", By.desc("Menu")); Thread.sleep(700) }
    private fun words(t: String) = By.pkg(ctx.packageName).text(t); private fun starts(t: String) = By.pkg(ctx.packageName).textStartsWith(t)

    @Volatile private var here = false; @Volatile private var works = true; @Volatile private var slow = 0L; private val question = "How do you want to send the link?"; private val said = java.util.Collections.synchronizedList(ArrayList<String>())
    @Before fun on() {
        assumeTrue(App.help)
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES; Configurator.getInstance().waitForIdleTimeout = 0
        dev = UiDevice.getInstance(ins); ctx.getSharedPreferences("sg", 0).edit().clear().putBoolean("how_seen", true).commit(); ctx.getSharedPreferences("helpers", 0).edit().clear().commit(); Profile.set(ctx, "theme", "light"); Guides.load(ctx); Guides.setLang(ctx, "en")
        here = false; works = true; HelpUpdate.standIn = null; HelpUpdate.noFile = false; HelpUpdate.mayStandIn = null; said.clear(); Live.stop(); Helpers.now = ""; Helpers.choosing = false; slow = 0L
        Server.standIn = { path, body -> said.add("$path $body")
            if (path == "/live/start") { if (slow > 0) Thread.sleep(slow); if (works) 200 to "{\"id\":\"tt\",\"key\":\"k\",\"url\":\"https://example.org/live/tt\"}" else 503 to "{\"detail\":\"Please try again in a minute.\"}" } else 200 to JSONObject().put("helper", here).put("point", JSONObject.NULL).toString() }
    }
    @After fun off() { if (!App.help) return; HelpHome.asIfWhatsApp = false; Live.stop(); Server.standIn = null; Profile.set(ctx, "theme", "auto"); sh("settings put system font_scale 1.0"); service(true); dev.pressHome(); Thread.sleep(500) }

    @Test fun theFirstMinute() {
        service(false)
        for (look in listOf("dark", "light")) { Profile.set(ctx, "theme", look); open(); must("it says what it does before anything", words("One step before you start")); shot("1-setup-$look") }
        assertTrue("what is read, and who gets it", has(By.pkg(ctx.packageName).textContains("sends them to that helper"))); find(words("Privacy policy")); shot("1-setup-down")
        tap(words("I agree, switch it on")); until("the phone's settings") { dev.currentPackageName == "com.android.settings" }; Thread.sleep(1500); shot("2-the-switch")
        dev.pressBack(); Thread.sleep(900); if (dev.currentPackageName != ctx.packageName) open(); must("it says where the switch is", starts("On your ")); shot("3-not-on-yet")
        service(true); must("it sees by itself that it is on", words("Need help with your phone?"), 12000); shot("4-first"); assertNotNull(box(By.desc("Get help")))
        Profile.set(ctx, "theme", "dark"); open(); shot("4-first-dark"); val b = box(By.desc("Get help"))!!; assertTrue("a big button: $b", b.width() >= dev.displayWidth * 34 / 100 && b.bottom < dev.displayHeight)
        // The choice, and what it means
        tap(By.desc("Only words")); must("it says so", starts("No pictures, only the words")); shot("5-only-words"); assertFalse("the front page is for asking: this is in the tutorial (0.10)", has(starts("They can never tap")) || has(starts("They never see bank"))); val low = box(starts("No pictures, only the words"))!!; assertTrue("all of it in sight: $low", low.bottom <= dev.displayHeight - 8)
        sh("settings put system font_scale 1.3"); Thread.sleep(2500); open(); shot("6-big-words"); assertNotNull(box(By.desc("Get help")))
    }
    // 0.11 (the owner, 31 Dec: "Why can't I update it like I update screen guide")
    @Test fun aNewVersion() {
        service(true); var says: String? = """{"version":"99.1","bytes":3400000,"new":"The helper sees a new page sooner."}"""; HelpUpdate.standIn = { says }; HelpUpdate.noFile = true; HelpUpdate.mayStandIn = false
        try {
            launch(); must("it says so by itself", words("Ngeya 99.1 is ready")); assertTrue(has(words("The helper sees a new page sooner.")) && has(words("3 MB to download. Ngeya stays switched on."))); shot("50-new-version")
            tap(words("Later")); assertFalse(has(words("Update"))); ctx.getSharedPreferences("sg", 0).edit().putLong("update_checked", 0L).commit(); open(); Thread.sleep(2500); assertFalse("by itself only once", has(words("Ngeya 99.1 is ready")))
            tap(By.desc("Menu")); must("in the menu", words("Check for updates")); find(words("Check for updates")); shot("51-menu"); tap(words("Check for updates")); must("asked: again", words("Ngeya 99.1 is ready")); tap(words("Update"))
            must("the phone must allow it once", words("One thing first")); shot("52-allow"); tap(words("Open the page")); until("the phone's page") { dev.currentPackageName == "com.android.settings" }; Thread.sleep(1200); shot("53-the-phones-page")
            // Android 11 closes Ngeya at the moment it is allowed: so not only back, but opened anew
            HelpUpdate.mayStandIn = true; launch(); must("it goes on by itself; here the download breaks off", starts("The download did not finish"), 12000); shot("54-no-download"); tap(words("OK"))
            says = """{"version":"0.1","bytes":3400000}"""; tap(By.desc("Menu")); tap(words("Check for updates")); must("nothing newer", words("You have the newest Ngeya.")); tap(words("OK")); says = null; tap(By.desc("Menu")); tap(words("Check for updates")); must("no internet", starts("I could not check")); tap(words("OK"))
            // Never in the middle of help
            says = """{"version":"99.2","bytes":3400000}"""; ctx.getSharedPreferences("sg", 0).edit().putLong("update_checked", 0L).commit(); Live.start("tt", "k", "https://example.org/live/tt", false); open(); Thread.sleep(2500); assertFalse(has(words("Ngeya 99.2 is ready")))
        } finally { HelpUpdate.standIn = null; HelpUpdate.noFile = false; HelpUpdate.mayStandIn = null }
    }
    // 0.10 (the owner, 31 Dec: "Some of this information should be in the tutorial")
    @Test fun theTutorial() {
        val titles = HowItWorks.PAGES.map { it.title }; service(false)
        fun fresh() { ctx.getSharedPreferences("sg", 0).edit().clear().commit(); ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); must("the tutorial comes first", words(titles[0])); Thread.sleep(500) }
        fun next(t: String) { val r = box(words(t))!!; assertTrue("$t is on the page: $r", r.height() >= 40 && r.bottom <= dev.displayHeight - 4); tap(words(t)) }
        try {
            for (look in listOf("dark", "light")) {
                Profile.set(ctx, "theme", look); fresh(); shot("40-how-1-$look"); next("Next"); must("the second page", words(titles[1])); assertTrue(has(starts("They can never tap or type for you"))); shot("40-how-2-$look")
                next("Next"); must("the third page", words(titles[2])); assertTrue(has(words("They never see bank, PIN or password screens")) && !has(words("Skip"))); shot("40-how-3-$look"); val low = box(words("When nobody is helping you, nothing is sent"))!!; val b = box(words("Start"))!!; assertTrue("all three are in sight on a small phone: $low above $b", low.height() >= 30 && low.bottom < b.top - 20)
            }
            dev.pressBack(); must("back: the page before", words(titles[1])); next("Next"); next("Start"); must("then what was there before", words("One step before you start")); open(); assertFalse("only the first time", has(words(titles[0])))
            fresh(); tap(words("Skip")); must("skipped", words("One step before you start"))
            service(true); must("it is on", words("Need help with your phone?"), 12000); tap(By.desc("Menu")); shot("41-menu"); tap(words("How ${App.name} works")); must("again, from the menu", words(titles[0])); dev.pressBack(); must("back to the front page", words("Need help with your phone?"))
            sh("settings put system font_scale 1.3"); Thread.sleep(2500); fresh(); shot("42-how-1-big"); next("Next"); shot("42-how-2-big"); next("Next"); shot("42-how-3-big"); next("Start")
        } finally { sh("settings put system font_scale 1.0"); Thread.sleep(1500) }
    }
    // 0.6 (the owner's recording, 30 Dec): installed from a file, so Android has locked the switch. One step at a time, and back by itself.
    @Test fun theSwitchIsLocked() {
        try {
            SwitchOn.asIfFile = true; service(false); open(); must("what it does comes first", words("One step before you start")); tap(words("I agree, switch it on")); until("the list") { dev.currentPackageName == "com.android.settings" }; Thread.sleep(1200)
            dev.pressBack(); Thread.sleep(900); if (dev.currentPackageName != ctx.packageName) open(); must("the second step", words("Open App info")); shot("28-step-2"); box(words("Open App info")).let { assertTrue("the button is on the page: $it", it != null && it.bottom <= dev.displayHeight - 4) }
            tap(words("Open App info")); until("App info") { dev.currentPackageName == "com.android.settings" }; Thread.sleep(1200); dev.pressBack(); Thread.sleep(900); if (dev.currentPackageName != ctx.packageName) open(); must("the last step", words("Open the switch")); shot("29-step-3")
            tap(words("Tap ${App.name} in the list")); until("a step again, from its row") { dev.currentPackageName == "com.android.settings" }; dev.pressBack(); Thread.sleep(900); if (dev.currentPackageName != ctx.packageName) open(); tap(words("Allow it")); until("App info") { dev.currentPackageName == "com.android.settings" }; dev.pressBack(); Thread.sleep(900); if (dev.currentPackageName != ctx.packageName) open()
            tap(words("Open the switch")); until("the list") { dev.currentPackageName == "com.android.settings" }; Thread.sleep(1200); assertFalse(has(words("Need help with your phone?")))
            service(true); until("it comes back by itself", 8000) { dev.currentPackageName == ctx.packageName }; must("and it is ready", words("Need help with your phone?")); shot("30-back-by-itself")
            // A new version is locked again: from the first step
            service(false); ctx.getSharedPreferences("sg", 0).edit().putInt("on_version", 1).commit(); open(); must("the first step", words("Open the list")); shot("31-step-1"); box(words("Open the list")).let { assertTrue("the button is on the page: $it", it != null && it.bottom <= dev.displayHeight - 4) }
            Profile.set(ctx, "theme", "dark"); open(); shot("31-step-1-dark"); service(true); Thread.sleep(1500)
        } finally { SwitchOn.asIfFile = null }
    }
    @Test fun askingAnotherWay() {
        service(true); open(); tap(By.desc("Get help")); must("who", words("Who should help you?")); shot("7-who"); works = false
        tap(words("Without a contact")); must("the server says no: it is said on the page", words("Please try again in a minute."), 15000); shot("8-no-link"); assertEquals(null, Live.id); works = true
        tap(By.desc("Get help")); tap(words("Without a contact")); until("it is on") { Live.id == "tt" }; assertTrue("My screen was chosen", Live.pictures); must("they choose", words(question)); tap(words("Another app")); until("the phone's own list") { dev.currentPackageName != ctx.packageName }; Thread.sleep(2000); shot("9-send-with"); assertFalse("the side buttons lie over the people", has(By.desc("Stop live help")))
        assertTrue("the server is told which app this is", said.any { it.startsWith("/live/start") && it.contains("Ngeya") })
        dev.pressBack(); must("waiting", words("Waiting for your helper")); shot("10-waiting"); tap(words("Send it again, or another way")); must("the ways", words(question)); tap(words("Copy the link")); Thread.sleep(500)
        here = true; until("they came") { Live.helper }; must("the page says so", words("Your helper is here")); shot("11-here"); assertTrue("both ways to answer", has(words("Speak to your helper")) && has(words("Type to your helper"))); assertTrue("Stop is on the page", box(words("Stop"))?.let { it.bottom <= dev.displayHeight - 4 } == true); assertFalse("the same said twice", has(starts("Your helper cannot see")))
        tap(words("Go to my home screen")); must("the side buttons", By.desc("Stop live help")); Thread.sleep(1500); shot("12-on-the-home-screen")
        until("the screen goes to the helper", 20000) { said.any { it.contains("/screen") && it.contains("\"items\"") } }
        open(); must("back in the app", words("Your helper is here")); tap(words("Show only the words")); assertFalse(Live.pictures); tap(words("Stop")); until("it ends") { Live.id == null }; until("the server is told", 5000) { said.any { it.contains("/end") } }
        must("the first page again", words("Need help with your phone?"))
    }
    // 0.8 (the owner, 30 Dec: "why can't I pick how I share the link, why does it have to be automatic?"): every way is there each time, and nothing opens by itself, also not the way they took last
    @Test fun theyChooseTheWay() {
        HelpHome.asIfWhatsApp = true; service(true); Helpers.keep(ctx, listOf(Helpers.One("Aunt Mary", "0955000333", 0, 0L))); open(); must("the list", words("Aunt Mary")); assertFalse("nothing is said of somebody new", has(starts("Has not")) || has(starts("Helped you"))); shot("25-somebody-new")
        try {
            for (look in listOf("light", "dark")) { Profile.set(ctx, "theme", look); open(); tap(By.desc("Ask Aunt Mary")); must("the question, at once", words(question), 2500); for (w in listOf("WhatsApp", "SMS", "Another app", "Copy the link")) assertTrue(w, has(words(w))); until("the link is made", 15000) { Live.id == "tt" }; Thread.sleep(4000)
                assertEquals("another app opened by itself", ctx.packageName, dev.currentPackageName); must("still the question", words(question)); shot("22-the-ways-$look")
                box(words("Stop")).let { assertTrue("Stop is whole, without looking for it: $it", it != null && it.height() >= 56 * ctx.resources.displayMetrics.density && it.bottom <= dev.displayHeight - 4) }; if (look == "light") { tap(words("Stop")); until("it ends") { Live.id == null }; must("the list again", words("Who can help you now?")) } }
            // His phone: in flight mode, with Wi-Fi
            sh("settings put global airplane_mode_on 1"); must("it is said beside SMS", words("Flight mode: it may not go")); shot("22-flight-mode"); sh("settings put global airplane_mode_on 0"); until("and gone") { !has(starts("Flight mode")) }
            tap(words("SMS")); until("the message is written") { dev.currentPackageName != ctx.packageName }; Thread.sleep(2500); shot("23-the-sms"); assertEquals("sms", Helpers.all(ctx)[0].last); assertFalse("the side buttons lie over it", has(By.desc("Stop live help")))
            open(); must("sent, so now it waits", words("Waiting for Aunt Mary")); shot("26-sent-now-waiting"); box(words("Stop")).let { assertTrue("Stop is whole: $it", it != null && it.bottom <= dev.displayHeight - 4) }
            tap(words("Send it again, or another way")); must("every way again", words(question)); for (w in listOf("WhatsApp", "SMS", "Another app", "Copy the link")) assertTrue("$w is still there", has(words(w))); tap(words("Copy the link")); must("and waiting again", words("Waiting for Aunt Mary")); assertEquals("copy", Helpers.all(ctx)[0].last)
            here = true; must("they are here", words("Aunt Mary is here")); tap(words("Stop")); until("it ends") { Live.id == null }; here = false; open(); must("now there is something to say", words("Helped you today"))
            // Asked again: the same question, and only a word about the last time
            tap(By.desc("Ask Aunt Mary")); must("the question again", words(question)); must("what they took last", words("Last time")); until("the link is made", 15000) { Live.id == "tt" }; Thread.sleep(4000); assertEquals("the way of last time opened by itself", ctx.packageName, dev.currentPackageName); shot("27-last-time"); tap(words("Stop")); until("it ends") { Live.id == null }
            // Quicker than the link: it goes as soon as the link is there
            slow = 4000L; tap(By.desc("Ask Aunt Mary")); must("at once", words(question), 2500); tap(words("SMS")); assertEquals("there is no link yet", null, Live.id); must("it says so", words("One moment\u2026"), 2500); until("the message, by itself now: they had chosen", 15000) { dev.currentPackageName != ctx.packageName }; assertEquals("tt", Live.id); Thread.sleep(3000); open(); tap(words("Stop")); until("it ends") { Live.id == null }
            // Stop before the link is there: it ends, also on the server, and nothing opens
            said.clear(); tap(By.desc("Ask Aunt Mary")); must("at once", words(question), 2500); tap(words("Stop")); must("the list again", words("Who can help you now?"), 2500); until("the server is told", 12000) { said.any { it.contains("/live/tt/end") } }; assertEquals(null, Live.id); assertEquals(ctx.packageName, dev.currentPackageName)
        } finally { sh("settings put global airplane_mode_on 0") }
    }
    // The link is copied: that is a way too. With large letters. And Stop forgets the question.
    @Test fun copiedInPlaceOfSent() {
        HelpHome.asIfWhatsApp = true; service(true); sh("settings put system font_scale 1.3"); Thread.sleep(2500); Helpers.keep(ctx, listOf(Helpers.One("Chanda Mwape", "0966000222", 0, 0L))); open()
        tap(By.desc("Ask Chanda Mwape")); until("asked", 15000) { Live.id == "tt" }; must("the question", words(question)); shot("27-the-question-big"); tap(words("Copy the link")); must("it waits now", words("Waiting for Chanda"))
        tap(words("Stop")); until("it ends") { Live.id == null }; tap(By.desc("Ask Chanda Mwape")); until("asked", 15000) { Live.id == "tt" }; must("asked again", words(question)); tap(words("Stop")); until("it ends") { Live.id == null }; assertFalse(Helpers.choosing)
    }
    // 0.2 (the owner's phone, 30 Dec): "Watchin". Every word under a side button is whole, with the largest letters too
    @Test fun wholeWordsAtTheSide() {
        val cut = ArrayList<String>(); var looked = 0
        ins.runOnMainSync { for (f in listOf(1f, 1.15f, 1.3f, 2f)) for (w in listOf("Watching", "Waiting", "Speak", "Type", "Repeat", "Stop", "Here")) {
            val c = ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { fontScale = f }); val b = GuideLook.sideButton(c, "people", w, w, GuideLook.INK) {}; val d = c.resources.displayMetrics.density
            b.measure(android.view.View.MeasureSpec.makeMeasureSpec((64 * d).toInt(), android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec((62 * d).toInt(), android.view.View.MeasureSpec.EXACTLY)); b.layout(0, 0, b.measuredWidth, b.measuredHeight)
            val t = b.getChildAt(1) as android.widget.TextView; looked++; if (t.layout.getLineEnd(0) != w.length || t.layout.getLineWidth(0) > 64 * d || t.bottom > b.height) cut.add("$w at $f: ${w.take(t.layout.getLineEnd(0))}, ${t.bottom} of ${b.height}")
        } }
        assertEquals(28, looked); assertTrue("cut: $cut", cut.isEmpty())
    }
    // 0.3 (the owner, 30 Dec: "Don't forget the icons should be uniform"). Large, to look at: the four buttons as they are at the side. And counted: all as thick, about as large.
    @Test fun theIconsAreAlike() {
        var pic: android.graphics.Bitmap? = null; val seen = LinkedHashMap<String, Pair<Int, Int>>()
        ins.runOnMainSync {
            val c = ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { densityDpi = 480 }); val d = 3
            val col = GuideLook.side(android.widget.LinearLayout(c)); for ((k, w, f) in listOf(Triple("people", "Watching", GuideLook.GREEN), Triple("mic", "Speak", GuideLook.GREEN), Triple("keys", "Type", GuideLook.GREEN), Triple("close", "Stop", GuideLook.RUST))) col.addView(GuideLook.sideButton(c, k, w, w, f) {})
            col.measure(0, 0); col.layout(0, 0, col.measuredWidth, col.measuredHeight); pic = android.graphics.Bitmap.createBitmap(col.width, col.height, android.graphics.Bitmap.Config.ARGB_8888).also { col.draw(android.graphics.Canvas(it)) }
            for (k in listOf("people", "mic", "keys")) {
                val v = IconView(c, k, GuideLook.INK); val n = 24 * d; v.measure(android.view.View.MeasureSpec.makeMeasureSpec(n, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(n, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, n, n)
                val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); val r = Rect(n, n, 0, 0); var ink = 0
                for (x in 0 until n) for (y in 0 until n) if (b.getPixel(x, y) ushr 24 > 128) { ink++; r.union(x, y) }; seen[k] = maxOf(r.width(), r.height()) * 100 / n to ink * 100 / (n * n)
            }
        }
        val out = java.io.ByteArrayOutputStream(); pic!!.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out); val w = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP); sh("mkdir -p /data/local/tmp/screens"); sh("sh -c echo\${IFS}$w|base64\${IFS}-d>/data/local/tmp/screens/tt-24-side-buttons.png")
        val size = seen.values.map { it.first }; val ink = seen.values.map { it.second }; assertTrue("not as large as each other: $seen", size.max() - size.min() <= 15 && size.min() >= 75); assertTrue("one is heavier: $seen", ink.max() - ink.min() <= 10)
    }
    @Test fun thePeopleWhoHelp() {
        // A contact, made up, in the phone's own list
        sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:"); val id = Regex("_id=(\\d+)").findAll(sh("content query --uri content://com.android.contacts/raw_contacts --projection _id")).last().groupValues[1]
        sh("content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Mutale"); sh("content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:+260977000111 --bind data2:i:2")
        service(true); open(); tap(By.desc("Get help")); tap(words("Choose from my contacts")); must("the phone's own list", By.text("Mutale"), 15000); shot("13-contacts"); box(By.text("Mutale"))!!.let { sh("input tap ${it.centerX()} ${it.centerY()}") }
        until("it is on", 15000) { Live.id == "tt" }; must("they choose", words(question)); shot("14-the-ways"); tap(words("SMS")); until("the message") { dev.currentPackageName != ctx.packageName }; Thread.sleep(2000); shot("14-the-message"); assertFalse("a name or a number was sent to the server: $said", said.any { it.contains("Mutale") || it.contains("977000") })
        open(); must("waiting for them", words("Waiting for Mutale")); shot("15-waiting-for"); here = true; must("they are here", words("Mutale is here")); shot("16-is-here"); tap(words("Stop")); until("it ends") { Live.id == null }
        // Now the page has them, with others who helped before
        val day = 86_400_000L; val now = System.currentTimeMillis()
        assertEquals("they helped once", listOf(1), Helpers.all(ctx).map { it.count })
        Helpers.keep(ctx, Helpers.all(ctx) + listOf(Helpers.One("Chanda Mwape", "0966000222", 4, now - day), Helpers.One("Aunt Mary", "0955000333", 1, now - 9 * day)))
        for (look in listOf("light", "dark")) { Profile.set(ctx, "theme", look); open(); must("the people", words("Who can help you now?")); shot("17-people-$look") }
        assertTrue(has(words("Helped you today")) && has(words("Helped you yesterday"))); find(starts("Pictures of your screen")); assertFalse("in the tutorial now", has(starts("They never see bank"))); shot("17-people-down"); open()
        tap(words("Chanda Mwape")); must("about them", words("Ask Chanda to help")); shot("18-one-person"); tap(words("Take Chanda off this list")); until("off the list") { Helpers.all(ctx).none { it.name.startsWith("Chanda") } }; Thread.sleep(900); assertFalse(has(words("Chanda Mwape")))
        here = false; tap(By.desc("Ask Aunt Mary")); until("asked with one tap", 15000) { Live.id == "tt" }; tap(words("SMS")); until("the message") { dev.currentPackageName != ctx.packageName }; Thread.sleep(2000); shot("19-asked"); open(); must("waiting", words("Waiting for Aunt Mary"))
        Live.stop(); Helpers.now = ""; must("the page follows", words("Who can help you now?")); tap(By.desc("Menu")); must("the menu", words("Look")); shot("20-menu"); tap(words("Look")); must("the looks", words("Light")); shot("21-look"); tap(words("Light")); must("light now", By.desc("Menu")); assertEquals("light", Profile.str(ctx, "theme", "auto"))
    }
}
