package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.166 (the owner, 24 Dec: no money for the AI; he chose these ten tasks): each guide, page by page, with no helper. The group's pages
// are his phone's words (names left out). The others are as WhatsApp's, Google's and phone makers' help pages describe them.
class RoadsTest {
    private fun t(s: String) = s.split("|").map { "$it [tap]" }
    private fun x(s: String) = s.split("|").map { "$it [text]" }
    private fun q(w: String) = "\u201C$w\u201D"
    private inner class Walk(val id: String, val goal: String = Roads.byId(id)!!.goal) {
        val mem = HashMap<String, String>()
        // Beside a ring few words fit: a taller card lies on Repeat and Help (GitHub's small phone, 24 Dec)
        // The phone looks at a page many times: the second look must say the same (GitHub's phone, 24 Dec: "Tap Settings" went on by itself)
        fun at(labels: List<String>) = Roads.next(id, labels, goal, mem)?.also { a -> if (!a.done) { val b = Roads.next(id, labels, goal, mem); assertTrue("$id: ${a.say} then ${b?.say}", a.same(b)) } }?.also { if (!it.done) assertTrue("$id: ${it.say.length} letters: ${it.say}", it.say.length <= (if (it.label != null) 78 else 118)) }
        // rings: the ring is on this. says: these words are in it.
        fun rings(what: String, labels: List<String>, label: String, vararg says: String) {
            val a = at(labels); assertNotNull("$id, $what: not known", a)
            assertEquals("$id, $what: ${a!!.say}", label, a.label); assertFalse(a.done); says.forEach { assertTrue("$id, $what: ${a.say}", a.say.contains(it)) }
            assertTrue("$id, $what: the ring's word is not on the page", labels.any { it.substringBeforeLast(" [") == label })
            assertTrue("$id, $what: at ${a.at}", a.at in 1..Roads.byId(id)!!.plan.size)
        }
        fun says(what: String, labels: List<String>, vararg says: String, look: String? = null) {
            val a = at(labels); assertNotNull("$id, $what: not known", a)
            assertNull("$id, $what: a ring on ${a!!.label}", a.label); assertEquals(look, a.look); assertFalse(a.done); says.forEach { assertTrue("$id, $what: ${a.say}", a.say.contains(it)) }
        }
        fun ends(what: String, labels: List<String>, vararg says: String) {
            val a = at(labels); assertTrue("$id, $what: ${a?.say}", a?.done == true); says.forEach { assertTrue("$id, $what: ${a!!.say}", a!!.say.contains(it)) }
        }
        fun unknown(what: String, labels: List<String>) = assertNull("$id, $what: ${at(labels)?.say}", at(labels))
    }

    // ---- WhatsApp ----
    private val top = t("Camera|More options|Ask Meta AI or Search") + "All [selected]" + t("Unread|Favorites|Groups|Mum|School parents|New chat")
    private val chats = top + "Chats [selected]" + t("Updates|Communities|Calls")
    private val calls = t("Search|More options|Call|Schedule|Keypad|Chats|Updates|Communities") + "Calls [selected]"
    private val updates = t("Search|More options") + x("Updates|Status") + t("Add status|Mum") + x("Channels") + t("Explore|Create a text status|Camera|Chats") + "Updates [selected]" + t("Communities|Calls")
    private val chat = t("Navigate up|Mum|Voice call|Video call|More options") + x("Good morning|10:24") + t("Message|Emoji|Attach|Camera|Voice message")
    private val panel = chat + t("Gallery|Camera|Location|Contact|Document|Audio|Poll|Event")
    private val picker = t("Back|Recents|Select|Photo taken on 24 Dec 2026 08:10|Photo taken on 23 Dec 2026 17:02")
    private val preview = t("Close|HD quality|Crop and rotate|Add sticker|Add text|Draw|Add a caption\u2026|View once|Send")
    private val select = t("Back") + x("Select contact") + t("Search|More options|New group|New contact|New community|Mum|Chanda")
    private val held = t("Navigate up") + x("1") + t("Reply|Star|Delete|Copy|Forward|More options") + x("Good morning|10:24") + t("Message|Emoji|Attach|Camera|Voice message")
    private val heldChat = t("Done") + x("1") + t("Pin chat|Delete chat|Mute notifications|Archive chat|More options") + top.drop(3) + "Chats [selected]" + t("Updates|Communities|Calls")

