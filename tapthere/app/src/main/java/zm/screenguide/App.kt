package zm.screenguide

// v0.183 (the owner, 29 Dec: "Get help from someone … I want to make this an app"; 30 Dec: "I'm ok with whatever you have suggested"): two apps from this one source,
// so that every fix is in both. ScreenGuide has everything; Ngeya only has live help. gradle.properties says which one is built (whichApp).
// 30 Dec: TapThere became Ngeya (the owner's own word: a light that leads you somewhere). Folders, branches and the app id still say tapthere: nobody sees those.
object App {
    val help: Boolean = BuildConfig.HELP_APP
    val name: String = if (help) "Ngeya" else "ScreenGuide"
    val home: Class<*> get() = if (help) HelpHome::class.java else MainActivity::class.java
}
