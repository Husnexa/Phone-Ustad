package pk.husnexa.phoneustad.core

import kotlin.math.abs

data class Box(val l: Int, val t: Int, val r: Int, val b: Int) {
    val w get() = r - l
    val h get() = b - t
    fun has(x: Int, y: Int) = x in l until r && y in t until b
    fun near(o: Box, px: Int = 12) =
        abs(l - o.l) <= px && abs(t - o.t) <= px && abs(r - o.r) <= px && abs(b - o.b) <= px
    fun holds(o: Box) = l <= o.l && t <= o.t && r >= o.r && b >= o.b
    fun touches(o: Box) = l < o.r && o.l < r && t < o.b && o.t < b
}

/** One control on screen. There is deliberately no field for its text, only a known [concept]. */
data class UiNode(
    val viewId: String?,
    val concept: Concept?,
    val cls: String,
    val path: List<Int>,
    val box: Box,
    val clickable: Boolean,
    val inList: Boolean,
    /** A key with a number on it. Which one is never kept: it could be part of a phone number. */
    val digit: Boolean = false,
    /** A tab that is open now. Many apps make it unpressable for that time. */
    val open: Boolean = false,
)

/** [nodes] is empty for apps outside the allowed list: their content is never read. */
data class Screen(
    val pkg: String,
    val allowed: Boolean,
    val width: Int,
    val height: Int,
    val nodes: List<UiNode>,
    /** A password field or payment screen: nothing is recorded or shown here. */
    val sensitive: Boolean = false,
    /** The phone itself is asking something, such as "Allow WhatsApp to see photos?". */
    val phoneAsks: Boolean = false,
)

/** Payment controls and screens inside an app are never recorded, shown or read. */
object Private {
    private val names = Regex("payment|purchase|checkout|billing|npci|(^|_)upi(_|$)")
    fun screen(className: String) = names.containsMatchIn(className.lowercase()) || "Upi" in className
    fun id(id: String?) = id != null && names.containsMatchIn(id.lowercase())
}

/** Keys of a dial pad, calculator or clock. Which one was pressed is never kept: it could be part of a phone number. */
object Keys {
    private val names = Regex("(zero|one|two|three|four|five|six|seven|eight|nine|star|pound)|.*(digit|key|num|number|pad|btn|button)_?(\\d|zero|one|two|three|four|five|six|seven|eight|nine|star|pound)")
    /** "7", "2 ABC", "07:00", also after the invisible signs that some right-to-left phones put first. */
    fun label(s: CharSequence): Boolean {
        val t = s.dropWhile { it.category == CharCategory.FORMAT || it.isWhitespace() }
        return t.isNotEmpty() && t.length <= 8 && (t[0].isDigit() || t[0] in "*#+")
    }
    fun id(id: String?) = id != null && names.matches(id.lowercase())
}

/** True when [now] is clearly another screen than [before]; scrolling the same screen does not count. */
fun screenChanged(before: Screen, now: Screen): Boolean {
    fun marks(s: Screen) = s.nodes.filter { !(it.inList && it.concept == null) }.map { Triple(it.viewId, it.concept, it.cls) }.toSet()
    val a = marks(before)
    val b = marks(now)
    if (a.isEmpty() && b.isEmpty()) return false
    return a.intersect(b).size < 0.5 * a.union(b).size
}

enum class Kind { BUTTON, CHOOSE }

/** Several independent clues for finding the same button on another phone. */
data class Clues(
    val viewId: String?,
    val concept: Concept?,
    val cls: String,
    val path: List<Int>,
    val x: Float,
    val y: Float,
)

class Step(val kind: Kind, val clues: Clues?, val voice: ByteArray, val voiceStartMs: Int)

class Guide(val lesson: Lesson, val steps: List<Step>)

/** Everything outside the list, such as the tabs and the buttons around it, is still as it was. */
fun onlyScrolled(old: Screen, new: Screen): Boolean {
    fun around(s: Screen) = s.nodes.filter { !it.inList }.map { listOf(it.viewId, it.concept, it.box, it.open) }.toSet()
    return new.nodes.any { it.inList } && around(old) == around(new)
}