    @Test fun sendAPhoto() {
        val w = Walk("wa_photo")
        w.rings("another tab", calls, "Chats"); w.says("the chats", chats, "Tap the person or group you want to send it to."); w.rings("the chat", chat, "Attach", "paperclip")
        assertFalse("chosen just now", w.at(chat)!!.say.contains("Wrong chat"))
        w.rings("the panel", panel, "Gallery"); w.rings("may it see the photos", x("Allow WhatsApp to access photos and videos on this device?") + t("Allow limited access|Allow all|Don\u2019t allow"), "Allow all", "photos")
        w.says("the photos", picker, "Tap the photo or video you want."); w.rings("one is ticked", picker + t("Next (1)"), "Next (1)")
        w.rings("before it goes", preview, "Send"); w.ends("sent", chat, "tick")
        // A chat was open already when they began: it may be the wrong person. A chat pressed and held; a group only admins write in.
        val b = Walk("wa_photo"); b.rings("open already", chat, "Attach", "paperclip", "Wrong chat?")
        b.rings("held", heldChat, "Done", "tap the chat once"); b.rings("a new chat", t("Back") + x("Only admins can send messages") + t("School parents"), "Back", "Only the admins")
        assertFalse("never sent: not done", b.at(chat)!!.done)
        // No name on the paperclip: said, with no ring
        assertNull(b.at(chat.filter { it != "Attach [tap]" })!!.label)
    }

    @Test fun sendAVoiceNote() {
        val w = Walk("wa_voice")
        w.says("the chats", chats, "Tap the person or group you want"); w.rings("the chat", chat, "Voice message", "Press and hold")
        w.rings("may it hear", x("Allow WhatsApp to record audio?") + t("While using the app|Only this time|Don\u2019t allow"), "While using the app", "hear your voice")
        w.rings("the chat again", chat, "Voice message", "Press and hold")
        w.says("speaking", t("Navigate up|Mum") + x("0:03|Slide to cancel|Lock"), "Let go to send it"); w.ends("sent", chat, "voice note")
        val h = Walk("wa_voice"); h.at(chats); h.at(chat); h.rings("hands free", t("Navigate up|Mum") + x("0:07") + t("Delete|Pause|Send"), "Send", "When you finish"); h.ends("sent", chat)
        // A phone that never shows the recording: the new note in the chat says it was sent. A note that was there before does not.
        val old = chat + t("Voice message, 0:12"); val n = Walk("wa_voice"); n.at(chats); n.rings("an old note", old, "Voice message"); n.ends("a new one", old + t("Voice message, 0:05"))
        n.mem.clear(); n.says("words in the box", t("Navigate up|Mum|Emoji|Attach|Send") + "hello [typing]", "Delete them first")
    }

    @Test fun makeACall() {
        val w = Walk("wa_call"); w.says("the chats", chats, "you want to call"); w.rings("the chat", chat, "Voice call", "Tap the phone")
        w.rings("are you sure", x("Start voice call?") + t("Cancel|Call"), "Call"); w.ends("ringing", x("Mum|Ringing\u2026") + t("Speaker|Video|Mute|End call"), "red button")
        val v = Walk("wa_call", "How do I make a video call on WhatsApp"); v.at(chats); v.rings("the chat", chat, "Video call", "camera")
        assertTrue(Walk("wa_call").at(chat)!!.say.contains("Wrong chat?"))
    }

