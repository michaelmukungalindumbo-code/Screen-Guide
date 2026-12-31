package zm.screenguide

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

// Ngeya 0.11 (the owner, 31 Dec: "Why can't I update it like I update screen guide"; he agreed to the public page and to the automation file): Ngeya's test versions update themselves,
// with ScreenGuide's own way of downloading and installing (Updater.kt), so Android does not lock the switch again. Only in test versions (BuildConfig.SELF_UPDATE, and the permissions in
// src/help/debug): on Google Play the store does it. The newest version is told by a very small file beside it. It is not GitHub's "latest release": that one is ScreenGuide's.
object HelpUpdate {
    const val AT = Updater.FROM + "ngeya/"
    const val EVERY_MS = 3600_000L   // they opened Ngeya: looks at most once an hour
    class New(val found: Updater.Found, val what: String)   // what: one line about what is new

    fun parse(json: String, mine: String): New? = try {
        val o = JSONObject(json); val v = o.optString("version"); val bytes = o.optLong("bytes")
        if (!Regex("\\d+(\\.\\d+)+").matches(v) || !Updater.newer(v, mine) || bytes < 500_000) null
        else New(Updater.Found(v, AT + "Ngeya-$v.apk", bytes), o.optString("new").trim().take(160))   // always from our own page, whatever the file says
    } catch (e: Exception) { null }
    fun due(last: Long, now: Long) = now - last >= EVERY_MS || now < last

    @Volatile internal var standIn: (() -> String?)? = null                 // for TapThereTest: what the small file says. Always null in the app.
    internal fun tried() = standIn != null
    @Volatile internal var mayStandIn: Boolean? = null                      // for TapThereTest: whether the phone allows it
    @Volatile internal var noFile = false                                   // for TapThereTest: a download that breaks off
    // Did it get an answer, and is there a newer one? Not on the main thread.
    fun check(mine: String): Pair<Boolean, New?> = try {
        val s = standIn
        if (s != null) s().let { (it != null) to it?.let { j -> parse(j, mine) } }
        else (URL(AT + "version.json").openConnection() as HttpURLConnection).run {
            connectTimeout = 10000; readTimeout = 10000; setRequestProperty("User-Agent", "${App.name}-app")
            when (responseCode) { 404 -> true to null; 200 -> true to parse(inputStream.bufferedReader().use { it.readText() }, mine); else -> false to null }
        }
    } catch (e: Exception) { false to null }

    // They went to "Allow from this source" for this one. Written down: some phones close the app at the very moment it is allowed (seen on GitHub's phone, Android 11).
    const val WAIT_MS = 10 * 60_000L
    fun waiting(c: Context, n: New?) = c.getSharedPreferences("sg", Context.MODE_PRIVATE).edit().run { if (n == null) remove("update_for") else putString("update_for", JSONObject().put("version", n.found.version).put("bytes", n.found.bytes).put("new", n.what).put("at", System.currentTimeMillis()).toString()) }.apply()
    fun waiting(c: Context, now: Long = System.currentTimeMillis()): New? = waited(c.getSharedPreferences("sg", Context.MODE_PRIVATE).getString("update_for", null), BuildConfig.VERSION_NAME, now)
    fun waited(s: String?, mine: String, now: Long): New? = s?.let { parse(it, mine) }?.takeIf { now - JSONObject(s).optLong("at") in 0..WAIT_MS }

    fun ready(n: New) = "${App.name} ${n.found.version} is ready"
    fun size(n: New) = "${Updater.size(n.found.bytes)} to download. ${App.name} stays switched on."
    val NEWEST = "You have the newest ${App.name}."
    const val NO_CHECK = "I could not check. Is your internet on?"
    val ALLOW = "Your phone asks for this once. On the next page, switch on \u201CAllow from this source\u201D. Then come back, and the update starts by itself."
}
