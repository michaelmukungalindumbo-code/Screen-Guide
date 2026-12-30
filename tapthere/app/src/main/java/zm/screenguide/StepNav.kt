package zm.screenguide

// ◀ and ▶ on the instruction card (6 Nov, the owner's idea; he chose arrows on the card). ScreenGuide never taps for
// the person: ◀ shows the earlier instruction again (with its ring, when its button is on this screen), and ▶ moves on:
// the next step of a numbered guide, or, in a Smart guide, the AI is told they skipped this one and gives the next step
// or another way. A step shown by an arrow stays until the screen changes or PEEK_MS pass; then the guide goes on as usual.
object StepNav {
    const val PEEK_MS = 8000L

    // v0.147 (#131): after they tap their own item on a step that says to choose ("Tap the video you want."), the button
    // that finishes choosing, if the screen has one: Done, Add or Select (with or without a count). null: ask as before.
    private val chooseSay = Regex("\\b(?:you want|your (?:photo|picture|video|file|document|image)s?)\\b", RegexOption.IGNORE_CASE)
    private val finishWord = Regex("^(?:done|add|select)(?:\\s*\\(\\d+\\))?$", RegexOption.IGNORE_CASE)
    fun chosenNext(say: String, words: List<String>): String? =
        if (!chooseSay.containsMatchIn(say)) null else words.map { it.trim() }.firstOrNull { finishWord.matches(it) }
    // v0.148 (the owner's Infinix, 9 Dec): newer screens, like the phone's photo picker, never report a tap (his Teach test
    // said "0 taps seen" in Drive, its scanner and the home screen), so v0.147's "after their tap" may never come there.
    // Choosing shows on the screen anyway: the count beside Done goes up ("9" to "10", "Done" to "Done (1)", "1 selected").
    private val countWord = Regex("^(\\d{1,3})$|\\((\\d{1,3})\\)$|^(\\d{1,3}) selected$", RegexOption.IGNORE_CASE)
    private fun counts(words: Set<String>): Set<Int> =
        words.mapNotNull { w -> countWord.find(w.trim())?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull() }.toSet()
    fun countChanged(asked: Set<String>, now: Set<String>): Boolean {
        val n = counts(now); val a = counts(asked)
        return n.isNotEmpty() && n != a && (n.maxOrNull() ?: 0) > (a.maxOrNull() ?: 0)
    }
    // v0.156 (the owner's phone, 23 Dec, "How to upload content on YouTube"): in the phone's photo picker he only scrolled, and
    // each scroll said "Looking…", asked the helper again, and brought back the same "Tap the video you want." While they
    // choose their own item, a scrolled list is the same step: its fixed buttons (Photos, Collections, Done…) are still
    // there and only the items (their dates, lengths, the count) changed. A page with other buttons is a new screen.
    private val itemWord = Regex("^(?:\\d{1,2}(?::\\d{2}){1,2}|\\d{1,3}|(?:photo|video|image|picture|screenshot|motion photo|gif|live photo)\\b.*\\d.*|" +
        "(?:today|yesterday|recent|(?:mon|tues|wednes|thurs|fri|satur|sun)day|(?:jan|febr)uary|march|april|may|june|july|august|" +
        "(?:septem|octo|novem|decem)ber)\\b.*)$", RegexOption.IGNORE_CASE)
    fun stillChoosing(say: String, asked: Set<String>, now: Set<String>): Boolean {
        if (!chooseSay.containsMatchIn(say)) return false
        val fixed = asked.filter { it.isNotBlank() && !itemWord.matches(it.trim()) }
        val left = fixed.count { it in now }
        return left >= 3 && left * 10 >= fixed.size * 6
    }

    // v0.164 (the owner's phone, 23 Dec, looking for a job in Chrome): "tap the company's official website that you want". Every scroll
    // of Google's list asked the helper again: four cards in ten seconds, in other words each time, and the step number went
    // from 4 to "Almost there" with nothing tapped. A web page has few fixed buttons (stillChoosing needs them), and Chrome hides
    // its own bar while they scroll. What they are choosing, or null: "job" in "Tap the job you want."
    private val theirs = Regex("([\\p{L}\\p{N}'\u2019+-]+)\\s+(?:(?:that|which)\\s+)?(?:you\\s+(?:want|need|like|prefer)\\b|if\\s+you\\s+see\\s+it\\b)", RegexOption.IGNORE_CASE)
    fun choiceOf(say: String): String? = theirs.find(say)?.groupValues?.get(1)?.lowercase()
    fun sameChoice(a: String, b: String): Boolean = choiceOf(a).let { it != null && it == choiceOf(b) }

    // Still the list they are choosing from? last: its words at the last look, not at the first one, so a long scroll is
    // many small ones. scrolled: a list moved since then. A way out or an Apply button that was not there is a page they opened.
    private val opened = Regex("^(?:apply\\b.*|close|back|navigate up|job description|show full description)$", RegexOption.IGNORE_CASE)
    private fun pageWords(s: Set<String>) = s.filter { it.isNotBlank() && !browserBar(it) }.toSet()
    // Another page, though no tap was seen (Chrome does not always say so): not one word of the last look is left, or a way
    // out or an Apply button came. A list flung far still has some words that all its rows have.
    fun newPage(last: Set<String>, now: Set<String>): Boolean {
        val a = pageWords(last); val b = pageWords(now)
        return a.isNotEmpty() && b.isNotEmpty() && (b.none { it in a } || (b - a).any { opened.matches(it.trim()) })
    }
    fun sameList(say: String, last: Set<String>, now: Set<String>, scrolled: Boolean): Boolean {
        if (choiceOf(say) == null || last.isEmpty() || now.isEmpty()) return false
        val a = pageWords(last); val b = pageWords(now)
        if ((b - a).any { opened.matches(it.trim()) }) return false
        if (!scrolled) return a.isNotEmpty() && sameWords(a, b)
        val both = a.intersect(b).size
        return both >= 3 && both * 4 >= minOf(a.size, b.size)
    }

