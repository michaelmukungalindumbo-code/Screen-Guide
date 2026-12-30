package zm.screenguide

import android.content.Context
import java.util.Calendar
import java.util.TimeZone

// v0.152 (the owner, 9 and 22 Dec: "something like this as an update to the UI"): the "My progress" page (ProgressActivity)
// needs how many guides were finished on each day. Only the day and a number, never which guide; only on this phone; not
// in Incognito; days older than KEEP_DAYS are dropped.
object Progress {
    const val KEEP_DAYS = 35
    class Day(val key: String, val label: String, val count: Int, val today: Boolean)

    // "20261222": the phone's own day, not London's
    fun key(at: Long, tz: TimeZone): String = Calendar.getInstance(tz).run {
        timeInMillis = at
        "%04d%02d%02d".format(java.util.Locale.US, get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))
    }

    // The last seven days, today last.
    fun week(counts: Map<String, Int>, now: Long, tz: TimeZone): List<Day> = (6 downTo 0).map { back ->
        val c = Calendar.getInstance(tz).apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 12); add(Calendar.DAY_OF_MONTH, -back) }
        val k = key(c.timeInMillis, tz)
        Day(k, listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")[c.get(Calendar.DAY_OF_WEEK) - 1], counts[k] ?: 0, back == 0)
    }

    // One more finished guide today; old days dropped.
    fun plusOne(counts: Map<String, Int>, now: Long, tz: TimeZone): Map<String, Int> {
        val oldest = key(now - KEEP_DAYS * 86400000L, tz); val today = key(now, tz)
        return counts.filterKeys { it >= oldest } + (today to (counts[today] ?: 0) + 1)
    }

    // v0.153 (the owner, 22 Dec): the most useful tasks first, for home, "These work without internet" and "Next to learn".
    // The torch is last: it is simple, and some devices (his tablet) have none. v0.162: not a lesson any more (Skills.lessons).
    val FIRST = listOf("hotspot", "battery_saver", "storage", "data_saver", "screenshot", "wifi")
    const val LAST = "torch"
    fun <T> order(all: List<T>, id: (T) -> String): List<T> =
        all.sortedBy { t -> val i = FIRST.indexOf(id(t)); if (id(t) == LAST) 1000 else if (i < 0) FIRST.size else i }   // the rest keep their order

    // What to learn next: the first skill not learned yet, else the first not yet done alone, else null (all starred).
    fun <T> next(all: List<T>, learned: (T) -> Boolean, alone: (T) -> Boolean): T? =
        all.firstOrNull { !learned(it) } ?: all.firstOrNull { !alone(it) }

    private fun p(c: Context) = c.getSharedPreferences("progress", Context.MODE_PRIVATE)
    fun counts(c: Context): Map<String, Int> = p(c).all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap()
    fun finished(c: Context) {
        if (Guides.incognito) return
        val next = plusOne(counts(c), System.currentTimeMillis(), TimeZone.getDefault())
        p(c).edit().clear().apply { next.forEach { (k, v) -> putInt(k, v) } }.apply()
    }
}
