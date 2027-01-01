package zm.screenguide

// v0.177 (the owner, 29 Dec: "Why can't the get help feature work like proper screen share?"): the helper can see the screen itself, as a picture
// each time it changes, when the person chooses that for this one time. The rules, without Android: what is never shown, what is painted over
// before a picture leaves the phone, and when a new one is worth its data.
object LiveShot {
    const val WIDTH = 540; const val QUALITY = 50
    // 0.9 (the owner, 30 Dec, on MTN and Airtel: "the response time is taking forever"): on a weak network a picture of 50 KB was on its way for four to eight
    // seconds. Now it is as small as the network needs: a third of that, and the words on it can still be read. took: how long the last one was on its way.
    val SIZES = listOf(WIDTH to QUALITY, 420 to 38, 320 to 28, 260 to 22)
    const val FIRST = 1; const val SLOW_NET = 2500L; const val GIVE_UP = 15_000L
    fun size(now: Int, took: Long) = (if (took > 6000) now + 2 else if (took > SLOW_NET) now + 1 else if (took < 900) now - 1 else now).coerceIn(0, SIZES.lastIndex)
    // A new page, and its picture will take a while: its words go first (a tenth of it), so that the helper can already point. took 0: not known yet
    fun wordsFirst(took: Long, drawn: Set<String>?, now: Set<String>) = (took == 0L || took > SLOW_NET) && now.isNotEmpty() && (drawn == null || !samePage(drawn, now))
    // Only our own ring is new, and the helper's page draws that itself: the picture they have is still right
    fun still(clean: Boolean, wasClean: Boolean, newWords: Boolean, was: IntArray?, now: IntArray) = clean && wasClean && !newWords && !changed(was, now, emptyList())
    fun part(v: Float) = Math.round(v.coerceIn(0f, 1f) * 10000) / 10000.0   // 0.0472, not 0.04722222313284874: the words were half as heavy as the picture
    const val EVERY_MS = 1000L                               // one picture a second at most
    const val HURRY_MS = 450L; const val SOON_MS = 350L      // v0.179: but the ring they asked for, or a new page, does not wait that long
    const val WAIT_S = 5.0; const val HELD_MS = 700L         // the line to the server stays open this long; an older server answers sooner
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
    // Ngeya 0.7 (the owner, 30 Dec, two pictures of what the helper sees: "It's not polished"): a file's row in Google Drive only has a name for screen readers. With a long number in it the
    // whole row was painted over, and with it the "+" and the open menu that lay on it: the helper did not see what to tap. Where the words are, the picture itself says: all that is not
    // the plain background of that place is painted over, so nothing that can be read is left. px: its colours, w wide. maybe: other buttons that lie over it, drawn after it, with their
    // own names (l, t, r, b): they stay to be seen when they have a colour of their own. ours: our own card and buttons, which are put on again afterwards; what is under them is not known, so
    // there it gets the plain background. null: there is no plain background: all of it is painted over.
    class Ink(val back: Int, val pieces: List<IntArray>)
    const val CELL = 4
    fun ink(px: IntArray, w: Int, maybe: List<IntArray> = emptyList(), ours: List<IntArray> = emptyList()): Ink? {
        if (w < CELL || px.size < w * CELL) return null
        val h = px.size / w; val all = w * h
        fun far(a: Int, b: Int) = maxOf(Math.abs((a shr 16 and 255) - (b shr 16 and 255)), Math.abs((a shr 8 and 255) - (b shr 8 and 255)), Math.abs((a and 255) - (b and 255)))
        // The colour there is most of, and how much of it (a part of the places is enough to know)
        fun most(l: Int, t: Int, r: Int, b: Int, out: BooleanArray?): IntArray? {
            val step = maxOf(1, Math.sqrt((r - l).toDouble() * (b - t) / 4000).toInt()); val c = IntArray(((r - l) / step + 1) * ((b - t) / step + 1)); var n = 0
            for (y in t until b step step) for (x in l until r step step) if (out == null || !out[y * w + x]) c[n++] = px[y * w + x] and 0xFFFFFF
            if (n == 0) return null
            c.sort(0, n); var best = 0; var many = 0; var k = 0
            while (k < n) { var e = k; while (e < n && c[e] == c[k]) e++; if (e - k > many) { many = e - k; best = c[k] }; k = e }
            var near = 0; for (q in 0 until n) if (far(c[q], best) <= PLAIN) near++
            return intArrayOf(best, near * 100 / n, n * step * step)
        }
        fun within(l: List<IntArray>) = l.map { intArrayOf(it[0].coerceIn(0, w), it[1].coerceIn(0, h), it[2].coerceIn(0, w), it[3].coerceIn(0, h)) }.filter { it[2] > it[0] && it[3] > it[1] }
        val on = within(maybe); val own = within(ours)
        fun mark(b: BooleanArray, r: IntArray) { for (y in r[1] until r[3]) b.fill(true, y * w + r[0], y * w + r[2]) }
        val under = if (on.isEmpty() && own.isEmpty()) null else BooleanArray(all).also { b -> (on + own).forEach { mark(b, it) } }
        val ground = most(0, 0, w, h, under) ?: return null
        val known = if (own.isEmpty()) all else BooleanArray(all).let { b -> own.forEach { r -> mark(b, r) }; b.count { !it } }   // under ours nothing is known
        if (ground[2] < known * 0.15 || ground[2] < 60 || ground[1] < 45) return null
        val back = ground[0]; val over = BooleanArray(all); own.forEach { mark(over, it) }
        // The two dots at its own edge may belong to what is beside it. Words that reach them are painted over with the rest: each piece is two dots larger than its words.
        if (w > 12 && h > 12) { mark(over, intArrayOf(0, 0, w, 2)); mark(over, intArrayOf(0, h - 2, w, h)); mark(over, intArrayOf(0, 0, 2, h)); mark(over, intArrayOf(w - 2, 0, w, h)) }
        // A button that lies over it, as it is drawn: in its round corners the row can still be read. Its soft edge, two dots wide, is part of it.
        for (r in on) { val m = most(r[0], r[1], r[2], r[3], null) ?: continue; if (m[1] < 40 || far(m[0], back) <= 16) continue
            for (y in r[1] until r[3]) {
                var a = r[0]; while (a < r[2] && far(px[y * w + a], m[0]) > PLAIN) a++
                if (a == r[2]) continue
                var b = r[2] - 1; while (far(px[y * w + b], m[0]) > PLAIN) b--
                for (v in maxOf(0, y - 2)..minOf(h - 1, y + 2)) over.fill(true, v * w + maxOf(0, a - 2), v * w + minOf(w, b + 3))
            }
        }
        val gw = (w + CELL - 1) / CELL; val gh = (h + CELL - 1) / CELL; val cell = BooleanArray(gw * gh)
        for (i in 0 until all) if (!over[i] && far(px[i], back) > PLAIN) cell[i / w / CELL * gw + i % w / CELL] = true
        val out = ArrayList<IntArray>(); var y = 0
        while (y < gh) {
            if ((0 until gw).none { cell[y * gw + it] }) { y++; continue }
            var e = y; while (e < gh && (0 until gw).any { cell[e * gw + it] }) e++
            fun col(c: Int) = (y until e).any { cell[it * gw + c] }
            var x = 0
            while (x < gw) {   // words close to each other are one piece
                if (!col(x)) { x++; continue }
                var to = x + 1; var c = to; while (c < gw && c - to < 4) { if (col(c)) to = c + 1; c++ }
                val rows = (y until e).filter { r -> (x until to).any { cell[r * gw + it] } }
                out.add(intArrayOf(x * CELL, rows.first() * CELL, minOf(w, to * CELL), minOf(h, (rows.last() + 1) * CELL))); x = to
            }
            y = e
        }
        return if (out.size > 40) null else Ink(back, out)
    }
    private const val PLAIN = 6   // so near the background that nobody can read it, also on a page that is darker behind a menu
    // Is it the same place, seen in two ways? The edge round our own buttons, in the picture of the whole screen and in the picture of the app alone (grey)
    fun matches(a: IntArray, b: IntArray): Boolean = a.isNotEmpty() && a.size == b.size && a.indices.sumOf { Math.abs(a[it] - b[it]) } <= a.size * 8 && a.indices.count { Math.abs(a[it] - b[it]) > 40 } <= a.size * 0.06
    // Only a name for screen readers, with a number in it: on the screen it is a small picture (the call button), which shows no number
    fun onlyIcon(w: Int, h: Int, density: Float) = w <= 72 * density && h <= 72 * density

