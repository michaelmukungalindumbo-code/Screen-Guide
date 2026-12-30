package zm.screenguide

import zm.screenguide.Roads.Answer
import zm.screenguide.Roads.Page
import zm.screenguide.Roads.Road
import zm.screenguide.Roads.Word

// v0.169 (the owner, 28 Dec: "add more, something like a gallery, or explore more, add multiple offline tasks … our best attempt at
// attracting users instead of relying on the online tasks"): more tasks guided by the phone itself, for the Explore page (Explore.kt).
// Chosen from what new smartphone users say they want to learn (GSMA's study of Africa and India: WhatsApp calls, voice notes and
// status, searching YouTube, Google and Maps, sending photos, the cost of data, blocking people, privacy) and from ScreenGuide's own tests.
//
// Where the pages come from: the owner's phone (his recordings, Nov and Dec), GitHub's phone (Settings, Clock, Messages, Chrome: read
// there on 28 Dec), and the apps' own help pages for the rest. Names differ between phones, so every row has the names other makers use.
// A page that is not known says so, and what comes next (Roads.lost): it never guesses.
object RoadsMore {
    private fun q(w: String) = "\u201C$w\u201D"
    private fun tapOn(key: String, label: String?, at: Int, why: String = "") = Roads.tapOn(key, label, at, why)
    private fun words(key: String, say: String, at: Int, top: Boolean = false) = Roads.words(key, say, at, top)
    private fun done(say: String) = Roads.done(say)
    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    // "Don't allow", with either apostrophe
    private fun both(w: String) = arrayOf(w, w.replace('\'', '\u2019'))

    // ---- a page of the phone's Settings ----
    private val ROOT = arrayOf("bluetooth", "wi-fi", "wlan", "battery", "battery lab", "apps", "display", "display & brightness", "display and brightness", "sound & vibration", "sounds and vibration", "sound",
        "security", "security & privacy", "security and privacy", "location", "privacy", "system", "google", "storage", "about phone", "my phone", "accessibility", "notifications", "network & internet", "connections",
        "connected devices", "sim & network settings", "hotspot & connections", "notification & status bar", "wallpapers & personalization", "wallpaper & style", "digital wellbeing & parental controls", "accounts & sync",
        "general management", "software update", "additional settings", "lock screen", "home screen")
    private fun root(p: Page) = p.count(*ROOT) >= 4
    // One row to tap on the way: every name it has on some phone. at: its step in the plan.
    private class Row(val at: Int, val say: String, vararg val names: String)
    private fun row(p: Page, r: Row): Answer? = p.tap(*r.names)?.let { tapOn("row${r.at}", it, r.at) }
    // The way down through Settings. The deepest row that shows is the one to tap; on a page whose title is a row of the way, the next one is
    // further down; on the first page of Settings, the first one is.
    private fun way(p: Page, vararg rows: Row): Answer? {
        for (r in rows.reversed()) row(p, r)?.let { return it }
        for (i in rows.indices.reversed()) if (i < rows.size - 1 && p.words.any { it.key in rows[i].names && !it.tap }) return further(p, rows[i + 1])
        return if (root(p)) Answer("down", "Scroll down to find ${q(rows[0].say)}.", look = rows[0].say, at = rows[0].at) else null
    }
    private fun further(p: Page, r: Row): Answer = p.words.firstOrNull { it.key == "advanced" && it.tap }?.let { tapOn("more", it.name, r.at) }
        ?: Answer("down${r.at}", "Scroll down to find ${q(r.say)}.", look = r.say, at = r.at)
    private fun switchOf(p: Page, vararg n: String): Word? = n.firstNotNullOfOrNull { k -> p.words.firstOrNull { it.key == k && it.tag.startsWith("switch ") } }
    // A switch to turn on or off. null: it is not on this page.
    private fun turn(p: Page, w: Word?, on: Boolean, at: Int, say: String, already: String): Answer? {
        if (w == null) return null
        if ((w.tag == "switch on") == on) return done(if (p.said("turn")) say else already)
        return Answer("turn", "Tap ${q(w.name)} to turn it ${if (on) "on" else "off"}.", w.name, at = at)
    }

    private val DISPLAY = Row(1, "Display", "display", "display & brightness", "display and brightness", "display & touch", "screen")
    private fun dark(p: Page): Answer? {
        val names = arrayOf("use dark theme", "use dark mode", "dark theme", "dark mode", "dark")
        val say = "Done. The dark look is on. It is softer on your eyes at night."
        p.words.firstOrNull { it.key in names && it.selected }?.let { return done(say) }
        val already = "The dark look is on already. To go back to white, tap that switch again."
        if (p.has(*names) && p.has("schedule")) {   // Android 11: the words open a page of their own, with a button
            if (p.has("turn off now", "turn off until sunrise")) return done(if (p.said("turn", "now")) say else already)
            p.tap("turn on now")?.let { return tapOn("now", it, 2) }
        }
        return turn(p, switchOf(p, *names), true, 2, say, already)
            ?: way(p, DISPLAY, Row(2, "Dark theme", "dark theme", "dark mode", "dark"))
    }

    private val HOW_LONG = Regex("^(?:after )?\\d{1,2} ?(?:s|sec|secs|seconds?|m|min|mins|minutes?|h|hours?)(?: of inactivity)?$|^never$|^always on$")
    private fun timeout(p: Page): Answer? {
        val all = p.words.filter { HOW_LONG.matches(it.key) }
        if (all.size >= 3) return chosen(p, all) { words("pick", "Tap how long your screen should stay on. 2 minutes is good.", 3) } ?: done("Done. Your screen now stays on longer.")
        if (p.last == "pick") return done("Done. The screen now goes off after the time you chose.")
        return way(p, DISPLAY, Row(2, "Screen timeout", "screen timeout", "sleep", "auto screen off", "auto screen-off", "screen off time", "screen auto-off", "turn off screen", "auto-lock screen", "auto lock"))
    }
    // A list of round choices: until another one is chosen than at first, ask. null: they chose.
    private fun chosen(p: Page, all: List<Word>, ask: () -> Answer): Answer? {
        val now = all.firstOrNull { it.selected }?.key ?: ""
        val was = p.mem.getOrPut("was") { now }
        return if (now.isNotEmpty() && was.isNotEmpty() && now != was) null else ask()
    }

    private val SET_IT = arrayOf("set wallpaper", "set as wallpaper", "apply", "set", "use")
    private val WHERE = arrayOf("home screen", "lock screen", "home screen and lock screen", "home and lock screens", "home & lock screen", "home screen & lock screen", "home and lock screen", "both", "set as home screen", "set as lock screen", "set both", "set as both")
    private fun wallpaper(p: Page): Answer? {
        if (p.count(*WHERE) >= 2 && !root(p)) return words("where", "Tap where you want it: the home screen, the lock screen, or both.", 5)
        if (p.last == "where" && p.tap(*SET_IT) == null) return done("Done. Your new picture is set. Go to your home screen to see it.")
        p.tap(*SET_IT)?.let { return tapOn("set", it, 4) }
        if (p.last == "set") return done("Done. Your new picture is set. Go to your home screen to see it.")
        val first = Row(1, "Wallpaper", "wallpaper", "wallpapers", "wallpaper & style", "wallpaper and style", "wallpapers & personalization", "wallpapers & personalisation", "wallpaper & personalization", "wallpaper and themes")
        val change = Row(2, "Change wallpaper", "change wallpaper", "change wallpapers", "more wallpapers", "my photos", "gallery", "photos")
        if (p.said("row1") || p.said("row2") || !root(p)) {
            row(p, change)?.let { return it }
            if (p.said("row1") && !root(p)) row(p, first)?.takeIf { p.last != "pick" }?.let { return it }
            if (p.said("row1", "row2") && !root(p)) return words("pick", "Tap the picture you want. You can scroll to see more.", 3)
        }
        return way(p, first)
    }

    private val RINGTONE = Row(2, "Phone ringtone", "phone ringtone", "ringtone", "call ringtone", "incoming call ringtone", "sim 1 ringtone", "sim1 ringtone", "ringtone sim 1", "ringtones", "ringtone - sim 1")
    private val SOUNDS = Row(1, "Sound", "sound & vibration", "sounds and vibration", "sound and vibration", "sounds & vibration", "sound", "sounds", "ringtones & vibration")
    private fun ringtone(p: Page): Answer? {
        if (p.last == "ok" || p.last == "pick" && p.tap(*RINGTONE.names) != null) return done("Done. This is your new ringtone.")
        if (p.said("row2") && p.tap(*RINGTONE.names) == null && !root(p)) {   // the list of sounds (GitHub's phone: groups of sounds first, and Save comes up later)
            val ok = p.tap("save", "ok", "apply", "done", "set as ringtone"); val now = p.words.firstOrNull { it.selected }?.key ?: ""
            val first = p.mem.getOrPut("was") { "${ok ?: ""}/$now" }
            if (ok != null && (first.startsWith("/") || (now.isNotEmpty() && !first.endsWith("/$now")))) return tapOn("ok", ok, 4)
            return if (p.has("browse ringtones")) words("group", "Tap a group of sounds, to open it.", 3) else words("pick", "Tap a sound to hear it. Tap others until you find one you like.", 3)
        }
        return way(p, SOUNDS, RINGTONE)
    }

    private fun quiet(p: Page): Answer? {
        val names = arrayOf("do not disturb", "use do not disturb")
        val say = "Done. Your phone is quiet now. To hear it again, turn this off here."
        if (p.has("turn off now")) return done(if (p.said("turn")) say else "Do Not Disturb is on already. Your phone is quiet.")
        p.tap("turn on now")?.let { return Answer("turn", "Tap ${q(it)}.", it, at = 2) }
        return turn(p, switchOf(p, *names), true, 2, say, "Do Not Disturb is on already. Your phone is quiet.") ?: way(p, SOUNDS, Row(2, "Do Not Disturb", *names))
    }

    private val SYSTEM = Row(1, "System", "system", "general management", "additional settings", "system management", "system & updates")
    private fun time(p: Page): Answer? {
        val auto = arrayOf("set time automatically", "automatic date & time", "automatic date and time", "use network-provided time", "automatically set time", "set automatically", "auto date & time", "set date and time automatically")
        val zone = arrayOf("set time zone automatically", "automatic time zone", "use network-provided time zone", "automatically set time zone", "set automatically based on location", "auto time zone")
        val a = switchOf(p, *auto); val z = switchOf(p, *zone)
        val say = "Done. Your phone now gets the right time by itself."
        if (a != null && a.tag == "switch off") return Answer("turn", "Tap ${q(a.name)} to turn it on.", a.name, at = 2)
        if (z != null && z.tag == "switch off") return Answer("zone", "Tap ${q(z.name)} to turn it on too.", z.name, at = 2)
        if (a != null) return done(if (p.said("turn", "zone")) say else "The time is set by the network already. If it is still wrong, turn this switch off, then set the time under it.")
        return way(p, SYSTEM, Row(2, "Date & time", "date & time", "date and time", "date & time settings"))
    }

