package zm.screenguide

// v0.166 (the owner, 24 Dec: "I don't have money"; he chose these ten): the tasks people do most, guided by the phone itself. No AI, no
// credit, no waiting, and the same way every time. A Smart guide asks the helper on every page; here the page's words say which
// page it is, and its step is ready. Everything else is the Smart guide's own: opening the app, the ring, choosing from a list,
// scrolling, press and hold, going back to the app. A page that is not known goes to the helper if there is one (GuideService.roadLook).
// Nothing here leaves the phone. Money, PIN and password pages stop a guide before it comes here, as always.
//
// Where the button names come from: the group's pages are the owner's phone (24 Dec). The others are WhatsApp's, Google's and phone
// makers' own help pages, so on a phone some may be called something else. "Check this phone" says which guides ended well.
object Roads {
    const val WHATSAPP = "whatsapp"; const val PLAY = "play"; const val SETTINGS = "settings"; const val CONTACTS = "contacts"

    // key: which step this is. label: what the ring is on. look: not on the screen yet, further down. at: its place in the plan, from 1.
    // top: the card goes to the top (in a chat the newest messages are at the bottom).
    class Answer(val key: String, val say: String, val label: String? = null, val look: String? = null, val at: Int = 1, val done: Boolean = false, val top: Boolean = false) {
        fun same(o: Answer?) = o != null && key == o.key && say == o.say && label == o.label && look == o.look && done == o.done
    }
    class Road(val id: String, val app: String, val title: String, val about: String, val goal: String, val plan: List<String>, val step: (Page) -> Answer?,
        val pages: List<String> = emptyList())   // v0.169: pages: Settings pages Android opens by itself

    // One word or button on the screen: "Attach [tap]" is the name "Attach" and the tag "tap".
    class Word(val name: String, val tag: String) { val key = name.lowercase().replace('\u2011', '-').replace('\u2010', '-'); val tap get() = tag != "text"; val typing get() = tag == "typing"; val selected get() = tag == "selected" }
    private val tagged = Regex("^(.*?)\\s*\\[(tap|text|selected|typing|switch(?: on| off)?)]$", RegexOption.DOT_MATCHES_ALL)

    // The page now, the goal, and what this guide remembers of the way so far (mem; "last" is the step before).
    class Page(labels: List<String>, val goal: String, val mem: MutableMap<String, String>) {
        val words: List<Word> = labels.map { l -> tagged.find(l.trim())?.let { Word(it.groupValues[1].trim(), it.groupValues[2]) } ?: Word(l.trim(), "text") }
        private val by = LinkedHashMap<String, Word>().also { m -> words.forEach { w -> val o = m[w.key]; if (o == null || (!o.tap && w.tap)) m[w.key] = w } }
        val last get() = mem["last"] ?: ""
        fun said(vararg k: String) = k.any { mem["did_$it"] != null }
        fun has(vararg n: String) = n.any { it in by }
        fun count(vararg n: String) = n.count { it in by }
        fun name(vararg n: String): String? = n.firstNotNullOfOrNull { by[it]?.name }
        fun tap(vararg n: String): String? = n.firstNotNullOfOrNull { k -> by[k]?.takeIf { it.tap }?.name }
        fun find(re: Regex): Word? = words.firstOrNull { re.containsMatchIn(it.key) }
        // "Chats", also when the phone says "Chats, 2 new"
        fun starts(n: String): Word? = by[n] ?: words.firstOrNull { it.key.startsWith("$n,") || it.key.startsWith("$n ") }
        val typed: Word? get() = words.firstOrNull { it.typing }
        val back: String? get() = tap("navigate up", "back", "close")
    }

    private fun q(w: String) = "\u201C$w\u201D"
    internal fun tapOn(key: String, label: String?, at: Int, why: String = "") = label?.let { Answer(key, "Tap ${q(it)}." + (if (why.isEmpty()) "" else " $why"), it, at = at) }
    internal fun words(key: String, say: String, at: Int, top: Boolean = false) = Answer(key, say, at = at, top = top)
    internal fun done(say: String) = Answer("done", say, done = true)

    // ---- pages any app can show ----
    private val ASKS = Regex("^allow .+ to .+\\?$")
    // The phone asks for a permission the task needs. Notifications are not needed: either answer is right.
    internal fun allow(p: Page, at: Int): Answer? {
        val ask = p.find(ASKS)?.key ?: return null
        if (ask.contains("notification")) return words("allow_any", "Tap ${q("Allow")} or ${q("Don\u2019t allow")}. Both are fine.", at)
        val why = when {
            ask.contains("audio") || ask.contains("microphone") -> "It needs to hear your voice."
            ask.contains("photo") || ask.contains("video") && !ask.contains("record") || ask.contains("media") || ask.contains("files") -> "It needs to show your photos."
            ask.contains("contacts") -> "It needs to show your contacts."
            ask.contains("picture") || ask.contains("camera") -> "It needs the camera."
            else -> return null   // something else: not a step of this guide
        }
        return tapOn("allow", p.tap("while using the app", "allow all", "allow", "only this time"), at, why)
    }