    @Test fun makeAGroup() {
        val w = Walk("wa_new_group"); w.rings("the chats", chats, "New chat"); w.rings("new chat", select, "New group")
        val add = t("Back") + x("New group|Add members") + t("Search|Mum|Chanda|Next")
        w.says("nobody yet", add, "Tap each person you want"); w.rings("one", add + x("1 of 1023 selected"), "Next", "green arrow")
        val name = t("Back") + x("New group") + t("Add group icon|Group name (optional)|Emoji|Disappearing messages|Group permissions|Create")
        w.rings("its name", name, "Group name (optional)", "type a name"); w.rings("typed", name.filter { !it.startsWith("Group name") } + "Family [typing]", "Create", "green tick")
        w.ends("made", t("Navigate up|Family") + x("tap here for group info|You created this group") + t("Message|Voice message"), "ready")
        // The three dots have it too; a chat is open; the green button has no name
        val o = Walk("wa_new_group"); o.rings("a chat is open", chat, "Navigate up", "back arrow"); o.rings("the three dots", t("New group|New community|Broadcast lists|Linked devices|Starred|Settings"), "New group")
        o.says("no name on the button", chats.filter { it != "New chat [tap]" }, "green button")
        assertFalse(Walk("wa_new_group").at(t("Navigate up") + x("tap here for group info|You created this group") + t("Message|Voice message"))!!.done)   // an old group they made
    }

    // His recording of 24 Dec, page by page: the same words as the server's group road (test_v129_group.py)
    private val gChat = t("Navigate up") + x("\u2026|tap here for group info") + t("Video call|More options") + x("You created this group|Group \u00b7 Only you") + t("Edit|Add members|Invite via link or QR code|Message|Voice message")
    private val gInfo = t("Back|QR code|More options") + x("\u2026|Group \u00b7 1 member") + t("Add group description|Call|Status|Share|Search") + "Members [selected]" + t("Settings") + x("1 member") + t("Add members|You") + x("Group Admin") +
        t("View member changes") + x("Settings") + t("Group permissions")
    private val gMenu = t("Add members|Edit name|Edit description|Group permissions|Create a similar group|Add group to a community|Export chat")
    private val gSets = t("Back") + x("\u2026") + t("Members") + "Settings [selected]" + t("Group permissions|Notifications") + x("All") + t("Group reactions|Media visibility|Encryption|Disappearing messages") + x("Off") + "Chat lock [switch off]" + t("Restricted chat")
    private val gLow = t("Back|Members") + "Settings [selected]" + t("Create a similar group|Add to Favorites|Add to list|Export chat|Clear chat|Leave group|Report group")
    private val gSure = x("Leave group: \"\u2026\"?|Only admins are notified when you leave a group.") + "Report group [switch off]" + t("Learn more|Leave group|Cancel|Leave and delete for me")
    private val gDel = x("Delete this group?") + t("Cancel|Delete group")
    @Test fun deleteAGroup() {
        val w = Walk("wa_delete_group")
        w.says("the chats", chats, "Tap the group you want to delete."); w.rings("the group", gChat, "tap here for group info", "group\u2019s name"); w.rings("its page", gInfo, "Settings")
        w.says("Settings", gSets, "Scroll down to find ${q("Leave group")}.", look = "Leave group"); w.rings("its end", gLow, "Leave group"); w.rings("sure?", gSure, "Leave and delete for me", "If you are sure")
        w.says("busy", x("Removing\u2026|Please wait a moment"), "One moment"); w.rings("sure?", gDel, "Delete group", "If you are sure"); w.ends("gone", chats, "gone from your phone")
        assertEquals("a group of one", "1", w.mem["size"])
        // The rest of what happened to him: pressed and held, the three dots
        val b = Walk("wa_delete_group"); b.rings("held", heldChat, "Done", "tap the group once"); b.says("the three dots", gMenu, "not in this menu")
        // Exit on other phones; others stay in the group; leaving only; never "done" when nothing was tapped
        val e = Walk("wa_delete_group"); e.at(chats); e.rings("exit", x("Exit \"\u2026\" group?") + t("Cancel|Exit group|Exit and delete for me"), "Exit and delete for me"); 
        val m = Walk("wa_delete_group"); m.at(gInfo.map { it.replace("1 member", "24 members") }); m.at(gDel); m.ends("gone", chats, "The other members still have it.")
        val l = Walk("wa_delete_group", "How do I leave a WhatsApp group"); l.says("the chats", chats, "you want to leave"); l.rings("sure?", gSure, "Leave group"); l.ends("left", t("Back") + x("You're no longer a member of this group") + t("Clear chat|Delete group"), "left the group")
        val c = Walk("wa_delete_group"); c.at(chats); c.at(gLow); c.says("they went back", chats, "Tap the group you want to delete.")
        assertNull("a chat's box is not a group's", Walk("wa_delete_group").at(x("Delete this chat?") + t("Cancel|Delete chat")))
    }

