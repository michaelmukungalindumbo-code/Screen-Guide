package zm.screenguide

// v0.180 (the owner's tablet, 29 Dec: YouTube asked for the photos, and the person being helped had nothing on the screen to answer with. "Or voice
// notes can do."): in live help both can speak. The person being helped taps Answer: a voice note, or one of four short answers. The helper's voice
// plays by itself, and a tap on its card plays it again. Nothing is recorded before the tap, and nothing is sent before Send. The rules are here, without Android.
object LiveVoice {
    val QUICK = listOf("Yes", "No", "I don\u2019t see it", "Please wait")
    const val MOST_MS = 60_000L                              // one voice note
    const val FIRST_MS = 600L                                // a second tap in the same place is not Send
    const val CARD_MS = 8_000L; const val NOTE_MS = 20_000L  // v0.181: the card goes this long after the voice has ended (it stayed a minute, on the keyboard), or when it could not be played
    const val GONE_MS = 700L                                 // the panel is still going away: no picture of it
    const val CLOSED_MS = 2_500L                             // Android may still have it on its list
    const val RATE = 16_000; const val BITS = 24_000         // a voice, small enough for a weak network: 3 KB for each second

    const val TITLE = "Answer your helper"
    const val BY_VOICE = "Speak to your helper"; const val BY_HAND = "Type to your helper"   // the two buttons at the side
    const val SPEAK = "Tap and speak"
    const val ABOUT = "Speak, type, or tap an answer. Your helper gets it at once. It is not kept."   // v0.183: or type
    const val HEARS = "Speak now. Then tap Send."
    const val FULL = "That is one minute. Tap Send."
    const val SENDING = "Sending\u2026"
    const val SENT = "Sent to your helper"
    const val NOT_SENT = "It did not go. Check your internet, then tap Send again."
    const val NOT_SENT_TAP = "It did not go. Check your internet, then tap your answer again."
    const val SILENT = "The phone heard nothing. If you are on a call, tell your helper there. Or tap an answer below."
    const val NO_MIC = "The microphone could not start. Try again, or tap an answer below."
    val NOT_ALLOWED = "${App.name} may not use the microphone. Tap an answer below, or tap here to allow it."
    const val ENDED = "Live help has ended."

    const val NOTE = "Voice note from your helper. Tap here to hear it again."
    const val NO_SOUND = "Your helper sent a voice note, but the sound of this phone is off. Turn it up, then tap here."
    const val NOT_HERE = "The voice note did not come. Tap here to try again."

    // v0.183 (the owner, 30 Dec: "just incase a user needs to type something instead of speaking"): or typed. No AI: it goes to the helper, as the voice does.
    const val TYPE = "Or type it here"; const val TYPE_NOW = "Type it here"
    const val TYPING = "Your helper gets it at once. It is not kept."
    const val MOST_LETTERS = 160
    const val NO_SECRET = "Never send a PIN, a password or a code, not even to your helper. Take it out, then tap Send."
    // A PIN with its name, a card, or only a short number: that is what a code looks like, and a cheat asks for exactly that
    fun secret(t: String): Boolean = Secret.seen(t) != null || t.filter { !it.isWhitespace() && it !in "-.,!" }.let { w -> w.length in 3..8 && w.all { it.isDigit() } }

    fun time(ms: Long): String { val s = (ms.coerceIn(0, MOST_MS) / 1000).toInt(); return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }
    // The loudest moment (0 to 32767). A phone whose microphone is taken, by a call for example, records only zeros.
    fun heard(loudest: Int) = loudest > 0
    // How high a bar of the picture of the voice is, 0 to 1: quiet speaking must show too
    fun bar(loud: Int): Float = Math.sqrt((loud.coerceIn(0, 12_000) / 12_000.0)).toFloat()
}
