package zm.screenguide

import java.io.File
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.152: the "My progress" page.
class ProgressTest {
    private val lusaka = TimeZone.getTimeZone("Africa/Lusaka")
    private val now = 1797960600000L   // Tue 22 Dec 2026, 19:30 in Lusaka
    private val hour = 3600000L

    @Test fun theLastSevenDaysTodayLast() {
        val w = Progress.week(mapOf("20261222" to 2, "20261216" to 1, "20261215" to 9), now, lusaka)
        assertEquals(listOf("Wed", "Thu", "Fri", "Sat", "Sun", "Mon", "Tue"), w.map { it.label })
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 2), w.map { it.count })   // the 15th is more than a week ago
        assertEquals(listOf(6), w.indices.filter { w[it].today })
    }

    @Test fun thePhonesOwnDay() {
        assertEquals("20261222", Progress.key(now, lusaka))
        assertEquals("20261223", Progress.key(now + 5 * hour, lusaka))   // 00:30 in Lusaka, still the 22nd in London
    }

    @Test fun oneMoreAndOldDaysDropped() {
        val c = Progress.plusOne(mapOf("20261222" to 2, "20261201" to 1, "20261001" to 5), now, lusaka)
        assertEquals(mapOf("20261222" to 3, "20261201" to 1), c)
        assertEquals(mapOf("20261222" to 1), Progress.plusOne(emptyMap(), now, lusaka))
    }

    @Test fun whatComesNext() {
        val all = listOf("torch", "wifi", "hotspot")
        assertEquals("wifi", Progress.next(all, { it == "torch" }, { false }))
        assertEquals("hotspot", Progress.next(all, { true }, { it != "hotspot" }))   // all learned: one to try alone
        assertNull(Progress.next(all, { true }, { true }))
    }

    @Test fun theWiring() {
        fun src(f: String) = listOf("src/main/java/zm/screenguide/$f", "app/src/main/java/zm/screenguide/$f").map { File(it) }.first { it.exists() }.readText()
        assertTrue(src("GuideService.kt").contains("Stats.inc(this, \"finished\"); Progress.finished(this)"))
        assertTrue(src("MainActivity.kt").contains("Row(\"star\", \"My progress\")"))
        assertTrue(src("Progress.kt").substringAfter("fun finished(").contains("if (Guides.incognito) return"))
        assertEquals(listOf("Menu", "My progress"), Match.selfPath("Open my progress in ScreenGuide"))
    }
}