    // ---- one app's page in Settings ----
    private val SIZE = Regex("\\d(?:[.,]\\d+)? ?(?:gb|mb|kb|b)\\b")
    private val APP_ROWS = arrayOf("notifications", "app notifications", "manage notifications", "permissions", "app permissions", "storage & cache", "storage and cache", "storage", "storage usage", "mobile data & wi-fi", "mobile data & wlan", "mobile data", "data usage",
        "battery", "app battery usage", "screen time", "open by default", "set as default", "advanced", "force stop", "uninstall", "disable", "open", "app details", "screen time in app")
    private fun appInfo(p: Page) = p.has("app info") && p.count(*APP_ROWS) >= 2 || p.count("force stop", "uninstall", "disable", "archive") >= 1 && p.count(*APP_ROWS) >= 3
    private val APPS = Row(1, "Apps", "apps", "apps & notifications", "app management", "manage apps", "applications", "apps and notifications", "application manager")
    // The list of all apps: they choose. why: "you want to remove".
    private fun theApp(p: Page, why: String): Answer? {
        p.find(Regex("^see all(?: \\d+)?(?: apps)?$"))?.takeIf { it.tap }?.let { return tapOn("all", it.name, 1) }
        if (root(p)) return way(p, APPS)
        p.tap("manage apps", "app management", "app settings")?.takeIf { !p.words.any { w -> SIZE.containsMatchIn(w.key) } && p.last != "all" }?.let { return tapOn("all", it, 1) }
        return if (p.words.size >= 4) words("app", "Tap the app $why. Scroll down to see more.", 2) else null
    }
    private val SURE_OUT = rx("\\buninstall\\b.*\\?$")
    private fun uninstall(p: Page): Answer? {
        if (p.find(SURE_OUT) != null && p.tap("cancel") != null) return Answer("sure", "If you are sure, tap ${q(p.tap("ok", "uninstall") ?: "OK")}.", p.tap("ok", "uninstall"), at = 4)
        if (p.last == "sure") return done("Done. The app is gone from your phone.")
        if (appInfo(p)) return p.tap("uninstall")?.let { Answer("uninstall", "Tap ${q(it)}, if you do not need this app any more.", it, at = 3) }
            ?: Answer("stays", "This app came with the phone, so it cannot be removed. Go back and choose another one.", p.back, at = 2)
        return theApp(p, "you do not need any more")
    }
    private fun stopApp(p: Page): Answer? {
        if (p.find(rx("^force stop\\b.*\\?$")) != null || (p.said("stop") && p.tap("cancel") != null)) return tapOn("sure", p.tap("ok", "force stop"), 4)
        if (p.last == "sure") return done("Done. The app is stopped. Open it again from your home screen.")
        if (appInfo(p)) return tapOn("stop", p.tap("force stop"), 3) ?: Answer("down3", "Scroll down to find ${q("Force stop")}.", look = "Force stop", at = 3)
        return theApp(p, "that is stuck")
    }
    private val ALL_NOTES = Regex("^(?:all .*notifications|(?:show|allow) (?:.* )?notifications?)$")
    private fun appQuiet(p: Page): Answer? {
        val sw = p.words.firstOrNull { it.tag.startsWith("switch ") && ALL_NOTES.matches(it.key) }
        turn(p, sw, false, 4, "Done. This app will not send you notifications any more.", "This app cannot send you notifications already. Nothing to do.")?.let { return it }
        if (appInfo(p)) return tapOn("row3", p.tap("notifications", "app notifications", "manage notifications"), 3) ?: Answer("down3", "Scroll down to find ${q("Notifications")}.", look = "Notifications", at = 3)
        return theApp(p, "that disturbs you")
    }
    private fun appData(p: Page): Answer? {
        val sw = switchOf(p, "background data", "allow background data usage", "background data usage", "allow background data")
        turn(p, sw, false, 4, "Done. This app now uses your data only while you have it open.", "This app does not use data in the background already. Nothing to do.")?.let { return it }
        if (appInfo(p)) return tapOn("row3", p.tap("mobile data & wi-fi", "mobile data & wlan", "mobile data and wi-fi", "mobile data & wifi", "mobile data", "data usage", "app data usage", "wi-fi & mobile data"), 3)
            ?: Answer("down3", "Scroll down to find ${q("Mobile data")}.", look = "Mobile data", at = 3)
        return theApp(p, "that eats your data")
    }
    private fun permission(p: Page): Answer? {
        p.tap("deny anyway", *both("don't allow anyway"))?.let { return tapOn("anyway", it, 5) }   // GitHub's phone asks once more
        val no = p.words.firstOrNull { it.key in both("don't allow") + arrayOf("deny") && it.tag != "text" }
        if (no != null) return if (no.selected) done(if (p.said("deny", "anyway")) "Done. This app cannot use it any more. You can allow it again on this page." else "This app is not allowed to use it already. Nothing to do.")
            else tapOn("deny", no.name, 5)
        if (p.last == "deny" || p.last == "anyway") return done("Done. This app cannot use it any more. You can allow it again on this page.")
        // Only on the app's own page of permissions: the list of all apps has Calendar, Camera and Contacts too (GitHub's phone)
        if (!appInfo(p) && (p.said("row3") || p.has("app permissions", "allowed", "denied", "not allowed")) && p.count("camera", "microphone", "contacts", "location", "phone", "sms", "files and media", "photos and videos", "calendar", "call logs") >= 1)
            return words("which", "Tap what this app must not use, such as Camera or Microphone.", 4)
        if (appInfo(p)) return tapOn("row3", p.tap("permissions", "app permissions"), 3) ?: Answer("down3", "Scroll down to find ${q("Permissions")}.", look = "Permissions", at = 3)
        return theApp(p, "you want to stop")
    }

    private val PERCENT = Regex("^(?:less than )?\\d{1,3}(?:\\.\\d+)? ?%")
    private fun batteryApps(p: Page): Answer? {
        val rows = p.words.count { PERCENT.containsMatchIn(it.key) || it.key == "0%" }
        if (p.has("battery saver", "battery manager", "battery percentage") && p.has("battery") && p.tap("battery usage", "view detailed usage") == null && !p.said("row2") && !root(p))   // Android 11: behind the three dots
            p.tap("more options")?.let { return Answer("dots", "Tap the three dots at the top.", it, at = 2) }
        if (p.said("row2") && rows >= 2 || rows >= 4) return done("Done. The apps at the top use the most battery. If you do not need one, remove it, or close it when you finish.")
        return way(p, Row(1, "Battery", "battery", "battery lab", "battery & power saving", "battery and device care", "battery & performance", "power management", "battery & device care"),
            Row(2, "Battery usage", "battery usage", "view detailed usage", "app battery usage", "power usage", "battery usage details", "view details", "power consumption", "power consumption ranking", "battery usage ranking", "battery usage by app"))
            ?: if (p.said("row2")) done("Done. This page shows what uses your battery.") else null
    }
    private fun dataApps(p: Page): Answer? {
        val sizes = p.words.count { SIZE.containsMatchIn(it.key) }
        val list = p.tap("app data usage", "mobile data usage", "view app data usage", "data usage ranking", "app usage", "usage by app", "data usage by app")
        if (list != null && p.last != "list") return tapOn("list", list, 3)
        if (list == null && !root(p) && p.count("mobile data", "data saver", "data warning & limit", "wi\u2011fi data usage", "wi-fi data usage", "data limit") >= 2 && !p.said("list"))   // GitHub's phone: the list is behind a row further down
            return Answer("down3", "Scroll down to find ${q("App data usage")}.", look = "App data usage", at = 3)
        if (sizes >= 3 && !root(p) && !p.has("data warning & limit", "mobile network", "roaming")) return done("Done. The apps at the top use the most of your data.")
        return way(p, Row(1, "SIM & Network", "sim & network settings", "network & internet", "connections", "sim cards & mobile networks", "mobile network", "sim & network", "mobile networks", "dual sim & mobile network"), Row(2, "Data usage", "data usage", "app data usage", "data traffic management"))
            ?: if (sizes >= 1 && !root(p)) done("Done. This page shows how much data your phone has used.") else null
    }

    private val NEWEST = rx("\\b(?:up to date|latest version|no updates? available|already the latest)\\b")
    private val COMING = rx("^(?:downloading|installing|preparing|verifying|optimi[sz]ing|checking for updates?|checking for system updates?)\\b|^\\d{1,3} ?%")
    private fun phoneUpdate(p: Page): Answer? {
        if (p.find(NEWEST) != null) return done("Done. Your phone has the newest software already.")
        val go = p.tap("download and install", "download & install", "download now", "download", "install now", "update now", "resume", "resume download", "restart now", "restart")
        if (go != null) return Answer("get", "Use Wi-Fi if you can: this is big. Charge your phone, then tap ${q(go)}.", go, at = 4)
        if (p.find(COMING) != null) return if (p.said("get")) done("Done. The update is on its way. Keep your phone on the charger until it finishes.") else words("wait", "One moment. Your phone is looking for an update.", 3)
        p.tap("check for update", "check for updates", "check for system updates", "check now", "check")?.let { return if (p.last == "check") words("wait", "One moment. Your phone is looking for an update.", 3) else tapOn("check", it, 3) }
        return way(p, SYSTEM, Row(2, "System update", "system update", "system updates", "software update", "software updates", "updates", "phone update"))
    }
    private fun model(p: Page): Answer? {
        val at = p.words.indexOfFirst { it.key in setOf("model", "model number", "model name", "phone model", "device model", "model & hardware", "model and hardware") }
        val name = p.words.getOrNull(at + 1)?.name
        if (at >= 0) return done(if (name != null && name.length in 3..30 && name.any { it.isDigit() } && !Regex("^(?:android|imei|serial|sim)", RegexOption.IGNORE_CASE).containsMatchIn(name)) "Done. Your phone is a ${q(name)}. That is its model." else "Done. This page shows your phone\u2019s name and model.")
        p.words.firstOrNull { it.key == "device name" || it.key == "phone name" }?.let { return done("Done. This page shows your phone\u2019s name.") }
        return way(p, Row(1, "About phone", "about phone", "my phone", "about device", "about tablet", "about this phone"))
    }

    private val JOINED = Regex("^(?:connected\\b|active\\b(?!.*not))|\\bconnected (?:for|to)\\b")
    private fun speaker(p: Page): Answer? {
        val sw = switchOf(p, "bluetooth", "use bluetooth", "on", "off")
        if (sw != null && sw.tag == "switch off") return Answer("turn", "Tap ${q(sw.name)} to turn it on.", sw.name, at = 2)
        if (p.find(rx("^pair with .*\\?$|^bluetooth pairing request")) != null || (p.said("pick") && p.tap("pair") != null)) return tapOn("pair", p.tap("pair", "ok"), 4)
        if (p.said("pick", "pair") && p.find(JOINED) != null) return done("Done. It is connected. Play a song to hear it.")
        if (p.has("available devices", "other devices", "nearby devices") || p.last == "new") return words("pick", "Switch the speaker on. When its name shows here, tap it.", 4)
        p.tap("pair new device", "add device", "search for devices", "scan", "pair a new device")?.let { return tapOn("new", it, 3) }
        return way(p, Row(1, "Bluetooth", "bluetooth", "connected devices", "connections", "bluetooth & device connection"))
    }

