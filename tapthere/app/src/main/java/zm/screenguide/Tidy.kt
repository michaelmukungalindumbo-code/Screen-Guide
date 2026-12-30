package zm.screenguide

// v0.181 (the owner's phone, 29 Dec, he taught "How to check ECZ results" and shared it): steps that nobody else could follow. An odd sign before "Search"
// (a letter of the website's own icon font: a box on his phone, something like Chinese on his tablet), "ecz results Refine: ecz results", "Web View", and
// his first try, which found nothing, with the way back. Guides shared before are mended too, as they are opened. Plain rules, without Android.
object Tidy {
    private val iconLetters = Regex("[\\uE000-\\uF8FF\\uFFFC\\uFFFD\\u200B\\u200E\\u200F\\u2060\\uFEFF]|[\\uDB80-\\uDBFF][\\uDC00-\\uDFFF]")
    fun plain(s: String): String = if (iconLetters.containsMatchIn(s)) iconLetters.replace(s, " ").replace(Regex("\\s+"), " ").trim() else s

    // Chrome's own name for a suggestion under the box: "ecz results Refine: ecz results"
    private val refine = Regex("^(.{2,}?)[,.]? Refine: .+$", RegexOption.IGNORE_CASE)
    fun suggestion(w: String): String? = refine.find(plain(w))?.groupValues?.get(1)?.trim()
    fun word(w: String): String = plain(w).let { p -> refine.find(p)?.groupValues?.get(1)?.trim() ?: p }
    // The phone's name for a part of the screen, not a word on it
    private val parts = setOf("web view", "webview", "unlabelled", "unlabeled", "unlabelled button", "null")
    fun nothing(w: String): Boolean = plain(w).lowercase().let { it.isEmpty() || it in parts }

    // What a step says, with its words mended
    private val quoted = Regex("\u201C([^\u201D]*)\u201D")
    fun say(s: String): String {
        val one = quoted.findAll(s).toList()
        if (one.size == 1 && s.startsWith("Tap ")) suggestion(one[0].groupValues[1])?.let { return typeIt(it)["en"]!! }
        return quoted.replace(s) { "\u201C" + word(it.groupValues[1]) + "\u201D" }
    }
    fun typeIt(w: String): Map<String, String> { val q = "\u201C$w\u201D"; return mapOf("en" to "Type $q, then tap $q.", "ny" to "Lembani $q, kenako dinani $q.", "bem" to "Lembeni $q, elyo kandeni $q.") }

    // v0.182 (the owner's phone, 29 Dec): "Type “ecz results”, then tap “ecz results”.": it was typed, and the list under the box had every other suggestion but that
    // one: everyone sees another list. The key on the keyboard does the same on every phone. Not on the home screen: there it is an app's icon.
    private val same = Regex("^Type \u201C([^\u201D]+)\u201D, then tap \u201C([^\u201D]+)\u201D\\.$")
    const val KEY = "then tap the search key on the keyboard."
    fun byKey(s: Step): Step {
        val m = same.find(s.say["en"] ?: "") ?: return s; if (s.app == null || s.app == Teach.INSIDE || s.app == Teach.HOME || Teach.homeLike(s.app, false)) return s
        fun k(w: String) = w.lowercase().filter { it.isLetterOrDigit() }
        if (k(m.groupValues[1]) != k(m.groupValues[2])) return s
        return Step(s.match, mapOf("en" to "Type \u201C${m.groupValues[1]}\u201D, $KEY"), s.audio, s.toggle, s.skipIn, s.titles, s.app, s.icon, s.web)
    }

    // A guide someone taught, before it is shown or started
    fun guide(g: Guide): Guide {
        val steps = g.steps.filter { s -> s.match.any { !nothing(it) } }.map { s ->
            val m = s.match.map { word(it) }.filter { !nothing(it) }
            if (m == s.match && s.say.values.none { iconLetters.containsMatchIn(it) }) s
            else Step(m, if (s.match.any { suggestion(it) != null } && s.say["en"]?.startsWith("Tap ") == true) typeIt(m.first()) else s.say.mapValues { say(it.value) }, s.audio, s.toggle, s.skipIn, s.titles, s.app, s.icon, s.web)
        }
        val left = detour(steps.map { it.match.first() }, null).let { l -> if (steps.any { it.web != null } && l.any { steps[it].web != null }) emptySet() else l }; val kept = steps.filterIndexed { i, _ -> i !in left }.map { byKey(it) }
        if (kept.isEmpty() || kept == g.steps) return g
        return Guide(g.id, g.title, g.done, kept, g.keywords, g.doneWhen, g.hint, g.by, g.about, g.shade, g.placed)
    }

    // Only the words of its steps, as the page of a shared task shows them
    fun says(says: List<String>): List<String> = guide(Guide("says", emptyMap(), emptyMap(), says.map { t -> Step(listOf(quoted.findAll(t).lastOrNull()?.groupValues?.get(1) ?: t), mapOf("en" to t), null) }, emptyList())).steps.map { it.say["en"] ?: "" }

    // They tried, it went wrong, they went back and did it again: only one of the two tries is the task. Which steps to leave out (empty: none).
    // words: the steps' words, Teach.ASK for one nobody knows; pages: the page each was on, when known. The try to keep has all the words of the other; if both have, the
    // later one, which worked, unless it has more unknown steps.
    private val back = Regex("^(?:\\W*)(?:back(?: to .{1,30})?|go back|try again|new search|search again|return(?: to .{1,30})?|navigate up)(?:\\W*)$", RegexOption.IGNORE_CASE)
    fun detour(words: List<String>, pages: List<String?>?): Set<Int> {
        fun k(i: Int) = words[i].lowercase().filter { it.isLetterOrDigit() }
        for (b in 1 until words.size - 1) {
            if (!back.matches(words[b])) continue
            val page = pages?.getOrNull(b + 1)
            val j = (0 until b).firstOrNull { if (page != null) pages[it] == page else k(it) == k(b + 1) && words[it] != Teach.ASK } ?: continue
            if (j == 0 && page == null) continue
            val first = (j until b).toList(); val named = first.map { k(it) }.toSet()
            var e = b + 1
            while (e + 1 < words.size && !back.matches(words[e + 1]) && (if (page != null) pages.getOrNull(e + 1) == page else k(e + 1) in named)) e++
            val again = (b + 1..e).toList()
            fun known(l: List<Int>) = l.filter { words[it] != Teach.ASK }.map { k(it) }.toSet()
            fun asks(l: List<Int>) = l.count { words[it] == Teach.ASK }
            val a = known(first); val c = known(again)
            val dropFirst = c.containsAll(a); val dropAgain = a.containsAll(c)
            return when {
                dropFirst && (!dropAgain || asks(again) <= asks(first)) -> (j..b).toSet()
                dropAgain -> (b..e).toSet()
                else -> continue
            }
        }
        return emptySet()
    }
}