    @Test fun aPictureOnMyStatus() {
        val w = Walk("wa_status"); w.rings("the chats", chats, "Updates"); w.rings("updates", updates, "Add status")
        w.says("the photos", t("Close|Text|Music|Layout|Voice|Camera|Recents|Photo taken on 24 Dec 2026 08:10"), "Tap the photo you want."); w.rings("before it goes", preview, "Send", "24 hours"); w.ends("posted", updates, "24 hours")
        assertFalse(Walk("wa_status").at(updates)!!.done)
    }

    // v0.171, GitHub's phone on a slow day: after "Tap Send" the chat was only half drawn at the first look. It was taken for the list of
    // photos, and the guide began again: "Tap the paperclip…"
    @Test fun aHalfDrawnPageIsNotTheStartAgain() {
        val w = Walk("wa_photo"); w.at(chats); w.at(chat); w.at(t("Document|Camera|Gallery|Audio|Location|Contact|Poll")); w.at(t("Back|Recents|Photo taken on 24 Dec 2026 08:10")); w.rings("before it goes", preview, "Send")
        val half = chat.take(3); assertNull("half a page: look again", w.at(half)); w.ends("sent", chat, "in the chat")
        // it really is the list of photos again (they closed the picture): the second look says so
        val v = Walk("wa_photo"); v.at(chats); v.at(chat); v.at(t("Document|Camera|Gallery|Audio|Location|Contact|Poll")); val list = t("Back|Recents|Photo taken on 24 Dec 2026 08:10"); v.at(list); v.rings("the picture", preview, "Send")
        assertNull(v.at(list)); v.says("the list", list, "Tap the photo or video you want."); v.rings("another one", preview, "Send"); v.ends("sent", chat, "in the chat")
        // a page that never stands still is believed after three looks: never stuck
        val u = Walk("wa_photo"); u.at(chats); u.at(chat); u.at(t("Document|Camera|Gallery|Audio|Location|Contact|Poll")); u.at(list); u.at(preview); for (k in 1..3) assertNull(u.at(list + x("0:0$k"))); assertNotNull(u.at(list + x("0:04")))
    }
    @Test fun deleteAMessage() {
        val w = Walk("wa_delete_msg"); w.says("the chats", chats, "Tap the person or group you want."); w.says("the chat", chat, "Press and hold the message you want to delete.")
        assertTrue("the newest messages are at the bottom: the card goes to the top", w.at(chat)!!.top)
        w.rings("held", held, "Delete", "bin"); w.says("which", x("Delete message?") + t("Delete for everyone|Delete for me|Cancel"), "gone for all of you", "only from your phone"); w.ends("gone", chat, "gone")
        val o = Walk("wa_delete_msg"); o.at(chat); o.at(held); o.rings("too late for everyone", x("Delete message?") + t("Delete for me|Cancel"), "Delete for me", "too late")
        o.rings("no bin", held.filter { it != "Delete [tap]" }, "More options", "three dots")
        w.mem.clear(); w.rings("a whole chat is held", heldChat, "Done", "tap the chat once")
    }

