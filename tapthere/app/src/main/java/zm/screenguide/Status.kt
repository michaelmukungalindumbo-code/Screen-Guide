package zm.screenguide

import org.json.JSONArray
import org.json.JSONObject

// v0.124 (the owner, 21 Nov: "someone can put it on the app as a status just like WhatsApp, where someone can view, and
// if they like the guide, they can then request for it"). A taught task is posted for everyone (the server checks it
// first: never money apps, passwords, personal numbers, links or anything that lowers the phone's safety). Others look
// at its steps, and "Get it" keeps it on their phone at once. It stays until its maker removes it; three reports hide it.
// Plain functions (no Android), so a unit test can check them.
object Status {
    // likes, views: v0.181 (server 1.28.7); -1: not known (an older server, no connection). views: only told to the maker. app: the app it is about.
    class Item(val id: String, val title: String, val steps: Int, val by: String, val device: String, val gets: Int, val mine: Boolean,
               val likes: Int = -1, val liked: Boolean = false, val views: Int = -1, val app: String = "",
               // v0.182 (server 1.28.8): of the phones that got it, how many followed it, and how many came to its end. weak: most did not. web: the step it opens a page at, and the page.
               val tried: Int = 0, val done: Int = 0, val weak: Boolean = false, val web: Pair<Int, String>? = null) {
        fun with(j: JSONObject) = Item(id, title, steps, by, device, gets, mine, j.optInt("likes", -1), j.optBoolean("liked"), j.optInt("views", -1), j.optString("app"),
            j.optInt("tried"), j.optInt("done"), j.optBoolean("weak"), j.optJSONObject("web")?.let { w -> w.optString("url").ifEmpty { null }?.let { w.optInt("at") to it } })
        fun liked(on: Boolean) = Item(id, title, steps, by, device, gets, mine, maxOf(0, likes + if (on) 1 else -1), on, views, app, tried, done, weak, web)
    }
    // ---- v0.182 (the owner, 29 Dec: "I'm talking about the whole feature"; he chose plan A) ----
    // The results decide: a task that most people cannot finish leaves everyone's list, by itself. Its maker still sees it, and is told.
    fun good(items: List<Item>): List<Item> = items.filter { !it.weak }
    fun finished(it: Item): String? = if (it.tried > 0) "${it.done} of ${it.tried} finished it" else null
    const val WEAK = "Others do not see it now"
    fun weakWhy(it: Item) = "Only ${it.done} of ${it.tried} finished it. Teach it again and post it with the same name: it starts afresh."
    // Before others see it, its maker follows it once, to the end
    const val PROVE = "Try it first"
    fun proveWhy(title: String) = "Before others see it, follow \u201C$title\u201D yourself, to the end. Then you know that it works, and you can post it."
    const val PROVED = "Your guide works. You can post it now."
    const val HELPED = "Help took over, so your own guide is not tested yet. Follow it to the end once, then you can post it."
    const val SKIPPED = "You skipped a step, so it cannot be posted yet. Follow every step once."
    fun withLikes(items: List<Item>, likes: JSONArray?): List<Item> {
        if (likes == null) return items
        val by = (0 until likes.length()).mapNotNull { likes.optJSONObject(it) }.associateBy { it.optString("id") }
        return items.map { i -> by[i.id]?.let { i.with(it) } ?: i }
    }
    fun likedBy(n: Int) = if (n == 1) "1 like" else "$n likes"
    fun viewed(n: Int) = if (n == 1) "1 view" else "$n views"
    // Under your own task in the list: "12 views · 3 likes · 2 people got it" (the owner, 29 Dec: "the person who has posted, they need to see the number of views and likes")
    fun numbers(it: Item): String? = listOfNotNull(finished(it), if (it.views >= 0) viewed(it.views) else null, if (it.likes >= 0) likedBy(it.likes) else null, if (it.tried == 0 && it.gets > 0) gotIt(it.gets) else null).joinToString(" \u00B7 ").ifEmpty { null }
    // The app of a task on this phone: the one most of its steps are in
    fun app(steps: List<Step>): String = steps.mapNotNull { it.app }.filter { it != Teach.HOME && it != Teach.INSIDE }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""

