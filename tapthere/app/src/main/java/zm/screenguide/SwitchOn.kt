package zm.screenguide

import android.content.Context
import android.content.Intent
import android.os.Build

// Ngeya 0.6 (the owner's recording, 30 Dec: "Check out how long this process takes"): of 1 minute 41 seconds from the download to the message, 41 seconds went to switching Ngeya on.
// Android 13 and newer lock the Accessibility switch of an app that was installed from a file, again with each version. The way to open it is only there after the locked switch has been
// tapped once, so it takes three steps in this order. The page leads through them, one button at a time, and Ngeya comes back by itself when it is on. From Google Play nothing is locked.
object SwitchOn {
    // source: Android's PACKAGE_SOURCE_LOCAL_FILE (3) and PACKAGE_SOURCE_DOWNLOADED_FILE (4). Whether the lock is still there, Android does not tell an app.
    fun locked(sdk: Int, source: Int) = sdk >= 33 && source in 3..4
    @Volatile internal var asIfFile: Boolean? = null   // for TapThereTest. Always null in the app.
    fun locked(c: Context): Boolean = asIfFile ?: (Build.VERSION.SDK_INT >= 33 && try { locked(Build.VERSION.SDK_INT, c.packageManager.getInstallSourceInfo(c.packageName).packageSource) } catch (_: Exception) { false })

    class Step(val name: String, val how: String, val button: String, val toast: String)   // toast: Android 12 and newer cut it after two lines
    // 0.8 (his recording of 0.7: 77 seconds): on his Infinix the page about Ngeya has no three dots when Ngeya itself opens it. They are there when it is opened from the phone's list of apps.
    // The same is known of phones by OPPO. So on these the button opens the list.
    fun byList(maker: String?) = (maker ?: "").lowercase().let { m -> listOf("infinix", "tecno", "itel", "transsion", "oppo", "realme", "oneplus").any { m.contains(it) } }
    fun steps(maker: String?, sdk: Int): List<Step> {
        val (says, ok) = if (sdk >= 35) "App was denied access" to "Close" else "Restricted setting" to "OK"; val after = "Your phone may ask for your PIN or fingerprint. Then come back here."
        return listOf(
            Step("Tap ${App.name} in the list", "Android says \u201C$says\u201D. Tap $ok, then come back here.", "Open the list", "Tap ${App.name}, then $ok. Then come back."),
            if (byList(maker)) Step("Allow it", "Tap ${App.name} in the list of apps. Then the three dots at the top, and \u201CAllow restricted settings\u201D. $after", "Open the list of apps", "Tap ${App.name}, then the three dots at the top.")
            else Step("Allow it", "Tap the three dots at the top, then \u201CAllow restricted settings\u201D. $after", "Open App info", "Tap the three dots at the top."),
            Step("Turn the switch on", "Tap ${App.name}, then the switch, then Allow. ${App.name} opens by itself.", "Open the switch", "Tap ${App.name}, the switch, then Allow."))
    }
    val STEPS = steps(Build.MANUFACTURER, Build.VERSION.SDK_INT)
    val WHY = "This version did not come from Google Play, so Android has locked the switch. Three short steps open it."
    fun after(step: Int) = minOf(step + 1, STEPS.size - 1)

    private fun prefs(c: Context) = c.getSharedPreferences("sg", Context.MODE_PRIVATE)
    // Which step they are at. A new version is locked again: from the first step.
    fun step(c: Context): Int = prefs(c).let { if (it.getInt("on_version", 0) == BuildConfig.VERSION_CODE) it.getInt("on_step", 0).coerceIn(0, STEPS.size - 1) else 0 }
    fun at(c: Context, step: Int) = prefs(c).edit().putInt("on_version", BuildConfig.VERSION_CODE).putInt("on_step", step).apply()

    // They went from our page to the switch: when it is on, our page comes back by itself. Not when the phone starts, nor long after.
    const val BACK_MS = 5 * 60_000L
    fun soon(asked: Long, now: Long) = asked > 0 && now - asked in 0..BACK_MS
    fun asked(c: Context) = prefs(c).edit().putLong("on_asked", System.currentTimeMillis()).apply()
    fun back(c: Context) {
        val p = prefs(c); val was = p.getLong("on_asked", 0L); if (was == 0L) return
        p.edit().remove("on_asked").apply()
        if (soon(was, System.currentTimeMillis())) try { c.startActivity(Intent(c, App.home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
}