    // v0.164 (the same recording): Chrome opened on a page that was still white. The helper got only Chrome's own buttons and
    // said "Tap New tab to open a new page for your search."; the page was there before that answer, and "Tap Jobs" took its
    // place a moment later, as step 3. In a browser with nothing below its bar, wait a little before asking.
    private val browsers = listOf("chrome", "browser", "firefox", "opera", "brave", "emmx", "phoenix")
    fun browser(pkg: String): Boolean = browsers.any { pkg.contains(it, true) }
    private val barWord = Regex("^(?:web ?view|open the home page|home|new tab|(?:switch or close|search) tabs|tab switcher|\\d+ (?:open )?tabs?\\b.*|" +
        "customi[sz]e and control google chrome\\b.*|more options|refresh|reload|stop loading|(?:view )?site information|" +
        "(?:your )?connection (?:to this site )?is (?:not )?(?:secure|private)\\b.*|search or type (?:web address|url)|(?:https?://)?(?:[\\w-]+\\.)+[a-z]{2,}(?:/\\S*)?)$", RegexOption.IGNORE_CASE)
    fun browserBar(word: String): Boolean = barWord.matches(word.trim())
    // words: each word on the screen and the middle of its place, top to bottom. h: the height of the screen.
    fun webPageEmpty(pkg: String, words: List<Pair<String, Int>>, h: Int): Boolean =
        browser(pkg) && words.isNotEmpty() && words.none { (w, y) -> w.isNotBlank() && y > h * 0.17 && y < h * 0.92 && !browserBar(w) }
    const val WHITE_MS = 5000L   // then the helper is asked anyway: a page this phone cannot read

    // The answer is about a page that had only a few words when we asked, and now it is all there: not said, not a step; ask again.
    fun pageCame(asked: Set<String>, now: Set<String>): Boolean =
        asked.size in 1..12 && now.size >= 2 * asked.size && (now - asked).size >= 8

    // v0.164: a scroll is not a step done: the number on the card stays (StepNav.samePageNote, but typing is something they did)
    // stepHere: the last step is still the step (a tap, a new page or typing ends it). They scrolled its button out of sight, or
    // back: what is said then is still the same step of the plan.
    // v0.172 (GitHub's phone, 28 Dec): Chrome says "scrolled" by itself while a page opens. Read a moment later, that looked like the person
    // scrolling, and the job they had just opened stayed "Step 3". A scroll within a second of a new page is the page's own.
    const val OPENING_MS = 1000L
    fun settled(pageAt: Long) = if (pageAt == 0L) 0L else pageAt + OPENING_MS
    fun counts(note: String, stepHere: Boolean = false, scrolledAt: Long = 0L, since: Long = 0L): Boolean =
        !note.startsWith("They scrolled") && !note.startsWith("They waited") && !(stepHere && scrolledAt > since && !note.startsWith("They typed"))

    // v0.164 (the same recording): the ring stayed where the search box had been for almost two seconds while the page moved under
    // it: Chrome says where things are only later. If the list under the ring moved and the ring's button seems not to have, the
    // ring waits out of sight until the page rests. box: the list that moved; r: the ring's button.
    fun movedUnder(boxL: Int, boxT: Int, boxR: Int, boxB: Int, l: Int, t: Int, r: Int, b: Int): Boolean =
        (l + r) / 2 in boxL..boxR && (t + b) / 2 in boxT..boxB
    const val RING_REST_MS = 1200L

    // v0.164 (the same recording): the finger that shows the scroll lay on the card's words. How far from the bottom it goes:
    // above the card when the card is at the bottom, if there is room for it; else where it was. All in pixels.
    fun swipeUpFrom(usual: Int, cardFromBottom: Int?, cardH: Int, gap: Int, swipeH: Int, h: Int, top: Int): Int {
        val y = if (cardFromBottom == null || cardH <= 0) usual else maxOf(usual, cardFromBottom + cardH + gap)
        return if (y + swipeH <= h - top) y else usual
    }

    // v0.165 (the owner's phone, 24 Dec, deleting a WhatsApp group): "Tap the group you want" lay on the first row of the list, his
    // group; and at the end of the group's page the card lay on "Leave group", so he had to drag it away. A list can be
    // scrolled up from under a card at the bottom, but its first rows cannot go lower, and its last ones cannot go higher.
    // Where the card goes on a step with no ring: true: top, false: bottom, null: as before (cardTop). atEnd: they are at the end of
    // the list. Pickers of photos keep their own rule: their Done is at the bottom.
    private val media = setOf("photo", "photos", "video", "videos", "picture", "pictures", "image", "images")
    private val scrollSay = Regex("\\bscroll (?:up|down)\\b", RegexOption.IGNORE_CASE)
    fun listEdge(say: String, atEnd: Boolean): Boolean? {
        val what = choiceOf(say)
        if ((what == null || what in media) && !scrollSay.containsMatchIn(say)) return null
        return atEnd
    }

    // v0.165 (the same recording): he tapped WhatsApp, it opened, and the ring stayed for two seconds; phones like his say late, or
    // never, that something was tapped. The card hears that the screen was touched somewhere (never where): the ring goes a
    // moment later, and comes back if nothing happened. Not for a scroll, a key of the keyboard, or our own buttons.
    const val TOUCH_LOOK_MS = 250L; const val TAP_HIDE_MS = 1200L; const val OPEN_HIDE_MS = 2600L
    fun tapHides(ring: Boolean, keyboard: Boolean, touchAt: Long, scrollAt: Long, ownAt: Long): Boolean =
        ring && !keyboard && scrollAt < touchAt && kotlin.math.abs(ownAt - touchAt) > 300

    // v0.165 (the same recording): he pressed and held the group. WhatsApp ticked it and showed its bin, and the card stayed on "Tap the
    // group you want" for ten seconds. New buttons that act on what is ticked: another screen, though the list is still there.
    private val actsOn = listOf("delete", "archive", "mute", "pin", "forward", "copy", "star", "reply", "move", "remove", "hide")
    fun ticked(asked: Set<String>, now: Set<String>): Boolean =
        (now - asked).map { it.trim().lowercase() }.filter { it.length <= 24 }.mapNotNull { w -> actsOn.firstOrNull { w == it || w.startsWith("$it ") } }.distinct().size >= 2

    // v0.165: WhatsApp's help says "Exit group", his phone "Leave group": the helper asked for one and the phone had the other, so the
    // guide went on saying "Scroll down" with it on the screen. Other names of what they scroll to.
    private val sameThing = listOf(setOf("leave group", "exit group"), setOf("my phone", "about phone", "about device", "about tablet"), setOf("trash", "bin", "recycle bin"),
        setOf("languages & input", "language & input", "languages and input"), setOf("system update", "software update"), setOf("log out", "sign out"))
    fun alsoCalled(name: String): List<String> = name.trim().lowercase().let { n -> listOf(name) + (sameThing.firstOrNull { n in it }?.filter { it != n } ?: emptyList()) }

