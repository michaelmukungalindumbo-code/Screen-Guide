package zm.screenguide

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// app (v0.118): where a taught step's button is: an app's package, or HOME for the home screen and app list; null: anywhere
// icon (v0.120): a taught step's button had no words of its own, only a name for TalkBack (WhatsApp's call button,
// "Voice call"): on the screen it is looked for as such, never as words in a message that say the same.
class Step(val match: List<String>, val say: Map<String, String>, val audio: String?, val toggle: Boolean = false, val skipIn: String? = null, val titles: List<String>? = null,
           val app: String? = null, val icon: Boolean = false,
           val web: String? = null)   // v0.182: the address of the website's page this step was taught on (TeachWeb.direct); a guide keeps it at one step: the one it opens at
// about: one short line on why it matters ("For when the power goes off"). shade: done in the pull-down panel at the top.
class Guide(val id: String, val title: Map<String, String>, val done: Map<String, String>, val steps: List<Step>, val keywords: List<String>, val doneWhen: String? = null, val hint: Map<String, String>? = null, val by: String? = null,
            val about: Map<String, String>? = null, val shade: Boolean = false,
            val placed: Boolean = false)   // v0.161: where its steps belong was worked out here (Teach.placed), not recorded

object Guides {
    var all: List<Guide> = emptyList()
    var active: Guide? = null
    @Volatile var pageAt = 0L; @Volatile var pageUrl = ""   // v0.182: when ScreenGuide opened the website of this guide, and which; 0: it is there
    var index = 0
    var lang = "en"
    // Incognito: this session remembers nothing (no saved chat, no learned task, nothing sent to the account).
    @Volatile var incognito = false
    // The Tell me panel is open: the on-screen guide hides everything so nothing covers it.
    @Volatile var chatOpen = false
    // The row last tapped in ScreenGuide's own menus. A guide to its own settings needs it: the lists close as they are
    // tapped, and Android then drops the tap (6 Nov: the guide kept saying "Tap Chat background" on the colour list).
    @Volatile var ownTap: String? = null
    fun setLang(c: Context, l: String) { lang = l; c.getSharedPreferences("sg", Context.MODE_PRIVATE).edit().putString("lang", l).apply() }
    var lastSeen = ""
    // Smart guide: the AI picks the next button from the words on screen.
    var aiGoal = ""
    var aiStep: Step? = null
    var aiAsked = 0
    var aiFp = 0
    var aiStuck = false
    // Developer phones: the person tapped what the last step pointed at (the watcher notices if the same step comes back)
    @Volatile var aiTapped = false
    var aiNeedsApps = false
    var aiPlan: List<String> = emptyList()
    // v0.161: what the card says now ("" when there is none), and v0.162 the last few cards: for the live check (LiveGuideTest)
    @Volatile var onCard = ""
        set(v) { if (v.isNotEmpty() && v != field) lastCards = (lastCards + v).takeLast(6); field = v }
    @Volatile var lastCards: List<String> = emptyList()
    @Volatile var onStep = ""    // v0.164: "Step 2 of 5" on the card now, and the ring: its button's place, or null (out of sight). For LiveGuideTest.
    @Volatile var onRing: android.graphics.Rect? = null
    @Volatile var onCardAt: IntRange? = null   // v0.165: the card's top and bottom on the screen
    var aiThinking = false
    // What the "Tell me why" chat needs to know about the screen the person is stuck on.
    var chatLabels: List<String> = emptyList()
    var chatGoal = ""
    var chatHistory: List<String> = emptyList()
    var chatPkg = ""
    var chatSet: Set<String> = emptySet()
    var aiPkg = ""
    var aiLabels: Set<String> = emptySet()
    var aiLast = 0L
    var aiBusy = false
    val aiHistory = ArrayList<String>()
    var aiRestated = 0   // v0.164: how many of those were said again only because they scrolled or waited: not a step done
    // The app the task happens in. Getting into it is done like a built-in guide: no AI, no waiting.
    var aiApp: String? = null
    var aiAppPkg: String? = null
    var aiJustOpen = false
    var aiUnseen = false   // v0.127: this Smart guide asked the helper on a screen with no words (Drive's scanner)
    var aiInApp = false
    var aiBack = false   // v0.163: they left the app in the middle of the guide; its icon is rung again (StepNav.backToApp)
    // The buttons the person really tapped, in order. Saved when the task is done, so next time it runs like a built-in guide.
    val aiTrail = ArrayList<Step>()
    var aiKnown = 0   // v0.136: steps of a learned guide this Smart guide carries on from (its first steps in aiTrail)
    // The instructions shown so far, oldest first, for ◀ on the card (StepNav)
    val aiShown = ArrayList<Step>()
    // v0.90: where the person has been in this guide (Breadcrumbs), and the app of the last screen added to it
    val aiPath = ArrayList<String>()
    var aiPathPkg = ""
    // v0.95: the row to ring once the app is open (Safe folder in Files), with no helper
    var aiThen: String? = null
    // v0.166: a free guide (Roads): which one, what it remembers of the way, the step now; and the words of a page the helper answered
    // for (its answer stays there)
    @Volatile var road: String? = null
    val roadMem = HashMap<String, String>()
    var roadAt = 1
    var roadHold: Set<String>? = null
    fun aiReset(goal: String) {
        Server.wake()   // wake the server now, while the person opens the app; the first AI step is then quick
        aiGoal = goal; aiStep = null; aiAsked = 0; aiFp = 0; aiStuck = false; aiTapped = false; aiThinking = false; aiPlan = emptyList(); aiPkg = ""
        aiLabels = emptySet(); aiLast = 0L; aiBusy = false; aiHistory.clear(); aiRestated = 0
        aiApp = null; aiAppPkg = null; aiJustOpen = false; aiUnseen = false; aiInApp = false; aiBack = false; aiTrail.clear(); aiShown.clear()
        aiPath.clear(); aiPathPkg = ""; aiThen = null; aiKnown = 0
        road = null; roadMem.clear(); roadAt = 1; roadHold = null
    }
    // v0.166: start a free guide in its app on this phone, as (name, package) from Roads.app
    fun roadOn(r: Roads.Road, goal: String, name: String, pkg: String) {
        aiReset(goal); road = r.id; aiPlan = r.plan; aiApp = name; aiAppPkg = pkg; aiJustOpen = false
        aiUnseen = true   // never kept as a learned task: it is here already
        active = Guide("ai", mapOf("en" to r.title), mapOf("en" to "Well done!", "ny" to "Zabwino!", "bem" to "Nawamya!"), emptyList(), emptyList()); index = 0
    }
    // v0.169: the Settings page the task is done on, opened by Android itself (Road.pages), whatever the phone's maker calls the rows on
    // the way there; null: this phone has none of them, or no page is known: from the first page of the app
    fun roadPage(c: Context, r: Roads.Road): Pair<android.content.Intent, String>? = r.pages.firstNotNullOfOrNull { a ->
        val i = android.content.Intent(a).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val x = try { c.packageManager.resolveActivity(i, 0)?.activityInfo } catch (_: Exception) { null }
        if (x != null && x.exported && x.packageName != "android" && (x.permission == null || c.checkSelfPermission(x.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED)) i to x.packageName else null
    }
    fun roadApp(c: Context, r: Roads.Road, goal: String): Pair<String, String>? = Roads.app(r.app, goal, launcherApps(c))?.let { (n, p) -> (shownName(c, p) ?: n) to p }

    // Banking, money and wallet apps: ScreenGuide never works in them and never sends their names.
    val blockedApps = Match.moneyApps   // one list: never guided, never offered for installing

    // Names of the person's apps for the helper: never banking or money apps, never ScreenGuide itself.
    fun installedNames(c: Context): List<String> = try {
        val pm = c.packageManager
        pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
            .filter { ri -> val n = ri.loadLabel(pm).toString(); ri.activityInfo.packageName != c.packageName &&
                blockedApps.none { ri.activityInfo.packageName.contains(it, true) || n.contains(it, true) } }
            .map { it.loadLabel(pm).toString().trim() }
            .filter { it.isNotEmpty() && it.length <= 40 }
            .distinct().sorted().take(120)
    } catch (e: Exception) { emptyList() }

    private val filler = setOf("open", "opening", "use", "using", "start", "launch", "find", "go", "to", "the", "a", "an", "app", "application",
        "i", "want", "need", "it", "this", "that", "my", "on", "please", "how", "do", "can", "me", "show", "where", "is", "get", "into", "in")

    // The installed app a goal is about ("Open the YouTube app", "I want to use it (about: What is YouTube...)"),
    // as (name, package, just open it?). The earliest name mentioned wins, so the person's own words beat the helper's.
    fun appFor(c: Context, goal: String): Triple<String, String, Boolean>? {
        val apps = launcherApps(c).filter { (n, p) -> n.length >= 3 && blockedApps.none { b -> p.contains(b, true) || n.contains(b, true) } }
        if (apps.isEmpty()) return null
        val best = Match.pickApp(goal, apps)   // the tested rules: plain words, "Phone" only for calls, stores for installing
        val (said, pkg) = best ?: return null
        val name = shownName(c, pkg) ?: said   // the ring looks for the name under the icon
        val base = goal.substringBefore("(about:").lowercase()
        val nameWords = "$name $said".lowercase().split(Regex("\\W+")).toSet()
        val rest = base.split(Regex("\\W+")).filter { it.isNotBlank() && it !in filler && it !in nameWords }
        return Triple(name, pkg, rest.isEmpty())
    }
    // v0.91 (the owner's test, 7 Nov: "Open XTheme" found nothing): every app with an icon, by both its names, the one under
    // its icon and the app's own (they can differ), as (name, package). ScreenGuide itself is left out.
    fun launcherApps(c: Context): List<Pair<String, String>> = bothNames(labels(c))
    // (under its icon, the app's own, package)
    private fun labels(c: Context): List<Triple<String, String, String>> = try {
        val pm = c.packageManager
        pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .map { ri -> Triple(ri.loadLabel(pm).toString().trim(), ri.activityInfo.applicationInfo.loadLabel(pm).toString().trim(), ri.activityInfo.packageName) }
    } catch (e: Exception) { emptyList() }
    private fun bothNames(l: List<Triple<String, String, String>>) = l.flatMap { (icon, own, p) -> listOf(icon, own).filter { it.isNotEmpty() && it.length <= 40 }.distinct().map { it to p } }

    // v0.161: the names of all the apps were read in the middle of a guide, on the thread that draws the card and the ring
    // (slow with many apps, on a low-end phone). They are read once, off that thread, when ScreenGuide is switched on, and
    // kept; after 10 minutes they are read again behind the scenes (new installs).
    // apps: by both names. icons (v0.182): only the names under the icons ("Files", never "Files by Google").
    class Kept(val names: List<String>, val apps: List<Pair<String, String>>, val icons: List<Pair<String, String>>, val at: Long)
    @Volatile private var kept: Kept? = null
    @Volatile private var reading = false
    private val keep = Any()
    const val KEPT_MS = 10 * 60_000L
    fun warmApps(c: Context) {
        if (reading) return
        reading = true
        Thread { try { readApps(c, true) } catch (_: Exception) {} finally { reading = false } }.start()
    }
    private fun readApps(c: Context, again: Boolean): Kept = synchronized(keep) {
        kept?.takeIf { !again } ?: labels(c).let { l -> Kept(installedNames(c), bothNames(l), l.filter { it.first.isNotEmpty() }.map { it.first to it.third }, System.currentTimeMillis()) }.also { kept = it }
    }
    fun keptApps(c: Context): Kept {
        val k = kept ?: return readApps(c, false)
        if (System.currentTimeMillis() - k.at > KEPT_MS) warmApps(c)
        return k
    }

    // The name under an app's icon
    fun shownName(c: Context, pkg: String): String? = try {
        val pm = c.packageManager
        pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            .setPackage(pkg), 0).firstOrNull()?.loadLabel(pm)?.toString()?.trim()?.ifEmpty { null }
    } catch (e: Exception) { null }