    // ---- WhatsApp: its settings ----
    private val WA_SET = arrayOf("account", "privacy", "avatar", "lists", "chats", "notifications", "storage and data", "accessibility", "app language", "help", "help and feedback", "invite a friend", "invite a contact", "app updates", "favorites", "favourites")
    private fun waSettings(p: Page) = !Roads.tabs(p) && p.count(*WA_SET) >= 4
    // From wherever they are to WhatsApp's settings. at: 2 the three dots, 3 Settings.
    private fun toSettings(p: Page): Answer? = when {
        p.has("linked devices", "new broadcast", "broadcast lists", "starred", "starred messages") && p.tap("settings") != null -> tapOn("set", p.tap("settings"), 3)
        Roads.ticked(p) -> Answer("untick", "Tap the back arrow first.", p.tap("done", "navigate up", "back", "close", "cancel"), at = 2)
        Roads.tabs(p) -> p.tap("more options", "menu")?.let { Answer("dots", "Tap the three dots at the top.", it, at = 2) } ?: words("dots", "Tap the three dots at the top.", 2)
        Roads.chat(p) -> Answer("back", "Tap the back arrow, to go to your list of chats.", p.back, at = 2)
        else -> null
    }
    private fun waRow(p: Page, at: Int, say: String, vararg names: String): Answer? = if (!waSettings(p)) null else row(p, Row(at, say, *names)) ?: Answer("down$at", "Scroll down to find ${q(say)}.", look = say, at = at)
    private val PRIVATE = arrayOf("last seen and online", "last seen & online", "profile picture", "profile photo", "about", "links", "status", "read receipts", "default message timer", "groups", "live location", "app lock", "chat lock", "blocked contacts", "calls", "advanced", "avatar stickers")
    private fun privacy(p: Page) = p.count(*PRIVATE) >= 3 && !Roads.tabs(p)
    private fun ticks(p: Page): Answer? {
        if (privacy(p)) return turn(p, switchOf(p, "read receipts"), false, 5, "Done. People cannot see when you read their messages. You cannot see theirs either.", "The blue ticks are off already. Nothing to do.")
            ?: Answer("down5", "Scroll down to find ${q("Read receipts")}.", look = "Read receipts", at = 5)
        return waRow(p, 4, "Privacy", "privacy") ?: toSettings(p)
    }
    private fun whoAdds(p: Page): Answer? {
        val mine = p.words.firstOrNull { it.key == "my contacts" }
        if (mine != null && p.has("everyone")) {
            if (mine.selected) return p.tap("done", "ok")?.let { tapOn("ok", it, 6) } ?: done(if (p.said("mine")) "Done. Only people in your contacts can add you to groups." else "Only your contacts can add you already. Nothing to do.")
            return tapOn("mine", mine.name, 6)
        }
        if (p.last in listOf("mine", "ok")) return done("Done. Only people in your contacts can add you to groups.")
        if (privacy(p)) return row(p, Row(5, "Groups", "groups")) ?: Answer("down5", "Scroll down to find ${q("Groups")}.", look = "Groups", at = 5)
        return waRow(p, 4, "Privacy", "privacy") ?: toSettings(p)
    }
    private fun lastSeen(p: Page): Answer? {
        val no = p.words.firstOrNull { it.key == "nobody" }
        if (no != null && p.has("everyone")) return if (no.selected) done(if (p.said("nobody")) "Done. Nobody can see when you were last on WhatsApp. You cannot see theirs either." else "Nobody can see it already. Nothing to do.") else tapOn("nobody", no.name, 6)
        if (privacy(p)) return row(p, Row(5, "Last seen and online", "last seen and online", "last seen & online", "last seen")) ?: words("up", "Scroll up to find ${q("Last seen and online")}.", 5)
        return waRow(p, 4, "Privacy", "privacy") ?: toSettings(p)
    }
    private val KINDS = arrayOf("photos", "audio", "videos", "documents")
    private fun waData(p: Page): Answer? {
        val say = "Done. WhatsApp now waits for your tap before it uses your data for photos and videos."
        if (p.tap("ok") != null && p.words.count { it.key in KINDS && it.tag.startsWith("switch ") } >= 3) {
            val on = p.words.firstOrNull { it.key in KINDS && it.tag == "switch on" }
            return if (on != null) Answer("off_${on.key}", "Tap ${q(on.name)} to take its tick away.", on.name, at = 6) else tapOn("ok", p.tap("ok"), 6)
        }
        if (p.last == "ok") return done(say)
        p.tap("when using mobile data")?.let { return tapOn("row5", it, 5) }
        if (p.has("media auto-download", "network usage", "manage storage")) return Answer("down5", "Scroll down to find ${q("When using mobile data")}.", look = "When using mobile data", at = 5)
        return waRow(p, 4, "Storage and data", "storage and data", "data and storage usage", "storage & data") ?: toSettings(p)
    }
    private val BACKING = rx("^(?:backing up|preparing|uploading|backup in progress)\\b|^\\d{1,3} ?%")
    private fun waChats(p: Page) = !Roads.tabs(p) && p.count("theme", "default chat theme", "enter is send", "media visibility", "font size", "chat backup", "transfer chats", "chat history", "app language", "voice message transcripts") >= 3 && !waSettings(p)
    private fun waBackup(p: Page): Answer? {
        Roads.allow(p, 6)?.let { return it }
        if (p.find(BACKING) != null || p.last == "save" && p.tap("back up", "back up now") == null) return done("Done. Your chats are being saved now. Keep your internet on until it finishes.")
        p.tap("back up", "back up now")?.let { return Answer("save", "Tap ${q(it)}. Use Wi-Fi if you can.", it, at = 6) }
        if (waChats(p)) return row(p, Row(5, "Chat backup", "chat backup")) ?: Answer("down5", "Scroll down to find ${q("Chat backup")}.", look = "Chat backup", at = 5)
        return waRow(p, 4, "Chats", "chats") ?: toSettings(p)
    }
    private fun waBig(p: Page): Answer? {
        val big = p.words.firstOrNull { it.key == "large" }
        if (big != null && p.has("small", "medium")) return if (big.selected) (p.tap("ok")?.let { tapOn("ok", it, 6) } ?: done("Done. The words in your chats are bigger now.")) else tapOn("large", big.name, 6)
        if (p.last in listOf("large", "ok")) return done("Done. The words in your chats are bigger now.")
        if (waChats(p)) return row(p, Row(5, "Font size", "font size")) ?: Answer("down5", "Scroll down to find ${q("Font size")}.", look = "Font size", at = 5)
        return waRow(p, 4, "Chats", "chats") ?: toSettings(p)
    }
    private fun linked(p: Page): Answer? {
        if (p.has("link a device") && !Roads.tabs(p)) return done("Look at the list here. Only computers and phones you know should be on it. If you see a strange one, tap it, then tap ${q("Log out")}.")
        p.tap("linked devices")?.let { return tapOn("linked", it, 3) }
        return toSettings(p)
    }
    private val WA_TOP = setOf("navigate up", "back", "search", "settings", "qr code", "add account", "more options", "add or switch accounts", "add or switch account", "switch account", "show qr code", "add to list")
    private val CROP = arrayOf("done", "ok", "save", "crop")
    private fun waPicture(p: Page): Answer? {
        Roads.allow(p, 5)?.let { return it }
        if (p.said("pick") && p.tap(*CROP) != null && !waSettings(p) && !Roads.tabs(p)) return tapOn("crop", p.tap(*CROP), 7)
        if (p.last == "crop") return done("Done. This is your new picture. Your contacts can see it.")
        if (p.tap("gallery") != null && p.has("camera", "avatar")) return tapOn("gallery", p.tap("gallery"), 5)
        if (p.said("gallery")) return words("pick", "Tap the photo you want.", 6)
        if (!waSettings(p) && !Roads.tabs(p) && p.count("name", "about", "phone", "links") >= 3) return Answer("edit", "Tap your picture, or ${q("Edit")} under it.", p.tap("edit", "edit photo", "edit profile photo", "change profile photo", "edit profile picture"), at = 4)
        if (waSettings(p)) {   // their name is the first row: its words are their own, so they are not said
            val end = p.words.indexOfFirst { it.key == "account" }
            val me = p.tap("profile photo", "profile picture") ?: p.words.take(maxOf(0, end)).firstOrNull { it.tap && it.key !in WA_TOP && it.key !in WA_SET }?.name
            return if (end < 0 && me == null) words("up", "Scroll up, then tap your name at the top.", 3) else Answer("me", "Tap your name, at the top.", me, at = 3)
        }
        return toSettings(p)
    }

    // ---- WhatsApp: in a chat ----
    private fun text(p: Page): Answer? {
        if (Roads.chat(p) && !Roads.ticked(p)) {
            if (p.last == "send" && !p.has("send")) return done("Done. Your message is in the chat. One tick: sent. Two ticks: it reached their phone.")
            if (p.has("send")) return Answer("send", "Write your message. When you finish, tap ${q(p.name("send")!!)}, the arrow.", p.name("send"), at = 4)
            return if (p.typed != null) words("type", "Type your message.", 3) else Answer("type", Roads.here(p, "Tap ${q("Message")}, then type your words.", "Tap ${q("Message")}, then type."), p.name("message"), at = 3)
        }
        return Roads.toChat(p, " to write to")
    }
    private fun panel(p: Page) = p.has("document") && p.count("location", "contact", "poll", "audio", "camera", "gallery", "event") >= 3
    private fun attach(p: Page): Answer = Answer("attach", Roads.here(p, "Tap the paperclip or the +, next to the box where you type.", "Tap the paperclip or the +."), p.name("attach"), at = 3)
    private fun document(p: Page): Answer? {
        Roads.allow(p, 4)?.let { return it }
        if (panel(p)) return tapOn("doc", p.name("document"), 4)
        if (p.said("pick") && !Roads.chat(p) && p.tap("send") != null) return tapOn("send", p.tap("send"), 6)
        if (Roads.chat(p)) return if (p.last == "send") done("Done. Your file is in the chat. A small tick beside it means it was sent.") else if (Roads.ticked(p)) Roads.toChat(p, "") else attach(p)
        Roads.toChat(p, " to send it to")?.let { return it }
        return if (p.said("doc")) p.tap("browse other docs\u2026", "browse other docs", "browse documents", "choose from files")?.takeIf { p.words.size <= 6 }?.let { tapOn("browse", it, 5) } ?: words("pick", "Tap the file you want. Not here? Tap the search at the top.", 5) else null
    }
    private fun location(p: Page): Answer? {
        val ask = p.find(rx("^allow .+ to access (?:this device.s|your) location"))
        if (ask != null) return tapOn("allow", p.tap("while using the app", "only this time", "allow"), 5, "It needs to know where you are.")
        if (p.said("place") && !Roads.chat(p) && !Roads.tabs(p)) gps(p, 5)?.let { return it }   // v0.173: never in a chat: "Turn on your location" and "OK" can be their messages
        if (panel(p)) return tapOn("place", p.name("location"), 4)
        p.tap("send your current location")?.let { return Answer("here", "Tap ${q(it)}. They will see it on a map.", it, at = 5) }
        if (p.last == "here") return done("Done. Your place is in the chat. They can tap it to see the way to you.")
        if (p.said("place") && !Roads.chat(p) && !Roads.tabs(p)) return p.tap("continue", "turn on", "ok")?.takeIf { p.words.size <= 8 }?.let { tapOn("on", it, 5) }
            ?: if (p.has("share live location", "nearby places")) words("wait", "One moment. Your phone is looking for your place.", 5) else null
        if (Roads.chat(p) && !Roads.ticked(p)) return attach(p)
        return Roads.toChat(p, " to send it to")
    }
    private fun forward(p: Page): Answer? {
        if (Roads.ticked(p) && !Roads.tabs(p)) return tapOn("fwd", p.tap("forward"), 4, "It is the arrow that points right.") ?: Answer("more", "Tap the three dots, then ${q("Forward")}.", p.tap("more options"), at = 4)
        if (p.find(Regex("^(?:forward|send) to")) != null || (p.said("fwd") && !Roads.chat(p) && p.has("frequently contacted", "recent chats", "my status"))) {
            p.tap("send")?.let { return tapOn("send", it, 6) }
            return words("who", "Tap each person or group you want. Then a green arrow comes up.", 5)
        }
        if (p.last == "send") return done("Done. Your message was sent on.")
        if (Roads.chat(p)) return words("hold", "Press and hold the message you want to send on.", 3, top = true)
        return Roads.toChat(p, " with the message")
    }
    private val PERSON = arrayOf("contact info", "media visibility", "encryption", "disappearing messages", "export chat", "clear chat", "chat lock", "add to favorites", "add to favourites", "add to list", "notifications", "custom notifications", "mute notifications", "advanced chat privacy", "starred messages", "chat theme")
    private fun block(p: Page): Answer? {
        val gone = "Done. This person cannot call you or write to you on WhatsApp any more."
        if (p.find(Regex("^unblock\\b")) != null) return done(if (p.said("sure")) gone else "This person is blocked already. Nothing to do.")
        if (p.find(Regex("^block\\b.*\\?$")) != null && p.tap("cancel") != null) return tapOn("sure", p.tap("block"), 5)
        if (p.last == "sure") return done(gone)
        if (!Roads.chat(p) && !Roads.tabs(p) && p.find(Regex("^group\\s*[\u00b7\u2022:]")) != null) return Answer("group", "This is a group. Go back and open the chat of the person.", p.back, at = 2)
        val b = p.words.firstOrNull { it.tap && Regex("^block\\b").containsMatchIn(it.key) && it.key != "blocked contacts" }
        if (b != null && !Roads.chat(p)) return Answer("block", "Tap ${q("Block")}, in red.", b.name, at = 4)
        if (!Roads.chat(p) && !Roads.tabs(p) && p.count(*PERSON) >= 3) return Answer("down4", "Scroll down to find ${q("Block")}. It is at the end.", look = "Block", at = 4)
        if (Roads.chat(p) && !Roads.ticked(p)) return Answer("title", Roads.here(p, "Tap the person\u2019s name at the top.", "Tap the name at the top."), p.name("tap here for contact info"), at = 3)
        return Roads.toChat(p, " to block")
    }
    private fun mute(p: Page): Answer? {
        val all = p.words.firstOrNull { it.key == "always" }
        if (all != null && p.has("8 hours")) return if (all.selected) tapOn("ok", p.tap("ok", "mute", "done"), 5) else tapOn("always", all.name, 4)
        if (p.last in listOf("ok", "always")) return done("Done. This chat makes no noise any more. Its messages still come.")
        if (Roads.ticked(p) && (Roads.tabs(p) || p.has("pin chat", "archive chat", "pin", "archive"))) {
            p.tap("mute notifications", "mute", "mute chat")?.let { return tapOn("mute", it, 3) }
            if (p.has("unmute notifications", "unmute", "unmute chat")) return done("This chat is quiet already. Nothing to do.")
            return Answer("more", "Tap the three dots, then ${q("Mute notifications")}.", p.tap("more options"), at = 3)
        }
        if (p.said("more") && p.tap("mute notifications", "mute") != null) return tapOn("mute", p.tap("mute notifications", "mute"), 3)
        if (Roads.tabs(p)) return if (Roads.tab(p).let { it != null && it != "chats" }) tapOn("chats", p.starts("chats")?.name, 2) else words("hold", "Press and hold the chat or group that makes noise.", 2)
        return if (Roads.chat(p)) Answer("back", "Tap the back arrow, to go to your list of chats.", p.back, at = 2) else null
    }
    private val GROUP_LINE = Regex("^group\\s*[\u00b7\u2022:]")
    private fun addMember(p: Page): Answer? {
        val sure = p.find(rx("^add .+\\?$"))
        if (sure != null && p.has("cancel")) return tapOn("sure", p.tap("add", "ok", "add member", "add members"), 6)
        if (p.said("add") && p.last in listOf("tick", "sure") && (p.find(GROUP_LINE) != null || p.has("group permissions", "view member changes", "add group description"))) return done("Done. The person is in your group now.")
        if (p.said("add") && !Roads.chat(p) && !Roads.tabs(p) && p.find(GROUP_LINE) == null && !p.has("group permissions", "view member changes")) {
            p.tap("done", "next", "confirm", "add", "ok")?.let { return tapOn("tick", it, 5, "It is the green tick.") }
            return words("who", "Tap each person you want to add. Then tap the green tick.", 5)
        }
        p.tap("add members", "add participants", "add member")?.takeIf { !Roads.tabs(p) }?.let { return tapOn("add", it, 4) }
        if (!Roads.chat(p) && !Roads.tabs(p) && (p.find(GROUP_LINE) != null || p.count("group permissions", "view member changes", "add group description", "encryption", "media visibility") >= 2)) {
            p.words.firstOrNull { it.key == "members" && it.tag == "tap" }?.let { return tapOn("tab", it.name, 4) }
            return Answer("down4", "Scroll to find ${q("Add members")}. If it is not here, only the admins can add people.", look = "Add members", at = 4)
        }
        if (Roads.chat(p) && !Roads.ticked(p)) return Answer("title", Roads.here(p, "Tap the group\u2019s name at the top.", "Tap the group\u2019s name at the top."), p.name("tap here for group info"), at = 3)
        if (Roads.tabs(p) && !Roads.ticked(p) && Roads.tab(p).let { it == null || it == "chats" }) return words("choose", "Tap the group.", 2)
        return Roads.toChat(p, "")
    }

