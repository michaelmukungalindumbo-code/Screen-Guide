package zm.screenguide

import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// v0.149 (the owner's phone, 14 Dec): on mobile data ScreenGuide said "Try again", and Chrome could not open Render's own
// website either: "dashboard.render.com refused to connect" (ERR_CONNECTION_REFUSED). GitHub reached the server fine.
// His mobile network refuses Render. The app now also knows the server's relay on Cloudflare: when one address is
// refused, the other is tried, and the one that answered is used first from then on.
class RelayFallbackTest {
    private val saved = Server.addresses
    private val servers = ArrayList<ServerSocket>()
    @After fun restore() { Server.addresses = saved; Server.current = 0; servers.forEach { it.close() } }

    private fun refused(): String { val s = ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress()); val p = s.localPort; s.close(); return "http://127.0.0.1:$p" }
    // A pretend server: answers every request with its name (after waitMs).
    private fun answering(name: String, hits: AtomicInteger, waitMs: Long = 0): String {
        val ss = ServerSocket(0, 8, java.net.InetAddress.getLoopbackAddress()); servers.add(ss)
        Thread {
            while (!ss.isClosed) try {
                ss.accept().use { sock ->
                    val inp = sock.getInputStream().bufferedReader()
                    var len = 0
                    while (true) { val l = inp.readLine() ?: break; if (l.isEmpty()) break; if (l.startsWith("Content-Length:", true)) len = l.substringAfter(":").trim().toInt() }
                    repeat(len) { inp.read() }
                    hits.incrementAndGet(); Thread.sleep(waitMs)
                    val b = name.toByteArray()
                    sock.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
                }
            } catch (e: Exception) {}
        }.apply { isDaemon = true }.start()
        return "http://127.0.0.1:${ss.localPort}"
    }

    @Test fun refusedThenTheRelay() {
        val relayHits = AtomicInteger()
        Server.addresses = listOf(refused(), answering("relay", relayHits)); Server.current = 0
        assertEquals(Pair(200, "relay"), Server.request("GET", "/version", null, "test", quick = true))   // the report: refused
        assertEquals(1, Server.current)                                                                   // remembered
        assertEquals(Pair(200, "relay"), Server.request("GET", "/version", null, "test", quick = true))
        assertEquals(2, relayHits.get())
    }

    @Test fun andBackWhenTheRelayIsRefused() {
        val renderHits = AtomicInteger()
        Server.addresses = listOf(answering("render", renderHits), refused()); Server.current = 1   // e.g. back on Wi-Fi
        assertEquals(Pair(200, "render"), Server.request("GET", "/version", null, "test", quick = true))
        assertEquals(0, Server.current)
    }

    @Test fun aSlowAnswerIsNotSentTwice() {
        // The server may already have acted on it: never sent again, at either address.
        val slowHits = AtomicInteger(); val otherHits = AtomicInteger()
        Server.addresses = listOf(answering("slow", slowHits, waitMs = 8000), answering("other", otherHits)); Server.current = 0
        try { Server.request("POST", "/next", org.json.JSONObject(), "test", quick = true); fail("a timeout") }
        catch (e: java.net.SocketTimeoutException) {}
        assertEquals(1, slowHits.get()); assertEquals(0, otherHits.get()); assertEquals(0, Server.current)
    }

    // 0.9 (30 Dec, MTN and Airtel: "the response time is taking forever"): a network can also be slow, or silent, on one of the two ways
    @Test fun theQuickerWayIsUsed() {
        fun after(want: Int) { val end = System.currentTimeMillis() + 5000; while (Server.current != want && System.currentTimeMillis() < end) Thread.sleep(20); assertEquals(want, Server.current) }
        Server.addresses = listOf(answering("slow", AtomicInteger(), waitMs = 1500), answering("quick", AtomicInteger())); Server.current = 0; Server.raceAgain(); Server.race(); after(1); Thread.sleep(1800); assertEquals("the first one stays", 1, Server.current)
        Server.addresses = listOf(answering("a", AtomicInteger()), refused()); Server.race(); Thread.sleep(500); assertEquals("not again so soon", 1, Server.current); Server.raceAgain(); Server.race(); after(0)
        Server.addresses = listOf(refused(), refused()); Server.raceAgain(); Server.race(); Thread.sleep(500); assertEquals("no network: as it was", 0, Server.current)
    }

    @Test fun theLineIsHeldAsLongAsTheServerHoldsIt() {
        Server.addresses = listOf(answering("held", AtomicInteger(), waitMs = 7000), refused()); Server.current = 0
        assertEquals(Pair(200, "held"), Server.request("POST", "/live/x/screen", org.json.JSONObject(), "test", quick = true, hold = 5))
    }

    @Test fun theRelayAddress() {
        assertTrue(Server.RELAY, Regex("^https://screenguide-relay\\.[a-z0-9-]+\\.workers\\.dev$").matches(Server.RELAY))
        assertEquals(listOf("https://screen-guide-server.onrender.com", Server.RELAY), Server.addresses)
    }
}
