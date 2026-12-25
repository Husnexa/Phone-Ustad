package pk.husnexa.phoneustad.core

import kotlin.math.hypot

sealed interface Match {
    data class Found(val node: UiNode, val byId: Boolean, val byName: Boolean) : Match
    data object None : Match
    /** Two or more buttons fit about equally well. We never guess between them. */
    data object Unsure : Match
}

object Matcher {
    private const val CLEAR_LEAD = 12.0

    fun find(clues: Clues, screen: Screen): Match {
        if (!screen.allowed || screen.sensitive) return Match.None
        val ranked = screen.nodes.asSequence()
            .filter { it.clickable && fits(clues, it) }
            .map { it to score(clues, it, screen) }
            .sortedByDescending { it.second }
            .toList()
        val (best, points) = ranked.firstOrNull() ?: return Match.None
        if (ranked.size > 1 && (points - ranked[1].second < CLEAR_LEAD || same(clues, ranked[1].first, best))) {
            // Place on the screen never decides alone. Only a button inside its own frame is the same button.
            val near = ranked.filter { points - it.second < CLEAR_LEAD || same(clues, it.first, best) }.map { it.first }
            val inner = near.minBy { it.box.w.toLong() * it.box.h }
            if (!near.all { it.box.holds(inner.box) }) return Match.Unsure
            return Match.Found(inner, sameId(clues, inner), sameName(clues, inner))
        }
        return Match.Found(best, sameId(clues, best), sameName(clues, best))
    }

    /**
     * The id or the known name must agree and the name must not contradict. Class, place in the tree and
     * screen position never prove anything by themselves, because that could point at a wrong button.
     */
    fun fits(clues: Clues, n: UiNode): Boolean {
        if (clues.concept != null && n.concept != null && clues.concept != n.concept) return false
        if (n.digit || n.inList && n.concept == null || Private.id(n.viewId)) return false
        return sameId(clues, n) || sameName(clues, n)
    }

    private fun same(c: Clues, a: UiNode, b: UiNode) = sameId(c, a) == sameId(c, b) && sameName(c, a) == sameName(c, b)
    private fun sameId(c: Clues, n: UiNode) = c.viewId != null && c.viewId == n.viewId
    private fun sameName(c: Clues, n: UiNode) = c.concept != null && c.concept == n.concept

    private fun score(c: Clues, n: UiNode, s: Screen): Double {
        var p = 0.0
        if (sameId(c, n)) p += 60
        if (sameName(c, n)) p += 50
        if (c.cls == n.cls) p += 5
        val common = c.path.zip(n.path).takeWhile { it.first == it.second }.size
        p += 5.0 * common / maxOf(c.path.size, n.path.size, 1)
        val away = hypot(
            c.x - (n.box.l + n.box.r) / 2.0 / s.width,
            c.y - (n.box.t + n.box.b) / 2.0 / s.height,
        )
        return p + 15 * (1 - away).coerceAtLeast(0.0)
    }
}
