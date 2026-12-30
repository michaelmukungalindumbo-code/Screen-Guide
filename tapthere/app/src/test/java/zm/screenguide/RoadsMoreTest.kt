package zm.screenguide

import org.junit.Assert.*
import org.junit.Test

// v0.169: the tasks of Explore, page by page. "Name" can be tapped; "Name [text]" is only words; "[typing]", "[switch on]" as on a screen.
// Pages marked GitHub are word for word from GitHub's phone (28 Dec); "his" are from the owner's recordings.
class RoadsMoreTest {
    private fun page(s: String) = s.split(" | ").map { it.trim() }.filter { it.isNotEmpty() }.map { if (it.endsWith("]")) it else "$it [tap]" }
    // Each page and what must come: "key", "key>ring", "key~words in what is said"; "done~words"; "?" = not known. The same page twice gives the same step.
    private fun walk(id: String, vararg w: Pair<String, String>, goal: String? = null) {
        val r = Roads.byId(id)!!; val mem = HashMap<String, String>(); var n = 0; var at = 0
        for ((full, want) in w) {
            var screen = full; for (g in listOf("off", "on")) if (full.startsWith("LOCATION $g: ")) { mem["gps"] = g; screen = full.removePrefix("LOCATION $g: ") }   // v0.173
            n++; val l = page(screen); val a = Roads.next(id, l, goal ?: r.goal, mem); val where = "$id page $n, wanted $want: ${a?.key} / ${a?.say} / ${a?.label}"
            if (want == "?") { assertNull(where, a); continue }
            assertNotNull(where, a); a!!
            val key = want.substringBefore('>').substringBefore('~'); assertEquals(where, key, a.key); assertEquals(where, key == "done", a.done)
            if ('>' in want) assertEquals(where, want.substringAfter('>').substringBefore('~'), a.label ?: a.look)
            if ('~' in want) assertTrue(where, a.say.contains(want.substringAfter('~'), true))
            if (a.label != null) assertTrue("$where: the ring's button is not on the page", l.any { it.substringBeforeLast(" [").trim() == a.label })
            assertTrue("$where: too long", a.say.length <= 190); assertFalse(where, a.say.contains("\u2014"))
            if (!a.done) { assertTrue("$where: step ${a.at}", a.at in 1..r.plan.size); assertTrue("$where: ${a.same(Roads.next(id, l, goal ?: r.goal, mem))}", a.same(Roads.next(id, l, goal ?: r.goal, mem))); at = a.at }
        }
        assertTrue("$id was never finished", w.last().second.startsWith("done") || w.last().second == "?" || at > 0)
    }
    private val home = "Camera | More options | Ask Meta AI or Search | All [selected] | Unread | Favorites | Groups | New chat | Chats [selected] | Updates | Communities | Calls"   // his WhatsApp
    private val chat = "Navigate up | Mum | last seen today [text] | Video call | Voice call | More options | Message | Emoji | Attach | Camera | Voice message"
    private val menu = "New group | New community | Broadcast lists | Linked devices | Starred | Read all | Settings"
    private val set = "Navigate up | Settings [text] | Search | Somebody | Account | Privacy | Avatar | Lists | Chats | Notifications | Storage and data | App language | Help"
    private val priv = "Navigate up | Privacy [text] | Who can see my personal info [text] | Last seen and online | Profile picture | About | Links | Status | Read receipts [switch on] | Default message timer | Groups | Live location | Calls | App lock"
    private val panel = "$chat | Gallery | Location | Contact | Document | Audio | Poll | Event"

