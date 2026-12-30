package zm.screenguide

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Opens ScreenGuide's own screens on a small phone (720 x 1600, like many Tecno, Infinix and itel phones) and checks that
// the buttons people need are really on the screen. Seen 2 Nov: the pop-up's Allow button was below the bottom of the
// screen. Pictures of each screen are kept (GitHub: the "screens" download of this check).
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val dev = UiDevice.getInstance(ins)
    private val ctx = ins.targetContext

    private fun shot(name: String) {
        dev.waitForIdle()
        dev.executeShellCommand("mkdir -p /data/local/tmp/screens")
        dev.executeShellCommand("screencap -p /data/local/tmp/screens/$name.png")
    }

    // The button is on the screen, whole: not cut off at the bottom or hidden under the navigation bar.
    private fun whole(sel: BySelector, what: String) {
        // The page can be drawn again between finding it and measuring it (StaleObjectException): then it is found again
        var b: android.graphics.Rect? = null
        for (i in 1..5) {
            val o = dev.wait(Until.findObject(sel), 10000) ?: break
            try { b = o.visibleBounds; break } catch (e: androidx.test.uiautomator.StaleObjectException) { Thread.sleep(300) }
        }
        assertTrue("$what is not on the screen", b != null)
        b!!
        val minH = (40 * ctx.resources.displayMetrics.density).toInt()
        assertTrue("$what is cut off: $b on a screen ${dev.displayWidth} x ${dev.displayHeight}", b.height() >= minH && b.bottom <= dev.displayHeight)
    }

    private fun problems(n: Int): JSONArray = JSONArray().apply {
        for (i in 0 until n) put(JSONObject().put("id", "p$i").put("kind", if (i == n - 1) "idea" else if (i == n - 2) "change" else "problem")
            .put("title", "Could not point on step ${i + 3}")
            .put("what", "ScreenGuide told them to tap something on step ${i + 3} but could not show where. On the upload screen, the guide " +
                "only gave words and did not point at a button, so the person was left unsure what to press next.")
            .put("fix", "Make the guide point at the Upload button on the upload screen, or give a clear next action instead of only telling the person to wait."))
    }

    private fun popup(n: Int) {
        ctx.startActivity(Intent(ctx, WatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra("fresh", true).putExtra("problems", problems(n).toString()).putExtra("saved", ""))
    }

    @After fun normalText() { dev.executeShellCommand("settings put system font_scale 1.0") }

    @Test fun popupButtonsShowWithAShortList() {
        popup(2)
        whole(By.text("Allow"), "Allow"); whole(By.textStartsWith("Don"), "Don't allow")
        shot("popup-2-items")
        // 3 Nov: a stray tap sent 3 items. Allow waits a moment, and then works (it must not stay off)
        Thread.sleep(Watch.ARM_MS + 1500)
        assertTrue("Allow never became usable", dev.findObject(By.text("Allow"))?.isEnabled == true)
    }

    @Test fun popupButtonsShowWithALongList() {
        popup(9)
        whole(By.text("Allow"), "Allow"); whole(By.textStartsWith("Don"), "Don't allow")
        shot("popup-9-items")
    }

    @Test fun popupButtonsShowWithBigText() {
        dev.executeShellCommand("settings put system font_scale 1.3")
        popup(9)
        whole(By.text("Allow"), "Allow (big text)"); whole(By.textStartsWith("Don"), "Don't allow (big text)")
        shot("popup-9-items-big-text")
    }

    @Test fun testAnAppScreen() {
        ctx.startActivity(Intent(ctx, TestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        whole(By.text("ScreenGuide (this app)"), "The first app in the list")
        shot("test-an-app")
    }

    // v0.152: "My progress", as someone who has used ScreenGuide for a while, light and dark, and with big text
    private fun progress(theme: String, name: String, skillsDone: Int, scroll: Boolean = false) {
        Guides.load(ctx)
        ctx.getSharedPreferences("skills", 0).edit().clear().apply { Skills.tasks().take(skillsDone).forEachIndexed { i, g -> putInt("done_${g.id}", 1); if (i < 4) putBoolean("alone_${g.id}", true) } }.commit()
        ctx.getSharedPreferences("stats", 0).edit().putInt("finished", if (skillsDone > 0) 38 else 0).putInt("questions", if (skillsDone > 0) 52 else 0).commit()
        val tz = java.util.TimeZone.getDefault(); val now = System.currentTimeMillis()
        ctx.getSharedPreferences("progress", 0).edit().clear().apply { if (skillsDone > 0) listOf(2, 1, 0, 2, 3, 0, 1).forEachIndexed { i, n -> if (n > 0) putInt(Progress.key(now - i * 86400000L, tz), n) } }.commit()
        Profile.set(ctx, "theme", theme)
        ctx.startActivity(Intent(ctx, ProgressActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertTrue("My progress did not open", dev.wait(Until.hasObject(By.text("My progress")), 10000))
        whole(By.desc("Back"), "Back"); shot(name)
        if (scroll) for (i in 2..3) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 2 / 10, 40); Thread.sleep(700); shot("$name-$i") }
        Profile.set(ctx, "theme", "auto")
    }
    @Test fun progressLight() { progress("light", "progress-light", 11, scroll = true); }
    @Test fun progressDark() = progress("dark", "progress-dark", 11, scroll = true)
    @Test fun progressEmpty() { progress("light", "progress-empty", 0); whole(By.text("Show me"), "Show me") }
    @Test fun progressBigText() { dev.executeShellCommand("settings put system font_scale 1.3"); progress("light", "progress-big-text", 11, scroll = true) }

    // v0.153: home and chat in the new look, as on a phone that has ScreenGuide switched on
    private fun page(name: String, theme: String, chat: Boolean, scroll: Boolean = false, done: Int = 11, more: List<Conv> = emptyList(), then: () -> Unit = {}) {
        Guides.load(ctx)
        ctx.getSharedPreferences("skills", 0).edit().clear().apply { Skills.tasks().take(done).forEach { putInt("done_${it.id}", 1) } }.commit()
        ctx.getSharedPreferences("lessons", 0).edit().clear().commit()
        ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).putBoolean("shot_ok", true).putLong("update_checked", System.currentTimeMillis()).commit()
        Profile.set(ctx, "theme", theme); Profile.set(ctx, "chat_bg", "default"); Profile.set(ctx, "name", "Chimwemwe")   // an invented name, for the greeting
        dev.executeShellCommand("settings put secure enabled_accessibility_services zm.screenguide/zm.screenguide.GuideService")
        val conv = Conv(7L, "Upload a video", arrayListOf(Msg(true, "How do I upload a video on YouTube?"),
            Msg(false, "You can do this from the YouTube app. I\u2019ll show you each tap on your own screen.", "Upload a video on YouTube", false,
                listOf("Open YouTube", "Tap Create", "Pick your video", "Tap Next, then Upload"))))
        ctx.getSharedPreferences("chats", 0).edit().putString("all", ChatStore.write(more + conv)).commit()
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK).apply { if (chat) putExtra(Notify.EXTRA_CHAT, 7L) })
        try {
            whole(By.desc("Speak your question"), "Speak"); whole(By.desc("Menu"), "Menu")
            if (chat) whole(By.desc("Show me on my screen"), "Show me on my screen") else if (done >= Skills.tasks().size) whole(By.text("OK"), "OK")
            else whole(By.desc("Skip these lessons"), "Skip these lessons")   // v0.158: finished lessons are not on this page any more
            Thread.sleep(800); shot(name)
            if (scroll) { val (a, b) = if (chat) 3 to 6 else 6 to 2; dev.swipe(dev.displayWidth / 2, dev.displayHeight * a / 10, dev.displayWidth / 2, dev.displayHeight * b / 10, 40); Thread.sleep(700); shot("$name-2") }
            then()
        } finally {
            dev.executeShellCommand("settings delete secure enabled_accessibility_services"); Profile.set(ctx, "theme", "auto"); Profile.set(ctx, "name", "")
        }
    }
    @Test fun newHomeLight() = page("new-home-light", "light", false, scroll = true)
    // 360 dp wide, as the owner's Infinix and most phones (the emulator's own screen is 320 dp, and 640 dots is its most)
    private fun usualPhone(f: () -> Unit) {
        dev.executeShellCommand("wm size 640x1280"); dev.executeShellCommand("wm density 284"); Thread.sleep(2500)
        try { f() } finally { dev.executeShellCommand("wm size reset"); dev.executeShellCommand("wm density reset"); Thread.sleep(2500) }
    }
    @Test fun usualPhoneScreens() = usualPhone { page("usual-home", "light", false); page("usual-chat", "light", true); page("usual-home-dark", "dark", false) }
    // v0.156: the owner's phone has slightly larger words: the greeting on one line, and a suggestion's whole name
    @Test fun usualPhoneLargerWords() = usualPhone {
        dev.executeShellCommand("settings put system font_scale 1.15"); Thread.sleep(1500)
        try {
            page("larger-home", "light", false) {
                dev.findObject(By.clazz("android.widget.EditText")).text = "turn on hotspot"
                assertTrue("no suggestion", dev.wait(Until.hasObject(By.descStartsWith("Start: Turn on Hotspot")), 5000))
                Thread.sleep(500); shot("larger-suggestion")
            }
        } finally { dev.executeShellCommand("settings put system font_scale 1.0") }
    }
    @Test fun finishedBigText() = usualPhone {
        dev.executeShellCommand("settings put system font_scale 1.15"); Thread.sleep(1500)
        try { page("lessons-all-larger", "light", false, done = 99) } finally { dev.executeShellCommand("settings put system font_scale 1.0") }
    }
    // v0.160: the new guide card, side buttons and ring, over a light app and a dark one, in every state
    private fun stage(dark: Boolean, draw: (android.widget.FrameLayout, Float) -> Unit, name: String) {
        val act = InstrumentationRegistry.getInstrumentation().startActivitySync(Intent(ctx, ProgressActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val d = act.resources.displayMetrics.density; val ink = if (dark) 0xFFF1F1F1.toInt() else 0xFF202124.toInt()
            val page = android.widget.FrameLayout(act).apply { setBackgroundColor(if (dark) 0xFF0F0F0F.toInt() else 0xFFFFFFFF.toInt()) }
            listOf("SIM and network", "Wi-Fi", "Bluetooth", "Data usage", "Sound", "Battery", "Storage", "Display").forEachIndexed { i, t ->
                page.addView(android.widget.TextView(act).apply { text = t; textSize = 17f; setTextColor(ink); setPadding((24 * d).toInt(), 0, 0, 0); gravity = android.view.Gravity.CENTER_VERTICAL },
                    android.widget.FrameLayout.LayoutParams(-1, (58 * d).toInt()).apply { topMargin = ((236 + 58 * i) * d).toInt() })
            }
            draw(page, d); act.setContentView(page)
        }
        Thread.sleep(900); shot(name)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { act.finish() }; Thread.sleep(300)
    }
    private fun card(p: android.widget.FrameLayout, d: Float, text: String, step: String?, nav: Pair<Boolean, Boolean>?, y: Int = 76, waiting: Boolean = false, size: Float = 20f) {
        val c = p.context; val box = android.widget.LinearLayout(c)
        GuideLook.Card(box, GuideLook.arrow(c, "back", "Back a step") {}, GuideLook.arrow(c, "next", "Skip this step") {}).fill(text, step, nav, 5, size, waiting, false)
        p.addView(box, android.widget.FrameLayout.LayoutParams(Wide.card(c.resources.displayMetrics.widthPixels, d), -2, android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL).apply { topMargin = (y * d).toInt() })
    }
    private fun ring(p: android.widget.FrameLayout, d: Float, l: Int, t: Int, r: Int, b: Int, below: Boolean) {
        val w = ((r - l) * d).toInt() + 52; val h = ((b - t) * d).toInt() + 52 + GuideLook.ARROW.toInt()
        p.addView(RingView(p.context).apply { arrowBelow = below }, android.widget.FrameLayout.LayoutParams(w, h).apply {
            leftMargin = (l * d).toInt() - 26; topMargin = (t * d).toInt() - 26 - (if (below) 0 else GuideLook.ARROW.toInt()) })
    }
    private fun side(p: android.widget.FrameLayout, d: Float, y: Int, lit: Boolean = false) {
        val c = p.context
        val col = android.widget.LinearLayout(c)
        GuideLook.side(col)
        col.addView(GuideLook.sideButton(c, "refresh", "Repeat", "Repeat", GuideLook.INK) {})
        col.addView(GuideLook.sideButton(c, "help", "Help", "Help", GuideLook.GREEN) {}.apply { if (lit) background = android.graphics.drawable.GradientDrawable().apply { setColor(GuideLook.LIT); cornerRadius = 24 * d } })
        col.addView(GuideLook.sideButton(c, "edit", "Change", "Change", GuideLook.INK) {})
        col.addView(GuideLook.sideButton(c, "close", "Stop", "Stop", GuideLook.RUST) {})
        p.addView(col, android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.END).apply { topMargin = (y * d).toInt(); rightMargin = (6 * d).toInt() })
    }
    @Test fun guideLook() = usualPhone {
        stage(false, { p, d -> ring(p, d, 8, 296, 352, 350, true); side(p, d, 440); card(p, d, "Tap \u201CWi-Fi\u201D.", "Step 2 of 5", true to true) }, "guide-step")
        stage(true, { p, d -> ring(p, d, 14, 640, 346, 682, false); side(p, d, 330, lit = true); card(p, d, "Tap \u201CUpload Short\u201D to put your video on YouTube.", "Almost there", true to true) }, "guide-dark")
        stage(true, { p, d -> side(p, d, 330); card(p, d, "Looking\u2026", null, null, waiting = true) }, "guide-looking")
        stage(false, { p, d -> side(p, d, 330); card(p, d, "Tap the video you want, or tap + if it is not here.", "Step 3 of 5", true to true, size = 24f) }, "guide-large")
        stage(true, { p, d -> card(p, d, "\u2714 Your video is uploading. Keep your internet on until it is finished.", null, null, y = 440) }, "guide-done")
        stage(false, { p, d -> ring(p, d, 150, 560, 210, 620, true); card(p, d, "Tap \u201CYouTube\u201D.", "Step 1", null) }, "guide-first")
    }
    // v0.158: the lessons are a tutorial: Skip (one or all), "All 13 lessons done" once, then only the question and ideas
    @Test fun usualPhoneLessons() = usualPhone {
        page("lessons-some", "light", false, done = 3) {
            dev.findObject(By.desc("Skip these lessons")).click()
            assertTrue("no choices", dev.wait(Until.hasObject(By.text("Skip all the lessons")), 5000)); Thread.sleep(600); shot("lessons-skip")
            dev.findObject(By.text("I already know this one")).click(); Thread.sleep(1200)
            assertEquals(4, Skills.learned(ctx)); assertTrue(dev.hasObject(By.desc("Skip these lessons")))
            dev.findObject(By.desc("Skip these lessons")).click(); dev.wait(Until.hasObject(By.text("Skip all the lessons")), 5000)
            dev.findObject(By.text("Skip all the lessons")).click(); Thread.sleep(1500)
            assertFalse("still there", dev.hasObject(By.desc("Skip these lessons"))); assertTrue(Lessons.skipped(ctx)); shot("lessons-skipped")
        }
        page("lessons-all", "light", false, done = 99) {
            dev.findObject(By.text("OK")).click(); Thread.sleep(1200)
            assertFalse("still there", dev.hasObject(By.textContains("lessons done")))
            assertTrue("ideas", dev.findObjects(By.textStartsWith("How do I ")).size >= 3); shot("lessons-finished")
        }
    }
    // v0.172 (the owner, 28 Dec, a picture of this page): the language is in Settings, the search is under Explore, and the ideas have an X, "so that
    // the landing page is clean for expert users"
    private fun again() { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); whole(By.desc("Menu"), "Menu"); Thread.sleep(1200) }
    private fun clean(name: String, theme: String) = page(name, theme, false, done = 99) {
        dev.findObject(By.text("OK")).click(); Thread.sleep(1200); whole(By.text("Try asking"), "Try asking"); val x = By.desc("Clear these ideas"); whole(x, "The X"); shot("$name-ideas")
        dev.findObject(x).visibleBounds.let { assertTrue("too small to tap: $it", it.width() >= 44 && it.height() >= 44) }
        dev.findObject(x).click(); Thread.sleep(1200); shot("$name-toast"); assertFalse(dev.hasObject(By.text("Try asking"))); again(); shot("$name-clean")
        for (off in listOf(By.text("Try asking"), By.desc("Search all tasks"), By.desc("Language"), By.textStartsWith("How do I "))) assertFalse("$off came back", dev.hasObject(off)); whole(By.text("What do you need help with?"), "The question")
        // on again, and the language, in Settings and permissions
        dev.findObject(By.desc("Menu")).click(); val set = By.descStartsWith("Settings and permissions")
        for (k in 1..3) if (!dev.hasObject(set)) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 30); Thread.sleep(700) }
        whole(set, "Settings and permissions"); dev.findObject(set).click(); whole(By.descStartsWith("Language"), "Language"); Thread.sleep(700); shot("$name-settings")
        dev.findObject(By.descStartsWith("Language")).click(); assertTrue("the languages", dev.wait(Until.hasObject(By.textStartsWith("Chinyanja")), 5000)); Thread.sleep(600); shot("$name-language"); dev.pressBack(); Thread.sleep(900)
        again(); dev.findObject(By.desc("Menu")).click()
        for (k in 1..3) if (!dev.hasObject(set)) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 30); Thread.sleep(700) }
        whole(set, "Settings and permissions"); dev.findObject(set).click(); val ideas = By.descStartsWith("Ideas on the first page"); whole(ideas, "Ideas"); Thread.sleep(600); dev.findObject(ideas).click(); Thread.sleep(1200)
        assertFalse("on again", Lessons.ideasOff(ctx)); again(); whole(By.text("Try asking"), "Try asking, again")
        // the very first visit: the language button is there for who cannot read an English menu
        ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", false).commit(); again(); assertTrue("the first visit has no language button", dev.hasObject(By.desc("Language"))); shot("$name-first-visit")
    }
    @Test fun usualPhoneCleanPage() = usualPhone { clean("clean", "light"); clean("clean-dark", "dark") }
    @Test fun smallPhoneCleanPageBigText() { dev.executeShellCommand("settings put system font_scale 1.3"); page("clean-small", "light", false, done = 3) { for (k in 1..5) if (dev.findObject(By.desc("Clear these ideas"))?.let { it.visibleBounds.bottom < dev.displayHeight * 0.7 } != true) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 6 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 30); Thread.sleep(600) }; whole(By.desc("Clear these ideas"), "The X"); shot("clean-small-ideas") } }
    // v0.174 (the owner's test, 28 Dec: "How do I steal a person photos" in Incognito got "The helper isn't available", with the question out of sight)
    private fun typed(text: String) {
        val box = By.clazz("android.widget.EditText"); assertTrue("the box", dev.wait(Until.hasObject(box), 6000)); dev.findObject(box).text = text; Thread.sleep(900)
        whole(By.desc("Send"), "Send"); dev.findObject(By.desc("Send")).click(); Thread.sleep(1500)
    }
    // Words, not a button: all of the line is between the top bar and the typing box
    private fun there(sel: BySelector, what: String) {
        assertTrue("$what is not on the screen", dev.wait(Until.hasObject(sel), 10000)); Thread.sleep(500)
        val b = dev.findObject(sel).visibleBounds; val top = dev.findObject(By.desc("Menu")).visibleBounds.bottom
        assertTrue("$what is cut off: $b, the top bar ends at $top", b.top >= top && b.bottom <= dev.displayHeight && b.height() >= 20)
    }
    private fun careful(name: String, theme: String) {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>()); var answer: Pair<Int, String> = 503 to "{\"detail\":\"Sorry, the helper is busy. Please try again.\"}"
        Server.standIn = { path, body -> if (path == "/ask") { asked.add(body?.optString("question") ?: ""); answer } else { if (path == "/feedback") asked.add("FEEDBACK"); 200 to "{}" } }
        val sg = ctx.getSharedPreferences("sg", 0); val line = By.text("Never type your PIN or passwords here."); val sorry = By.text("Sorry, I can\u2019t help you with that.")
        try {
            page(name, theme, false, done = 99) {
                dev.findObject(By.text("OK")).click(); Thread.sleep(1200); assertFalse("the small line is for new people", dev.hasObject(line)); shot("$name-no-line")
                val bad = "How do I steal a person photos"; typed(bad); there(sorry, "Sorry"); there(By.text(bad), "the question"); shot("$name-no")
                assertTrue("nothing is sent: $asked", asked.isEmpty()); for (off in listOf(By.desc("Ask again"), By.desc("Try again"), By.text("These work without internet"))) assertFalse("$off", dev.hasObject(off))
                // a PIN: seen before it is sent, and taken out
                typed("My mobile money PIN is 1234, why does it not work?"); assertTrue("the PIN was not seen", dev.wait(Until.hasObject(By.text("This looks like a PIN or password")), 5000)); Thread.sleep(500); shot("$name-pin")
                dev.findObject(By.text(java.util.regex.Pattern.compile("take it out", java.util.regex.Pattern.CASE_INSENSITIVE))).click(); Thread.sleep(1200)
                assertEquals("My mobile money PIN, why does it not work?", dev.findObject(By.clazz("android.widget.EditText")).text); shot("$name-pin-out"); assertTrue("$asked", asked.none { it.contains("1234") })
                // an ordinary question while the AI is off: true words, and the question stays in sight
                val q = "Write a short poem about the rain"; typed(q); there(By.text("I can\u2019t answer typed questions right now."), "the reply"); there(By.text(q), "the question"); shot("$name-off"); assertEquals(listOf(q), asked.toList())
                // Incognito: an answer has no thumbs, and nothing goes to /feedback
                dev.findObject(By.desc("Chats")).click(); whole(By.desc("Incognito chat"), "Incognito"); Thread.sleep(600); dev.findObject(By.desc("Incognito chat")).click();   // v0.176: there only
                assertTrue("Nothing is saved", dev.wait(Until.hasObject(By.text("Nothing is saved")), 6000))
                typed(bad); there(sorry, "Sorry, in Incognito"); shot("$name-incognito-no"); assertEquals("nothing is sent", 1, asked.size)
                answer = 200 to "{\"answer\":\"Rain falls softly on the maize.\",\"kind\":\"answer\",\"goal\":\"\",\"plan\":[],\"left\":5}"
                typed(q); there(By.text("Rain falls softly on the maize."), "the answer"); shot("$name-incognito"); for (off in listOf("Good answer", "Bad answer")) assertFalse(off, dev.hasObject(By.desc(off)))
                assertFalse("kept on the phone", (ctx.getSharedPreferences("chats", 0).getString("all", "") ?: "").contains("maize"))
                // opened anew: not Incognito, and it says so
                again(); assertFalse(dev.hasObject(By.text("Nothing is saved"))); assertFalse("Incognito stayed on inside", Guides.incognito)
                typed(q); there(By.text("Rain falls softly on the maize."), "the answer"); whole(By.desc("Good answer"), "thumbs in an ordinary chat"); shot("$name-ordinary")
            }
            // someone new still has the small line
            page("$name-new", theme, false, done = 99) { sg.edit().putBoolean("intro_done", false).commit(); again(); there(line, "the small line, on the first visit"); shot("$name-first"); dev.pressHome(); Thread.sleep(1500); again(); assertFalse("the second visit has it too", dev.hasObject(line)) }
        } finally { Server.standIn = null; Guides.incognito = false; sg.edit().putBoolean("intro_done", true).commit() }
    }
    @Test fun usualPhoneCareful() = usualPhone { careful("careful", "light") }
    @Test fun usualPhoneCarefulDark() = usualPhone { careful("careful-dark", "dark") }
    // v0.163: Shared tasks: a bin on your own, and one from someone else can be hidden on this phone
    @Test fun usualPhoneSharedTasks() = usualPhone {
        ctx.getSharedPreferences("shared_tasks", 0).edit().clear().commit(); ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).commit()
        val act = ins.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        val show = MainActivity::class.java.getDeclaredMethod("statusSheet", List::class.java, List::class.java).apply { isAccessible = true }
        fun item(id: String, t: String, by: String, mine: Boolean) = Status.Item(id, t, 4, by, "infinix phone", 0, mine, if (mine) 3 else 7, false, if (mine) 12 else -1, if (mine) "" else "com.android.settings")
        ins.runOnMainSync { show.invoke(act, listOf(item("A1", "How to use the past papers app", "Chimwemwe", true)), listOf(item("B2", "Scan a document with Drive", "Mutale", false))) }
        assertTrue("the list did not open", dev.wait(Until.hasObject(By.text("Shared tasks")), 5000)); Thread.sleep(700)
        whole(By.desc("Remove How to use the past papers app"), "The bin"); whole(By.desc("Not interested in Scan a document with Drive"), "The X"); shot("shared-tasks")
        // v0.169: the search box, with the keyboard up: what is found is above it
        dev.findObject(By.clazz("android.widget.EditText")).click(); Thread.sleep(1500); dev.executeShellCommand("input text drive"); Thread.sleep(1200); shot("shared-tasks-search")
        whole(By.descStartsWith("Scan a document with Drive"), "What was found"); assertFalse("only that one", dev.hasObject(By.descStartsWith("Yours: ")))
        dev.findObject(By.clazz("android.widget.EditText")).text = "tractor"; assertTrue(dev.wait(Until.hasObject(By.textStartsWith("No shared task has these words")), 4000))
        dev.findObject(By.desc("Clear the search")).click(); assertTrue("all of them again", dev.wait(Until.hasObject(By.desc("Remove How to use the past papers app")), 4000)); dev.pressBack(); Thread.sleep(900)
        if (!dev.hasObject(By.text("Shared tasks"))) { ins.runOnMainSync { show.invoke(act, listOf(item("A1", "How to use the past papers app", "Chimwemwe", true)), listOf(item("B2", "Scan a document with Drive", "Mutale", false))) }; Thread.sleep(1200) }
        dev.findObject(By.desc("Remove How to use the past papers app")).click()
        assertTrue("it asks first", dev.wait(Until.hasObject(By.textStartsWith("Nobody will see it")), 5000)); Thread.sleep(500); shot("shared-tasks-remove")
        dev.findObject(By.text(java.util.regex.Pattern.compile("(?i)keep"))).click()
    }
    // v0.181 (the owner, 29 Dec: "it needs an x to remove guides I'm not interested in", "the number of views and likes", "thumbnails"): the task's own page
    @Test fun usualPhoneOneSharedTask() = oneShared("auto", "shared")
    @Test fun usualPhoneOneSharedTaskDark() = oneShared("dark", "shared-dark")
    private fun oneShared(theme: String, name: String) = usualPhone {
        ctx.getSharedPreferences("shared_tasks", 0).edit().clear().commit(); ctx.getSharedPreferences("sg", 0).edit().putBoolean("intro_done", true).putBoolean("extras_offered", true).commit(); ctx.getSharedPreferences("profile", 0).edit().putString("theme", theme).commit()
        val sent = java.util.Collections.synchronizedList(ArrayList<String>()); var likes = 7
        Server.standIn = { path, body -> sent.add(path + (body?.optBoolean("on")?.let { " $it" } ?: ""))
            if (path == "/likes/B2QWER") { likes += if (body!!.optBoolean("on")) 1 else -1; 200 to org.json.JSONObject().put("id", "B2QWER").put("likes", likes).put("liked", body.optBoolean("on")).put("app", "com.android.settings").toString() }
            else if (path.startsWith("/status/")) 200 to org.json.JSONObject().put("says", org.json.JSONArray(listOf("Tap \u201CSettings\u201D.", "Tap \u201CDisplay\u201D.", "Tap \u201C\uF138 Font size\u201D.", "Tap \u201CLarge\u201D."))).toString() else 200 to "{}" }
        try {
            val act = ins.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            val show = MainActivity::class.java.getDeclaredMethod("statusSheet", List::class.java, List::class.java).apply { isAccessible = true }
            val his = Status.Item("A1QWER", "How to check exam results", 8, "Chimwemwe", "infinix phone", 6, true, 3, false, 12, "com.android.chrome", 5, 4); val other = Status.Item("B2QWER", "Make the words on your phone bigger", 4, "Mutale", "samsung tablet", 9, false, 7, false, -1, "com.android.settings", 8, 7)
            ins.runOnMainSync { show.invoke(act, listOf(his), listOf(other)) }
            assertTrue("the list did not open", dev.wait(Until.hasObject(By.text("Shared tasks")), 5000)); Thread.sleep(700); shot("$name-list")
            // The page of a task from someone else
            dev.findObject(By.descStartsWith("Make the words on your phone bigger")).click(); assertTrue("its steps", dev.wait(Until.hasObject(By.text("3. Tap \u201CFont size\u201D.")), 6000)); Thread.sleep(600); shot("$name-task")
            whole(By.text("Get it"), "Get it"); whole(By.descStartsWith("Like it"), "The heart"); val t0 = System.currentTimeMillis(); while (System.currentTimeMillis() - t0 < 5000 && "/likes/B2QWER/seen false" !in sent) Thread.sleep(100); assertTrue("it was not counted: $sent", "/likes/B2QWER/seen false" in sent)
            dev.findObject(By.descStartsWith("Like it")).click(); assertTrue(dev.wait(Until.hasObject(By.desc("You like it. Tap to take it back, 8 likes")), 4000)); Thread.sleep(400); shot("$name-liked"); assertTrue("$sent", "/likes/B2QWER true" in sent)
            // Not interested: gone from the list, with the way back
            dev.findObject(By.desc("Back")).click(); assertTrue(dev.wait(Until.hasObject(By.desc("Not interested in Make the words on your phone bigger")), 5000)); Thread.sleep(400)
            dev.findObject(By.desc("Not interested in Make the words on your phone bigger")).click(); assertTrue("Undo", dev.wait(Until.hasObject(By.text("Undo")), 5000)); Thread.sleep(600); shot("$name-removed")
            assertFalse(dev.hasObject(By.desc("Not interested in Make the words on your phone bigger"))); assertTrue(dev.hasObject(By.text("Show the 1 task you removed"))); dev.findObject(By.text("Undo")).click(); assertTrue("back again", dev.wait(Until.hasObject(By.desc("Not interested in Make the words on your phone bigger")), 5000)); Thread.sleep(600)
            // His own: how many looked, like it and got it
            dev.findObject(By.descStartsWith("Yours: How to check exam results")).click(); assertTrue(dev.wait(Until.hasObject(By.desc("12 Views")), 5000)); Thread.sleep(700); shot("$name-mine"); assertTrue(dev.hasObject(By.desc("3 Likes")) && dev.hasObject(By.desc("6 Got it"))); assertTrue(dev.hasObject(By.text("4 of 5 finished it")))
            // v0.182 (his plan A): one that most cannot finish, and one that opens its website itself
            val weak = Status.Item("A1QWER", "How to check exam results", 8, "Chimwemwe", "infinix phone", 6, true, 3, false, 12, "com.android.chrome", 5, 1, true)
            val site = Status.Item("C3QWER", "Check exam results", 4, "Mutale", "infinix phone", 6, false, 7, false, -1, "com.android.chrome", 5, 4, false, 1 to "https://www.exams-council.org.zm/results")
            dev.pressBack(); Thread.sleep(500); ins.runOnMainSync { show.invoke(act, listOf(weak), listOf(site, other)) }; assertTrue(dev.wait(Until.hasObject(By.descStartsWith("Check exam results")), 5000)); Thread.sleep(700); shot("$name-list-2")
            dev.findObject(By.descStartsWith("Check exam results")).click(); assertTrue("the page it opens", dev.wait(Until.hasObject(By.text("1. Opens exams-council.org.zm by itself.")), 6000)); assertTrue(dev.hasObject(By.text("2. Tap \u201CDisplay\u201D."))); Thread.sleep(600); shot("$name-site"); dev.findObject(By.desc("Back")).click(); Thread.sleep(900)
            dev.findObject(By.descStartsWith("Yours: How to check exam results")).click(); assertTrue(dev.wait(Until.hasObject(By.text(Status.WEAK)), 5000)); Thread.sleep(700); shot("$name-weak"); dev.pressBack(); Thread.sleep(500)
            // His own task, not followed to its end yet: tried first
            Recipes.save(ctx, "Check exam results", listOf(Step(listOf("Settings"), mapOf("en" to "Tap \u201CSettings\u201D."), null, app = Teach.HOME), Step(listOf("Display"), mapOf("en" to "Tap \u201CDisplay\u201D."), null, app = "com.android.settings")), false, Recipes.ME)
            val one = MainActivity::class.java.getDeclaredMethod("taughtOne", Recipes.Kept::class.java).apply { isAccessible = true }; ins.runOnMainSync { one.invoke(act, Recipes.byTitle(ctx, "Check exam results")) }
            assertTrue(dev.wait(Until.hasObject(By.textStartsWith("Post it to Shared tasks")), 5000)); Thread.sleep(700); shot("$name-taught"); dev.findObject(By.textStartsWith("Post it to Shared tasks")).click(); assertTrue("tried first", dev.wait(Until.hasObject(By.textStartsWith("Before others see it")), 5000)); Thread.sleep(600); shot("$name-try-first"); assertFalse(dev.hasObject(By.textStartsWith("Everyone who uses")))
            dev.findObject(By.text(java.util.regex.Pattern.compile("(?i)not now"))).click()
        } finally { Recipes.forget(ctx, "Check exam results"); Server.standIn = null; ctx.getSharedPreferences("shared_tasks", 0).edit().clear().commit(); ctx.getSharedPreferences("profile", 0).edit().remove("theme").commit() }
    }
    // v0.167 (the owner, 26 Dec): the Chats panel and the ⋮ menu on their texture
    private fun invented(): List<Conv> {
        val now = System.currentTimeMillis(); val day = 86400000L
        fun c(ago: Long, t: String, star: Boolean = false) = Conv(now - ago, t, arrayListOf(Msg(true, t), Msg(false, "You can do this from the app. Tap Next, then choose the folder with your certificates.")), star)
        return listOf(c(60000, "How do I make a WhatsApp group for parents?"), c(120000, "How do I scan my certificates and save them as a PDF?", true), c(day, "Help me find my lost phone"),
            c(day + 60000, "Turn on hotspot"), c(3 * day, "My phone storage is full"), c(20 * day, "How do I send a photo?"))
    }
    private fun find(t: String) = dev.wait(Until.findObject(By.text(t)), 5000)
    private fun menus(name: String, theme: String, then: () -> Unit = {}) = page("$name-home", theme, false, more = invented()) {
        dev.findObject(By.desc("Chats")).click()
        whole(By.desc("New chat").clickable(true), "New chat"); whole(By.desc("Incognito chat"), "Incognito")
        for (t in listOf("Learn your phone", "Shared tasks")) assertFalse("$t is in the menu only", dev.hasObject(By.descStartsWith(t)))   // v0.170
        for (off in listOf(By.descContains("your account"), By.text("Your account"), By.text("Sign in"))) assertFalse("$off is in the menu only", dev.hasObject(off))   // v0.175
        Thread.sleep(900); shot("$name-chats")
        dev.swipe(dev.displayWidth / 3, dev.displayHeight * 7 / 10, dev.displayWidth / 3, dev.displayHeight * 2 / 10, 30); Thread.sleep(800); shot("$name-chats-2")
        assertTrue("the older chats are reached", dev.hasObject(By.text("Yesterday")))
        // v0.175: the account's box is gone from the bottom: the last chat ends above the edge of the screen, not under anything
        for (k in 1..2) { dev.swipe(dev.displayWidth / 3, dev.displayHeight * 7 / 10, dev.displayWidth / 3, dev.displayHeight * 2 / 10, 30); Thread.sleep(700) }
        whole(By.desc("How do I send a photo?"), "The last chat"); shot("$name-chats-end")
        for (k in 1..4) if (!dev.hasObject(By.text("Search chats"))) { dev.swipe(dev.displayWidth / 3, dev.displayHeight * 3 / 10, dev.displayWidth / 3, dev.displayHeight * 8 / 10, 30); Thread.sleep(800) }
        find("Search chats")!!.click(); Thread.sleep(700)
        dev.findObject(By.clazz("android.widget.EditText")).text = "whatsapp"; Thread.sleep(700)
        assertTrue("the chat they look for", dev.hasObject(By.text("Make a WhatsApp group for parents"))); assertFalse("only that one", dev.hasObject(By.text("Turn on hotspot"))); shot("$name-search")
        whole(By.desc("Close"), "Close"); dev.findObject(By.desc("Close")).click(); Thread.sleep(900)
        dev.wait(Until.findObject(By.desc("Menu")), 5000).click()
        for (t in listOf("Your account", "Learn your phone", "My progress", "Shared tasks", "Teach a task")) whole(By.descStartsWith(t), t)
        for (t in listOf("New chat", "Incognito")) assertFalse("$t is behind the button on the left only", dev.findObjects(By.descStartsWith(t)).any { it.visibleBounds.top > dev.displayHeight / 5 })   // v0.176
        Thread.sleep(700); shot("$name-menu")
        if (dev.findObject(By.descStartsWith("About ScreenGuide"))?.let { it.visibleBounds.bottom < dev.displayHeight * 0.93 } != true) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 2 / 10, 30); Thread.sleep(800) }
        whole(By.descStartsWith("About ScreenGuide"), "About ScreenGuide"); shot("$name-menu-2")
        for (k in 1..3) if (!dev.hasObject(By.descStartsWith("Share ScreenGuide"))) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 5 / 10, dev.displayWidth / 2, dev.displayHeight * 7 / 10, 30); Thread.sleep(700) }
        whole(By.descStartsWith("Share ScreenGuide"), "Share ScreenGuide")   // v0.176
        then()
    }
    @Test fun usualPhoneMenus() = usualPhone {
        ctx.getSharedPreferences("profile", 0).edit().putString("menu_look", "glass").putBoolean("buzz", true).commit()
        menus("menus-light", "light") {
            dev.findObject(By.descStartsWith("Customize ScreenGuide")).click(); assertTrue(dev.wait(Until.hasObject(By.desc("Close")), 5000)); Thread.sleep(700); shot("menus-customize")
            dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 2 / 10, 30); Thread.sleep(800)
            whole(By.descStartsWith("Vibrate on each step"), "Vibrate"); dev.findObject(By.descStartsWith("Vibrate on each step")).click(); Thread.sleep(1200)
            whole(By.desc("Vibrate on each step, Off"), "The same place in the list, switched off"); shot("menus-customize-off")
            for (n in listOf("Chitenge print", "Rough paper", "Plain")) { dev.findObject(By.descStartsWith("Menu texture")).click(); Thread.sleep(1200); assertTrue(n, dev.hasObject(By.desc("Menu texture, $n"))); shot("menus-" + n.substringBefore(' ').lowercase()) }
        }
        ctx.getSharedPreferences("profile", 0).edit().putString("menu_look", "glass").putBoolean("buzz", true).commit()
        menus("menus-dark", "dark")
    }
    // v0.168: the new icon, as a phone with round icons and one with square ones cut it, on Android 7, in the notification bar and in one colour
    @Test fun theIcon() = usualPhone {
        val act = ins.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        ins.runOnMainSync {
            val d = act.resources.displayMetrics.density; fun px(v: Int) = (v * d).toInt()
            val col = android.widget.LinearLayout(act).apply { orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(0xFF12151A.toInt()); setPadding(px(16), px(60), px(16), 0) }
            val icon = ctx.packageManager.getApplicationIcon(ctx.packageName) as android.graphics.drawable.AdaptiveIconDrawable
            fun cut(size: Int, radius: Float) = object : android.view.View(act) {
                override fun onDraw(c: android.graphics.Canvas) {
                    val s = width.toFloat(); c.clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, s, s, s * radius, s * radius, android.graphics.Path.Direction.CW) })
                    val o = (s / 4).toInt(); for (l in listOf(icon.background, icon.foreground)) { l.setBounds(-o, -o, width + o, height + o); l.draw(c) }
                }
            }.apply { layoutParams = android.widget.LinearLayout.LayoutParams(px(size), px(size)).apply { rightMargin = px(18) } }
            fun row(vararg v: android.view.View) = col.addView(android.widget.LinearLayout(act).apply { v.forEach { addView(it) }; setPadding(0, 0, 0, px(24)) })
            fun pic(id: String, size: Int, back: Int = 0) = android.widget.ImageView(act).apply { setImageDrawable(ctx.getDrawable(ctx.resources.getIdentifier(id, "drawable", ctx.packageName))); setBackgroundColor(back)
                layoutParams = android.widget.LinearLayout.LayoutParams(px(size), px(size)).apply { rightMargin = px(18) } }
            row(cut(150, 0.22f), cut(150, 0.5f)); row(cut(48, 0.22f), cut(48, 0.5f), cut(36, 0.22f), cut(36, 0.5f))
            row(pic("ic_launcher_mono", 108, 0xFF2D4386.toInt()), pic("ic_notify", 72), pic("ic_notify", 24))
            act.setContentView(col)
        }
        Thread.sleep(900); shot("icon")
        assertTrue("the themed icon is packed in the app", ctx.resources.getIdentifier("ic_launcher_mono", "drawable", ctx.packageName) != 0)
    }
    @Test fun usualPhoneMenusLargerWords() = usualPhone {
        dev.executeShellCommand("settings put system font_scale 1.15"); Thread.sleep(1500)
        try { menus("menus-larger", "light") } finally { dev.executeShellCommand("settings put system font_scale 1.0") }
    }
    @Test fun smallPhoneMenusBigText() { dev.executeShellCommand("settings put system font_scale 1.3"); menus("menus-small-big", "light") }

    // v0.162: the menu's Learn your phone: only what is left; finished lessons behind one row; no torch
    private fun learnPage(name: String, done: Int, then: () -> Unit) = page("$name-home", "light", false, done = done) {
        dev.findObject(By.desc("Menu")).click()
        val row = dev.wait(Until.findObject(By.textContains("Learn your phone")), 5000); Thread.sleep(600)
        (dev.findObjects(By.text("Learn your phone")).lastOrNull() ?: row).click()
        assertTrue("the page did not open", dev.wait(Until.hasObject(By.desc("Close")), 5000)); Thread.sleep(900); shot(name)
        assertFalse("the torch is not a lesson", dev.hasObject(By.textContains("torch")))
        then()
    }
    @Test fun usualPhoneLearnPage() = usualPhone {
        learnPage("learn-some", 5) {   // under Explore and the ones still to learn
            for (i in 1..9) if (!dev.hasObject(By.desc("4 finished lessons"))) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 3 / 10, 40); Thread.sleep(700) }
            whole(By.desc("4 finished lessons"), "The finished lessons"); shot("learn-some-2")
        }
        learnPage("learn-all", 99) {
            for (i in 1..5) if (dev.findObject(By.descContains("finished lessons"))?.let { it.visibleBounds.bottom < dev.displayHeight * 0.8 } != true) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 7 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 40); Thread.sleep(700) }
            assertTrue(dev.hasObject(By.textStartsWith("Well done! You have learned all"))); assertFalse(dev.hasObject(By.textStartsWith("\u2714 Learned")))
            dev.findObject(By.descContains("finished lessons")).click(); Thread.sleep(800)
            dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 5 / 10, 40); Thread.sleep(700); shot("learn-all-open")   // v0.170: they open under the row, which is lower on the page now
            assertTrue("they open", dev.hasObject(By.textStartsWith("\u2714 Learned")))
            dev.findObject(By.descContains("finished lessons")).click(); Thread.sleep(600); assertFalse("and close", dev.hasObject(By.textStartsWith("\u2714 Learned")))
        }
    }
    // v0.169 (the owner, 28 Dec: "something like a gallery, or explore more"): all groups, one group, a search. v0.170: in Learn your phone,
    // and no more on the first page
    private fun explore(name: String, theme: String, then: () -> Unit = {}) = page("$name-home", theme, false, done = 99) {
        for (off in listOf(By.text("Explore"), By.desc("Search all tasks"), By.desc("Language"))) assertFalse("$off is off the first page", dev.hasObject(off))   // v0.172
        dev.findObject(By.desc("Menu")).click(); val tile = By.descStartsWith("Learn your phone"); whole(tile, "Learn your phone"); assertFalse(dev.hasObject(By.descStartsWith("Explore tasks"))); Thread.sleep(700); shot("$name-menu"); dev.findObject(tile).click()
        assertTrue("the page did not open", dev.wait(Until.hasObject(By.text("Explore")), 5000)); Thread.sleep(900); shot("$name-learn")
        val g = By.descStartsWith("WhatsApp, "); whole(g, "The WhatsApp group on it"); dev.findObject(g).click(); whole(By.desc("All groups"), "The way back"); Thread.sleep(600)
        dev.pressBack(); Thread.sleep(900); assertTrue("Back goes to Learn your phone", dev.hasObject(By.text("Learn your phone")) && dev.hasObject(g))
        dev.findObject(g).click(); whole(By.desc("All groups"), "The way back"); dev.findObject(By.desc("All groups")).click(); Thread.sleep(900); assertTrue("the arrow too", dev.hasObject(By.text("Learn your phone")) && dev.hasObject(g))
        whole(By.desc("Search all tasks"), "The search, under Explore"); assertTrue("under the word Explore", dev.findObject(By.desc("Search all tasks")).visibleBounds.top > dev.findObject(By.text("Explore")).visibleBounds.bottom)
        dev.findObject(By.desc("Search all tasks")).click(); assertTrue("Explore did not open", dev.wait(Until.hasObject(By.clazz("android.widget.EditText").text("Search all tasks")), 5000)); Thread.sleep(2000)
        if (dev.executeShellCommand("dumpsys input_method").contains("mInputShown=true")) { dev.pressBack(); Thread.sleep(900) }; assertTrue(dev.hasObject(By.text("Explore"))); shot("$name-all")
        dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 3 / 10, 30); Thread.sleep(700); shot("$name-all-2")
        dev.swipe(dev.displayWidth / 2, dev.displayHeight * 4 / 10, dev.displayWidth / 2, dev.displayHeight * 9 / 10, 30); Thread.sleep(700)
        val wa = By.descStartsWith("WhatsApp, "); whole(wa, "The WhatsApp group"); dev.findObject(wa).click()
        whole(By.desc("All groups"), "The way back"); Thread.sleep(500); shot("$name-group")
        dev.pressBack(); assertTrue("Back goes to all the groups", dev.wait(Until.hasObject(wa), 4000)); assertTrue("and Explore is still open", dev.hasObject(By.desc("Close")))
        dev.findObject(By.clazz("android.widget.EditText")).text = "data"; Thread.sleep(900); shot("$name-search")
        assertTrue("found", dev.hasObject(By.text(java.util.regex.Pattern.compile("\\d+ offline tasks"))))
        then()
    }
    // The search on the first page opens with the keyboard up, and finds the offline tasks, the ones on this phone and the shared ones
    // His phone, 28 Dec: 16 saved tasks, their names cut ("How to upload content on", "Check that Find Hub is")
    @Test fun usualPhoneSavedTasks() = usualPhone {
        val names = listOf("Scan a document", "Turn on Do Not Disturb in the night", "Check which apps use the most battery", "Cancel an app subscription", "Create a new group in WhatsApp for parents", "Check that Find Hub is turned on", "Delete a parents group on WhatsApp", "How to upload content on YouTube")
        try {
            names.forEachIndexed { i, n -> Recipes.save(ctx, n, listOf(Step(listOf("Next"), mapOf("en" to "Tap \u201CNext\u201D."), null)), false, if (i > 5) Recipes.ME else "") }
            learnPage("learn-saved", 99) {
                for (i in 1..9) if (!dev.hasObject(By.text("Show all 8"))) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 40); Thread.sleep(700) }
                shot("learn-saved-few"); whole(By.desc("How to upload content on YouTube"), "The newest"); assertFalse(dev.hasObject(By.desc("Scan a document")))
                dev.findObject(By.text("Show all 8")).click(); Thread.sleep(700)
                for (i in 1..4) if (!dev.hasObject(By.desc("Scan a document"))) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 40); Thread.sleep(700) }
                shot("learn-saved-all"); whole(By.desc("Scan a document"), "The oldest")
            }
        } finally { names.forEach { Recipes.forget(ctx, it) } }
    }
    @Test fun usualPhoneSearchAllTasks() = usualPhone {
        val post = "{\"id\":\"B2\",\"title\":\"Send a photo by Drive\",\"steps\":4,\"by\":\"Mutale\",\"device\":\"infinix phone\",\"gets\":3,\"mine\":false}"
        Server.standIn = { path, _ -> 200 to (if (path == "/status") "{\"items\":[$post],\"mine\":[]}" else "{}") }
        Recipes.save(ctx, "Send a photo to my school", listOf(Step(listOf("Next"), mapOf("en" to "Tap \u201CNext\u201D."), null)), false, Recipes.ME); ctx.getSharedPreferences("shared_tasks", 0).edit().clear().commit()
        try {
            page("search-home", "light", false, done = 99) {
                dev.findObject(By.desc("Menu")).click(); val tile = By.descStartsWith("Learn your phone"); whole(tile, "Learn your phone"); Thread.sleep(600); dev.findObject(tile).click()
                val bar = By.desc("Search all tasks"); whole(bar, "The search bar"); Thread.sleep(600); dev.findObject(bar).click()
                assertTrue("Explore did not open", dev.wait(Until.hasObject(By.clazz("android.widget.EditText").text("Search all tasks")), 5000)); Thread.sleep(2000); shot("search-keyboard")
                assertTrue("the keyboard is up", dev.executeShellCommand("dumpsys input_method").contains("mInputShown=true"))
                dev.executeShellCommand("input text photo"); Thread.sleep(1800); shot("search-photo")
                assertTrue("offline tasks", dev.hasObject(By.text(java.util.regex.Pattern.compile("\\d+ offline tasks"))))
                dev.findObject(By.clazz("android.widget.EditText")).text = "send photo"; Thread.sleep(1500); dev.pressBack(); Thread.sleep(1000)
                for (k in 1..4) if (!dev.hasObject(By.desc("Send a photo by Drive"))) { dev.swipe(dev.displayWidth / 2, dev.displayHeight * 8 / 10, dev.displayWidth / 2, dev.displayHeight * 4 / 10, 30); Thread.sleep(700) }
                shot("search-shared"); whole(By.desc("Send a photo by Drive"), "The shared one"); assertTrue("the one on this phone", dev.hasObject(By.desc("Send a photo to my school")) || dev.hasObject(By.text("Shared by other people")))
            }
        } finally { Server.standIn = null; Recipes.forget(ctx, "Send a photo to my school") }
    }
    @Test fun usualPhoneExplore() = usualPhone {
        explore("explore", "light") { dev.findObject(By.clazz("android.widget.EditText")).text = "zzzz"; Thread.sleep(700); shot("explore-none"); assertTrue(dev.hasObject(By.textStartsWith("I do not have this one yet"))) }
        explore("explore-dark", "dark")
    }
    @Test fun usualPhoneExploreLargerWords() = usualPhone {
        dev.executeShellCommand("settings put system font_scale 1.15"); Thread.sleep(1500)
        try { explore("explore-larger", "light") } finally { dev.executeShellCommand("settings put system font_scale 1.0") }
    }
    @Test fun smallPhoneExploreBigText() { dev.executeShellCommand("settings put system font_scale 1.3"); explore("explore-small-big", "light") }
    @Test fun newHomeDark() = page("new-home-dark", "dark", false)
    @Test fun newChatLight() = page("new-chat-light", "light", true, scroll = true)
    @Test fun newChatDark() = page("new-chat-dark", "dark", true)
    @Test fun newHomeBigText() { dev.executeShellCommand("settings put system font_scale 1.3"); page("new-home-big-text", "light", false, scroll = true) }

    @Test fun homeScreen() {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        dev.wait(Until.hasObject(By.pkg("zm.screenguide").depth(0)), 10000)
        shot("home")
    }
}
