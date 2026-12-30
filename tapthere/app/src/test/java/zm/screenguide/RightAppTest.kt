package zm.screenguide

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.161, the owner's phone (23 Dec, 0.160): his task "How to use the past papers app", tried from Shared tasks. It was taught
// before steps kept their app. On the list of all apps the guide skipped step 1 ("Type “Pap”, then tap “Past Papers ZM”.") for
// step 2 ("Search", inside that app, is also the list's own box), then said "Type “English”, then tap “English”.". A dictionary
// named English opened, and the guide went on inside it.
class RightAppTest {
    private val home = "com.transsion.XOSLauncher"; private val papers = "zm.pastpapers"; private val dictionary = "com.dictionary.english"
    private val phone = mapOf("Past Papers ZM" to papers, "English" to dictionary, "Drive" to "com.google.android.apps.docs")
    private fun s(w: String, say: String = "Tap \u201C$w\u201D.", app: String? = null) = Step(listOf(w), mapOf("en" to say), null, app = app)
    private fun guide(vararg st: Step, shade: Boolean = false) = Guide("shared", mapOf("en" to "t"), mapOf("en" to "Well done!"), st.toList(), emptyList(), "last_tap", shade = shade)
    private val his = guide(s("Past Papers ZM", "Type \u201CPap\u201D, then tap \u201CPast Papers ZM\u201D."), s("Search"),
        s("English", "Type \u201CEnglish\u201D, then tap \u201CEnglish\u201D."), s("2023"))
    private fun may(g: Guide, i: Int, now: Int, pkg: String) = StepNav.mayLook(i, now, g.steps[i].app, pkg, Teach.homeLike(pkg, pkg == home), false)

    @Test fun hisGuideNeverSkipsTheApp() {
        assertTrue("the fault: step 2 was looked for on the app list", may(his, 1, 0, home))
        val g = Teach.placed(his) { phone[it] }
        assertTrue(g.placed); assertEquals(listOf(Teach.HOME, papers, papers, papers), g.steps.map { it.app })
        assertTrue(may(g, 0, 0, home)); assertFalse(may(g, 1, 0, home)); assertFalse(may(g, 2, 1, home))
        assertTrue(may(g, 1, 0, papers)); assertTrue(may(g, 2, 1, papers))
        for (i in 0..3) assertFalse(may(g, i, maxOf(0, i - 1), dictionary))                    // nothing is looked for in the dictionary
        assertEquals(his.steps.map { it.say }, g.steps.map { it.say }); assertEquals("last_tap", g.doneWhen); assertEquals("shared", g.id)
        assertSame(g, Teach.placed(g) { phone[it] })                                            // once
    }

    @Test fun theAppIsNotOnThisPhone() {
        val g = Teach.placed(his) { null }                                                      // someone else's phone
        assertEquals(listOf(null, Teach.INSIDE, Teach.INSIDE, Teach.INSIDE), g.steps.map { it.app })
        assertTrue(may(g, 0, 0, home)); assertFalse(may(g, 1, 0, home)); assertTrue(may(g, 1, 0, "some.app"))
        assertNull(StepNav.appToOpen(g.steps.map { it.app }, 1) { true })
    }

    @Test fun otherGuidesAsTheyAre() {
        val his2 = Teach.placed(guide(s("Search"), s("Past Papers ZM", "Type \u201CPap\u201D, then tap \u201CPast Papers ZM\u201D."), s("Grade 12"))) { phone[it] }
        assertEquals(listOf(Teach.HOME, Teach.HOME, papers), his2.steps.map { it.app })          // the phone's Search first (1 Dec)
        for (g in listOf(guide(s("Wi-Fi"), s("Network")), guide(s("Drive")), guide(s("Drive", app = Teach.HOME), s("Upload", app = "x")),
            guide(s("Drive"), s("Torch"), shade = true), guide(s("Row one"), s("Drive"), s("Upload")))) assertSame(g, Teach.placed(g) { phone[it] })
        assertTrue(Teach.typedThenTap("Type \u201CPap\u201D, then tap \u201CPast Papers ZM\u201D."))
        assertFalse(Teach.typedThenTap("Tap the box and type \u201CECZ results\u201D.")); assertFalse(Teach.typedThenTap(null))
    }

    @Test fun theWrongAppIsSaid() {
        val apps = Teach.placed(his) { phone[it] }.steps.map { it.app }; val icon = { p: String -> p in phone.values || p == "com.whatsapp" }
        fun wrong(now: Int, front: String, home: Boolean = false) = StepNav.wrongApp(apps, now, front, home, "zm.screenguide", icon)
        assertEquals(papers, wrong(0, dictionary)); assertEquals(papers, wrong(2, dictionary))
        assertNull(wrong(0, home, true)); assertNull(wrong(2, papers)); assertNull(wrong(1, "zm.screenguide"))
        for (p in listOf("com.android.systemui", "com.google.android.permissioncontroller", "com.google.android.documentsui", "com.google.android.gms", "android", ""))
            assertNull(p, wrong(2, p))
        // A recording that knows its apps: Drive, then Google's scanner
        val drive = "com.google.android.apps.docs"
        assertNull(StepNav.wrongApp(listOf(Teach.HOME, drive, "com.google.android.gms"), 2, drive, false, "", icon))
        assertEquals(drive, StepNav.wrongApp(listOf(Teach.HOME, drive, "com.google.android.gms"), 2, "com.whatsapp", false, "", icon))
        assertNull(StepNav.wrongApp(listOf(null, null), 1, dictionary, false, "", icon))         // not known: as before
        assertEquals("This is \u201CEnglish\u201D, not \u201CPast Papers ZM\u201D. Tap Help to go to your home screen.", FindApp.wrongApp("English", "Past Papers ZM"))
    }

