package zm.screenguide

// v0.171 (the owner, 28 Dec, a recording of "Get help from someone": "Are you sure the feature in this recording is polished?"): it was not.
// The bar said "Sto / p" and lay over the top of every app; the helper's card lay over Stop; "Tap “(typed)”." means nothing; the ring stayed
// where it was when the page moved; and the link opened on the same phone showed the screen inside itself. The rules, without Android.
object LiveLook {
    class Item(val name: String, val l: Int, val t: Int, val r: Int, val b: Int, val box: Boolean = false, val taps: Boolean = true)

    const val WAIT_MS = 4000L; const val HERE_MS = 1500L          // how often the phone asks: nobody has opened the link yet; the helper is here
    const val NOBODY_MS = 15 * 60_000L                            // nobody opened it: live help ends by itself
    const val CARD_MS = 60_000L                                   // what the helper said stays this long at most (a tap on Watching brings it back)

    const val SEND_MS = 20_000L                                   // time to choose a person and send the link
    // Are the side buttons on this screen? Nothing is sent from the phone before the helper is here, so they can wait until then.
    fun side(own: Boolean, helper: Boolean, since: Long) = !own && (helper || since > SEND_MS)

    // 30 Dec, the first test with a real helper: "Tap “Settings”." stayed on the page that the tap had opened. His phone's list of apps does not report
    // taps, so what they see says it. misses: how many looks in a row it was not there; from: the app the ring was in; now: the app in front.
    // The pull-down panel and our own pages pass: it may still be there behind them.
    const val MISSES = 12
    // Ngeya 0.6 (his first whole task with a helper, 30 Dec): "Tap Drive" stayed 7 seconds over Drive, which was slow to open, and "Tap Toggle menu" 12 seconds over the open menu. over: another
    // window is where the ring was (the phone's own list says so before the new app answers); page: nearly all the buttons are others now, and they did not scroll.
    fun left(misses: Int, from: String?, now: String?, own: String, over: Boolean = false, page: Boolean = false): Boolean = misses >= MISSES || misses >= 3 && page ||
        misses >= 2 && (over || from != null && now != null && now != from && now != own && now != "com.android.systemui")
    // was, now: the names of the buttons when the helper pointed, and now
    fun otherPage(was: Set<String>, now: Set<String>) = was.size >= 3 && now.isNotEmpty() && was.count { it in now } < was.size * 0.3
    // The button is still there, but it has opened something: it has another size ("+" became a small "x"), and there are new buttons. (Many new apps do not report a tap at all.)
    fun opened(was: Set<String>, now: Set<String>, w0: Int, h0: Int, w1: Int, h1: Int) = now.count { it !in was } >= 3 && (Math.abs(w1 - w0) * 10 > w0 || Math.abs(h1 - h0) * 10 > h0)
    // The helper pointed at a box to type in: they are in it now, with the keyboard, and were not before. Words the helper wrote themselves stay ("Type your name here").
    fun inTheBox(now: Boolean, before: Boolean?, say: String) = now && before == false && say.isBlank()

