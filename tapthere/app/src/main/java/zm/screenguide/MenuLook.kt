package zm.screenguide

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// v0.167 (the owner, 26 Dec, three pictures: "Redesign these as well", "Textured skin"): the ⋮ menu was one list of sixteen rows with the
// same picture on several, and in the Chats panel every title began "How do I…" and was cut off before the words that matter.
// Here: what goes where and what it is called. Skin.kt draws the texture, MainActivity the rows. No Android here (MenuLookTest).
object MenuLook {
    // ---- the ⋮ menu ----
    private val order = listOf(
        listOf("Update ScreenGuide", "Your account", "Your plan"),
        listOf("Learn your phone", "My progress", "Shared tasks", "Teach a task"),                 // the tiles
        listOf("Your taught tasks", "Get help from someone", "Open a shared guide", "Share ScreenGuide"),
        listOf("Customize ScreenGuide", "Settings and permissions", "Stay safe from scams", "About ScreenGuide"))
    const val TILES = 1
    // The rows there are, in their groups. A row that is not named here goes to the last group: nothing is ever lost.
    fun groups(rows: List<String>): List<List<String>> {
        val named = order.flatten().toSet()
        return order.mapIndexed { i, g -> g.filter { it in rows } + (if (i == order.size - 1) rows.filter { it !in named } else emptyList()) }
    }
    private val subs = mapOf("My progress" to "See your week", "Shared tasks" to "From others", "Teach a task" to "Show it once")
    fun sub(text: String): String? = subs[text]

    // Each row its own picture, so that somebody who reads slowly can find it again by its picture. icon: what the row came with.
    private val icons = mapOf("Learn your phone" to "learn", "My progress" to "chart", "Your taught tasks" to "bookmark", "Shared tasks" to "playring", "Get help from someone" to "people",
        "Teach a task" to "hand", "Open a shared guide" to "link", "Your plan" to "gem", "Settings and permissions" to "gear", "Share ScreenGuide" to "share",
        "Smart guide (AI)" to "spark", "Screen pictures when words are not enough" to "photo", "Keep running in the background" to "battery_saver", "Read button in the pull-down panel" to "down",
        "Your name" to "person", "Voice" to "chat", "Size of the step card" to "text_size", "How I explain" to "help", "Colours" to "palette", "Chat background" to "photo", "Menu texture" to "panes",
        "Vibrate on each step" to "buzz")
    fun icon(text: String, icon: String?): String? = if (icon.isNullOrEmpty()) icon else icons[text] ?: icon

    // The colour behind a picture (MainActivity.toneOf): green, blue, orange, purple, yellow, grey, pink
    private val tones = mapOf(
        "blue" to listOf("playring", "play", "link", "info", "photo", "wifi", "download", "globe", "copy", "down", "search", "mail", "scan", "file", "data"),
        "orange" to listOf("hand", "shield", "pin", "person", "mic", "next", "back", "tools", "alarm"),
        "purple" to listOf("chart", "sliders", "bag", "storage", "palette", "text_size", "panes", "music", "moon", "clock"),
        "yellow" to listOf("gem", "star", "spark"),
        "grey" to listOf("gear", "eyeoff", "eye", "close", "menu", "lock", "buzz", "trash"),
        "pink" to listOf("bookmark", "share", "help"))
    fun tone(kind: String): String = tones.entries.firstOrNull { kind in it.value }?.key ?: "green"

    // A long value goes under its row's name: beside it, "Your account" was squeezed into two lines
    fun below(value: String?): Boolean = value != null && value.length > 14
    // Two tiles side by side in a panel this wide (dp), words this much larger: is there no room for "Learn your" beside the picture?
    fun stack(panel: Int, scale: Float): Boolean = (panel - 38) / 2 - 64 < 72 * scale
    fun switch(value: String?): Boolean? = when (value) { "On" -> true; "Off" -> false; else -> null }

    // ---- the texture (Customize, "Menu texture") ----
    val textures = listOf("glass" to "Glass", "print" to "Chitenge print", "paper" to "Rough paper", "plain" to "Plain")
    fun texture(key: String): String = if (textures.any { it.first == key }) key else "glass"
    fun textureName(key: String): String = textures.first { it.first == texture(key) }.second

    // v0.168 (the owner, 26 Dec, on the woven basket: "I don't like the texture"; he picked "Glass, no pattern"): soft patches of
    // colour that melt into each other, as light behind frosted glass. One colour for each place: x across (0 to 1), y down (0 to 1).
    // Each patch: where, how far it reaches (in widths of the menu), its colour, how strong.
    private class Patch(val x: Float, val y: Float, val r: Float, val color: Int, val a: Float)
    private val light = listOf(Patch(0.08f, 0.05f, 0.80f, 0x8FD3B4, 0.95f), Patch(0.97f, 0.30f, 0.74f, 0xFFD08A, 0.85f), Patch(0.06f, 0.65f, 0.80f, 0xBFD9F7, 0.80f), Patch(0.94f, 0.96f, 0.80f, 0xA9DDC2, 0.85f))
    private val night = listOf(Patch(0.11f, 0.075f, 0.76f, 0x1B8F7A, 0.50f), Patch(0.97f, 0.325f, 0.76f, 0xD98A2B, 0.28f), Patch(0.08f, 0.70f, 0.82f, 0x2D4FA0, 0.40f), Patch(0.94f, 0.95f, 0.76f, 0x1B8F7A, 0.38f))
    private val lightBase = intArrayOf(0xCFE8D8, 0xEEF2E4, 0xF8EBD3); private val nightBase = intArrayOf(0x0F2B30, 0x0D1416, 0x16130D)
    private fun mix(a: Int, b: Int, t: Float): Int { var o = 0; for (k in intArrayOf(16, 8, 0)) { val u = a shr k and 255; val v = b shr k and 255; o = o or (Math.round(u + (v - u) * t).coerceIn(0, 255) shl k) }; return o }
    fun glass(x: Float, y: Float, dark: Boolean): Int {
        val b = if (dark) nightBase else lightBase
        var c = if (y < 0.4f) mix(b[0], b[1], y / 0.4f) else mix(b[1], b[2], (y - 0.4f) / 0.6f)
        for (q in if (dark) night else light) {
            val dx = x - q.x; val dy = (y - q.y) * 2.2f   // a menu is about 2.2 times as tall as it is wide; in a short one the patches are flatter
            val t = (1f - Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat() / q.r).coerceIn(0f, 1f)
            c = mix(c, q.color, q.a * t * t * (3f - 2f * t))   // no edge where a patch begins
        }
        return c or (0xFF shl 24)
    }
}