    // ---- WhatsApp's pages ----
    internal fun tabs(p: Page) = p.starts("chats") != null && p.starts("calls") != null && (p.starts("updates") != null || p.starts("communities") != null || p.starts("status") != null)
    internal fun tab(p: Page): String? = listOf("chats", "updates", "status", "communities", "calls").firstOrNull { p.starts(it)?.selected == true }
    private val LENGTH = Regex("\\d:\\d\\d")
    private fun mic(p: Page) = p.words.firstOrNull { it.key.startsWith("voice message") && it.tap && !LENGTH.containsMatchIn(it.key) }?.name
    internal fun chat(p: Page) = !tabs(p) && (p.has("message") || p.typed != null) && (mic(p) != null || p.has("attach", "emoji", "send"))
    private val COUNT = Regex("^\\d{1,3}$")
    private val ACTS = Regex("^(?:un)?(?:pin|mute|archive|star|copy|forward|reply|delete)\\b")
    internal fun ticked(p: Page) = p.find(COUNT) != null && p.words.filter { it.tap && ACTS.containsMatchIn(it.key) }.map { it.key }.distinct().size >= 2
    private val ADMINS = Regex("^only .*admins? can send")

    // From wherever they are to the chat they want. why: what for ("send it to").
    internal fun toChat(p: Page, why: String): Answer? = when {
        ticked(p) -> Answer("untick", "Tap the back arrow, then tap the chat once.", p.tap("done", "navigate up", "back", "close", "cancel"), at = 2)
        p.find(ADMINS) != null -> Answer("admins", "Only the admins can write in this group. Go back and choose another chat.", p.back, at = 2)
        tabs(p) -> if (tab(p).let { it != null && it != "chats" }) tapOn("chats", p.starts("chats")?.name, 2)
            else { p.mem["chosen"] = "1"; words("choose", "Tap the person or group you want$why.", 2) }
        p.has("select contact") || (p.has("new contact") && p.has("new group")) -> { p.mem["chosen"] = "1"; words("choose", "Tap the person you want$why.", 2) }
        else -> null
    }
    // A chat was open already when the guide began: it may be somebody else's. Few words: beside a ring a tall card lies on the side buttons
    // (seen on GitHub's small phone, 24 Dec).
    internal fun here(p: Page, chosen: String, open: String) = if (p.mem["chosen"] != null) chosen else "$open Wrong chat? Go back first."

    private val CAPTION = Regex("^add a caption")
    private fun preview(p: Page) = p.has("send") && (p.find(CAPTION) != null || p.count("crop", "crop and rotate", "draw", "add text", "add sticker", "stickers", "hd", "hd quality", "view once", "text") >= 2)
    private val PICKED = Regex("^(?:done|add|next|ok|select)\\s*\\(\\d+\\)$|^\\d+ selected$")
    private fun picked(p: Page, at: Int): Answer? {
        val w = p.find(PICKED) ?: return null
        return tapOn("picked", if (w.tap && !w.key.endsWith("selected")) w.name else p.tap("done", "add", "next", "ok", "select", "send"), at)
    }

    private fun photo(p: Page): Answer? {
        allow(p, 4)?.let { return it }
        if (preview(p)) return tapOn("send", p.name("send"), 6, "It is the arrow.")
        if (p.has("document") && p.count("location", "contact", "poll", "audio", "camera") >= 2 && p.has("gallery", "photos", "photos & videos"))
            return tapOn("gallery", p.name("gallery", "photos & videos", "photos"), 4)
        if (chat(p)) return if (p.last == "send") done("Done. Your photo is in the chat. A small tick beside it means it was sent.")
            else if (ticked(p)) toChat(p, "") else Answer("attach", here(p, "Tap the paperclip or the +, next to the box where you type.", "Tap the paperclip or the +."), p.name("attach"), at = 3)
        toChat(p, " to send it to")?.let { return it }
        return if (p.said("gallery")) picked(p, 5) ?: words("pick", "Tap the photo or video you want.", 5) else null
    }

    private val RECORDING = Regex("^(?:slide|swipe) (?:left )?to cancel|^recording\\b|^release to send")
    private val NOTES = Regex("^(?:play )?voice message.*\\d:\\d\\d")
    private fun voice(p: Page): Answer? {
        allow(p, 3)?.let { return it }
        if (p.find(RECORDING) != null) { p.mem["rec"] = "1"; return words("talk", "Keep holding, and speak. Let go to send it.", 4) }
        if (p.has("send") && p.tap("pause", "pause recording", "resume recording", "stop recording") != null) {   // it records by itself, hands free
            p.mem["rec"] = "1"; return Answer("send", "Speak. When you finish, tap ${q(p.name("send")!!)}.", p.name("send"), at = 4)
        }
        val m = mic(p)
        if (chat(p) && !ticked(p)) {
            val notes = p.words.count { NOTES.containsMatchIn(it.key) }
            val before = p.mem.getOrPut("notes") { "$notes" }.toInt()
            if (p.mem["rec"] != null || (p.said("hold") && notes > before)) return done("Done. Your voice note is in the chat. A small tick beside it means it was sent.")
            if (p.typed != null && p.has("send") && m == null) return words("clear", "There are words in the box. Delete them first, then the microphone comes back.", 3)
            return Answer("hold", here(p, "Press and hold the microphone, and speak. Let go to send it.", "Hold the microphone and speak. Let go to send it."), m, at = 3)
        }
        return toChat(p, " to send it to")
    }

