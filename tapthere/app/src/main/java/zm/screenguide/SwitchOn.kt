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
    val STEPS = listOf(
        if (Build.VERSION.SDK_INT >= 35) Step("Tap ${App.name} in the list", "Android says \u201CApp was denied access\u201D. Tap Close, then come back here.", "Open the list", "Tap ${App.name}, then Close. Then come back.")
        else Step("Tap ${App.name} in the list", "Android says \u201CRestricted setting\u201D. Tap OK, then come back here.", "Open the list", "Tap ${App.name}, then OK. Then come back."),
        Step("Allow it", "Tap the three dots at the top, then \u201CAllow restricted settings\u201D. Your phone may ask for your PIN or fingerprint. Then come back here.", "Open App info", "Tap the three dots at the top."),
        Step("Turn the switch on", "Tap ${App.name}, then the switch, then Allow. ${App.name} opens by itself.", "Open the switch", "Tap ${App.name}, the switch, then Allow."))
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
