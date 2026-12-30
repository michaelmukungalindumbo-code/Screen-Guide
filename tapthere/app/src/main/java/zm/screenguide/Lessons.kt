package zm.screenguide

import android.content.Context

// v0.158 (the owner, 23 Dec: "Why should I always be looking at these even after I have completed them. And can't there be
// a skip option if I don't want to learn them, maybe because I already know them. Something like a tutorial"): on home,
// "Learn your phone" is a tutorial. Finished lessons leave it, one can be skipped ("I already know this one") or all, and
// after the last one the whole part goes. Every lesson stays in the menu (Learn your phone) and on My progress.
object Lessons {
    fun onHome(learned: Int, total: Int, skipped: Boolean) = !skipped && learned < total
    // "All lessons done", until OK. Not for someone who skipped them.
    fun wellDone(learned: Int, total: Int, skipped: Boolean, seen: Boolean) = total > 0 && learned >= total && !skipped && !seen

    // v0.162 (the owner, 23 Dec, a picture of the menu's Learn your phone with 13 of 13 learned: "Didn't you work on this"):
    // only the first page had changed; this page was still full of finished lessons. Here too only what is left shows; the
    // finished ones are behind one row, to do one again.
    fun <T> split(all: List<T>, has: (T) -> Boolean): Pair<List<T>, List<T>> = all.filter { !has(it) } to all.filter(has)
    fun intro(left: Int, total: Int) = if (left > 0) "I can show you these without internet. Do one with me, then try it alone."
        else "Well done! You have learned all $total lessons. For anything else, ask me in your own words."
    fun finishedRow(n: Int) = if (n == 1) "1 finished lesson" else "$n finished lessons"

    // v0.170: how many of the saved tasks show at once (his phone had 16, a long way down); never one alone behind the row
    fun few(n: Int) = if (n <= 6) n else 5

    private fun p(c: Context) = c.getSharedPreferences("lessons", Context.MODE_PRIVATE)
    fun skipped(c: Context) = p(c).getBoolean("skipped", false)
    fun skip(c: Context, on: Boolean) = p(c).edit().putBoolean("skipped", on).apply()
    fun seen(c: Context) = p(c).getBoolean("done_seen", false)
    fun see(c: Context) = p(c).edit().putBoolean("done_seen", true).apply()

    // v0.172: the ideas under "Try asking": cleared with the X, and on again in Settings and permissions
    fun ideasOff(c: Context) = p(c).getBoolean("ideas_off", false)
    fun ideas(c: Context, on: Boolean) = p(c).edit().putBoolean("ideas_off", !on).apply()

    // The greeting beside the language button: whole, a little smaller, or the short one ("Good afternoon, Michael" touched
    // the button). full, short: their widths; null: the short one.
    const val SMALLEST = 13f / 15f
    fun greetingScale(full: Float, room: Float): Float? = if (full <= room) 1f else (room / full).takeIf { it >= SMALLEST }
}