    @Test fun whatsAppInAChat() {
        walk("wa_text", home to "choose", chat to "type>Message", "$chat | Message [typing]" to "type~Type your message", chat.replace("Message |", "Hello [typing] |").replace("Voice message", "Send") to "send>Send", chat to "done~two ticks")
        walk("wa_text", chat to "type~Wrong chat")   // a chat was open already
        walk("wa_doc", home to "choose", chat to "attach>Attach", panel to "doc>Document", "Show roots | Recent [text] | Search | More options | my cv.pdf | letter.pdf" to "pick", "Back | Send \u201Cmy cv.pdf\u201D to Mum? [text] | Cancel | Send" to "send>Send", chat to "done~Your file")
        walk("wa_location", home to "choose", chat to "attach>Attach", panel to "place>Location", "Allow WhatsApp to access this device\u2019s location? [text] | While using the app | Only this time | Don\u2019t allow" to "allow>While using the app",
            "Navigate up | Send location [text] | Share live location | Send your current location | Nearby places [text]" to "here>Send your current location", chat to "done~the way to you")
        walk("wa_forward", home to "choose~with the message", chat to "hold", "Navigate up | 1 [text] | Reply | Star | Delete | Copy | Forward | More options" to "fwd>Forward", "Back | Forward to\u2026 [text] | New group | Search | Frequently contacted [text] | Mum | Recent chats [text] | Church" to "who",
            "Back | Forward to\u2026 [text] | Search | Frequently contacted [text] | Mum [selected] | Church | Send" to "send>Send", chat to "done")
        walk("wa_block", home to "choose~to block", chat to "title~person\u2019s name", "Back | Contact info [text] | Audio | Video | Search | Media visibility | Encryption | Disappearing messages | Add to favorites" to "down4>Block",
            "Back | Contact info [text] | Media visibility | Encryption | Disappearing messages | Export chat | Clear chat | Block Somebody | Report Somebody" to "block>Block Somebody~Tap \u201CBlock\u201D", "Block Somebody? [text] | Cancel | Block" to "sure>Block",
            "Back | Encryption | Disappearing messages | Clear chat | Unblock Somebody | Report Somebody" to "done~cannot call you")
        walk("wa_block", chat to "title", "Back | Encryption | Clear chat | Unblock Somebody" to "done~already"); walk("wa_block", chat to "title", "Back | Group \u00B7 24 members [text] | Add members | Encryption | Media visibility" to "group~This is a group")
        // his group page, 24 Dec
        walk("wa_add", home to "choose~Tap the group", "Navigate up | School | tap here for group info [text] | Video call | More options | Message | Voice message | Attach | Emoji" to "title>tap here for group info",
            "Back | QR code | More options | School [text] | Group \u00B7 1 member [text] | Add group description | Call | Search | Members [selected] | Settings | Add members | View member changes | Group permissions" to "add>Add members",
            "Back | Add members [text] | Search | Mum | Uncle" to "who", "Back | Add members [text] | Search | Mum [selected] | Uncle | Done" to "tick>Done", "Add Mum to \u201CSchool\u201D group? [text] | Cancel | Add" to "sure>Add",
            "Back | QR code | School [text] | Group \u00B7 2 members [text] | Members [selected] | Settings | Add members | View member changes" to "done~in your group")
        walk("wa_mute", home to "hold", "Done | 1 [text] | Pin chat | Delete chat | Mute notifications | Archive chat | More options | Chats [selected] | Updates | Communities | Calls" to "mute>Mute notifications",
            "Mute message notifications [text] | 8 hours [selected] | 1 week | Always | Cancel | OK" to "always>Always", "Mute message notifications [text] | 8 hours | 1 week | Always [selected] | Cancel | OK" to "ok>OK", home to "done~no noise")
    }
    @Test fun whatsAppSettings() {
        val to = arrayOf(home to "dots>More options", menu to "set>Settings")
        walk("wa_ticks", *to, set to "row4>Privacy", priv to "turn>Read receipts~off", priv.replace("[switch on]", "[switch off]") to "done~cannot see")
        walk("wa_ticks", *to, set to "row4>Privacy", priv.replace("[switch on]", "[switch off]") to "done~already")
        walk("wa_groups", *to, set to "row4>Privacy", priv to "row5>Groups", "Navigate up | Groups [text] | Who can add me to groups [text] | Everyone [selected] | My contacts | My contacts except\u2026" to "mine>My contacts", "Navigate up | Groups [text] | Everyone | My contacts [selected] | My contacts except\u2026" to "done~Only people")
        walk("wa_seen", *to, set to "row4>Privacy", priv to "row5>Last seen and online", "Navigate up | Last seen and online [text] | Everyone [selected] | My contacts | My contacts except\u2026 | Nobody | Same as last seen" to "nobody>Nobody", "Navigate up | Everyone | My contacts | Nobody [selected]" to "done~Nobody can see")
        walk("wa_linked", home to "dots", menu to "linked>Linked devices", "Back | Linked devices [text] | Link a device | Device status [text] | Google Chrome (Windows) | Last active today [text]" to "done~Log out")
        val cell = "When using mobile data [text] | Photos [switch on] | Audio [switch off] | Videos [switch on] | Documents [switch off] | Cancel | OK"
        walk("wa_data", *to, set to "row4>Storage and data", "Navigate up | Storage and data [text] | Manage storage | Network usage | Use less data for calls [switch off] | Media upload quality" to "down5>When using mobile data",
            "Navigate up | Manage storage | Network usage | Media auto-download [text] | When using mobile data | When connected on Wi-Fi | When roaming" to "row5>When using mobile data", cell to "off_photos>Photos", cell.replace("Photos [switch on]", "Photos [switch off]") to "off_videos>Videos", cell.replace("[switch on]", "[switch off]") to "ok>OK",
            "Navigate up | Manage storage | Network usage | Media auto-download [text] | When using mobile data" to "done~waits for your tap")
        val chats = "Navigate up | Chats [text] | Display [text] | Theme | Default chat theme | Enter is send [switch off] | Media visibility [switch on] | Font size | Chat backup | Transfer chats | Chat history"
        walk("wa_backup", *to, set to "row4>Chats", chats to "row5>Chat backup", "Navigate up | Chat backup [text] | Back up | Google Account | Automatic backups" to "save>Back up", "Navigate up | Chat backup [text] | Backing up messages (12%) [text] | Google Account" to "done~Keep your internet on")
        walk("wa_big", *to, set to "row4>Chats", chats to "row5>Font size", "Font size [text] | Small | Medium [selected] | Large" to "large>Large", chats to "done~bigger")
        walk("wa_picture", *to, set to "me>Somebody~Tap your name", "Navigate up | Profile [text] | Edit | Name | About | Phone | Links" to "edit>Edit", "Profile photo [text] | Camera | Gallery | Avatar" to "gallery>Gallery",
            "Allow WhatsApp to access photos and videos on this device? [text] | Allow all | Don\u2019t allow" to "allow>Allow all", "Back | Recents [text] | Photo 1 | Photo 2" to "pick", "Cancel | Rotate | Done" to "crop>Done", "Navigate up | Profile [text] | Edit | Name | About | Phone" to "done~new picture")
        walk("wa_ticks", chat to "back>Navigate up", home to "dots")   // a chat was open
    }