    // ---- YouTube ----
    private fun ytHome(p: Page) = p.has("home") && p.count("shorts", "you", "library", "subscriptions", "create", "explore") >= 2
    private val PLAYER = arrayOf("minimize", "minimise", "play video", "pause video", "next video", "previous video", "enter fullscreen", "exit fullscreen", "action menu", "more info about this video")
    private fun player(p: Page) = p.count(*PLAYER) >= 1 && !(p.has("create") && p.starts("home") != null)
    private fun smaller(p: Page, at: Int) = p.tap("minimize", "minimise")?.let { Answer("small", "Tap the down arrow, to make the video small.", it, at = at) }
    private fun offer(p: Page, at: Int): Answer? = if (p.find(rx("\\bpremium\\b|\\bfree trial\\b")) != null) p.tap("no thanks", "skip trial", "not now", "skip", "dismiss", "close")?.let { Answer("offer", "This costs money and you do not need it. Tap ${q(it)}.", it, at = at) } else null
    private val NOTE_ASK = Regex("^allow .+ to send you notifications\\?$")
    private fun ytWatch(p: Page): Answer? {
        Roads.allow(p, 2)?.let { return it }
        offer(p, 2)?.let { return it }
        if (p.said("pick") && player(p)) return done("Done. Your video is playing. Turn the phone on its side to see it bigger.")
        p.typed?.let { b -> return if (b.key.startsWith("search")) words("type", "Type what you want to watch, then tap the search key on the keyboard.", 3) else words("enter", "Now tap the search key on the keyboard.", 3) }
        if (p.said("type", "enter") && !player(p)) return words("pick", "Tap the video you want. Scroll down to see more.", 4)
        if (player(p) && !ytHome(p)) return smaller(p, 2)
        return p.tap("search", "search youtube")?.let { Answer("search", "Tap the magnifying glass at the top.", it, at = 2) }
    }
    private fun ytData(p: Page): Answer? {
        Roads.allow(p, 2)?.let { return it }
        offer(p, 2)?.let { return it }
        turn(p, switchOf(p, "data-saving mode", "data saving mode", "data saver", "data saving"), true, 5, "Done. YouTube now uses less of your data. The picture is a little less sharp.", "YouTube saves your data already. Nothing to do.")?.let { return it }
        if (p.has("general") && p.count("notifications", "privacy", "downloads", "video quality preferences", "data saving", "switch account", "about") >= 2)
            return row(p, Row(4, "Data saving", "data saving")) ?: Answer("down4", "Scroll down to find ${q("Data saving")}.", look = "Data saving", at = 4)
        if (player(p) && !ytHome(p)) return smaller(p, 2)
        if (p.words.any { it.key == "you" && it.selected } || p.said("you") && p.tap("settings") != null) return tapOn("gear", p.tap("settings"), 3, "It is at the top.")
        return p.tap("you", "library")?.let { Answer("you", "Tap ${q(it)}, at the bottom.", it, at = 2) }
    }
    private val EDITOR = arrayOf("text", "effects", "filters", "stickers", "captions", "add sound", "timeline", "trim", "voiceover", "voice over")
    private val STOPPED = rx("\\b(?:failed|paused|waiting for|try again|retry|no internet|offline)\\b")
    // The server's own road for this (1.25, the owner's recordings of 23 Dec), now on the phone
    private fun ytUpload(p: Page): Answer? {
        Roads.allow(p, 3)?.let { return it }
        offer(p, 2)?.let { return it }
        if (p.find(rx("^(?:delete|discard) (?:your )?(?:edits?|changes|drafts?|video)\\b.*\\?$")) != null) return p.tap("cancel", "keep editing", "keep")?.let { Answer("keep", "Tap ${q(it)}, to keep your video.", it, at = 4) }
        val last = p.tap("upload short", "upload video", "upload")
        if (last != null && p.has("visibility", "select audience", "add details", "caption your short", "create a title")) return Answer("upload", "Give it a title if you want. Then tap ${q(last)}.", last, at = 6)
        if (p.last == "upload" && p.has("home", "analytics", "shorts") && p.find(STOPPED) == null) return done("Done. Your video is uploading. Keep your internet on until it finishes.")
        if (p.has("exit editor") || (p.has("add sound") && p.count(*EDITOR) >= 3)) return tapOn("next", p.tap("next"), 5) ?: words("load", "One moment. Your video is still loading.", 5)
        if (p.has("close") && p.has("upload from gallery", "select more media")) return tapOn("next", p.tap("next"), 5) ?: words("pick", "Tap the video you want. Not here? Tap the big + first.", 4)
        if (p.has("upload a video")) return tapOn("menu", p.tap("upload a video"), 3)
        if (p.has("close") && p.count("video", "short", "live", "post") >= 2) return words("load", "One moment. Your videos are still loading.", 4)
        if (p.said("pick") && p.tap("done", "add") != null && !ytHome(p)) return Answer("add", "Tap the video you want. Then tap ${q(p.tap("done", "add")!!)}.", p.tap("done", "add"), at = 4)
        if (p.has("collections", "albums") && p.said("create")) return words("pick", "Tap the video you want.", 4)
        if (player(p) && !p.has("create")) return smaller(p, 2)
        return tapOn("create", p.tap("create"), 2, "It is the + at the bottom.")
    }

    // ---- Chrome ----
    private val URL = arrayOf("search or type web address", "search or type url", "search google or type a url", "search google or type url", "search or type a url", "url and search bar", "search with google or enter address")
    private fun welcome(p: Page, at: Int): Answer? = (if (p.has("welcome to chrome", "accept & continue", "turn on sync?", "sign in to chrome", "make chrome your own", "enhanced ad privacy in chrome", "chrome notifications make things easier") || p.tap("use without an account") != null)
        p.tap("use without an account", "no thanks", "no, thanks", "accept & continue", "skip", "not now", "got it", "continue") else null)?.let { tapOn("hello", it, at) }
    private fun search(p: Page): Answer? {
        Roads.allow(p, 2)?.let { return it }
        welcome(p, 2)?.let { return it }
        p.typed?.let { b -> return if (b.key in URL || b.key == "text box") words("type", "Type your question, or tap the microphone and say it. Then tap the go key on the keyboard.", 3) else words("enter", "Now tap the go or search key on the keyboard.", 3) }
        if (p.said("type", "enter")) return done("Done. These are the answers. Tap one to read it. Lines marked ${q("Sponsored")} are adverts.")
        p.tap(*URL)?.let { return Answer("box", "Tap this box, then type your question.", it, at = 2) }
        return p.tap("new tab", "open the home page", "home", "home page")?.let { Answer("new", "Tap here, to start a new page.", it, at = 2) } ?: words("box", "Tap the long box at the top.", 2)
    }
    private fun chromeMenu(p: Page) = p.count("new tab", "new incognito tab", "history", "downloads", "bookmarks", "recent tabs", "settings", "desktop site", "find in page") >= 3
    private fun dots(p: Page): String? = p.tap("customize and control google chrome", "customise and control google chrome", "more options") ?: p.words.firstOrNull { it.tap && it.key.startsWith("customi") && it.key.contains("chrome") }?.name
    private fun savePage(p: Page): Answer? {
        Roads.allow(p, 4)?.let { return it }
        welcome(p, 2)?.let { return it }
        if (chromeMenu(p)) return p.tap("download this page", "download page", "download")?.let { Answer("save", "Tap the down arrow at the top of this menu. It saves the page.", it, at = 4) }
            ?: Answer("shut", "This page cannot be saved. Open the page you want to keep first.", null, at = 2)
        if (p.last == "save") return done("Done. The page is saved. To read it with no internet: open Chrome, tap the three dots, then ${q("Downloads")}.")
        if (p.typed != null) return words("open", "Open the page you want to keep.", 2)
        return dots(p)?.let { Answer("dots", "Open the page you want to keep. Then tap the three dots at the top.", it, at = 3) }
    }
    private fun history(p: Page): Answer? {
        welcome(p, 2)?.let { return it }
        val sure = p.tap("delete data", "clear data", "delete from device", "clear", "delete")
        if (sure != null && p.has("browsing history", "time range", "cookies and site data", "cached images and files", "last 15 minutes", "last hour", "all time")) return Answer("clear", "Choose how far back at the top. Then tap ${q(sure)}.", sure, at = 4)
        if (p.last == "clear") return if (p.tap("clear", "delete", "ok") != null && p.has("cancel")) tapOn("clear", p.tap("clear", "delete", "ok"), 4) else done("Done. The list of pages you opened is gone.")
        p.words.firstOrNull { it.tap && Regex("^(?:delete|clear) browsing data").containsMatchIn(it.key) }?.let { return tapOn("wipe", it.name, 3) }
        if (chromeMenu(p)) return tapOn("list", p.tap("history"), 3)
        return dots(p)?.let { Answer("dots", "Tap the three dots at the top.", it, at = 2) }
    }