    // The chat found a next step: continue the guide from it (built-in guides become Smart guides).
    fun adopt(label: String?, say: String, lang: String) {
        val g = active ?: return
        if (g.id != "ai") { aiReset(chatGoal); active = Guide("ai", g.title, g.done, emptyList(), emptyList()) }
        aiStep = Step(if (label != null) listOf(label) else emptyList(), mapOf(lang to say), null)
        if (!aiInApp) aiApp = null   // the chat's answer takes over from the app-finding stage
        aiPkg = chatPkg; aiLabels = chatSet; aiLast = System.currentTimeMillis(); aiBusy = false; aiThinking = false
        if (road != null) roadHold = chatSet
    }
    val seen = LinkedHashMap<String, String>()   // last screen text per app, for the debug copy

    // v0.86: an app the goal names that is on the phone but turned off (Settings, Apps, Disable), as (name, package).
    // Turned off, it has no icon: the guide looked for it forever, or called it "not on this phone".
    fun offApp(c: Context, goal: String): Pair<String, String>? {
        val (name, pkg) = KnownApps.named(goal) ?: return null
        val pm = c.packageManager
        return try {
            val info = pm.getApplicationInfo(pkg, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
            val state = pm.getApplicationEnabledSetting(pkg)
            val off = !info.enabled || state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            if (off) name to pkg else null
        } catch (e: Exception) { null }   // not on this phone at all
    }

    // "I do, we do, you do": after a task is done once, the person can try it alone. No ring at first; Help (or a
    // few quiet seconds) brings the ring back. Doing it with no help at all earns a star.
    @Volatile var practice = false
    @Volatile var practiceHelped = false

    fun step(): Step? = active?.steps?.getOrNull(index)

    private fun map(o: JSONObject) = o.keys().asSequence().associateWith { o.getString(it) }
    private fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }

    private var builtIn: List<Guide> = emptyList()

    // A broken guide is skipped, never allowed to crash the app.
    private fun parse(arr: JSONArray): List<Guide> = (0 until arr.length()).mapNotNull { i ->
        try {
            val g = arr.getJSONObject(i)
            val st = g.getJSONArray("steps")
            val steps = (0 until st.length()).map { j ->
                val o = st.getJSONObject(j)
                Step(strings(o.getJSONArray("match")), map(o.getJSONObject("say")), o.optString("audio").ifEmpty { null }, o.optBoolean("toggle"), o.optString("skipIn").ifEmpty { null }, o.optJSONArray("titles")?.let { strings(it) })
            }
            if (steps.isEmpty()) null
            else Guide(g.getString("id"), map(g.getJSONObject("title")), map(g.getJSONObject("done")), steps, strings(g.optJSONArray("keywords")),
                g.optString("doneWhen").ifEmpty { null }, null, g.optString("by").ifEmpty { null },
                g.optJSONObject("about")?.let { map(it) }, g.optBoolean("shade"))
        } catch (e: Exception) { null }
    }

    fun load(c: Context) {
        lang = c.getSharedPreferences("sg", Context.MODE_PRIVATE).getString("lang", lang) ?: lang   // remembered between visits
        if (all.isNotEmpty()) return
        builtIn = parse(JSONArray(c.assets.open("guides.json").bufferedReader().readText())) + Roads.guides() + RoadsMore.guides()   // v0.166: the free guides; v0.169: more of them
        all = builtIn
        // v0.96 (the owner's tablet, 8 Nov: Galaxy Tab A 8.0): no flash on its camera, so no torch to turn on
        noTorch = !c.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH)
        c.getSharedPreferences("sg", Context.MODE_PRIVATE).getString("remote_guides", null)?.let { merge(it) }
    }

    // Guides from the server replace built-in ones with the same id, or are added after them.
    private fun merge(text: String): Boolean = try {
        val t = text.trim()
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("guides") ?: JSONArray()
        val remote = parse(arr)
        if (remote.isEmpty()) false
        else { all = combine(builtIn, remote); true }
    } catch (e: Exception) { false }

    // v0.96 (the owner's tablet, 8 Nov): the server's guides replaced the app's, so a name added in the app ("Device care",
    // Samsung's older name for Battery) was lost while the server had the old list. Now the names of the same step are
    // put together: a step finds its button under either list's names. A guide whose steps differ is the server's.
    @Volatile var noTorch = false
    const val NO_TORCH = "This device has no torch light: its camera has no flash."
    internal fun combine(builtIn: List<Guide>, remote: List<Guide>): List<Guide> {
        val byId = LinkedHashMap<String, Guide>()
        builtIn.forEach { byId[it.id] = it }
        for (r in remote) {
            val b = byId[r.id]
            byId[r.id] = if (b == null || b.steps.size != r.steps.size) r else Guide(r.id, r.title, r.done,
                r.steps.mapIndexed { i, s -> val o = b.steps[i]
                    Step((s.match + o.match).distinct(), s.say, s.audio, s.toggle, s.skipIn,
                        if (s.titles == null && o.titles == null) null else ((s.titles ?: emptyList()) + (o.titles ?: emptyList())).distinct()) },
                (r.keywords + b.keywords).distinct(), r.doneWhen, r.hint, r.by, r.about, r.shade)
        }
        return byId.values.toList()
    }

    fun applyRemote(c: Context, text: String): Boolean {
        val prefs = c.getSharedPreferences("sg", Context.MODE_PRIVATE)
        if (prefs.getString("remote_guides", null) == text) return false
        if (!merge(text)) return false
        prefs.edit().putString("remote_guides", text).apply()
        return true
    }
}

