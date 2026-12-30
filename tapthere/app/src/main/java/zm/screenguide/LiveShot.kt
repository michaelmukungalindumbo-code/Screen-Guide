package zm.screenguide

// v0.177 (the owner, 29 Dec: "Why can't the get help feature work like proper screen share?"): the helper can see the screen itself, as a picture
// each time it changes, when the person chooses that for this one time. The rules, without Android: what is never shown, what is painted over
// before a picture leaves the phone, and when a new one is worth its data.
object LiveShot {
    const val WIDTH = 540; const val QUALITY = 50
    const val EVERY_MS = 1000L                               // one picture a second at most
    const val HURRY_MS = 450L; const val SOON_MS = 350L      // v0.179: but the ring they asked for, or a new page, does not wait that long
    const val WAIT_S = 3.0; const val HELD_MS = 700L         // the line to the server stays open this long; an older server answers sooner
    const val BUSY = 12; const val SLOW_MS = 3000L           // a video or a game: after 12 in a row, one every 3 seconds
    const val LOOK_MS = 4000L                                // the phone reported nothing: look anyway now and then
    const val MOST = 3000                                    // a page with more parts than this cannot be checked in time: no picture of it
    const val TRIES = 6                                      // so many pictures that did not work: the words, until the next page

    // ---- Never shown, neither as words nor as a picture ----
    // Mobile money without an app: the network's own menu (*115#) is a small window of the phone itself, and so is the SIM card's menu.
    // The same part of the phone has ordinary pages (mobile networks): those fill the screen, or are lists to choose from.
    fun networkMenu(pkg: String, height: Int, screenH: Int, choices: Boolean): Boolean =
        pkg == "com.android.stk" || pkg.endsWith(".stk") || pkg == "com.android.phone" && !choices && height in 1 until screenH * 9 / 10
    private val money = Regex("\\b(?:enter|type|confirm|create|re-?enter)\\b.{0,24}\\b(?:pin|passcode|password|otp|cvv)\\b|\\b(?:account|available|current|wallet|new|momo|mobile money|airtel money) balance\\b" +
        "|\\bcard number\\b|\\bcvv\\b|\\bone[- ]time (?:pin|password|passcode|code)\\b|\\bverification code\\b", RegexOption.IGNORE_CASE)
    fun moneyPage(words: List<String>): Boolean = words.any { money.containsMatchIn(it) }

    // ---- Painted over ----
    // A text with a code, a PIN or a balance in it: all of it. Otherwise only its long numbers.
    private val code = Regex("\\b(?:otp|pin|passcode|password|code|balance|bal)\\b", RegexOption.IGNORE_CASE)
    fun secret(text: String): Boolean = code.containsMatchIn(text) && text.any { it.isDigit() }
    fun cover(text: String, typed: Boolean = false): List<IntRange> = if (secret(text)) listOf(0 until text.length) else Numbers.places(text, typed)
    // One digit in a box of its own: a code is being typed
    fun oneDigit(text: String, box: Boolean) = box && text.trim().length == 1 && text.trim()[0].isDigit()
    // Only a name for screen readers, with a number in it: on the screen it is a small picture (the call button), which shows no number
    fun onlyIcon(w: Int, h: Int, density: Float) = w <= 72 * density && h <= 72 * density

    // v0.179 (the owner's test, 29 Dec): while a menu or a pop-up is open, Android does not tell what is behind it, and a number there was not painted
    // over. Now only what was checked is ever sent. Is this part the whole screen (all but the bars at the top and bottom)? l, t, r, b.
    fun wholeScreen(l: Int, t: Int, r: Int, b: Int, w: Int, h: Int) = l <= w * 2 / 100 && r >= w * 98 / 100 && t <= h * 12 / 100 && b >= h * 85 / 100
    // Android's own questions and lists fill the screen, and the page before shows through them: only their own content counts as checked
    private val through = listOf("permissioncontroller", "packageinstaller", "intentresolver", "systemui", "com.google.android.gms")
    fun seeThrough(pkg: String) = pkg == "android" || through.any { pkg.contains(it) }
    // The same letters in the same place as in the picture before, also when it is darker now (a window of the app that lets the page before show
    // through): grey copies of that place. Nothing to see in it: no.
    const val PW = 24; const val PH = 6
    fun alike(a: IntArray, b: IntArray): Boolean {
        if (a.size != b.size || a.isEmpty()) return false
        val ma = a.average(); val mb = b.average(); var ab = 0.0; var aa = 0.0; var bb = 0.0
        for (i in a.indices) { val x = a[i] - ma; val y = b[i] - mb; ab += x * y; aa += x * x; bb += y * y }
        return aa > a.size * 9 && bb > a.size * 1 && ab / Math.sqrt(aa * bb) > 0.88
    }
    // The words and the picture belong together: the buttons are where they were before and after it was taken
    fun steady(was: List<String>, now: List<String>): Boolean { val n = now.toSet(); return was.isEmpty() && now.isEmpty() || was.count { it in n } >= maxOf(was.size, now.size) * 0.9 }

    // ---- When to send ----
    const val TW = 54; const val TH = 120
    // Has the picture changed? Small grey copies, without the places our own ring and card are in (l, t, r, b in the copy): the ring moves all the time
    fun changed(was: IntArray?, now: IntArray, ours: List<IntArray>): Boolean {
        if (was == null || was.size != now.size) return true
        var n = 0
        for (i in now.indices) {
            if (Math.abs(was[i] - now[i]) <= 24) continue
            val x = i % TW; val y = i / TW
            if (ours.none { x >= it[0] && x <= it[2] && y >= it[1] && y <= it[3] } && ++n >= 6) return true
        }
        return false
    }
    // The picture's height for a screen this wide and high: an even number
    fun tall(w: Int, h: Int) = if (w <= 0) WIDTH * 2 else (h * WIDTH.toLong() / w).toInt() / 2 * 2
    fun gap(inARow: Int) = if (inARow > BUSY) SLOW_MS else EVERY_MS
    // The place the helper touched is still there: most buttons are where they were (their words and places)
    fun samePage(was: Set<String>, now: Set<String>) = if (was.isEmpty()) now.isEmpty() else was.count { it in now } >= was.size * 0.7

    // Said to the person. English only: no checked Nyanja or Bemba words for these yet.
    const val JOINED = "Your helper is here and sees your screen. Open the app you need help with. To answer them, tap Speak or Type."
    const val SHARING = "Your helper can see your screen. Tap here to stop."
    const val NO_PICTURES = "The pictures of your screen are not working now. Your helper sees the words."
    const val ASK_FIRST = "Your phone asks you first: tap \u201CStart now\u201D."
    const val SAID_NO = "To show your screen, tap it again and then tap \u201CStart now\u201D. Or show only the words."
    const val ONLY_WORDS = "Your helper now sees only the words on your screen."
}