    // ---- Google's other apps ----
    private val TO = arrayOf("to", "recipients")
    private fun email(p: Page): Answer? {
        Roads.allow(p, 4)?.let { return it }
        p.tap("got it", "take me to gmail", "skip", "not now")?.takeIf { !p.has("compose") }?.let { return tapOn("hello", it, 2) }
        val file = rx("\\b(?:attach\\w*|document|file|pdf|cv|photo|picture|certificate)\\b").containsMatchIn(p.goal)
        val form = p.has("subject", "compose email") || (p.has("send") && p.starts("attach file") != null) || (p.has("send") && p.has("attach files", "attach"))
        if (form) {
            val t = p.typed?.key ?: ""
            if (t in TO) p.mem["stage"] = "1" else if (t == "subject") p.mem["stage"] = "2" else if (t.startsWith("compose email")) p.mem["stage"] = "3"
            if (p.said("pick") || p.find(Regex("\\.(?:pdf|docx?|jpe?g|png|xlsx?)\\b")) != null) p.mem["file"] = "1"
            return when (p.mem["stage"]) {
                null -> Answer("to", "Tap ${q("To")}, then type the person\u2019s email address.", p.name(*TO), at = 3)
                "1" -> Answer("subject", "Type the email address. Then tap ${q("Subject")}.", p.name("subject"), at = 3)
                "2" -> Answer("body", "Type a few words about it. Then tap ${q("Compose email")}.", p.name("compose email"), at = 4)
                else -> if (file && p.mem["file"] == null) Answer("clip", "Write your message. Then tap the paperclip at the top.", p.tap("attach files", "attach file", "attach"), at = 5)
                    else Answer("send", "Read it once more. Then tap ${q("Send")}, the arrow at the top.", p.tap("send"), at = 6)
            }
        }
        if (p.last == "send") return done("Done. Your email is on its way.")
        if (p.said("clip")) {
            p.tap("files", "attach file", "file", "drive")?.takeIf { p.has("photos", "camera", "insert from drive", "attach file") }?.let { return tapOn("files", it, 5) }
            if (!p.has("compose")) return words("pick", "Tap the file you want to send.", 5)
        }
        return tapOn("new", p.tap("compose", "start chat or compose"), 2)
    }
    private fun scan(p: Page): Answer? {
        Roads.allow(p, 2)?.let { return it }
        if (p.has("rate now") && p.tap("not now") != null) return tapOn("later", p.tap("not now"), 2)
        if (p.find(rx("\\b(?:upload complete|uploads? complete|1 upload|file uploaded|uploading)\\b")) != null && p.said("save")) return done("Done. Your scan is saved in Drive as a PDF. You can send it on WhatsApp or by email from there.")
        val save = p.tap("upload", "save")
        if (save != null && (p.has("document title", "upload to drive", "save to drive") || p.has("folder") && p.tap("scan") == null)) return Answer("save", "Give it a name if you want. Then tap ${q(save)}.", save, at = 5)
        if (p.last == "save") return done("Done. Your scan is saved in Drive as a PDF. You can send it on WhatsApp or by email from there.")
        if (p.has("folder") && p.has("upload")) return tapOn("scan", p.tap("scan"), 2)
        p.tap("scan document")?.let { return tapOn("scan", it, 2) }
        p.tap("create new", "new", "create")?.takeIf { p.has("home", "files", "starred", "search in drive") }?.let { return tapOn("plus", it, 2) }
        if (p.said("scan")) {   // Google's scanner: often a page ScreenGuide cannot read
            p.tap("next", "done", "save")?.let { return Answer("next", "More pages? Tap the + first. When you finish, tap ${q(it)}.", it, at = 4) }
            return words("camera", "Hold the phone above the paper. It takes the picture by itself, or tap the white round button. Then tap Next or the blue tick.", 3)
        }
        return null
    }
    private val BACKED = rx("^(?:backup complete|backing up|backup is on|all (?:photos|items) backed up)\\b|\\bbacked up$")
    private fun backup(p: Page): Answer? {
        Roads.allow(p, 1)?.let { return it }
        val on = switchOf(p, "backup", "back up & sync", "backup is on", "backup is off", "back up", "use backup")
        turn(p, on, true, 4, "Done. Your photos are being saved to your Google account. Use Wi-Fi to save your data.", "Backup is on already. Your photos are safe if you lose this phone.")?.let { return it }
        if (!p.said("turnon") && p.find(BACKED) != null) return done("Backup is on already. Your photos are safe if you lose this phone.")
        if (p.said("turnon") && (p.last == "turnon" && p.tap("turn on backup") == null)) return p.tap("turn on", "back up", "confirm", "ok")?.let { tapOn("sure", it, 4) } ?: done("Done. Your photos are being saved to your Google account.")
        if (p.last == "sure") return done("Done. Your photos are being saved to your Google account.")
        p.tap("turn on backup", "turn on back up")?.let { return tapOn("turnon", it, 2) }
        if (p.has("notifications") && p.has("privacy", "preferences", "apps & devices") && p.tap("backup", "back up & sync") != null) return tapOn("row3", p.tap("backup", "back up & sync"), 3)
        p.tap("photos settings", "google photos settings")?.let { return tapOn("set", it, 2) }
        p.tap(ScreenWords.ACCOUNT.lowercase())?.let { return Answer("me", "Tap your round picture at the top.", it, at = 2) }
        return if (p.said("me")) words("menu", "In this menu, tap ${q("Turn on backup")}, or ${q("Photos settings")}.", 2) else null
    }
    private fun deletedPhoto(p: Page): Answer? {
        Roads.allow(p, 1)?.let { return it }
        val back = p.tap("restore")
        if (back != null) return Answer("restore", if (p.said("restore") && p.tap("delete") == null) "Tap ${q(back)} again, to be sure." else "Tap ${q(back)}.", back, at = 5)
        if (p.find(rx("^allow .+ to (?:restore|move|modify|change)")) != null) return tapOn("yes", p.tap("allow", "ok"), 5)
        if (p.last in listOf("restore", "yes")) return done("Done. The photo is back with your other photos.")
        if (p.said("bin") && p.tap("trash", "bin", "recently deleted") == null || (p.words.any { it.key in setOf("trash", "bin", "recently deleted") && !it.tap })) {
            if (p.find(rx("\\b(?:trash|bin) is empty\\b|^no items")) != null) return done("The bin is empty. Photos stay there for 60 days, then they are gone.")
            return words("hold", "Press and hold the photo you want back. Then ${q("Restore")} comes up.", 4)
        }
        p.tap("trash", "bin", "recently deleted")?.let { return tapOn("bin", it, 3, "Deleted photos stay here for up to 60 days.") }
        val tab = p.tap("collections", "library", "albums")
        if (p.said("shelf") && (tab == null || p.words.any { it.name == tab && it.selected } || p.words.none { it.selected })) return Answer("down3", "Scroll to find ${q("Bin")} or ${q("Trash")}.", look = "Trash", at = 3)
        return tab?.let { tapOn("shelf", it, 2) }
    }
    // v0.173 (the owner, 28 Dec: "Check the Google maps guide, if my location is off"). Three pages the guide did not know: the question to turn
    // Location on (it said "Tap the place you want in the list"), a way with no starting place ("The blue line is the way", with no line), and a
    // Maps too old to open, as GitHub's phone has. mem "gps": the phone's own Location switch, read by GuideService at every look.
    private val GPS_ASK = rx("^(?:to continue|for (?:a )?better experience|for best results)\\b.*\\blocation\\b|^(?:please )?(?:turn on|enable|switch on)\\b.{0,30}\\b(?:location|gps)\\b|" +
        "\\b(?:location|gps)(?: services?| access)? (?:is|are) (?:turned |switched )?(?:off|disabled)\\b|^to .{3,60}\\b(?:turn on|enable) (?:your |device )?(?:location|gps)\\b")
    private val GPS_ROWS = arrayOf("use location", "location", "gps", "location services", "use location service", "location service", "access to my location", "location information")
    private fun Page.gpsOff() = mem["gps"] == "off"
    private fun gps(p: Page, at: Int): Answer? {
        if (p.find(GPS_ASK) != null) p.tap("turn on", "ok", "yes", "enable", "open settings", "go to settings", "settings", "continue")
            ?.let { return Answer("gps", "Tap ${q(it)}. Location is off, and the phone needs it to know where you are.", it, at = at) }
        if (!p.said("gps", "dark")) return null
        val sw = switchOf(p, *GPS_ROWS) ?: return null   // the phone's own Location page, or its pull-down panel
        return if (sw.tag == "switch off" && p.mem["gps"] != "on") Answer("gps_on", "Tap ${q(sw.name)} to turn it on.", sw.name, at = at)
            else words("gps_back", "Location is on. Now go back, or swipe up to close this.", at)
    }
    private val OLD_MAPS = rx("^update google maps to continue|^this app is out of date")
    private val STORE_BUSY = rx("^\\d{1,3}% of|^(?:pending|downloading|installing|updating|verifying|waiting for)\\b")
    private fun oldMaps(p: Page): Answer? {
        if (p.find(OLD_MAPS) != null) return p.tap("update app", "update")?.let { Answer("old", "This Maps is too old to open. Tap ${q(it)}. It uses some of your data.", it, at = 1) }
        if (!p.said("old")) return null
        if (p.find(STORE_BUSY) != null) return words("wait", "One moment. The new Maps is downloading. This can take a few minutes.", 1)
        if (!p.has("uninstall", "about this app", "rate this app", "data safety", "ratings and reviews")) return null
        return p.tap("update")?.let { tapOn("renew", it, 1) } ?: p.tap("open")?.let { tapOn("reopen", it, 1) }
    }
    private val NO_START = rx("^choose (?:a |your )?start(?:ing)?(?: location| point| place)?\\b")
    private val A_WAY = rx("\\b\\d+ ?(?:min|mins|minutes?|hr|hrs|hours?|h|km|m)\\b|^steps\\b")
    private fun place(p: Page): Answer? {
        val ask = p.find(rx("^allow .+ to access (?:this device.s|your) location"))
        if (ask != null) return tapOn("allow", p.tap("while using the app", "only this time", "allow"), 2, "It needs to know where you are.")
        Roads.allow(p, 2)?.let { return it }
        gps(p, if (p.said("way")) 4 else 2)?.let { return it }
        oldMaps(p)?.let { return it }
        if (p.said("way")) p.find(NO_START)?.let { w ->
            p.tap("your location")?.let { return tapOn("here", it, 4, "Then the way starts where you are.") }
            return if (w.tap && !w.typing) tapOn("start", w.name, 4, "Maps does not know where you are.") else words("from", "Type where you are now, such as a market or a school. Then tap it in the list.", 4)
        }
        p.typed?.let { b -> return if (b.key.startsWith("search") || b.key == "text box") words("type", "Type the name of the place, such as a clinic or a school. Then tap the search key.", 3)
            else words("enter", "Tap the place in the list, or the search key on the keyboard.", if (p.said("start", "from")) 4 else 3) }
        val dir = p.tap("directions") ?: p.words.firstOrNull { it.tap && it.key.startsWith("directions") }?.name   // the place's own page has Start too
        if (dir == null && p.said("way") && p.tap("start") != null) return done("Done. This is the way. Tap ${q("Start")} and the phone tells you where to turn. Choose the walking person if you are on foot.")
        if (dir == null && p.said("way")) p.tap("preview")?.let { return done("Done. This is the way from the place you chose. Tap ${q(it)} to see each turn. Choose the walking person if you are on foot.") }
        if (dir == null && p.said("way") && p.has("your location", "drive", "driving", "walk", "walking", "two-wheeler")) {
            if (p.gpsOff() && p.find(A_WAY) == null) return words("dark", "Maps cannot see where you are, because Location is off. Swipe down from the very top of the screen and tap ${q("Location")}.", 4)
            return done("Done. The blue line is the way. Tap the walking person if you are on foot.")
        }
        if (dir != null) return Answer("way", "Tap ${q("Directions")}.", dir, at = 4)
        if (p.said("type", "enter")) return words("pick", "Tap the place you want in the list.", 3)
        p.tap("skip", "not now", "got it")?.let { return tapOn("hello", it, 2) }
        return p.tap("search here")?.let { tapOn("box", it, 2) }
    }

