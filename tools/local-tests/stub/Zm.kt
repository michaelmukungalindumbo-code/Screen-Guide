package zm.screenguide
class Step(val match: List<String>, val say: Map<String, String>, val audio: String?, val toggle: Boolean = false, val skipIn: String? = null, val titles: List<String>? = null,
           val app: String? = null, val icon: Boolean = false,
           val web: String? = null)   // v0.182: the address of the website's page this step was taught on (TeachWeb.direct); a guide keeps it at one step: the one it opens at
// about: one short line on why it matters ("For when the power goes off"). shade: done in the pull-down panel at the top.
class Guide(val id: String, val title: Map<String, String>, val done: Map<String, String>, val steps: List<Step>, val keywords: List<String>, val doneWhen: String? = null, val hint: Map<String, String>? = null, val by: String? = null,
            val about: Map<String, String>? = null, val shade: Boolean = false,
            val placed: Boolean = false)   // v0.161: where its steps belong was worked out here (Teach.placed), not recorded
object Guides { var ownTap: String? = null; var lang = "en"; val straight = mapOf<String, List<String>>() }
object Teach { const val ASK = "?"; const val HOME = "home"; const val INSIDE = "inside"; fun homeLike(p: String?, h: Boolean) = h; fun typedThenTap(say: String?) = false }
