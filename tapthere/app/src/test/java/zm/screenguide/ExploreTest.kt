package zm.screenguide

import org.junit.Assert.*
import org.junit.Test
import java.io.File

// v0.169 (the owner, 28 Dec: "something like a gallery, or explore more, add multiple offline tasks")
class ExploreTest {
    private fun src(n: String): String = listOf("src/main/$n", "app/src/main/$n").map { File(it) }.first { it.exists() }.readText()
    private val basics = Regex("\"id\": *\"([a-z_]+)\"").findAll(src("assets/guides.json")).map { it.groupValues[1] }.filter { it != "find" }.toList()
    private val titles = Regex("\"id\": *\"([a-z_]+)\"[^}]*?\"title\":\\s*\\{\\s*\"en\":\\s*\"([^\"]+)\"", RegexOption.DOT_MATCHES_ALL).findAll(src("assets/guides.json")).associate { it.groupValues[1] to it.groupValues[2] }
    private fun title(id: String) = Roads.byId(id)?.title ?: titles[id] ?: id
    private fun find(q: String) = Explore.search(q, ::title)

    @Test fun everyTaskIsThereOnce() {
        val shown = Explore.groups.flatMap { it.tasks.toList() }
        assertEquals("twice: ${shown.groupBy { it }.filter { it.value.size > 1 }.keys}", shown.size, shown.toSet().size)
        assertEquals((basics + Roads.all.map { it.id } + RoadsMore.all.map { it.id }).sorted(), shown.sorted())
        assertTrue("${shown.size}", shown.size >= 70); assertTrue(Explore.popular.all { it in shown }); assertEquals(Explore.popular.size, Explore.popular.toSet().size)
        for (g in Explore.groups) { assertTrue(g.name, g.name.length <= 20 && g.about.length <= 26 && g.tasks.size >= 5); assertSame(g, Explore.group(g.id)) }
        assertEquals("Learn your phone keeps its own lessons", 11, Roads.guides().size)
    }
    @Test fun everyTaskIsWellMade() {
        for (r in RoadsMore.all) {
            assertTrue("${r.id}: ${r.title}", r.title.length <= 29); assertTrue(r.id, r.about.length <= 32 && r.plan.size in 2..7); assertTrue(r.id, r.plan[0].startsWith("Open "))
            assertNull(r.id, Roads.all.firstOrNull { it.id == r.id || it.title == r.title }); assertTrue(r.id, r.pages.all { it.startsWith("android.") })
        }
        assertEquals(RoadsMore.all.size, RoadsMore.all.map { it.title }.toSet().size)
        for (id in Explore.groups.flatMap { it.tasks.toList() }) assertTrue("no words under $id", Explore.about(id).isNotEmpty())
        val drawn = src("java/zm/screenguide/MainActivity.kt").substringAfter("class IconView(")
        for (k in RoadsMore.all.map { Roads.icon(it.id) } + Explore.groups.map { it.icon }) assertTrue("no picture \"$k\"", drawn.contains("\"$k\" ->") || drawn.contains("\"$k\", \"") || drawn.contains(", \"$k\" ->"))
        // a task never has the name of a picture used elsewhere: Roads.icon would change that picture
        for (r in RoadsMore.all) assertTrue(r.id, Roads.icon(r.id) == r.id || !drawn.contains("            \"${r.id}\" ->"))
        val apps = listOf("com.whatsapp", "com.android.vending", "com.android.settings", "com.google.android.youtube", "com.android.chrome", "com.google.android.gm", "com.google.android.apps.docs", "com.google.android.apps.photos",
            "com.google.android.apps.maps", "com.facebook.katana").map { it to it } + listOf("Messages" to "x.sms", "Phone" to "x.phone", "Clock" to "x.clock")
        for (r in RoadsMore.all) { assertNotNull(r.id, Roads.app(r.app, r.goal, apps)); assertNull(r.id, Roads.app(r.app, r.goal, emptyList())) }
        assertTrue(Roads.needsNet("web_search") && Roads.needsNet("wa_doc")); assertFalse(Roads.needsNet("sms") || Roads.needsNet("dark") || Roads.needsNet("alarm") || Roads.needsNet(null))
    }
    @Test fun theSearchFindsThem() {
        val want = mapOf("photo" to "wa_photo", "block" to "wa_block", "data" to "data_apps", "cv" to "wa_doc", "pdf" to "scan", "blue ticks" to "wa_ticks", "dp" to "wa_picture", "alarm" to "alarm", "full" to "free_space",
            "small words" to "text_size", "How do I block a number on WhatsApp" to "wa_block", "recover deleted photos" to "photo_back", "earphones" to "bt_speaker", "directions" to "maps_place", "voice note" to "wa_voice", "wake up" to "alarm",
            "facebook" to "fb_photo", "hacked" to "wa_linked", "dark" to "dark", "send my location" to "wa_location", "gmail" to "email", "youtube" to "yt_watch", "sms" to "sms")
        for ((q, id) in want) assertTrue("$q: ${find(q)}", id in find(q).take(5))
        assertEquals("wa_block", find("How do I block a number on WhatsApp").first()); assertEquals("web_history", find("delete browsing history").first())
        assertTrue(find("").isEmpty() && find("how do I").isEmpty() && find("zebra").isEmpty() && find("photo zebra").isEmpty())
        assertTrue(find("wha").size >= 15)   // while they type
    }