    // Ngeya 0.13 (the owner's picture, 1 Jan: the card said "Look for “Updates” … it is not on this screen now", with the ring on Updates under it). The button was not found at that moment, was found
    // a little later, and the card stayed. TRIES: looks again this often before it says so (a page that is still opening answers a moment later). Once it is there, the card says "Tap". LOOK_FOR: how many looks it waits for that.
    const val TRIES = 3; const val TRY_MS = 350L; const val LOOK_FOR = 50
    // The same button, with what a badge adds to its name for screen readers: "Updates" and "Updates, New notification"
    fun same(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && (a == b || a.startsWith("$b,") || b.startsWith("$a,"))
    private val count = Regex("\\d{1,3}\\+?")
    // May these words stand inside the button called name? Its own name again, or the number on its badge
    fun inside(words: String, name: String) = words.isEmpty() || same(words, name) || count.matches(words)
    // The line of the ring lies on the edge of what it is around: a small word lost its first letter under it. Small things get some room.
    fun room(l: Int, t: Int, r: Int, b: Int, w: Int, h: Int, d: Float): IntArray {
        val m = (8 * d).toInt(); val x = if (r - l < 48 * d || b - t < 30 * d) m else 0; val y = if (b - t < 40 * d) m else 0
        return intArrayOf(maxOf(l - x, minOf(l, 2)), maxOf(t - y, minOf(t, 2)), minOf(r + x, maxOf(r, w - 2)), minOf(b + y, maxOf(b, h - 2)))
    }

    // Ngeya 0.14 (the owner's test, 1 Jan): the helper tapped Drive's "+" twice, and each time the ring went to the three dots of the file under it: 25 seconds. What lies under another
    // button cannot be tapped there. a: a button; b: one that lies over it. What is left of a to tap (l, t, r, b), or null: nothing worth it. The whole of a, when b is only a part of it.
    fun free(a: IntArray, b: IntArray, least: Int): IntArray? {
        val l = maxOf(a[0], b[0]); val t = maxOf(a[1], b[1]); val r = minOf(a[2], b[2]); val d = minOf(a[3], b[3])
        if (r <= l || d <= t || b[0] >= a[0] && b[1] >= a[1] && b[2] <= a[2] && b[3] <= a[3] && (r - l).toLong() * (d - t) * 2 < (a[2] - a[0]).toLong() * (a[3] - a[1])) return a
        val parts = listOf(intArrayOf(a[0], a[1], a[2], t), intArrayOf(a[0], d, a[2], a[3]), intArrayOf(a[0], a[1], l, a[3]), intArrayOf(r, a[1], a[2], a[3]))
        return parts.filter { it[2] - it[0] >= least && it[3] - it[1] >= least }.maxByOrNull { (it[2] - it[0]).toLong() * (it[3] - it[1]) }
    }

    // The words as the helper's page has them (the server hides long numbers and joins the spaces)
    // v0.176 (the owner's tablet): what a screen reader adds is not part of a button's name ("..., Double tap to call."), and it was read out.
    // Only at the end, and only after a name. These are the words that leave the phone: long numbers do not (Numbers).
    private val hint = Regex("(?<=\\S)[,.;]?\\s+double[- ]tap (?:and hold )?(?:to|for) [^,.;]*[.]?$", RegexOption.IGNORE_CASE)
    private val digits = Regex("\\d[\\d\\s,.\\-]*")
    fun clean(s: String, most: Int = 80): String = if (LiveShot.secret(s)) neat(digits.replace(s) { "\u2022\u2022\u2022\u2022 " }, most) else neat(s, most)   // v0.177: "Your code is 123"
    private fun neat(s: String, most: Int) = Numbers.hide(hint.replace(s.replace(Regex("\\s+"), " ").trim(), "")).trim().trimEnd(':', ',').trim().take(most)
    // A box with words in it has no name to say
    fun named(label: String): String? = clean(label).takeIf { it.isNotEmpty() && it != TYPED && it != "switch" && it != "that" }
    const val TYPED = "(typed)"

    // Which of the things on the screen now did the helper mean? The same words, the nearest one; with no words, the box in that place.
    // taps: it could be tapped when the helper pointed at it (null: not known yet), so the title of the page it opened is something else.
    fun pick(now: List<Item>, label: String, l: Int, t: Int, r: Int, b: Int, taps: Boolean? = null): Int {
        fun far(i: Item) = Math.abs((i.l + i.r) - (l + r)) + Math.abs((i.t + i.b) - (t + b))
        val n = named(label)
        if (n != null) { val may = now.indices.filter { (taps == null || now[it].taps == taps) && same(clean(now[it].name), n) }; return (may.filter { clean(now[it].name) == n }.ifEmpty { may }).minByOrNull { far(now[it]) } ?: -1 }
        fun over(i: Item): Double {
            val w = minOf(i.r, r) - maxOf(i.l, l); val h = minOf(i.b, b) - maxOf(i.t, t); if (w <= 0 || h <= 0) return 0.0
            val all = (i.r - i.l).toDouble() * (i.b - i.t) + (r - l).toDouble() * (b - t) - w.toDouble() * h
            return w.toDouble() * h / all
        }
        return now.indices.filter { over(now[it]) >= 0.6 }.maxByOrNull { over(now[it]) + (if (now[it].box) 0.2 else 0.0) } ?: -1
    }

    // Was that tap on what the helper meant? words: what the phone says was tapped; on: the ring is on it
    fun tapped(label: String, words: List<String>, on: Boolean): Boolean { val n = named(label); return on || n != null && words.any { named(it) == n } }

    // v0.176: "Voice call, + \u2022\u2022\u2022\u2022" is said as "Voice call"; a hidden number alone has no name to say
    private val dots = Regex("[\\s,;:+(]*\u2022{4}[\\s)]*$")
    fun spoken(n: String): String? = dots.replace(n, "").trim().takeIf { w -> w.any { it.isLetter() } }
    // What the card says. here: it is on the screen now. English only where no Chinyanja or Icibemba words were given to us.
    // icon: a picture with a name that is written nowhere ("Toggle menu" for a "+"): it is for screen readers. The ring shows it; the name only when everybody would call the picture that.
    private val pictures = setOf("search", "back", "close", "send", "call", "voice call", "video call", "camera", "home", "settings", "delete", "share", "play", "pause", "stop", "microphone", "voice message", "download", "phone", "photo", "gallery", "calendar")
    fun say(label: String, box: Boolean, here: Boolean, lang: String, icon: Boolean = false): String {
        val n = named(label)?.let { spoken(it) }?.takeIf { !here || !icon || it.lowercase() in pictures }
        if (n != null) {
            val q = "\u201C$n\u201D"
            if (!here) return "Look for $q. Your helper pointed at it, but it is not on this screen now."
            return mapOf("ny" to "Dinani $q.", "bem" to "Kandeni $q.")[lang] ?: "Tap $q."
        }
        if (!here) return "Your screen changed. Wait for your helper to point again."
        return mapOf("ny" to "Dinani apa.", "bem" to "Kandeni apa.")[lang] ?: if (box) "Tap the box where you type." else "Tap here."
    }

    // The link was opened on this same phone: the helper's page is on its screen. titles: the names of the web pages among the words.
    // 30 Dec, the first test with a real helper: a chat shows the name of the page under the link they just sent, "Help on their phone (ScreenGuide)". That was taken
    // for the page: it said "This link is … not for this phone", the helper saw nothing of that chat, and when they came it was not noticed (Live.came).
    fun ownPage(words: List<String>, titles: List<String> = words): Boolean = words.any { it.trim().startsWith("Help on their phone") } &&
        (words.any { it.contains("drawn as boxes with words") || it.contains("money apps are never shown") || it.trim() == "List of buttons" } || titles.any { it.trim().startsWith("Help on their phone") && (it.contains("(ScreenGuide)") || it.contains("(Ngeya)")) })
    const val OWN = "This link is for your helper, not for this phone. Send it to someone you trust. They open it on their own phone."
    // v0.176 (the owner's test, 29 Dec: the tablet stayed on ScreenGuide's own page, which the helper never sees, and nothing said to leave it)
    const val JOINED = "Your helper is here. Open the app you need help with. They see its words. To answer them, tap Speak or Type."
    val JOINED_HERE = "Your helper cannot see ${App.name} itself. Go to your home screen and open the app you need help with."
    const val NOBODY = "Nobody opened the link, so live help has stopped. You can start it again any time."
}