    // v0.179 (the owner's test, 29 Dec): while a menu or a pop-up is open, Android does not tell what is behind it, and a number there was not painted
    // over. Now only what was checked is ever sent. Is this part the whole screen (all but the bars at the top and bottom)? l, t, r, b.
    fun wholeScreen(l: Int, t: Int, r: Int, b: Int, w: Int, h: Int) = l <= w * 2 / 100 && r >= w * 98 / 100 && t <= h * 12 / 100 && b >= h * 85 / 100
    // Android's own questions and lists fill the screen, and the page before shows through them: only their own content counts as checked
    private val through = listOf("permissioncontroller", "packageinstaller", "intentresolver", "systemui", "com.google.android.gms")
    fun seeThrough(pkg: String) = pkg == "android" || through.any { pkg.contains(it) } || alsoThrough?.let { pkg == it } == true
    @Volatile internal var alsoThrough: String? = null   // for LiveGuideTest: a page of ours counts as one of these. Always null in the app.
    // Ngeya 0.14 (the owner's test, 1 Jan): Google Drive's "Scan" is a page of Google's own part of the phone. It fills the screen and nothing shows through it, but it was taken for a small
    // window over Drive, so for more than a minute the helper saw Drive's old menu with "They are in Google Play services" above it. Is it a whole page? Android 14 and newer give the
    // window's own picture, and where something shows through, that is not solid. alpha: how solid it is; screen, window: the same places in both pictures (grey).
    fun opaque(alpha: IntArray, screen: IntArray, window: IntArray): Boolean = alpha.size >= 100 && alpha.size == screen.size && screen.size == window.size &&
        alpha.count { it >= 250 } >= alpha.size * 0.98 && screen.indices.count { Math.abs(screen[it] - window[it]) <= 24 } >= screen.size * 0.6   // a camera's picture moves between the two
    // Older phones: is the page that we remember really what is behind it? was, now: the same places in both, outside the window's own parts. Too little to compare: yes, as before.
    fun behind(was: List<IntArray>, now: List<IntArray>): Boolean { var n = 0; var like = 0
        for (i in was.indices) { val m = was[i].average(); if (was[i].sumOf { (it - m) * (it - m) } <= was[i].size * 30.0) continue; n++; if (alike(was[i], now[i])) like++ }
        return n < 5 || like >= n * 0.25 }
    // So much has to be known of a page of Google's own part of the phone before its picture is shown: it also has passwords and cards. The scanner says so little that its name counts.
    fun known(named: Int, page: String) = named >= 4 || scanner.containsMatchIn(page)
    private val scanner = Regex("docscan|mlkit|barcode|codescanner", RegexOption.IGNORE_CASE)
    const val SMALL = 0.25; const val BLIND_MS = 3000L    // less of the screen than this could be read, for so long: the helper is told that the page cannot be shown
    const val STUCK_MS = 8000L                            // another app is in front, and the helper has heard nothing of it for so long: never an old page as if it were this one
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
