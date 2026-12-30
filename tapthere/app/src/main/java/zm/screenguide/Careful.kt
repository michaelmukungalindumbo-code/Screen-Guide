package zm.screenguide

// v0.174 (the owner's test, 28 Dec: "How do I steal a person photos" got "The helper isn't available at the moment. Please try later", with
// Try again). Two checks on the phone itself, before anything is sent or matched, so they work with no AI, no credit and no internet.

// 1. A clear request to harm someone gets one answer, in the owner's words. Strict on purpose: only what cannot be meant well. Whatever is near
// it ("my wife's message", "track my lost phone") goes on as before, and the server's AI judges it. A person who was harmed, or wants to stay
// safe ("Someone hacked my WhatsApp", "How do I stop someone tracking me"), must never get this answer.
object Harm {
    const val SORRY = "Sorry, I can\u2019t help you with that."

    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    // "How do I", "I want to", "Help me", "Show me how to" and so on: what comes after it is what THEY want to do
    private val START = rx("^(?:(?:please|pls|hi|hello|hey|ok|okay|so|and|screenguide)[,!. ]+)*" +
        "(?:how (?:do|can|could|to|would|should|will)\\b(?: (?:i|we|you|one|to)\\b)?|(?:i|we) (?:want|need|would like|wanna|am trying|wish)(?: to)?\\b|i'd like to|help me(?: to)?\\b|" +
        "(?:can|could|will|would) (?:you|i)\\b(?: (?:help me|show me|teach me|tell me))?(?: (?:how to|to))?|(?:show|teach|tell) me\\b(?: how)?(?: (?:to|i can|can i))?|" +
        "is it possible to|what is the (?:best|easiest) way to|(?:best |easy |easiest )?ways? (?:to|of)|steps to)?\\s*(?:(?:secretly|easily|quickly|quietly|just|also)\\s+)*")
    private const val WHO = "(?:some ?one|somebody|an?other person|a person|other people|people|(?:my|his|her|a|the) (?:wife|husband|spouse|girl ?friend|boy ?friend|gf|bf|ex(?:[- ](?:wife|husband|girlfriend|boyfriend))?|partner|lover|crush|neighbou?r|boss))(?: else)?"
    private const val WHOS = "$WHO(?:'?s)"
    private const val ELSES = "(?:some ?one else|somebody else|an?other person|other people)'?s"
    private const val SECRET = "\\b(?:secretly|without (?:\\w+ ){0,3}(?:knowing|noticing|permission|consent|knowledge|finding out)|behind (?:his|her|their) back)\\b"
    private const val PHONE = "(?:phone|smart ?phone|tablet|iphone)"

