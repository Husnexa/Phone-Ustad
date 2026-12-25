package pk.husnexa.phoneustad.core

/** What the parent should see now. */
sealed interface Show {
    data object Searching : Show
    data class Point(val box: Box) : Show
    data object Choose : Show
    data object NotFound : Show
    /** It was shown, the screen was touched and it is gone, but no tap was reported: ask, do not guess. */
    data object AskDone : Show
    data object OtherApp : Show
    /** A question from the phone itself, such as a permission. */
    data object PhoneAsks : Show
    data object Private : Show
    data object Finished : Show
}

enum class How { WAITING, TAPPED, SCREEN_CHANGED, SAID_DONE }

/** For the test report only: how each step went, without anything personal. */
class StepReport(var byId: Boolean = false, var byName: Boolean = false, var how: How = How.WAITING, var lostOnce: Boolean = false, var reached: Boolean = false)

/**
 * Playback rules without any Android code. It only watches and advances; it has no way to press anything.
 */
class Player(private val guide: Guide) {
    var index = 0; private set
    var show: Show = Show.Searching; private set
    val report = guide.steps.map { StepReport() }

    private var searchingSince = -1L
    private var awaySince = -1L
    private var chooseScreen: Screen? = null
    private var leftListSince = -1L
    private var lastScreen: Screen? = null
    private var lastBox: Box? = null
    private var touchedAfterShown = false
    private var nextSeen = 0
    private var openSeen = 0
    private var laterSeen = 0
    private var laterIndex: Int? = null
    private var thereAtStart: Set<Int>? = null // later buttons already on screen when this step began

    private val step get() = guide.steps[index]

    fun onScreen(s: Screen?, now: Long) {
        if (show == Show.Finished) return
        if (searchingSince < 0) searchingSince = now
        report[index].reached = true
        if (s == null || !s.allowed) {
            lastBox = null
            // Short gaps between two screens are normal; do not alarm the parent for them.
            if (awaySince < 0) awaySince = now
            show = when {
                s?.phoneAsks == true && now - awaySince > ASKS_MS -> Show.PhoneAsks
                now - awaySince > OTHER_APP_MS -> Show.OtherApp
                else -> Show.Searching
            }
            return
        }
        // Back after a while: look afresh, instead of saying at once that the button is missing.
        if (awaySince >= 0 && now - awaySince > OTHER_APP_MS) searchingSince = now
        awaySince = -1
        if (s.sensitive) { lastBox = null; show = Show.Private; return }

        fun onScreen(i: Int) = guide.steps.getOrNull(i)?.clues?.let { Matcher.find(it, s) is Match.Found } ?: false
        val old = thereAtStart ?: (index + 1..guide.steps.lastIndex).filter { onScreen(it) }.toSet().also { thereAtStart = it }
        val next = index + 1 !in old && onScreen(index + 1)
        nextSeen = if (next) nextSeen + 1 else 0

        val waited = now - searchingSince
        val clues = step.clues
        if (clues == null) {
            if (nextSeen >= 2) { advance(How.SCREEN_CHANGED); return }
            // A choice that was not reported: the screen touched last is gone. Ask, do not guess.
            val gone = chooseScreen?.let { screenChanged(it, s) } == true
            if (!gone) leftListSince = -1 else if (leftListSince < 0) leftListSince = now
            show = if (gone && now - leftListSince > ASK_MS) Show.AskDone else Show.Choose
            lastScreen = s
            return
        }
        val m = Matcher.find(clues, s)
        // The tab of this step is open already, because the app came back where it was left.
        val open = s.nodes.any { it.open && Matcher.fits(clues, it) && (m !is Match.Found || m.node == it) }
        openSeen = if (open) openSeen + 1 else 0
        if (openSeen >= 3) {
            // The last step is still shown and spoken, or the guide would end without a word. Any touch then ends it.
            if (index < guide.steps.lastIndex || touchedAfterShown) { advance(How.SCREEN_CHANGED); return }
            show = Show.Point(s.nodes.first { it.open && Matcher.fits(clues, it) }.box)
            searchingSince = now
            return
        }
        when (m) {
            is Match.Found -> {
                // Wait until it stands still, so a sliding menu is never pointed at too early.
                if (lastBox?.near(m.node.box) == true) {
                    show = Show.Point(m.node.box)
                    searchingSince = now
                    report[index].byId = m.byId
                    report[index].byName = m.byName
                } else if (show is Show.Point) {
                    show = Show.Searching
                }
                lastBox = m.node.box
            }
            else -> {
                val wasShown = lastBox != null || touchedAfterShown
                lastBox = null
                // Some screens do not report taps. Then: it was shown, a finger touched the screen, it is
                // gone and the next step's button is here.
                if (wasShown && touchedAfterShown && nextSeen >= 2) { advance(How.SCREEN_CHANGED); return }
                if (touchedAfterShown && waited > ASK_MS) {
                    show = Show.AskDone
                    // They went on without answering: join them where a later button is now on screen.
                    val later = (index + 1..guide.steps.lastIndex).firstOrNull { it !in old && onScreen(it) }
                    laterSeen = if (later != null && later == laterIndex) laterSeen + 1 else 0
                    laterIndex = later
                    if (later != null && laterSeen >= 2) while (index < later) advance(How.SCREEN_CHANGED)
                    return
                }
                show = if (waited > NOT_FOUND_MS) Show.NotFound.also { report[index].lostOnce = true } else Show.Searching
            }
        }
    }

