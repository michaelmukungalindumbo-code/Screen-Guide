package zm.screenguide

// v0.169 (the owner, 28 Dec: "something like a gallery, or explore more"): every task the phone can guide by itself, in groups, with a
// search. All free: no AI, no waiting, the same way each time. What is in it and how it is found; MainActivity draws it. No Android
// here (ExploreTest).
object Explore {
    class Group(val id: String, val name: String, val icon: String, val about: String, vararg val tasks: String)
    val groups = listOf(
        Group("whatsapp", "WhatsApp", "chat", "Messages, calls, groups",
            "wa_text", "wa_photo", "wa_voice", "wa_call", "wa_doc", "wa_location", "wa_status", "wa_forward", "wa_new_group", "wa_add", "wa_picture", "wa_mute", "wa_delete_msg", "wa_delete_group", "wa_backup", "wa_big"),
        Group("data", "Save your data", "data", "Make your bundle last",
            "data_apps", "data_saver", "app_data", "wa_data", "yt_data", "play_auto", "mobile_data", "wifi", "hotspot", "airplane"),
        Group("safe", "Safe and private", "shield", "Block, hide, protect",
            "wa_block", "block_call", "wa_groups", "wa_linked", "wa_seen", "wa_ticks", "app_perm", "web_history"),
        Group("online", "Find things online", "search", "Google, YouTube, Maps",
            "web_search", "yt_watch", "maps_place", "web_save", "yt_upload", "install_app", "update_app"),
        Group("work", "School and work", "bag", "Email, scan, SMS",
            "scan", "email", "email_file", "sms", "contact", "alarm"),
        Group("photos", "Photos and Facebook", "photo", "Keep them, share them",
            "photos_backup", "photo_back", "screenshot", "fb_photo", "fb_picture"),
        Group("look", "Screen and sound", "palette", "Bigger, darker, quieter",
            "text_size", "dark", "timeout", "wallpaper", "ringtone", "sound", "quiet", "app_quiet"),
        Group("fix", "Fix my phone", "tools", "Full, slow, stuck",
            "free_space", "storage", "stop_app", "uninstall", "battery_saver", "battery_apps", "bt_speaker", "bluetooth", "location", "time", "phone_update", "model", "torch"))
    fun group(id: String): Group? = groups.firstOrNull { it.id == id }
    fun of(task: String): Group? = groups.firstOrNull { task in it.tasks }
    // What people ask for first (GSMA's study, and the owner's own list)
    val popular = listOf("wa_call", "free_space", "data_apps", "web_search", "wa_voice", "photo_back", "scan", "wa_block")

    // A few words under the task's name
    private val abouts = mapOf("hotspot" to "Share your internet", "battery_saver" to "When it is almost empty", "data_saver" to "Fewer things use it", "screenshot" to "A picture of your screen", "wifi" to "Internet from a router nearby",
        "storage" to "See how full it is", "text_size" to "Easier to read", "bluetooth" to "For speakers and earphones", "airplane" to "No calls, no internet", "sound" to "Hear every call", "mobile_data" to "Internet from your SIM", "location" to "For maps", "torch" to "Light in the dark")
    fun about(id: String): String = Roads.byId(id)?.about ?: abouts[id] ?: ""