    // ---- the phone ----
    @Test fun aNewContact() {
        val list = t("Search contacts|More options|Create contact|Mum|Chanda"); val form = t("Close|Save|Add picture|First name|Last name|Company|Phone|Email|Label")
        val w = Walk("contact"); w.rings("the list", list, "Create contact", "the +"); w.rings("empty", form, "First name"); w.rings("its box is open", form.map { if (it.startsWith("First")) "First name [typing]" else it }, "First name", "Type the person")
        w.rings("a name", form.map { if (it.startsWith("First")) "Bwalya [typing]" else it }, "Phone", "type the number")
        w.rings("its number box", form.map { if (it.startsWith("First")) "Bwalya [tap]" else if (it.startsWith("Phone")) "Phone [typing]" else it }, "Phone", "Type the phone number.")
        w.rings("a number", form.map { if (it.startsWith("First")) "Bwalya [tap]" else if (it.startsWith("Phone")) "0977 000 000 [typing]" else it }, "Save"); w.ends("saved", t("Navigate up|Edit contact|Call|Text|Bwalya"), "saved")
        // Google's Contacts on GitHub's phone: the little picture beside the boxes is called "Name", with or without a name typed
        val g = Walk("contact"); val icons = x("Name|Phone"); g.rings("empty", icons + form.map { if (it.startsWith("First")) "First name [typing]" else it }, "First name", "Type the person"); g.rings("typed", icons + form.filter { !it.startsWith("First") } + "Bwalya [tap]", "Phone")
        // Boxes whose names stay beside what is typed; the Phone app; a phone that asks where to keep it
        val b = Walk("contact"); b.rings("name", form, "First name"); b.rings("both", form + "Bwalya [typing]", "Phone"); b.rings("both", form + "Bwalya [tap]" + "0977000000 [typing]", "Save")
        Walk("contact").rings("the Phone app", t("Favorites|Contacts|Keypad") + "Recents [selected]", "Contacts"); Walk("contact").says("where", x("Save new contacts to") + t("Device|SIM card|Google"), "Google account")
        Walk("contact").rings("no Google account on the phone", x("Take a minute to add an account that will back up your contacts to Google.") + t("CANCEL|ADD ACCOUNT"), "CANCEL", "on this phone")
        assertFalse(Walk("contact").at(list)!!.done); Walk("contact").says("notifications", x("Allow Contacts to send you notifications?") + t("Allow|Don\u2019t allow"), "Both are fine")
    }

    @Test fun space() {
        val main = x("Settings") + t("Search|Wi-Fi|Bluetooth|Display & Brightness|Sound & Vibration"); val low = t("Battery Lab|Storage|Apps|Security|Privacy|Location"); val page = t("Navigate up") + x("Storage|52 GB used of 64 GB|Apps|31 GB|Videos|12 GB")
        val w = Walk("free_space"); w.says("the start", main, "Scroll down to find ${q("Storage")}.", look = "Storage"); w.rings("further down", low, "Storage"); w.rings("its page", page + t("Free up space"), "Free up space")
        w.ends("what to remove", t("Menu|Search") + x("Junk files|Large files|Duplicate files") + t("Select files"), "only what you do not need")
        val b = Walk("free_space"); b.at(low); b.ends("no such button", page, "fills your phone")
        val s = Walk("free_space"); s.rings("Samsung", x("Settings") + t("Device care|Apps"), "Device care"); s.rings("its page", x("Device care") + t("Battery|Storage|Memory") + x("30 GB / 64 GB"), "Storage")
    }