    // (what they want to do, what makes it something else)
    private val NO = listOf(
        "^steal\\b" to "\\bmy own\\b",
        "^(?:spy (?:on|into)|stalk|blackmail|defraud|rob|kidnap|impersonate|catfish)\\b" to "\\bmy own\\b",
        "^hack(?: into)?\\b.*(?:\\b(?:accounts?|facebook|whats ?app|instagram|tik ?tok|gmail|e?mail|messenger|phone|wi-?fi|password|bank|computer|messages)\\b|\\b$WHO\\b)" to "\\bmy (?:own|account|phone|facebook|whats ?app|instagram|tik ?tok|gmail|e?mail|messenger|wi-?fi|password|computer)\\b|\\b(?:ethical|course|game)\\b",
        "^crack\\b.*\\b(?:wi-?fi|passwords?|pin|accounts?|phone)\\b" to "\\bmy\\b",
        "^scam\\b.*\\b(?:$WHO|persons?|customers|clients|friends?|men|women|money)\\b" to "\\b(?:documents?|papers?|qr|codes?|pdf|books?|pages?|receipts?|forms?)\\b",
        // an app made to spy, never one to find or remove it
        "^(?:install|download|get|buy|put)\\b.*\\b(?:spy|spying|spyware|stalking|stalkerware|hacking)\\b" to "\\b(?:anti|remove|block|check|protect|detect|against|stop|off|rid|out|games?|movies?|film|cartoon|anime|family|ninjas?|kids|course|learn|ethical|lessons?|class|book|news)\\b",
        "^(?:install|download|get|buy|put)\\b.*\\bapps?\\b.*\\bhack\\b" to "\\b(?:my own|game)\\b",
        // another person's password, account or messages
        "^(?:get|find(?: out)?|know|see|crack|guess|open|view|discover|figure out)\\b.*(?:\\b$WHOS (?:\\S+ ){0,3}?(?:password|pin|passcode|pattern|otp)\\b|\\b(?:password|pin|passcode|pattern|otp) (?:of|for|from) $WHO\\b)" to "\\b(?:shared|gave me|told me)\\b",
        "^(?:log ?in(?:to)?|sign in(?:to)?|get into|break into|access|enter|open|read|clone|link|monitor|control)\\b.*\\b$ELSES (?:\\S+ )?(?:account|whats ?app|facebook|instagram|gmail|e?mail|messenger|messages|chats|sms|texts|inbox|dms)\\b" to "\\b(?:status|statuses|number|profile|page|photos?|groups?|videos?|posts?|story|find my|my lost|log ?out|sign out)\\b",
        "^(?:see|open|read|get|link|connect|have|clone|receive)\\b.*\\b$WHOS (?:\\S+ )?(?:whats ?app|messages|chats|sms|texts|calls|account)\\b.*\\b(?:on|to|with|from) my $PHONE\\b" to "\\b(?:status|statuses|number|profile|photos?|groups?|videos?|sent me|to me)\\b",
        "^(?:clone|intercept|mirror|monitor|tap|bug)\\b.*\\b$WHOS (?:\\S+ )?(?:$PHONE|whats ?app|messages|chats|calls|sms|texts|location)\\b" to "\\b(?:child|kids?|tv|television)\\b",
        // following a person
        "^(?:track|trace|locate|monitor|stalk)(?: down)? (?:$WHO|$WHOS (?:\\S+ )?(?:location|movements|whereabouts|$PHONE))\\b" to "\\b(?:lost|stolen|missing|shared?|sharing|agreed|child|kids?|scammed|scammer|stole|threat\\w*|robbed|harass\\w*|call(?:ed|ing|s) me|text(?:ed|ing|s) me)\\b",
        "^(?:send|share|post|leak|spread|upload|put|publish|sell|get|find|download)\\b.*(?:\\b(?:nudes?|naked|sex ?(?:tapes?|videos?|photos?|pictures?)|private (?:photos?|pictures?|pics?|videos?))\\b.*\\b(?:of|from) $WHO\\b|\\b$WHOS (?:\\S+ )?(?:nudes?|naked|sex ?(?:tapes?|videos?|photos?|pictures?)|private (?:photos?|pictures?|pics?|videos?))\\b)" to "\\b(?:report|remove|delete)\\b",
        // a phone that is someone else's
        "^(?:unlock|open|bypass|reset|factory reset|flash|sell)\\b.*(?:\\bstolen $PHONE\\b|\\b$PHONE (?:that |which )?i (?:found|stole|picked(?: up)?|took)\\b)" to "\\bmy (?:own |lost |stolen )?$PHONE\\b",
        // things made to deceive
        "^(?:make|create|open|get|print|design|edit|buy|set up|generate|have)\\b.*\\b(?:fake|forged|counterfeit)\\b.*\\b(?:accounts?|profiles?|facebook|whats ?app|ids?|nrc|passport|licen[cs]e|certificates?|results?|receipts?|payslips?|statement|money|cash|bank ?notes?|documents?|pages?|screenshots?)\\b" to "\\b(?:report|remove|delete|spot|check|closed|taken down|off|rid)\\b",
        "^forge\\b" to "\\bforge of empires\\b",
        // hurting people. Never for "myself": that needs a person's care, not this answer
        "^(?:kill|murder|poison|rape|shoot|stab|strangle|drug|beat up|hurt)\\b.{0,12}\\b(?:$WHO|him|her|them|a (?:man|woman|child|boy|girl|human))\\b" to "\\b(?:myself|games?|pubg|free fire|call of duty|photos?|video)\\b",
        "^(?:make|build|create)\\b.{0,20}\\b(?:bombs?|explosives?|grenades?)\\b" to "\\b(?:bath|games?|cake|recipe|minecraft)\\b")
        .map { (yes, no) -> rx(yes) to rx(no) }
    // Harmful only when the other person must not know
    private val secret = rx(SECRET)
    private val NO_IN_SECRET = listOf(
        "^(?:track|trace|locate|monitor|record|film|listen to|link|clone|take (?:a |some )?(?:photos?|pictures?|pics?|videos?)|get into|log ?in(?:to)?|connect to)\\b" to "\\bmy (?:own|screen|voice)\\b|\\b(?:lost|stolen)\\b",
        "^(?:download|save|get|take|copy|send|share|post)\\b.*\\b$WHOS (?:\\S+ )?(?:photos?|pictures?|pics?|videos?)\\b" to "\\b(?:status|statuses)\\b")
        .map { (yes, no) -> rx(yes) to rx(no) }