    // Their own words in the chat start the free task; what is only near one still goes to the helper
    @Test fun theChatFindsThem() {
        val yes = mapOf(
            "wa_text" to listOf("How do I send a message on WhatsApp", "write a WhatsApp message"), "wa_doc" to listOf("How do I send my CV on WhatsApp?", "share a pdf on whatsapp"), "wa_location" to listOf("Send my location to a friend on WhatsApp"),
            "wa_forward" to listOf("Forward a message to my brother on WhatsApp"), "wa_add" to listOf("Add my cousin to a WhatsApp group"), "wa_picture" to listOf("Change my WhatsApp profile picture", "change my dp on whatsapp"),
            "wa_block" to listOf("Block a number on WhatsApp"), "wa_mute" to listOf("Mute a noisy WhatsApp group"), "wa_groups" to listOf("Stop people adding me to WhatsApp groups"), "wa_seen" to listOf("Hide when I was last online on WhatsApp"),
            "wa_ticks" to listOf("Turn off the blue ticks on WhatsApp"), "wa_linked" to listOf("Is someone reading my WhatsApp"), "wa_data" to listOf("Make WhatsApp use less data"), "wa_backup" to listOf("Back up my WhatsApp chats"),
            "wa_big" to listOf("Make the words on WhatsApp bigger"), "data_apps" to listOf("Which app is using up my data?"), "app_data" to listOf("Stop an app from using my data"), "play_auto" to listOf("Stop apps updating by themselves", "turn off auto update"),
            "yt_data" to listOf("Make YouTube use less data"), "yt_watch" to listOf("Watch a video on YouTube", "search on YouTube"), "yt_upload" to listOf("Upload a video in the YouTube app", "How do I upload content on YouTube"),
            "web_history" to listOf("Delete my Chrome browsing history"), "web_save" to listOf("Save this web page so I can read it offline"), "web_search" to listOf("How do I search on Google"), "maps_place" to listOf("Find a clinic near me on Google Maps"),
            "email" to listOf("How do I send an email"), "email_file" to listOf("Send my CV as an attachment in the Gmail app"), "scan" to listOf("Scan a document with the Drive app", "How do I scan a document on my phone"), "sms" to listOf("Send an SMS"),
            "alarm" to listOf("Set an alarm for 5 in the morning"), "photos_backup" to listOf("How do I back up my photos?", "Turn on backup in the Photos app"), "photo_back" to listOf("Get back a photo I deleted in Google Photos", "recover deleted photos"),
            "fb_photo" to listOf("Post a photo on Facebook"), "fb_picture" to listOf("Change my Facebook profile picture"), "block_call" to listOf("Block a number that keeps calling me"), "app_perm" to listOf("Stop an app from using my camera"),
            "app_quiet" to listOf("Stop an app from sending notifications"), "quiet" to listOf("Turn on Do Not Disturb in Settings"), "dark" to listOf("turn on dark mode"), "timeout" to listOf("My screen goes off too fast"), "wallpaper" to listOf("Change my wallpaper"),
            "ringtone" to listOf("Change my ringtone"), "uninstall" to listOf("Uninstall an app I do not want", "delete an app"), "stop_app" to listOf("force stop an app"), "bt_speaker" to listOf("Connect my Bluetooth speaker"), "time" to listOf("Fix the wrong time on my phone"),
            "phone_update" to listOf("Update the software on my phone"), "model" to listOf("Find the model of my phone"), "battery_apps" to listOf("see which app is using my battery"))
        for ((id, l) in yes) for (s in l) assertEquals(s, id, Roads.choose(s))
        assertEquals("every one can be asked for", RoadsMore.all.map { it.id }.sorted(), yes.keys.sorted())
        for (r in RoadsMore.all) assertEquals(r.goal, r.id, Roads.choose(r.goal).let { if (it == "email" && r.id == "email_file") "email_file" else it })
        val no = listOf("Unblock someone on WhatsApp", "Has she blocked me on WhatsApp", "What is a hotspot?", "Delete my WhatsApp account", "Send money to my sister", "Turn off dark mode", "Schedule an email", "Delete my alarm", "Recover my WhatsApp messages",
            "Use WhatsApp on my computer", "Change my Facebook password", "Log out of Facebook", "Move all my photos to a new phone", "How do I print a document from Drive", "Save a YouTube video to watch without internet", "Delete my YouTube history",
            "Change the language of my phone", "Stop all notifications on the lock screen", "Remove someone from a WhatsApp group", "Tell me a story", "hello", "", "Update WhatsApp groups", "Find a file I downloaded", "Turn off my 6:30 alarm", "Set a timer for 10 minutes")
        for (s in no) assertNull("$s: ${Roads.choose(s)}", Roads.choose(s))
    }

    // The owner, 28 Dec: "add a search bar for offline tasks and shared tasks so that I can easily find them"
    @Test fun sharedTasksAreFoundByTheirNames() {
        val t = "How to scan documents using Google drive"
        for (q in listOf("scan", "drive", "SCAN a document", "how to scan", "goo", "sc", "scanning documents")) assertTrue(q, Explore.finds(q, t))
        for (q in listOf("whatsapp", "scan photo", "", "  ", "x")) assertFalse(q, Explore.finds(q, t))
        assertTrue("by its maker too", Explore.finds("mutale", t, "Mutale · Infinix phone")); assertFalse(Explore.enough("s ")); assertTrue(Explore.enough("sc"))
        assertTrue("two letters find offline tasks", "scan" in find("sc")); assertTrue("wa_photo" in find("ph"))
    }
}