    private val CALLING = Regex("^(?:end call|leave call|hang up|calling|ringing|connecting)\\b")
    private val CALL_ASK = Regex("^(?:start|make) .*\\bcall\\b.*\\?$")
    private fun call(p: Page): Answer? {
        val video = Regex("\\bvideo\\b", RegexOption.IGNORE_CASE).containsMatchIn(p.goal)
        allow(p, 3)?.let { return it }
        if (p.find(CALLING) != null) return done("Done. It is calling now. To end the call, tap the red button.")
        if (p.find(CALL_ASK) != null || (p.has("cancel") && p.said("call") && p.tap("call", "start call") != null))
            return tapOn("sure", p.tap("call", "start call", "video call", "voice call", "start"), 4)
        if (chat(p) && !ticked(p)) {
            val b = if (video) p.tap("video call") else p.tap("voice call", "call", "audio call")
            val what = if (video) "Tap the camera at the top to start a video call." else "Tap the phone at the top. For a video call, tap the camera beside it."
            return Answer("call", here(p, what, what.substringBefore(". ").trimEnd('.') + "."), b, at = 3)
        }
        if (p.said("call") && p.tap("voice call", "call") != null && p.has("send call link", "schedule call")) return tapOn("call2", p.tap(if (video) "video call" else "voice call", "call"), 3)
        return toChat(p, " to call")
    }

    private val GROUP_NAME = Regex("^(?:group name|group subject|type group subject|enter group name)")
    private val CHOSEN = Regex("^(\\d+)(?: of \\d+)? selected$")
    private fun newGroup(p: Page): Answer? {
        allow(p, 2)?.let { return it }
        if (p.last == "create" && !p.has("create") && (chat(p) || p.has("tap here for group info") || p.find(Regex("^you created (?:this )?group")) != null))
            return done("Done. Your group is ready. Type your first message to it.")
        val box = p.find(GROUP_NAME)
        val typed = p.typed?.takeIf { !GROUP_NAME.containsMatchIn(it.key) && it.key != "text box" && !it.key.startsWith("search") }
        if (p.tap("create") != null && (box != null || typed != null || p.count("disappearing messages", "group permissions") >= 1)) {
            if (typed != null) p.mem["named"] = "1"
            return if (box != null && p.mem["named"] == null) Answer("name", "Tap ${q(box.name)}, then type a name for your group.", box.name, at = 5)
                else tapOn("create", p.tap("create"), 6, "It is the green tick.")
        }
        if (box != null) return Answer("name", "Tap ${q(box.name)}, then type a name for your group.", box.name, at = 5)
        if (p.has("new contact", "new community", "select contact") || (p.has("new group") && p.has("linked devices", "broadcast lists", "new broadcast"))) return tapOn("new", p.name("new group"), 3)
        if (p.has("add members", "add participants", "add group members") && !p.has("group permissions", "edit name", "view member changes") && !chat(p) && (p.has("new group") || p.said("new"))) {
            val n = p.find(CHOSEN)?.let { CHOSEN.find(it.key)!!.groupValues[1].toInt() } ?: 0
            return if (n > 0 && p.tap("next") != null) Answer("next", "Choose more people if you want. Then tap ${q(p.tap("next")!!)}, the green arrow.", p.tap("next"), at = 4)
                else words("people", "Tap each person you want. When you finish, tap the green arrow.", 4)
        }
        if (tabs(p)) return if (tab(p).let { it != null && it != "chats" }) tapOn("chats", p.starts("chats")?.name, 2)
            else tapOn("plus", p.tap("new chat", "send message", "start chat", "start new chat"), 2) ?: words("plus", "Tap the green button at the bottom, on the right.", 2)
        if (ticked(p) || chat(p)) return Answer("back", "Tap the back arrow, to go to your list of chats.", p.back, at = 2)
        return null
    }

    // The owner's phone, 24 Dec: the same way as the server's group road (1.29), now on the phone
    private val GROUP_PAGE = arrayOf("add members", "add group description", "group permissions", "encryption", "disappearing messages", "chat lock", "media visibility", "restricted chat",
        "group reactions", "create a similar group", "add group to a community", "add to favorites", "add to favourites", "add to list", "export chat", "clear chat", "report group",
        "starred messages", "view member changes", "invite via link or qr code")
    private val GROUP_SETTINGS = arrayOf("encryption", "disappearing messages", "chat lock", "media visibility", "restricted chat", "group reactions", "add to list", "clear chat")
    private val GROUP_SIZE = Regex("^group\\s*[\u00b7\u2022:]\\s*([\\d,]+) members?$")
    private val GROUP_SURE = Regex("^(?:leave|exit|delete)\\b.*(?:\\?$|group\\s*:)")
    fun onlyLeave(goal: String) = Regex("\\b(?:leave|exit|quit|get out of)\\b", RegexOption.IGNORE_CASE).containsMatchIn(goal) &&
        !Regex("\\b(?:delete|remove|erase|get rid of)\\b", RegexOption.IGNORE_CASE).containsMatchIn(goal)
    private fun deleteGroup(p: Page): Answer? {
        val leave = onlyLeave(p.goal)
        fun sure(b: String?) = b?.let { Answer("sure", "If you are sure, tap ${q(it)}.", it, at = 6) }
        val ask = p.find(GROUP_SURE)?.key
        if (ask != null && p.has("cancel")) {   // WhatsApp asks if they are sure
            if (ask.startsWith("delete")) return if (leave || !ask.contains("group")) null else sure(p.tap("delete group", "delete"))?.also { p.mem["left"] = "1" }
            return sure((if (leave) null else p.tap("leave and delete for me", "exit and delete for me")) ?: p.tap("leave group", "exit group", "leave", "exit"))
                ?.also { if (it.label!!.contains("delete", true)) p.mem["left"] = "1" }
        }
        p.find(GROUP_SIZE)?.let { p.mem["size"] = GROUP_SIZE.find(it.key)!!.groupValues[1].replace(",", "") }
        if (p.find(Regex("^(?:please wait|(?:removing|deleting|leaving|exiting)\\b)")) != null && p.words.size <= 5) return words("wait", "One moment. Your phone is still working on it.", 6)
        if (p.find(Regex("no longer a member")) != null || p.has("delete group")) {
            if (leave) return done("Done. You have left the group.")
            p.tap("delete group")?.let { return tapOn("gone", it, 6) }
        }
        p.name("leave group", "exit group")?.let { return tapOn("leave", it, 5) }
        if (tabs(p)) {
            if (ticked(p)) return Answer("untick", "Tap the back arrow, then tap the group once.", p.tap("done", "navigate up", "back", "close", "cancel"), at = 2)
            if (p.mem["left"] != null && !leave && p.last in listOf("sure", "wait")) return done("Done. You left the group, and it is gone from your phone." +
                (if ((p.mem["size"]?.toIntOrNull() ?: 0) > 1) " The other members still have it." else ""))
            return if (tab(p).let { it != null && it != "chats" }) tapOn("chats", p.starts("chats")?.name, 2)
                else words("choose", "Tap the group you want to ${if (leave) "leave" else "delete"}.", 2)
        }
        if (ticked(p)) return Answer("untick", "Tap the back arrow, then tap the group once.", p.tap("done", "navigate up", "back", "close", "cancel"), at = 2)
        if (p.has("tap here for group info")) return Answer("title", "Tap the group\u2019s name.", p.name("tap here for group info"), at = 3)
        if (p.has("edit name") && p.has("export chat") && p.count(*GROUP_SETTINGS) == 0) return words("menu", "It is not in this menu. Tap outside the menu to close it.", 3)
        if (p.find(GROUP_SIZE) != null || p.count(*GROUP_PAGE) >= 3) {   // the group's own page: the way out is at its end
            if (p.has("members") && p.count(*GROUP_SETTINGS) < 3) p.words.firstOrNull { it.key == "settings" && it.tag == "tap" }?.let { return tapOn("tab", it.name, 4) }
            return Answer("scroll", "Scroll down to find ${q("Leave group")}.", look = "Leave group", at = 4)
        }
        return if (chat(p)) Answer("title", "Tap the group\u2019s name at the top. Not this group? Go back first.", null, at = 3) else null
    }