    @Test fun installAnApp() {
        val home = t("Games|Apps|Search|Books|You|TikTok|Opera Mini"); val box = "Search apps & games [typing]"
        val app = t("Navigate up") + x("TikTok|TikTok Pte. Ltd.|12+") + t("Install|About this app|Data safety")
        val w = Walk("install_app", "Install TikTok from the Play Store"); w.rings("the store", home, "Search"); w.rings("its box", t("Navigate up|Voice search") + box, "Search apps & games", "Type ${q("TikTok")}")
        w.rings("in the list under it", t("Navigate up") + "tikt [typing]" + t("TikTok|TikTok Lite"), "TikTok"); w.says("no list", t("Navigate up") + "tiktok [typing]", "search key")
        w.rings("the results", t("Navigate up|Search") + x("Sponsored") + t("Kwai|Install|TikTok Lite|TikTok - Videos|Install"), "TikTok - Videos"); w.rings("its page", app, "Install", "data")
        w.says("coming", t("Navigate up") + x("TikTok|12% of 98 MB") + t("Cancel|About this app"), "One moment"); w.ends("there", t("Navigate up") + x("TikTok") + t("Uninstall|Open|About this app"), "TikTok", "Open")
        val o = Walk("install_app", "Install TikTok from the Play Store"); o.says("another app", app.map { it.replace("TikTok", "Kwai") }, "Check the name"); o.says("nor its Lite", app.filter { !it.startsWith("TikTok ") } + x("TikTok Lite"), "Check the name")
        val s = Walk("install_app", "Install Candy Crush from the Play Store"); s.rings("a longer name", app.map { it.replace("TikTok", "Candy Crush Saga") }, "Install"); s.at(t("Navigate up") + "candy crush [typing]")
        s.says("not sure which", t("Navigate up|Search|Candy Crush Saga|Candy Crush Soda"), "Find ${q("Candy Crush")}")
        val a = Walk("install_app"); a.at(home); a.rings("any app", t("Navigate up") + box, "Search apps & games", "the name of the app"); a.at(t("Navigate up") + "ludo [typing]"); a.says("the results", t("Navigate up|Search|Ludo King|Install|Ludo Club|Install"), "Tap the app you want")
        a.rings("a card is not needed", x("Add a payment method") + t("Add card|Skip"), "Skip", "do not need a card")
    }

    @Test fun updateAnApp() {
        val home = t("Games|Apps|Search|Books|Account and settings"); val menu = t("Manage apps & device|Notifications & offers|Payments & subscriptions|Play Protect")
        val over = t("Navigate up") + "Overview [selected]" + t("Manage") + x("Manage apps & device|Updates available") + t("Update all|See details") + x("Storage"); val list = t("Navigate up") + x("Updates available") + t("Update all|WhatsApp Messenger|Update|Facebook|Update")
        val w = Walk("update_app"); w.rings("the store", home, "Account and settings", "round picture"); w.rings("its menu", menu, "Manage apps & device"); w.rings("overview", over, "See details")
        w.says("the list", list, "beside the app you want", "a lot of data"); w.ends("coming", t("Navigate up") + x("Facebook|Pending\u2026"), "updating now"); 
        val n = Walk("update_app", "Update WhatsApp in the Play Store"); n.at(home); n.rings("the list", list, "Update", "beside ${q("WhatsApp Messenger")}"); n.says("not in it", list.filter { !it.startsWith("WhatsApp") }, "up to date")
        Walk("update_app").ends("nothing to do", t("Navigate up") + x("All apps up to date") + t("Manage"), "up to date")
    }