    @Test fun theAppIsOpenSoItsStepIsDone() {
        val apps = listOf(Teach.HOME, Teach.HOME, papers, papers)
        assertEquals(2, StepNav.inItsApp(apps, 0, papers)); assertEquals(2, StepNav.inItsApp(apps, 1, papers))
        assertEquals(0, StepNav.inItsApp(apps, 0, dictionary)); assertEquals(0, StepNav.inItsApp(apps, 0, home))
        assertEquals(3, StepNav.inItsApp(apps, 3, papers))                                       // never back
        assertEquals(0, StepNav.inItsApp(listOf(null, null), 0, papers)); assertEquals(5, StepNav.inItsApp(apps, 5, papers)); assertEquals(0, StepNav.inItsApp(listOf(Teach.HOME), 0, papers))
    }

    @Test fun aViewerOpenedByTheAppIsStillTheApp() {
        assertEquals(papers to true, StepNav.placedIn(papers, false, papers, false))
        assertEquals(papers to true, StepNav.placedIn("com.google.android.gms", false, papers, true))
        assertEquals(home to false, StepNav.placedIn(home, true, papers, true))
        assertEquals(dictionary to false, StepNav.placedIn(dictionary, false, papers, false))    // from the home screen
    }

    @Test fun aBoxIsOpenSoType() {
        val says = his.steps.map { it.say["en"] }
        assertEquals(2, StepNav.typeHere(1, says, true))                    // "Tap Search" was shown, its box is open: type "English"
        assertNull(StepNav.typeHere(1, says, false))                        // not shown yet: some other box
        assertEquals(0, StepNav.typeHere(0, says, false)); assertEquals(2, StepNav.typeHere(2, says, true))
        assertNull(StepNav.typeHere(3, says, true)); assertNull(StepNav.typeHere(9, says, true)); assertNull(StepNav.typeHere(0, emptyList(), true))
        assertEquals(0, StepNav.typeHere(0, listOf("Tap the box and type \u201CECZ results\u201D."), false))
        assertNull(StepNav.typeHere(0, listOf("Tap \u201CTypewriter\u201D.", "Tap \u201CNext\u201D."), true))
    }

    @Test fun aLinkKeepsWhereStepsWereTaught() {
        val st = listOf(s("Drive", app = Teach.HOME), Step(listOf("Voice call"), mapOf("en" to "x"), null, app = "com.whatsapp", icon = true), s("Next"))
        val back = Recipes.fromServer(JSONObject().put("title", "t").put("steps", JSONArray(Recipes.stepsJson(st).toString())), "shared")!!
        assertEquals(listOf(Teach.HOME, "com.whatsapp", null), back.steps.map { it.app }); assertEquals(listOf(false, true, false), back.steps.map { it.icon })
    }

    @Test fun theFirstStepHasItsBars() {
        assertEquals("Step 1 of 5", StepNav.firstTitle(5, false)); assertEquals(1f, GuideLook.parts(StepNav.firstTitle(5, false), 5)!!.full)
        assertEquals("Step 1", StepNav.firstTitle(0, false)); assertEquals("Step 1", StepNav.firstTitle(1, false)); assertEquals("Step 1", StepNav.firstTitle(3, true))
        assertEquals("Step 1 of 5", StepNav.findTitle("Step 1 of 5", "Type Photos.", "Photos"))
        assertEquals("Step 1 of 5: find \u201CPhotos\u201D", StepNav.findTitle("Step 1 of 5", "Swipe up to see all your apps.", "Photos"))
        assertEquals(1f, GuideLook.parts("Step 1 of 5: find \u201CPhotos\u201D", 5)!!.full)
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        val r = g.substringAfter("private fun refresh() {").substringBefore("private fun scrollTo(")
        assertTrue(r.indexOf("Teach.placed(guide)") in 1 until r.indexOf("val nodes = withOtherWindows("))
        assertTrue(r.contains("val pkg = if (guide.placed) seenAs(guide, front) else front"))
        assertTrue(r.indexOf("StepNav.typeHere(") in 1 until r.indexOf("hideRing()\n        val home = isHome(pkg)") && r.contains("!it.isPassword && area(it) > 0 }"))
        val lost = r.substringAfter("// Nothing to point at on this screen: never leave the person with nothing.")
        assertTrue(lost.indexOf("StepNav.wrongApp(") in 1 until lost.indexOf("StepNav.appToOpen("))
        val help = g.substringAfter("private fun onStuck() {").substringBefore("Guides.aiReset(goal)")
        assertTrue(help.contains("performGlobalAction(GLOBAL_ACTION_HOME)") && help.indexOf("== wrongPkg") > 0)
        val open = g.substringAfter("private fun openApp(").substringBefore("private val durRx")
        assertTrue(open.indexOf("wrongCard(pkg, app, title, nodes)") in 1 until open.indexOf("val icon = nodes.filter"))
        assertFalse(open.contains("\"Step 1\")")); assertTrue(open.contains("(homeNow || pkg.contains(\"quicksearchbox\"))"))
    }
}