    private fun status(p: Page): Answer? {
        allow(p, 3)?.let { return it }
        if (preview(p)) return tapOn("send", p.name("send"), 5, "Your contacts can see it for 24 hours.")
        if (tabs(p)) {
            if (p.last == "send") return done("Done. Your picture is on your status. It goes away by itself after 24 hours.")
            val on = tab(p)
            if (on == "updates" || on == "status" || p.has("add status", "channels", "add to my status"))
                return tapOn("add", p.tap("add status", "add to my status", "my status"), 3) ?: p.tap("camera")?.let { Answer("add", "Tap the camera, to add a picture.", it, at = 3) }
            return tapOn("updates", (p.starts("updates") ?: p.starts("status"))?.name, 2)
        }
        if (p.said("add") && !chat(p)) return picked(p, 4) ?: words("pick", "Tap the photo you want.", 4)
        return if (chat(p) || ticked(p)) Answer("back", "Tap the back arrow, to go to your list of chats.", p.back, at = 2) else null
    }

    private fun deleteMessage(p: Page): Answer? {
        val all = p.tap("delete for everyone"); val me = p.tap("delete for me")
        if (all != null || me != null) return if (all != null) words("which", "${q("Delete for everyone")}: gone for all of you. ${q("Delete for me")}: gone only from your phone. Tap the one you want.", 5)
            else Answer("which", "It is too late for everyone. ${q(me!!)} removes it from your phone.", me, at = 5)
        if (p.last == "which" && p.has("ok") && p.words.size <= 6) return tapOn("ok", p.tap("ok"), 5)
        if (ticked(p) && !tabs(p)) return tapOn("delete", p.tap("delete"), 4, "It is the bin.") ?: Answer("more", "Tap the three dots, then ${q("Delete")}.", p.tap("more options"), at = 4)
        if (chat(p)) {
            if (p.last == "which" || p.last == "ok") return done("Done. Look at the chat: the message is gone.")
            return words("hold", "Press and hold the message you want to delete.", 3, top = true)
        }
        return toChat(p, "")
    }

    // ---- a new contact ----
    private val FIRST = arrayOf("first name", "name", "full name", "contact name"); private val PHONE = arrayOf("phone", "phone number", "mobile", "mobile number", "phone (mobile)", "number")
    private val FIELDS = FIRST.toSet() + PHONE + setOf("last name", "surname", "company", "email", "text box", "nickname", "label", "work info", "organization")
    private val DIGITS = Regex("^[+(]?\\d[\\d ()+-]{4,}$")
    private val KEEP_AT = Regex("^(?:save (?:new )?contacts? to|choose (?:a |an )?(?:default )?account|create contact under|where (?:do|would|should) )")
    private fun contact(p: Page): Answer? {
        allow(p, 2)?.let { return it }
        // GitHub's phone, 24 Dec: with no Google account on the phone, Contacts first asks to add one. Not needed for this.
        if (p.has("add account") && p.tap("cancel", "not now", "no thanks") != null) return Answer("no_account", "Tap ${q(p.tap("cancel", "not now", "no thanks")!!)}, to keep the number on this phone.", p.tap("cancel", "not now", "no thanks"), at = 2)
        val save = p.tap("save", "done")
        val form = save != null && p.count(*FIELDS.toTypedArray()) >= 1
        if (!form) {
            if (p.last == "save") return done("Done. The number is saved in your contacts.")
            if (p.find(KEEP_AT) != null) return words("account", "Choose where to keep it. Your Google account is best: safe if you lose this phone.", 2)
            p.tap("create contact", "create new contact", "add contact", "add new contact", "new contact", "add a contact")?.let { return Answer("new", "Tap ${q(it)}. It is the +.", it, at = 2) }
            if (p.has("recents", "keypad") && p.starts("contacts")?.selected != true) return tapOn("contacts", p.starts("contacts")?.name, 2)
            return null
        }
        p.typed?.let { if (it.key !in FIELDS && !DIGITS.matches(it.key)) p.mem["name"] = "1" }
        if (p.words.any { DIGITS.matches(it.key) }) p.mem["phone"] = "1"
        val first = p.name(*FIRST).takeUnless { !p.has("first name") && p.has("last name", "surname") }   // a picture beside the boxes can be called "Name" too
        if (first == null) p.mem["name"] = "1"   // its box shows what they typed, not its own name
        if (p.mem["name"] == null) return Answer("name", if (p.typed?.name == first) "Type the person\u2019s name." else "Tap ${q(first!!)}, then type the person\u2019s name.", first, at = 3)
        if (p.mem["phone"] == null) {
            val ph = p.name(*PHONE) ?: return Answer("phone_down", "Scroll down to find ${q("Phone")}.", look = "Phone", at = 4)
            return Answer("phone", if (p.typed?.name == ph) "Type the phone number." else "Tap ${q(ph)}, then type the number.", ph, at = 4)
        }
        return tapOn("save", save, 5)
    }