    fun items(a: JSONArray?): List<Item> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id"); val t = o.optString("title")
            if (id.isEmpty() || t.isEmpty()) null
            else Item(id, t, o.optInt("steps"), o.optString("by"), o.optString("device"), o.optInt("gets"), o.optBoolean("mine"))
        }
    }

    fun steps(n: Int) = if (n == 1) "1 step" else "$n steps"
    fun gotIt(n: Int) = if (n == 1) "1 person got it" else "$n people got it"
    // "infinix phone" -> "Infinix phone": the kind of phone it was taught on (menus differ between makers)
    fun phone(device: String): String? = device.trim().ifEmpty { null }?.replaceFirstChar { it.uppercase() }

    // Under the name in the list: "Michael · Infinix phone · 4 steps · 12 people got it"
    // v0.182: once people have followed it, that comes first (at the end of the line it was cut off)
    fun line(it: Item): String = if (it.tried > 0) listOfNotNull(finished(it), if (it.likes > 0) likedBy(it.likes) else null, steps(it.steps), it.by.ifEmpty { null }, phone(it.device)).joinToString(" · ") else listOfNotNull(it.by.ifEmpty { null }, phone(it.device), steps(it.steps), if (it.likes > 0) likedBy(it.likes) else null, if (it.gets > 0) gotIt(it.gets) else null)
        .joinToString(" · ")

    // What everyone will see: each step's words, in order, each once. The maker checks them for names before posting.
    fun words(steps: List<Step>): List<String> = steps.filter { !Teach.isAsk(it) }
        .mapNotNull { st -> st.match.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("@") } }
        .distinctBy { it.lowercase() }

    // A task with a question still unanswered ("What did you tap here?") is not ready for others
    fun canPost(steps: List<Step>): Boolean = steps.isNotEmpty() && steps.none { Teach.isAsk(it) }

    // The name shown with a post: the first name only, letters only, or "" (then "A ScreenGuide user")
    fun firstName(name: String): String {
        val w = name.replace(Regex("[^\\p{L}' -]"), " ").trim().split(Regex("\\s+")).firstOrNull() ?: ""
        return if (w.length >= 2) w.take(20).lowercase().replaceFirstChar { it.uppercase() } else ""
    }
    fun shownAs(name: String) = name.ifEmpty { "A ScreenGuide user" }

    fun confirm(words: List<String>, name: String): String =
        "Everyone who uses ScreenGuide will see this task and these words:\n\n" + words.joinToString(", ") +
            "\n\nPost it only if none of them is a person’s name, a phone number or anything private.\n\nShown as: " + shownAs(name)

    // v0.181: a page of its own (the owner's tablet: it was a grey box), in the same order: who made it, its steps, what happens when you get it
    fun numbered(says: List<String>, web: Pair<Int, String>? = null): List<String> =   // v0.182: the page it opens itself comes in place of the way there
        ((if (web != null && web.first in says.indices) listOf(TeachWeb.opens(web.second) + " by itself.") + Tidy.says(says.drop(web.first)) else Tidy.says(says))).mapIndexed { i, s -> "${i + 1}. $s" }
    const val NOTE = "If you get it, I point at each step on your own screen. You do the tapping. ScreenGuide never points at payments or passwords."

    // Posted with where each step was taught (HOME, or the app), so on other phones each step is looked for only there
    fun stepsJson(steps: List<Step>): JSONArray = JSONArray().apply {
        steps.forEach { st -> put(JSONObject().put("m", JSONArray(st.match)).put("s", JSONObject(st.say)).apply { st.app?.let { put("a", it) }; if (st.icon) put("i", true) }) }
    }

    // v0.163 (the owner, 23 Dec: "what if I don't want a shared task on my screen, how can I remove it"): your own can be removed
    // for everyone (a bin on its row); one from someone else can be hidden on this phone only, and brought back.
    fun shown(all: List<Item>, hidden: Set<String>): List<Item> = all.filter { it.id !in hidden }
    fun hiddenRow(n: Int) = if (n == 1) "Show the 1 task you removed" else "Show the $n tasks you removed"
    // v0.181 (the owner, 29 Dec: "what if I'm not interested, it needs an x"): the crossed-out eye did this, and did not say so
    fun removed(title: String) = "Removed from your list: $title"
    const val REMOVE_NOTE = "Nobody will see it in Shared tasks any more. People who already got it keep it. This does not delete the task you taught from this phone."

    val REPORT_WHY = listOf("Wrong or broken steps", "Rude or harmful", "Personal details in it", "Something else")
}