    // ---- calls, messages, clock ----
    private val CLOCK_TABS = arrayOf("alarm", "alarms", "world clock", "clock", "stopwatch", "timer", "bedtime")
    private fun alarm(p: Page): Answer? {
        val ok = p.tap("ok", "save", "done")
        val dial = p.has("am", "pm", "a.m.", "p.m.", "cancel") || p.find(rx("^(?:select time|select hour|set time|\\d{1,2} o'clock)")) != null
        if (ok != null && dial) return Answer("ok", "Choose the hour, then the minutes. Then tap ${q(ok)}.", ok, at = 4)
        if (p.last == "ok") return done("Done. Your alarm is set. It rings even when the phone is quiet, if the phone is on.")
        val tab = p.words.firstOrNull { it.key in setOf("alarm", "alarms") }
        if (tab != null && tab.tap && !tab.selected && p.count(*CLOCK_TABS) >= 3 && p.tap("add alarm") == null) return tapOn("tab", tab.name, 2)
        return p.tap("add alarm", "add new alarm", "new alarm", "add", "create alarm")?.let { Answer("add", "Tap the + to add an alarm.", it, at = 3) }
    }
    private val NUMBER = Regex("^[+(]?\\d[\\d ()+-]{5,}$")
    private fun sms(p: Page): Answer? {
        Roads.allow(p, 2)?.let { return it }
        if (p.find(Regex("^simple, smart messaging|^spam protection")) != null) p.tap("next", "skip", "continue", "ok")?.let { return tapOn("hello", it, 2) }
        val send = p.words.firstOrNull { it.tap && Regex("^send(?: sms| message| mms| encrypted message| end-to-end encrypted message)?$").matches(it.key) }
        val box = p.words.firstOrNull { it.key in setOf("text", "text message", "sms message", "message", "send message", "rcs message", "type message", "enter message", "type an sms message") || Regex("^text message\\b").containsMatchIn(it.key) }
        if (p.last == "send" && send == null && (box != null || p.typed != null)) return done("Done. Your SMS is sent. It uses your airtime, or your SMS bundle.")
        if (box != null || (p.said("write") && send != null)) return if (box?.typing == true && send == null) words("write", "Type your message.", 4)
            else if (send != null && (p.said("write") || box?.typing == true)) Answer("send", "Write your message. When you finish, tap the arrow to send it.", send.name, at = 5)
            else Answer("write", "Tap ${q(box!!.name)}, then write.", box.name, at = 4)
        val to = p.words.firstOrNull { it.key in setOf("to", "type names, phone numbers, or emails", "type a name, phone number, or email", "recipient", "recipients", "type name, phone number, or email") || it.typing }
        if (to != null) { p.find(Regex("^send to\\b"))?.takeIf { it.tap }?.let { return Answer("sendto", "Tap the number in the list.", it.name, at = 3) }
            return words("who", "Type the number or the name. Then tap the person in the list, or the tick on the keyboard.", 3) }
        return p.tap("start chat", "start new conversation", "new message", "new conversation", "compose", "compose new message", "create message", "new chat")?.let { Answer("new", "Tap ${q(it)}, to start a new SMS.", it, at = 2) }
    }
    private val BLOCK_IT = arrayOf("block/report spam", "block & report spam", "block number", "block", "block caller", "block contact", "add to blocklist", "add to blacklist", "add to block list", "add to blocked list")
    private fun blockCaller(p: Page): Answer? {
        val say = "Done. This number cannot call you any more."
        if (p.find(Regex("^block .*\\?$")) != null || (p.said("block") && p.tap("cancel") != null && p.tap("block", "ok") != null)) return tapOn("sure", p.tap("block", "ok", "block number"), 4)
        if (p.last == "sure" || p.has("unblock", "unblock number")) return done(say)
        p.tap(*BLOCK_IT)?.let { return tapOn("block", it, 3) }
        if (p.last == "block") return done(say)
        val recents = p.starts("recents") ?: p.starts("recent") ?: p.starts("call history") ?: p.starts("call log")
        if (recents != null && recents.tap && !recents.selected && !p.said("hold")) return tapOn("recents", recents.name, 2)
        if (p.said("hold") && p.tap("more options", "details", "more") != null && !p.has("keypad", "recents", "home")) return Answer("more", "Tap the three dots, then the word ${q("Block")}.", p.tap("more options", "more", "details"), at = 3)
        return if (p.words.size >= 3) words("hold", "Press and hold the number you want to stop.", 2) else null
    }

    // ---- the Play Store ----
    private fun noAuto(p: Page): Answer? {
        val no = p.words.firstOrNull { it.key.replace('\u2019', '\'').startsWith("don't auto-update apps") || it.key.replace('\u2019', '\'') == "don't auto-update" }
        if (no != null) return if (no.selected) tapOn("ok", p.tap("ok", "done", "save"), 6) ?: done("Done. Apps wait for you now. Update them yourself when you have Wi-Fi.") else Answer("no", "Tap ${q(no.name)}.", no.name, at = 5)
        if (p.last in listOf("ok", "no")) return done("Done. Apps wait for you now. Update them yourself when you have Wi-Fi.")
        p.tap("auto-update apps", "auto update apps")?.let { return tapOn("auto", it, 5) }
        p.tap("network preferences", "network preference")?.takeIf { p.last != "net" }?.let { return tapOn("net", it, 4) }
        if (p.said("net") && p.has("network preferences")) return Answer("down5", "Scroll down to find ${q("Auto-update apps")}.", look = "Auto-update apps", at = 5)
        if (p.has("manage apps & device", "manage apps and device") && p.tap("settings") != null) return tapOn("set", p.tap("settings"), 3)
        p.tap(ScreenWords.ACCOUNT.lowercase())?.let { return Answer("me", "Tap your round picture at the top.", it, at = 2) }
        if (p.said("me") && p.has("manage apps & device")) return Answer("down3", "Scroll down to find ${q("Settings")}.", look = "Settings", at = 3)
        return p.back?.let { Answer("back", "Tap the back arrow, to go to the first page of the Play Store.", it, at = 2) }
    }

    // ---- Facebook ----
    private fun fbHome(p: Page) = p.find(Regex("^what.s on your mind\\?")) != null || p.count("marketplace", "friends", "notifications", "menu", "home", "reels", "messenger", "messaging") >= 3
    private fun fbTab(p: Page, w: String) = p.words.firstOrNull { it.tap && (it.key == w || it.key.startsWith("$w, tab")) }?.name
    private fun fbPhoto(p: Page): Answer? {
        Roads.allow(p, 3)?.let { return it }
        val post = p.tap("post", "share", "publish")
        val form = p.has("create post", "new post") || p.find(rx("^(?:say something about|what.s on your mind\\?).*")) != null && post != null
        if (post != null && form && !p.has("marketplace")) return if (p.said("pick")) Answer("post", "Write something if you want. Then tap ${q(post)}.", post, at = 5) else tapOn("photo", p.tap("photo/video", "photos/videos", "photo", "photos", "add photos/video"), 2)
        if (p.last == "post") return done("Done. Your photo is going to Facebook. Your friends will see it.")
        if (p.said("photo") && !fbHome(p)) return p.tap("next", "done")?.let { tapOn("next", it, 4) } ?: words("pick", "Tap the photo you want. Then tap Next, at the top.", 3)
        if (fbHome(p)) return tapOn("photo", p.tap("photo", "photo/video", "create a photo post", "photos"), 2) ?: p.find(Regex("^what.s on your mind\\?"))?.takeIf { it.tap }?.let { Answer("mind", "Tap ${q("What\u2019s on your mind?")}.", it.name, at = 2) }
            ?: fbTab(p, "home")?.let { Answer("home", "Tap the little house, for the first page.", it, at = 2) }
        return null
    }
    private fun fbPicture(p: Page): Answer? {
        Roads.allow(p, 4)?.let { return it }
        if (p.said("pick") && p.tap("save", "set", "done", "set as profile picture") != null && !fbHome(p)) return tapOn("save", p.tap("save", "set as profile picture", "set", "done"), 6)
        if (p.last == "save") return done("Done. This is your new profile picture. Your friends can see it.")
        p.tap("choose profile picture", "upload photo", "select profile picture", "upload a photo", "select profile picture or video", "choose from gallery")?.let { return tapOn("choose", it, 4) }
        if (p.said("choose")) return words("pick", "Tap the photo you want.", 5)
        p.tap("edit profile picture", "profile picture actions", "update profile picture")?.let { return Answer("edit", "Tap the little camera on your picture.", it, at = 3) }
        p.tap("edit profile")?.takeIf { p.has("add to story", "edit cover photo") }?.let { return tapOn("edit", it, 3) }
        p.tap("go to profile", "your profile", "view your profile", "see your profile")?.let { return Answer("me", "Tap your name or your round picture.", it, at = 2) }
        return if (fbHome(p)) (fbTab(p, "menu")?.takeIf { p.last != "menu" }?.let { Answer("menu", "Tap the three lines.", it, at = 2) } ?: words("me", "Tap your name at the top.", 2)) else null
    }

