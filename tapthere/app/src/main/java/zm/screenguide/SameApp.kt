package zm.screenguide

// v0.176 (the owner's phone, 29 Dec, a shared guide: "Tap “Gallery”." for half a minute, with "AI Gallery" on the screen, and even after he had
// opened it himself): the guide was made on a phone that calls the app Gallery. Phone makers have their own gallery, messages, files and clock,
// with names and packages of their own. When a taught or shared guide starts, the step that opens such an app gets the name it has on THIS phone,
// and the steps inside it know the app by its package here. Only when the guide's own app is not on this phone; the saved guide stays as made.
object SameApp {
    // names: what phone makers call it, the usual ones first. pkg: how its package is recognised on a phone that is not here.
    private class Kind(val names: List<String>, val pkg: Regex)
    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val kinds = listOf(
        Kind(listOf("Gallery", "AI Gallery", "Photo Gallery", "Photos", "Google Photos", "Album", "Albums", "Pictures"), rx("gallery|apps\\.photos$|\\.album$")),
        Kind(listOf("Messages", "Messaging", "Message", "SMS", "Text messages"), rx("\\.mms$|apps\\.messaging$|android\\.messaging$|smsmessage")),
        Kind(listOf("Phone", "Dialer", "Call", "Calls", "Telephone"), rx("dialer")),
        Kind(listOf("Contacts", "People", "Phonebook", "Phone book"), rx("\\.contacts$")),
        Kind(listOf("Files", "My Files", "File Manager", "Files by Google", "File Explorer", "Files Go"), rx("myfiles$|filemanager|nbu\\.files$|fileexplorer")),
        Kind(listOf("Clock", "Alarm", "Alarms", "Alarm clock"), rx("deskclock|clockpackage|\\.clock$|alarmclock")),
        Kind(listOf("Calculator", "Calc"), rx("calculator")),
        Kind(listOf("Calendar", "Google Calendar"), rx("\\.calendar$")),
        Kind(listOf("Camera", "AI Camera", "AI CAM"), rx("\\.camera\\d*$|googlecamera")),
        Kind(listOf("Recorder", "Voice Recorder", "Sound Recorder", "Recordings", "Voice memos"), rx("recorder|voicenote")),
        Kind(listOf("Notes", "Notepad", "Samsung Notes", "Note", "Memo", "Keep Notes", "Google Keep"), rx("\\.notes?$|notepad|\\.memo$|android\\.keep$")),
        Kind(listOf("Chrome", "Google Chrome", "Internet", "Samsung Internet", "Browser", "Web browser"), rx("android\\.chrome$|sbrowser|\\.browser$")))
    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    // The app here that does the work of the one named w, as (name, package). apps: (name, package) of the apps with an icon.
    private fun local(k: Kind, w: String, apps: List<Pair<String, String>>): Pair<String, String>? {
        val n = norm(w)
        val mine = k.names.mapNotNull { x -> apps.firstOrNull { norm(it.first) == norm(x) } }
        return (if (n.length >= 4) mine.firstOrNull { norm(it.first).contains(n) || n.contains(norm(it.first)) } else null) ?: mine.firstOrNull()
    }
    private fun named(w: String) = kinds.firstOrNull { k -> k.names.any { norm(it) == norm(w) } }
    private fun packed(p: String) = kinds.firstOrNull { it.pkg.containsMatchIn(p) }
    // v0.182 (the owner's phone, 29 Dec, his taught "How to empty y…": "Type “File”, then tap “Files by Google”." all the way down the list of apps,
    // past Files): Android has two names for an app, the one under its icon and the app's own, which the phone's Search and App info show. The list
    // of apps has both, so "Files by Google" counted as an app that is here, and stayed. What is looked for is the name under the icon.
    // icons: (name under the icon, package). other: the name it goes by elsewhere, for an app with more than one icon.
    fun iconOf(pkg: String, other: String, icons: List<Pair<String, String>>): String? {
        val its = icons.filter { it.second == pkg }.map { it.first }.distinct(); val o = norm(other)
        return its.firstOrNull { norm(it) == o } ?: its.singleOrNull() ?: its.firstOrNull { n -> norm(n).let { it.isNotEmpty() && (o.contains(it) || it.contains(o)) } } ?: its.firstOrNull()
    }
    // w is an app's own name, not one under an icon: the name under that app's icon. null: it is under an icon, or no app's name.
    private fun iconFor(w: String, apps: List<Pair<String, String>>, icons: List<Pair<String, String>>): String? =
        if (icons.any { norm(it.first) == norm(w) }) null
        else apps.filter { norm(it.first) == norm(w) }.map { it.second }.distinct().singleOrNull()?.let { iconOf(it, w, icons) }?.takeIf { norm(it) != norm(w) }

    private fun app(a: String?) = a != null && a != Teach.HOME && a != Teach.INSIDE && !Teach.homeLike(a, false)