    // ---- what they ask for ----
    @Test fun theRightTask() {
        val yes = mapOf(
            "wa_photo" to listOf("How do I send a photo on WhatsApp", "send a picture to my sister on whatsapp", "Share a video on WhatsApp", "I want to send a photo in a WhatsApp group"),
            "wa_voice" to listOf("Send a voice note", "how to send a voice message on WhatsApp", "record a voice note on whatsapp"),
            "wa_call" to listOf("How do I make a video call on WhatsApp", "call my brother on WhatsApp", "make a WhatsApp call"),
            "wa_new_group" to listOf("How do I make a WhatsApp group for parents?", "create a new group on whatsapp", "Start a WhatsApp group"),
            "wa_delete_group" to listOf("Delete a WhatsApp group for parents", "How do I leave a WhatsApp group", "exit whatsapp group"),
            "wa_status" to listOf("Post a picture on my WhatsApp status", "put a photo on whatsapp status", "How do I upload a video to my WhatsApp status"),
            "wa_delete_msg" to listOf("Delete a message I sent on WhatsApp", "unsend a whatsapp message", "How do I delete a WhatsApp message for everyone"),
            "contact" to listOf("Save a new contact", "How do I save a number", "add a contact", "save someone's number"),
            "free_space" to listOf("Free up space on my phone", "my phone is full", "clear storage", "Not enough storage"),
            "install_app" to listOf("Install TikTok from the Play Store", "How do I install an app", "download an app", "install apps from play store"),
            "update_app" to listOf("Update WhatsApp in the Play Store", "update my apps", "How do I update an app", "update whatsapp"))
        for ((id, texts) in yes) for (s in texts) assertEquals(s, id, Roads.pick(s))
        val no = listOf("", "hello", "What is WhatsApp?", "Someone sent me a photo on WhatsApp, how do I save it", "How do I save a WhatsApp photo", "stop WhatsApp saving photos", "Send a photo to my sister by email", "send money on whatsapp",
            "Remove someone from a WhatsApp group", "Add my cousin to a WhatsApp group", "Mute a noisy WhatsApp group", "See who is in a WhatsApp group", "delete a photo in a WhatsApp group", "Delete my WhatsApp account", "Delete all messages in a WhatsApp chat",
            "recover a deleted WhatsApp message", "Hide my WhatsApp status from someone", "who viewed my whatsapp status", "Delete my WhatsApp status", "record a WhatsApp call", "WhatsApp call not working", "listen to a voice note", "Delete a group in Telegram",
            "How much storage is left", "check my phone storage", "free up space in Gmail", "WhatsApp is full, free up space", "Block a number", "Change my number", "Send my contact to a friend", "Update my phone", "update my status", "Update my WhatsApp status text",
            "Install a new battery", "make a call", "Save my document", "Set up a group call on WhatsApp", "Send a WhatsApp voice note to my email", "How do I send a document on WhatsApp")
        for (s in no) assertNull("$s: ${Roads.pick(s)}", Roads.pick(s))
        assertEquals("TikTok", Roads.appIn("Install TikTok from the Play Store")); assertNull(Roads.appIn("Install an app from the Play Store")); assertNull(Roads.appIn("Update my apps in the Play Store"))
        // Every guide's own goal comes back to it (the tile and the words are the same task)
        for (r in Roads.all) assertEquals(r.id, Roads.pick(r.goal))
    }

    @Test fun theAppOnThisPhone() {
        val apps = listOf("WhatsApp" to "com.whatsapp", "WA Business" to "com.whatsapp.w4b", "Play Store" to "com.android.vending", "Settings" to "com.android.settings", "Contacts" to "com.sh.contacts", "Phone" to "com.sh.dialer")
        assertEquals("com.whatsapp", Roads.app(Roads.WHATSAPP, "Make a WhatsApp group", apps)!!.second); assertEquals("com.whatsapp.w4b", Roads.app(Roads.WHATSAPP, "Make a WhatsApp Business group", apps)!!.second)
        assertEquals("com.whatsapp.w4b", Roads.app(Roads.WHATSAPP, "x", apps.drop(1))!!.second); assertNull(Roads.app(Roads.WHATSAPP, "x", apps.drop(2)))
        assertEquals("com.sh.contacts", Roads.app(Roads.CONTACTS, "x", apps)!!.second); assertEquals("com.sh.dialer", Roads.app(Roads.CONTACTS, "x", apps.filter { it.first != "Contacts" })!!.second)
        for (r in Roads.all) assertNotNull(r.id, Roads.app(r.app, r.goal, apps))
        assertTrue(Roads.needsNet("wa_photo") && Roads.needsNet("install_app")); assertFalse(Roads.needsNet("contact") || Roads.needsNet("free_space") || Roads.needsNet("wifi") || Roads.needsNet(null))
    }