// How a saved chat shows in the list
object ChatLook {
    private val asks = Regex("^(?:please[, ]+)?(?:(?:can|could) you (?:please )?(?:show me how to|help me(?: to)?|tell me how to)|show me how to|help me(?: to)?|i (?:want|need|would like) to|how (?:do|can|could|should|would) (?:i|you|we|one)|how to)\\s+",
        RegexOption.IGNORE_CASE)
    // "How do I make a WhatsApp group for parents?" -> "Make a WhatsApp group for parents": the words that tell the chats apart come first
    fun short(title: String): String {
        val t = title.trim(); if (t.isEmpty()) return "Chat"
        if (!asks.containsMatchIn(t)) return t
        val s = asks.replaceFirst(t, "").trim().trimEnd('?', '.', ' ').trim()
        return if (s.length < 3) t else s.replaceFirstChar { it.uppercase() }
    }

    // Long titles. Until v0.168 a title was the first 40 letters of the question ("Make a WhatsApp group for paren").
    const val LONG = 90
    fun cut(q: String): String {
        val t = q.trim().replace(Regex("\\s+"), " "); if (t.length <= LONG) return t
        val end = t.lastIndexOf(' ', LONG); return t.substring(0, if (end > LONG / 2) end else LONG).trimEnd(',', '.', ' ') + "\u2026"
    }
    // A chat saved with a cut title gets its whole question back. A name the person gave it stays.
    fun whole(title: String, first: String?): String {
        val f = first?.removePrefix("\uD83D\uDCCE ")?.trim() ?: return title
        return if (title.length in 36..40 && f.length > title.length && f.startsWith(title)) cut(f) else title
    }

    // A small picture of what it is about. The first that fits: "send my CV on WhatsApp" is about a CV.
    private val about = listOf(
        "\\bjobs?\\b|\\bcv\\b|certificates?|\\bapply|application|\\bpdf\\b|documents?|\\bscan" to "bag",
        "\\blost\\b|find my|\\bmaps?\\b|location|directions" to "pin",
        "\\bscams?\\b|\\bsafe\\b|password|\\bpin\\b|fraud" to "shield",
        "photos?|pictures?|videos?|gallery|camera|selfie|status" to "photo",
        "whats ?app|\\bsms\\b|messages?|\\bchats?\\b|\\bgroups?\\b|e-?mail" to "chat",
        "wi-?fi|internet|\\bdata\\b|hotspot|bundle" to "wifi",
        "storage|\\bspace\\b|\\bfull\\b" to "storage",
        "install|update|download|play ?store" to "download",
        "contacts?|\\bcall" to "person",
        "screen ?guide|settings?" to "gear").map { (r, k) -> Regex(r, RegexOption.IGNORE_CASE) to k }
    fun icon(title: String): String = about.firstOrNull { it.first.containsMatchIn(title) }?.second ?: "chat"

    // When: today and yesterday the time, this week the day, else the date. id: the chat's start, in milliseconds.
    // alone: not under a heading that says the day (a starred chat)
    fun day(id: Long, now: Long, tz: TimeZone = TimeZone.getDefault(), alone: Boolean = false): String {
        fun cal(t: Long) = Calendar.getInstance(tz, Locale.ENGLISH).apply { timeInMillis = t }
        val start = cal(now).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val day = 86400000L
        val form = when { id >= start - day -> "h:mm a"; id >= start - 6 * day -> "EEEE"; cal(id).get(Calendar.YEAR) == cal(now).get(Calendar.YEAR) -> "d MMMM"; else -> "d MMMM yyyy" }
        val name = if (!alone || id < start - day) "" else if (id >= start) "Today, " else "Yesterday, "
        return name + java.text.SimpleDateFormat(form, Locale.ENGLISH).apply { timeZone = tz }.format(java.util.Date(id))
    }

    // Searching: the words around what was found, when it is not in the title
    fun found(title: String, texts: List<String>, q: String): String? {
        val k = q.trim(); if (k.isEmpty() || title.contains(k, true)) return null
        val t = texts.firstOrNull { it.contains(k, true) }?.replace(Regex("\\s+"), " ") ?: return null
        val i = t.indexOf(k, 0, true).coerceAtLeast(0); val from = if (i < 18) 0 else t.lastIndexOf(' ', i - 10).coerceAtLeast(0)
        return (if (from > 0) "\u2026" else "") + t.substring(from).trim().take(90)
    }

    // The round letter on the account row
    fun initial(name: String): String? = name.trim().firstOrNull { it.isLetter() }?.uppercase()
}