    fun here(g: Guide, apps: List<Pair<String, String>>, icons: List<Pair<String, String>> = apps): Guide {
        if (g.shade || g.steps.size < 2 || apps.isEmpty()) return g
        val installed = apps.map { it.second }.toSet()
        fun word(i: Int) = g.steps[i].match.firstOrNull()?.takeIf { !it.startsWith("@") && it != Teach.ASK }
        fun onPhone(w: String) = icons.any { norm(it.first) == norm(w) }
        val moved = HashMap<String, String>()          // a package of the maker's phone -> the one here
        val names = HashMap<Int, String>()             // a step that taps an app's icon -> its name here
        for (i in g.steps.indices) if (g.steps[i].app == Teach.HOME) word(i)?.let { iconFor(it, apps, icons) }?.let { names[i] = it }   // v0.182
        fun work(k: Kind, w: String) = local(k, w, apps)?.let { (n, p) -> (if (onPhone(n)) n else iconOf(p, n, icons) ?: n) to p }
        for (j in g.steps.indices) {
            val p = g.steps[j].app; if (!app(p) || p!! in moved) continue
            // The icon that opened it: the last step on the home screen before it
            val i = (j - 1).takeIf { it >= 0 && g.steps[it].app == Teach.HOME }; val w = i?.let { word(it) }
            if (p in installed) {   // the same app under another name (another language, or "Files by Google" for "Files")
                val here = iconOf(p, w ?: "", icons) ?: apps.first { it.second == p }.first
                if (w != null && !onPhone(w) && !p.contains("quicksearchbox") && (named(w) != null || norm(here).contains(norm(w)) || norm(w).contains(norm(here)))) names[i!!] = here
                continue
            }
            val to = (packed(p) ?: w?.let { named(it) })?.let { work(it, w ?: "") } ?: continue
            moved[p] = to.second; if (w != null && norm(w) != norm(to.first)) names[i!!] = to.first
        }
        // Made before steps kept their app: the first step, or the one after the phone's own Search, is the app's icon
        if (g.steps.all { it.app == null }) {
            val i = g.steps.indices.firstOrNull { k -> word(k)?.let { !FindApp.isSearchBox(it) } != false }
            val w = i?.takeIf { it <= 1 && it < g.steps.size - 1 }?.let { word(it) }
            if (w != null && !onPhone(w)) (iconFor(w, apps, icons) ?: named(w)?.let { work(it, w) }?.first)?.let { names[i] = it }
        }
        if (moved.isEmpty() && names.isEmpty()) return g
        val steps = g.steps.mapIndexed { i, s ->
            val to = names[i]; val at = moved[s.app] ?: s.app
            if (to == null) Step(s.match, s.say, s.audio, s.toggle, s.skipIn, s.titles, at, s.icon, s.web)
            // The app's own name stays as the second one to look for: it is what the phone's Search shows
            else Step(listOf(to) + s.match.take(1).filter { w -> apps.any { norm(it.first) == norm(w) && it.second in icons.filter { i -> i.first == to }.map { i -> i.second } } }, s.say.mapValues { (_, v) -> say(v, s.match.first(), to) }, null, s.toggle, s.skipIn, s.titles, at, s.icon, s.web)
        }
        return Guide(g.id, g.title, g.done, steps, g.keywords, g.doneWhen, g.hint, g.by, g.about, g.shade, g.placed)
    }

    // "Tap “Gallery”." is "Tap “AI Gallery”." here; "Type “My f”, then tap “My Files”." types what finds the app here
    private val typed = Regex("^(Type|Lembani|Lembeni) [\u201C\"]?(.+?)[\u201D\"]?,")
    fun say(s: String, from: String, to: String): String {
        val t = s.replace("\u201C$from\u201D", "\u201C$to\u201D").replace("\"$from\"", "\"$to\"")
        return typed.replace(t) { m -> if (to.contains(m.groupValues[2], true)) m.value else m.value.replace(m.groupValues[2], to) }
    }

    // The guide's app is not on this phone, and nothing here does its work. maker: it came with another kind of phone, so no store has it.
    private val made = rx("^com\\.(sec|samsung|transsion|miui|xiaomi|huawei|hihonor|oppo|coloros|vivo|bbk|realme|oneplus|motorola|android)\\.")
    fun missing(name: String, pkg: String) = "\u201C$name\u201D is not on this phone, and this guide needs it. " +
        if (made.containsMatchIn(pkg)) "It was made on another kind of phone." else "Get it from the Play Store, then start this guide again."
    // At a step on the home screen: the package of the app it opens, when that app is not here
    fun notHere(apps: List<String?>, now: Int, hasIcon: (String) -> Boolean): String? =
        if (apps.getOrNull(now) != Teach.HOME) null else apps.getOrNull(now + 1)?.takeIf { app(it) && StepNav.realApp(it!!, "") { true } && !hasIcon(it) }
}
