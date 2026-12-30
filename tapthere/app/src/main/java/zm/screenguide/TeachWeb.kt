package zm.screenguide

// v0.181 (the owner's phone, 29 Dec, "How to check ECZ results"): on a website the phone does not say which link was tapped, or says it when the page is gone and its
// words with it. The search result he tapped was in no step, and nobody asked. But every link carries its address, and the browser shows the address of the page that
// opened: the link that leads there is the one. Plain rules, without Android; what is on the page is read in GuideService (webPage).
object TeachWeb {
    class Link(val word: String, val url: String?, val button: Boolean)
    // url: as the browser shows it, "" when its bar is out of sight. picks: what each drop-down list on the page shows now.
    class Page(val title: String, val url: String, val links: List<Link>, val picks: List<String>)

    private val scheme = Regex("^https?://", RegexOption.IGNORE_CASE)
    private fun open(u: String): String = try { java.net.URLDecoder.decode(u, "UTF-8") } catch (_: Exception) { u }
    // A link of a search engine goes through its own address first: "https://www.google.com/url?q=https://..."
    private val through = Regex("^https?://[^/]+/(?:url|l|link)/?\\?(?:.*&)?(?:q|url|uddg|u)=(https?[^&]+)", RegexOption.IGNORE_CASE)
    fun target(u: String): String = through.find(u.trim())?.let { open(it.groupValues[1]) } ?: u.trim()
    fun path(u: String): String = target(u).replace(scheme, "").removePrefix("www.").substringBefore('#').substringBefore('?').trimEnd('/').lowercase()
    fun host(u: String): String = path(u).substringBefore('/').substringBefore(':')
    private val address = Regex("^(?:https?://)?[\\w-]+(?:\\.[\\w-]+)+(?::\\d+)?(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    fun isAddress(t: String) = address.matches(t.trim())
    private fun k(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    fun key(p: Page): String = if (p.url.isNotEmpty()) path(p.url) else p.title
    // The same page as a moment ago. Its bar can be out of sight (they scrolled): then its title tells.
    fun same(a: Page, b: Page): Boolean = if (a.url.isNotEmpty() && b.url.isNotEmpty()) path(a.url) == path(b.url) && (a.title == b.title || query(a.url) == query(b.url)) else a.title == b.title
    private fun query(u: String) = u.substringAfter('?', "").substringBefore('#')
    // ---- v0.182: the page is opened by the guide itself, so nobody has to find it with Google (plan A, 29 Dec) ----
    private val searches = listOf("google", "bing", "duckduckgo", "yahoo", "ecosia", "startpage", "yandex", "baidu")
    @Volatile var alsoSearch = ""   // the phone test's own search page
    fun isSearch(u: String): Boolean = host(u).let { h -> h == alsoSearch || h.split('.').any { it in searches } }
    private val harmless = Regex("^(?:utm_\\w+|gclid|fbclid|srsltid|ved|sa|usg|hl)$")
    private val yearIn = Regex("(?<!\\d)20[0-3]\\d(?!\\d)")
    // bar: as the browser shows it (without https://). link: the whole address, from the link that led here, when it is known. The address to open, or null: a search
    // page, a money site, or one with something of the person's own in it (what comes after "?", a number, an email).
    fun direct(bar: String, link: String?): String? {
        val full = link?.let { target(it) }?.takeIf { scheme.containsMatchIn(it) && (bar.isEmpty() || path(it) == path(bar)) }
        val u = (full ?: bar).trim(); val bare = u.replace(scheme, "")
        if (bare.isEmpty() || !isAddress(bare) || '@' in bare || bare.any { it.isWhitespace() }) return null
        val h = host(u); if (isSearch(u) || Match.moneyApps.any { h.contains(it) }) return null
        if (query(u).split('&').any { it.isNotEmpty() && !harmless.matches(it.substringBefore('=')) }) return null
        val clean = bare.substringBefore('#').substringBefore('?')
        if (Teach.personal(yearIn.replace(clean.substringAfter('/', ""), ""))) return null
        val how = if (full != null) u.substringBefore("://").lowercase() else if (h == "localhost" || h.matches(Regex("[\\d.]+"))) "http" else "https"   // a port says nothing of it: ECZ's results page is https, at port 8000
        return "$how://$clean"
    }
    // The guide from the page on, and the page's address. null: it opens none
    fun straight(g: Guide): Pair<Guide, String>? {
        val i = g.steps.indexOfFirst { it.web != null }; if (i < 0) return null
        return Guide(g.id, g.title, g.done, g.steps.drop(i), g.keywords, g.doneWhen, g.hint, g.by, g.about, g.shade, g.placed) to g.steps[i].web!!
    }
    // A shared guide's steps came without the address; it is kept beside the task (server 1.28.8), with the step it belongs to
    fun with(g: Guide, web: Pair<Int, String>?): Guide {
        if (web == null || web.first !in g.steps.indices || direct("", web.second) != web.second) return g
        return Guide(g.id, g.title, g.done, g.steps.mapIndexed { i, s -> Step(s.match, s.say, s.audio, s.toggle, s.skipIn, s.titles, s.app, s.icon, if (i == web.first) web.second else null) }, g.keywords, g.doneWhen, g.hint, g.by, g.about, g.shade, g.placed)
    }
    fun opens(url: String) = "Opens " + host(url)
    const val OPENING = "The page is opening. On a slow network this can take a minute."
    const val OPENING_MS = 60_000L

    // Still loading: no title yet, or the address in its place
    fun loading(p: Page): Boolean = p.title.isBlank() || (isAddress(p.title) && p.links.isEmpty())
    // What was on the page before they scrolled counts too
    fun more(a: Page, b: Page): Page = Page(b.title, b.url.ifEmpty { a.url }, (b.links + a.links).distinctBy { it.word + "|" + it.url }.take(200), if (b.picks.isEmpty()) a.picks else b.picks)

    // Which link of the page before leads to this one? null: none, or it cannot be told
    fun landed(was: Page, now: Page): String? {
        val links = was.links.filter { it.url != null && it.word.isNotEmpty() }
        fun one(l: List<Link>) = l.map { it.word }.distinctBy { k(it) }.singleOrNull()
        if (now.url.isNotEmpty()) {
            links.filter { path(it.url!!) == path(now.url) }.let { l -> if (l.isNotEmpty()) return one(l) ?: l.filter { query(target(it.url!!)) == query(now.url) }.let { one(it) } ?: one(l.filter { it.word.length > 3 }) }
            val here = host(was.url)
            links.filter { host(it.url!!) == host(now.url) && host(now.url) != here }.let { l -> if (l.isNotEmpty()) return one(l) ?: byTitle(l, now.title) }   // it sent them on to another page of that website
            was.links.filter { host(now.url).length > 5 && host(now.url) != here && it.word.contains(host(now.url), true) }.let { l -> one(l)?.let { return it } }
        }
        return byTitle(was.links.filter { it.word.isNotEmpty() }, now.title)
    }
    private fun byTitle(l: List<Link>, title: String): String? {
        val t = k(title.split(" | ", " - ", " \u2013 ", " \u2014 ", " \u00B7 ").firstOrNull() ?: ""); if (t.length < 5) return null
        return l.filter { val w = k(it.word); w.length >= 5 && (w == t || (minOf(w.length, t.length) >= 8 && (w.startsWith(t) || t.startsWith(w)))) }.map { it.word }.distinctBy { k(it) }.singleOrNull()
    }
    // v0.182 (GitHub's phone): the last step is on a website, and the browser does not tell of the tap: the guide never ended. was: the page with the ring on word; now:
    // another page is there. Not the end: back to the page before it, or where another link of that page leads.
    fun wentOn(was: Page, now: Page, word: String, before: String?): Boolean {
        if (loading(now) || same(was, now) || key(now) == before) return false
        val to = if (now.url.isEmpty()) emptyList() else was.links.filter { it.url != null && path(it.url) == path(now.url) }
        return to.isEmpty() || to.any { k(it.word) == k(word) }
    }
    // The phone said that something of this kind was tapped, without its words: the only one of its kind on that page
    fun only(was: Page, kind: String): String? = (if (kind.contains("Button", true)) was.links.filter { it.button } else if (kind.endsWith("View")) was.links.filter { !it.button } else emptyList())
        .map { it.word }.filter { it.isNotEmpty() }.distinctBy { k(it) }.singleOrNull()
    // They typed, and the page of what they typed came: with the key on the keyboard
    fun entered(now: Page, typed: String): Boolean { val t = k(typed); if (isAddress(typed) && path(now.url).startsWith(path(typed))) return true; return t.length >= 2 && (k(open(query(now.url))).contains(t) || k(now.title).contains(t)) }
    // A drop-down list has another thing chosen now: (what it showed, what it shows)
    fun picked(was: List<String>, now: List<String>): Pair<String, String>? {
        if (was.size != now.size) return null
        return was.indices.filter { was[it] != now[it] && was[it].isNotBlank() && now[it].isNotBlank() }.singleOrNull()?.let { was[it] to now[it] }
    }
    // The question's choices: the buttons first, then the links that lead somewhere
    fun offer(was: Page): List<String> = (was.links.filter { it.button } + was.links.filter { !it.button }).map { it.word }.filter { it.length in 2..50 && !isAddress(it) }.distinctBy { k(it) }
}
