package zm.screenguide

// v0.176 (the owner, 29 Dec: "how can I share the app"): Share ScreenGuide, in the menu. The link is the file itself, of the version on this phone:
// a page with a list of files is hard to use for somebody new, and a phone with an older version is offered the newest by ScreenGuide itself.
object Invite {
    private const val FILES = "https://github.com/michaelmukungalindumbo-code/Screen-Guide/releases/download/"
    // The Play Store version sends people to the Play Store, never to a file
    fun text(version: String, pkg: String) = message(link(version, BuildConfig.SELF_UPDATE, pkg), BuildConfig.SELF_UPDATE)
    fun link(version: String, ownFiles: Boolean, pkg: String): String =
        if (ownFiles) "${FILES}v$version/ScreenGuide-$version.apk" else "https://play.google.com/store/apps/details?id=$pkg"
    fun message(link: String, ownFiles: Boolean): String = "ScreenGuide shows you where to tap on your phone, one step at a time.\n\n" +
        if (ownFiles) "1. Tap this link to download it:\n$link\n\n2. Open the file, then tap Install. If your phone asks, allow your browser to install apps." else "Get it here:\n$link"
}