// What the person has learned from the built-in tasks: done (a tick), and done alone with no help (a star).
// Kept on this phone only.
object Skills {
    private fun p(c: Context) = c.getSharedPreferences("skills", Context.MODE_PRIVATE)
    fun done(c: Context, id: String) = p(c).getInt("done_$id", 0)
    fun alone(c: Context, id: String) = p(c).getBoolean("alone_$id", false)
    // v0.158: "I already know this one" (Lessons): it counts, and is not offered again. Not the same as done with a guide.
    fun knew(c: Context, id: String) = p(c).getBoolean("knew_$id", false)
    fun know(c: Context, id: String) = p(c).edit().putBoolean("knew_$id", true).apply()
    fun has(c: Context, id: String) = done(c, id) > 0 || knew(c, id)
    fun record(c: Context, id: String, alone: Boolean) {
        if (Guides.incognito) return
        val e = p(c).edit().putInt("done_$id", done(c, id) + 1)
        if (alone) e.putBoolean("alone_$id", true)
        e.apply()
    }
    fun tasks() = Guides.all.filter { it.id != "find" && it.id != "ai" && !(it.id == "torch" && Guides.noTorch) }
    fun learned(c: Context) = tasks().count { has(c, it.id) }
    // v0.162 (the owner, twice: "Remove turn on torch from your list, I'm not saying from the app"; 23 Dec, the torch still at
    // the top of Learn your phone): the lessons are the tasks without the torch, on home, in Learn your phone and on My
    // progress. Its guide stays: "Turn on the torch" in the chat, and Check this phone.
    fun lessons() = tasks().filter { it.id != Progress.LAST && RoadsMore.byId(it.id) == null }   // v0.169: the new ones live in Explore
    fun lessonsLearned(c: Context) = lessons().count { has(c, it.id) }
    fun lessonsAlone(c: Context) = lessons().count { alone(c, it.id) }
    fun stars(c: Context) = tasks().count { alone(c, it.id) }
}

// Tasks this phone has learned: when a Smart guide finishes, the buttons the person tapped are saved here (on this
// phone only), and the same task next time runs like a built-in guide: instant, numbered, a ring on every step.
object Recipes {
    // v0.127 (the owner's Infinix, 25 Nov): "Scan a document" ran as a learned task, "Tap Drive", "Tap Scan Document", and
    // said "Well done!" the moment the scanner opened. Learned tasks keep only the buttons tapped on screens ScreenGuide can
    // read, so a Smart guide that went through a screen with no words (the scanner) is never kept: it would always stop
    // there. Tasks learned before v0.127 are not used (they could be cut short the same way); the Smart guide learns them
    // again. Tasks the person taught or was sent are always used.
    const val LEARNED_V = 127
    fun keep(steps: Int, justOpen: Boolean, firstIsTheApp: Boolean, unseen: Boolean): Boolean =
        !unseen && (steps >= 2 || (steps == 1 && !justOpen && !firstIsTheApp))
    fun usable(by: String, v: Int): Boolean = by.isNotEmpty() || v >= LEARNED_V

    private fun prefs(c: Context) = c.getSharedPreferences("recipes", Context.MODE_PRIVATE)
    private val skip = setOf("the", "a", "an", "my", "i", "want", "to", "how", "do", "please", "app", "it", "on", "in")

    fun key(goal: String): String =
        goal.substringBefore("(about:").lowercase().split(Regex("\\W+")).filter { it.isNotBlank() && it !in skip }.sorted().joinToString(" ")

    private fun all(c: Context): JSONArray = try { JSONArray(prefs(c).getString("all", "[]")) } catch (e: Exception) { JSONArray() }

    // v0.116 (the owner, 12 Nov: "Where can I find teach a task recordings… I need to save or delete or share"): each kept
    // task says who made it. ME: taught by the person (Teach a task). SHARED: a guide someone shared with them. "": learned
    // by ScreenGuide from a Smart guide.
    const val ME = "me"; const val SHARED = "shared"
    // ok (v0.182): its maker followed it to the end, with no step skipped. sid: the shared task it came from, or "".
    class Kept(val title: String, val by: String, val steps: Int, val guide: Guide, val ok: Boolean = false, val sid: String = "")
    fun kinds(c: Context): List<Kept> = parse(all(c))
    internal fun parse(a: JSONArray): List<Kept> {
        val out = ArrayList<Kept>()
        for (i in a.length() - 1 downTo 0) { val o = a.optJSONObject(i) ?: continue; val g = guideOf(o) ?: continue; out.add(Kept(o.optString("t"), o.optString("by"), g.steps.size, g, o.optBoolean("ok"), o.optString("sid"))) }
        return out
    }
    // v0.136: made by the person (taught) or shared with them: these end as made, with no Smart guide look at the end
    fun byPerson(c: Context, title: String): Boolean = byPerson(all(c), title)
    internal fun byPerson(a: JSONArray, title: String): Boolean = parse(a).any { it.title == title && it.by.isNotEmpty() }
    fun label(by: String) = when (by) { ME -> "Taught by you"; SHARED -> "Shared with you"; else -> "Learned by ScreenGuide" }

    fun byTitle(c: Context, title: String): Kept? = kinds(c).firstOrNull { it.title == title && it.by.isNotEmpty() }
    // v0.182: its maker has followed it to the end
    fun works(c: Context, title: String) {
        val a = all(c); for (i in 0 until a.length()) a.optJSONObject(i)?.let { if (it.optString("t") == title && it.optString("by") == ME) it.put("ok", true) }
        prefs(c).edit().putString("all", a.toString()).apply()
    }

    fun save(c: Context, goal: String, steps: List<Step>, lastIsSwitch: Boolean, by: String = "", ok: Boolean = false, sid: String = "") {
        val k = key(goal)
        if (k.isEmpty() || steps.isEmpty() || Guides.incognito) return
        val keep = JSONArray()
        val old = all(c)
        for (i in 0 until old.length()) old.optJSONObject(i)?.let { if (it.optString("k") != k) keep.put(it) }
        val arr = JSONArray()
        steps.forEach { st -> arr.put(JSONObject().put("m", JSONArray(st.match)).put("s", JSONObject(st.say)).apply { st.app?.let { put("a", it) }; if (st.icon) put("i", true); st.web?.let { put("w", it) } }) }
        keep.put(JSONObject().put("k", k).put("t", goal.substringBefore("(about:").trim().take(60)).put("st", arr).put("sw", lastIsSwitch)
            .put("v", LEARNED_V).apply { if (by.isNotEmpty()) put("by", by); if (ok) put("ok", true); if (sid.isNotEmpty()) put("sid", sid) })
        val trimmed = JSONArray()
        for (i in maxOf(0, keep.length() - 30) until keep.length()) trimmed.put(keep.get(i))
        prefs(c).edit().putString("all", trimmed.toString()).apply()
        Sync.pushLearned(c)
    }