    // ---- space ----
    private val SIZE = Regex("\\d(?:[.,]\\d+)? ?(?:gb|mb)\\b")
    private val CLEAN = arrayOf("free up space", "free up storage", "manage storage", "clean up", "clean now", "cleaner", "smart clean", "clean")
    private fun space(p: Page): Answer? {
        if (p.last == "clean" && p.tap(*CLEAN) == null)
            return done("Done. This page shows what you can remove. Choose only what you do not need, such as old videos.")
        val sizes = p.words.count { SIZE.containsMatchIn(it.key) }
        val row = p.words.firstOrNull { it.key in listOf("storage", "storage & memory", "storage and memory", "storage & usb", "internal storage") && it.tap }
        val care = p.tap("battery and device care", "device care", "device maintenance")
        if (row != null && !(p.said("storage") && sizes >= 2 && p.tap(*CLEAN) != null)) return tapOn("storage", row.name, 2)
        if (care != null) return tapOn("care", care, 2)
        if (p.said("storage")) return p.tap(*CLEAN)?.let { tapOn("clean", it, 3) }
            ?: if (sizes >= 1) done("Done. This page shows what fills your phone. Tap a kind of file, such as Videos, and delete what you do not need.") else null
        if (p.has("settings") || p.count("bluetooth", "wi-fi", "battery", "apps", "display", "display & brightness", "sound & vibration", "security", "location", "privacy") >= 2)
            return Answer("down", "Scroll down to find ${q("Storage")}.", look = "Storage", at = 2)
        return null
    }

    // ---- the Play Store ----
    private val BUSY = Regex("^\\d{1,3}% of|^(?:pending|downloading|installing|updating|verifying|waiting for)\\b")
    private fun appPage(p: Page) = p.has("about this app", "about this game", "rate this app", "rate this game", "data safety", "ratings and reviews", "install on more devices", "what\u2019s new", "what's new")
    private fun setup(p: Page): Answer? {
        if (p.has("complete account setup")) return tapOn("setup", p.tap("continue"), 5)
        if (p.find(Regex("\\b(?:payment method|credit or debit card|add card|redeem code)\\b")) != null) return p.tap("skip")?.let { Answer("skip", "You do not need a card for free apps. Tap ${q(it)}.", it, at = 5) }
        return null
    }
    // Is this row that app? "Opera Mini: fast web browser" is Opera Mini, "WhatsApp Messenger" is WhatsApp; "TikTok Lite" is another app.
    private fun isApp(w: Word, app: String): Boolean = app.lowercase().let { a -> w.key == a || w.key == "$a messenger" || Regex("^${Regex.escape(a)}\\s*[:|(,\u2013\u2014-]").containsMatchIn(w.key) }
    private val OTHER_KIND = Regex("\\b(?:lite|go|kids|business|studio|music)\\b")
    private fun maybeApp(w: Word, app: String): Boolean = app.lowercase().let { a -> isApp(w, app) || (w.key.startsWith("$a ") && (OTHER_KIND.containsMatchIn(a) || !OTHER_KIND.containsMatchIn(w.key))) }
    // The app to install or update, when the goal names one ("Install TikTok from the Play Store"); null: they choose
    private val STORE_GOAL = Regex("^(?:install|update)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?\\s+(?:from|in|on)\\s+(?:the\\s+)?play\\s*store$", RegexOption.IGNORE_CASE)
    fun appIn(goal: String): String? = STORE_GOAL.find(goal.trim().trimEnd('.', '?', '!'))?.groupValues?.get(1)?.trim()?.takeIf { it.lowercase() !in setOf("app", "apps", "an app", "my apps", "all apps", "all my apps", "a", "an", "this app", "this") }