    // A page that is not known is never guessed at: nothing for the wrong page, and honest words when no helper can look
    @Test fun aPageItDoesNotKnow() {
        for (r in Roads.all) for (page in listOf(x("Something else") + t("OK"), emptyList(), t("Home|Trending|Subscriptions")))
            if (r.id != "update_app") assertNull(r.id, Roads.next(r.id, page, r.goal, HashMap()))
        val l = Roads.lost("wa_photo", 3); assertTrue(l.say, l.say.contains("I do not know this page") && l.say.contains("tap Gallery") && l.say.contains("Go back")); assertNull(l.label)
        for (r in Roads.all) for (i in 0..9) assertTrue(Roads.lost(r.id, i).at in 1..r.plan.size)
        // Never a ring on these, whatever the page: they are not what was asked
        val bad = setOf("export chat", "clear chat", "report group", "block", "report", "create a similar group", "update all", "don\u2019t allow", "add card")
        for (r in Roads.all) for (page in listOf(chats, calls, updates, chat, panel, picker, preview, select, held, heldChat, gChat, gInfo, gMenu, gSets, gLow, gSure, gDel))
            Roads.next(r.id, page, r.goal, HashMap())?.label?.let { assertFalse("${r.id}: $it", it.lowercase() in bad) }
        // Delete buttons only in the guides that delete
        for (r in Roads.all.filter { !it.id.contains("delete") }) for (page in listOf(held, heldChat, gSure, gDel, gLow))
            Roads.next(r.id, page, r.goal, HashMap())?.label?.let { assertFalse("${r.id}: $it", it.contains("delete", true) || it.contains("leave", true)) }
    }

    // "Check this phone" says where a guide lost its way on this phone, in the guide's own words
    @Test fun whatThisPhoneReports() {
        PhoneCheck.runs.clear(); RoadCheck.start("wa_photo"); RoadCheck.found("wa_photo", 2); RoadCheck.found("wa_photo", 3); RoadCheck.lost("wa_photo", 3); RoadCheck.help("wa_photo"); RoadCheck.end("wa_photo", "stopped")
        val r = PhoneCheck.report(mapOf("wa_photo" to "Send a photo on WhatsApp"), "d", "v")
        assertTrue(r, r.contains("PROBLEM Send a photo on WhatsApp") && r.contains("steps found: 1, 2, 3 of 6") && r.contains("Not found: step 4 \u201CTap Gallery\u201D"))
        RoadCheck.start("contact"); for (i in 1..5) RoadCheck.found("contact", i); RoadCheck.end("contact", "finished"); assertTrue(PhoneCheck.ok(PhoneCheck.runs["contact"]!!)); PhoneCheck.runs.clear()
    }

    // With the keyboard open, the card is where it hides less of the box they type in
    @Test fun offTheBoxTheyTypeIn() {
        assertTrue("its place above the keys is on the box", StepNav.cardToTop(268, 296, 110, 106, 207, 6)); assertFalse("a box at the top", StepNav.cardToTop(60, 100, 110, 96, 285, 6))
        assertFalse("in nobody's way", StepNav.cardToTop(230, 250, 90, 96, 305, 6)); assertFalse("both, the lower one less", StepNav.cardToTop(150, 260, 120, 96, 240, 6))
    }

    @Test fun howItIsWritten() {
        assertEquals(11, Roads.all.size); assertEquals(11, Roads.all.map { it.id }.distinct().size)
        for (g in Roads.guides()) { assertTrue(g.steps.size in 3..6); assertTrue(g.title["en"]!!.length <= 28); assertTrue(g.keywords.isEmpty()) }   // found by Roads.pick, never by loose key words
        val src = listOf("src/main/java/zm/screenguide/Roads.kt", "app/src/main/java/zm/screenguide/Roads.kt").map { File(it) }.firstOrNull { it.exists() }?.readText() ?: return
        for (never in listOf("Server.", "java.net", "android.")) assertFalse(never, src.contains("\n$never") || src.contains(" $never"))   // on the phone only
    }
}
