package zm.screenguide

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith

// v0.161: a real guide, running on a phone: ScreenGuide's own service is switched on, and the cards, the ring and the side
// buttons are the real ones over the phone's own home screen. The other tests check each rule by itself; the owner's
// recordings of 23 Dec showed faults that only came up when they ran together (the wrong app; the card over Stop).
@RunWith(AndroidJUnit4::class)
class LiveGuideTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx = ins.targetContext
    private lateinit var dev: UiDevice
    private val settings = "com.android.settings"

    private fun sh(c: String) = dev.executeShellCommand(c)
    private fun shot(name: String) { Thread.sleep(400); sh("mkdir -p /data/local/tmp/screens"); sh("screencap -p /data/local/tmp/screens/$name.png") }

    // 28 Dec: one run stopped in the middle of a guide: Android said ScreenGuide had not answered a tap for 5 seconds ("keyDispatchingTimedOut"),
    // and nothing said what it was waiting for. Now whenever ScreenGuide is stuck for 2.5 seconds, the place in our code is saved
    // among the pictures (stuck-<test>.png), also when the test passes. What it found: the robot (UiAutomation) shares our process, and holds
    // Android's list of what is on the screen while it asks ScreenGuide's own cards what changed; ScreenGuide waits for that list, for up to
    // 5 seconds. No phone of a person has the robot. Any other name than "UiAutomation" in those files is a fault of ours.
    @get:Rule val test = TestName()
    @Volatile private var watching = false
    @Volatile private var trouble = ""
    private fun watchForWaits() {
        watching = true
        Thread {
            val main = Looper.getMainLooper(); val h = Handler(main); var n = 0
            while (watching) {
                val answered = CountDownLatch(1); h.post { answered.countDown() }
                if (!answered.await(2500, TimeUnit.MILLISECONDS)) {
                    val lines = listOf("ScreenGuide did not answer for 2.5 seconds", "${test.methodName}: ${Guides.onCard}") + main.thread.let { m -> listOf("main: ${m.state}") + m.stackTrace.take(30).map { "$it" } } +
                        Thread.getAllStackTraces().filter { (t, at) -> t != main.thread && at.any { "ccessibility" in it.className || "uiautomator" in it.className } }   // who else reads the screen now
                            .flatMap { (t, at) -> listOf("== ${t.name}: ${t.state}") + at.take(16).map { "$it" } }
                    try { saveWords("stuck-${test.methodName}-${++n}", lines) } catch (e: Exception) { trouble = "$e" }
                    answered.await(30, TimeUnit.SECONDS)
                }
                Thread.sleep(300)
            }
        }.apply { isDaemon = true }.start()
    }
    // Written by the shell itself, words in a file named like a picture, so that it comes out with the pictures (a file of the app's own was not
    // copied: 28 Dec). No spaces in the command: Android cuts it at every space.
    private fun saveWords(name: String, lines: List<String>) {
        val w = Base64.encodeToString(lines.joinToString("\n").toByteArray(), Base64.NO_WRAP)
        sh("mkdir -p /data/local/tmp/screens"); sh("sh -c echo\${IFS}$w|base64\${IFS}-d>/data/local/tmp/screens/$name.png")
    }

    @Before fun on() {
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        Configurator.getInstance().waitForIdleTimeout = 0   // the ring never stands still
        dev = UiDevice.getInstance(ins)
        sh("settings put secure show_ime_with_hard_keyboard 1")
        Guides.load(ctx); Guides.active = null
        sh("settings put secure enabled_accessibility_services ${ctx.packageName}/zm.screenguide.GuideService")
        sh("settings put secure accessibility_enabled 1")
        for (i in 1..40) { if (sh("dumpsys accessibility").contains(Regex("Bound services:\\{Service\\[label=${App.name}"))) break; Thread.sleep(250) }
        watchForWaits()
    }
    @After fun off() {
        watching = false
        Server.standIn = null; Guides.active = null; dev.pressHome(); Thread.sleep(300)
        sh("settings delete secure enabled_accessibility_services"); sh("settings put secure accessibility_enabled 0")
        Configurator.getInstance().uiAutomationFlags = 0; Configurator.getInstance().waitForIdleTimeout = 10000
    }

    // The robot's copy of ScreenGuide's own cards is dropped right after each look: when a card changes, Android asks it about the copy while the list is
    // held, and that stopped both for 5 seconds (see watchForWaits; two whole runs ended by it). Giving Android the same settings again empties it.
    private fun forget() { try { ins.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).let { it.serviceInfo = it.serviceInfo } } catch (_: Exception) {} }
    private fun has(sel: BySelector): Boolean = try { dev.hasObject(sel) } finally { forget() }
    private fun waitHas(sel: BySelector, ms: Long): Boolean { val t0 = System.currentTimeMillis(); while (true) { if (has(sel)) return true; if (System.currentTimeMillis() - t0 > ms) return false; Thread.sleep(200) } }

    // Found, then tapped; found again if the page was drawn anew in between (StaleObjectException, 28 Dec)
    private fun click(sel: BySelector, ms: Long = 5000) {
        val t0 = System.currentTimeMillis()
        while (true) try { dev.findObject(sel)?.let { it.click(); forget(); return }; forget(); if (System.currentTimeMillis() - t0 > ms) fail("$sel is not on the screen"); Thread.sleep(100) }
            catch (e: androidx.test.uiautomator.StaleObjectException) { if (System.currentTimeMillis() - t0 > ms) throw e }
    }
    private fun words(re: String): BySelector = By.pkg(ctx.packageName).text(Pattern.compile(re, Pattern.DOTALL))
    private fun see(re: String, what: String, ms: Long = 25000) {
        val ok = waitHas(words(re), ms)
        if (!ok) { shot("live-problem"); }
        assertTrue("$what. On the cards: " + dev.findObjects(By.pkg(ctx.packageName)).mapNotNull { try { it.text } catch (_: Exception) { null } }, ok)
    }
    private fun box(sel: BySelector, tries: Int = 8): Rect? {   // the card may be drawn again while it is measured
        for (i in 1..tries) { try { dev.findObject(sel)?.visibleBounds?.let { return it } } catch (_: Exception) {} finally { forget() }; if (i < tries) Thread.sleep(200) }
        return null
    }

    // The side buttons are all on the screen, and none is under the card or on the keyboard
    private fun buttonsFree(where: String) {
        Thread.sleep(900)
        val card = box(By.pkg(ctx.packageName).text(Pattern.compile("(\u201C|Tap|Type|Swipe|This|Press|First|Scroll|Looking|Hold|If you|Choose|It is|Write|Now|Use Wi-Fi|One moment|Maps cannot).*", Pattern.DOTALL)))
        assertNotNull("$where: no card", card)
        for (d in listOf("Repeat the instruction", "I am stuck, help me", "Stop the guide")) {
            val b = box(By.desc(d)); assertNotNull("$where: $d is not there", b)
            assertFalse("$where: the card $card lies on “$d” $b", Rect.intersects(card!!, b!!))
            box(By.pkg(ctx.packageName).text("TEST"), 1)?.let { t -> assertFalse("$where: the TEST strip $t lies on “$d” $b", Rect.intersects(Rect(t.left, t.top, dev.displayWidth - b.width() - 20, t.bottom), b)) }
        }
    }

    private fun allApps() {
        dev.pressHome(); Thread.sleep(800)
        for (k in 1..3) {   // 28 Dec: once the robot's swipe did nothing, and the test then waited on the home screen
            dev.swipe(dev.displayWidth / 2, dev.displayHeight * 85 / 100, dev.displayWidth / 2, dev.displayHeight * 15 / 100, 12); Thread.sleep(1200)
            if (has(By.pkg(launcher).text("Settings"))) break
        }
    }
    private fun open(pkg: String) { ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
    private fun other() = listOf("com.google.android.deskclock", "com.android.chrome", "com.google.android.contacts", "com.google.android.calendar", "com.google.android.apps.maps")
        .first { ctx.packageManager.getLaunchIntentForPackage(it) != null }
    private val launcher = Pattern.compile(".*launcher.*")
    private fun st(w: String, typed: String? = null) = Step(listOf(w), mapOf("en" to if (typed != null) "Type \u201C$typed\u201D, then tap \u201C$w\u201D." else "Tap \u201C$w\u201D."), null)
    private fun taught(vararg steps: Step) {
        Guides.setLang(ctx, "en"); Guides.index = 0
        Guides.active = Guide("shared", mapOf("en" to "How to use the settings app"), mapOf("en" to "Well done!"), steps.toList(), emptyList(), "last_tap")
    }
    private fun smart() {
        Guides.setLang(ctx, "en"); Guides.aiReset("Turn on dark theme"); Guides.aiPlan = listOf("Open Settings", "Tap Display", "Tap Dark theme", "Turn it on")
        Guides.aiApp = "Settings"; Guides.aiAppPkg = settings; Guides.index = 0
        Guides.active = Guide("ai", mapOf("en" to "Turn on dark theme"), mapOf("en" to "Well done!"), emptyList(), emptyList())
    }
    // Is ScreenGuide's own drawing thread free? When it is not for a second, what it was doing then.
    private class Stalls { @Volatile var stop = false; val list = java.util.Collections.synchronizedList(ArrayList<String>()); @Volatile var longest = 0L
        override fun toString() = "longest wait $longest ms $list" }
    private fun watchMain(t0: Long): Stalls {
        val s = Stalls(); val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread {
            while (!s.stop) {
                val sent = System.currentTimeMillis(); val done = java.util.concurrent.CountDownLatch(1); main.post { done.countDown() }
                var told = false
                while (!done.await(250, java.util.concurrent.TimeUnit.MILLISECONDS)) if (!told && System.currentTimeMillis() - sent > 900) {
                    told = true
                    s.list.add("at ${sent - t0}: " + android.os.Looper.getMainLooper().thread.stackTrace.filter { !it.className.startsWith("java.") }.take(14).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber })
                }
                s.longest = maxOf(s.longest, System.currentTimeMillis() - sent); Thread.sleep(50)
            }
        }.start()
        return s
    }
    private fun wrongAppThenHelp(name: String) {
        open(other())
        see("This is \u201C.+\u201D, not \u201CSettings\u201D\\..*", "it says that this is the wrong app")
        shot("$name-wrong-app"); buttonsFree("the wrong app")
        val help = box(By.desc("I am stuck, help me"))!!; Thread.sleep(1500)
        val t0 = System.currentTimeMillis(); fun ms() = System.currentTimeMillis() - t0
        val stalls = watchMain(t0); Guides.lastCards = emptyList()
        sh("input tap ${help.centerX()} ${help.centerY()}")
        // Not through the phone's "what is on the screen" here: this check and ScreenGuide are one process, and on Android 11
        // two askers in one process lock each other out for 5 seconds at a time. ScreenGuide's own card says it (Guides.onCard).
        val right = Regex("(Swipe up to see all your apps|Tap \u201CSettings\u201D)\\.")
        while (ms() < 40000 && !right.matches(Guides.onCard)) Thread.sleep(50)
        val tCard = ms(); Thread.sleep(800); stalls.stop = true
        // No limit on the time: how long the two askers hold each other up is luck, and it is not ScreenGuide's time
        assertTrue("Help tapped; the right card by $tCard ms. The cards: ${Guides.lastCards}. ScreenGuide's own thread: $stalls",
            Guides.lastCards.any { it.startsWith("Going to your home screen") } && right.matches(Guides.onCard))
        assertTrue("Help goes to the home screen", waitHas(By.pkg(launcher), 15000))
        shot("$name-help-home"); buttonsFree("home again")
        assertFalse("the card about the wrong app is gone", has(words("This is \u201C.*")))
    }

    // His task, on this phone: "Settings" for Past Papers ZM. Its icon is not on the home screen, but the word of step 2 is
    // (on his phone: "Search", on the list of all apps): the guide went on to step 2 and then to a wrong app.
    @Test fun aTaughtGuideStaysInItsApp() {
        dev.pressHome(); Thread.sleep(1500)
        val onHome = listOf("Phone", "Messages", "Chrome", "Camera", "Gmail", "Photos", "YouTube", "Play Store").firstOrNull { has(By.pkg(launcher).text(it)) || has(By.pkg(launcher).desc(it)) }
        assertNotNull("no app on the home screen", onHome)
        open(settings); Thread.sleep(2500)                                   // as in the app: a guide starts, then the home screen comes
        taught(st("Settings", "Set"), st(onHome!!), st("Clock", "Clock"), st("Alarm")); dev.pressHome()
        see("Step 1 of 4: find \u201CSettings\u201D", "it begins at step 1"); Thread.sleep(2500); see("Swipe up to see all your apps\\.", "how to find it")
        shot("live-1-home"); assertEquals("not past the step that opens the app", 0, Guides.index); buttonsFree("the home screen")
        allApps(); see("Tap \u201CSettings\u201D\\.", "the icon is there: only the tap is left"); shot("live-2-list"); assertEquals(0, Guides.index); buttonsFree("the app list")
        wrongAppThenHelp("live-3"); assertEquals(0, Guides.index)
        open(settings); see("Tap \u201C$onHome\u201D\\.", "the app is open: on to its first step"); assertEquals(1, Guides.index); shot("live-4-right-app")
        assertFalse("the right app is not called wrong", has(words("This is \u201C.*"))); assertNotNull(Guides.active)
    }

    // v0.169 (28 Dec): the ring of a taught guide stood over YouTube's page for two seconds, where its icon had been
    @Test fun aTaughtRingLeavesWithTheTap() {
        open(settings); Thread.sleep(2500); taught(st("Settings"), st("Display")); allApps()
        see("Tap \u201CSettings\u201D\\.", "the icon"); Thread.sleep(1500); val at = Guides.onRing; assertNotNull("a ring on Settings", at)
        val finger = Thread { sh("input tap ${at!!.centerX()} ${at.centerY()}") }; val t1 = System.currentTimeMillis(); finger.start(); var gone = -1L; val seen = ArrayList<String>()
        while (System.currentTimeMillis() - t1 < 3000) {
            val ms = System.currentTimeMillis() - t1; val r = Guides.onRing
            if (gone < 0 && r == null) gone = ms
            if (gone >= 0 && r == at) seen.add("$ms")
            Thread.sleep(15)
        }
        finger.join(); shot("live-20-taught-tapped")
        assertTrue("the ring stayed after the tap: gone after $gone ms", gone in 0..1500); assertTrue("the ring came back over the app: $seen", seen.isEmpty())
        see("Tap \u201CDisplay\u201D\\.", "the guide goes on in the app"); assertNotNull(Guides.active)
    }
    // v0.176 (the owner's phone, 29 Dec): a shared guide made on a phone where the app has another name and another package
    @Test fun aGuideFromAnotherPhone() {
        val apps = Guides.launcherApps(ctx); val clock = apps.firstOrNull { it.first == "Clock" }; assertNotNull("no clock on this phone: $apps", clock)
        open(settings); Thread.sleep(2500)
        fun inApp(w: String, p: String) = Step(listOf(w), mapOf("en" to "Tap \u201C$w\u201D."), null, app = p)
        taught(inApp("Alarm clock", Teach.HOME), inApp("Stopwatch", "com.maker.deskclock"), inApp("Timer", "com.maker.deskclock")); allApps()
        for (k in 1..5) { if (Guides.onRing != null) break; swipeUp(500); Thread.sleep(1500) }
        see("Tap \u201CClock\u201D\\.", "the name it has here"); assertNotNull("a ring on Clock", Guides.onRing); assertEquals(0, Guides.index); shot("live-23-same-app")
        val r = Guides.onRing!!; sh("input tap ${r.centerX()} ${r.centerY()}"); see("Tap \u201CStopwatch\u201D\\.", "inside the clock of this phone: step 2, though the button of step 3 is there as well"); assertEquals(1, Guides.index); Thread.sleep(2500); shot("live-24-same-app-open")
        assertEquals("it did not skip the step", "Tap \u201CStopwatch\u201D.", Guides.onCard); val q = Guides.onRing!!; sh("input tap ${q.centerX()} ${q.centerY()}"); see("Tap \u201CTimer\u201D\\.", "tapped: on to step 3"); assertEquals(2, Guides.index)
        // the app is not on this phone, and nothing here does its work
        taught(inApp("Video Maker Pro", Teach.HOME), inApp("New", "com.example.videomaker"), inApp("Save", "com.example.videomaker")); dev.pressHome()
        see("\u201CVideo Maker Pro\u201D is not on this phone, and this guide needs it\\. Get it from the Play Store, then start this guide again\\.", "it says so"); Thread.sleep(700); shot("live-25-not-here"); buttonsFree("an app that is not here")
    }
    // v0.182 (the owner's phone, 29 Dec, 0.181): "Type “File”, then tap “Files by Google”." all the way down the list, past Files. Android has two names for an app; here YT Music
    // is one, "YouTube Music" by its own name.
    @Test fun anAppWithTwoNames() {
        val k = Guides.keptApps(ctx); val (icon, pkg) = k.icons.firstOrNull { (n, p) -> p != settings && k.apps.any { it.second == p && it.first != n && k.icons.none { i -> i.first == it.first } } } ?: run { org.junit.Assume.assumeTrue("no app with two names: ${k.apps}", false); return }
        val own = k.apps.first { it.second == pkg && it.first != icon }.first
        open(settings); Thread.sleep(2500)
        taught(Step(listOf(own), mapOf("en" to "Type \u201C${own.take(4)}\u201D, then tap \u201C$own\u201D."), null, app = Teach.HOME), Step(listOf("Library"), mapOf("en" to "Tap \u201CLibrary\u201D."), null, app = pkg)); dev.pressHome()
        see("Step 1 of 2: find \u201C${Pattern.quote(icon)}\u201D", "the name under the icon, not $own"); allApps()
        for (n in 1..5) { if (Guides.onRing != null) break; swipeUp(500); Thread.sleep(1500) }
        see("Tap \u201C${Pattern.quote(icon)}\u201D\\.", "its icon"); assertNotNull("a ring on $icon", Guides.onRing); shot("live-26-two-names")
    }
    // Teach a task: a page that opens 2.3 seconds after its tap is no question, and a tap the phone does not report is worked out
    @Test fun teachingWithSlowPages() {
        Teach.reset("Upload a video"); Teach.at = null; Teach.on = true
        try {
            chatApp("strange"); chatApp("studio"); Thread.sleep(1500)
            press("Choose a picture"); assertTrue("the slow page", waitHas(By.text("Picture one"), 6000)); Thread.sleep(1500); shot("live-21-teach-slow")
            box(By.text("Picture one"))!!.let { sh("input tap ${it.centerX()} ${it.centerY()}") }; Thread.sleep(4500)
            press("Upload Short"); assertTrue("the upload", waitHas(By.text("Uploading"), 6000)); Thread.sleep(2000); shot("live-22-teach-sent")
            val says = Teach.steps.map { it.say["en"] }
            assertEquals("${Teach.testNote()}. Questions: ${Teach.asks.values}", listOf("Tap \u201CChoose a picture\u201D.", "What did you tap here?", "Tap \u201CUpload Short\u201D."), says)
            assertEquals("the list closed with the tap, and the phone did not report it: only that is asked", listOf("Picture one"), Teach.choices(1))
        } finally { Teach.on = false; Teach.reset("") }
    }

    // The first step of a Smart guide (no helper is asked): its bars, and the wrong app
    @Test fun openingAnApp() {
        open(settings); Thread.sleep(2500); dev.pressHome(); Thread.sleep(800); smart(); allApps()
        see("Step 1 of 4.*", "the bars from the first step"); shot("live-5-smart-list"); buttonsFree("Smart guide, the app list")
        wrongAppThenHelp("live-6-smart")
    }

    // v0.163: they leave the app in the middle of a Smart guide: back to it, with no helper; and nothing over ScreenGuide's own page
    @Test fun leavingTheApp() {
        // the helper, from the start: the real one must never be asked here
        Server.standIn = { path, _ -> if (path != "/next") 200 to "{}" else 200 to org.json.JSONObject().put("label", "Display").put("say", "Tap \u201CDisplay\u201D.").put("done", false).toString() }
        open(settings); Thread.sleep(2500); smart(); Guides.aiInApp = true
        val step = Step(listOf("Display"), mapOf("en" to "Tap \u201CDisplay\u201D."), null)
        Guides.aiHistory.add("Tap \u201CSettings\u201D."); Guides.aiHistory.add("Tap \u201CDisplay\u201D."); Guides.aiStep = step; Guides.aiPkg = settings; Guides.aiLabels = emptySet()
        dev.swipe(dev.displayWidth / 2, dev.displayHeight * 6 / 10, dev.displayWidth / 2, dev.displayHeight * 5 / 10, 20); Thread.sleep(1500)   // something moves: the guide looks
        allApps()
        see("Tap \u201CSettings\u201D to go back to it\\.", "back to the app they left"); shot("live-9-back"); buttonsFree("back to the app")
        // v0.165: the ring goes as they tap, not two seconds after the app has opened over it
        val at = Guides.onRing; assertNotNull("a ring on Settings", at)
        val finger = Thread { sh("input tap ${at!!.centerX()} ${at.centerY()}") }; val t1 = System.currentTimeMillis(); finger.start(); var gone = -1L; val seen = ArrayList<String>()
        while (System.currentTimeMillis() - t1 < 3000) {
            val ms = System.currentTimeMillis() - t1; val r = Guides.onRing
            if (gone < 0 && r == null) gone = ms
            if (gone >= 0 && r == at) seen.add("$ms")   // back in its old place, over the app that opened
            Thread.sleep(15)
        }
        finger.join(); shot("live-9-tapped")
        assertTrue("the ring stayed after the tap: gone after $gone ms", gone in 0..1500); assertTrue("the ring came back over the app: $seen", seen.isEmpty())
        see("Tap \u201CDisplay\u201D\\.", "the guide goes on in the app"); Server.standIn = null
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        var up = 0L; val t0 = System.currentTimeMillis(); val over = ArrayList<String>()
        while (System.currentTimeMillis() - t0 < 6000) {   // from the moment our page is up, no card
            if (up == 0L && Guides.onCard.isEmpty()) up = System.currentTimeMillis()
            if (up > 0L && Guides.onCard.isNotEmpty()) over.add("${System.currentTimeMillis() - up} ms: ${Guides.onCard}")
            Thread.sleep(40)
        }
        shot("live-9-own-page"); assertTrue("the card never left", up > 0L); assertTrue("over ScreenGuide's own page: $over", over.isEmpty())
    }

    // v0.165: a list they choose from. The card keeps off its first rows, and off its last ones once they are at the end.
    @Test fun theCardKeepsOffTheList() {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        try {
            Server.standIn = { path, body -> if (path != "/next") 200 to "{}" else { asked.add(body!!.optString("note")); 200 to org.json.JSONObject().put("label", org.json.JSONObject.NULL).put("say", "Tap the setting you want.").put("done", false).toString() } }
            ctx.getSharedPreferences("sg", 0).edit().putBoolean("shot_ok", false).putBoolean("shot_auto", false).commit()
            open(settings); Thread.sleep(2500); smart(); Guides.aiInApp = true
            // something moves: the guide looks. A list at its start does not move down, so up and back (24 Dec: it stood still twice)
            for (k in 1..5) { if (Guides.onCard.isNotEmpty()) break
                dev.swipe(dev.displayWidth / 2, dev.displayHeight * 6 / 10, dev.displayWidth / 2, dev.displayHeight * 5 / 10, 20); Thread.sleep(400)
                dev.swipe(dev.displayWidth / 2, dev.displayHeight * 5 / 10, dev.displayWidth / 2, dev.displayHeight * 7 / 10, 20); Thread.sleep(2500) }
            card("Tap the setting you want\\.") { "a choice in a list. Asked: $asked" }; Thread.sleep(1500)
            shot("live-18-list-top"); val h = dev.displayHeight; val n = asked.size; val number = Guides.onStep
            assertTrue("the card is on the first rows: ${Guides.onCardAt} of $h", Guides.onCardAt!!.first > h / 2); buttonsFree("a list, at its start")
            for (k in 1..7) { sh("input swipe ${dev.displayWidth / 3} ${h * 45 / 100} ${dev.displayWidth / 3} ${h * 12 / 100} 250"); Thread.sleep(500) }
            Thread.sleep(2500); shot("live-19-list-end")
            assertTrue("the card is on the last rows: ${Guides.onCardAt} of $h", Guides.onCardAt!!.last < h * 6 / 10); buttonsFree("a list, at its end")
            assertEquals("the step's number went on", number, Guides.onStep); assertTrue("asked too often: ${asked.drop(n)}", asked.size - n <= 2)
        } finally { Server.standIn = null; ctx.getSharedPreferences("sg", 0).edit().remove("shot_ok").remove("shot_auto").commit() }
    }

    // v0.164: a web page in Chrome, as in the owner's recording of 23 Dec: slow to come, then a long list to choose from. The pages
    // come from this test itself, and it answers for the helper too (Server.standIn): no internet, no AI.
    private val chrome = "com.android.chrome"
    private class Pages(val slowMs: Long) {
        private val sock = java.net.ServerSocket(0, 20, java.net.InetAddress.getByName("127.0.0.1")); val url = "http://127.0.0.1:${sock.localPort}"
        private val style = "<meta name=viewport content='width=device-width'><style>body{font:18px sans-serif;margin:12px}a,button{font-size:18px;padding:10px;display:inline-block}.r{border-top:1px solid #999;padding:14px 0}</style>"
        private val tabs = "<form><input aria-label=Search value='job search'></form><a href=/all>All</a><a href=/jobs>Jobs</a><a href=/news>News</a><a href=/pictures>Images</a>"
        private var tries = 0
        private fun page(path: String) = when {
            path.startsWith("/jobs") -> "<title>job search - Results</title>$style$tabs<h2>Jobs</h2><button>Job postings</button><button>Saved jobs</button>" +
                (1..60).joinToString("") { "<div class=r onclick=\"location='/one'\"><b>Job number $it</b><br>Company $it<br>Town ${it % 5}<br>via Site ${it % 7}<br>Full-time <button onclick='event.stopPropagation()'>Save</button><button onclick='event.stopPropagation()'>Share</button></div>" }
            path.startsWith("/one") -> "<title>One job</title>$style<h2>This job</h2><p>What the work is.</p><a href=/apply>Apply on Site 3</a>"
            // v0.181: a results website, as in the owner's recording (29 Dec): links, a drop-down list, a box, icon letters. All names are invented.
            // v0.182: a search page (at "localhost", so another website than the others), where the results come after the key on the keyboard
            path.startsWith("/seek?q=") -> "<title>exam slip - Look</title>$style<form action=/seek><input name=q aria-label='Search box' value='exam slip'></form>" +
                "<div class=r><a href=$url/start><div>Exams Office<br><cite>https://slips.example.org</cite></div><h3>E-Statement System</h3></a></div><div class=r><a href=$url/other><h3>Past papers and more</h3></a></div>"
            path.startsWith("/seek") -> "<title>Look</title>$style<h2>Look for anything</h2><form action=/seek><input name=q type=search aria-label='Search box' style='font-size:18px;padding:8px'></form><div class=r>exam slip answers</div><div class=r>old exam slip</div>"
            path.startsWith("/find") -> "<title>exam results - Search</title>$style<form action=/find><input name=q aria-label='Search box' value='exam results'></form>" +
                "<div class=r><a href=/start><div>Exams Office<br><cite>https://slips.example.org</cite></div><h3>E-Statement System</h3></a></div><div class=r><a href=/other><div>Exams Office<br><cite>https://papers.example.org</cite></div><h3>Past papers and more</h3></a></div>"
            path.startsWith("/start") -> "<title>Results Slip Service</title>$style<h2>Read this first</h2><p>Tap the button below.</p><a href=/form>Proceed to Results Slip \uF138</a>"
            path.startsWith("/form") -> "<title>Check results</title>$style<form action=/go><p>Level<br><select name=l style='font-size:18px;padding:8px'><option>CHOOSE A LEVEL<option>LEVEL SEVEN<option>LEVEL NINE<option>LEVEL TWELVE</select></p><p><input name=n type=tel placeholder='Enter examination number' style='font-size:18px;padding:8px'></p><button>\uF52A Search</button></form>"
            path.startsWith("/go") && ++tries % 2 == 1 -> "<title>No results</title>$style<h2>No Results Found</h2><p>Please check the number and try again.</p><a href=/form>\uF12F Back to Search</a>"
            path.startsWith("/go") -> "<title>Results slip</title>$style<h2>Results slip</h2><p>Your slip is ready.</p><button onclick=\"document.title='Slip';this.outerHTML='<p>Saved</p>'\">Generate Slip</button>"
            else -> "<title>job search - Results</title>$style$tabs" + (1..40).joinToString("") { "<div class=r>Result number $it<br>Some words about it</div>" }
        }
        init { Thread { try { while (true) { val c = sock.accept(); Thread { try { c.use { answer(it) } } catch (_: Exception) {} }.start() } } catch (_: Exception) {} }.start() }
        private fun answer(c: java.net.Socket) {
            val path = c.getInputStream().bufferedReader().readLine()?.split(" ")?.getOrNull(1) ?: return
            if (path == "/") Thread.sleep(slowMs)
            val b = page(path).toByteArray(); val o = c.getOutputStream()
            o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); o.write(b); o.flush()
        }
        fun stop() = sock.close()
    }
    private fun chromeReady() {   // without its welcome pages
        val f = java.io.File(ctx.getExternalFilesDir(null), "flags"); f.writeText("chrome --disable-fre --no-default-browser-check --no-first-run")
        sh("cp ${f.absolutePath} /data/local/tmp/chrome-command-line"); sh("chmod 644 /data/local/tmp/chrome-command-line"); sh("am set-debug-app --persistent $chrome"); sh("am force-stop $chrome")
        open(chrome); Thread.sleep(6000)
        for (w in listOf("Accept & continue", "ACCEPT & CONTINUE", "No thanks", "NO THANKS", "Use without an account", "Got it")) { try { dev.findObject(By.pkg(chrome).text(w))?.let { it.click(); Thread.sleep(2500) } } catch (_: Exception) {} }
        shot("live-10-chrome"); sh("am force-stop $chrome"); dev.pressHome(); Thread.sleep(1500)
    }
    private fun swipeUp(ms: Int = 500) = sh("input swipe ${dev.displayWidth / 3} ${dev.displayHeight * 45 / 100} ${dev.displayWidth / 3} ${dev.displayHeight * 20 / 100} $ms")
    private fun card(re: String, ms: Long = 30000, what: () -> String) {   // not through the phone's own list of what is on the screen (see wrongAppThenHelp)
        val t0 = System.currentTimeMillis(); while (System.currentTimeMillis() - t0 < ms && !Regex(re).matches(Guides.onCard)) Thread.sleep(50)
        if (!Regex(re).matches(Guides.onCard)) shot("live-problem")
        assertTrue("${what()}. The cards: ${Guides.lastCards}, now: ${Guides.onCard}", Regex(re).matches(Guides.onCard))
    }
    // v0.181 (the owner's phone, 29 Dec, "How to check ECZ results"): the search result he tapped was in no step, eight questions at the end, his first try, icon
    // letters. The same kind of website here, taught and then followed.
    private fun offTheBar(r: Rect) {   // the bar lies there: moved, as a finger would
        for (i in 1..3) { val b = box(By.pkg(ctx.packageName).text("Done"), 2) ?: return; if (r.bottom < b.top - 70 || r.top > b.bottom + 130) return
            val to = if (r.centerY() < dev.displayHeight / 2) dev.displayHeight * 78 / 100 else 70; sh("input swipe 60 ${b.centerY()} 60 $to 400"); Thread.sleep(700) }
    }
    private fun webBox(): Rect? { for (i in 1..20) { try { dev.findObjects(By.clazz("android.widget.EditText").pkg(chrome)).map { it.visibleBounds }.firstOrNull { it.top > 90 }?.let { return it } } catch (_: Exception) {} finally { forget() }; Thread.sleep(250) }; return null }
    private fun webTap(sel: BySelector?, what: String) {
        fun at(n: Int) = if (sel == null) webBox() else box(sel, n)
        var r = at(25); assertNotNull("not on the page: $what. Steps: ${Teach.steps.map { it.say["en"] }}", r); offTheBar(r!!); r = at(10) ?: r; sh("input tap ${r.centerX()} ${r.centerY()}"); Thread.sleep(2600) }
    @Test fun teachingAWebsite() {
        org.junit.Assume.assumeTrue("no Chrome on this phone", ctx.packageManager.getLaunchIntentForPackage(chrome) != null)
        val pages = Pages(0); fun page() = By.pkg(chrome)
        try {
            chromeReady(); Teach.reset("Check exam results"); Teach.at = null; Teach.on = true
            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(pages.url + "/find")).setPackage(chrome).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); assertTrue("the page", waitHas(By.pkg(chrome).text("E-Statement System"), 20000))
            assertTrue("the bar", waitHas(By.pkg(ctx.packageName).text("Done"), 6000)); Thread.sleep(3500); while (Teach.steps.isNotEmpty()) Teach.remove(0)   // "Tap Chrome": the browser was opened for the test
            // A wrong tap, removed on the bar at once; back with the phone's own button
            webTap(page().text("Past papers and more"), "the wrong link"); assertTrue("the bar says the step: ${Teach.lastSays()}", waitHas(By.text("1. Tap \u201CPast papers and more\u201D."), 4000)); shot("live-70-teach-step"); click(By.pkg(ctx.packageName).text("Remove")); Thread.sleep(600); assertEquals(0, Teach.steps.size); dev.pressBack(); Thread.sleep(2500)
            webTap(page().text("E-Statement System"), "the link"); assertEquals(listOf("Tap \u201CE-Statement System\u201D."), Teach.steps.map { it.say["en"] }); click(By.pkg(ctx.packageName).text("Keep")); Thread.sleep(500); assertFalse("the bar is small again", has(By.pkg(ctx.packageName).text("Keep")))
            webTap(page().textContains("Proceed to Results Slip"), "the button")
            fun form() { webTap(By.clazz("android.widget.Spinner").pkg(chrome), "the list"); webTap(By.pkg(chrome).text("LEVEL SEVEN"), "the level"); Thread.sleep(3000)
                webTap(null, "the box"); sh("input text 55512345678"); Thread.sleep(1200); dev.pressBack(); Thread.sleep(1200); webTap(By.clazz("android.widget.Button").pkg(chrome).textContains("Search"), "Search") }
            form(); shot("live-71-teach-failed"); webTap(page().textContains("Back to Search"), "back"); form(); assertTrue("the slip", waitHas(page().text("Generate Slip"), 6000)); shot("live-72-teach-done")
            val all = Teach.steps.map { it.say["en"] }; assertEquals("questions: ${Teach.asks.values} in $all", 0, Teach.open()); Teach.tidy()
            assertEquals("all: $all", listOf("Tap \u201CE-Statement System\u201D.", "Tap \u201CProceed to Results Slip\u201D.", "Tap \u201CCHOOSE A LEVEL\u201D.", "Tap \u201CLEVEL SEVEN\u201D.", "Tap \u201CEnter examination number\u201D, then type yours.", "Tap \u201CSearch\u201D."), Teach.steps.map { it.say["en"] })
            assertEquals("the first try is left out: $all", 5, Teach.left.size)
            // Someone else follows it, from the same page
            val g = Teach.guide()!!; Teach.on = false; Teach.reset(""); dev.pressHome(); Thread.sleep(1500); Guides.setLang(ctx, "en"); Guides.index = 0; Guides.active = g
            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(pages.url + "/find")).setPackage(chrome).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); assertTrue(waitHas(page().text("E-Statement System"), 20000)); Thread.sleep(1000)
            for (w in listOf("E-Statement System", "Proceed to Results Slip", "CHOOSE A LEVEL", "LEVEL SEVEN")) { card("Tap \u201C$w\u201D\\.") { "the step for $w" }; Thread.sleep(700); assertNotNull("no ring on $w", Guides.onRing); if (w == "E-Statement System") shot("live-73-follow-link"); tapRing(); Thread.sleep(1500) }
            card("Tap \u201CEnter examination number\u201D, then type yours\\.") { "the box" }; tapRing(); Thread.sleep(2500); assertEquals("it waits until something is typed", "Tap \u201CEnter examination number\u201D, then type yours.", Guides.onCard); shot("live-74-follow-type")
            sh("input text 55512345678"); card("Tap \u201CSearch\u201D\\.") { "after typing" }; shot("live-75-follow-search")
        } finally { Teach.on = false; Teach.reset(""); Guides.active = null; pages.stop(); sh("am force-stop $chrome"); dev.pressHome() }
    }
    // v0.182 (the owner's phone, 29 Dec): the key on the keyboard, once it is typed; and (his plan A) the guide opens the website itself, is tried by its maker, and says how it went
    @Test fun aWebsiteOpensByItself() {
        org.junit.Assume.assumeTrue("no Chrome on this phone", ctx.packageManager.getLaunchIntentForPackage(chrome) != null)
        val pages = Pages(0); val look = pages.url.replace("127.0.0.1", "localhost") + "/seek"; TeachWeb.alsoSearch = "localhost"; val sent = java.util.Collections.synchronizedList(ArrayList<String>())
        fun page() = By.pkg(chrome)
        fun there() { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(look)).setPackage(chrome).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); assertTrue("the page", waitHas(page().text("Look for anything"), 20000)) }
        try {
            ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).commit()
            chromeReady(); Teach.reset("Check an exam slip"); Teach.at = null; Teach.on = true; there(); assertTrue("the bar", waitHas(By.pkg(ctx.packageName).text("Done"), 6000)); Thread.sleep(3500); while (Teach.steps.isNotEmpty()) Teach.remove(0)
            webTap(null, "the box"); sh("input text exam%sslip"); Thread.sleep(1500); sh("input keyevent 66"); Thread.sleep(3500)
            webTap(page().text("E-Statement System"), "the result"); webTap(page().textContains("Proceed to Results Slip"), "the button"); val all = Teach.steps.map { it.say["en"] }
            assertEquals("questions: ${Teach.asks.values} in $all", 0, Teach.open()); assertEquals("$all, ${Teach.testNote()}", 2 to pages.url + "/start", Teach.opens())
            // The way there, followed: typed, then the key itself has the ring
            Teach.theWay = true; val way = Teach.guide()!!; Teach.theWay = false; Teach.on = false; dev.pressHome(); Thread.sleep(1500); Guides.setLang(ctx, "en"); Guides.index = 0; Guides.active = way; there()
            card("Tap the box, type \u201Cexam slip\u201D, then tap the go key on the keyboard\\.") { "the box" }; Thread.sleep(800); assertNotNull("a ring on the box", Guides.onRing); tapRing(); Thread.sleep(2500); sh("input text exam%sslip")
            card("Now tap the key in the ring\\.") { "it is typed" }; Thread.sleep(700); shot("live-76-the-key"); val r = Guides.onRing; assertNotNull("no ring on the key", r); assertTrue("not on the keyboard: $r", r!!.top > dev.displayHeight * 6 / 10); tapRing()
            card("Tap \u201CE-Statement System\u201D\\.") { "after the key" }; Thread.sleep(700); shot("live-77-after-the-key"); Guides.active = null; dev.pressHome(); Thread.sleep(1200)
            // The page where he checks his steps; tried from there, the guide opens the website itself
            ctx.startActivity(Intent(ctx, MainActivity::class.java).putExtra("teach_review", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); val row = By.descStartsWith("Opens 127.0.0.1 by itself, in place of steps 1 to 2"); assertTrue("the row about it", waitHas(row, 9000)); Thread.sleep(800); shot("live-78-check-the-steps")
            sh("am force-stop $chrome"); click(By.descStartsWith("Try it yourself first"), 6000)
            card("Tap \u201CProceed to Results Slip\u201D\\.") { "the website is open" }; Thread.sleep(1200); shot("live-79-opened"); assertEquals("one step is left", 1, Guides.active!!.steps.size); assertNotNull(Guides.onRing); tapRing()
            see(".*Your guide works\\. You can post it now\\..*", "it came to its end"); shot("live-80-it-works"); assertTrue(Teach.proved)
            ctx.startActivity(Intent(ctx, MainActivity::class.java).putExtra("teach_review", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); click(By.descStartsWith("Save it on this phone"), 9000); Thread.sleep(1200)
            val kept = Recipes.byTitle(ctx, "Check an exam slip"); assertTrue("kept as tried: ${kept?.ok}", kept?.ok == true); assertEquals(pages.url + "/start", kept!!.guide.steps[2].web)
            // A shared one: stopped on the way, then followed to the end; each is told once
            Server.standIn = { path, body -> if (path.endsWith("/ran")) sent.add("$path ${body?.optBoolean("done")}"); 200 to "{}" }
            fun told(what: String) { val t0 = System.currentTimeMillis(); while (what !in sent && System.currentTimeMillis() - t0 < 8000) Thread.sleep(100); assertTrue("$what: $sent", what in sent) }
            dev.pressHome(); Thread.sleep(1000); open(settings); Thread.sleep(2500); taught(st("Display")); Runs.now = Runs.Run("t", "B2QWER", false, System.currentTimeMillis()); swipeUp(500); card("Tap \u201CDisplay\u201D\\.") { "a shared guide" }; Thread.sleep(800); tapRing(); told("/likes/B2QWER/ran true"); Thread.sleep(1500)
            dev.pressBack(); dev.pressHome(); Thread.sleep(1000); open(settings); Thread.sleep(2500); taught(st("Display"), st("Nothing like this")); Runs.now = Runs.Run("t", "C3QWER", false, System.currentTimeMillis() - 30000); swipeUp(500); card("Tap \u201CDisplay\u201D\\.") { "another" }; Thread.sleep(800); click(By.desc("Stop the guide")); told("/likes/C3QWER/ran false")
        } finally { TeachWeb.alsoSearch = ""; Runs.now = null; Teach.on = false; Teach.reset(""); Recipes.forget(ctx, "Check an exam slip"); Guides.active = null; Guides.pageAt = 0L; Server.standIn = null; ctx.getSharedPreferences("shared_tasks", 0).edit().clear().commit()
            pages.stop(); sh("am force-stop $chrome"); dev.pressHome() }
    }
    @Test fun aListInTheBrowser() {
        org.junit.Assume.assumeTrue("no Chrome on this phone", ctx.packageManager.getLaunchIntentForPackage(chrome) != null)
        val pages = Pages(3000); val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val choose = listOf("Tap the job you want. Scroll down to see more jobs.", "Look at the results below and tap the website that you want.", "Choose what you want, then tap it.")
        try {
            chromeReady()
            Server.standIn = { path, body ->
                if (path != "/next") 200 to "{}" else {
                    val l = body!!.getJSONArray("labels").let { a -> (0 until a.length()).map { a.getString(it) } }
                    val list = asked.count { it.startsWith("list") }
                    val (kind, label, say) = when {
                        l.any { it.startsWith("Apply on") } -> Triple("one", "Apply on Site 3", "Tap \u201CApply on Site 3\u201D.")
                        l.count { it.contains("via Site") } >= 2 -> Triple("list", null, choose[minOf(list, 2)])
                        l.any { it.startsWith("Jobs") } -> Triple("page", "Jobs", "Tap \u201CJobs\u201D to see the jobs.")
                        l.any { it.startsWith("Result number") } -> Triple("rows", null, "Scroll up to see \u201CJobs\u201D.")
                        else -> Triple("white", "New tab", "Tap \u201CNew tab\u201D.")
                    }
                    asked.add("$kind | note: ${body.optString("note")} | " + l.take(25)); Thread.sleep(1200)
                    200 to org.json.JSONObject().put("label", label ?: org.json.JSONObject.NULL).put("say", say).put("done", false).toString()
                }
            }
            ctx.getSharedPreferences("sg", 0).edit().putBoolean("shot_ok", false).putBoolean("shot_auto", false).commit()   // no question about pictures here
            Guides.setLang(ctx, "en"); Guides.aiReset("Apply for a job online in Chrome"); Guides.aiPlan = listOf("Open Chrome", "Search for jobs", "Tap Jobs", "Choose a job", "Apply")
            Guides.aiApp = "Chrome"; Guides.aiAppPkg = chrome; Guides.index = 0
            Guides.active = Guide("ai", mapOf("en" to "Apply for a job"), mapOf("en" to "Well done!"), emptyList(), emptyList())
            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(pages.url + "/")).setPackage(chrome).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            // 1. A white page is waited for: the helper is asked once, with the page's words
            card("Tap \u201CJobs\u201D.*") { "the page came: its step. Asked: $asked" }; Thread.sleep(1500)
            assertEquals("asked for a white page, or twice: $asked", listOf("page"), asked.map { it.substringBefore(" ") })
            shot("live-11-page"); val step = Guides.onStep; val at = Guides.onRing; assertNotNull("no ring on Jobs", at)
            // 2. The page moves under the ring: it is not left behind
            val seen = ArrayList<String>(); val t0 = System.currentTimeMillis(); var gone = -1L
            val finger = Thread { swipeUp(700) }; finger.start()
            while (System.currentTimeMillis() - t0 < 3500) {
                val r = Guides.onRing; val ms = System.currentTimeMillis() - t0
                if (gone < 0 && r != at) gone = ms
                if (seen.isEmpty() || seen.last().substringAfter(' ') != "$r") seen.add("$ms $r"); Thread.sleep(20)
            }
            finger.join(); 
            assertTrue("the ring stayed where it was while the page moved: $seen", gone in 0..1500)
            shot("live-12-scrolled"); assertEquals("a scroll is not a step done", step, Guides.onStep)
            // 3. The list: one step, however far they scroll
            sh("input swipe ${dev.displayWidth / 3} ${dev.displayHeight * 25 / 100} ${dev.displayWidth / 3} ${dev.displayHeight * 65 / 100} 300")
            card("Tap \u201CJobs\u201D.*") { "back at the top: its step again. Asked: $asked" }; Thread.sleep(2500)
            val jobs = Guides.onRing; assertNotNull("the ring is back when the page rests: ${Guides.lastCards} $asked", jobs); shot("live-13-back")
            sh("input tap ${jobs!!.centerX()} ${jobs.centerY()}")
            card("Tap the job you want\\..*") { "the list's step. Asked: $asked" }; Thread.sleep(1500)
            shot("live-14-list"); val n = asked.size; val number = Guides.onStep; val words = Guides.onCard
            assertTrue("a new page is a new step: $step, $number", number != step); assertEquals("nothing is ringed", null, Guides.onRing)
            for (k in 1..5) { swipeUp(if (k % 2 == 0) 150 else 500); Thread.sleep(1600); if (k == 2) shot("live-15-list-scrolled")
                assertEquals("scroll $k: other words. Asked: ${asked.drop(n)}", words, Guides.onCard); assertEquals("scroll $k: the number went on", number, Guides.onStep) }
            shot("live-16-list-far"); assertEquals("asked again after a scroll: ${asked.drop(n)}", n, asked.size)
            // 4. They tap one: the guide goes on
            sh("input tap ${dev.displayWidth / 3} ${dev.displayHeight * 30 / 100}")
            card("Tap \u201CApply on Site 3\u201D.*") { "one job is open. Asked: ${asked.drop(n)}" }; Thread.sleep(800); shot("live-17-one")
            assertTrue("a job was opened: the next step. ${Guides.onStep}. Asked: ${asked.drop(n)}", Guides.onStep.startsWith("Step 4"))
        } finally { Server.standIn = null; ctx.getSharedPreferences("sg", 0).edit().remove("shot_ok").remove("shot_auto").commit(); pages.stop(); sh("am force-stop $chrome"); sh("am clear-debug-app"); sh("rm /data/local/tmp/chrome-command-line") }
    }

    // A box is open with the keyboard up: the card, the ring and the side buttons share what is left of a small screen
    private fun keyboard(name: String) {
        dev.pressHome(); taught(st("Settings", "Set"), st("Search settings"), st("Dark theme", "dark"), st("Use")); open(settings)
        see("Tap \u201CSearch settings\u201D\\.", "inside the app, step 2"); shot("$name-box"); buttonsFree("the search box")
        dev.findObject(By.pkg(settings).text("Search settings")).click()
        see("Type \u201Cdark\u201D.*", "the box is open: what to type"); Thread.sleep(1500); shot("$name-keyboard")
        assertTrue("the keyboard is not up", sh("dumpsys input_method").contains("mInputShown=true"))
        buttonsFree("the keyboard is open")
        val stop = box(By.desc("Stop the guide"))!!; val ime = Rect()
        ins.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).let { a ->
            a.serviceInfo = a.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
            a.windows.firstOrNull { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.getBoundsInScreen(ime)
        }
        assertTrue("Stop $stop is on the keyboard $ime", !ime.isEmpty && stop.bottom <= ime.top)
        // They type; the result comes: only the tap is left, and the ring is on the result, not on the box
        sh("input text dark"); see("Tap \u201CDark theme\u201D\\.", "the result is there"); Thread.sleep(800); shot("$name-result"); buttonsFree("the result")
        assertEquals(2, Guides.index)
    }
    @Test fun typingInABox() = keyboard("live-7")
    @Test fun typingInABoxWithBigWords() {   // and as everyone else has it: no TEST strip
        ctx.getSharedPreferences("sg", 0).edit().putBoolean("tester", false).commit(); sh("settings put system font_scale 1.3")
        try { keyboard("live-8-big") } finally { sh("settings put system font_scale 1.0"); ctx.getSharedPreferences("sg", 0).edit().remove("tester").commit() }
    }

    // ---- v0.166: the free guides (Roads), followed by a robot that knows nothing but ScreenGuide's own ring and card. No helper: any
    // question to it is counted, and there must be none. The chat app is a stand-in (PretendChat); Contacts and Settings are the phone's.
    private val pretend = ctx.packageName + ".test"
    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())
    private fun chatApp(page: String) { sh("am start -n $pretend/zm.screenguide.PretendChat --es page $page"); Thread.sleep(1500) }
    private fun road(id: String, pkg: String, name: String, goal: String? = null, helper: Boolean = false) {
        asked.clear(); Server.standIn = { path, _ -> if (path == "/next") { asked.add(path); 503 to "{\"detail\":\"no credit\"}" } else 200 to "{}" }
        ctx.getSharedPreferences("sg", 0).edit().putBoolean("smart_ok", helper).putBoolean("shot_ok", false).putBoolean("shot_auto", false).commit()
        Guides.setLang(ctx, "en"); Roads.byId(id)!!.let { Guides.roadOn(it, goal ?: it.goal, name, pkg) }
    }
    private fun after(what: () -> Unit) = try { what() } finally { Server.standIn = null; ctx.getSharedPreferences("sg", 0).edit().remove("smart_ok").remove("shot_ok").remove("shot_auto").commit() }
    private fun tapRing() { val r = Guides.onRing; if (r != null) sh("input tap ${r.centerX()} ${r.centerY()}") }
    // Does what each card says until the guide ends: hands = what to do on a card (by its words) where a ring is not enough
    private var end = "Done"   // how its last card starts
    private fun robot(id: String, ms: Long, vararg hands: Pair<String, () -> Unit>): List<String> {
        val cards = ArrayList<String>(); val t0 = System.currentTimeMillis(); var did = 0L
        while (Guides.active != null && System.currentTimeMillis() - t0 < ms) {
            val c = Guides.onCard; if (c.isEmpty() || c.startsWith("Looking")) { Thread.sleep(80); continue }
            Thread.sleep(700); if (Guides.onCard != c || Guides.active == null) continue
            if (cards.lastOrNull() != c) { cards.add(c); shot("road-$id-${cards.size}"); if (Guides.onRing != null) buttonsFree("$id, “$c”") }
            else if (System.currentTimeMillis() - did < 5000 && !c.startsWith("Scroll")) continue   // a person waits a little before they tap the same thing again
            if (Guides.onCard != c) continue
            (hands.firstOrNull { Regex(it.first).containsMatchIn(c) }?.second ?: { tapRing() })(); did = System.currentTimeMillis(); Thread.sleep(900)
        }
        val t1 = System.currentTimeMillis(); while (System.currentTimeMillis() - t1 < 9000 && !Guides.onCard.startsWith(end)) Thread.sleep(50)   // the last page can be slow to open
        cards.add(Guides.onCard); shot("road-$id-end")
        // v0.172: and it stays, to be read (an earlier task's timer took it away)
        if (cards.last().startsWith(end)) { Thread.sleep(600); assertTrue("$id: the last card went away at once. Cards: $cards, now: “${Guides.onCard}”", Guides.onCard.startsWith(end)) }
        assertTrue("$id did not end. Cards: $cards. Asked: $asked. The screen: ${Guides.seen.values.lastOrNull()?.take(900)}", Guides.active == null && cards.last().startsWith(end)); assertTrue("the helper was asked: $asked", asked.isEmpty())
        return cards
    }
    private fun press(words: String, ms: Int = 60) { val b = box(By.pkg(pretend).text(words)); assertNotNull("no “$words” on the page", b); sh("input swipe ${b!!.centerX()} ${b.centerY()} ${b.centerX()} ${b.centerY()} $ms") }
    private fun down() = sh("input swipe ${dev.displayWidth / 3} ${dev.displayHeight * 40 / 100} ${dev.displayWidth / 3} ${dev.displayHeight * 20 / 100} 400")

    @Test fun aPhotoWithNoHelper() = after {
        road("wa_photo", pretend, "Chats app"); chatApp("chats")   // the guide first, then its app opens, as in the app
        val c = robot("photo", 90000, "person or group you want" to { press("Mum") }, "photo or video you want" to { sh("input tap ${dev.displayWidth / 2} ${dev.displayHeight * 25 / 100}") })
        assertEquals("$c", 6, c.size); assertTrue("$c", c[1].contains("paperclip") && c[2].contains("Gallery") && c[4].contains("Send")); assertTrue(Skills.done(ctx, "wa_photo") > 0)
    }
    @Test fun aVoiceNoteWithNoHelper() = after {
        road("wa_voice", pretend, "Chats app"); chatApp("chats")
        val c = robot("voice", 60000, "person or group you want" to { press("Mum") }, "^Press and hold" to { Guides.onRing?.let { sh("input swipe ${it.centerX()} ${it.centerY()} ${it.centerX()} ${it.centerY()} 2500") } })
        assertTrue("$c", c.last().contains("voice note"))
    }
    @Test fun deletingAMessageWithNoHelper() = after {
        road("wa_delete_msg", pretend, "Chats app"); chatApp("chats")
        val c = robot("message", 60000, "person or group you want" to { press("Mum") }, "^Press and hold" to {
            assertTrue("the card is on the newest messages: ${Guides.onCardAt}", Guides.onCardAt!!.last < dev.displayHeight * 6 / 10); press("See you at church", 1200) }, "Tap the one you want" to { press("Delete for everyone") })
        assertTrue("$c", c.any { it.contains("bin") } && c.last().contains("gone"))
    }
    // His group of 24 Dec: never Export chat, Clear chat or Report (they open the page “The wrong button”, and the guide would not end)
    // v0.173 (the owner, 28 Dec: "Check the Google maps guide, if my location is off"): Location is really off here. The map is a pretend one (GitHub's
    // Maps is too old to open), with the words of Google's question. They say no first, then find that a starting place is needed.
    private fun gpsMode() = sh("settings get secure location_mode").trim()
    @Test fun mapsWithLocationOff() = after {
        val was = gpsMode(); sh("settings put secure location_mode 0"); Thread.sleep(800); assertEquals("0", gpsMode())
        try {
            road("maps_place", pretend, "Maps"); chatApp("map"); var asked1 = 0
            val c = robot("maps_place", 120000, "^Type the name|^Tap the place" to { press("Urban Clinic") },
                "Location is off" to { if (asked1 == 0) { press("NO THANKS"); Thread.sleep(1200); if (box(By.pkg(pretend).text("NO THANKS"), 1) == null) asked1 = 1 } else { sh("settings put secure location_mode 3"); tapRing() } })
            assertTrue("$c", c.any { it.startsWith("Tap “OK”") } && c.any { it.contains("Choose start location") } && c.any { it.startsWith("Tap “Your location”") } && c.last().contains("This is the way"))
            // The way is asked for, but the phone does not know where it is
            sh("settings put secure location_mode 0"); road("maps_place", pretend, "Maps"); Guides.roadMem["did_way"] = "1"; Guides.roadMem["last"] = "way"; chatApp("mapdark")
            see("Maps cannot see where you are.*", "it says that Location is off"); shot("maps-dark"); buttonsFree("Location is off")
            sh("settings put secure location_mode 3"); chatApp("mapdark"); see(".*The blue line is the way.*", "Location is on: done"); shot("maps-dark-on")
        } finally { sh("settings put secure location_mode ${was.ifEmpty { "3" }}"); Guides.active = null }
    }
    // The real Maps of GitHub's phone, when it says that it is too old
    @Test fun mapsTooOld() = after {
        org.junit.Assume.assumeTrue("no Maps", ctx.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps") != null)
        road("maps_place", "com.google.android.apps.maps", "Maps"); open("com.google.android.apps.maps"); Thread.sleep(6000)
        val t0 = System.currentTimeMillis(); while (System.currentTimeMillis() - t0 < 40000 && !Guides.onCard.contains("too old")) { if (Guides.onCard.startsWith("Tap “SKIP”")) tapRing(); Thread.sleep(1500) }
        val old = Guides.seen.values.any { it.contains("Update Google Maps to continue") }; shot("maps-old"); val card = Guides.onCard; Guides.active = null
        org.junit.Assume.assumeTrue("this Maps still opens: $card", old); assertTrue("the card: $card", card.contains("This Maps is too old to open. Tap “Update app”"))
    }
    @Test fun aStuckMomentIsWrittenDown() {
        Handler(Looper.getMainLooper()).post { Thread.sleep(3500) }; Thread.sleep(6000)
        val words = sh("cat /data/local/tmp/screens/stuck-aStuckMomentIsWrittenDown-1.png")
        assertTrue("what was written: $words. The files: ${sh("ls /data/local/tmp/screens").takeLast(300)}. $trouble", words.contains("aStuckMomentIsWrittenDown") && words.contains("sleep"))
    }
    @Test fun deletingAGroupWithNoHelper() = after {
        road("wa_delete_group", pretend, "Chats app"); chatApp("chats")
        val c = robot("group", 120000, "group you want" to { press("School parents") }, "^Scroll down" to { down() }, "One moment" to { })
        assertTrue("$c", c.any { it.contains("Leave and delete for me") } && c.any { it.contains("Delete group") } && c.last().contains("other members still have it"))
    }
    @Test fun aContactWithNoHelper() = after {
        val app = Guides.roadApp(ctx, Roads.byId("contact")!!, "x"); assertNotNull("no app for contacts", app)
        road("contact", app!!.second, app.first); open(app.second); Thread.sleep(3000)
        val c = robot("contact", 120000, "person\u2019s name" to { tapRing(); Thread.sleep(1500); sh("input text Bwalya"); Thread.sleep(1500) }, "^(Type the phone number|.*then type the number)" to { tapRing(); Thread.sleep(1500); sh("input text 0977000000"); Thread.sleep(1500) }, "^Scroll down" to { down() })
        assertTrue("$c", c.last().contains("saved"))
        // the name and the number went into their own boxes: the ring was on the boxes
        assertTrue("$c", c.any { it.contains("name") } && c.any { it.contains("number.") && !it.startsWith("Done") }); Thread.sleep(1500)
        assertNotNull("the contact's page has the name alone", box(By.text("Bwalya")))
    }
    @Test fun spaceWithNoHelper() = after {
        road("free_space", settings, "Settings"); open(settings); Thread.sleep(2000)
        val c = robot("space", 90000, "^Scroll down" to { down() }); assertTrue("$c", c.any { it.contains("Storage") })
    }
    // A page it does not know, with no credit for the helper: it asks once, says so, and the guide goes on. Help: the same.
    @Test fun noCreditIsNotTheEnd() = after {
        road("wa_photo", pretend, "Chats app", helper = true); chatApp("strange")
        card("I do not know this page\\. Next: .*") { "an unknown page. Asked: $asked. ${Guides.lastCards}" }; shot("road-unknown"); assertTrue("asked too often: $asked", asked.size in 1..2)
        chatApp("chat"); card(".*paperclip.*") { "it goes on. ${Guides.lastCards}" }; assertNotNull(Guides.onRing); Thread.sleep(1200)
        val help = box(By.desc("I am stuck, help me"))!!; sh("input tap ${help.centerX()} ${help.centerY()}")
        card("(?s)I can.t answer right now\\. Follow the ring\\..*paperclip.*") { "Help with no credit. ${Guides.lastCards}" }; assertNotNull("the ring stays", Guides.onRing); shot("road-help")
        Guides.active = null
    }

    // ---- v0.169: the tasks of Explore that GitHub's phone can do for real, on its own Settings, Clock, Messages and Chrome. The Settings page
    // opens by itself, as when the task is started in the app. One that fails does not stop the others: all of them are named at the end.
    private val failed = ArrayList<String>()
    private fun tapWords(re: String) { val b = box(By.text(Pattern.compile(re))); if (b != null) sh("input tap ${b.centerX()} ${b.centerY()}") }
    private fun type(t: String) { Thread.sleep(1200); sh("input text $t"); Thread.sleep(1500) }
    private fun task(id: String, app: String? = null, want: String = "", ms: Long = 75000, vararg hands: Pair<String, () -> Unit>) {
        try {
            val r = Roads.byId(id)!!; val page = if (app == null) Guides.roadPage(ctx, r) else null
            assertTrue("no page opens for $id: ${r.pages}", app != null || page != null)
            road(id, app ?: page!!.second, Guides.shownName(ctx, app ?: page!!.second) ?: "Settings")
            if (page != null) ctx.startActivity(page.first) else open(app!!)
            Thread.sleep(2500)
            val c = robot(id, ms, *hands, "^Scroll" to { down() }, "^One moment" to { }); assertTrue("$id, wanted “$want”: $c", c.last().contains(want)); println("task $id ok: $c")
        } catch (e: Throwable) { failed.add("$id: ${e.message?.take(1800)}"); Guides.active = null }
        dev.pressHome(); Thread.sleep(700)
    }
    private fun allWell() { val f = failed.toList(); failed.clear(); assertTrue(f.size.toString() + " did not work:\n" + f.joinToString("\n"), f.isEmpty()) }
    private val anApp = "^Tap the app" to { tapWords("Calendar") }

    @Test fun exploreScreenAndSound() = after {
        sh("cmd uimode night no"); sh("settings put system screen_off_timeout 30000"); sh("cmd notification set_dnd off")
        try {
            task("dark", want = "dark look is on"); assertTrue("the phone is dark", sh("cmd uimode night").contains("yes"))
            task("timeout", want = "Done", hands = arrayOf("^Tap how long" to { tapWords("5 minutes") })); assertTrue(sh("settings get system screen_off_timeout").trim(), sh("settings get system screen_off_timeout").trim() == "300000")
            task("quiet", want = "quiet now")
            task("ringtone", want = "new ringtone", hands = arrayOf("^Tap a group" to { tapWords("Pixel Sounds") }, "^Tap a sound" to { tapWords("Zen|Beats|Copycat|Crackle") }))
        } finally { sh("cmd uimode night no"); sh("cmd notification set_dnd off"); sh("settings put system screen_off_timeout 1800000") }
        allWell()
    }
    @Test fun exploreFixMyPhone() = after {
        sh("settings put global auto_time 0"); sh("settings put global auto_time_zone 0")
        task("time", want = "right time by itself"); sh("settings put global auto_time 1"); sh("settings put global auto_time_zone 1")
        end = "The time is set"; task("time", want = "network already"); end = "Done"
        task("model", want = "Done"); task("battery_apps", want = "battery"); task("data_apps", want = "data"); task("phone_update", want = "Done")
        allWell()
    }
    @Test fun exploreOneApp() = after {
        for (id in listOf("stop_app", "app_quiet", "app_data")) { open("com.google.android.calendar"); Thread.sleep(3500); dev.pressHome(); Thread.sleep(500); task(id, want = "Done", hands = arrayOf(anApp)) }
        task("app_perm", want = "cannot use it", hands = arrayOf(anApp, "^Tap what this app" to { tapWords("Contacts|Location") }))
        allWell()
    }
    @Test fun exploreClockAndMessages() = after {
        task("alarm", want = "alarm is set")
        task("sms", "com.google.android.apps.messaging", "Done", 100000, "^Type the number" to { type("0977000000") }, "^Type your message" to { type("hello") })
        allWell()
    }
    @Test fun exploreChrome() = after {
        org.junit.Assume.assumeTrue("no Chrome on this phone", ctx.packageManager.getLaunchIntentForPackage(chrome) != null)
        chromeReady()
        task("web_search", chrome, "answers", 90000, "microphone" to { type("maize") }, "key on the keyboard" to { sh("input keyevent 66"); Thread.sleep(3000) })
        task("web_history", chrome, "is gone", 90000)
        allWell()
    }

    // ---- v0.171 (the owner, 28 Dec, a recording of "Get help from someone": "Are you sure the feature in this recording is polished?"):
    // the whole of it on a phone, with a pretend server and a pretend helper
    private val sent = java.util.Collections.synchronizedList(ArrayList<String>()); @Volatile private var helperThere = false; @Volatile private var point: JSONObject? = null; @Volatile private var pointNo = 0
    private fun pointAt(label: String, r: Rect) { pointNo++; val w = dev.displayWidth.toDouble(); val h = dev.displayHeight.toDouble()
        point = JSONObject().put("id", pointNo).put("label", label).put("say", "").put("x", r.left / w).put("y", r.top / h).put("w", r.width() / w).put("h", r.height() / h) }
    private fun waitFor(what: String, ms: Long = 9000, ok: () -> Boolean) { val t = System.currentTimeMillis(); while (!ok()) { if (System.currentTimeMillis() - t > ms) { shot("live-problem"); fail("$what. Card: ${Guides.onCard}. Ring: ${Guides.onRing}. Sent: ${sent.lastOrNull()?.take(600)}") }; Thread.sleep(60) } }
    private fun liveSide(what: String) {   // the side buttons are there, whole, and nothing lies on Stop
        val stop = box(By.desc("Stop live help")); assertNotNull("$what: no Stop", stop); assertTrue("$what: Stop is cut $stop", stop!!.height() >= 40 && stop.bottom <= dev.displayHeight)
        box(By.pkg(ctx.packageName).text(Pattern.compile("(Tap|Your helper is|Waiting for your|Look for|Please).*", Pattern.DOTALL)), 2)?.let { assertFalse("$what: the card $it lies on Stop $stop", Rect.intersects(it, stop)) }
    }
    private val hearAgain = By.desc(Pattern.compile("Your helper (is here|sees your screen)\\. Tap to hear them again")); private val bySpeaking = By.desc("Speak to your helper"); private val byTyping = By.desc("Type to your helper")
    @Test fun liveHelp() {
        sent.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        Server.standIn = { path, body ->
            if (path.endsWith("/end")) sent.add("END")
            body?.optJSONObject("screen")?.let { sent.add(it.toString()) }
            200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString()
        }
        try {
            open(settings); Thread.sleep(2500); Live.start("t1", "k", "https://example.org/live/t1"); Live.started -= LiveLook.SEND_MS; dev.swipe(dev.displayWidth / 2, dev.displayHeight * 6 / 10, dev.displayWidth / 2, dev.displayHeight * 58 / 100, 20)
            assertTrue("the side buttons", waitHas(By.desc("Waiting for your helper"), 8000)); Thread.sleep(5000); shot("live-30-waiting"); liveSide("waiting"); assertFalse("nobody to answer yet", has(bySpeaking) || has(byTyping))
            assertTrue("something was sent before anybody opened the link: $sent", sent.isEmpty())
            helperThere = true; waitFor("the helper came") { Guides.onCard.startsWith("Your helper is here") }; shot("live-31-here"); liveSide("here"); assertNotNull("Speak", box(bySpeaking)); assertNotNull("Type", box(byTyping)); assertFalse("Repeat gave its place to Type", has(By.pkg(ctx.packageName).text("Repeat"))); waitFor("the screen is sent") { sent.any { it.contains("Display") || it.contains("Battery") } }
            // a point: the ring is on it, and goes with it
            val row = box(By.text("Display")) ?: run { for (k in 1..4) if (!has(By.text("Display"))) down(); box(By.text("Display"))!! }
            pointAt("Display", row); waitFor("the ring") { Guides.onCard == "Tap \u201CDisplay\u201D." && Guides.onRing != null }; Thread.sleep(700); shot("live-32-point"); liveSide("pointing")
            val was = Guides.onRing!!; dev.swipe(dev.displayWidth / 2, dev.displayHeight * 60 / 100, dev.displayWidth / 2, dev.displayHeight * 48 / 100, 40); Thread.sleep(2500)
            val nowAt = box(By.text("Display"))!!; val ring = Guides.onRing; shot("live-33-moved")
            assertTrue("the ring stayed behind: $was -> $ring, Display is at $nowAt", ring != null && ring.contains(nowAt.centerX(), nowAt.centerY()) && Math.abs(nowAt.centerY() - was.centerY()) > 20); liveSide("after the page moved")
            click(hearAgain); Thread.sleep(900); assertEquals("Tap \u201CDisplay\u201D.", Guides.onCard)
            Guides.onRing!!.let { sh("input tap ${it.centerX()} ${it.centerY()}") }; waitFor("the ring and the card go with the tap") { Guides.onRing == null && Guides.onCard.isEmpty() }
            // something that is not on this screen any more, and a box to type in that has no name
            Thread.sleep(1500); pointAt("Battery", Rect(10, 300, 200, 340)); waitFor("not on this screen") { Guides.onCard.startsWith("Look for \u201CBattery\u201D.") }; assertNull(Guides.onRing); shot("live-34-not-here"); liveSide("not here")
            chatApp("chat"); val field = box(By.clazz("android.widget.EditText")); if (field != null) { Thread.sleep(1200); pointAt("(typed)", field); waitFor("a box") { Guides.onCard.startsWith("Tap ") && !Guides.onCard.contains("(typed)") }; shot("live-35-box") }
            // the link opened on this same phone
            chatApp("helper"); assertTrue("it does not say that the link is for the helper", waitHas(By.textStartsWith("This link is for your helper"), 9000)); Thread.sleep(1200); shot("live-36-own-link")
            Rect.intersects(box(By.desc("Stop live help"))!!, box(By.text("Send the link"))!!.apply { top = box(By.textStartsWith("This link is for your helper"))!!.top; left = 0; right = dev.displayWidth }).let { assertFalse("the card lies on Stop", it) }
            waitFor("the screen inside itself is not sent") { sent.last().contains("\"private\":true") }
            click(By.desc("Stop live help")); waitFor("it ends") { Live.id == null && sent.contains("END") }; Thread.sleep(800); assertFalse(has(By.desc("Stop live help"))); assertEquals("", Guides.onCard)
        } finally { Server.standIn = null; Live.stop() }
    }
    // v0.176 (the owner's test, 29 Dec): the helper came while the phone was still on ScreenGuide's own page. The helper sees nothing there, and
    // nothing said to leave it.
    @Test fun liveHelpFromInside() {
        sent.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        Server.standIn = { _, body -> body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        try {
            ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).putLong("update_checked", System.currentTimeMillis()).commit()
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); assertTrue(waitHas(By.desc("Menu"), 9000)); Thread.sleep(1500)
            Live.start("t3", "k", "https://example.org/live/t3"); click(By.desc("Menu")); Thread.sleep(1500); dev.pressBack(); Thread.sleep(1000); helperThere = true
            assertTrue("it does not say to leave ScreenGuide", waitHas(By.textStartsWith("Your helper cannot see ScreenGuide itself"), 12000)); Thread.sleep(700); shot("live-40-inside")
            waitFor("the helper is told where they are") { sent.any { it.contains("\"private\":true") && it.contains("ScreenGuide") } }
            click(By.text("Home screen")); waitFor("the helper sees the home screen") { sent.last().contains("Home screen") }; Thread.sleep(900); shot("live-41-home")
            assertFalse("the card stayed", has(By.textStartsWith("Your helper cannot see ScreenGuide itself"))); assertTrue("Stop is there", waitHas(By.desc("Stop live help"), 6000))
            // a message from the helper's page while they are inside again: it is shown there too
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(2500)
            point = JSONObject().put("id", ++pointNo).put("say", "Please go to your home screen, and open the app you need help with."); waitFor("the helper's words") { Guides.onCard.startsWith("Please go to your home screen") }; Thread.sleep(600); shot("live-42-asked")
        } finally { Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // v0.176 (the owner's tablet, 29 Dec): the helper read a contact's whole number, spelled out digit by digit. It must not leave the phone.
    @Test fun aNumberNeverLeavesThePhone() {
        sent.clear(); helperThere = true; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        Server.standIn = { _, body -> body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        try {
            Live.start("t4", "k", "https://example.org/live/t4"); chatApp("contact"); waitFor("the contact is sent", 15000) { sent.any { it.contains("Voice call") } }
            val words = sent.flatMap { s -> JSONObject(s).optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("t") } } ?: emptyList() }.distinct()
            assertTrue("a number left the phone: $words", words.none { w -> w.count { it.isDigit() } >= 6 }); assertTrue("$words", words.containsAll(listOf("Voice call, + \u2022\u2022\u2022\u2022", "Phone + \u2022\u2022\u2022\u2022", "+\u2022\u2022\u2022\u2022", "History")))
            pointAt("Voice call, + \u2022\u2022\u2022\u2022", box(By.descStartsWith("Voice call"))!!); waitFor("the ring on the call button") { Guides.onCard == "Tap \u201CVoice call\u201D." && Guides.onRing != null }; Thread.sleep(700); shot("live-43-contact")
        } finally { Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    private val pics = java.util.Collections.synchronizedList(ArrayList<String>())   // the pictures a helper would get
    private fun last(): android.graphics.Bitmap { val b = android.util.Base64.decode(pics.last(), android.util.Base64.DEFAULT); return android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size) }
    // The picture as the helper gets it, among the pictures of this test
    private fun keep(name: String) { val w = pics.last(); sh("mkdir -p /data/local/tmp/screens"); sh("sh -c echo\${IFS}$w|base64\${IFS}-d>/data/local/tmp/screens/$name.png") }
    // How much of this place in the picture is our paint?
    private fun paint(b: android.graphics.Bitmap, r: Rect): Double {
        val f = b.width / dev.displayWidth.toFloat(); var n = 0; var all = 0
        for (x in (r.left * f).toInt() + 2 until (r.right * f).toInt() - 2 step 2) for (y in (r.top * f).toInt() + 2 until (r.bottom * f).toInt() - 2 step 2) {
            val c = b.getPixel(x.coerceIn(0, b.width - 1), y.coerceIn(0, b.height - 1)); all++
            if (Math.abs((c shr 16 and 255) - 0x3A) < 26 && Math.abs((c shr 8 and 255) - 0x4A) < 26 && Math.abs((c and 255) - 0x4F) < 26) n++ }
        return n / Math.max(1, all).toDouble()
    }
    // Black letters that can still be read there
    private fun ink(b: android.graphics.Bitmap, r: Rect): Int {
        val f = b.width / dev.displayWidth.toFloat(); var n = 0
        for (x in (r.left * f).toInt() until (dev.displayWidth * 0.7 * f).toInt()) for (y in (r.top * f).toInt() until (r.bottom * f).toInt()) {
            val c = b.getPixel(x.coerceIn(0, b.width - 1), y.coerceIn(0, b.height - 1)); if ((c shr 16 and 255) < 45 && (c shr 8 and 255) < 45 && (c and 255) < 45) n++ }
        return n
    }
    // Letters of any colour there: places that are much lighter or darker than the corner
    private fun letters(b: android.graphics.Bitmap, r: Rect): Int {
        val f = b.width / dev.displayWidth.toFloat(); fun at(x: Int, y: Int) = b.getPixel(x.coerceIn(0, b.width - 1), y.coerceIn(0, b.height - 1)).let { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) }
        val back = at((r.right * f).toInt() - 6, (r.top * f).toInt() + 4); var n = 0
        for (x in (r.left * f).toInt() until (r.right * f).toInt()) for (y in (r.top * f).toInt() until (r.bottom * f).toInt()) if (Math.abs(at(x, y) - back) > 180) n++
        return n
    }
    private fun tapOn(sel: BySelector) { val r = box(sel); assertNotNull("$sel is not there", r); sh("input tap ${r!!.centerX()} ${r.centerY()}") }
    // v0.179 (the owner's test, 29 Dec): with a menu open, Android tells nothing of the page behind it, and a number there could be read. On the contact page.
    private fun behindAMenu(way: String) {
        waitFor("$way: our own card goes") { Guides.onCard.isEmpty() }; val k0 = pics.size; waitFor("$way: a picture without it") { pics.size > k0 || last().let { b -> ink(b, box(By.text("Dec 2026"))!!) > 40 } }; Thread.sleep(1500)
        val spelled = box(By.textStartsWith("Phone + 1 2 3"))!!; val year = box(By.text("Dec 2026"))!!; val b = last(); val shown = b
        assertTrue("$way: a year is no secret: ink ${ink(b, year)}, paint ${paint(b, year)}", ink(b, year) > 40 && paint(b, year) < 0.05)
        val n = pics.size; val m = sent.size; tapOn(By.text("Choose")); assertTrue("$way: the menu", waitHas(By.text("Rename"), 6000)); waitFor("$way: a picture with the menu") { pics.size > n && sent.last().contains("Rename") }; Thread.sleep(1500); keep("live-52-menu-$way")
        // The number above the menu, spelled out: its paint is one colour from end to end (the menu itself lies over the other one)
        val c = last(); val u = dev.displayWidth / 320f; val digits = Rect((74 * u).toInt(), spelled.top + (8 * u).toInt(), (225 * u).toInt(), spelled.top + (20 * u).toInt())
        assertTrue("$way: the test looks at the right place: ${letters(shown, digits)}", letters(shown, digits) == 0 && paint(shown, digits) > 0.95); assertTrue("$way: the number behind the menu can be read: ${letters(c, digits)}", letters(c, digits) == 0)
        // Beside the menu nothing of the page as it is now: the "+" at the edge is from the checked picture, darker like all of it
        assertTrue("$way: behind the menu it is darker: ${letters(c, year)}", ink(c, year) > 20 && c.getPixel(c.width - 8, c.height - 200) and 255 in 100..190)
        val row = box(By.text("Rename"))!!; assertTrue("$way: the menu itself is there: ${letters(c, row)}", letters(c, row) > 30)
        val k = pics.size; tapOn(By.text("Rename")); waitFor("$way: the page again") { pics.size > k && !sent.last().contains("Rename") }; Thread.sleep(1200)
        assertTrue("$way: an ordinary page was called private: ${sent.drop(m).map { it.take(60) }}", sent.drop(m).none { it.contains("\"private\":true") })
        // The same menu over a page with a password: it stays private
        chatApp("password"); waitFor("$way: private") { sent.last().contains("\"private\":true") }; val q = pics.size
        tapOn(By.text("Choose")); assertTrue(waitHas(By.text("Rename"), 6000)); Thread.sleep(4000); assertEquals("$way: a picture of a private page behind a menu", q, pics.size); assertFalse("$way: not even its words", sent.last().contains("Secret")); tapOn(By.text("Rename")); Thread.sleep(800)
        chatApp("contact"); waitFor("$way: the picture is back") { pics.size > q }; Thread.sleep(1500)
    }
    // v0.177 (the owner, 29 Dec: "Why can't the get help feature work like proper screen share?"): the screen as a picture. What must not be seen
    // is painted over before it is sent, a private page is never sent, and nothing is sent while nothing changes.
    @Test fun theHelperSeesTheScreen() {
        sent.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en"); pics.clear()
        Server.standIn = { _, body ->
            body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; body?.optString("pic")?.takeIf { it.isNotEmpty() }?.let { pics.add(it) }
            200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString()
        }
        try {
            Live.start("t5", "k", "https://example.org/live/t5", true); chatApp("contact"); Thread.sleep(3500); assertTrue("a picture before anybody opened the link", pics.isEmpty() && sent.isEmpty())
            helperThere = true; waitFor("a picture of the screen", 15000) { pics.isNotEmpty() }; Thread.sleep(2500)
            val b = last(); keep("live-44-what-the-helper-sees"); shot("live-45-their-phone"); assertEquals(540, b.width); assertTrue("the whole screen: ${b.width} x ${b.height}", Math.abs(b.height / 540.0 - dev.displayHeight / dev.displayWidth.toDouble()) < 0.12)
            assertTrue("a small picture: ${pics.last().length}", pics.last().length < 160_000)
            val number = box(By.text("+123 45 6789012"))!!; val name = box(By.text("A friend"))!!
            // Its box is as wide as the screen; the paint is on the digits ("+" alone is left), and the name beside it is not touched
            assertTrue("the number is there to read: ink ${ink(b, number)}, the name has ${ink(b, name)}, paint ${paint(b, number)}", ink(b, number) < 20 && ink(b, name) > 50 && paint(b, number) > 0.2); assertTrue("the name is painted over too", paint(b, name) < 0.05)
            val spelled = box(By.textStartsWith("Phone + 1 2 3"))!!; assertTrue("the number spelled out is there to read: paint ${paint(b, spelled)}", paint(b, spelled) > 0.2)
            assertTrue(sent.last().contains("Voice call"))
            behindAMenu("new")
            // Nothing changes: nothing is sent, but for the ring's own coming and going
            Thread.sleep(6000); val n = pics.size; Thread.sleep(9000); assertTrue("pictures of the same screen: ${pics.size - n}", pics.size - n <= 1)
            // A place with no name on it: the ring is there
            val y = dev.displayHeight * 80 / 100; pointNo++; point = JSONObject().put("id", pointNo).put("label", "").put("say", "").put("spot", true).put("x", 0.5).put("y", 0.8).put("w", 0.12).put("h", 0.06)
            waitFor("the ring on that place") { Guides.onCard == "Tap here." && Guides.onRing?.contains(dev.displayWidth * 55 / 100, y + 6) == true }; waitFor("the helper sees the ring") { pics.size > n }; Thread.sleep(1500); keep("live-46-with-the-ring")
            // Never a page with a password, nor one that asks for a PIN
            for (p in listOf("password", "pin")) {
                chatApp("chats"); waitFor("the chats") { sent.last().contains("Friend 1") }; Thread.sleep(1500); chatApp(p); waitFor("the $p page is private") { sent.last().contains("\"private\":true") }
                val k = pics.size; Thread.sleep(5000); assertEquals("a picture of the $p page", k, pics.size); assertTrue(sent.last().contains("\"private\":true"))
            }
            chatApp("chats"); val k = pics.size; waitFor("the picture is back") { pics.size > k }
            // Only the words, from now on
            Live.pictures = false; Thread.sleep(2500); val m = pics.size; chatApp("chat"); waitFor("the words") { sent.last().contains("Good morning") }; Thread.sleep(3000); assertEquals("a picture after they said no", m, pics.size)
        } finally { Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // v0.180 (the owner's tablet, 29 Dec: the person being helped had nothing on the screen to answer with; "voice notes can do")
    @Test fun bothCanSpeak() {
        sent.clear(); pics.clear(); helperThere = true; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        val answers = java.util.Collections.synchronizedList(ArrayList<JSONObject>()); var voice = ""; var shown = 0; var asked = 0
        Server.standIn = { path, body ->
            if (path.endsWith("/answer")) { answers.add(JSONObject(body.toString())); 200 to "{\"ok\":true}" }
            else if (path.contains("/voice/")) { asked++; 200 to voice }
            else {
                body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; body?.optString("pic")?.takeIf { it.isNotEmpty() }?.let { pics.add(it) }; body?.optInt("shown")?.let { shown = maxOf(shown, it) }
                200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString()
            }
        }
        val answer = bySpeaking; val speak = By.desc("Tap and speak"); AnswerActivity.silenceCounts = true
        fun voices() = answers.filter { it.has("voice") }
        try {
            Live.start("t7", "k", "https://example.org/live/t7", true); chatApp("contact"); waitFor("a picture of the contact", 20000) { pics.isNotEmpty() && sent.lastOrNull()?.contains("Voice call") == true }; Thread.sleep(800)
            // The helper points: their page is told as soon as the ring is there
            pointAt("Voice call, + \u2022\u2022\u2022\u2022", box(By.descStartsWith("Voice call"))!!); waitFor("the ring") { Guides.onRing != null && Guides.onCard == "Tap \u201CVoice call\u201D." }; waitFor("the helper is told that they see it", 3000) { shown == pointNo }
            Thread.sleep(2500); shot("live-60-answer-button"); liveSide("with Answer")
            // One tap
            click(answer); assertTrue("the panel", waitHas(speak, 6000)); Thread.sleep(900); shot("live-61-answer-panel"); assertNull("a ring over the panel", Guides.onRing); assertEquals("", Guides.onCard)
            for (w in LiveVoice.QUICK) assertNotNull(w, box(By.text(w)))
            val n = pics.size; Thread.sleep(2500); assertEquals("a picture of our own panel", n, pics.size)
            click(By.text(LiveVoice.QUICK[2])); waitFor("the answer goes") { answers.any { it.optString("say") == LiveVoice.QUICK[2] } }; Thread.sleep(300); shot("live-62-sent")
            waitFor("the ring is back") { Guides.onRing != null && Guides.onCard == "Tap \u201CVoice call\u201D." }; assertFalse(has(speak)); assertTrue("the helper saw \u201Cprivate\u201D: $sent", sent.none { it.contains("\"private\":true") })
            // A voice note
            assertTrue("a voice before they spoke", voices().isEmpty()); click(answer); click(speak)
            val allow = By.res(Pattern.compile(".*permission_allow_(foreground_only_)?button")); if (waitHas(allow, 2500)) { Thread.sleep(700); shot("live-63-the-phone-asks"); assertFalse("the side buttons lie on the phone's question", has(By.desc("Stop live help"))); click(allow) }
            waitFor("the helper is told that they speak") { answers.any { it.optBoolean("speaking") } }; Thread.sleep(2600); shot("live-64-speaking"); assertTrue("sent before Send", voices().isEmpty())
            click(By.text("Send")); waitFor("the voice note goes") { voices().size == 1 }; voice = voices()[0].getString("voice"); val m4a = android.util.Base64.decode(voice, android.util.Base64.DEFAULT)
            assertEquals("ftyp", String(m4a, 4, 4)); assertTrue("${m4a.size} bytes", m4a.size in 300..60_000); assertFalse(java.io.File(ctx.cacheDir, "answer.m4a").exists()); waitFor("the panel goes") { !has(speak) && Guides.onRing != null }
            // Not sent when they cancel, nor when they go away
            click(answer); click(speak); Thread.sleep(1200); click(By.text("Cancel")); assertTrue(waitHas(speak, 3000)); click(speak); Thread.sleep(1000); dev.pressHome(); Thread.sleep(2500); assertEquals("not sent by itself", 1, voices().size); assertFalse(has(speak))
            // The helper speaks: it plays by itself, the ring they talk about stays, and a tap on the card plays it again
            chatApp("contact"); waitFor("the contact again", 20000) { sent.last().contains("Voice call") }; Thread.sleep(1200); pointAt("Voice call, + \u2022\u2022\u2022\u2022", box(By.descStartsWith("Voice call"))!!); waitFor("the ring") { Guides.onRing != null }; Thread.sleep(1200)
            point = JSONObject().put("id", ++pointNo).put("say", "Your helper sent a voice note. Update ScreenGuide to hear it.").put("voice", 1)
            waitFor("the voice note") { Guides.onCard == LiveVoice.NOTE }; assertNotNull("the ring went away", Guides.onRing); waitFor("it plays, and the helper is told") { shown == pointNo }; shot("live-65-their-voice")
            waitFor("the ring's own words again", 9000) { Guides.onCard == "Tap \u201CVoice call\u201D." }; tapOn(By.pkg(ctx.packageName).text("Tap \u201CVoice call\u201D.")); waitFor("a tap on the card plays it again") { Guides.onCard == LiveVoice.NOTE }; assertEquals("fetched twice", 1, asked)
            // What the helper sends while they answer waits until they have finished
            Thread.sleep(3500); click(answer); assertTrue(waitHas(speak, 6000)); point = JSONObject().put("id", ++pointNo).put("say", "Take your time."); Thread.sleep(3500); assertEquals("over the panel", "", Guides.onCard); assertTrue("not yet", shown < pointNo)
            click(By.desc("Close")); waitFor("then it is there") { Guides.onCard == "Take your time." && shown == pointNo }
            // As a helper's own phone makes it: Chrome, and an iPhone
            for ((k, sound) in listOf(HelperSounds.chrome, HelperSounds.iphone).withIndex()) {
                voice = sound; point = JSONObject().put("id", ++pointNo).put("voice", 10 + k); waitFor("voice $k plays") { shown == pointNo }; assertEquals(LiveVoice.NOTE, Guides.onCard); Thread.sleep(2500)
            }
            // v0.181 (the owner's tablet): the card stayed a minute, on the keyboard. It goes soon after the voice; the first button brings it back
            waitFor("the card goes", 12000) { Guides.onCard.isEmpty() }; click(hearAgain); waitFor("and Watching still has it") { Guides.onCard == LiveVoice.NOTE }
            // A recording that cannot be played says so
            voice = "eA=="; point = JSONObject().put("id", ++pointNo).put("voice", 2); waitFor("it says so") { Guides.onCard == LiveVoice.NOT_HERE }
            click(By.desc("Stop live help")); waitFor("it ends") { Live.id == null }; waitFor("the helper's voice stays on the phone") { !java.io.File(ctx.cacheDir, "live_voice").exists() }
        } finally { AnswerActivity.silenceCounts = false; Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // TapThere 0.2: the first test with a real helper (the owner's recording, 30 Dec). The chat that shows the link is not the helper's page; what they have
    // done is not said again, also on phones that do not report a tap; and the side buttons are back as soon as they have answered.
    @Test fun theFirstRealHelper() {
        sent.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en"); val answers = java.util.Collections.synchronizedList(ArrayList<String>())
        Server.standIn = { path, body -> if (path.endsWith("/answer")) { answers.add(body.toString()); 200 to "{\"ok\":true}" } else { body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() } }
        try {
            Live.start("t10", "k", "https://example.org/live/t10"); Live.started -= LiveLook.SEND_MS; chatApp("linked"); assertTrue("the side buttons", waitHas(By.desc("Waiting for your helper"), 9000)); Thread.sleep(6000); shot("live-70-the-link-in-a-chat")
            assertFalse("the chat was taken for the helper's page", has(By.textStartsWith("This link is for your helper"))); helperThere = true; waitFor("they came, and it is noticed") { Live.came }; waitFor("it says so") { Guides.onCard.startsWith("Your helper is here") }
            waitFor("the helper sees the chat") { sent.any { it.contains("A friend") } }; assertTrue("it was called private: $sent", sent.none { it.contains("\"private\":true") })
            // A box: they are in it, and the phone said nothing of the tap
            chatApp("finder"); Thread.sleep(2500); val field = box(By.clazz("android.widget.EditText"))!!; pointAt("Find an app", field); waitFor("the ring on the box") { Guides.onRing != null && Guides.onCard.contains("Find an app") }; Thread.sleep(1500); shot("live-71-a-box"); assertNotNull("gone before they tapped", Guides.onRing)
            sh("input tap ${field.centerX()} ${field.centerY()}"); waitFor("the ring and the card go when they are in the box", 5000) { Guides.onRing == null && Guides.onCard.isEmpty() }; Thread.sleep(700); shot("live-72-in-the-box")
            // The helper's own words stay while they type
            point = JSONObject().put("id", ++pointNo).put("say", "Type the word clock"); waitFor("the words") { Guides.onCard == "Type the word clock" }; Thread.sleep(3000); assertEquals("Type the word clock", Guides.onCard); dev.pressBack(); Thread.sleep(800)
            // It opened another app
            chatApp("contact"); Thread.sleep(2000); pointAt("Voice call, + \u2022\u2022\u2022\u2022", box(By.descStartsWith("Voice call"))!!); waitFor("the ring") { Guides.onRing != null }; Thread.sleep(800); open(settings); val t = System.currentTimeMillis()
            waitFor("the words about the page before go") { Guides.onCard.isEmpty() && Guides.onRing == null }; assertTrue("after ${System.currentTimeMillis() - t} ms", System.currentTimeMillis() - t < 4500); shot("live-73-another-app")
            // They answer: the buttons are back at once
            click(bySpeaking, 9000); click(By.text(LiveVoice.QUICK[0])); waitFor("it goes") { answers.any { it.contains(LiveVoice.QUICK[0]) } }; waitFor("the panel goes", 5000) { !has(By.desc("Tap and speak")) }; val u = System.currentTimeMillis()
            assertTrue("the side buttons", waitHas(By.desc("Stop live help"), 6000)); assertTrue("back after ${System.currentTimeMillis() - u} ms", System.currentTimeMillis() - u < 3500)
        } finally { Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // Ngeya 0.6: the owner's first whole task with a helper (recording, 30 Dec): a menu that opens on the same page, a button made of a picture and words, and a page whose buttons are low
    @Test fun aWholeTask() {
        sent.clear(); helperThere = true; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        Server.standIn = { _, body -> body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        fun gone() = Guides.onRing == null && Guides.onCard.isEmpty()
        try {
            Live.start("t11", "k", "https://example.org/live/t11"); chatApp("files"); waitFor("the helper sees the files", 15000) { sent.lastOrNull()?.contains("Toggle menu") == true }
            pointAt("Toggle menu", box(By.desc("Toggle menu"))!!); waitFor("the ring, and not a name that nobody sees") { Guides.onRing != null && Guides.onCard == "Tap here." }; Thread.sleep(3500); shot("live-80-plus"); assertNotNull("gone before they tapped", Guides.onRing)
            Guides.onRing!!.let { sh("input tap ${it.centerX()} ${it.centerY()}") }; val t = System.currentTimeMillis(); waitFor("the menu is open, so the ring and the words go", 6000) { gone() }; val ms = System.currentTimeMillis() - t; shot("live-81-the-menu"); assertTrue("after $ms ms", ms < 5000)
            fun scans() = JSONObject(sent.last()).optJSONArray("items")?.let { all -> (0 until all.length()).map { all.getJSONObject(it) }.filter { it.getString("t") == "Scan" } } ?: emptyList()
            // 0.7: the menu slid into its place, and nobody told of it
            val edge = 1 - 12 * ctx.resources.displayMetrics.density / dev.displayWidth; waitFor("the helper sees the menu where it is now", 9000) { scans().any { Math.abs(it.getDouble("x") + it.getDouble("w") - edge) < 0.02 } }; val scan = scans()
            assertEquals("one button, not a picture and words: $scan", 1, scan.size); val d = ctx.resources.displayMetrics.density; val w = scan[0].getDouble("w") * dev.displayWidth; val h = scan[0].getDouble("h") * dev.displayHeight; assertTrue("the whole button: $w x $h", w > 70 * d && h > 40 * d)
            val s = scan[0]; val at = Rect((s.getDouble("x") * dev.displayWidth).toInt(), (s.getDouble("y") * dev.displayHeight).toInt(), ((s.getDouble("x") + s.getDouble("w")) * dev.displayWidth).toInt(), ((s.getDouble("y") + s.getDouble("h")) * dev.displayHeight).toInt())
            pointAt("Scan", at); waitFor("the ring round the whole button") { Guides.onCard == "Tap \u201CScan\u201D." && Guides.onRing?.let { it.width() >= at.width() - 4 && it.height() >= at.height() - 4 } == true }; Thread.sleep(3500); shot("live-82-the-whole-button"); assertNotNull(Guides.onRing)
            sh("input tap ${at.centerX()} ${at.centerY()}"); val u = System.currentTimeMillis(); waitFor("another page, so the words go", 6000) { gone() }; val ms2 = System.currentTimeMillis() - u; assertTrue("after $ms2 ms", ms2 < 4500)
            Thread.sleep(1200); point = JSONObject().put("id", ++pointNo).put("say", "Well done!"); waitFor("the words") { Guides.onCard == "Well done!" }; Thread.sleep(900); shot("live-83-well-done")
            val card = box(By.pkg(ctx.packageName).text("Well done!"))!!; val b = box(By.text("Take a picture"))!!; assertFalse("the card lies on the button: $card $b", Rect.intersects(card, b))
        } finally { Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // Ngeya 0.7 (the owner's two pictures of the helper's page, 30 Dec: "It's not polished"): a long number in a row hid the whole row and the "+" on it, and our own buttons lay over the page
    @Test fun aPictureToWorkWith() {
        sent.clear(); pics.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en"); val d = ctx.resources.displayMetrics.density
        Server.standIn = { _, body -> body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; body?.optString("pic")?.takeIf { it.isNotEmpty() }?.let { pics.add(it) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        fun px(b: android.graphics.Bitmap, x: Int, y: Int) = b.getPixel(x * b.width / dev.displayWidth, y * b.width / dev.displayWidth)
        fun near(c: Int, w: Int) = Math.abs((c shr 16 and 255) - (w shr 16 and 255)) < 30 && Math.abs((c shr 8 and 255) - (w shr 8 and 255)) < 30 && Math.abs((c and 255) - (w and 255)) < 30
        try {
            chatApp("filesmany"); Thread.sleep(1500); val rows = dev.findObjects(By.descStartsWith("Recording")).map { it.visibleBounds }; forget(); assertEquals(2, rows.size); val plus = box(By.desc("Toggle menu"))!!; assertTrue("the plus lies on the second row: $plus $rows", Rect.intersects(plus, rows[1]))
            val app = ins.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot(); forget()
            Live.start("t12", "k", "https://example.org/live/t12", true); helperThere = true; chatApp("filesmany"); waitFor("a picture", 15000) { pics.isNotEmpty() && Live.came }; waitFor("the side buttons are on it") { has(By.desc("Stop live help")) }; val n = pics.size; waitFor("a picture with them") { pics.size > n }; Thread.sleep(1500); keep("live-90-their-buttons")
            var b = last(); fun words(r: Rect) = Rect(r.left + (6 * d).toInt(), r.top + (18 * d).toInt(), r.left + (200 * d).toInt(), r.top + (34 * d).toInt())
            assertTrue("the number is there to read: ${ink(b, words(rows[0]))}", ink(b, words(rows[0])) < 12); assertTrue("the plain part of the row is hidden", near(px(b, rows[0].left + (120 * d).toInt(), rows[0].bottom - (5 * d).toInt()), 0xFFFFFF))
            fun buttonsWhole(where: String) { val v = box(By.desc("Stop live help"))!!; val seen = last(); var n = 0; var all = 0; for (x in v.left + 4 until v.right - 4 step 3) for (y in v.top + 4 until v.bottom - 4 step 3) { all++; if (near(px(seen, x, y), 0x3A4A4F)) n++ }; assertTrue("$where: our own button is painted over: $n of $all", n < all / 10) }
            buttonsWhole("beside a row"); assertFalse("an older server draws no ring", sent.last().contains("clean")); val stop = box(By.desc("Stop live help"))!!
            // The helper's page draws the ring itself, and the phone can give the app's window alone
            Live.windowIs = { app }; Live.ringThere = true; pointAt("Toggle menu", plus); waitFor("the ring, told and not photographed", 12000) { sent.last().contains("\"clean\":true") && sent.last().contains("\"ring\"") && Guides.onRing != null }; Thread.sleep(1200); keep("live-91-without-them"); shot("live-92-their-phone"); b = last()
            val o = JSONObject(sent.last()).getJSONArray("ring"); assertTrue("the ring is where the plus is: $o", Math.abs(o.getDouble(0) * dev.displayWidth - plus.left) < 14 * d && Math.abs(o.getDouble(1) * dev.displayHeight - plus.top) < 14 * d)
            var worst = 0; for (x in stop.left until stop.right step 6) for (y in stop.top until stop.bottom step 6) { val p = px(b, x, y); val q = app.getPixel(x, y); worst = maxOf(worst, Math.abs((p and 255) - (q and 255))) }; assertTrue("our own buttons are still on it: $worst", worst < 90)
            assertTrue("the numbers stay hidden: ${rows.map { ink(b, words(it)) }}", rows.all { r -> ink(b, words(r)) < 12 })
            val on = Rect(rows[1]).apply { intersect(plus) }; assertTrue("the plus is hidden: ${Integer.toHexString(px(b, on.centerX(), on.centerY()))}", near(px(b, on.centerX(), on.centerY()), 0x0B5D2A)); assertTrue("the plain part of the row is hidden", near(px(b, rows[1].left + (120 * d).toInt(), rows[1].bottom - (5 * d).toInt()), 0xFFFFFF))
            // Another page than the window says: ours stay, nothing is put together from two pages
            Live.windowIs = { android.graphics.Bitmap.createBitmap(app.width, app.height, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3355AA.toInt()) } }; chatApp("contact"); waitFor("the contact as it is, with our buttons") { sent.last().contains("Voice call") && !sent.last().contains("clean") }; Thread.sleep(2500); buttonsWhole("beside the call button"); assertFalse(near(px(last(), dev.displayWidth / 2, dev.displayHeight / 2), 0x3355AA))
        } finally { Live.windowIs = null; Live.ringThere = false; Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // 0.14 (the owner's test with a helper, 1 Jan, "What do you think"): the helper tapped Drive's "+" and the ring went to the three dots under it, twice; then Drive's scanner opened, which
    // is a page of Google's own part of the phone, and the helper went on seeing Drive's old menu
    @Test fun aPageOfGoogles() {
        sent.clear(); pics.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en"); val chat = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.packageName
        Server.standIn = { _, body -> body?.optJSONObject("screen")?.let { sent.add(it.toString()); body.optString("pic").takeIf { p -> p.isNotEmpty() }?.let { p -> pics.add(p) } }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        fun lit(y0: Double, y1: Double): Int { val b = last(); var n = 0; var all = 0; for (y in (b.height * y0).toInt() until (b.height * y1).toInt() step 7) for (x in 5 until b.width * 6 / 10 step 7) { all++; if ((b.getPixel(x, y) and 255) > 225) n++ }; return n * 100 / all }
        try {
            Live.start("t15", "k", "https://example.org/live/t15", true); helperThere = true; chatApp("filesdots"); waitFor("the files, with a picture", 15000) { pics.isNotEmpty() && sent.last().contains("Toggle menu") }; Thread.sleep(1500)
            val plus = box(By.desc("Toggle menu"))!!; val w = dev.displayWidth; val h = dev.displayHeight; val items = JSONObject(sent.last()).getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            fun at(o: JSONObject) = Rect((o.getDouble("x") * w).toInt() + 2, (o.getDouble("y") * h).toInt() + 2, ((o.getDouble("x") + o.getDouble("w")) * w).toInt() - 2, ((o.getDouble("y") + o.getDouble("h")) * h).toInt() - 2)
            val under = dev.findObjects(By.descStartsWith("More actions for")).filter { Rect.intersects(it.visibleBounds, plus) }; assertTrue("the test page has dots under the plus", under.size >= 2)
            val on = items.filter { it.optString("k") == "tap" && it.optString("t") != "Toggle menu" && Rect.intersects(at(it), plus) }; assertTrue("nothing else can be tapped where the plus is $plus: $on", on.isEmpty()); assertTrue("the other dots are all there", items.count { it.optString("t").startsWith("More actions") } >= 5)
            // A page of Google's own part, solid: the helper sees it, and the name of the app they came from
            LiveShot.alsoThrough = chat; open(settings); waitFor("the phone's settings", 15000) { sent.last().contains("Network") || sent.last().contains("Battery") }; Thread.sleep(2500); val before = pics.size
            val cam = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); Live.windowIs = { cam.takeScreenshot()?.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }
            chatApp("scanner"); waitFor("the scanner itself", 15000) { pics.size > before && sent.last().contains("Auto capture") }; Thread.sleep(2500); keep("live-a1-the-scanner"); assertTrue("its own white page, not the one before: ${lit(.3, .75)}", lit(.3, .75) > 80); assertTrue("a name people know. $chat is one of these: ${LiveShot.seeThrough(chat)}. ${sent.takeLast(8).map { JSONObject(it).optString("app") + " " + it.contains("Auto capture") }}", JSONObject(sent.last()).optString("app") == "Settings")
            // Older phones cannot give the window alone: what can be read of it, and never the old page behind it
            Live.windowIs = null; open(settings); waitFor("settings again", 15000) { sent.last().contains("Network") || sent.last().contains("Battery") }; Thread.sleep(2500); val n = pics.size; chatApp("scanner"); waitFor("what can be read of it", 15000) { pics.size > n && sent.last().contains("Auto capture") }; Thread.sleep(2500); keep("live-a2-older-phone")
            // Next to nothing can be read of it: the helper is told, and sees no old page
            open(settings); waitFor("settings", 15000) { sent.last().contains("Network") || sent.last().contains("Battery") }; Thread.sleep(2500); chatApp("poor"); waitFor("the helper is told that it cannot be shown", 20000) { sent.last().contains("\"blind\":true") && !sent.last().contains("items") }
            open(settings); waitFor("and sees the next page again", 15000) { sent.last().contains("Network") || sent.last().contains("Battery") }
        } finally { LiveShot.alsoThrough = null; Live.windowIs = null; Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // 0.13 (the owner's picture, 1 Jan: "Read the comment on the card"): it said that Updates is not on this screen, and the ring was on Updates
    @Test fun aButtonFoundLater() {
        sent.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        Server.standIn = { _, body -> body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        try {
            Live.start("t14", "k", "https://example.org/live/t14"); helperThere = true; chatApp("badge"); waitFor("the page is sent") { sent.lastOrNull()?.contains("Communities") == true }
            val items = JSONObject(sent.last()).getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.filter { it.optString("t").startsWith("Updates") }
            assertEquals("one button for the helper, with the name people see: $items", listOf("Updates"), items.map { it.optString("t") }); val tab = box(By.desc("Updates, New notification"))!!; val word = box(By.text("Updates"))!!; assertTrue("the whole button: $items, it is $tab", Math.abs(items[0].getDouble("h") * dev.displayHeight - tab.height()) < 3)
            // They opened something else meanwhile: the card says so, and there is no ring
            chatApp("strange"); Thread.sleep(1500); pointAt("Updates", word); waitFor("not here") { Guides.onCard.startsWith("Look for \u201CUpdates\u201D.") }; assertNull(Guides.onRing); shot("live-98-look-for"); Thread.sleep(6500); assertTrue("it waits for them to find it: ${Guides.onCard}", Guides.onCard.startsWith("Look for"))
            // They went back: the ring, and now the card says it too
            chatApp("badge"); waitFor("the ring and the card agree") { Guides.onRing != null && Guides.onCard == "Tap \u201CUpdates\u201D." }; Thread.sleep(900); shot("live-99-found-later"); liveSide("found later")
            val ring = Guides.onRing!!; assertTrue("round the whole button, not only its word $word: $ring, the button is $tab", ring.contains(tab.centerX(), tab.top + 3) && ring.contains(tab.centerX(), tab.centerY()))
            val card = box(By.pkg(ctx.packageName).textStartsWith("Tap \u201CUpdates\u201D"))!!; assertTrue("the card $card is not on the ring or its arrow $ring", card.bottom <= ring.top - 60 || card.top >= ring.bottom)
            // Pointed at while it is here: at once, and never "not on this screen"
            tap(ring); waitFor("gone with the tap") { Guides.onRing == null }; Thread.sleep(800); pointAt("Updates", word); waitFor("at once") { Guides.onCard == "Tap \u201CUpdates\u201D." && Guides.onRing != null }
        } finally { Server.standIn = null; Live.stop(); Thread.sleep(1500) }
    }
    private fun tap(r: Rect) = sh("input tap ${r.centerX()} ${r.centerY()}")
    // 0.9 (the owner, 30 Dec: "I tried using independent mobile networks, MTN and Airtel, the response time is taking forever"): each picture is three seconds and more on its way
    @Test fun aWeakNetwork() {
        sent.clear(); pics.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en"); var slow = 3200L
        class Got(val at: Long, val kind: String, val app: String, val wide: Int, val seq: Int, val took: Int)
        val got = java.util.Collections.synchronizedList(ArrayList<Got>())
        Server.standIn = { _, body ->
            val s = body?.optJSONObject("screen"); val p = body?.optString("pic").orEmpty(); val at = System.currentTimeMillis()
            if (s != null) { val wide = if (p.isEmpty()) 0 else android.util.Base64.decode(p, 0).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size).width }
                got.add(Got(at, if (p.isNotEmpty()) "picture" else if (body.optBoolean("coming")) "words" else "other", s.toString(), wide, body.optInt("seq"), body.optInt("took"))); if (p.isNotEmpty()) { pics.add(p); Thread.sleep(slow) } }
            200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString()
        }
        fun list() = got.toList()
        fun since(t: Long, kind: String, word: String) = list().firstOrNull { it.at >= t && it.kind == kind && it.app.contains(word) }
        try {
            Live.start("t13", "k", "https://example.org/live/t13", true); Live.sameThere = true; helperThere = true; chatApp("filesmany"); try { waitFor("the first picture", 25000) { list().any { it.kind == "picture" } } } catch (e: AssertionError) { shot("live-94-no-picture"); throw AssertionError("${e.message}. It sent: ${list().map { "${it.kind} ${it.app.take(80)}" }}", e) }
            assertTrue("nothing is known of the network yet: the words are there at once, then the picture", list().first().kind == "words" && list().first { it.kind == "picture" }.wide == LiveShot.SIZES[LiveShot.FIRST].first)
            Thread.sleep(3500); val t = System.currentTimeMillis(); chatApp("contact"); waitFor("its picture", 20000) { since(t, "picture", "Voice call") != null }; keep("live-95-a-small-picture")
            val w = since(t, "words", "Voice call"); val p = since(t, "picture", "Voice call")!!; assertNotNull("the words of the new page: ${list().map { it.kind }}", w); assertTrue("before its picture", w!!.at < p.at && w.seq < p.seq)
            assertTrue("smaller: ${p.wide}", p.wide <= LiveShot.SIZES[2].first); assertTrue("the server hears how slow it is: ${p.took}", p.took >= 3000); assertFalse("short numbers", Regex("0\\.\\d{6}").containsMatchIn(p.app)); shot("live-96-a-weak-network"); keep("live-97-small")
            // The network is quick again: better pictures, and no words before them
            slow = 0L; for (page in listOf("filesmany", "contact", "filesmany", "contact")) { chatApp(page); Thread.sleep(3000) }
            val t2 = System.currentTimeMillis(); chatApp("filesmany"); waitFor("a better picture", 20000) { since(t2, "picture", "Recording") != null }; assertTrue("as good as before: ${since(t2, "picture", "Recording")!!.wide}", since(t2, "picture", "Recording")!!.wide >= 420); assertTrue("no words before it", since(t2, "words", "Recording") == null)
        } finally { Live.sameThere = false; Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    // v0.183 (the owner, 30 Dec: "just incase a user needs to type something instead of speaking")
    @Test fun typingToTheHelper() {
        sent.clear(); helperThere = true; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en")
        val answers = java.util.Collections.synchronizedList(ArrayList<JSONObject>()); var works = true
        Server.standIn = { path, body ->
            if (path.endsWith("/answer")) { if (works) { answers.add(JSONObject(body.toString())); 200 to "{\"ok\":true}" } else 503 to "{}" }
            else { body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString() }
        }
        val answer = bySpeaking; val field = By.pkg(ctx.packageName).clazz("android.widget.EditText"); val sendIt = By.desc("Send what you typed")
        // Not with "input text": the robot shares our process and holds the list of what is on the screen while it asks our own box what changed, for 5 seconds (see watchForWaits), and keys that wait so long end the run
        fun write(t: String) { dev.findObject(field)!!.text = t; forget(); Thread.sleep(300); val l = CountDownLatch(1); Handler(Looper.getMainLooper()).post { l.countDown() }; l.await(20, TimeUnit.SECONDS); Thread.sleep(1200); assertEquals(t, dev.findObject(field)?.text); forget() }
        fun typedNow() = answers.mapNotNull { it.optString("say").ifEmpty { null } }
        try { for (look in listOf("light", "dark")) {
            Profile.set(ctx, "theme", look); answers.clear()
            Live.start("t8$look", "k", "https://example.org/live/t8"); chatApp("contact"); waitFor("the contact is sent", 20000) { sent.lastOrNull()?.contains("Voice call") == true }
            click(answer, 9000); assertTrue("the panel", waitHas(field, 6000)); Thread.sleep(900); shot("type-1-panel-$look"); assertNotNull("the voice note is the first choice", box(By.desc("Tap and speak"))); for (w in LiveVoice.QUICK) assertNotNull(w, box(By.text(w)))
            // While they type there is only the box and Send, above the keyboard
            click(field); Thread.sleep(1500); write("I see two blue buttons"); Thread.sleep(1200); shot("type-2-typing-$look")
            val b = box(field)!!; val go = box(sendIt)!!; val keys = dev.displayHeight - sh("dumpsys window InputMethod").let { Regex("(?:mFrame|frame)=\\[\\d+,(\\d+)\\]").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
            assertTrue("whole: $b $go", b.height() >= 50 && go.height() >= 50 && b.right <= go.left && b.bottom <= dev.displayHeight && keys >= 0); assertFalse("the big button takes the room", has(By.desc("Tap and speak")))
            click(sendIt); waitFor("it goes") { typedNow().contains("I see two blue buttons") }; shot("type-3-sent-$look"); waitFor("the panel goes", 5000) { !has(field) }
            // TapThere 0.3: Type at the side. One tap: the box is ready and the keyboard is open, with no microphone on the way
            click(byTyping, 9000); assertTrue("the panel", waitHas(field, 6000)); waitFor("the keyboard opens by itself", 6000) { sh("dumpsys input_method").contains("mInputShown=true") }; Thread.sleep(900); shot("type-6-type-at-once-$look")
            assertTrue("the box is ready", dev.findObject(field)!!.isFocused); forget(); assertFalse("the microphone is in the way", has(By.desc("Tap and speak"))); assertNotNull(box(By.text(LiveVoice.TYPING)))
            write("Where is it now"); click(sendIt); waitFor("it goes") { typedNow().contains("Where is it now") }; waitFor("the panel goes", 5000) { !has(field) }
            if (look == "dark") continue
            // A code stays here; the words stay in the box
            click(answer, 9000); click(field); Thread.sleep(1200); write("my pin is 4826"); Thread.sleep(800); click(sendIt); assertTrue("it says no", waitHas(By.text(LiveVoice.NO_SECRET), 4000)); Thread.sleep(400); shot("type-4-a-code"); assertFalse("a code was sent", typedNow().any { it.contains("4826") })
            dev.pressBack(); Thread.sleep(900); if (!has(By.desc("Tap and speak"))) { dev.pressBack(); Thread.sleep(900) }; if (has(By.desc("Close"))) click(By.desc("Close")); waitFor("closed") { !has(field) }
            // The network goes away: what they typed is still there, and goes the second time
            works = false; click(answer, 9000); click(field); Thread.sleep(1200); write("Wait please"); Thread.sleep(800); click(sendIt); assertTrue("it says that it did not go", waitHas(By.text(LiveVoice.NOT_SENT), 25000)); shot("type-5-not-sent"); assertTrue("the words are gone", waitHas(By.pkg(ctx.packageName).text("Wait please"), 5000)); works = true; click(sendIt); waitFor("the second time") { typedNow().contains("Wait please") }
            Live.stop(); Thread.sleep(1500)
        } } finally { Server.standIn = null; Live.stop(); Profile.set(ctx, "theme", "auto"); Thread.sleep(2500) }
    }
    // v0.178 (the owner's tablet, 29 Dec, Android 10: "I thought you said photos"): phones older than Android 11 have Android's own screen sharing.
    // The same way in, the phone's own question first, the same checks and the same paint. GitHub's phone is made to take that way.
    @Test fun olderPhonesShowTheScreenToo() {
        sent.clear(); pics.clear(); helperThere = false; point = null; pointNo = 0; Guides.active = null; Guides.setLang(ctx, "en"); Live.stop(); ScreenShare.force = true
        Server.standIn = { path, body ->
            body?.optJSONObject("screen")?.let { sent.add(it.toString()) }; body?.optString("pic")?.takeIf { it.isNotEmpty() }?.let { pics.add(it) }
            if (path == "/live/start") 200 to "{\"id\":\"t6\",\"key\":\"k\",\"url\":\"https://example.org/live/t6\"}" else 200 to JSONObject().put("helper", helperThere).put("point", point ?: JSONObject.NULL).toString()
        }
        val startNow = By.text(Pattern.compile("start now", Pattern.CASE_INSENSITIVE)); val cancel = By.text(Pattern.compile("cancel", Pattern.CASE_INSENSITIVE))
        try {
            ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).putLong("update_checked", System.currentTimeMillis()).commit()
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); click(By.desc("Menu"), 9000); click(By.descStartsWith("Get help from someone"), 15000)
            assertTrue("it says that the phone asks", waitHas(By.textContains("Your phone asks you first"), 6000)); Thread.sleep(600); shot("live-47-older-phone")
            // No: nothing is shared, and it says what to do
            click(By.text("Show my screen")); assertTrue("the phone asks", waitHas(startNow, 8000)); shot("live-48-the-phone-asks"); click(cancel)
            assertTrue("it says what to do", waitHas(By.textStartsWith("To show your screen, tap it again"), 6000)); assertTrue("nothing began", Live.id == null && !ScreenShare.on)
            // Yes
            click(By.text("Show my screen")); assertTrue("the phone asks again", waitHas(startNow, 8000)); click(startNow); waitFor("live help is on") { Live.id == "t6" }; waitFor("the screen is shared") { ScreenShare.on }; assertTrue(Live.pictures)
            Thread.sleep(2000); dev.pressBack(); chatApp("contact"); Thread.sleep(3000); assertTrue("a picture before anybody opened the link", pics.isEmpty() && sent.isEmpty())
            helperThere = true; waitFor("a picture of the screen", 15000) { pics.isNotEmpty() }; Thread.sleep(3000); keep("live-49-older-phone-seen"); shot("live-50-older-phone-itself")
            val b = last(); assertEquals(540, b.width); assertTrue("the whole screen: ${b.width} x ${b.height}", Math.abs(b.height / 540.0 - dev.displayHeight / dev.displayWidth.toDouble()) < 0.12)
            val number = box(By.text("+123 45 6789012"))!!; val name = box(By.text("A friend"))!!
            assertTrue("the number is there to read: ink ${ink(b, number)}, the name has ${ink(b, name)}, paint ${paint(b, number)}", ink(b, number) < 20 && ink(b, name) > 50 && paint(b, number) > 0.2)
            behindAMenu("old")
            // Another page: its own picture, not the one before with paint in the wrong places
            val n = pics.size; chatApp("pin"); waitFor("a page that asks for a PIN is private") { sent.last().contains("\"private\":true") }; Thread.sleep(4000); assertEquals("a picture of it", n, pics.size)
            chatApp("chats"); waitFor("the next page") { pics.size > n && sent.last().contains("Friend 1") }; Thread.sleep(1500); keep("live-51-older-phone-next")
            // They stop: the sharing stops too
            click(By.desc("Stop live help")); waitFor("it ends") { Live.id == null }; waitFor("nothing is shared any more") { !ScreenShare.on }; assertFalse(Live.pictures)
        } finally { ScreenShare.force = false; Server.standIn = null; Live.stop(); Thread.sleep(2500) }
    }
    @Test fun liveHelpStarts() {
        var works = false; Server.standIn = { path, _ -> if (path == "/live/start") { if (works) 200 to "{\"id\":\"t2\",\"key\":\"k\",\"url\":\"https://example.org/live/t2\"}" else 503 to "{\"detail\":\"Please try again in a minute.\"}" } else 200 to "{\"helper\":false,\"point\":null}" }
        try { for (look in listOf("light", "dark")) {
            Live.stop(); works = false; Profile.set(ctx, "theme", look); ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).putLong("update_checked", System.currentTimeMillis()).commit()
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); click(By.desc("Menu"), 9000)
            click(By.descStartsWith("Get help from someone"), 15000); assertTrue("the panel", waitHas(By.text("Show my screen"), 5000)); Thread.sleep(800); shot("live-start-$look")   // v0.177: two ways, asked each time (it was "Make the link")
            if (look == "dark") continue
            click(By.text("Show my screen")); assertTrue("it can be tried again", waitHas(By.text("Try again"), 6000)); shot("live-start-failed"); works = true; click(By.text("Try again"))
            waitFor("live help is on") { Live.id == "t2" }; assertTrue("they chose to show it", Live.pictures); Thread.sleep(2500); shot("live-share"); assertFalse("the buttons lie over the people to send it to", has(By.desc("Stop live help"))); dev.pressBack(); Thread.sleep(900)
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); click(By.desc("Menu"), 9000)
            click(By.descStartsWith("Get help from someone"), 15000); assertTrue("it is on", waitHas(By.text("Send the link again"), 5000)); assertTrue("the way back to the words", waitHas(By.text("Show only the words"), 3000)); Thread.sleep(700); shot("live-is-on"); assertFalse("the buttons lie over the panel", has(By.desc("Stop live help")))
            click(By.text("Stop live help")); waitFor("it stops") { Live.id == null }; assertFalse("it is asked again the next time", Live.pictures)
            click(By.desc("Menu"), 9000); click(By.descStartsWith("Get help from someone"), 15000); click(By.text("Show only the words"), 5000); waitFor("on again") { Live.id == "t2" }; assertFalse(Live.pictures); Live.stop(); dev.pressBack(); Thread.sleep(900)
        } } finally { Server.standIn = null; Live.stop(); Profile.set(ctx, "theme", "auto") }
    }
}