    // For the account: everything learned on this phone, and learned tasks from the account added here.
    fun export(c: Context): JSONArray = all(c)
    fun merge(c: Context, from: JSONArray) {
        val mine = all(c)
        val have = HashSet<String>()
        for (i in 0 until mine.length()) mine.optJSONObject(i)?.optString("k")?.let { have.add(it) }
        var added = false
        for (i in 0 until from.length()) {
            val o = from.optJSONObject(i) ?: continue
            val k = o.optString("k")
            if (k.isNotEmpty() && k !in have && o.optJSONArray("st") != null) { mine.put(o); have.add(k); added = true }
        }
        if (added) {
            val trimmed = JSONArray()
            for (i in maxOf(0, mine.length() - 30) until mine.length()) trimmed.put(mine.get(i))
            prefs(c).edit().putString("all", trimmed.toString()).apply()
        }
    }

    // The steps as JSON, for sharing a taught guide or giving a finished one to the next phone.
    fun stepsJson(steps: List<Step>): JSONArray {
        val arr = JSONArray()
        // v0.161: with where each step was taught, as posted tasks have it (Status.stepsJson); a shared link lost it
        steps.forEach { st -> arr.put(JSONObject().put("m", JSONArray(st.match)).put("s", JSONObject(st.say)).apply { st.app?.let { put("a", it) }; if (st.icon) put("i", true) }) }
        return arr
    }

    // A guide from the server: shared by someone ({"title", "steps", "sw", "shade", "official"}) or learned by other phones.
    fun fromServer(j: JSONObject, id: String): Guide? {
        val g = guideOf(JSONObject().put("t", j.optString("title")).put("st", j.optJSONArray("steps") ?: return null).put("sw", j.optBoolean("sw"))) ?: return null
        return Guide(id, g.title, g.done, g.steps, emptyList(), if (j.optBoolean("sw")) null else "last_tap", null,
            j.optString("official").ifEmpty { null }, null, j.optBoolean("shade"))
    }

    private fun guideOf(o: JSONObject): Guide? {
        val st = o.optJSONArray("st") ?: return null
        val steps = ArrayList<Step>()
        for (i in 0 until st.length()) {
            val x = st.optJSONObject(i) ?: continue
            val m = x.optJSONArray("m") ?: continue
            val say = x.optJSONObject("s") ?: continue
            val last = i == st.length() - 1
            steps.add(Step((0 until m.length()).map { m.getString(it) }, say.keys().asSequence().associateWith { say.getString(it) }, null,
                toggle = last && o.optBoolean("sw"), app = x.optString("a").ifEmpty { null }, icon = x.optBoolean("i"), web = x.optString("w").ifEmpty { null }))
        }
        if (steps.isEmpty()) return null
        val title = o.optString("t")
        return Guide("learned", mapOf("en" to title), mapOf("en" to "Well done!", "ny" to "Zabwino!", "bem" to "Nawamya!"), steps, emptyList(),
            doneWhen = "last_tap").let { Tidy.guide(it) }   // v0.181: also the ones shared before
    }

    fun find(c: Context, goal: String): Guide? {
        val k = key(goal); if (k.isEmpty()) return null
        val a = all(c)
        for (i in a.length() - 1 downTo 0) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optString("k") == k && usable(o.optString("by"), o.optInt("v"))) return guideOf(o)
        }
        return null
    }

    fun recent(c: Context, n: Int): List<Guide> {
        val a = all(c); val out = ArrayList<Guide>()
        for (i in a.length() - 1 downTo 0) { if (out.size >= n) break; a.optJSONObject(i)?.let { guideOf(it) }?.let { out.add(it) } }
        return out
    }

    fun forget(c: Context, title: String) {
        val a = all(c); val keep = JSONArray()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { if (it.optString("t") != title) keep.put(it) }
        prefs(c).edit().putString("all", keep.toString()).apply()
        Sync.pushLearned(c)
    }
}

// Teach: the person does a task once while ScreenGuide writes down the buttons they tap (GuideService). Then they
// check the steps in the app and share them; the other phone replays them with the ring, with no AI.
object Teach {
    @Volatile var on = false
    var title = ""
    val steps = ArrayList<Step>()
    var shade = false          // done in the pull-down panel (the torch)
    var lastSwitch = false
    var skipped = 0            // taps left out: they looked personal (numbers, emails) or were in a money app
    private var typed = ""     // what was typed in a box, said in the next step ("Type “ECZ results”.")

    fun reset(t: String) { title = t; steps.clear(); shade = false; lastSwitch = false; skipped = 0; typed = ""; typedWas = ""; lastBox = false; seen = 0; note = ""; asks.clear(); pageOf.clear(); webOf.clear(); backs.clear(); page = null; web = null; theWay = false; proved = false; left = emptyList() }

