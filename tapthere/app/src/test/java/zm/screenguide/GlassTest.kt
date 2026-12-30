package zm.screenguide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.153: the new look of home and chat, and the useful tasks first (the owner, 22 Dec: no torch among the first ones, "it's
// simple, and some devices, like my tablet, don't have a torch"; "add something like preserve battery, check memory").
class GlassTest {
    private val ids = listOf("torch", "screenshot", "battery_saver", "data_saver", "text_size", "wifi", "bluetooth", "hotspot", "airplane", "storage", "sound", "mobile_data", "location")

    @Test fun usefulTasksFirstTorchLast() {
        val o = Progress.order(ids) { it }
        assertEquals(listOf("hotspot", "battery_saver", "storage", "data_saver", "screenshot", "wifi"), o.take(6))
        assertEquals(listOf("text_size", "bluetooth", "airplane", "sound", "mobile_data", "location", "torch"), o.drop(6))
        assertEquals("hotspot", Progress.next(o, { false }, { false }))   // a new person starts with Hotspot, not the torch
    }

    @Test fun wordsAreEasyToReadOnTheSoftLight() {
        fun over(c: Int, paper: Int): Int { val a = (c ushr 24) / 255.0; return ChatBackground.veil(paper, c, a) }
        for (c in GlowView.colors(false)) assertTrue(ChatBackground.readable(over(c, 0xFFFAF6EF.toInt()), 0xFF1F1A14.toInt(), 0xFF534C45.toInt(), 0xFF145A3D.toInt()))
        for (c in GlowView.colors(true)) assertTrue(ChatBackground.readable(over(c, 0xFF0B0D0F.toInt()), 0xFFF2F4F5.toInt(), 0xFFADB5BA.toInt(), 0xFF18C3DA.toInt()))
        assertTrue(ChatBackground.contrast(0xFFFFFFFF.toInt(), 0xFF145A3D.toInt()) >= 7 && ChatBackground.contrast(0xFFFFFFFF.toInt(), 0xFF0F5560.toInt()) >= 7)   // their own messages
    }

    @Test fun aLongWordStaysWhole() {
        assertTrue(Wide.beside(720, 2f, 1f))                      // his Infinix: 360 dp
        assertTrue(Wide.beside(1200, 1.5f, 1f))                   // a tablet
        assertTrue(!Wide.beside(640, 2f, 1f))                     // 320 dp: "screensh-ot"
        assertTrue(!Wide.beside(720, 2f, 1.3f))                   // big text
    }

    @Test fun theWiring() {
        val m = listOf("src/main/java/zm/screenguide/MainActivity.kt", "app/src/main/java/zm/screenguide/MainActivity.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue(m.contains("private val glowing: Boolean get() = Profile.str(this, \"chat_bg\", \"default\") == \"default\""))   // a chosen colour or photo stays
        assertTrue(m.contains("homeTasks(col, 4)"))
    }
}