    /** A tap reported by the other app. Returns true when it completed the current step. */
    fun onTap(tapped: UiNode): Boolean {
        if (wentOn { it == tapped || it.box.near(tapped.box) && it.viewId == tapped.viewId }) return true
        val right = when (val now = show) {
            Show.Choose -> tapped.inList && tapped.concept == null && !tapped.digit
            is Show.Point -> Matcher.fits(step.clues!!, tapped) && tapped.box.touches(now.box)
            // The tap can arrive just after the button has slid away.
            Show.Searching -> step.clues?.let { Matcher.fits(it, tapped) } == true && report[index].let { it.byId || it.byName }
            else -> false
        }
        if (right) advance(How.TAPPED)
        return right
    }

    /** A tap whose button was already gone: only its known name is left. */
    fun onNamedTap(name: Concept): Boolean {
        if (wentOn { it.concept == name }) return true
        val right = step.clues?.concept == name && (show is Show.Point || touchedAfterShown)
        if (right) advance(How.TAPPED)
        return right
    }

    /** Their own part, such as dialling, is done when they press the button of the step after it, which was there all along. */
    private fun wentOn(isIt: (UiNode) -> Boolean): Boolean {
        if (step.clues != null || show != Show.Choose && show != Show.AskDone) return false
        val next = guide.steps.getOrNull(index + 1)?.clues ?: return false
        val m = lastScreen?.let { Matcher.find(next, it) } as? Match.Found ?: return false
        if (!isIt(m.node)) return false
        advance(How.SAID_DONE)
        advance(How.TAPPED)
        return true
    }

    /** A finger touched somewhere outside our own panel; where is not known. */
    fun onTouch() {
        if (show is Show.Point) touchedAfterShown = true
        if (show == Show.Choose && leftListSince < 0) chooseScreen = lastScreen
    }

    fun saidDone() { if (show != Show.Finished) advance(How.SAID_DONE) }

    /** Answer "no" to [Show.AskDone]. */
    fun notDone() = reset()

    fun previous() { if (index > 0) { index--; reset() } }

    private fun advance(how: How) {
        report[index].how = how
        if (index == guide.steps.lastIndex) show = Show.Finished else { index++; reset() }
    }

    private fun reset() {
        show = Show.Searching
        searchingSince = -1
        awaySince = -1
        chooseScreen = null
        lastScreen = null
        leftListSince = -1
        lastBox = null
        touchedAfterShown = false
        nextSeen = 0
        openSeen = 0
        laterSeen = 0
        laterIndex = null
        thereAtStart = null
    }

    companion object {
        const val ASK_MS = 1500L
        const val NOT_FOUND_MS = 4000L
        const val OTHER_APP_MS = 2500L
        private const val ASKS_MS = 500L // a dialog of the chat app itself has no name either for a moment
    }
}