    // ---- v0.108 (the owner's phone, 11 Nov; he chose "work it out from the screen") ----
    // The test line of 0.101 proved it: "0 taps seen" through Search, Drive, +, Scan, the camera button and Next. The phone
    // only reports taps on old-style buttons; newer screens (Drive, the camera, the home screen) report none. So when the
    // screen changes and no tap was reported, ScreenGuide writes down what it can be sure of:
    // - an app opened from the home screen: "Tap Drive";
    // - the new page is named like exactly one button of the page before: that button ("Display" opens "Display").
    // What it cannot tell becomes a step marked "?", and the review page asks "What did you tap here?" with the buttons
    // that were on that screen. A "?" never answered is left out of the guide. ScreenGuide still never taps anything.
    const val ASK = "?"
    // v0.118 (the owner's phone, 12 Nov, "How to use the past papers app"): step 3, "Type English, then tap English", was
    // a button inside Past Papers ZM; on the app list the guide skipped to it and rang the "English" dictionary app. Each
    // step now keeps where it was taught (at), and a guide only looks for it there.
    const val HOME = "home"
    var at: String? = null
    val asks = HashMap<Step, List<String>>()                    // a "?" step -> the buttons that were on that screen
    fun isAsk(s: Step) = s.match == listOf(ASK)
    private fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    // ---- v0.181 ----
    // The website's page each step was on (TeachWeb.key), and where they went back with the phone's own back button: what they did there first was not the task
    var page: String? = null
    // ---- v0.182 (the owner, 29 Dec, plan A): the address each step's page has (TeachWeb.direct), so that the guide opens the page itself, and nobody has to find it with
    // Google, where everyone sees other things. theWay: the maker wants the way there shown instead. proved: followed to the end, as it is now.
    var web: String? = null; private val webOf = java.util.IdentityHashMap<Step, String>(); var theWay = false; var proved = false
    // The step the guide opens the page at: the first one on a website, when all before it was only the way there
    fun opensAt(real: List<Step> = steps.filter { !isAsk(it) }): Int? {
        val i = real.indexOfFirst { webOf[it] != null }; if (i < 0) return null
        return i.takeIf { real.take(i).all { s -> s.app == null || s.app == HOME || s.app == real[i].app } }
    }
    fun opens(): Pair<Int, String>? { val real = steps.filter { !isAsk(it) }; return opensAt(real)?.let { it to webOf[real[it]]!! } }
    private fun placed(s: Step) { page?.let { pageOf[s] = it }; web?.let { webOf[s] = it }; proved = false }
    private val pageOf = java.util.IdentityHashMap<Step, String>(); private val backs = ArrayList<Pair<Int, String>>()
    private fun swap(i: Int, s: Step) { pageOf.remove(steps[i])?.let { pageOf[s] = it }; webOf.remove(steps[i])?.let { webOf[s] = it }; steps[i] = s; proved = false }
    fun wentBack(to: String) { backs.add(steps.size to to); note = "went back" }
    // Steps left out when they tap Done: names that are no words, and a try that went wrong. "Put them back" is on the review page.
    var left: List<Pair<Int, Step>> = emptyList(); private set
    fun tidy() {
        val out = java.util.TreeSet<Int>()
        for ((i, p) in backs) { val j = (0 until minOf(i, steps.size)).lastOrNull { pageOf[steps[it]] == p } ?: continue; if (i - j <= 6) out.addAll(j until minOf(i, steps.size)) }
        for (round in 1..5) {
            val on = steps.indices.filter { it !in out }
            val d = Tidy.detour(on.map { steps[it].match.first() }, on.map { pageOf[steps[it]] }); if (d.isEmpty()) break
            d.forEach { out.add(on[it]) }
        }
        if (out.isEmpty() || out.size >= steps.size) { left = emptyList(); return }
        left = out.map { it to steps[it] }; out.descendingSet().forEach { steps.removeAt(it) }; backs.clear()
    }
    fun putBack() { proved = false; for ((i, s) in left) steps.add(minOf(i, steps.size), s); left = emptyList() }
    fun leftText() = if (left.size == 1) "I left out 1 step: you went back and tried again" else "I left out ${left.size} steps: you went back and tried again"
    // The step just written down, as the red bar shows it (the owner, 29 Dec: "asking to save step ... so that no incorrect step is recorded")
    fun lastSays(): String? = steps.lastOrNull()?.let { s -> "${steps.size}. " + if (isAsk(s)) "What did you tap?" else s.say["en"] ?: "" }
    // They typed and used the go key: no button says it. true: there is a step for it now
    fun typing() = typed.isNotEmpty()
    fun typedNow() = typed
    fun entered(): Boolean {
        val t = typed; typed = ""; typedWas = ""; if (t.isEmpty()) return false
        val go = "then tap the go key on the keyboard."; val box = steps.lastOrNull()?.takeIf { lastBox && !isAsk(it) }
        val q = "\u201C$t\u201D"
        if (box != null) swap(steps.size - 1, Step(box.match, mapOf("en" to if (personal(t)) "Tap \u201C${box.match.first()}\u201D, type yours, $go" else "Tap the box, type $q, $go"), null, app = box.app))
        else if (personal(t) || steps.size >= 25) return false
        else { val s = Step(listOf(t), mapOf("en" to "Type $q, $go"), null, app = at); steps.add(s); placed(s); lastBox = false }
        note = "recorded, with the go key"; return true
    }
    // A drop-down list closed and shows another thing: two taps for sure, whatever the phone said of them
    fun picked(from: String, to: String): Boolean {
        for (n in 1..2) steps.lastOrNull()?.takeIf { isAsk(it) || key(it.match.first()) == key(to) || key(it.match.first()) == key(from) }?.let { remove(steps.size - 1) }
        val a = tap(from, false); val b = tap(to, false); if (a || b) note = "worked out, a list to choose from"; return a || b
    }
    fun opened(app: String): Boolean = tap(app, false).also { if (it) note = "worked out, $app opened" }
    // v0.119 (the same test): Drive was opened from the home screen's Search, which is a screen of its own on Infinix, so
    // "Drive opened" was not worked out (it became a question). An app opened from the home screen or from a search screen
    // is a tap on its icon. Not an app opening another (Drive opens Google's scanner).
    fun openedFrom(was: String, wasHome: Boolean) = wasHome || was.contains("search", true) || was.contains("launcher", true)
    // v0.148 (the owner's Teach test, 9 Dec, "How to scan documents using Google drive"): he typed "Drive" in the phone's
    // app search and tapped it. Drive showed its "Google Workspace" picture first; the screen check ran then and still read
    // the search screen ("nothing changed"), and Drive's first words were taken in quietly as "the screen before". So the
    // change of app was never seen, and opening Drive became "What did you tap here?". Another app now in front is a new
    // screen to check, never taken in quietly. The keyboard and the phone's own panel are not apps opened.
    fun newApp(before: String, front: String): Boolean = before.isNotEmpty() && front.isNotEmpty() && front != before &&
        !front.contains("systemui", true) && !front.contains("inputmethod", true)
    // v0.121 (the owner's phone, 12 Nov, his taught "How to scan a document using Google drive" on 0.120): the Drive step
    // was kept as taught in that Search app, so on the home screen itself the guide never looked for the Drive icon. A
    // launcher's or the phone's own search screen counts as home: when a step is kept, and when it is looked for. Not the
    // Google app (com.google…quicksearchbox): an app of its own, with its own buttons.
    fun homeLike(pkg: String, isHome: Boolean) = pkg.isNotEmpty() &&
        (isHome || pkg.contains("launcher", true) || (pkg.contains("search", true) && !pkg.startsWith("com.google.")))
    fun where(pkg: String, isHome: Boolean) = if (homeLike(pkg, isHome)) HOME else pkg
    // v0.161 (the owner's phone, 23 Dec, "How to use the past papers app", posted in Shared tasks): the guide skipped step 1,
    // "Type “Pap”, then tap “Past Papers ZM”.", because step 2's "Search" (inside that app) is also a word on the list of
    // all apps. It then rang the "English" dictionary, and went on inside it. That task was taught before steps kept their
    // app (0.118). Every task is taught from the home screen, so the step that opens the app shows where the others are:
    // the first step named like an app on this phone, at the start or after the phone's own Search. Up to it: the home
    // screen. After it: inside that app. Named like no app here, but typed for ("Type …, then tap …"): the steps after it
    // are at least never on the home screen (INSIDE). Tasks that know their apps, and others: as they are.
    const val INSIDE = "inside"
    private val typedFor = Regex("^type .+, then tap ", RegexOption.IGNORE_CASE)
    fun typedThenTap(say: String?) = say != null && typedFor.containsMatchIn(say)
    fun placed(g: Guide, appNamed: (String) -> String?): Guide {
        if (g.placed || g.shade || g.steps.size < 2 || g.steps.any { it.app != null }) return g
        for (i in 0 until minOf(3, g.steps.size - 1)) {
            val w = g.steps[i].match.firstOrNull()?.takeIf { !it.startsWith("@") } ?: return g
            val pkg = appNamed(w)
            if (pkg != null || typedThenTap(g.steps[i].say["en"])) {
                val steps = g.steps.mapIndexed { k, s ->
                    val at = if (k > i) pkg ?: INSIDE else if (pkg != null) HOME else null
                    Step(s.match, s.say, s.audio, s.toggle, s.skipIn, s.titles, at, s.icon, s.web)
                }
                return Guide(g.id, g.title, g.done, steps, g.keywords, g.doneWhen, g.hint, g.by, g.about, g.shade, placed = true)
            }
            if (!FindApp.isSearchBox(w)) return g
        }
        return g
    }
    // The one button of the old screen that the new screen is named after, or null (none, or more than one)
    fun guess(oldButtons: List<String>, newTitles: List<String>): String? {
        val t = newTitles.map { key(it) }.filter { it.length >= 3 }.toSet()
        val hits = oldButtons.mapNotNull { usable(it) }.filter { key(it) in t && !personal(it) }.distinctBy { key(it) }
        return hits.singleOrNull()
    }
    fun workedOut(word: String): Boolean = tap(word, false).also { if (it) note = "worked out, the new page is named \u201C$word\u201D" }
    // v0.119 (the owner's Teach test of 0.118, 12 Nov): "one ? at a time" lost steps. Through Drive's +, Scan, the camera
    // and Next only one question was kept, so the guide had nothing for them. Now every new screen gets its own question;
    // only the same screen twice in a row is asked once.
    fun unknown(buttons: List<String>): Boolean {
        val names = buttons.mapNotNull { usable(it) }.map { Tidy.word(it) }.filter { it.length <= (if (page != null) 50 else 30) && !personal(it) && !Tidy.nothing(it) }.distinctBy { key(it) }.take(12)
        if (steps.size >= 25) return false
        steps.lastOrNull()?.takeIf { isAsk(it) }?.let { last -> if (asks[last] == names && (at == null || last.app == at)) return false }
        val st = Step(listOf(ASK), mapOf("en" to "What did you tap here?"), null, app = at)
        asks[st] = names
        steps.add(st); placed(st); lastSwitch = false; lastBox = false
        note = "could not tell what was tapped, will ask"
        return true
    }
    // ---- v0.169 (the owner's phone, 28 Dec, he taught "How to upload content on YouTube"): of ten steps, five were "What did you tap
    // here?". Two of those were no taps at all: a page that filled up after Create, and the picture picker, which came up 2.3 seconds
    // after a tap the phone HAD reported. The others could be known: the page before had one button that sends it off, and the new page
    // says "Preparing 10%"; a big video became small; the picker closed. And "Tap “0:40”" is his own video: nobody else has it. ----
    const val SLOW_MS = 3500L; const val SLOW_APP_MS = 6000L; const val FILL_MS = 6000L
    // The phone reported a tap this long ago: is this new page what it opened? used: that tap has explained a page already
    fun explains(ago: Long, otherApp: Boolean, used: Boolean) = ago < 1500 || (!used && ago < (if (otherApp) SLOW_APP_MS else SLOW_MS))
    // The same page with more on it, and it had only a few buttons: it was still loading. (A full page that gets more is a menu: a tap.)
    fun filled(old: List<String>, now: List<String>): Boolean {
        val n = now.map { key(it) }.toSet(); val o = old.map { key(it) }.filter { it.isNotEmpty() }
        return o.size in 2..8 && n.size > o.toSet().size && o.count { it in n } >= o.size * 0.9
    }
    private val sendsOff = Regex("^(?:upload(?: short| video| now)?|post|publish|send|share now|submit)$", RegexOption.IGNORE_CASE)
    private val sentOff = Regex("^(?:uploading|preparing \\d+|processing|sending file|posting|sending|posted|published|upload complete|your (?:post|video) is)\\b", RegexOption.IGNORE_CASE)
    private val picks = Regex("^(?:done|add)(?: ?\\(\\d+\\))?$", RegexOption.IGNORE_CASE)
    const val CHOOSE = "Choose yours, then tap "
    // What was tapped for sure, when the phone did not say. pages: the buttons of each page since the last step, oldest first; now: all the
    // words of the new page; picker: the page before was the phone's own picture picker, and this one is not.
    fun sure(pages: List<List<String>>, now: List<String>, picker: Boolean): Pair<String, String?>? {
        val old = pages.lastOrNull() ?: return null; val w = now.map { it.trim().lowercase() }
        pages.reversed().firstNotNullOfOrNull { p -> p.firstOrNull { it.trim().lowercase() in setOf("minimize", "minimise") } }?.let { b ->
            if (w.none { it == b.lowercase() } && (w.any { it.endsWith("miniplayer") } || (w.any { it == "home" || it.startsWith("home,") } && "create" in w))) return b to null
        }
        if (picker) old.singleOrNull { picks.matches(it.trim()) }?.let { return it.trim() to CHOOSE }
        if (w.any { sentOff.containsMatchIn(it) }) pages.reversed().firstNotNullOfOrNull { p -> p.singleOrNull { sendsOff.matches(it.trim()) } }?.let { return it.trim() to null }
        return null
    }
    // A list to choose from is gone, with no tap reported: were they back on the page under it (not on the way to another page)?
    fun closed(list: List<String>, pages: List<List<String>>, now: List<String>): Boolean {
        val real = list.filter { usable(it) != null && !personal(it) }; if (real.isEmpty()) return false
        val n = now.map { key(it) }.toSet()
        return pages.any { p -> p != list && p.size >= 2 && p.count { key(it) in n } >= p.size * 0.6 }
    }
    fun isPicker(pkg: String) = pkg.contains("providers.media", true) || pkg.contains("photopicker", true) || pkg.contains("documentsui", true)
    fun surely(word: String, say: String?): Boolean {
        val had = steps.size
        if (!tap(word, false)) return false
        if (say != null && steps.size > had) { val s = steps.last(); swap(steps.size - 1, Step(s.match, mapOf("en" to say + "\u201C$word\u201D."), null, app = s.app)) }
        note = "worked out, \u201C$word\u201D"
        return true
    }
    // The buttons to choose from: the ones that send something off first, then the pages in their order
    fun offer(pages: List<List<String>>): List<String> = pages.flatten().distinctBy { key(it) }.let { all -> all.filter { sendsOff.matches(it.trim()) } + all.filter { !sendsOff.matches(it.trim()) } }