    // v0.165: the card was dragged. How far from the bottom the finger that shows the scroll goes: its usual place, or above or below the
    // card where it is now; null: no room, so no finger. All in pixels, from the top of the screen.
    fun swipeClear(usual: Int, cardTop: Int, cardBottom: Int, gap: Int, swipeH: Int, h: Int, top: Int): Int? {
        fun free(y: Int) = y >= gap && h - y - swipeH >= top && (h - y <= cardTop - gap / 2 || h - y - swipeH >= cardBottom + gap / 2)
        return listOf(usual, h - cardTop + gap, h - cardBottom - gap - swipeH).firstOrNull { free(it) }
    }

    // v0.156 (the same recording): the card went top, bottom, top, bottom, top in two seconds, as each "Looking…" and each
    // step chose its own edge again. With nothing pointed at: "Looking…" stays where the card is; the same words move only
    // to an edge that covers far fewer buttons (3 or more), new words to one that covers fewer (2 or more, as before).
    // wanted: the edge asked for. was: where the card is now, or null (no card yet, or it sat away from a ring).
    fun cardTop(wanted: Boolean, topBusy: Int, bottomBusy: Int, was: Boolean?, waiting: Boolean, sameWords: Boolean): Boolean {
        if (was != null && waiting) return was
        val margin = if (was != null && sameWords) 3 else 1
        return if (topBusy + margin < bottomBusy) true else if (bottomBusy + margin < topBusy) false else was ?: wanted
    }

    // v0.156 (the same recording): in the list of all apps, YouTube was the last row and only a thin slice of its icon
    // showed, so the ring was a thin line at the very bottom. A small thing (not a whole row), cut off by the end of its
    // list, with less than half of it showing: they scroll a little first.
    fun cutOff(top: Int, bottom: Int, width: Int, listBottom: Int, sw: Int): Boolean =
        width in 1..(sw / 2) && bottom >= listBottom - 2 && (bottom - top) * 2 < width
    fun swipeALittle(app: String) = "Swipe up a little to see \u201C$app\u201D."   // English only

    // v0.156: what was just asked is about the same page (they scrolled, or typed): the step's words stay while the helper
    // looks. On a new page they never come back after "Looking…" (seen: "Looking…", the old step, then the new one).
    fun samePageNote(note: String) = note.startsWith("They scrolled") || note.startsWith("They typed") || note.startsWith("They waited")

