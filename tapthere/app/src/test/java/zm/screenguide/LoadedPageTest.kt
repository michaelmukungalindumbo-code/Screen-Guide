package zm.screenguide

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.151 (the owner's phone, 14 Dec, "How do I upload content on YouTube"): after "Tap Next", YouTube's "Add details" page
// was still loading when the helper was asked (a title, a back arrow, a spinner). It said "The page is loading. Wait a
// moment, then tap Next if it appears." The page came, but that step stayed: 9 new words were not "a new screen" (10
// were needed). A screen of a few words grows into a new one with fewer.
class LoadedPageTest {
    private val loading = setOf("Navigate up", "Add details")
    private val loaded = loading + setOf("Caption your Short", "…", "@…", "Visibility", "Unlisted", "Select audience", "Show more",
        "Regardless of your location, you're legally required to comply with the Children's Online Privacy Protection Act")

    @Test fun theLoadedPageIsANewScreen() {
        assertFalse(StepNav.sameWords(loading, loaded))                                   // the report: was "the same"
        assertFalse(StepNav.sameWords(setOf("Add details"), setOf("Add details", "Visibility", "Unlisted", "Show more")))
    }

    @Test fun smallChangesAreStillTheSameScreen() {
        assertTrue(StepNav.sameWords(loading, loading + setOf("Retry")))                  // one more word
        assertTrue(StepNav.sameWords(loading, loading + setOf("Retry", "Cancel")))        // two
        // a big screen with a few changes, as before (#116 still needs 10 new words on a screen of 10 or more)
        val big = (1..12).map { "w$it" }.toSet()
        assertTrue(StepNav.sameWords(big, big + (1..9).map { "n$it" }))
        assertFalse(StepNav.sameWords(big, big + (1..12).map { "n$it" }))
    }
}