    // Something of the teacher's own: the length under one of their videos ("0:40"), or "Photo taken on 24 Dec…". Others tap their own.
    private val length = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$"); private val taken = Regex("^(photo|video|picture|image)\\b.{0,12}\\btaken (?:on|at)\\b", RegexOption.IGNORE_CASE)
    // Not in a clock or a calendar: "6:30" is a time there.
    fun own(word: String?, app: String? = null): String? = when { word == null || app != null && (app.contains("clock", true) || app.contains("calendar", true) || app.contains("alarm", true)) -> null; length.matches(word.trim()) -> "Tap the video you want."
        else -> taken.find(word.trim())?.let { if (it.groupValues[1].equals("video", true)) "Tap the video you want." else "Tap the photo you want." } }
    // What to say with no ring, on a page where the person chooses their own; null: not here. In the picture picker, until its
    // button is there ("Choose yours, then tap “Done”."); on a page with other lengths ("0:29"), for a step taught on "0:40".
    fun theirs(s: Step, words: List<String>): String? {
        val w = s.match.singleOrNull()?.trim() ?: return null; val now = words.map { it.trim() }; val say = s.say["en"] ?: ""
        if (say.startsWith(CHOOSE)) return if (now.none { it.equals(w, true) } && now.any { taken.containsMatchIn(it) }) say else null
        val o = own(w, s.app) ?: return null
        return if (now.any { if (length.matches(w)) length.matches(it) else taken.containsMatchIn(it) }) o else null
    }