    private val root = "Search settings | Network & internet | Connected devices | Apps & notifications | Battery | Display | Sound | Storage | Privacy | Location | Security"   // GitHub
    private val his = "Settings [text] | Search | SIM & Network Settings | Wi-Fi | Bluetooth | Hotspot & Connections | Display & Brightness | Sound & Vibration | Notification & Status Bar | Wallpapers & Personalization"
    private val his2 = "Battery Lab | Storage | Apps | Security | Privacy | Location | Accounts & Sync | Digital Wellbeing & Parental Controls | Google | System | My Phone"
    @Test fun screenAndSound() {
        val gd = "Back | Display [text] | Search settings | Brightness level | 0% | Dark theme [switch off] | Off / Will never turn on automatically | Wallpaper | Screen timeout | Auto-rotate screen | Advanced"   // GitHub
        walk("dark", gd to "turn>Dark theme~on", gd.replace("Dark theme [switch off]", "Dark theme [switch on]") to "done~softer"); walk("dark", gd.replace("[switch off]", "[switch on]") to "done~already")
        val own = "Back | Dark theme [text] | Search settings | Schedule | None | Turn on now | Dark theme uses a black background to help keep battery alive longer on some screens. [text]"   // GitHub: the words open a page of their own
        walk("dark", gd to "turn>Dark theme", own to "now>Turn on now", own.replace("Turn on now", "Turn off now") to "done~softer"); walk("dark", own.replace("Turn on now", "Turn off now") to "done~already")
        walk("dark", his to "row1>Display & Brightness", "Navigate up | Display & Brightness [text] | Brightness level | Dark theme | Screen timeout | Font size" to "row2>Dark theme", "Navigate up | Dark theme [text] | Use Dark theme [switch off] | Schedule" to "turn>Use Dark theme", "Navigate up | Use Dark theme [switch on] | Schedule" to "done")
        val list = "Screen timeout [text] | 15 seconds | 30 seconds | 1 minute | 2 minutes | 5 minutes | 10 minutes | 30 minutes | Cancel"   // GitHub: none is marked
        walk("timeout", gd to "row2>Screen timeout", list to "pick", gd to "done~the time you chose")
        walk("timeout", his to "row1", "Navigate up | Display & Brightness [text] | Brightness level | Dark theme | Eye care" to "down2>Screen timeout", "Navigate up | Screen timeout [text] | 15 seconds | 30 seconds [selected] | 1 minute | 2 minutes" to "pick", "Navigate up | Screen timeout [text] | 15 seconds | 30 seconds | 1 minute | 2 minutes [selected]" to "done~longer")
        val gs = "Back | Sound [text] | Media volume | Call volume | Vibrate for calls | Do Not Disturb | Phone ringtone | Flutey Phone | Advanced"
        walk("ringtone", gs to "row2>Phone ringtone", "Currently set | Flutey Phone \u2014 Pixel Sounds | Browse ringtones [text] | My Sounds | Pixel Sounds | Classical Harmonies | Navigate up | Phone ringtone [text] | More options" to "group",
            "Navigate up | Pixel Sounds [text] | Zen | Beats | Flutey Phone [selected]" to "pick", "Navigate up | Pixel Sounds [text] | Zen [selected] | Beats | Flutey Phone | Save" to "ok>Save", gs to "done~new ringtone")
        walk("ringtone", gs to "row2", "Phone ringtone [text] | None | Default ringtone [selected] | Andromeda | Cancel | OK" to "pick", "Phone ringtone [text] | None | Default ringtone | Andromeda [selected] | Cancel | OK" to "ok>OK", gs to "done")
        walk("quiet", "Back | Do Not Disturb [text] | Only get notified by important people and apps [text] | Turn on now | People | Apps | Schedules" to "turn>Turn on now", "Back | Do Not Disturb [text] | Turn off now | People | Apps" to "done~quiet now")   // GitHub
        walk("quiet", "Navigate up | Do Not Disturb [text] | Do Not Disturb [switch off] | Schedule | Exceptions" to "turn>Do Not Disturb", "Navigate up | Do Not Disturb [switch on] | Schedule" to "done"); walk("quiet", root to "row1>Sound", gs to "row2>Do Not Disturb")
        walk("wallpaper", his to "row1>Wallpapers & Personalization", "Navigate up | Wallpapers & Personalization [text] | Wallpaper | Themes | Icons" to "row1>Wallpaper", "Navigate up | Wallpaper [text] | Gallery | Picture one | Picture two" to "row2>Gallery", "Navigate up | Photo one | Photo two | Photo three" to "pick",
            "Navigate up | Preview [text] | Set wallpaper" to "set>Set wallpaper", "Set wallpaper [text] | Home screen | Lock screen | Home screen and lock screen" to "where", "Navigate up | Photo one | Photo two" to "done~home screen")
    }
    private val list = "Back | App info [text] | Search | All apps | Calculator | 1.2 MB [text] | Camera | 5.40 MB [text] | Chrome | 210 MB [text]"
    private fun info(more: String = "") = "Back | App info [text] | Calculator [text] | Open | Uninstall | Force stop | Notifications | Permissions | Storage & cache | Mobile data & Wi-Fi | Screen time | Battery$more"
    @Test fun oneApp() {
        walk("uninstall", list to "app~do not need", info() to "uninstall>Uninstall", "Do you want to uninstall this app? [text] | Cancel | OK" to "sure>OK", list to "done~gone"); walk("uninstall", list to "app", info().replace("Uninstall |", "Disable |") to "stays>Back~came with the phone")
        walk("stop_app", list to "app~stuck", info() to "stop>Force stop", "Force stop? [text] | If you force stop an app, it may misbehave. [text] | Cancel | OK" to "sure>OK", info() to "done~stopped")
        walk("app_quiet", list to "app", info() to "row3>Notifications", "Back | Notifications [text] | Show notifications [switch on]" to "turn>Show notifications~off", "Back | Notifications [text] | Show notifications [switch off]" to "done~will not send")
        walk("app_quiet", list to "app", info() to "row3", "Back | All Calculator notifications [switch on] | Alerts [switch on]" to "turn>All Calculator notifications", "Back | All Calculator notifications [switch off]" to "done")
        walk("app_data", list to "app~eats", info() to "row3>Mobile data & Wi-Fi", "Back | App data usage [text] | Total [text] | 12 MB [text] | Background data [switch on] | Unrestricted data usage [switch off]" to "turn>Background data", "Back | App data usage [text] | Background data [switch off]" to "done~only while")
        walk("app_perm", list to "app", info() to "row3>Permissions", "Back | App permissions [text] | Allowed [text] | Camera | Denied [text] | Location | Microphone" to "which", "Back | Camera permission [text] | Allow only while using the app [selected] | Ask every time | Don\u2019t allow" to "deny>Don\u2019t allow", "Back | Camera permission [text] | Allow only while using the app | Ask every time | Don\u2019t allow [selected]" to "done~cannot use it")
        walk("app_perm", list to "app", info() to "row3", "Back | App permissions [text] | Allowed [text] | Camera" to "which", "Back | Camera permission [text] | Allow only while using the app [selected] | Deny" to "deny>Deny")   // GitHub: Android 11 says Deny
        val many = "Back | App info [text] | Android Auto | 131 kB [text] | Calendar | 324 kB [text] | Camera | 40.96 kB [text] | Chrome | Contacts | Phone"   // GitHub: apps named like permissions
        walk("app_perm", many to "app", info() to "row3")
        walk("app_data", many to "app", info().replace("Wi-Fi", "Wi\u2011Fi") to "row3>Mobile data & Wi\u2011Fi")   // GitHub: with a hyphen of its own
        walk("app_perm", list to "app", info() to "row3", "Back | App permissions [text] | Allowed [text] | Contacts" to "which", "Back | Contacts permission [text] | Allow [selected] | Deny" to "deny>Deny",   // GitHub: it asks once more
            "If you deny this permission, basic features of your device may no longer function as intended. [text] | Cancel | Deny anyway" to "anyway>Deny anyway", "Back | Contacts permission [text] | Allow | Deny [selected]" to "done~cannot use it")
        for (id in listOf("uninstall", "stop_app", "app_quiet", "app_data", "app_perm")) { walk(id, his2 to "row1>Apps"); walk(id, root to "row1>Apps & notifications", "Back | Apps & notifications [text] | App info | 25 apps installed | See all 25 apps" to "all>See all 25 apps") }
    }
    @Test fun thePhone() {
        walk("data_apps", "Back | Data usage [text] | 158 kB used [text] | 0 B [text] | 2.00 GB [text] | 2.00 GB data warning [text] | Data Saver | Off | Mobile data" to "down3>App data usage",   // GitHub
            "Back | Data usage [text] | Data Saver | Mobile data | App data usage | Data warning & limit" to "list>App data usage", "Back | Mobile data usage [text] | 158 KB USED [text] | 2.0 GB [text] | Gboard | 86.79 kB | Android OS | 62.26 kB" to "done~at the top")
        walk("data_apps", "Navigate up | Data Usage [text] | 1.8 GB used [text] | Chrome [text] | 900 MB [text] | YouTube [text] | 610 MB [text]" to "done"); walk("data_apps", his to "row1>SIM & Network Settings", "Navigate up | SIM & Network Settings [text] | Airplane mode [switch off] | Mobile Data [switch on] | Data Usage | SIM 1" to "row2>Data Usage")
        walk("battery_apps", "Back | Battery [text] | Search settings | More options | 100 % [text] | Full [text] | Battery Saver | Off | Battery Manager | Battery percentage" to "dots>More options", "Battery usage" to "row2>Battery usage", "Back | Battery usage [text] | Screen [text] | 12% [text] | Chrome | 4% [text]" to "done~most battery")   // GitHub
        walk("battery_apps", his2 to "row1>Battery Lab", "Navigate up | Battery Lab [text] | Battery Saver [switch off] | Battery usage" to "row2>Battery usage")
        walk("time", "Back | Date & time [text] | Use network-provided time [switch on] | Date | Time | Use network-provided time zone [switch on]" to "done~already"); walk("time", his2 to "row1>System", "Navigate up | System [text] | Languages & Input | Date & Time | System update" to "row2>Date & Time",
            "Navigate up | Date & Time [text] | Set time automatically [switch off] | Set time zone automatically [switch off] | Date | Time" to "turn>Set time automatically", "Navigate up | Set time automatically [switch on] | Set time zone automatically [switch off]" to "zone>Set time zone automatically", "Navigate up | Set time automatically [switch on] | Set time zone automatically [switch on]" to "done~by itself")
        walk("phone_update", "Back | System update [text] | Android version: 14 [text] | Check for update" to "check>Check for update", "Back | System update [text] | Checking for update\u2026 [text]" to "wait", "Back | Your system is up to date [text] | Check for update" to "done~newest")
        walk("phone_update", his2 to "row1>System", "Navigate up | System [text] | Languages & Input | Date & Time | System update" to "row2>System update", "Navigate up | New version available [text] | 1.2 GB [text] | Download and install" to "get>Download and install~Wi-Fi", "Navigate up | Downloading\u2026 [text] | 4% [text]" to "done~on its way")
        walk("model", "Navigate up | My Phone [text] | Device name [text] | Infinix HOT 40 [text] | Model [text] | X6836 [text] | Android version [text] | 14 [text]" to "done~X6836"); walk("model", his2 to "row1>My Phone"); walk("model", root to "down>About phone"); walk("model", "Back | About phone [text] | Model | sdk_gphone | IMEI" to "done~name and model")
        walk("bt_speaker", "Navigate up | Bluetooth [switch off] | Device name [text]" to "turn>Bluetooth", "Navigate up | Bluetooth [switch on] | Pair new device | Saved devices [text]" to "new>Pair new device", "Navigate up | Pair new device [text] | Available devices [text] | JBL Go" to "pick", "Pair with JBL Go? [text] | Cancel | Pair" to "pair>Pair", "Navigate up | Bluetooth [switch on] | JBL Go | Connected for calls and audio [text]" to "done~connected")
    }
    @Test fun callsMessagesAndClock() {
        val tabs = "Alarm [selected] | Clock | Timer | Stopwatch | More options | 8:30 AM | OFF [switch off]"   // GitHub
        walk("alarm", "Alarm | Clock [selected] | Timer | Stopwatch | More options | 11:14 PM [text]" to "tab>Alarm", "$tabs | Add alarm" to "add>Add alarm", "11 | 14 | AM [switch off] | PM [switch on] | 1 [text] | 2 [text] | CANCEL | OK" to "ok>OK", "$tabs | 7:14 PM | ON [switch on] | Add alarm" to "done~alarm is set")
        walk("alarm", "Alarm [selected] | World clock | Stopwatch | Timer | Add alarm | More options | 06:30 [switch off]" to "add", "Cancel | Save | 05 | 00 | Repeat | Ringtone | Label" to "ok>Save", "Alarm [selected] | World clock | 05:00 [switch on] | Add alarm" to "done")
        walk("sms", "Simple, smart messaging [text] | by Google [text] | Spam protection [text] | Learn more and manage in settings [text] | Next" to "hello>Next", "Messages [text] | Search | Start chat | Mum" to "new>Start chat", "Navigate up | New conversation [text] | To [text] | Type a name, phone number, or email [typing] | Start group conversation" to "who",
            "Send to 0977000000 | To [text] | 0977000000 [typing] | Navigate up | New conversation [text]" to "sendto>Send to 0977000000~in the list", "Conversation with 0977000000 [text] | Add an attachment | Text | Navigate up | Make a call | More options" to "write>Text", "Add an attachment | Text [typing] | Navigate up | More options" to "write~Type your message",
            "Add an attachment | hello [typing] | Send SMS | Navigate up | More options" to "send>Send SMS", "hello [text] | Now [text] | Add an attachment | Text [typing] | Navigate up | More options" to "done~airtime")
        walk("block_call", "Search contacts | More options | Favorites [selected] | Recents | Contacts | Voicemail | key pad" to "recents>Recents", "Search contacts | More options | Favorites | Recents [selected] | Contacts | 0977 000 000 | Mum" to "hold", "Copy number | Edit number before call | Block/report spam | Delete" to "block>Block/report spam", "Block this number? [text] | Report call as spam [switch on] | Cancel | Block" to "sure>Block", "Search contacts | Recents [selected] | Contacts" to "done~cannot call you")
    }
    @Test fun online() {
        val new = "Home | Search or type web address | 1 open tab, tap to switch tabs | More options | Facebook | YouTube"   // GitHub
        walk("web_search", "Welcome to Chrome [text] | Accept & continue" to "hello>Accept & continue", "Turn on sync? [text] | No thanks | Add account" to "hello>No thanks", new to "box>Search or type web address", "Search or type web address [typing] | Start voice search | Facebook" to "type~the microphone",
            "screenguide connect | Refine | screenguide [typing] | Clear input" to "enter", "Home | google.com/search?q=screenguide | 1 open tab, tap to switch tabs | More options | A page" to "done~adverts")
        walk("web_search", "Open the home page | google.com/search | New tab | 3 open tabs, tap to switch tabs | Customize and control Google Chrome" to "new>New tab")
        val m = "New tab | New incognito tab | History | Downloads | Bookmarks | Recent tabs | Share\u2026 | Find in page | Desktop site | Settings"
        walk("web_save", new to "dots>More options", "Forward | Bookmark | Download | Page info | Refresh | $m" to "save>Download", new to "done~Downloads"); walk("web_save", "Open the home page | Customize and control Google Chrome" to "dots", "$m | Download this page" to "save>Download this page")
        val clear = "Navigate up | Clear browsing data [text] | Time range | Last hour | Browsing history | Cookies and site data | Cached images and files | Clear data"
        walk("web_history", new to "dots", m to "list>History", "History [text] | Search | Close | Clear browsing data\u2026 | Today - Dec 27, 2026 [text] | A page" to "wipe>Clear browsing data\u2026", clear to "clear>Clear data", "History [text] | Search | Close | Clear browsing data\u2026" to "done~is gone")   // GitHub
        walk("web_history", new to "dots", "$m | Delete browsing data" to "wipe>Delete browsing data", "Delete browsing data [text] | Last 15 minutes | Browsing history | More options | Cancel | Delete data" to "clear>Delete data", new to "done")
        walk("maps_place", "SKIP | Make it your map [text] | Sign in" to "hello>SKIP", "Allow Maps to access this device\u2019s location? [text] | While using the app | Only this time | Don\u2019t allow" to "allow>While using the app", "Search here | Voice search | Restaurants | Explore | You | Contribute" to "box>Search here", "Search here [typing] | Back | Home | Work" to "type",
            "clinic [typing] | Back | Urban Clinic" to "enter", "Back | clinic | Urban Clinic | Open [text] | North Clinic" to "pick", "Back | Urban Clinic [text] | Directions | Start | Call | Save" to "way>Directions", "Your location | Urban Clinic | Drive | Walk | 12 min [text] | Start | Steps" to "done~on foot")
        val tabs = "YouTube [text] | Search | Notifications | Home [selected] | Shorts | Create | Subscriptions | You"
        walk("yt_watch", "Minimize | Play video | Next video | Share | Subscribe" to "small>Minimize", tabs to "search>Search", "Navigate up | Search YouTube [typing] | Voice search" to "type", "Navigate up | growing maize [typing] | Clear" to "enter", "Navigate up | growing maize | Filter | How to grow maize | 12:30 [text]" to "pick", "Minimize | Pause video | Next video | How to grow maize [text] | Like" to "done~on its side")
        walk("yt_watch", "Get YouTube Premium [text] | Try it free | No thanks" to "offer>No thanks~costs money")
        walk("yt_data", tabs to "you>You", "Search | Settings | Your channel | History | Home | Shorts | You [selected]" to "gear>Settings", "Navigate up | Settings [text] | General | Switch account | Notifications | Data saving | Video quality preferences | Privacy" to "row4>Data saving", "Navigate up | Data saving [text] | Data saving mode [switch off] | Reduce video quality [switch off]" to "turn>Data saving mode", "Navigate up | Data saving mode [switch on]" to "done~less of your data")
    }
    // v0.173 (the owner, 28 Dec: "Check the Google maps guide, if my location is off"). The question's words are from Google's help page for Android
    @Test fun mapsWithLocationOff() {
        val to = arrayOf("LOCATION off: Search here | Voice search | Restaurants | Explore | You | Contribute" to "box>Search here", "Search here [typing] | Back | Home | Work" to "type", "clinic [typing] | Back | Urban Clinic" to "enter",
            "Back | clinic | Urban Clinic | Open [text] | North Clinic" to "pick", "Back | Urban Clinic [text] | Directions | Start | Call | Save" to "way>Directions")
        val old = "For a better experience, turn on device location, which uses Google\u2019s location service. [text] | NO THANKS | OK"
        val new = "For a better experience, your device will need to use Location Accuracy [text] | The following settings should be on: [text] | Device location [text] | You can change this at any time in location settings. [text] | No, thanks | Turn on"
        val way = "Your location | Urban Clinic | Drive | Walk | 12 min [text] | Start | Steps"
        walk("maps_place", *to, old to "gps>OK~Location is off", "LOCATION on: $way" to "done~This is the way")
        walk("maps_place", *to, new to "gps>Turn on", "LOCATION on: $way" to "done~This is the way")
        walk("maps_place", "LOCATION off: $old" to "gps>OK", "LOCATION on: Search here | Voice search | Explore" to "box>Search here")   // asked as Maps opens
        // They said no, or were not asked: a starting place is needed, and there is no line yet
        val none = "Back | Choose start location | Urban Clinic | Swap start and destination | Drive | Walk"
        walk("maps_place", *to, none to "start>Choose start location", "Choose start location [typing] | Back | Your location | Choose on map | Home" to "here>Your location", old to "gps>OK", "LOCATION on: $way" to "done")
        walk("maps_place", *to, "Back | Choose starting point | Urban Clinic | Your location | Choose on map" to "here>Your location")
        walk("maps_place", *to, "Choose start location [typing] | Back | Choose on map" to "from", "market [typing] | Back | Main Market" to "enter", "Main Market | Urban Clinic | Drive | Walk | 9 min [text] | Preview" to "done~from the place you chose")
        // The page says "Your location", but the phone does not know it: the phone's own switch
        walk("maps_place", *to, "Back | Your location | Urban Clinic | Drive | Walk" to "dark~Location is off", "Wi-Fi [switch on] | Bluetooth [switch off] | Location [switch off]" to "gps_on>Location",
            "LOCATION on: Wi-Fi [switch on] | Bluetooth [switch off] | Location [switch on]" to "gps_back", way to "done")
        // As before when Location is on, or when the phone does not say
        walk("maps_place", *(to.drop(1).toTypedArray()), "LOCATION on: Back | Your location | Urban Clinic | Drive | Walk" to "done~blue line")
        walk("maps_place", *(to.drop(1).toTypedArray()), "Back | Your location | Urban Clinic | Drive | Walk" to "done~blue line")
        assertNull(Roads.next("maps_place", page("Restaurants | Settings | OK"), "Find a place on Google Maps", HashMap()))   // a button alone is not the question
    }
    // GitHub's phone, 28 Dec: the Maps it came with is too old to open
    @Test fun mapsTooOld() {
        val old = "Update Google Maps to continue [text] | This app is out of date. Update now or use Maps on Chrome. [text] | Learn more | Update app | Visit google.com/maps in your browser. If you have Chrome installed: [text] | Use Maps on Chrome"
        walk("maps_place", "SKIP | Make it your map [text] | Sign in" to "hello>SKIP", old to "old>Update app~too old", "Navigate up | Google Maps [text] | Uninstall | Update | About this app" to "renew>Update", "Navigate up | Google Maps [text] | 12% of 40 MB [text] | Cancel" to "wait",
            "Navigate up | Google Maps [text] | Uninstall | Open | About this app" to "reopen>Open", "Search here | Voice search | Explore" to "box>Search here")
    }
    @Test fun whatsAppLocationOff() = walk("wa_location", "LOCATION off: $home" to "choose", chat to "attach>Attach", panel to "place>Location", "For a better experience, turn on device location, which uses Google\u2019s location service. [text] | No thanks | OK" to "gps>OK",
        "LOCATION on: Navigate up | Send location [text] | Share live location | Send your current location | Nearby places [text]" to "here>Send your current location", chat to "done~the way to you")
    @Test fun messagesAreNotTheQuestion() = walk("wa_location", home to "choose", "Turn on your location | OK | $chat" to "attach>Attach", panel to "place>Location",
        "Navigate up | Send location [text] | Share live location | Send your current location | Nearby places [text]" to "here>Send your current location", "Turn on your location | OK | $chat" to "done")
    // The owner's phone, 28 Dec, a whole upload
    @Test fun hisUpload() = walk("yt_upload",
        "Minimize | Settings | Previous video | Play video | Next video | 0:21 / 12:49 [text] | Enter fullscreen | Subscribe | Like | Share | Comments" to "small>Minimize",
        "Search | Notifications | Home [selected] | Shorts | Create | You | Expand miniplayer | Play video | Close miniplayer" to "create>Create",
        "Video [selected] | Short | Live | Close | Settings" to "load~still loading",
        "Close | Upload from gallery [text] | Videos | Settings | Select more media | 0:29 | 0:15 | 0:45 | 1:26 | Video [selected] | Short | Live" to "pick~the big +",
        "Photos [selected] | Collections | 12 [text] | Preview | Done | Video taken on Dec 24, 2026" to "add>Done~Tap the video you want",
        "Close | Upload from gallery [text] | Videos | Settings | Select more media | 0:40 | 0:29 | 0:15 | Video [selected] | Short | Live" to "pick",
        "Exit editor | Add sound | Volume | Text | Effects | Filters | Stickers | Captions | More | Edit | Next" to "next>Next",
        "Navigate up | Add details [text] | Caption your Short | Visibility | Select audience | Show more | Upload Short" to "upload>Upload Short",
        "Navigate up | Search | More options | Analytics | Edit channel | Shorts [selected] | Posts | Latest | Private | Unlisted | Preparing 10% [text] | Home | Create | You" to "done~uploading")
    @Test fun uploadsAreNotThrownAway() = walk("yt_upload", "Delete edits? [text] | If you continue, your edits will be deleted. [text] | Cancel | Continue" to "keep>Cancel")

