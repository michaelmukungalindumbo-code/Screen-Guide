package zm.screenguide

import android.content.Context
import org.json.JSONObject

// v0.182 (the owner, 29 Dec, plan A for shared tasks): how did it go? A maker's own guide, followed to its end with no step skipped, may be posted. A shared one tells the
// server, once for each phone, whether it was followed to the end; nothing else: no words, no names, no step. When there is no internet, later.
object Runs {
    class Run(val title: String, val sid: String, val mine: Boolean, val at: Long) { @Volatile var skipped = false }
    @Volatile var now: Run? = null

    // Stopped on the way: a try, unless they only looked (the first step, for a few seconds)
    fun isTry(index: Int, ms: Long) = index >= 1 || ms >= 20_000L
    // The words under "Well done!", or null
    fun after(r: Run?, smart: Boolean): String? = if (r == null || !r.mine) null else if (smart) Status.HELPED else if (r.skipped) Status.SKIPPED else Status.PROVED

    private fun prefs(c: Context) = c.getSharedPreferences("shared_tasks", Context.MODE_PRIVATE)
    // What to tell the server, with one more in it: an end reached is never taken back
    fun with(old: String?, sid: String, done: Boolean): String = (try { JSONObject(old ?: "{}") } catch (_: Exception) { JSONObject() }).apply { put(sid, done || optBoolean(sid)) }.toString()
    fun ended(c: Context, r: Run, done: Boolean) {
        if (r.sid.isEmpty() || Guides.incognito) return
        prefs(c).edit().putString("runs", with(prefs(c).getString("runs", null), r.sid, done)).apply(); tell(c)
    }
    fun tell(c: Context) {
        val old = prefs(c).getString("runs", null) ?: return; val ctx = c.applicationContext
        Thread {
            val o = try { JSONObject(old) } catch (_: Exception) { JSONObject() }
            for (sid in o.keys().asSequence().toList()) if (Server.likeRan(sid, o.optBoolean(sid), Server.installId(ctx))) synchronized(this) {
                val left = try { JSONObject(prefs(ctx).getString("runs", null) ?: "{}") } catch (_: Exception) { JSONObject() }
                if (left.optBoolean(sid) == o.optBoolean(sid)) left.remove(sid)
                prefs(ctx).edit().apply { if (left.length() == 0) remove("runs") else putString("runs", left.toString()) }.commit()
            }
        }.start()
    }
}