    fun dropLastAsk() { steps.lastOrNull()?.takeIf { isAsk(it) }?.let { asks.remove(it); steps.removeAt(steps.size - 1) } }   // the tap came after all
    fun choices(i: Int): List<String> = steps.getOrNull(i)?.let { asks[it] } ?: emptyList()
    fun answer(i: Int, word: String): Boolean {
        val st = steps.getOrNull(i)?.takeIf { isAsk(it) } ?: return false
        val w = usable(word)?.takeIf { !personal(it) } ?: return false
        val q = "\u201C$w\u201D"
        asks.remove(st)
        val new = Step(listOf(w), mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q."), null, app = st.app)
        swap(i, new)
        return true
    }
    fun open(): Int = steps.count { isAsk(it) }
    const val UNANSWERED = "Your phone did not tell me what you tapped there. Without your answer those steps are left out, and people following the guide may get lost."

    // v0.116: a recording not yet kept, shared or thrown away is saved on the phone, so it is still there after
    // ScreenGuide closes (it was lost before). Only the steps' words: what was typed in a box is in its step, as before.
    fun pending(): String = JSONObject().put("t", title).put("shade", shade).put("st", JSONArray().apply {
        steps.forEach { s -> put(JSONObject().put("m", JSONArray(s.match)).put("s", JSONObject(s.say)).put("sw", s.toggle).apply { s.app?.let { put("a", it) }; if (s.icon) put("i", true); webOf[s]?.let { put("w", it) } }
            .apply { asks[s]?.let { put("c", JSONArray(it)) } }) }
    }).toString()
    fun restore(json: String?): Boolean {
        if (json.isNullOrEmpty() || steps.isNotEmpty() || on) return false
        return try {
            val o = JSONObject(json); val a = o.getJSONArray("st")
            reset(o.optString("t")); shade = o.optBoolean("shade")
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i); val m = x.getJSONArray("m"); val say = x.getJSONObject("s")
                val st = Step((0 until m.length()).map { m.getString(it) }, say.keys().asSequence().associateWith { say.getString(it) }, null, toggle = x.optBoolean("sw"),
                    app = x.optString("a").ifEmpty { null }, icon = x.optBoolean("i"))
                steps.add(st); x.optString("w").ifEmpty { null }?.let { webOf[st] = it }; x.optJSONArray("c")?.let { c -> asks[st] = (0 until c.length()).map { c.getString(it) } }
            }
            steps.isNotEmpty()
        } catch (e: Exception) { reset(""); false }
    }

    // ---- v0.101 (the owner's phone, 10 Nov, Infinix): a whole Drive scan was done and "Nothing was recorded" ----
    // What the phone said was tapped, when the button itself can no longer be read (the screen has already changed, as
    // after opening an app): the tap's own words. And why a tap was not written down, shown on test phones.
    var seen = 0               // taps the phone told ScreenGuide about
    var note = ""              // the last tap: recorded, or why not
    private fun usable(s: String?) = s?.let { Tidy.plain(it) }?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() && Tidy.word(it).length <= 50 }
    fun pickWord(own: String?, child: String?, eventText: String?, eventDesc: String?): String? =
        usable(own) ?: usable(child) ?: usable(eventText) ?: usable(eventDesc)
    fun barText(n: Int) = if (n == 0) "Recording. Do the task" else "Recording \u00B7 $n step" + (if (n == 1) "" else "s")
    fun testNote() = "Test phone: $seen tap" + (if (seen == 1) "" else "s") + " seen" + (if (note.isEmpty()) "" else ". Last: $note")
    // "Nothing was recorded": true words about why. No taps reported at all is the phone's side (the service has to be
    // switched off and on again); taps reported but none kept had no words, or were left out on purpose.
    fun nothing(tester: Boolean): String =
        (if (seen == 0) "Your phone did not tell ScreenGuide about any taps. Switch ScreenGuide off and on again in the phone's Accessibility settings, then tap Teach a task again."
        else "Tap Teach a task again, then tap the buttons of the task on your phone. Tap Done when you finish.") +
            (if (tester) "\n\n" + testNote() else "")
    const val NO_WORDS = "not recorded, the phone gave no words for it"
    const val MONEY = "not recorded, money apps never are"
    const val SECRET = "not recorded, a password box"

    // Where the bar goes so it never covers the box being typed in: where it is if clear, else above the box, else below it
    fun barY(barTop: Int, barH: Int, boxTop: Int, boxBottom: Int, screenH: Int, edge: Int, gap: Int): Int {
        if (barTop + barH + gap <= boxTop || barTop >= boxBottom + gap) return barTop
        val above = boxTop - barH - gap
        if (above >= edge) return above
        val below = boxBottom + gap
        return if (below + barH <= screenH - edge) below else edge
    }

    private val year = Regex("^20[0-3]\\d$")   // v0.181: "2026", chosen in a list: a year, not a code
    fun personal(w: String) = !year.matches(w.trim()) && (Regex("\\d{4,}|@|\\+\\s?\\d").containsMatchIn(w) || Numbers.has(w, 4))

    // v0.181: as a tap opens a page, the app empties the box, or puts the page's address in it, before the phone tells of the tap: what they typed is kept
    private var typedWas = ""; private var typedWasAt = 0L
    fun typedIn(text: String, now: Long = 0L) {
        val t = Tidy.plain(text).trim().take(40); val empty = t.isEmpty() || (lastBox && steps.lastOrNull()?.match?.first() == t)   // an empty box says its own name
        if (typed.isNotEmpty() && (empty || t.contains('.') && TeachWeb.isAddress(t))) { typedWas = typed; typedWasAt = now }
        typed = if (empty) "" else t
    }

    // One tap on a word. A switch says "Tap the switch for Wi-Fi". Text typed in a box goes into the box's step
    // ("Tap the box and type “ECZ results”."), or before the next tap when the box itself had no name.
    private var lastBox = false
    fun tap(word: String, isSwitch: Boolean, isBox: Boolean = false, isIcon: Boolean = false, now: Long = 0L): Boolean {
        if (typedWas.isNotEmpty()) { if (now - typedWasAt < 1500) typed = typedWas; typedWas = "" }
        val w = Tidy.word(word).trim().replace(Regex("\\s+"), " ").take(50)
        if (word.isNotBlank() && Tidy.nothing(w)) { note = NO_WORDS; return false }   // "Web View", or only an icon letter
        var before = ""
        // A suggestion under the box ("ecz results"): others get it once they have typed the whole of it
        if (Tidy.suggestion(word) != null && !personal(w)) { typed = ""; before = "\u201C$w\u201D" }
        // A number of their own: never kept, and the step says to type one
        if (typed.isNotEmpty() && personal(typed) && lastBox) steps.lastOrNull()?.let { b -> swap(steps.size - 1, Step(b.match, mapOf("en" to "Tap \u201C${b.match.first()}\u201D, then type yours."), null, app = b.app)) }
        if (typed.isNotEmpty() && !personal(typed)) {
            val q = "\u201C$typed\u201D"
            val box = steps.lastOrNull()
            if (box != null && lastBox) swap(steps.size - 1, Step(box.match, mapOf("en" to "Tap the box and type $q.",
                "ny" to "Dinani bokosi ndipo lembani $q.", "bem" to "Kandeni pa bokosi no kulemba $q."), null, app = box.app))
            else before = q
        }
        typed = ""
        if (w.isEmpty()) return false
        if (personal(w)) { skipped++; note = "not recorded, it looked personal (a number or an address)"; return false }
        if (steps.lastOrNull()?.match == listOf(w) && before.isEmpty()) { note = "the same button again, kept once"; return false }
        if (steps.size >= 25) { note = "not recorded, 25 steps is the most"; return false }
        note = "recorded"
        val q = "\u201C$w\u201D"
        val say = when {
            own(w, at) != null && before.isEmpty() && !isSwitch -> mapOf("en" to own(w, at)!!)   // v0.169
            isSwitch -> mapOf("en" to "Tap the switch for $q.", "ny" to "Dinani switchi ya $q.", "bem" to "Kandeni pa switchi ya $q.")
            before.isNotEmpty() -> mapOf("en" to "Type $before, then tap $q.", "ny" to "Lembani $before, kenako dinani $q.", "bem" to "Lembeni $before, elyo kandeni $q.")
            else -> mapOf("en" to "Tap $q.", "ny" to "Dinani $q.", "bem" to "Kandeni $q.")
        }
        steps.add(Step(listOf(w), say, null, toggle = isSwitch, app = at, icon = isIcon)); placed(steps.last()); lastSwitch = isSwitch; lastBox = isBox
        return true
    }

    fun remove(i: Int) { proved = false; if (i in steps.indices) { asks.remove(steps[i]); pageOf.remove(steps[i]); webOf.remove(steps[i]); steps.removeAt(i); if (i == steps.size) lastBox = false
        for (n in backs.indices) if (backs[n].first > i) backs[n] = backs[n].first - 1 to backs[n].second } }

    fun guide(): Guide? {
        val real = steps.filter { !isAsk(it) }   // v0.108: a "?" never answered is not a step
        if (real.isEmpty()) return null
        val open = if (theWay) null else opensAt(real)
        val st = real.mapIndexed { i, s -> Step(s.match, s.say, null, toggle = i == real.size - 1 && s.toggle, app = s.app, icon = s.icon, web = if (i == open) webOf[s] else null) }
        return Guide("taught", mapOf("en" to title), mapOf("en" to "Well done!", "ny" to "Zabwino!", "bem" to "Nawamya!"), st, emptyList(),
            if (st.last().toggle) null else "last_tap", null, null, null, shade)
    }
}

// Live help: someone the person trusts opens a link and points at this phone's screen (GuideService). Never taps.
object Live {
    @Volatile var id: String? = null
    @Volatile var key = ""
    @Volatile var url = ""
    @Volatile var helper = false
    @Volatile var lastPoint = 0
    @Volatile var started = 0L
    @Volatile var came = false      // somebody has opened the link (v0.171)
    @Volatile var ringThere = false // Ngeya 0.7: the helper's page draws the ring itself, so the picture can do without ours
    @Volatile var sameThere = false // 0.9 (server 1.30.0): the picture need not come again for our ring, and the words of a new page may come before it
    @Volatile internal var windowIs: (() -> android.graphics.Bitmap?)? = null   // for LiveGuideTest (GitHub's phone is Android 11, which cannot give the app's window alone). Always null in the app.
    @Volatile var pictures = false  // v0.177: they chose to show their screen itself, this time
    // v0.180: the panel to answer the helper is open (AnswerActivity), or was a moment ago: no picture of it, and nothing of ours in front of it
    @Volatile var panel = false; @Volatile var panelGone = 0L
    val answering get() = id != null && (panel || System.currentTimeMillis() - panelGone < LiveVoice.GONE_MS)
    val closing get() = panelGone > 0 && System.currentTimeMillis() - panelGone < LiveVoice.CLOSED_MS   // the panel may be on Android's list a moment longer: that is not "private"
    @Volatile var sending = 0L      // TapThere 0.2: they are choosing how to send the link, or sending it again: the side buttons wait
    @Volatile var shown = 0         // v0.180: the helper's newest point that is on this screen now, or whose voice has begun: their page says so at once
    fun start(i: String, k: String, u: String, pics: Boolean = false) { pictures = pics; shown = 0; sending = 0L; panelGone = 0L; key = k; url = u; lastPoint = 0; helper = false; came = false; started = System.currentTimeMillis(); id = i }
    fun message() = "Please help me with my phone. Open this link on your phone: you will see " + (if (pictures) "my screen" else "the words on my screen") + ", and you can show me where to tap. You cannot tap for me.\n$url"
    // TapThere 0.2: the same in one SMS (160 letters with the link): the long one was paid twice
    fun sms() = "Please help me with my phone. Open this link to see " + (if (pictures) "my screen" else "its words") + " and show me where to tap:\n$url"
    fun stop() { id = null; pictures = false; ScreenShare.stop(); key = ""; url = ""; helper = false; came = false; lastPoint = 0; shown = 0 }
}

