package zm.screenguide

// v0.176 (the owner's test, 29 Dec: his tablet's Contacts, seen by the helper): the promise is "Long numbers show as ••••", and a whole phone
// number was there. Samsung writes a number for screen readers digit by digit ("Voice call, + 1 2 3 4 5 6 7 8 9"), and every rule here only
// looked for four digits side by side. One place now for all of them: live help, the words the AI gets, the Read button, taught and shared tasks.
object Numbers {
    // Spaces of every kind (also those that cannot be seen), hyphens of every kind, and brackets may stand between the digits
    private const val GAP = "[\\s\\u00A0\\u2000-\\u2015\\u202A-\\u202F\\u2060()\\-]{0,3}"
    // Six digits or more, however they are spaced; never the hour of a time ("2026 18:51")
    private val run = Regex("\\d(?:$GAP\\d){5,}(?![\\d:])")
    private val dotted = Regex("(?<!\\d)\\d{3,4}\\.\\d{3,4}\\.\\d{3,4}(?!\\d)")
    private val oneByOne = Regex("(?<!\\d)\\d(?:[,.\\s]{1,3}\\d(?!\\d)){6,}")   // "1, 2, 3, 4, 5, 6, 7"
    private val long = Regex("\\d{4,}")
    // A date is not a phone number: only its year is hidden, so a calendar and the photos in a gallery can still be read
    private val years = listOf(Regex("(?<!\\d)()\\d{4}(?=[-/.]\\d{1,2}[-/.]\\d{1,2}(?!\\d))"), Regex("(?<!\\d)(\\d{1,2}[-/.]\\d{1,2}[-/.])\\d{4}(?!\\d)"),
        Regex("(?<!\\d)(?<!\\d[\\s-])(\\d{1,2},?\\s)(?:19|20)\\d{2}(?=\\s*(?:\$|[^\\d\\s]|\\d{1,2}:\\d))"))
    private fun dates(s: String, with: String) = years.fold(s) { t, r -> r.replace(t) { it.groupValues[1] + with } }

    fun hide(s: String, with: String = "\u2022\u2022\u2022\u2022"): String =
        listOf(run, dotted, oneByOne, long).fold(dates(s, with)) { t, r -> r.replace(t) { with } }
    // v0.177: where the long numbers are, to paint them over in a picture. The year of a date is no secret there.
    // v0.179 (the owner's tablet: "Dec" with a grey patch, for "Dec 2026"): nor is a year alone; but in a box they type in, four digits can be a code.
    private val year = Regex("(?<!\\d)(?<!\\d[\\s-])(?:19|20)\\d{2}(?![\\s-]?\\d)")
    fun places(s: String, typed: Boolean = false): List<IntRange> {
        val t = years.fold(if (typed) s else year.replace(s, "xxxx")) { x, r -> r.replace(x) { it.groupValues[1] + "xxxx" } }   // the same length: the places stay right
        return listOf(run, dotted, oneByOne, long).flatMap { r -> r.findAll(t).map { it.range }.toList() }.distinct()
            .let { all -> all.filter { x -> all.none { it != x && it.first <= x.first && it.last >= x.last } } }
    }
    // Does it begin with a long number (six digits or more)?
    fun starts(s: String): Boolean = run.find(dates(s, "\u2022"))?.range?.first?.let { it <= 1 } == true
    // Is there a long number in it? side: so many digits side by side are long too. A date is not one.
    fun has(s: String, side: Int): Boolean {
        val t = dates(s, "")
        return run.containsMatchIn(t) || dotted.containsMatchIn(t) || oneByOne.containsMatchIn(t) || Regex("\\d{$side,}").containsMatchIn(t)
    }
}
