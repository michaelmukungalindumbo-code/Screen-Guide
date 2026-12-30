package zm.screenguide

// v0.156 (the owner's Infinix, 23 Dec): he tapped YouTube, YouTube filled the screen, and the ring for its icon stayed on
// top of a video for 2 seconds. An app that is starting shows an old picture of itself first, and tells other apps that
// it is open only once it is ready. The phone itself knows sooner: the window with the ring loses the focus, and nobody
// has it until the new app is ready. Then the ring goes, for at most MAX_MS (a phone that never gives the focus back must
// not lose its ring). Only for a window that had the focus before: some phones never say who has it.
// Another window with the focus (the new app is ready, or this app's own menu or pop-up): look at the screen again, once.
class RingWindow {
    private var had = -1
    private var since = 0L
    fun look(id: Int, focused: List<Int>, now: Long): Int {
        if (id < 0) return HERE
        if (id in focused) { had = id; since = 0L; return HERE }
        if (had != id) return HERE
        if (focused.isNotEmpty()) { had = -1; since = 0L; return OTHER }
        if (since == 0L) since = now
        return if (now - since < MAX_MS) OPENING else HERE
    }
    companion object { const val HERE = 0; const val OPENING = 1; const val OTHER = 2; const val MAX_MS = 4000L; const val AGAIN_MS = 250L }
}