// Real voices: the fixed instructions recorded by a person (on this phone, or shared by ScreenGuide for everyone).
// A prefix line ("Kandeni") is said first, then the phone reads the button's name ("Create new").
object Voices {
    class Clip(val key: String, val text: Map<String, String>, val prefix: Boolean = false)
    val clips = listOf(
        Clip("tap", mapOf("en" to "Tap", "ny" to "Dinani", "bem" to "Kandeni"), prefix = true),
        Clip("switch", mapOf("en" to "Tap the switch for", "ny" to "Dinani switchi ya", "bem" to "Kandeni pa switchi ya"), prefix = true),
        Clip("scroll", mapOf("en" to "Scroll down to find", "ny" to "Pitani pansi kuti mupeze", "bem" to "Ikeni pansi pa kusanga"), prefix = true),
        Clip("tap_here", mapOf("en" to "Tap here.", "ny" to "Dinani apa.", "bem" to "Kandeni apa.")),
        Clip("well_done", mapOf("en" to "Well done!", "ny" to "Zabwino!", "bem" to "Nawamya!")),
        Clip("pull_down", mapOf("en" to "Swipe down from the top of the screen.", "ny" to "Kokani chala pansi kuchokera pamwamba pa sikilini.",
            "bem" to "Kululeni umunwe ukufuma pa muulu wa sikilini.")),
        Clip("pull_right", mapOf("en" to "Swipe down from the top right corner of the screen.", "ny" to "Kokani chala pansi kuchokera pamwamba kumanja kwa sikilini.",
            "bem" to "Kululeni umunwe ukufuma pa muulu ku kulyo kwa sikilini.")),
        Clip("pull_more", mapOf("en" to "Swipe down once more to see all the buttons.", "ny" to "Kokaninso pansi kuti muone mabatani onse.",
            "bem" to "Kululeni na kabili pa kumona amabatani yonse.")),
        Clip("help_hint", mapOf("en" to "Tap Help if you get stuck.", "ny" to "Dinani Help mukavutika.", "bem" to "Kandeni Help nga mwafilwa.")))

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

    // Which recording says this sentence, as (clip key, button name to read after it, or null). has: is it recorded?
    fun matchText(lang: String, text: String, has: (String) -> Boolean): Pair<String, String?>? {
        val t = text.trim()
        for (cl in clips) {
            val ct = cl.text[lang] ?: continue
            if (!has(cl.key)) continue
            if (!cl.prefix) { if (norm(t) == norm(ct)) return cl.key to null; continue }
            if (!t.startsWith("$ct ")) continue
            val rest = t.removePrefix(ct).trim().trimEnd('.', '!')
            // A button name: in quotes, or a short name with a capital ("Settings"). Never a sentence in Bemba
            // ("Kandeni ukupyunga Wi-Fi" is read whole by the phone instead).
            val quoted = Regex("^[\u201C\"](.+)[\u201D\"]$").find(rest)?.groupValues?.get(1)
            val name = quoted ?: rest.takeIf { r -> r.isNotEmpty() && r.split(" ").size <= 3 && r.first().isUpperCase() }
            if (!name.isNullOrBlank()) return cl.key to name
        }
        return null
    }

    fun mine(c: Context, lang: String, key: String) = java.io.File(c.filesDir, "voice/mine_${lang}_$key.m4a")
    fun pack(c: Context, lang: String, key: String) = java.io.File(c.filesDir, "voice/pack_${lang}_$key.m4a")
    // Your own recording wins over the shared one.
    fun file(c: Context, lang: String, key: String): java.io.File? =
        mine(c, lang, key).takeIf { it.length() > 200 } ?: pack(c, lang, key).takeIf { it.length() > 200 }
    fun match(c: Context, lang: String, text: String): Pair<java.io.File, String?>? {
        val m = matchText(lang, text) { k -> file(c, lang, k) != null } ?: return null
        return (file(c, lang, m.first) ?: return null) to m.second
    }
}

// When the app crashes: keep where in its own code it went wrong (never what was on screen; numbers and emails are
// removed from the message), and send it the next time ScreenGuide opens. Shows in the owner report on the server.
object Crash {
    @Volatile private var installed = false
    fun install(c: Context) {
        if (installed) return
        installed = true
        val app = c.applicationContext
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { app.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().putString("trace", text(e)).putString("where", t.name.take(40)).commit() }
            catch (_: Throwable) {}
            before?.uncaughtException(t, e)
        }
    }

    fun clean(msg: String) = msg.replace(Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+"), "[email]").let { Numbers.hide(it, "#") }.take(160)

    // "java.lang.IllegalStateException: ...", then "    at zm.screenguide.GuideService.refresh(GuideService.kt:301)" lines.
    fun text(e: Throwable): String {
        val sb = StringBuilder()
        var x: Throwable? = e
        var depth = 0
        // Down to the first cause: 4 Nov (#26) the report stopped 3 causes deep, before the class that was really missing.
        while (x != null && depth < 8) {
            val msg = clean(x.message ?: "")
            sb.append(if (depth == 0) "" else "Caused by: ").append(x.javaClass.name).append(if (msg.isNotEmpty()) ": $msg" else "").append('\n')
            for (f in x.stackTrace.take(if (depth == 0) 25 else 4))
                sb.append("    at ").append(f.className).append('.').append(f.methodName).append('(').append(f.fileName ?: "?").append(':').append(f.lineNumber).append(")\n")
            x = x.cause; depth++
        }
        return sb.toString().take(6000)
    }

    // A crash that was caught (the app stayed open): kept and sent the same way, so it still reaches the AI fixer.
    fun keep(c: Context, e: Throwable, where: String) {
        try { c.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().putString("trace", text(e)).putString("where", where.take(40)).commit() }
        catch (_: Throwable) {}
        sendPending(c)
    }

    // The next time the app opens: send it, then forget it.
    fun sendPending(c: Context) {
        val p = c.getSharedPreferences("crash", Context.MODE_PRIVATE)
        val trace = p.getString("trace", null) ?: return
        val where = p.getString("where", "") ?: ""
        val version = (if (App.help) App.name + " " else "") + try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        val id = Server.installId(c)
        Thread { if (Server.crash(trace, version, where, id)) p.edit().remove("trace").remove("where").apply() }.start()
    }
}

// Counters kept on the phone only, for the pilot. No screen words, no names.
object Stats {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("stats", android.content.Context.MODE_PRIVATE)
    fun inc(c: android.content.Context, key: String) { val p = prefs(c); p.edit().putInt(key, p.getInt(key, 0) + 1).apply() }
    // The last few questions that got a thumbs-down, on this phone only, so the pilot can show what to fix.
    fun remember(c: android.content.Context, key: String, text: String) {
        if (Guides.incognito) return
        val p = prefs(c)
        val arr = try { JSONArray(p.getString("r_$key", "[]")) } catch (e: Exception) { JSONArray() }
        arr.put(text.take(80))
        val keep = JSONArray()
        for (i in maxOf(0, arr.length() - 8) until arr.length()) keep.put(arr.getString(i))
        p.edit().putString("r_$key", keep.toString()).apply()
    }
    fun dump(c: android.content.Context): String {
        val p = prefs(c)
        val counts = listOf("questions", "started", "finished", "stopped", "stuck", "ai_steps", "screen_pictures", "thumbs_up", "thumbs_down")
            .joinToString("\n") { "$it: ${p.getInt(it, 0)}" }
        val bad = try { JSONArray(p.getString("r_bad", "[]")) } catch (e: Exception) { JSONArray() }
        if (bad.length() == 0) return counts
        return counts + "\nRecent thumbs-down questions:\n" + (0 until bad.length()).joinToString("\n") { "- " + bad.getString(it) }
    }
}