    private fun install(p: Page): Answer? {
        val app = appIn(p.goal)
        setup(p)?.let { return it }
        if (p.find(BUSY) != null && !p.has("update all")) return words("wait", "One moment. It is downloading. This can take a few minutes.", 6)
        val mine = app == null || p.words.any { maybeApp(it, app) }
        if (appPage(p)) {
            if (!mine) return words("check", "Check the name. If this is the app you want, tap ${q("Install")}. If not, go back.", 4)
            p.tap("install")?.let { return tapOn("install", it, 5, "It uses some of your data.") }
            if (p.tap("uninstall") != null || p.tap("open", "play") != null) return done("Done. ${app?.let { q(it) } ?: "The app"} is on your phone. Tap ${q(p.tap("open", "play") ?: "Open")} to start it.")
        }
        p.typed?.let { box ->
            if (box.key.startsWith("search") || box.key == "text box") return Answer("type", "Type ${app?.let { q(it) } ?: "the name of the app"}, then tap the search key on the keyboard.", box.name.takeIf { box.key != "text box" }, at = 3)
            app?.let { a -> p.words.firstOrNull { it !== box && it.key == a.lowercase() }?.let { return tapOn("name", it.name, 3) } }
            return words("enter", "Now tap the search key on the keyboard.", 3)
        }
        val inside = p.back != null
        if (p.said("type", "enter", "name") && inside) {
            app?.let { a -> (p.words.firstOrNull { it.key == a.lowercase() } ?: p.words.firstOrNull { isApp(it, a) })?.let { return tapOn("pick", it.name, 4) } }
            return words("pick", if (app != null) "Find ${q(app)} in this list, and tap it. Scroll down if you do not see it." else "Tap the app you want. Check that its name is right.", 4)
        }
        return tapOn("search", p.tap("search", "search apps & games", "search for apps & games", "search google play"), 2)
    }

    private fun update(p: Page): Answer? {
        val app = appIn(p.goal)
        setup(p)?.let { return it }
        if (p.find(Regex("^all (?:your )?apps (?:are )?up to date")) != null) return done("Done. All your apps are up to date already.")
        if (p.said("update") && p.find(BUSY) != null) return done("Done. It is updating now. You can leave this page, it goes on by itself.")
        if (appPage(p) && p.tap("update") != null) return tapOn("update", p.tap("update"), 5, "It uses some of your data.")
        if (p.tap("update") != null) {   // the list of apps with an update
            val w = app?.let { a -> p.words.firstOrNull { isApp(it, a) } }
            if (w != null) return Answer("update", "Tap ${q("Update")} beside ${q(w.name)}.", p.tap("update"), at = 5)
            return if (app != null) words("update", "Find ${q(app)} in this list, then tap ${q("Update")} beside it. If it is not here, it is up to date.", 5)
                else words("update", "Tap ${q("Update")} beside the app you want. ${q("Update all")} uses a lot of data.", 5)
        }
        p.tap("see details")?.let { return tapOn("details", it, 4) }
        p.find(Regex("^(?:updates available|\\d+ updates? available)"))?.takeIf { it.tap }?.let { return tapOn("details", it.name, 4) }
        p.tap("manage apps & device", "manage apps and device", "my apps & games")?.let { return tapOn("manage", it, 3) }
        p.tap(ScreenWords.ACCOUNT.lowercase())?.let { return Answer("me", "Tap your round picture at the top.", it, at = 2) }
        if (p.said("manage") && p.has("overview", "manage") && p.has("storage", "uninstall unused apps", "share apps")) return done("Done. No update is waiting here.")
        return p.back?.let { Answer("back", "Tap the back arrow, to go to the first page of the Play Store.", it, at = 2) }
    }

    // ---- the list ----
    val all: List<Road> = listOf(
        Road("wa_photo", WHATSAPP, "Send a photo on WhatsApp", "Or a video", "Send a photo on WhatsApp",
            listOf("Open WhatsApp", "Tap the chat you want", "Tap the paperclip or the +", "Tap Gallery", "Tap the photo", "Tap Send"), ::photo),
        Road("wa_voice", WHATSAPP, "Send a voice note", "Speak, no typing", "Send a voice note on WhatsApp",
            listOf("Open WhatsApp", "Tap the chat you want", "Hold the microphone", "Speak, then let go"), ::voice),
        Road("wa_call", WHATSAPP, "Call on WhatsApp", "Voice or video", "Make a WhatsApp call",
            listOf("Open WhatsApp", "Tap the person", "Tap the phone or the camera", "Wait for them to answer"), ::call),
        Road("wa_new_group", WHATSAPP, "Make a WhatsApp group", "For family, church or school", "Make a WhatsApp group",
            listOf("Open WhatsApp", "Tap New chat", "Tap New group", "Choose the people", "Type its name", "Tap the green tick"), ::newGroup),
        Road("wa_delete_group", WHATSAPP, "Delete a WhatsApp group", "Leave it, and remove it", "Delete a WhatsApp group",
            listOf("Open WhatsApp", "Tap the group", "Tap its name at the top", "Scroll down to the end", "Tap Leave group", "Tap Delete group"), ::deleteGroup),
        Road("wa_status", WHATSAPP, "Put a picture on your status", "On WhatsApp, for 24 hours", "Post a picture on my WhatsApp status",
            listOf("Open WhatsApp", "Tap Updates", "Tap Add status", "Tap the photo", "Tap Send"), ::status),
        Road("wa_delete_msg", WHATSAPP, "Delete a message you sent", "On WhatsApp", "Delete a message I sent on WhatsApp",
            listOf("Open WhatsApp", "Tap the chat", "Hold the message", "Tap the bin", "Choose for everyone, or for you"), ::deleteMessage),
        Road("contact", CONTACTS, "Save a new contact", "A name and a number", "Save a new contact",
            listOf("Open Contacts", "Tap the +", "Type the name", "Type the number", "Tap Save"), ::contact),
        Road("free_space", SETTINGS, "Free up space", "When the phone is full", "Free up space on my phone",
            listOf("Open Settings", "Tap Storage", "Tap Free up space"), ::space),
        Road("install_app", PLAY, "Install an app", "From the Play Store", "Install an app from the Play Store",
            listOf("Open the Play Store", "Tap Search", "Type its name", "Tap the app", "Tap Install", "Wait for it"), ::install),
        Road("update_app", PLAY, "Update an app", "From the Play Store", "Update my apps in the Play Store",
            listOf("Open the Play Store", "Tap your picture", "Tap Manage apps & device", "Tap See details", "Tap Update"), ::update))
    fun byId(id: String?): Road? = if (id == null) null else all.firstOrNull { it.id == id } ?: RoadsMore.byId(id)   // v0.169
    // The guide itself never needs the internet; what is done in these apps does
    fun needsNet(id: String?): Boolean = byId(id)?.app.let { it != null && it !in OFFLINE }
    private val OFFLINE = setOf(SETTINGS, CONTACTS, RoadsMore.MESSAGES, RoadsMore.PHONE, RoadsMore.CLOCK)

