package zm.screenguide

// v0.94 (the owner, 8 Nov: the "Sorry, the helper is busy" line at the top of the chat): when the helper does not answer,
// ScreenGuide replies the way it always does, in a bubble, in calm and true words ("busy" was not true: it could not be
// reached), then what still works. Limits and "no internet" keep their own words, which say what to do.
object Replies {
    // v0.174 (the owner's test, 28 Dec): "the helper" is now the person in Get help from someone, so these say what the app itself cannot do.
    // "Please try later" is gone too: under a question that should not be answered it read like a promise.
    const val CANT_REACH = "I can’t answer typed questions right now."
    const val NOT_AVAILABLE = "I still can’t answer typed questions. The tasks in Learn your phone work as always."
    private val generic = Regex("busy|internal server error", RegexOption.IGNORE_CASE)

    // code: what the server answered (0: no answer at all, the phone's own words). inRow: failed answers in a row, this one too.
    fun fail(code: Int, text: String, inRow: Int): String =
        if (code >= 500 && (text.isBlank() || generic.containsMatchIn(text))) (if (inRow >= 2) NOT_AVAILABLE else CANT_REACH) else text

    // What still works, said under it: the Open or Find button above, or a guide that needs no helper
    fun withWayOn(words: String, hasOffer: Boolean, hasGuide: Boolean): String = when {
        hasOffer -> "$words The button above still works."
        hasGuide -> "$words\n\nThis guide still works:"
        else -> words
    }
}
