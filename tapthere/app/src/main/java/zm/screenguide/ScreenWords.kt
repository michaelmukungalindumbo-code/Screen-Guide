package zm.screenguide

// The tag after each screen word that goes to the server, so the AI knows what the word is. The phone reads the screen;
// the deciding is here, so it can be tested.
// [switch] its row has an on/off switch; [selected] a tab already chosen; [tap] can be tapped; [text] plain text;
// [typing] a text box that is open, with the keyboard up. 5 Nov: in the Play Store the search box read the same before
// and after it was tapped ("Search apps & games [tap]"), so the guide said "tap the search box" again and again.
object ScreenWords {
    // v0.155 (#108, and the owner's phone, 23 Dec: "Tap your profile picture" in the Play Store with no ring): Google's apps
    // name that button "Signed in as <name> <email>. Account and settings". A word with an email never leaves the phone, so
    // the helper did not know the button was there. The owner agreed (23 Dec): it is sent as "Account and settings", never
    // the name or the email. null: any other word.
    const val ACCOUNT = "Account and settings"
    fun account(t: String?): String? {
        val s = t?.trim() ?: return null
        return if (s.startsWith("signed in as", true) || (s.contains("@") && (s.contains(ACCOUNT, true) || s.contains("signed in as", true))) ||
            endsAccount.containsMatchIn(s)) ACCOUNT else null
    }
    private val endsAccount = Regex("[\\n.,;]\\s*account (and|&) settings\\W*$", RegexOption.IGNORE_CASE)   // v0.161: "<name>. Account & settings", with no email
    // v0.161 (#154, the owner's phone, 23 Dec): "Tap your profile picture" in Google Photos still had no ring. Photos gives
    // that button some other name, and it was left out for its length or its email. In Google's own apps it is always the
    // small round picture at the top right, the last one there: found by its place when its name cannot be used.
    class Top(val name: String, val tap: Boolean, val l: Int, val t: Int, val r: Int, val b: Int)
    fun accountDisc(pkg: String, all: List<Top>, sw: Int, sh: Int, d: Float): Int {
        if (!(pkg.startsWith("com.google.") || pkg == "com.android.vending") || all.any { it.tap && account(it.name) != null }) return -1
        val bar = all.filter { it.tap && it.t < sh * 0.16 && it.l > sw * 0.7 && it.r - it.l < sw * 0.3 }
        val last = bar.maxByOrNull { it.r } ?: return -1
        val w = last.r - last.l; val h = last.b - last.t
        if (w < 24 * d || w > 72 * d || kotlin.math.abs(w - h) > 16 * d) return -1
        // Its name is one that is never sent (an email, or too long); a button with a usable name says itself what it is
        val here = bar.filter { it.l < last.r && last.l < it.r && it.t < last.b && last.t < it.b }
        return if (here.any { it.name.length > 2 && shareable(it.name, true) == null } && here.none { it.name.length > 2 && shareable(it.name, true) != null }) all.indexOf(last) else -1
    }
    // Test phones: the shape of a name that was left out, so the next report shows how an app writes it: only these plain
    // words, everything else as "…"
    private val plainWords = setOf("signed", "in", "as", "account", "settings", "google", "and", "backup", "complete", "is", "on", "off", "one", "member",
        "menu", "profile", "picture", "photo", "open", "manage", "your", "new", "notifications", "with")
    fun shape(name: String): String = name.split(Regex("\\s+")).filter { it.isNotEmpty() }.map { w ->
        val k = w.lowercase().trim { !it.isLetterOrDigit() }; if (k in plainWords) k else "\u2026" }
        .fold(ArrayList<String>()) { a, w -> if (!(w == "\u2026" && a.lastOrNull() == w)) a.add(w); a }.joinToString(" ").take(80)
    // v0.176: Samsung names the buttons of a contact with the number spelled out ("Voice call, + 1 2 3 4 5 6 7 8 9"). The number never leaves the
    // phone, and the button is still known, as "Voice call": the name in front of the number. null: any other word.
    private val named = Regex("^(\\p{L}[\\p{L} ]{2,29}?)\\s*(?:,\\s*\\+?|\\+)\\s*(?=[\\d(])")
    fun beforeNumber(t: String?): String? { val s = t?.trim() ?: return null; val m = named.find(s) ?: return null; return m.groupValues[1].takeIf { Numbers.starts(s.substring(m.range.last + 1)) } }
    // A word as it may be sent: null when it is empty, long, or holds an email or a long number
    fun shareable(t: String, tappable: Boolean): String? {
        account(t)?.let { return if (tappable) it else null }
        beforeNumber(t)?.let { return if (tappable) it else null }
        return t.takeUnless { it.isEmpty() || it.length > 50 || Numbers.has(it, 5) || it.contains("@") }
    }