    // For the lists (Learn your phone, My progress, Check this phone). English titles: there are no checked Nyanja or Bemba words yet.
    fun guides(): List<Guide> = asGuides(all)
    fun asGuides(l: List<Road>): List<Guide> = l.map { r -> Guide(r.id, mapOf("en" to r.title), mapOf("en" to "Well done!"), r.plan.map { Step(emptyList(), mapOf("en" to "$it."), null) },
        emptyList(), about = mapOf("en" to r.about)) }

    // The step for this page, or null when the page is not known. Remembers it as the last one. The phone looks at the same page many times:
    // the same page must always give the same step (RoadsTest), or the card would go on before they tapped.
    fun next(id: String, labels: List<String>, goal: String, mem: MutableMap<String, String>): Answer? {
        val r = byId(id) ?: return null
        // v0.171 (GitHub's phone on a slow day, "Send a photo on WhatsApp"): after "Tap Send" it looked while the chat was only half drawn, took
        // it for the list of photos, and began again: a photo could be sent twice. After the last step, a page that would lead back to a step
        // they did already is looked at once more before it is believed (null: "Looking\u2026", and again in 0.4 seconds), three times at the most.
        val now = HashMap(mem); val a = r.step(Page(labels, goal, now)) ?: return null
        val at = mem["at"]?.toIntOrNull() ?: 0; val page = labels.joinToString("|").hashCode().toString(); val waited = mem["waited"]?.toIntOrNull() ?: 0
        if (!a.done && at == r.plan.size && a.at in 1 until at && a.key != mem["last"] && mem["did_${a.key}"] != null && mem["page"] != page && waited < 3) { mem["page"] = page; mem["waited"] = "${waited + 1}"; return null }
        mem.putAll(now); mem["last"] = a.key; mem["did_${a.key}"] = "1"; mem["at"] = "${a.at}"; mem["page"] = page; mem.remove("waited")
        return a
    }
    // A page that is not known, and no helper: say so, and what comes next
    fun lost(id: String, at: Int): Answer {
        val plan = byId(id)?.plan ?: emptyList()
        val next = plan.getOrNull(at.coerceIn(0, maxOf(0, plan.size - 1)))?.replaceFirstChar { it.lowercase() } ?: "go on"
        return Answer("lost", "I do not know this page. Next: $next. Not here? Go back one page.", at = at.coerceIn(1, maxOf(1, plan.size)))
    }