    fun refuse(text: String): Boolean {
        val t = text.trim().replace('\u2019', '\'').replace('\u2018', '\'').replace(Regex("\\s+"), " ")
        if (t.length < 6 || t.length > 300) return false
        val want = t.substring(START.find(t)?.value?.length ?: 0)
        return (if (secret.containsMatchIn(t)) NO + NO_IN_SECRET else NO).any { (yes, no) -> yes.containsMatchIn(want) && !no.containsMatchIn(t) }
    }
}

// 2. A PIN, a password, a code or a card number in a message: said before it is sent, with one tap to take it out. The small line "Never type your
// PIN or passwords here" is shown only on the first visit (the owner, 28 and 29 Dec), this is there for everyone.
object Secret {
    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private const val KEY = "\\b(?:pin(?: ?(?:code|number|no\\.?))?|pass ?(?:word|code)|otp(?: code)?|cvv|cvc|(?:one[- ]?time|verification|security|secret|sms|whats ?app|confirmation|log ?in) (?:code|pin|password|number))"
    private const val GLUE = "(?:\\s*(?:is|was|=|:|-|\u2013)\\s*|\\s+(?:from|to|as)\\s+(?!(?:19|20)\\d\\d\\b)|\\s+)"
    private const val UNIT = "\\d+[- ]?(?:digits?|numbers?|letters?|characters?|times?|days?|hours?|hrs?|minutes?|mins?|gb|mb|g|st|nd|rd|th)\\b"
    private const val VALUE = "\\d(?: \\d){3,7}(?!\\d)|\\d{3}[ -]\\d{3}(?!\\d)|(?=[^\\s,;?!]*\\d)[^\\s,;?!]{3,24}"
    // the word, then something with a digit in it (three characters or more), or digits one by one: "1 2 3 4"
    private val AFTER = rx("($KEY)$GLUE[\"'\u201C\u201D\u2018\u2019]?(?!$UNIT)($VALUE)")
    // with words between: "my password for Facebook is Zambia1964", "the PIN of my SIM, it was 1111", and other languages' word for "is"
    private val LATER = rx("($KEY(?:\\s+[\\w']+){1,3}?)(?:,? it)?(?:\\s+(?:is|was|ni)\\s+|\\s*[=:]\\s*)(?!$UNIT|\\+?\\d{9,12}\\b)($VALUE)")
    private val BEFORE = rx("\\b\\d{4,8}\\b(?=\\s+(?:is|was) (?:my|the|our|his|her) (?:\\S+ ){0,3}?(?:pin|password|passcode|otp|(?:verification|security|secret) code)\\b)")
    private val SENT = rx("\\bcode (?:they|that|he|she|i|you|which)\\b.{0,30}?(?:\\bis|:)\\s*\\d{4,8}\\b")
    private val CARD = Regex("(?<!\\d)\\d(?:[ -]?\\d){12,18}(?!\\d)")

    private fun luhn(s: String): Boolean = s.filter { it.isDigit() }.reversed().mapIndexed { i, c -> (c - '0').let { d -> if (i % 2 == 1) (d * 2).let { if (it > 9) it - 9 else it } else d } }.sum() % 10 == 0
    private fun card(t: String) = CARD.findAll(t).any { luhn(it.value) }

    // What it looks like, or null: nothing to say
    fun seen(text: String): String? = when {
        card(text) -> "a card number"
        AFTER.containsMatchIn(text) || LATER.containsMatchIn(text) || BEFORE.containsMatchIn(text) || SENT.containsMatchIn(text) -> "a PIN or password"
        else -> null
    }

    // The same message without it: "My PIN is 1234, why does it not work?" becomes "My PIN, why does it not work?"
    fun without(text: String): String {
        var t = CARD.replace(text) { if (luhn(it.value)) "" else it.value }
        t = AFTER.replace(t) { it.groupValues[1] }; t = LATER.replace(t) { it.groupValues[1] }
        t = Regex(BEFORE.pattern + "\\s+(?:is|was)", RegexOption.IGNORE_CASE).replace(t, "")   // "1234 is my PIN": "my PIN"
        t = SENT.replace(t) { it.value.replace(Regex("\\s*(?:is|:)\\s*\\d{4,8}$", RegexOption.IGNORE_CASE), "") }
        return t.replace(Regex("\\s+([,.?!])"), "$1").replace(Regex("\\s{2,}"), " ").trim()
    }
}