    // v0.107 (the owner's phone, 11 Nov, Drive's scan page): "I cannot read the words in this app" on a page with Enhance,
    // Filters, Crop, Discard scan and Next on it. The window Android calls "active" had no words; the page's buttons
    // were in another of the app's windows, which was only read when it lay on top. With no words at all in the usual
    // place, every other window of an ordinary app is read too (never ScreenGuide's own, the keyboard, the phone's bars,
    // or a money app).
    fun readOtherWindows(words: Int) = words == 0
    fun otherWindowOk(pkg: String?, own: String, blocked: List<String>): Boolean =
        !pkg.isNullOrEmpty() && pkg != own && !pkg.contains("systemui", true) && !pkg.contains("inputmethod", true) && blocked.none { pkg.contains(it, true) }
    // v0.113 (the owner's phone, 11 Nov, "This issue keeps appearing"): Drive's camera and scan pages share no words at
    // all, in any window. That used to be the end of the guide. Now the helper is asked anyway, once for each such
    // screen: it says it cannot see the screen and what people usually tap there (the server's "blind step"; it never
    // points). The old words stay for when that cannot be asked again so soon.
    // One screen: the app, and when it last opened a new page (a camera picture moving does not make it a new screen)
    fun blindKey(pkg: String, pageOpenedAt: Long) = "$pkg/$pageOpenedAt"
    fun askBlind(key: String, lastKey: String, sinceMs: Long) = key != lastKey || sinceMs > 20_000L

    // v0.114 (the owner's test of 0.113, 11 Nov): the helper's words for a screen it cannot see were replaced a moment
    // later by "Looking at your screen…" and then by the old "I cannot read the words" card, over and over. They now stay
    // for as long as that screen does. Test phones also see, on the card itself, what was found there (the test strip's
    // own line did not show in his recordings).
    fun blindCard(helperSaid: String, oldWords: String, tester: Boolean, found: String): String =
        helperSaid.ifBlank { oldWords } + (if (tester) "\n[Test: $found]" else "")
    // How many screens with no words have come in a row (the helper is told: the second is the page AFTER the first)
    fun blindRow(row: Int, newScreen: Boolean, hasWords: Boolean) = if (hasWords) 0 else if (newScreen) row + 1 else row

    // v0.115 (#73, the owner's phone, 11 Nov, "Install … from the Play Store"): Play Store's search box was open with the
    // keyboard up, and the guide said "Tap the search bar" again. An open box is marked [typing] so the helper says what
    // to type, but this box did not say it was the one being typed in. With the keyboard up and no box marked, the
    // screen's text box is marked; if the screen names no box at all, one line says a box is open.
    const val OPEN_BOX = "Text box [typing]"
    fun withKeyboard(labels: List<String>, boxes: List<Int>, keyboardUp: Boolean): List<String> {
        if (!keyboardUp || labels.any { it.endsWith("[typing]") }) return labels
        val i = boxes.firstOrNull { it in labels.indices } ?: return labels + OPEN_BOX
        return labels.mapIndexed { k, l -> if (k == i) l.substringBeforeLast(" [") + " [typing]" else l }
    }

