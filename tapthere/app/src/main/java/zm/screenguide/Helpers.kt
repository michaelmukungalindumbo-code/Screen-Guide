package zm.screenguide

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// TapThere: the people who help. Chosen by the person from their own contacts, one at a time (the phone's own list; TapThere may not read the others). Name and number stay
// on this phone: they are never sent, not to our server either. The link goes to them in WhatsApp or by SMS, and the person sends it.
object Helpers {
    // sms: the link goes to them by SMS (they do not have WhatsApp). wa: they have come from WhatsApp before, so they have it.
    class One(val name: String, val number: String, val count: Int = 0, val at: Long = 0L, val sms: Boolean = false, val wa: Boolean = false)
    const val MOST = 6
    @Volatile var now = ""   // the number of the one who was asked this time
    @Volatile var choosing = false   // the link is made, and the person has not said yet how it goes to them
    @Volatile var byWhatsApp = false // this time it went to them in WhatsApp
    // 0.5 (the owner, 30 Dec: "why is it taking me to WhatsApp", with a helper who has none): only WhatsApp knows who has it. So nobody is taken there on a guess:
    // the first time we ask; after that the way that worked. An SMS always works.
    const val WHATSAPP = "whatsapp"; const val SMS = "sms"; const val ASK = "ask"
    fun way(o: One, whatsApp: Boolean): String = when { !whatsApp || o.sms -> SMS; o.wa -> WHATSAPP; else -> ASK }

    private fun digits(n: String) = n.filter { it.isDigit() }
    // The same phone, written with or without its country: the last nine digits
    fun same(a: String, b: String) = digits(a).takeLast(9).let { it.length >= 6 && it == digits(b).takeLast(9) }

    fun parse(json: String?): List<One> = try {
        val a = JSONArray(json ?: "[]")
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { One(it.optString("n"), it.optString("p"), it.optInt("c"), it.optLong("at"), it.optBoolean("sms"), it.optBoolean("wa")) }.filter { it.name.isNotEmpty() && it.number.isNotEmpty() }.take(MOST)
    } catch (_: Exception) { emptyList() }
    fun text(l: List<One>): String = JSONArray().apply { l.take(MOST).forEach { put(JSONObject().put("n", it.name).put("p", it.number).put("c", it.count).put("at", it.at).put("sms", it.sms).put("wa", it.wa)) } }.toString()
    fun with(l: List<One>, name: String, number: String): List<One> {
        val old = l.firstOrNull { same(it.number, number) }
        return (listOf(One(name.trim().take(40), number.trim(), old?.count ?: 0, old?.at ?: 0L, old?.sms ?: false, old?.wa ?: false)) + l.filter { it !== old }).take(MOST)
    }
    fun without(l: List<One>, number: String) = l.filter { !same(it.number, number) }
    fun helped(l: List<One>, number: String, t: Long, whatsApp: Boolean = false): List<One> {
        val o = l.firstOrNull { same(it.number, number) } ?: return l
        return listOf(One(o.name, o.number, o.count + 1, t, o.sms, o.wa || whatsApp)) + l.filter { it !== o }
    }
    fun by(l: List<One>, number: String, sms: Boolean): List<One> = l.map { if (same(it.number, number)) One(it.name, it.number, it.count, it.at, sms, it.wa) else it }

    // days: whole days between then and now, on this phone's calendar. Of somebody new, nothing (the owner, 30 Dec, of "Has not helped you yet": "It's not necessary").
    fun line(o: One, days: Int): String = when {
        o.count == 0 -> ""
        days <= 0 -> "Helped you today"
        days == 1 -> "Helped you yesterday"
        o.count == 1 -> "Helped you once"
        else -> "Helped you ${o.count} times"
    }
    fun days(from: Long, to: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Int = (Math.floorDiv(to + zone.getOffset(to), 86_400_000L) - Math.floorDiv(from + zone.getOffset(from), 86_400_000L)).toInt()
    // "Mutale Banda" is "Mutale" on a page; "Mr Banda" stays as it is
    private val title = Regex("^(?:mr|mrs|ms|miss|dr|sir|madam|aunt|aunty|auntie|uncle|ba|teacher|pastor|rev|bro|sis)\\.?$", RegexOption.IGNORE_CASE)
    fun short(name: String): String { val w = name.trim().split(Regex("\\s+")); return if (w.size > 1 && title.matches(w[0])) w[0] + " " + w[1] else w[0] }
    fun letter(name: String): String = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

    // WhatsApp wants the whole number with its country. iso: the country of the SIM card. null: not known, so the person chooses the way themselves.
    private val codes = mapOf("zm" to "260", "zw" to "263", "mw" to "265", "tz" to "255", "cd" to "243", "ao" to "244", "na" to "264", "bw" to "267", "mz" to "258", "za" to "27", "ls" to "266", "sz" to "268", "ke" to "254", "ug" to "256",
        "rw" to "250", "bi" to "257", "et" to "251", "ng" to "234", "gh" to "233", "cm" to "237", "sn" to "221", "ci" to "225", "in" to "91", "gb" to "44", "us" to "1", "ca" to "1")
    fun whole(number: String, iso: String): String? {
        val n = number.trim(); val d = digits(n); if (d.length < 7) return null
        if (n.startsWith("+")) return d
        if (d.startsWith("00")) return d.drop(2)
        val code = codes[iso.lowercase()] ?: return null
        return when { d.startsWith("0") -> code + d.drop(1); d.startsWith(code) && d.length > 9 -> d; d.length <= 10 -> code + d; else -> d }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("helpers", Context.MODE_PRIVATE)
    fun all(c: Context): List<One> = parse(prefs(c).getString("all", null))
    fun keep(c: Context, l: List<One>) = prefs(c).edit().putString("all", text(l)).apply()
    // The helper who was asked has opened the link
    fun came(c: Context) { val n = now; if (n.isNotEmpty()) keep(c, helped(all(c), n, System.currentTimeMillis(), byWhatsApp)) }
}
