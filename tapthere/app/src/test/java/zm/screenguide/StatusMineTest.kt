package zm.screenguide

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.128 (the owner, 25 Nov, after posting "How to use the past papers app" to Status): "what if I want to confirm that it
// actually works, why can't I click on it". Tapping your own post offered only "Remove it from Status". Now it also offers
// "Try it as others see it": the steps come back from the server, exactly as another phone gets them, and start at once.
// It is not counted as a get (the server never counts the maker) and not kept a second time on this phone.
class StatusMineTest {
    private fun src(n: String) = listOf("src/main/java/zm/screenguide/$n", "app/src/main/java/zm/screenguide/$n").map { File(it) }.first { it.exists() }.readText()

    @Test fun yourOwnPostCanBeTried() {
        val m = src("MainActivity.kt")
        val mine = m.substringAfter("private fun myStatus(m: Status.Item)").substringBefore("private fun showGot(")
        assertTrue(mine.contains("Row(\"play\", \"Try it as others see it\") { tryMine(m) }"))
        assertTrue(mine.indexOf("Try it as others see it") < mine.indexOf("Remove it from Shared tasks"))   // trying first, removing last
        val tryIt = m.substringAfter("private fun tryMine(m: Status.Item)").substringBefore("private fun showGot(")
        assertTrue(tryIt.contains("Server.statusGet(m.id, Server.installId(this))"))   // the posted copy, from the server
        assertTrue(tryIt.contains("Recipes.fromServer(it, \"shared\")"))
        assertTrue(tryIt.contains("start(g)"))
        assertFalse(tryIt.contains("Recipes.save("))                                     // not kept a second time
    }
}

// v0.129 (the owner, 25 Nov, a picture of the Chats panel: "This feature should be found here"): Shared tasks was in the Chats panel and in
// the ⋮ menu. v0.170 (the owner, 28 Dec, pictures of both, "Menu"): one place, the ⋮ menu, beside Learn your phone.
class StatusInTheMenuTest {
    @Test fun statusIsInTheMenu() {
        val m = listOf("src/main/java/zm/screenguide/MainActivity.kt", "app/src/main/java/zm/screenguide/MainActivity.kt").map { File(it) }.first { it.exists() }.readText()
        val menu = m.substringAfter("private fun showMenu()").substringBefore("menuSheet(rows)")
        val learn = menu.indexOf("\"Learn your phone\""); val status = menu.indexOf("Row(\"play\", \"Shared tasks\") { showStatus() }")
        assertTrue(learn > 0 && status > learn)
        assertFalse(m.substringAfter("private fun showChats()").substringBefore("private fun showMenu()").contains("showStatus()"))
    }
}