    // v0.117 (the owner, 12 Nov: screen pictures "when allowed… would help with the accuracy"): words are not enough not
    // only when there are almost none, but when nothing on the screen that can be tapped has a name (icons only: a tick,
    // an arrow, a camera button). Then, for people who said yes, a picture of the screen goes with the step.
    fun wordsShort(labels: List<String>): Boolean =
        labels.size < 3 || labels.none { l -> isSwitch(l) || listOf("[tap]", "[typing]", "[selected]").any { l.endsWith(it) } }
    // Screen pictures, offered at setup with the other extra help (ticked, the person chooses). Someone who said no before
    // is asked once more, at the next start, with the clearer words: never again after that.
    const val PICTURES = "Screen pictures: when a screen's words are not enough (buttons with only an icon, or a screen with no words), " +
        "ScreenGuide sends a picture of that screen to find the button. Never on bank, money or password screens."
    fun offerPicturesAgain(sdk: Int, decided: Boolean, saidYes: Boolean, askedAgain: Boolean) = sdk >= 30 && decided && !saidYes && !askedAgain

    // Test phones: what was there when no words were found, so the next recording shows the cause
    fun noWordsNote(things: Int, windows: Int) = "No words found: $things thing" + (if (things == 1) "" else "s") + " with no name, in $windows window" + (if (windows == 1) "" else "s") + "."

    // v0.122 (the owner's phone, 13 Nov, Infinix's Wi-Fi page): "Tap the switch next to Wi-Fi to turn it on." on step after
    // step, with Wi-Fi already on: the helper was told the row had a switch, never whether it was on. Now it is told:
    // [switch on], [switch off] ([switch] when the phone does not say; servers before 0.95 read only [switch]).
    // v0.123: a round choice in a list (one of several, like "30 seconds" among the screen timeouts) is not an on/off
    // switch: the one chosen is [selected], as a chosen tab is, and the others are [tap]. Before, every such row was a
    // "[switch]", and the helper could say "Tap the switch next to 2 minutes", or ask for the one already chosen.
    fun tag(switch: Boolean, selected: Boolean, short: Boolean, tappable: Boolean, editable: Boolean, focused: Boolean, on: Boolean? = null,
            choice: Boolean = false): String = when {
        switch && choice -> if (on == true) "[selected]" else if (tappable) "[tap]" else "[text]"
        switch -> when (on) { true -> "[switch on]"; false -> "[switch off]"; null -> "[switch]" }
        editable && focused -> "[typing]"
        selected && short && tappable -> "[selected]"
        tappable -> "[tap]"
        else -> "[text]"
    }

    // A round choice, by the kind of thing Android says it is: a radio button, or a list row with a tick of its own
    // (CheckedTextView, as in the phone's own lists of choices). Never a switch, a toggle or a tick box (CheckBox).
    fun isChoice(className: String?): Boolean {
        val c = className ?: return false
        return c.contains("RadioButton") || c.endsWith("CheckedTextView")
    }
    fun isSwitch(label: String) = label.endsWith("[switch]") || label.endsWith("[switch on]") || label.endsWith("[switch off]")

    // v0.122 (the same test): the ring stayed on the word "Wi-Fi", not on its switch. On that page the switch is not inside
    // the word's row in the phone's list of things on the screen, only beside it on the screen. A switch on the same line,
    // to the right of the word's start, belongs to that word: the one nearest its middle. -1: none.
    class Box(val l: Int, val t: Int, val r: Int, val b: Int) { val cy get() = (t + b) / 2; val h get() = b - t }
    fun rowSwitch(word: Box, switches: List<Box>): Int {
        if (word.h <= 0) return -1
        var best = -1; var bestD = Int.MAX_VALUE
        switches.forEachIndexed { i, s ->
            val d = kotlin.math.abs(s.cy - word.cy)
            val sameLine = s.cy >= word.t - word.h / 2 && s.cy <= word.b + word.h / 2
            if (s.h > 0 && s.l >= word.l && word.h <= 4 * s.h && sameLine && d < bestD) { best = i; bestD = d }
        }
        return best
    }
}
