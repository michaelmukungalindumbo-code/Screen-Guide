package zm.screenguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// v0.181: which link was tapped, when the phone does not say. As Chrome gave it on GitHub's phone (29 Dec), with invented websites.
class TeachWebTest {
    private fun l(w: String, u: String? = null, b: Boolean = false) = TeachWeb.Link(w, u, b)
    private fun p(t: String, u: String = "", vararg l: TeachWeb.Link, picks: List<String> = emptyList()) = TeachWeb.Page(t, u, l.toList(), picks)
    private val results = p("exam results - Search", "google.com/search?q=exam+results&oq=exam", l("E-Statement System", "https://slips.example.org/"), l("Past papers and more", "https://www.google.com/url?sa=t&url=https%3A%2F%2Fpapers.example.org%2Fall%2F&usg=x"),
        l("Images", "https://www.google.com/search?q=exam+results&tbm=isch"), l("Exams Office", "https://www.example.org/news"))

    @Test fun theLinkThatLeadsThere() {
        assertEquals("E-Statement System", TeachWeb.landed(results, p("Results Slip Service", "slips.example.org")))
        assertEquals("through the search engine's own address", "Past papers and more", TeachWeb.landed(results, p("Papers", "papers.example.org/all")))
        assertEquals("it sent them on", "E-Statement System", TeachWeb.landed(results, p("Welcome", "slips.example.org:8000/start?x=1")))
        assertEquals("the bar is out of sight: its title", "Past papers and more", TeachWeb.landed(results, p("Past papers and more | Exams Office")))
        assertNull("nothing leads there", TeachWeb.landed(results, p("Bus times", "bus.example.com/times")))
        val two = p("List", "shop.example.org/list", l("Red shoes", "https://shop.example.org/item?id=1"), l("Blue shoes", "https://shop.example.org/item?id=2"))
        assertEquals("one page for all, and its number tells", "Blue shoes", TeachWeb.landed(two, p("Shoes", "shop.example.org/item?id=2"))); assertNull(TeachWeb.landed(two, p("Shoes", "shop.example.org/item?id=9")))
    }
    @Test fun aButtonHasNoAddress() {
        val form = p("Check results", "slips.example.org/form", l("Search", b = true), l("Help", "https://slips.example.org/help"))
        assertNull(TeachWeb.landed(form, p("Results slip", "slips.example.org/go?n=5"))); assertEquals("Search", TeachWeb.only(form, "android.widget.Button")); assertEquals("Help", TeachWeb.only(form, "android.view.View"))
        assertNull("two of them", TeachWeb.only(p("x", "", l("Save", b = true), l("Send", b = true)), "android.widget.Button"))
        assertEquals(listOf("Search", "Help"), TeachWeb.offer(form))
    }
    @Test fun theSamePage() {
        assertTrue(TeachWeb.same(results, p("exam results - Search", ""))); assertFalse(TeachWeb.same(results, p("Results Slip Service", "slips.example.org")))
        assertFalse("the next search, at the same address", TeachWeb.same(results, p("bus times - Search", "google.com/search?q=bus+times"))); assertTrue("its title counts messages", TeachWeb.same(p("Inbox (1)", "mail.example.org/in"), p("Inbox (2)", "mail.example.org/in")))
        assertTrue(TeachWeb.loading(p("", "slips.example.org"))); assertTrue(TeachWeb.loading(p("slips.example.org/form", "slips.example.org/form"))); assertFalse(TeachWeb.loading(results))
        assertEquals(5, TeachWeb.more(results, p("exam results - Search", "", l("Next page", "https://www.google.com/search?q=exam+results&start=10"))).links.size)
    }
    @Test fun typedAndEntered() {
        assertTrue(TeachWeb.entered(results, "exam results")); assertTrue(TeachWeb.entered(p("exam results - Search"), "Exam results")); assertTrue("an address", TeachWeb.entered(p("Welcome", "www.example.org/home"), "example.org")); assertFalse(TeachWeb.entered(p("Bus times", "bus.example.com"), "exam results"))
        for (t in listOf("google.com/search?q=x", "127.0.0.1:8000/find", "https://a.b.org", "slips.example.org")) assertTrue(t, TeachWeb.isAddress(t)); for (t in listOf("ecz results", "Search or type web address", "9.30", "")) assertFalse(t, TeachWeb.isAddress(t) && t != "9.30")
    }
    @Test fun aDropDownList() {
        assertEquals("CHOOSE A LEVEL" to "LEVEL SEVEN", TeachWeb.picked(listOf("CHOOSE A LEVEL", "2026"), listOf("LEVEL SEVEN", "2026")))
        assertNull(TeachWeb.picked(listOf("A"), listOf("A"))); assertNull(TeachWeb.picked(listOf("A"), listOf("A", "B"))); assertNull(TeachWeb.picked(listOf("A", "B"), listOf("C", "D")))
    }
}
