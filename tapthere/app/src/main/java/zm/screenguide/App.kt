package zm.screenguide

// v0.183 (the owner, 29 Dec: "Get help from someone … I want to make this an app"; 30 Dec: "I'm ok with whatever you have suggested"): two apps from this one source,
// so that every fix is in both. ScreenGuide has everything; TapThere only has live help. gradle.properties says which one is built (whichApp).
object App {
    val help: Boolean = BuildConfig.HELP_APP
    val name: String = if (help) "TapThere" else "ScreenGuide"
    val home: Class<*> get() = if (help) HelpHome::class.java else MainActivity::class.java
}