    @Test fun emailScanAndPhotos() {
        val box = "Open navigation drawer | Search in mail | Account and settings | Compose | Mail | Meet"; val form = "Navigate up | Attach files | Send | More options | From | To | Subject | Compose email"
        walk("email", box to "new>Compose", form to "to>To", form.replace("| To |", "| To [typing] |") to "subject>Subject", form.replace("| Subject |", "| Subject [typing] |") to "body>Compose email", form.replace("| Subject |", "| Hello there [typing] |") to "body>Compose email", form.replace("Compose email", "Compose email [typing]") to "send>Send", box to "done~on its way")
        walk("email_file", box to "new", form.replace("| To |", "| To [typing] |") to "subject", form.replace("| Subject |", "| Subject [typing] |") to "body", form.replace("Compose email", "Compose email [typing]") to "clip>Attach files", "Photos | Camera | Files | Drive" to "files>Files", "Show roots | Recent [text] | Search | my cv.pdf | a.jpg" to "pick",
            "Navigate up | Attach files | Send | To | Subject | Compose email | my cv.pdf [text] | 120 KB [text]" to "send>Send", box to "done")
        val drive = "Home [selected] | Starred | Shared | Files | Scan Document | Create new | Search in Drive | Ask Gemini"   // his, #90
        walk("scan", drive to "scan>Scan Document", "Allow Drive to take pictures and record video? [text] | While using the app | Don\u2019t allow" to "allow>While using the app", "Manual | Auto capture" to "camera~by itself", "Discard scan | Enhance | Crop | Next" to "next>Next", "Close | Upload to Drive [text] | Document title [text] | Scanned_2026.pdf | My Drive | Cancel | Upload" to "save>Upload", drive to "done~as a PDF")
        walk("scan", "Home | Starred | Shared | Files | Create new | Search in Drive" to "plus>Create new", "Folder | Upload | Scan | Google Docs | Google Sheets" to "scan>Scan"); walk("scan", "Rate Google Drive [text] | Rate now | Not now" to "later>Not now")
        val ph = "Create | Notifications | Account and settings | Best of October [text] | Photo taken on Nov 20 | Photos [selected] | Collections | Ask Photos"   // his
        walk("photos_backup", ph to "me>Account and settings", "Photos storage | Something" to "menu", "Navigate up | Settings [text] | Backup | Notifications | Privacy | Preferences | Apps & devices" to "row3>Backup", "Navigate up | Backup settings [text] | Backup [switch off] | Backup account" to "turn>Backup", "Navigate up | Backup is on [switch on] | Backup quality" to "done~being saved")
        walk("photos_backup", "Backup complete | $ph" to "done~already"); walk("photos_backup", "Turn on backup | $ph" to "turnon>Turn on backup")
        walk("photo_back", ph to "shelf>Collections", "Collections [selected] | Photos | Favourites | Bin | Albums" to "bin>Bin", "Navigate up | Bin [text] | Select | Photo 1 | Photo 2" to "hold", "1 [text] | Delete | Restore" to "restore>Restore", "Restore this photo? [text] | Restore" to "restore~again", "Navigate up | Bin [text] | Photo 2" to "done~is back")
        walk("photo_back", ph to "shelf", "Navigate up | Bin [text] | Bin is empty [text]" to "done~empty")
    }
    @Test fun facebookAndThePlayStore() {
        val fb = "Facebook [text] | Create | Search | Messenger | Home, tab 1 of 6 [selected] | Friends, tab 2 of 6 | Marketplace | Notifications | Menu, tab 6 of 6 | What\u2019s on your mind? | Photo"
        walk("fb_photo", fb to "photo>Photo", "Allow Facebook to access photos and videos on this device? [text] | Allow all | Don\u2019t allow" to "allow>Allow all", "Close | Camera roll | Photo 1 | Photo 2" to "pick", "Close | Camera roll | Photo 1 [selected] | Next" to "next>Next", "Back | Create post [text] | Somebody [text] | What\u2019s on your mind? | Photo/video | POST" to "post>POST", fb to "done~going to Facebook")
        walk("fb_picture", fb to "menu>Menu, tab 6 of 6", "See your profile | Settings & privacy | Marketplace | Groups | Log out" to "me>See your profile", "Edit profile | Add to story | Edit profile picture | Edit cover photo | Posts" to "edit>Edit profile picture", "See profile picture | Choose profile picture | Add frame" to "choose>Choose profile picture", "Close | Camera roll | Photo 1" to "pick", "Back | Preview profile picture [text] | SAVE" to "save>SAVE", "Edit profile | Add to story | Posts" to "done~new profile picture")
        val no = "Auto-update apps [text] | Over any network | Over Wi-Fi only [selected] | Don\u2019t auto-update apps | OK"
        walk("play_auto", "Search apps & games | Account and settings | For you | Games | Apps" to "me>Account and settings", "Manage apps & device | Notifications & offers | Payments & subscriptions | Play Protect | Settings | Help & feedback" to "set>Settings", "Navigate up | Settings [text] | General | Network preferences | Family" to "net>Network preferences",
            "Navigate up | General | Network preferences | App download preference | Auto-update apps" to "auto>Auto-update apps", no to "no>Don\u2019t auto-update apps", no.replace(" [selected]", "").replace("apps | OK", "apps [selected] | OK") to "ok>OK", "Navigate up | Network preferences | Auto-update apps" to "done~when you have Wi-Fi")
    }

    // On any page of any other task: a step's button is really there, nothing is invented, and the same page gives the same step
    @Test fun strangePagesAreNotGuessed() {
        for (r in RoadsMore.all) for (s in listOf("Something else [text] | OK", "A | B | C", "Enter your PIN [text] | 1 | 2 | 3", "Loading [text]", "")) {
            val a = Roads.next(r.id, page(s), r.goal, HashMap()); if (a != null) { assertFalse("${r.id} on “$s”: ${a.say}", a.done); if (a.label != null) assertTrue("${r.id}: ${a.label}", page(s).any { it.startsWith(a.label!!) }) }
        }
        for (r in RoadsMore.all) for (k in 1..r.plan.size) assertTrue(Roads.lost(r.id, k).say.contains("Next: "))
    }
}