    // Other words people use for a task, for the search
    private val also = mapOf(
        "wa_text" to "chat write sms text start", "wa_photo" to "picture image video gallery share", "wa_voice" to "voice audio record speak talk", "wa_call" to "video phone ring", "wa_doc" to "pdf cv file letter certificate share attach",
        "wa_location" to "where place map share", "wa_status" to "story post picture video", "wa_forward" to "share resend", "wa_new_group" to "create start family church school", "wa_add" to "member people person",
        "wa_picture" to "photo dp profile change", "wa_mute" to "silence noise notifications stop", "wa_delete_msg" to "remove unsend wrong mistake", "wa_delete_group" to "leave exit remove", "wa_backup" to "backup keep new phone google drive", "wa_big" to "text font size letters small read eyes",
        "data_apps" to "bundle internet mb finish using usage", "data_saver" to "bundle internet mb less", "app_data" to "bundle internet mb background finish", "wa_data" to "bundle download photos automatic mb", "yt_data" to "bundle video quality mb", "play_auto" to "update automatic bundle play store mb",
        "mobile_data" to "internet bundle sim on network", "wifi" to "internet network wireless connect", "hotspot" to "share internet tether friend", "airplane" to "flight mode off",
        "wa_block" to "stop scam stranger disturb", "block_call" to "caller stop scam stranger disturb phone", "wa_groups" to "groups add scam privacy", "wa_linked" to "hacked spy devices computer web log out", "wa_seen" to "last seen online hide privacy", "wa_ticks" to "read receipts seen hide privacy",
        "app_perm" to "permission spy camera microphone privacy", "web_history" to "browsing clear chrome privacy", "web_search" to "internet question find chrome browser jobs", "yt_watch" to "watch video search music lesson", "maps_place" to "map directions road location clinic lost", "web_save" to "download offline page read chrome",
        "yt_upload" to "upload post channel", "install_app" to "download get new play store", "update_app" to "newer play store", "scan" to "pdf certificate cv paper camera drive", "email" to "gmail mail write", "email_file" to "gmail attach cv pdf certificate job", "sms" to "text message airtime write",
        "contact" to "number phone name add", "alarm" to "wake morning clock ring", "photos_backup" to "backup google lost keep pictures", "photo_back" to "recover restore lost picture bin trash", "screenshot" to "picture screen capture", "fb_photo" to "post picture upload share", "fb_picture" to "profile photo dp change",
        "text_size" to "words font big letters small read eyes", "dark" to "night mode black theme eyes", "timeout" to "sleep light off lock display", "wallpaper" to "background picture home", "ringtone" to "ring sound song music", "sound" to "volume loud ring hear", "quiet" to "silent do not disturb night noise", "app_quiet" to "notifications stop noise messages",
        "free_space" to "storage full memory clean delete", "storage" to "memory full space gb", "stop_app" to "freeze frozen hang crash close force", "uninstall" to "delete app remove space", "battery_saver" to "power charge low", "battery_apps" to "power charge drain finish", "bt_speaker" to "earphones headphones music pair", "bluetooth" to "connect pair",
        "location" to "gps maps where", "time" to "clock date wrong change", "phone_update" to "system software android new", "model" to "name type infinix tecno samsung about", "torch" to "flashlight light")
    private val small = setOf("a", "an", "the", "to", "on", "in", "my", "me", "i", "how", "do", "can", "is", "of", "for", "and", "with", "your", "please", "want", "help", "show", "it")
    private fun parts(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    private fun fits(q: String, w: String) = w == q || (q.length >= 2 && w.startsWith(q)) || (w.length >= 4 && q.startsWith(w) && q.length - w.length <= 4)   // "sending" and "send", "scanning" and "scan"

    // For the tasks people taught (their own names): is every word that matters in it? (the owner, 28 Dec: "add a search bar for offline
    // tasks and shared tasks so that I can easily find them")
    fun finds(query: String, vararg text: String): Boolean {
        val all = parts(query); val q = all.filter { it !in small }.ifEmpty { all }.ifEmpty { return false }; val t = text.flatMap { parts(it) }
        return q.all { w -> t.any { fits(w, it) } }
    }
    // Enough typed to look for: one letter says nothing yet
    fun enough(query: String) = query.trim().length >= 2

    // The tasks that fit the words typed, best first. title: the name on the tile. Every word that matters must be found somewhere.
    fun search(query: String, title: (String) -> String): List<String> {
        val all = parts(query); val q = all.filter { it !in small }.ifEmpty { return emptyList() }
        val sure = Roads.choose(query)
        return groups.flatMap { g -> g.tasks.map { it to g } }.mapNotNull { (id, g) ->
            val t = parts(title(id)); val a = parts(about(id)); val k = parts(also[id] ?: ""); val n = parts(g.name)
            var sum = 0
            for (w in q) sum += when { t.any { fits(w, it) } -> 6; k.any { fits(w, it) } -> 4; a.any { fits(w, it) } -> 3; n.any { fits(w, it) } -> 1; else -> return@mapNotNull if (id == sure) id to 100 else null }
            id to (if (id == sure) 100 + sum else sum)
        }.sortedByDescending { it.second }.map { it.first }
    }
}