    // v0.157 (#149, the owner's phone, 23 Dec): he tapped Next, YouTube's "Add details" page was coming, and the helper was still
    // asked about the page before. "Tap Next" came for a page with no Next, and stayed until he pressed Help. The answer is
    // for the last page when its button was among the words asked about and is not on the screen now: look again.
    fun lateAnswer(button: String, asked: Set<String>, now: Set<String>): Boolean {
        fun k(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val b = k(button)
        return b.isNotEmpty() && asked.any { k(it) == b } && now.none { k(it) == b }
    }
    // That page also shares no words at all, and "no words" counted as the same screen. A page that stays without words this
    // long is a new one (a page still opening has none for a moment); so is one with words after one without.
    const val BLANK_MS = 1500L
    fun wordsCame(asked: Set<String>, now: Set<String>) = asked.isEmpty() && now.size >= 3

    // v0.157 (#148): "One moment. Your videos are still loading.": the helper looks again by itself after a few seconds, at
    // most WAIT_ASKS times in a row, even on a page whose words do not change (or that has none).
    private val waitWords = Regex("\\b(?:one moment|wait (?:a |for )|still loading|is loading|are loading)", RegexOption.IGNORE_CASE)
    fun waitSay(say: String) = waitWords.containsMatchIn(say)
    const val WAIT_MS = 4000L
    const val WAIT_ASKS = 3

    // v0.157: beside a ring the card is short, but it was cut after 12 words wherever that was: "Tap Close to close this menu and
    // go back to the plus", "…, so tap the arrow to go". A little over is kept whole; longer ones end before a joining word.
    private val joins = setOf("and", "or", "so", "then", "to", "if", "when", "because", "but", "which", "that", "for", "in", "on", "at",
        "with", "from", "until", "before", "after", "while")
    private val dangling = joins + setOf("go", "going", "tap", "press", "swipe", "scroll", "choose", "select", "open", "type", "the", "a", "an",
        "your", "is", "are", "it's", "you", "you're", "get")
    fun shorten(say: String, acts: Regex, max: Int = 12): String {
        val w = say.trim().split(Regex("\\s+"))
        if (w.size <= max + 2) return w.joinToString(" ")
        for (i in max downTo 3) {
            if (w[i].lowercase() !in joins && !w[i - 1].endsWith(",")) continue
            if (w[i - 1].lowercase().trim(',', '.', ':') in dangling) continue   // v0.159: "to leave the video editor and go."
            val part = w.take(i).joinToString(" ")
            val open = part.count { it == '\u201C' } > part.count { it == '\u201D' } || part.count { it == '"' } % 2 == 1
            if (!open && acts.containsMatchIn(part)) return part.trimEnd(',', ';', ':') + "."
        }
        return w.take(max).joinToString(" ")
    }

    // v0.157: with no ring, a tall card ("Waking up the helper…") lay over Change and Stop. Where the side buttons go so it does
    // not; null: they are free already, or there is no better place.
    fun offCard(y: Int, h: Int, minY: Int, maxY: Int, kbTop: Int?, card: IntRange, gap: Int): Int? =
        if (y >= card.last || y + h <= card.first) null else controlsPlace(y, h, minY, maxY, kbTop, null, card, gap).takeIf { it != y }

    // v0.146 (#132): how long our drawings are kept invisible before the picture of the screen is taken (it was 180 ms,
    // and ScreenGuide's own "Looking…" card was still in the picture on the owner's phone)
    const val SHOT_WAIT_MS = 400L

    // v0.145 (the owner's taught guide, 1 Dec, offline): "Tap Search" stayed after the search box was open, because its word
    // was still on the screen and the next step's result was not yet. A step that taps a box is done once the box is open
    // (it has the focus, or the keyboard is up). Not a step that itself says to type.
    fun chosen(now: Int, listStep: Int, steps: Int, onList: Boolean): Boolean = listStep >= 0 && now == listStep + 1 && now < steps - 1 && onList
    fun boxOpened(editable: Boolean, focused: Boolean, keyboard: Boolean, say: String) =
        editable && (focused || keyboard) && !saysType(say)
    // v0.181 (the owner's phone, 29 Dec): "Tap “Search Google or type URL”." stayed, with the box open: "type" is in the button's own name
    private val names = Regex("\u201C[^\u201D]*\u201D"); private val typeWord = Regex("\\btype\\b", RegexOption.IGNORE_CASE)
    fun saysType(say: String): Boolean = typeWord.containsMatchIn(names.replace(say, ""))

    // v0.150 (the owner's Infinix, 14 Dec, "Which app is using up my data?"): the side buttons (Repeat, Help, Change, Stop)
    // lay over the start of the ringed row, "SIM & Network Settings" and then "Data Usage". A row as wide as the screen
    // is covered on either side, and they went to the left, where its words are. For such a row they go right (its
    // words start on the left), and up or down, off the ring, its arrow and the step's card, if there is room.
    fun controlsEnd(tLeft: Int, tRight: Int, sw: Int, manualEnd: Boolean?): Boolean = when {
        tRight - tLeft > sw * 6 / 10 -> true                  // a whole row: away from its words
        manualEnd != null -> manualEnd                        // where the person put them
        else -> (tLeft + tRight) / 2 <= sw / 2                // the side away from the target
    }
    // The buttons' top: their usual place if nothing there is in the way, else the nearest place that is free; no such
    // place: their usual place. blocked: the parts of the screen to leave free, top to bottom.
    fun controlsY(y0: Int, h: Int, minY: Int, maxY: Int, blocked: List<IntRange>, gap: Int): Int {
        fun free(y: Int) = y >= minY && y + h <= maxY && blocked.none { y < it.last + gap && y + h > it.first - gap }
        if (free(y0)) return y0
        val tries = blocked.flatMap { listOf(it.last + gap, it.first - gap - h) } + listOf(minY, maxY - h)
        return tries.filter { free(it) }.minByOrNull { kotlin.math.abs(it - y0) } ?: y0
    }

    // v0.154 (the owner's phone, 23 Dec): the keyboard opened in the app search and the side buttons lay on its right-hand
    // keys: typing there pressed "Change". With the keyboard up they stay above it: off the ring and the card too if there
    // is room, else off the ring, else only off the keyboard. kbTop: the keyboard's top, or null when it is closed.
    fun controlsPlace(y0: Int, h: Int, minY: Int, maxY: Int, kbTop: Int?, ring: IntRange?, card: IntRange?, gap: Int): Int {
        val all = listOfNotNull(ring, card).sortedBy { it.first }
        if (kbTop == null || kbTop >= maxY) return controlsY(y0, h, minY, maxY, all, gap)
        val low = kbTop - gap
        fun fits(y: Int, b: List<IntRange>) = y >= minY && y + h <= low && b.none { y < it.last + gap && y + h > it.first - gap }
        for (b in listOf(all, listOfNotNull(ring))) controlsY(y0, h, minY, low, b, gap).let { if (fits(it, b)) return it }
        return maxOf(minY, minOf(y0, low - h))
    }

    // v0.169 (GitHub's small phone, "Deny" in Contacts permission): a row as wide as the screen, in the middle, and the card above it: no
    // place is free of both. Then the buttons keep off the card (it lay over "Repeat"), and may cover the end of the row, not its words.
    fun offTheCard(y: Int, y0: Int, h: Int, minY: Int, maxY: Int, kbTop: Int?, card: IntRange?, gap: Int): Int =
        if (card == null || y >= card.last || y + h <= card.first) y else controlsPlace(y0, h, minY, maxY, kbTop, null, card, gap)

    // v0.161 (the owner's Infinix, 23 Dec, v0.160): with the keyboard open, the card lay over Help, Change and Stop. The ring's
    // arrow is in the middle of the screen, not under the buttons at the side, so only the ring itself is in their way (null
    // when it is not in their column). side: the buttons' left and right; ring: left, top, right, bottom of its button.
    fun ringInWay(side: IntRange, l: Int, t: Int, r: Int, b: Int, margin: Int, arrow: Int, arrowHalf: Int, below: Boolean): IntRange? {
        if (side.first >= r + margin || side.last <= l - margin) return null
        val mid = (l + r) / 2
        val under = side.first < mid + arrowHalf && side.last > mid - arrowHalf
        return (t - margin - (if (under && !below) arrow else 0))..(b + margin + (if (under && below) arrow else 0))
    }
    // The card and the side buttons, one above the other over the keyboard, do not fit (a small phone, or many words): the
    // card goes beside the buttons, narrower. top: where the free part begins (under the ring, if the ring is above).
    fun cardBeside(top: Int, kbTop: Int, cardH: Int, cardGap: Int, sideH: Int, gap: Int): Boolean = top + gap + sideH + gap + cardH + cardGap > kbTop

    // v0.166 (GitHub's small phone, 24 Dec, Contacts): with the keyboard open, the card just above the keys lay on the box they type in. Where
    // the card hides less of the ring: true: at the top. topY, lowY: the card's top edge at either place; h: its height. All in pixels.
    fun cardToTop(ringTop: Int, ringBottom: Int, h: Int, topY: Int, lowY: Int, gap: Int): Boolean {
        fun over(y: Int) = maxOf(0, minOf(y + h, ringBottom + gap) - maxOf(y, ringTop - gap))
        return over(lowY) > over(topY)
    }

    // v0.161 (the same recording): he tapped "Photos", and for one look the phone gave the icon another place (the list was
    // being drawn again): the ring flew to "Phone" and back. A ring that goes with its button follows it up and down at
    // once (a list being scrolled); a move across and up or down at the same time counts once it is seen twice.
    fun strayMove(dx: Int, dy: Int, near: Int): Boolean = kotlin.math.abs(dx) > near && kotlin.math.abs(dy) > near

    // v0.161 (the owner's phone, 23 Dec): the ring on a spot in a picture ("Tap the arrow to go back") stayed 10 seconds
    // after he tapped it: the search had closed, the arrow was now a menu, but most of the page was the same. A word gone and
    // another in its place (numbers do not count: clocks, video times), or the keyboard gone or come: look again.
    fun spotChanged(asked: Set<String>, now: Set<String>, kbThen: Boolean, kbNow: Boolean): Boolean {
        fun words(s: Set<String>) = s.map { w -> w.filter { !it.isDigit() }.trim() }.filter { it.count { c -> c.isLetter() } >= 2 }.toSet()
        val a = words(asked); val b = words(now)
        return kbThen != kbNow || ((a - b).isNotEmpty() && (b - a).isNotEmpty())
    }
    const val SPOT_LOOKS = 3   // on one page, so a page that never stops changing does not ask again and again

    // v0.143 (the owner's phone, 28 Nov): the test strip lay on YouTube's Upload button, under the ring. Where the strip
    // must go so the ring shows: "top", "bottom", or null (it does not cover the ring: it stays).
    fun stripMove(sTop: Int, sBottom: Int, rTop: Int, rBottom: Int, h: Int): String? =
        if (sBottom <= rTop || sTop >= rBottom) null else if ((rTop + rBottom) / 2 > h / 2) "top" else "bottom"

    // v0.141 (#116, the owner's phone, 28 Nov): the step for YouTube's home page (10 words) came when his channel page was open
    // (40 words); the bottom bar they share was half of the 10, so it counted as the same screen and the late step stayed.
    // The same screen: most words shared, as before, and not a screen with many more words than the one asked about.
    // v0.151 (the owner's phone, 14 Dec, YouTube's "Add details" page): the helper was asked while the page was still loading
    // (a title, a back arrow and a spinner), and said "The page is loading. Wait a moment, then tap Next if it appears."
    // The page came (Caption your Short, Visibility, Select audience, Show more…) but needed 10 new words to count as a
    // new screen, so that step stayed. A screen of a few words grows into a new one with fewer: as many new words as it
    // had (at least 3, at most 10).
    fun sameWords(asked: Set<String>, now: Set<String>): Boolean {
        if (asked.isEmpty()) return true
        val shared = now.intersect(asked).size
        val grew = now.size >= 2 * asked.size && (now - asked).size >= asked.size.coerceIn(3, 10)
        return shared >= 0.5 * minOf(now.size, asked.size) && !grew
    }

    // v0.140 (the owner's Infinix, 27 Nov): "Something did not work" over a YouTube video with nothing wrong. In apps full of
    // other people's words (videos, web pages, the Play Store's app pages, news) a title, a comment or a hidden placeholder
    // is not this phone's error: there, error cards come only for a pop-up (a dialog).
    private val wordsApps = listOf("youtube", "chrome", "browser", "firefox", "opera", "musically", "tiktok", "vending", "news", "brave", "edge",
        // v0.144 (the owner's phone, 30 Nov): "Claude needs a newer version" over a chat in the Claude app. AI chats and email
        "anthropic", "openai", "bard", "deepseek", "grok", "copilot", "perplexity", "outlook")
    private val wordsPkgs = setOf("com.google.android.gm", "com.google.android.apps.gemini", "com.yahoo.mobile.client.android.mail")
    fun errorHere(pkg: String, className: String?): Boolean =
        (wordsApps.none { pkg.contains(it, true) } && pkg !in wordsPkgs) || (className ?: "").contains("Dialog", true)

    // v0.144 (the owner's phone, 30 Nov): "You typed Pla in the search box" on the Play Store, where nothing was typed; "Pla"
    // was typed in the home screen's search. What was typed counts only in the app it was typed in.
    fun typedHere(typedPkg: String, pkg: String) = typedPkg.isNotEmpty() && typedPkg == pkg

    // v0.139 (the owner's Infinix, 27 Nov): "This app needs a newer version", on ScreenGuide's own card, read as ScreenGuide
    // itself; and its guide, "Update this app in the Play Store", ended at Play Store's "Update all" (27 apps). The app is
    // named; with no name there is no guide. English only (no new Nyanja or Bemba words).
    fun updateSay(app: String?) = (app?.trim()?.ifEmpty { null } ?: "This app") + " needs a newer version. Update it in the Play Store, then open it again."
    fun updateGoal(app: String?): String? = app?.trim()?.ifEmpty { null }?.let { "Update $it in the Play Store" }

    // v0.137 (the owner's Infinix, 27 Nov, #109 #110): a ring on a spot found in a picture of the screen stayed in place after
    // he scrolled, and on the next page. The spot is only right on the screen in that picture: a new page (after a short
    // grace for the screen settling), a scroll, or words where there were none mean the helper must look again.
    fun spotMoved(stepAt: Long, screenAt: Long, scrolledAt: Long, askedNoWords: Boolean, nowNoWords: Boolean): Boolean =
        screenAt > stepAt + 300 || scrolledAt > stepAt + 300 || (askedNoWords && !nowNoWords)

    // v0.136 (the owner's Infinix, 27 Nov): a learned guide keeps the buttons tapped, not what the Smart guide read out at the
    // end ("Look at the list: YouTube uses …"), which changes every day. So a learned guide for a question ends with one look
    // by the Smart guide. A question: which, what, how much, how many, why, check, see, find out (in the goal, not its note).
    private val ANSWER_GOAL = Regex("\\b(which|what|how much|how many|why|check|see|find out)\\b")
    fun asksAnswer(goal: String?): Boolean = goal != null && ANSWER_GOAL.containsMatchIn(goal.substringBefore("(about:").lowercase())

    // v0.134 (the owner's Infinix, 26 Nov): "Turn on Hotspot" with the hotspot already on said "Well done!" and counted a skill
    // learned. A task already done when its guide starts says so (English only: no new Nyanja or Bemba words). null: a task
    // that ends with a tap or a page, as before.
    // v0.135 (the owner's Infinix, 26 Nov): Airplane mode stops mobile data, so "Turn on mobile data" said "Well done!" while
    // there was still no internet. Said first, before anything else (English only).
    fun planeFirst(doneWhen: String?, airplaneOn: Boolean): String? =
        if (doneWhen == "mobile_data_on" && airplaneOn) "Airplane mode is on, so mobile data cannot work. Turn it off first: " +
            "swipe down from the top of the screen (twice on some phones) and tap the plane. Then try again." else null

    fun alreadyOn(doneWhen: String?): String? = when (doneWhen) {
        "hotspot_on" -> "Hotspot is already on. To connect a laptop, open the laptop\u2019s Wi-Fi list and choose this phone\u2019s name."
        "wifi_on" -> "Wi-Fi is already on."
        "bluetooth_on" -> "Bluetooth is already on."
        "airplane_on" -> "Airplane mode is already on."
        "torch_on" -> "The torch is already on."
        "battery_saver_on" -> "Battery saver is already on."
        "data_saver_on" -> "Data saver is already on."
        "location_on" -> "Location is already on."
        "mobile_data_on" -> "Mobile data is already on."
        else -> null
    }

    // v0.130 (the owner's Infinix, 25 Nov): his Status post "How to use the past papers app" (taught before steps knew their
    // app) said "Step 2 of 4: Tap Search" on the home screen, with the ring on the phone's own Search bar, never "Tap Past
    // Papers ZM". A step that does not know its app could be looked for one step ahead. Now it waits while the step now is
    // still on the same screen and was not tapped. It goes ahead as before once that step is gone (the app opened), was
    // tapped, or the screen changed (a tap the app did not report). Built-in guides: as before.
    // v0.177 (GitHub's phone, 29 Dec): the same for steps that know their app. In the clock, "Tap Stopwatch, tap Timer" began at Timer,
    // because both tabs are there; in a chat, "Attach, then Camera" would ring the camera beside the box.
    fun holdNow(i: Int, now: Int, stepApp: String?, builtIn: Boolean, nowShown: Boolean, nowTapped: Boolean, sameScreen: Boolean): Boolean =
        !builtIn && stepApp != Teach.HOME && i > now && nowShown && !nowTapped && sameScreen

    // v0.130, #97: Android's names for common icons, in plain words for a first-time user (the ring shows where). English only.
    private val plainNames = mapOf("navigate up" to "the back arrow", "more options" to "the three dots",
        "open navigation drawer" to "the three lines", "show navigation drawer" to "the three lines")
    fun plainSay(say: String): String {
        val m = Regex("^Tap \u201C(.+)\u201D\\.$").find(say.trim()) ?: return say
        return plainNames[m.groupValues[1].trim().lowercase()]?.let { "Tap $it." } ?: say
    }

    // The same screen as before: most of its words are still there (a clock or one changed line does not count)
    fun sameScreen(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a.count { it in b } * 10 >= maxOf(a.size, b.size) * 7
    }

    // v0.130: Help in a taught, shared or built-in guide hands it to the helper. It was told only the task's name ("How to use
    // the past papers app") and went round in circles; now it also gets the guide's own steps as its plan (the server takes 6).
    // A step that only says "Tap the glowing row." is named by its button. Questions not yet answered are left out.
    fun helpPlan(steps: List<Step>, now: Int, lang: String): List<String> {
        val lines = steps.filter { it.match != listOf(Teach.ASK) }.map { st ->
            val say = (st.say[lang] ?: st.say["en"] ?: "").trim()
            val word = st.match.firstOrNull { !it.startsWith("@") }
            (if (word != null && !say.contains(word, true)) "Tap \u201C$word\u201D" else say).take(80)
        }.filter { it.isNotEmpty() }
        if (lines.size <= 6) return lines
        val from = now.coerceIn(0, lines.size - 6)
        return lines.subList(from, from + 6)
    }

    // v0.126 (the owner's Infinix, 25 Nov): Settings opened part-way down its list, and "Scroll down to find Sound &
    // vibration" was said even at the very bottom: the row was above. Down first; once the list cannot go further down but
    // can go up, up, and it stays up until the row shows (or the top is reached without it: down again).
    fun scrollUp(canDown: Boolean, canUp: Boolean, wasUp: Boolean): Boolean = canUp && (wasUp || !canDown)
    // English only: no new Nyanja or Bemba words
    fun scrollUpTo(w: String, l: String) = "Scroll up to find \u201C$w\u201D."

    // Numbered guides: the step each arrow shows, or null when there is none that way.
    fun back(index: Int, size: Int): Int? {
        if (size <= 0) return null
        val i = index.coerceIn(0, size - 1)
        return if (i > 0) i - 1 else null
    }
    fun skip(index: Int, size: Int): Int? = if (size > 0 && index + 1 < size) maxOf(index + 1, 0) else null

    // Smart guides: at is the place, in the instructions shown so far, of the one on the card now (the count, when it is
    // not among them, such as an error). The one before it, or null.
    fun before(at: Int): Int? = if (at > 0) at - 1 else null

    // Smart guides: the instructions worth going back to, oldest first. The same words twice in a row are kept once
    // (the newest copy, so the one on the card is found in the list).
    fun remember(shown: MutableList<Step>, s: Step, max: Int = 12) {
        val last = shown.lastOrNull()
        if (last != null && last.say == s.say && last.match == s.match) { shown[shown.size - 1] = s; return }   // the newest copy
        shown.add(s)
        while (shown.size > max) shown.removeAt(0)
    }

    // A numbered step that says "Tap the glowing row" is named by its row's words on this phone. For a step shown by ◀ ▶:
    // its row on this screen if it is here, else its row as it was when that step was shown, else the guide's own name
    // for it. Never another step's row (7 Nov: ◀ on "Tap Data Usage" showed "Step 2 of 4" with the words "Tap Data Usage").
    // null: the step's own words stay.
    fun rowName(say: String, onScreen: String?, seen: String?, match: List<String>): String? {
        if (!say.contains("glowing row")) return null
        return listOf(onScreen, seen, match.firstOrNull { !it.startsWith("@") })
            .firstNotNullOfOrNull { w -> w?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 } }
    }