    // ---- the list. pages: Settings pages Android can open by itself, whatever the phone's maker calls them ----
    private const val S = "android.settings."
    private const val ONE_APP = "${S}MANAGE_ALL_APPLICATIONS_SETTINGS"; private const val APP_LIST = "${S}APPLICATION_SETTINGS"
    val all: List<Road> = listOf(
        Road("wa_text", Roads.WHATSAPP, "Send a WhatsApp message", "To one person or a group", "Send a message on WhatsApp", listOf("Open WhatsApp", "Tap the chat you want", "Tap Message", "Type, then tap Send"), ::text),
        Road("wa_doc", Roads.WHATSAPP, "Send a document", "A CV or a PDF, on WhatsApp", "Send a document on WhatsApp", listOf("Open WhatsApp", "Tap the chat you want", "Tap the paperclip or the +", "Tap Document", "Tap the file", "Tap Send"), ::document),
        Road("wa_location", Roads.WHATSAPP, "Send your location", "Show someone where you are", "Send my location on WhatsApp", listOf("Open WhatsApp", "Tap the chat you want", "Tap the paperclip or the +", "Tap Location", "Tap Send your current location"), ::location),
        Road("wa_forward", Roads.WHATSAPP, "Send a message on to others", "Forward it on WhatsApp", "Forward a message on WhatsApp", listOf("Open WhatsApp", "Tap the chat", "Hold the message", "Tap the arrow", "Tap the people", "Tap Send"), ::forward),
        Road("wa_add", Roads.WHATSAPP, "Add someone to a group", "On WhatsApp", "Add someone to a WhatsApp group", listOf("Open WhatsApp", "Tap the group", "Tap its name at the top", "Tap Add members", "Tap the person", "Tap the green tick"), ::addMember),
        Road("wa_picture", Roads.WHATSAPP, "Change your WhatsApp picture", "The one people see", "Change my WhatsApp profile picture", listOf("Open WhatsApp", "Tap the three dots, then Settings", "Tap your name", "Tap Edit", "Tap Gallery", "Tap the photo", "Tap Done"), ::waPicture),
        Road("wa_block", Roads.WHATSAPP, "Block someone on WhatsApp", "They cannot write or call", "Block someone on WhatsApp", listOf("Open WhatsApp", "Tap their chat", "Tap the name at the top", "Scroll down, tap Block", "Tap Block again"), ::block),
        Road("wa_mute", Roads.WHATSAPP, "Make a noisy group quiet", "Its messages still come", "Mute a noisy WhatsApp group", listOf("Open WhatsApp", "Hold the group", "Tap the bell with a line", "Tap Always", "Tap OK"), ::mute),
        Road("wa_groups", Roads.WHATSAPP, "Stop strangers adding you", "To WhatsApp groups", "Stop strangers from adding me to WhatsApp groups", listOf("Open WhatsApp", "Tap the three dots", "Tap Settings", "Tap Privacy", "Tap Groups", "Tap My contacts"), ::whoAdds),
        Road("wa_seen", Roads.WHATSAPP, "Hide when you were online", "Last seen, on WhatsApp", "Hide my last seen on WhatsApp", listOf("Open WhatsApp", "Tap the three dots", "Tap Settings", "Tap Privacy", "Tap Last seen and online", "Tap Nobody"), ::lastSeen),
        Road("wa_ticks", Roads.WHATSAPP, "Turn off the blue ticks", "Read in private", "Turn off the blue ticks on WhatsApp", listOf("Open WhatsApp", "Tap the three dots", "Tap Settings", "Tap Privacy", "Turn off Read receipts"), ::ticks),
        Road("wa_linked", Roads.WHATSAPP, "Who else reads your chats?", "Check who is linked", "Check if someone else is using my WhatsApp", listOf("Open WhatsApp", "Tap the three dots", "Tap Linked devices"), ::linked),
        Road("wa_data", Roads.WHATSAPP, "Make WhatsApp use less data", "Photos wait for your tap", "Make WhatsApp use less data", listOf("Open WhatsApp", "Tap the three dots", "Tap Settings", "Tap Storage and data", "Tap When using mobile data", "Take the ticks away, tap OK"), ::waData),
        Road("wa_backup", Roads.WHATSAPP, "Save your WhatsApp chats", "So a new phone has them", "Back up my WhatsApp chats", listOf("Open WhatsApp", "Tap the three dots", "Tap Settings", "Tap Chats", "Tap Chat backup", "Tap Back up"), ::waBackup),
        Road("wa_big", Roads.WHATSAPP, "Bigger words on WhatsApp", "Easier to read", "Make the words on WhatsApp bigger", listOf("Open WhatsApp", "Tap the three dots", "Tap Settings", "Tap Chats", "Tap Font size", "Tap Large"), ::waBig),

        Road("data_apps", Roads.SETTINGS, "Which app eats your data?", "See the list", "See which app is using up my data", listOf("Open Settings", "Tap Data usage", "Look at the list"), ::dataApps, listOf("${S}DATA_USAGE_SETTINGS")),
        Road("app_data", Roads.SETTINGS, "Stop an app eating your data", "When you do not use it", "Stop an app from using my data in the background", listOf("Open the list of apps", "Tap the app", "Tap Mobile data", "Turn off Background data"), ::appData, listOf(ONE_APP, APP_LIST)),
        Road("play_auto", Roads.PLAY, "Stop apps updating alone", "Saves your data", "Stop apps from updating by themselves", listOf("Open the Play Store", "Tap your picture", "Tap Settings", "Tap Network preferences", "Tap Auto-update apps", "Tap Don\u2019t auto-update"), ::noAuto),
        Road("yt_data", YOUTUBE, "Make YouTube use less data", "Your bundle lasts longer", "Make YouTube use less data", listOf("Open YouTube", "Tap You", "Tap Settings", "Tap Data saving", "Turn it on"), ::ytData),

        Road("web_search", CHROME, "Search on Google", "Ask it anything", "Search on Google", listOf("Open Chrome", "Tap the box at the top", "Type your question", "Tap an answer"), ::search),
        Road("web_save", CHROME, "Read a page with no internet", "Save it first", "Save a web page to read without internet", listOf("Open Chrome", "Open the page", "Tap the three dots", "Tap the down arrow"), ::savePage),
        Road("web_history", CHROME, "Delete what you looked at", "In Chrome", "Delete my browsing history in Chrome", listOf("Open Chrome", "Tap the three dots", "Tap Delete browsing data", "Tap Delete data"), ::history),
        Road("maps_place", MAPS, "Find a place and the way", "A clinic, a school, a shop", "Find a place on Google Maps", listOf("Open Maps", "Tap Search here", "Type the place", "Tap Directions"), ::place),
        Road("yt_watch", YOUTUBE, "Find a video on YouTube", "Lessons, music, farming", "Find a video on YouTube", listOf("Open YouTube", "Tap the magnifying glass", "Type what you want", "Tap a video"), ::ytWatch),
        Road("yt_upload", YOUTUBE, "Put your video on YouTube", "From your phone", "Upload a video on YouTube", listOf("Open YouTube", "Tap Create, the +", "Wait for your videos", "Tap your video", "Tap Next", "Tap Upload"), ::ytUpload),

        Road("email", GMAIL, "Send an email", "With Gmail", "Send an email", listOf("Open Gmail", "Tap Compose", "Type the address", "Type the subject", "Write your message", "Tap Send"), ::email),
        Road("email_file", GMAIL, "Email a document", "A CV or a certificate", "Send a document as an attachment by email", listOf("Open Gmail", "Tap Compose", "Type the address", "Type the subject", "Tap the paperclip", "Tap Send"), ::email),
        Road("scan", DRIVE, "Scan a document", "Paper becomes a PDF", "Scan a document with Drive", listOf("Open Drive", "Tap Scan", "Take the picture", "Tap Next", "Tap Upload"), ::scan),
        Road("sms", MESSAGES, "Send an SMS", "Works without internet", "Send an SMS", listOf("Open Messages", "Tap Start chat", "Type the number", "Write your message", "Tap Send"), ::sms),
        Road("alarm", CLOCK, "Set an alarm", "Wake up on time", "Set an alarm", listOf("Open Clock", "Tap Alarm", "Tap the +", "Choose the time, tap OK"), ::alarm, listOf("android.intent.action.SHOW_ALARMS")),

        Road("photos_backup", PHOTOS, "Keep your photos safe", "If you lose the phone", "Turn on backup in the Photos app", listOf("Open Photos", "Tap your picture", "Tap Backup", "Turn it on"), ::backup),
        Road("photo_back", PHOTOS, "Get a deleted photo back", "Up to 60 days later", "Get back a photo I deleted", listOf("Open Photos", "Tap Collections", "Tap Bin", "Hold the photo", "Tap Restore"), ::deletedPhoto),
        Road("fb_photo", FACEBOOK, "Put a photo on Facebook", "For your friends to see", "Post a photo on Facebook", listOf("Open Facebook", "Tap Photo", "Tap your photo", "Tap Next", "Tap Post"), ::fbPhoto),
        Road("fb_picture", FACEBOOK, "Change your Facebook picture", "Your profile picture", "Change my Facebook profile picture", listOf("Open Facebook", "Go to your profile", "Tap the camera on your picture", "Tap Choose profile picture", "Tap the photo", "Tap Save"), ::fbPicture),

        Road("block_call", PHONE, "Block a number", "It cannot call you again", "Block a number that keeps calling me", listOf("Open Phone", "Hold the number", "Tap Block", "Tap Block again"), ::blockCaller),
        Road("app_perm", Roads.SETTINGS, "Stop an app watching you", "Camera, microphone, contacts", "Stop an app from using my camera or microphone", listOf("Open the list of apps", "Tap the app", "Tap Permissions", "Tap Camera or Microphone", "Tap Don\u2019t allow"), ::permission, listOf(ONE_APP, APP_LIST)),
        Road("app_quiet", Roads.SETTINGS, "Stop an app disturbing you", "No more notifications from it", "Stop an app from sending notifications", listOf("Open the list of apps", "Tap the app", "Tap Notifications", "Turn them off"), ::appQuiet, listOf(ONE_APP, APP_LIST)),
        Road("quiet", Roads.SETTINGS, "Make the phone quiet", "At night, in church, in class", "Turn on Do Not Disturb", listOf("Open Settings", "Turn on Do Not Disturb"), ::quiet, listOf("${S}ZEN_MODE_SETTINGS")),

        Road("dark", Roads.SETTINGS, "Make the screen dark", "Softer on your eyes at night", "Turn on the dark theme", listOf("Open Display settings", "Turn on Dark theme"), ::dark, listOf("${S}DISPLAY_SETTINGS")),
        Road("timeout", Roads.SETTINGS, "Screen goes off too fast?", "Make it stay on longer", "Make my screen stay on longer", listOf("Open Display settings", "Tap Screen timeout", "Tap 2 minutes"), ::timeout, listOf("${S}DISPLAY_SETTINGS")),
        Road("wallpaper", Roads.SETTINGS, "Change your wallpaper", "The picture behind your apps", "Change my wallpaper", listOf("Open Settings", "Tap Wallpaper", "Tap a picture", "Tap Apply", "Choose where"), ::wallpaper, listOf("${S}WALLPAPER_SETTINGS")),
        Road("ringtone", Roads.SETTINGS, "Change your ringtone", "The sound of a call", "Change my ringtone", listOf("Open Sound settings", "Tap Phone ringtone", "Tap a sound", "Tap OK"), ::ringtone, listOf("${S}SOUND_SETTINGS")),

        Road("uninstall", Roads.SETTINGS, "Remove an app", "And get its space back", "Uninstall an app", listOf("Open the list of apps", "Tap the app", "Tap Uninstall", "Tap OK"), ::uninstall, listOf(ONE_APP, APP_LIST)),
        Road("stop_app", Roads.SETTINGS, "An app is stuck?", "Stop it, then open it again", "Stop an app that is stuck", listOf("Open the list of apps", "Tap the app", "Tap Force stop", "Tap OK"), ::stopApp, listOf(ONE_APP, APP_LIST)),
        Road("battery_apps", Roads.SETTINGS, "What finishes your battery?", "See which apps use it", "See what is using my battery", listOf("Open Battery", "Tap Battery usage", "Look at the list"), ::batteryApps, listOf("android.intent.action.POWER_USAGE_SUMMARY")),
        Road("bt_speaker", Roads.SETTINGS, "Connect a Bluetooth speaker", "Or earphones", "Connect my Bluetooth speaker", listOf("Open Bluetooth", "Turn it on", "Tap Pair new device", "Tap its name"), ::speaker, listOf("${S}BLUETOOTH_SETTINGS")),
        Road("time", Roads.SETTINGS, "Fix the wrong time", "Date and time", "Fix the wrong time on my phone", listOf("Open Date & time", "Turn on Set time automatically"), ::time, listOf("${S}DATE_SETTINGS")),
        Road("phone_update", Roads.SETTINGS, "Update your phone", "Newer and safer software", "Update the software on my phone", listOf("Open Settings", "Tap System update", "Tap Check for update", "Tap Download"), ::phoneUpdate, listOf("${S}SYSTEM_UPDATE_SETTINGS")),
        Road("model", Roads.SETTINGS, "What phone do you have?", "Its name and model", "Find the model of my phone", listOf("Open About phone", "Look at Model"), ::model, listOf("${S}DEVICE_INFO_SETTINGS")))

    const val YOUTUBE = "youtube"; const val CHROME = "chrome"; const val GMAIL = "gmail"; const val DRIVE = "drive"; const val PHOTOS = "photos"; const val MAPS = "maps"
    const val MESSAGES = "messages"; const val PHONE = "phone"; const val CLOCK = "clock"; const val FACEBOOK = "facebook"
    fun byId(id: String?): Road? = if (id == null) null else all.firstOrNull { it.id == id }
    fun guides(): List<Guide> = Roads.asGuides(all)