    // ---- which of these tasks do their words ask for? ----
    // Strict on purpose: a question that is only near one of them goes to the helper, as before.
    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val WA = rx("\\bwhat'?s ?app\\b|\\bwatsap+\\b")
    private val SENT_TO_ME = rx("\\b(?:sent|sends|sending) (?:to )?(?:me|us)\\b|\\b(?:received?|recover|restore|deleted|save|download|find|print|hide|see|view|read|open|stop|block|why|when|what|which|who|quality|scheduled?|edit|computer|laptop|pc)\\b")
    private val PICTURE = "(?:photo|picture|pic|image|video|selfie)s?"
    private val NAMED = "(?:whats ?app|facebook|messenger|instagram|tik ?tok|telegram|you ?tube|chrome|gmail|snapchat)"
    fun pick(text: String): String? {
        val t = text.trim().replace('\u2019', '\''); if (t.isEmpty() || t.length > 120) return null
        fun has(s: String) = rx(s).containsMatchIn(t)
        val wa = WA.containsMatchIn(t)
        // the Play Store: an app by its name, or any app
        appIn(t)?.let { return if (has("^install")) "install_app" else "update_app" }
        if (has("^(?:(?:please|how (?:do|can|to)(?: i)?|i want to|show me how to|help me)\\s+)*(?:install|download) (?:an?|new|some|the)? ?(?:new )?apps?(?: (?:from|on|in) (?:the )?play ?store)?[?.! ]*$")) return "install_app"
        if (has("^(?:(?:please|how (?:do|can|to)(?: i)?|i want to|show me how to|help me)\\s+)*update (?:(?:my|all|the|an?|all my|all the) )?(?:apps?|$NAMED)(?: app)?(?: (?:from|on|in) (?:the )?play ?store)?[?.! ]*$")) return "update_app"
        if (!wa && has("\\b(?:free|clear|clean|make|create|get|need)\\b.{0,24}\\b(?:space|storage)\\b|\\b(?:phone|storage) (?:is |memory is )?full\\b|\\bnot enough (?:space|storage)\\b") &&
            !has("\\b(?:sd|card|drive|gmail|google|cloud|account|how much|left|check|tab|spacebar)\\b")) return "free_space"
        if (!wa && has("\\b(?:save|add|create|store|make)\\b.{0,20}\\b(?:contacts?|(?:phone |new |a |someone'?s? |somebody'?s? |friend'?s? )number)\\b|^new contact") &&
            !has("\\b(?:group|email|block|delete|remove|change|edit|transfer|import|export|sim|back ?up|find|emergency|my (?:own )?number|account|bank|money|favou?rites?|share|send|photo|picture|call|screen|widget|facebook|telegram)\\b")) return "contact"
        if (has("\\b(?:send|record|make)\\b.{0,30}\\b(?:voice ?note|voice message|audio message)s?\\b") && (wa || has("\\bvoice ?notes?\\b")) &&
            !has("\\b(?:listen|save|download|play|delete|forward|hear|transcri\\w+|telegram|messenger|sms|instagram|facebook|e-?mail|status|sent (?:to )?me|stop|convert)\\b")) return "wa_voice"
        if (!wa) return null
        val group = has("\\bgroups?\\b")
        if (group && has("\\b(?:delete|remove|erase|get rid of|leave|exit|quit|get out of)\\b(?:(?!\\b(?:members?|someone|somebody|persons?|people|him|her|them|messages?|$PICTURE|admins?|contacts?|numbers?|from|account|without)\\b)[^.?!]){0,50}?\\bgroups?\\b"))
            return "wa_delete_group"
        if (has("\\b(?:delete|unsend|remove|erase|take back)\\b.{0,30}\\bmessages?\\b") &&
            !has("\\b(?:all|every|recover|restore|disappearing|chats?|history|old|see|read|someone else|their|his|her|account|without|automatically)\\b")) return "wa_delete_msg"
        if (has("\\b(?:make|create|start|form|set ?up)\\b.{0,30}\\bgroup\\b") && !has("\\b(?:call|video|link|broadcast|community|admin|leave|delete|rules|icon|name|poll|event|description)\\b")) return "wa_new_group"
        if (has("\\b(?:post|put|add|upload|share|place|set|update)\\b.{0,40}\\bstatus\\b") &&
            !has("\\b(?:delete|remove|view|see|who|hide|save|download|mute|privacy|write|words|text|music|song|voice|link|from|someone|their|his|her|longer|minutes?)\\b")) return "wa_status"
        if (has("\\bcall(?:ing)?\\b") && has("\\b(?:make|start|do|place|call|have)\\b") &&
            !has("\\b(?:record\\w*|block|group|missed|stop|silence|mute|reject|ringtone|ring|hide|schedule\\w*|delete|history|link|answer|receive|switch|data|free|cost|charge|screen|share|computer|laptop|why|unknown|busy|not)\\b")) return "wa_call"
        if (has("\\b(?:send|share|attach)\\b.{0,60}\\b$PICTURE\\b") && !SENT_TO_ME.containsMatchIn(t) && !group.and(has("\\b(?:make|create)\\b")) &&
            !has("\\b(?:status|call|note|document|many|multiple|several|big|large|long|hd|compress\\w*|from my gallery to|email|facebook|telegram|drive|money|location)\\b")) return "wa_photo"
        return null
    }

    // v0.169: any free task: the first eleven, then the ones of Explore
    fun choose(text: String): String? = pick(text) ?: RoadsMore.pick(text)

    // The app on this phone the task is done in, as (name, package). apps: (name, package) of the apps with an icon.
    fun app(kind: String, goal: String, apps: List<Pair<String, String>>): Pair<String, String>? {
        fun pkg(vararg p: String) = p.firstNotNullOfOrNull { x -> apps.firstOrNull { it.second == x } }
        fun named(vararg n: String) = n.firstNotNullOfOrNull { x -> apps.firstOrNull { it.first.equals(x, true) } }
        return when (kind) {
            WHATSAPP -> if (goal.contains("business", true)) pkg("com.whatsapp.w4b") else pkg("com.whatsapp", "com.whatsapp.w4b")
            PLAY -> pkg("com.android.vending")
            SETTINGS -> pkg("com.android.settings") ?: named("Settings")
            CONTACTS -> named("Contacts") ?: pkg("com.google.android.contacts", "com.android.contacts", "com.samsung.android.app.contacts") ?: named("Phone", "Dialer") ?: pkg("com.google.android.dialer")
            else -> RoadsMore.app(kind, { pkg(*it) }, { named(*it) })   // v0.169
        }
    }
    // The small picture on its tile (MainActivity's IconView)
    fun icon(kind: String): String = when (kind) {
        "wa_photo" -> "photo"; "wa_voice" -> "mic"; "wa_call" -> "handset"; "wa_new_group" -> "people"; "wa_delete_group" -> "leave"; "wa_status" -> "ringed"
        "wa_delete_msg" -> "trash"; "contact" -> "person"; "free_space" -> "sweep"; "install_app" -> "download"; "update_app" -> "refresh"; else -> RoadsMore.icon(kind)
    }
}

// Check this phone (PhoneCheck) for the free guides: which steps came up on this phone, and where the way was lost. at: the step, from 1.
// Only the guides' own plan words are kept, never a word from the person's screen.
object RoadCheck {
    private fun plan(id: String) = Roads.byId(id)?.plan ?: emptyList()
    fun start(id: String) { if (plan(id).isNotEmpty()) { PhoneCheck.start(id, plan(id).size); found(id, 1) } }
    fun found(id: String, at: Int) = PhoneCheck.found(id, at - 1)
    fun lost(id: String, at: Int) { val p = plan(id); if (p.isNotEmpty()) minOf(at, p.size - 1).let { PhoneCheck.lost(id, it, p[it]) } }   // the step after the last one that came up
    fun help(id: String) = PhoneCheck.help(id)
    fun end(id: String, how: String) = PhoneCheck.end(id, how)
}