    // v0.89: Help in a built-in guide could not reach the helper (no data, no credit, the server). English only: there
    // are no checked Nyanja or Bemba words for this yet.
    const val NO_HELPER = "I can't answer right now. Follow the ring."
    const val NO_HELPER_LOST = "I can't answer right now."   // v0.176: nothing is rung on this screen
    const val NO_HELPER_MS = 6000L

    // What the AI is told when the person skips its step
    fun skipNote(say: String): String =
        "They tapped Skip on “${say.trim().take(80)}”: it did not work for them, or they did it already. " +
            "Give the next step, or another way."

    // v0.98 (the owner's phone, 8 Nov: "Make words bigger" on Infinix): on the page a step leads to (its name is the page's
    // title), that step is done. There the brightness slider is called "Display brightness", step 2's own words ("Display
    // & brightness"), and the guide said "Tap Display brightness" with the ring on the slider, not "Scroll down to find
    // Font size".
    // v0.105 (the owner's tablet, Samsung): "Device care" is one of the Battery step's names AND the title of the page that
    // holds the "Battery" row. There the step is not done: another of its names is still a row to tap. (rows: the words
    // on the page that are not its title.)
    fun onPageOf(titles: List<String>, names: List<String>, rows: List<String> = emptyList()): Boolean {
        fun k(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val t = titles.map { k(it) }.filter { it.isNotEmpty() }.toSet()
        val hit = names.map { k(it) }.filter { it in t }.toSet()
        if (hit.isEmpty()) return false
        val r = rows.map { k(it) }.toSet()
        return names.none { k(it) !in hit && k(it) in r }
    }

    // v0.118: may this step of the guide be looked for on this screen? A step that knows where it was taught: only there.
    // A taught, shared or learned step that does not know (older recordings, guides from other phones): the one now and
    // the next only, never further ahead (that is how the past papers guide jumped to an "English" icon on the app list).
    // Built-in guides: as before (they skip steps a phone maker does not have).
    fun mayLook(i: Int, now: Int, stepApp: String?, pkg: String, home: Boolean, builtIn: Boolean): Boolean = when {
        stepApp == Teach.HOME -> home
        stepApp == Teach.INSIDE -> !home && i <= now + 1   // v0.161: in an app, which one is not known
        Teach.homeLike(stepApp ?: "", false) -> home   // v0.121: kept in a search screen by 0.118 to 0.120: a home step
        stepApp != null -> stepApp == pkg && (builtIn || i <= now + 1)   // v0.120: in its own app too, never further than the next
        builtIn -> true
        else -> i <= now + 1
    }
    // v0.121 (the same test): on the home screen, at a step taught inside an app (Drive's "Scan Document"), the card said
    // "Not on this screen? Swipe up to find it. Tap “Scan Document”." First that app must be opened. The app to open: the
    // step's own, or, for a part of another app with no icon (Google's scanner, opened by Drive), the last app before it
    // that has one. null: a home step, a built-in step, or a recording that does not know its apps (as before).
    fun appToOpen(apps: List<String?>, now: Int, hasIcon: (String) -> Boolean): String? {
        for (i in minOf(now, apps.size - 1) downTo 0) {
            val a = apps[i] ?: return null
            if (a == Teach.HOME || Teach.homeLike(a, false)) return null
            if (a != Teach.INSIDE && hasIcon(a)) return a
        }
        return null
    }
    // v0.161: another app than the guide's is open (FindApp.wrongApp): the package of the app this step needs, or null when
    // all is well. Only real apps, with an icon: not the phone's own panels, pickers and permission questions, nor a part
    // of the right app (Google's scanner, opened by Drive). At a home step: the app that step opens.
    private val notAnApp = listOf("systemui", "permissioncontroller", "packageinstaller", "inputmethod", "documentsui", "providers.media", "photopicker", "quicksearchbox")
    fun realApp(pkg: String, own: String, hasIcon: (String) -> Boolean) =
        pkg.isNotEmpty() && pkg != own && pkg != "android" && notAnApp.none { pkg.contains(it, true) } && hasIcon(pkg)
    fun wrongApp(apps: List<String?>, now: Int, front: String, home: Boolean, own: String, hasIcon: (String) -> Boolean): String? {
        if (home || front in apps || !realApp(front, own, hasIcon)) return null
        val at = apps.getOrNull(now)
        val want = if (at == Teach.HOME) apps.drop(now + 1).firstOrNull { it != null && it != Teach.HOME && it != Teach.INSIDE } else appToOpen(apps, now, hasIcon)
        return want?.takeIf { hasIcon(it) }
    }
    // v0.161 (seen on GitHub's test phone): the right app was open, its next button not on the screen yet, and the card still
    // said to open it. The steps on the home screen are done once the app they open is in front: the first step inside it.
    fun inItsApp(apps: List<String?>, now: Int, front: String): Int {
        if (now !in apps.indices || apps[now] != Teach.HOME) return now
        val j = (now + 1 until apps.size).firstOrNull { apps[it] != Teach.HOME } ?: return now
        return if (apps[j] == front) j else now
    }
    // v0.161: an app a placed guide went on to from its own app (a scanner, a viewer) counts as that app; after the home
    // screen it does not. was: were we in the guide's app until now? Returns where we are, and whether we still are in it.
    fun placedIn(front: String, home: Boolean, its: String, was: Boolean): Pair<String, Boolean> =
        if (front == its) its to true else if (home) front to false else (if (was) its else front) to was
    // v0.161 (the same recording, and the same on GitHub's test phone): "Tap “Search”." was tapped and a box opened, with the
    // keyboard up, but the box is called something else ("Enter the word to search for"): the card said "Not on this screen?
    // Scroll down, or go back." for 13 seconds. A box is open and the step is to type: that is the step, with the ring on the
    // box. The step now, or the next one once the step now was shown. null: as before.
    private val typing = Regex("^(?:type|tap the box and type|tap the box, type|tap \u201C[^\u201D]*\u201D, (?:then )?type yours)\\b", RegexOption.IGNORE_CASE)
    // v0.181: a step that says to type, and the box is open and still empty: the next button can wait
    fun typed(say: String?, boxEmpty: Boolean?): Boolean = boxEmpty == false && typing.containsMatchIn(say ?: "") && !Teach.typedThenTap(say)
    fun stillEmpty(say: String?, boxEmpty: Boolean?): Boolean = boxEmpty == true && typing.containsMatchIn(say ?: "") 
    // v0.182 (the owner's phone, 29 Dec): he had typed "ecz results", and the card went on saying "Type “ecz results”, then tap “ecz results”.", with the ring on what
    // he had typed. What the step says to type is in the box: the next thing is the key on the keyboard.
    private val toType = Regex("type \u201C([^\u201D]+)\u201D", RegexOption.IGNORE_CASE)
    private val byKey = Regex("then tap the (?:go|search) key", RegexOption.IGNORE_CASE)
    fun typedAll(say: String?, inBox: String?): Boolean {
        fun k(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val s = say ?: return false; val t = k(inBox ?: ""); if (t.isEmpty() || !typing.containsMatchIn(s)) return false
        val want = toType.find(s)?.groupValues?.get(1)
        return if (want != null) k(want) == t && (byKey.containsMatchIn(s) || Teach.typedThenTap(s)) else byKey.containsMatchIn(s)
    }
    // The words the step names are in this box (one they are not typing in): that search has gone
    fun typedThere(say: String?, inBox: String?): Boolean = toType.containsMatchIn(say ?: "") && typedAll(say, inBox)
    // A step that only says what to type ("Type “ecz results”, then tap the search key…"): the box it was taught in had no name. First the box.
    fun boxFirst(say: String?): String? = say?.takeIf { it.startsWith("Type \u201C") }?.let { "Tap the box, t" + it.drop(1) }
    // up: the keyboard is there. ring: it tells where the key is. Its name is not said: the phone calls it "Go", and the key shows only an arrow (GitHub's phone).
    fun keySay(say: String, up: Boolean, ring: Boolean): String {
        val then = if (byKey.containsMatchIn(say)) "" else Regex("then tap (\u201C[^\u201D]+\u201D)").find(say)?.groupValues?.get(1)?.takeIf { w -> toType.find(say)?.groupValues?.get(1)?.let { !w.contains(it, true) } != false }?.let { ", then tap $it" } ?: ""
        return if (up && ring) "Now tap the key in the ring$then." else if (up) "Now tap the search key on the keyboard$then. It is at the bottom right." else "Tap the box. Then tap the search key on the keyboard$then."
    }
    fun typeHere(now: Int, says: List<String?>, nowShown: Boolean): Int? = when {
        now !in says.indices -> null
        typing.containsMatchIn(says[now] ?: "") -> now
        nowShown && now + 1 < says.size && Teach.typedThenTap(says[now + 1]) -> now + 1
        else -> null
    }
    // v0.161: the title of the step that opens the app: "Step 1 of 5", when there is a plan of steps
    fun firstTitle(plan: Int, justOpen: Boolean) = if (!justOpen && plan in 2..12) "Step 1 of $plan" else "Step 1"

    // What is looked for, unless the words under it say it already ("Tap “Search”, then type Photos.")
    fun findTitle(step: String, say: String, app: String) = if (say.contains(app, true)) step else "$step: find “$app”"

    // v0.163 (the owner's phone, 23 Dec): he left Chrome in the middle of a guide; in the app search, with Chrome's icon there, the
    // helper said "Keep typing what you want to search for, for example the word jobs.". On the home screen, in the middle of a
    // guide inside an app, the way on is that app: rung on the phone, no helper. Not when the task is about the home screen
    // or taking an app away, nor when the last step itself sent them out (home, recent apps, another app).
    private val homeTask = Regex("\\b(wallpapers?|widgets?|home ?screen|icons?|shortcuts?|folders?|launcher|uninstall|(remove|delete|move|hide) .*\\bapps?)\\b", RegexOption.IGNORE_CASE)
    private val sentOut = Regex("\\b(home ?screen|press home|home button|recent apps|app switcher)\\b|(^|[.!?:]\\s+)(now |then |next,? )?(open|go to|switch to|go back to)\\b", RegexOption.IGNORE_CASE)
    fun backToApp(goal: String, last: String?): Boolean = !homeTask.containsMatchIn(goal) && last != null && !sentOut.containsMatchIn(last)
    fun backSay(name: String) = "Tap “$name” to go back to it."

    fun openIt(name: String) = "Tap “$name” to open it."
    fun openFirst(name: String) = "First open “$name”."
    // v0.120: of the things on the screen with the step's words, the ones to ring. An icon step: only things whose name is
    // all they have (the call button), when there are any; others: as before.
    fun <T> iconFirst(icon: Boolean, same: List<T>, nameOnly: (T) -> Boolean): List<T> =
        if (!icon) same else same.filter(nameOnly).ifEmpty { same }
    // v0.120: a row's words, for a tap the phone reports on a whole row (a chat in WhatsApp): its words before the picture's
    // name ("Sis", not "Sis's status. 0 new updates")
    fun rowWord(texts: List<String?>, names: List<String?>): String? =
        texts.firstOrNull { !it.isNullOrBlank() && it.trim().length <= 50 }?.trim() ?: names.firstOrNull { !it.isNullOrBlank() && it.trim().length <= 50 }?.trim()

    // v0.177: do the words of what was tapped say this step's button? A whole page of words is not a button.
    fun saysOne(words: List<String>, keys: List<String>): Boolean = words.sumOf { it.length } < 200 && keys.any { k -> words.any { it.contains(k, ignoreCase = true) } }
    // v0.115: a taught or shared task ends with a tap on its last button. Many phones never report that tap (the owner's
    // Teach test, 11 Nov), so the task never said "Well done". It is done when that button was rung and then the screen
    // moved on to another page (not the home screen: they left). Not for switches or the pull-down panel: as before.
    fun lastTapDone(doneWhen: String?, shade: Boolean, lastIsSwitch: Boolean, lastWasRung: Boolean, pageOpenedSince: Boolean, nowHome: Boolean): Boolean =
        doneWhen == "last_tap" && !shade && !lastIsSwitch && lastWasRung && pageOpenedSince && !nowHome

    // v0.110: a built-in task whose last step opens a page (not a switch, not in the pull-down panel) is done on that page
    fun arrived(doneWhen: String?, shade: Boolean, lastIsSwitch: Boolean, builtIn: Boolean, titles: List<String>, lastNames: List<String>, rows: List<String>): Boolean =
        doneWhen == "last_tap" && !shade && !lastIsSwitch && builtIn && onPageOf(titles, lastNames, rows)

    // v0.99 (the owner's phone, 8 Nov, Infinix): its Font size page has no standard slider to ring, but a "Make larger"
    // button (the big A). One tap makes the words bigger: easier than dragging, for someone new to phones.
    private val larger = setOf("makelarger", "larger", "makebigger", "bigger", "increase", "increasefontsize", "increasetextsize",
        "largerfont", "largertext", "zoomin")
    fun largerButton(label: String): Boolean = label.lowercase().filter { it.isLetterOrDigit() } in larger
    fun tapLarger(label: String) = "Tap \u201C$label\u201D to make the words bigger."   // English only: no new Nyanja or Bemba words
}