    // ---- which of these do their words ask for? Strict, as in Roads.pick: a question that is only near one goes to the helper. ----
    private class Ask(val id: String, yes: String, no: String = "^$") { val yes = rx(yes); val no = rx(no) }
    private const val HARD = "\\b(?:why|without(?! (?:the )?internet)|recover|restore|someone else.?s|computer|laptop|iphone|telegram|instagram|messenger|tik ?tok|snapchat)\\b"
    private val WA = listOf(
        Ask("wa_groups", "\\b(?:stop|prevent|block|keep)\\b.{0,40}\\badd(?:ing)? me\\b.{0,30}\\bgroups?\\b|\\bwho can add me\\b"),
        Ask("wa_linked", "\\blinked devices\\b|\\b(?:someone|somebody|anyone|anybody|who)\\b.{0,30}\\b(?:using|reading|spying|sees?|logged)\\b.{0,30}\\bmy (?:whats ?app|chats|messages)\\b"),
        Ask("wa_block", "\\bblock\\b.{0,40}\\b(?:someone|somebody|persons?|people|numbers?|contacts?|him|her|them|friend)\\b", "\\b(?:unblock|blocked me|groups?|has blocked|know if|messages from groups)\\b"),
        Ask("wa_doc", "\\b(?:send|share|attach)\\b.{0,40}\\b(?:documents?|pdfs?|files?|cv|letter|certificates?)\\b", "\\b(?:sent (?:to )?me|scan|photo|from drive|email|e-mail)\\b"),
        Ask("wa_location", "\\b(?:send|share)\\b.{0,30}\\b(?:location|where i am)\\b", "\\b(?:live|stop|fake)\\b"),
        Ask("wa_forward", "\\bforward\\b.{0,30}\\b(?:messages?|texts?)\\b", "\\b(?:hide|label|forwarded|stop)\\b"),
        Ask("wa_add", "\\badd\\b.{0,40}\\b(?:to|in|into)\\b.{0,20}\\bgroup\\b", "\\badd(?:ing)? me\\b|\\b(?:stop|link|admin|community|music|photo|picture|description)\\b"),
        Ask("wa_picture", "\\b(?:change|update|put|set|add)\\b.{0,30}\\b(?:profile|display) (?:picture|photo|pic|image)\\b|\\b(?:change|update|set)\\b.{0,20}\\bdp\\b", "\\b(?:groups?|remove|hide|who|his|her)\\b"),
        Ask("wa_mute", "\\b(?:mute|silence)\\b.{0,40}\\b(?:groups?|chats?|person|people|someone|friend)\\b", "\\b(?:unmute|status|calls?|video)\\b"),
        Ask("wa_seen", "\\b(?:hide|turn off|remove|stop)\\b.{0,40}\\b(?:last seen|online)\\b", "\\b(?:his|her|their|see)\\b"),
        Ask("wa_ticks", "\\b(?:turn off|hide|remove|disable|stop|switch off)\\b.{0,30}\\b(?:blue ticks?|read receipts?)\\b"),
        Ask("wa_data", "\\b(?:less|save|reduce)\\b.{0,30}\\bdata\\b|\\bstop\\b.{0,30}\\bdownload(?:ing|s)?\\b.{0,30}\\b(?:photos?|pictures?|videos?|automatically|by itself)\\b"),
        Ask("wa_backup", "\\bback(?:ing)?[ -]?up\\b", "\\b(?:delete|stop|turn off|old|from)\\b"),
        Ask("wa_big", "\\b(?:bigger|larger|increase|enlarge)\\b.{0,40}\\b(?:words?|text|fonts?|letters?|writing)\\b|\\b(?:words?|text|fonts?|letters?|writing)\\b.{0,40}\\b(?:bigger|larger)\\b"),
        Ask("wa_text", "\\b(?:send|write|type)\\b (?:a |an |my first |a new |new )?(?:whats ?app |text )?(?:messages?|text)\\b", "\\b(?:voice|delete|photo|picture|video|schedule[d]?|forward|everyone|many|broadcast|disappearing|anonymous|who|myself|bold|sent)\\b"))
    private val REST = listOf(
        Ask("data_apps", "\\b(?:which|see|show me|check)\\b.{0,30}\\bapps?\\b.{0,30}\\b(?:using|uses?|eating|eats|finishing|finish(?:es)?)\\b.{0,20}\\b(?:data|bundles?|mbs?)\\b", "\\b(?:stop|storage|battery)\\b"),
        Ask("app_data", "\\bstop\\b.{0,30}\\bapps?\\b.{0,20}\\b(?:using|eating|finishing)\\b.{0,20}\\b(?:data|bundles?)\\b"),
        Ask("play_auto", "\\bstop\\b.{0,20}\\bapps?\\b.{0,20}\\bupdat(?:ing|es?)\\b|\\b(?:turn off|stop|disable)\\b.{0,15}\\bauto(?:matic)?[- ]?updates?\\b", "\\b(?:phone|system|android|software)\\b"),
        Ask("yt_data", "\\byou ?tube\\b.{0,30}\\b(?:less|save|saving|reduce)\\b.{0,20}\\b(?:data|bundles?)\\b|\\b(?:less|save|reduce)\\b.{0,20}\\bdata\\b.{0,20}\\byou ?tube\\b"),
        Ask("yt_upload", "\\b(?:upload|post|put)\\b.{0,40}\\b(?:on|to|in)\\b.{0,12}\\byou ?tube\\b", "\\b(?:comment|playlist|live|thumbnail|picture|photo|schedule)\\b"),
        Ask("yt_watch", "\\b(?:find|search|watch|look for)\\b.{0,40}\\b(?:on|in)\\b.{0,8}\\byou ?tube\\b|\\bsearch\\b.{0,10}\\byou ?tube\\b", "\\b(?:offline|download|history|save|later|kids|upload|subscri\\w+)\\b"),
        Ask("web_history", "\\b(?:delete|clear|erase|remove)\\b.{0,30}\\b(?:browsing |search |chrome |google |internet )history\\b", "\\b(?:you ?tube|one|only|account)\\b"),
        Ask("web_save", "\\b(?:save|download|keep)\\b.{0,20}\\b(?:web ?pages?|websites?|this page)\\b", "\\b(?:bookmark|screenshot|pdf)\\b"),
        Ask("web_search", "^(?:(?:please|how (?:do|can|to)(?: i)?|i want to|show me how to|help me)\\s+)*(?:search|look (?:something|things?) up)(?: for)?(?: something| things?)? (?:on|in|with|using) (?:google|chrome|the internet)[?.! ]*$"),
        Ask("maps_place", "\\b(?:find|show|get|search)\\b.{0,50}\\b(?:google )?maps?\\b|\\bdirections? to\\b", "\\b(?:offline|download|home address|my business|timeline|history|share|send|lost|phone|account)\\b"),
        Ask("email_file", "\\b(?:send|attach)\\b.{0,40}\\b(?:documents?|pdfs?|files?|cv|letter|certificates?|attachment)\\b.{0,40}\\b(?:e-?mail|gmail)\\b|\\be-?mail\\b.{0,12}\\b(?:my |a )(?:cv|documents?|pdf|file|certificates?)\\b", "\\b(?:scan|sent (?:to )?me|download|open)\\b"),
        Ask("email", "\\b(?:send|write|compose)\\b (?:an? |a new )?e-?mails?\\b", "\\b(?:schedule|undo|attach\\w*|sent|everyone|many)\\b"),
        Ask("scan", "\\bscan\\b.{0,30}\\b(?:documents?|papers?|certificates?|letters?|forms?|receipts?)\\b", "\\b(?:qr|code|whats ?app|virus|print|e-?mail|send)\\b"),
        Ask("sms", "\\b(?:send|write)\\b (?:an? )?(?:sms|text message)(?:es)?\\b", "\\b(?:schedule|many|everyone|free|delete|voice|sent)\\b"),
        Ask("alarm", "\\b(?:set|make|create|put|add)\\b.{0,15}\\balarm\\b|\\bwake me\\b", "\\b(?:sound|ringtone|music|song|louder|delete|cancel|turn off|stop)\\b"),
        Ask("photos_backup", "\\bback(?:ing)?[ -]?up\\b.{0,30}\\b(?:photos?|pictures?|gallery)\\b|\\b(?:turn on|start)\\b.{0,10}\\bbackup\\b.{0,20}\\bphotos?\\b", "\\b(?:stop|turn off|delete|free up)\\b"),
        Ask("photo_back", "\\b(?:get back|recover|restore|bring back|find)\\b.{0,30}\\b(?:deleted?|lost)\\b.{0,20}\\b(?:photos?|pictures?|pics?)\\b|\\b(?:get back|recover|restore|bring back)\\b.{0,20}\\b(?:photos?|pictures?)\\b.{0,20}\\bdeleted\\b", "\\b(?:sd|card|broken|lost phone|old phone|stolen)\\b"),
        Ask("fb_picture", "\\b(?:change|update|set|add)\\b.{0,30}\\b(?:profile|display) (?:picture|photo|pic)\\b.{0,20}\\bfacebook\\b|\\b(?:change|update|set)\\b.{0,15}\\bfacebook\\b.{0,15}\\b(?:picture|photo|pic|dp)\\b", "\\b(?:page|groups?|cover|remove|hide)\\b"),
        Ask("fb_photo", "\\b(?:post|put|upload|share)\\b.{0,30}\\b(?:photos?|pictures?|pics?)\\b.{0,20}\\bfacebook\\b", "\\b(?:page|groups?|story|marketplace|delete|profile|cover)\\b"),
        Ask("block_call", "\\bblock\\b.{0,30}\\b(?:numbers?|callers?|calls?|someone|person)\\b", "\\b(?:unblock|facebook|sms|blocked me|my number|sim|email|all calls|unknown|private)\\b"),
        Ask("app_perm", "\\bstop\\b.{0,30}\\bapps?\\b.{0,30}\\b(?:camera|microphone|contacts|location)\\b"),
        Ask("app_quiet", "\\b(?:stop|turn off|disable)\\b.{0,30}\\bnotifications?\\b", "\\b(?:all|every|on lock|lock ?screen|sound|call)\\b"),
        Ask("quiet", "\\b(?:turn on|enable|set)\\b.{0,12}\\b(?:do not disturb|dnd)\\b"),
        Ask("dark", "\\b(?:turn on|enable|use|change to|switch to|make)\\b.{0,20}\\bdark (?:mode|theme)\\b|\\bmake\\b.{0,15}\\bscreen\\b.{0,8}\\b(?:dark|black)\\b", "\\b(?:off|chrome|facebook|you ?tube|gmail)\\b"),
        Ask("timeout", "\\bscreen\\b.{0,25}\\b(?:stay on|goes off|turns? off|timeout|time out|sleeps?)\\b", "\\b(?:broken|call|black|itself during|always)\\b"),
        Ask("wallpaper", "\\b(?:change|set|put|choose|new)\\b.{0,25}\\b(?:wallpaper|home screen (?:picture|background))\\b", "\\b(?:whats ?app|chat|live|video|delete|remove)\\b"),
        Ask("ringtone", "\\b(?:change|set|choose|new|put)\\b.{0,25}\\b(?:ringtone|ringing (?:tone|sound))\\b", "\\b(?:whats ?app|for one|one person|contact|someone|song|music|alarm|sms|message|own|download)\\b"),
        Ask("uninstall", "\\b(?:uninstall|delete|remove)\\b.{0,12}\\b(?:an? |the |some |old |unused )?apps?\\b(?! (?:data|cache|icon|from (?:the )?home))", "\\b(?:data|cache|icon|account|history|home ?screen|deleted|lock|scan)\\b"),
        Ask("stop_app", "\\b(?:force stop|stop|close)\\b.{0,15}\\b(?:an? )?(?:apps?|stuck app|frozen app)\\b.{0,20}\\b(?:stuck|frozen|freezing|hanging)\\b|\\bforce stop\\b"),
        Ask("battery_apps", "\\b(?:see|which|show|check)\\b.{0,30}\\b(?:using|uses?|eating|finishing|drain(?:ing|s)?)\\b.{0,12}\\bbattery\\b"),
        Ask("bt_speaker", "\\b(?:connect|pair)\\b.{0,30}\\b(?:speakers?|earphones?|headphones?|ear ?buds|earpods|airpods|bluetooth device)\\b", "\\b(?:tv|computer|laptop|disconnect)\\b"),
        Ask("time", "\\b(?:fix|correct|change|set)\\b.{0,25}\\b(?:time|date|clock)\\b(?!.*\\balarm\\b)", "\\b(?:alarm|timer|screen ?time|zone|birth|timeout|24|format|whats ?app|facebook)\\b"),
        Ask("phone_update", "\\bupdate\\b.{0,20}\\b(?:my phone|the phone|phone.?s? software|the software|android|the system)\\b", "\\b(?:apps?|number|stop|turn off|play ?store)\\b"),
        Ask("model", "\\b(?:find|check|see|know)\\b.{0,20}\\b(?:phone(?:.s)? model|model of (?:my|this) phone|phone name)\\b|\\bwhat phone (?:do i have|is this)\\b"))
    fun pick(text: String): String? {
        val t = text.trim().replace('\u2019', '\''); if (t.isEmpty() || t.length > 120 || rx(HARD).containsMatchIn(t) && !rx("\\b(?:recover|restore)\\b").containsMatchIn(t)) return null
        val wa = rx("\\bwhat'?s ?app\\b|\\bwatsap+\\b").containsMatchIn(t)
        return (if (wa) WA else REST).firstOrNull { it.yes.containsMatchIn(t) && !it.no.containsMatchIn(t) }?.id
    }

    // The app on this phone, as (name, package). See Roads.app.
    fun app(kind: String, pkg: (Array<String>) -> Pair<String, String>?, named: (Array<String>) -> Pair<String, String>?): Pair<String, String>? = when (kind) {
        YOUTUBE -> pkg(arrayOf("com.google.android.youtube")); CHROME -> pkg(arrayOf("com.android.chrome")); DRIVE -> pkg(arrayOf("com.google.android.apps.docs"))
        GMAIL -> pkg(arrayOf("com.google.android.gm", "com.google.android.gm.lite")); MAPS -> pkg(arrayOf("com.google.android.apps.maps", "com.google.android.apps.mapslite"))
        PHOTOS -> pkg(arrayOf("com.google.android.apps.photos")); FACEBOOK -> pkg(arrayOf("com.facebook.katana"))
        MESSAGES -> named(arrayOf("Messages", "Messaging")) ?: pkg(arrayOf("com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"))
        PHONE -> named(arrayOf("Phone", "Dialer")) ?: pkg(arrayOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"))
        CLOCK -> named(arrayOf("Clock")) ?: pkg(arrayOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage"))
        else -> null
    }
    // The small picture on its tile
    private val icons = mapOf("wa_text" to "chat", "wa_doc" to "file", "wa_location" to "pin", "wa_forward" to "forward", "wa_add" to "people", "wa_picture" to "person", "wa_block" to "block", "wa_mute" to "mute", "wa_groups" to "shield",
        "wa_seen" to "eyeoff", "wa_ticks" to "ticks", "wa_linked" to "link", "wa_data" to "data", "wa_backup" to "refresh", "wa_big" to "text_size", "data_apps" to "chart", "app_data" to "data", "play_auto" to "download", "yt_data" to "play",
        "web_search" to "search", "web_save" to "down", "web_history" to "trash", "maps_place" to "pin", "yt_watch" to "play", "yt_upload" to "share", "email" to "mail", "email_file" to "file", "scan" to "scan", "sms" to "chat", "alarm" to "clock2",
        "photos_backup" to "photo", "photo_back" to "undo", "fb_photo" to "photo", "fb_picture" to "person", "block_call" to "block", "app_perm" to "eye", "app_quiet" to "mute", "quiet" to "moon", "dark" to "moon", "timeout" to "phone",
        "wallpaper" to "photo", "ringtone" to "music", "uninstall" to "trash", "stop_app" to "close", "battery_apps" to "battery_saver", "bt_speaker" to "bluetooth", "time" to "clock2", "phone_update" to "refresh", "model" to "phone")
    fun icon(id: String): String = icons[id] ?: id

    // The app's name, to offer it in the Play Store when it is not on the phone
    fun store(kind: String): String? = when (kind) { Roads.WHATSAPP -> "WhatsApp"; YOUTUBE -> "YouTube"; CHROME -> "Google Chrome"; GMAIL -> "Gmail"; DRIVE -> "Google Drive"; PHOTOS -> "Google Photos"; MAPS -> "Google Maps"; FACEBOOK -> "Facebook"; else -> null }
}
