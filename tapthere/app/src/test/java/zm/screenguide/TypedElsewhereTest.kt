package zm.screenguide

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.144 (the owner's Infinix, 30 Nov, "Update Claude in the Play Store"):
// 1. He was reading a chat in the Claude app (an AI's words, about update cards), and ScreenGuide's card said "Claude
//    needs a newer version. Update it in the Play Store". The words were the chat's, not an error. In AI chat apps and
//    email, as in YouTube and the browser (v0.140), an error card comes only for a pop-up.
// 2. He typed "Pla" in the home screen's search to find the Play Store. Later, on the Play Store's own Search page (he had
//    typed nothing there), the card said "You typed Pla in the search box. Keep typing…". What was typed in one app is
//    never said about another app's box.
class TypedElsewhereTest {
    @Test fun errorCardsInChatsAndMail() {
        assertFalse(StepNav.errorHere("com.anthropic.claude", "android.widget.FrameLayout"))
        assertTrue(StepNav.errorHere("com.anthropic.claude", "android.app.AlertDialog"))
        assertFalse(StepNav.errorHere("com.openai.chatgpt", null))
        assertFalse(StepNav.errorHere("com.google.android.apps.bard", null))
        assertFalse(StepNav.errorHere("com.deepseek.chat", null))
        assertFalse(StepNav.errorHere("ai.x.grok", null))
        assertFalse(StepNav.errorHere("com.google.android.gm", null))
        assertFalse(StepNav.errorHere("com.microsoft.office.outlook", null))
        assertTrue(StepNav.errorHere("com.android.settings", null))        // other apps: as before
        assertTrue(StepNav.errorHere("com.google.android.gms", null))      // not Gmail
    }

    @Test fun typedHere() {
        assertTrue(StepNav.typedHere("com.android.vending", "com.android.vending"))
        assertFalse(StepNav.typedHere("com.transsion.hilauncher", "com.android.vending"))   // the report
        assertFalse(StepNav.typedHere("", "com.android.vending"))
    }

    @Test fun theWiring() {
        val g = listOf("src/main/java/zm/screenguide/GuideService.kt", "app/src/main/java/zm/screenguide/GuideService.kt").map { File(it) }.first { it.exists() }.readText()
        assertTrue(g.contains("typedPkg = e.packageName?.toString() ?: \"\""))
        assertTrue(g.contains("if (typingAt > 0 && !StepNav.typedHere(typedPkg, pkg)) { typingAt = 0L; typedText = \"\" }"))
    }
}
