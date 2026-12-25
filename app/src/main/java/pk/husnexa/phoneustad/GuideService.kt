package pk.husnexa.phoneustad

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import pk.husnexa.phoneustad.core.*

/**
 * Watches the app of the lesson while a recording or a guide is running, and does nothing at any other time.
 * It never calls performAction or dispatchGesture: pressing is always done by the person.
 */
class GuideService : AccessibilityService() {
    private val hand = Handler(Looper.getMainLooper())
    private val reader = ScreenReader(this)
    private lateinit var overlay: Overlay
    private lateinit var voice: VoiceClip
    private lateinit var speaker: VoicePlayer
    private var recording: Recording? = null
    private var playing: Playing? = null
    private var queued = false
    private var words: android.content.Context = this // in the language chosen in the app
    private fun say(id: Int, vararg a: Any) = words.getString(id, *a)

    override fun onServiceConnected() {
        overlay = Overlay(this) { at -> recording?.touched(at) ?: playing?.player?.onTouch() }
        voice = VoiceClip(this)
        speaker = VoicePlayer(this)
        instance = this
        onReady?.invoke()
    }

    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean { recording?.save(); stopAll(); if (instance === this) instance = null; return false }
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (recording == null && playing == null || e.packageName?.toString() !in reader.allowed) return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) reader.window = e.windowId
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) e.className?.toString()?.let {
            // Dialogs and menus report a class of Android itself; the screen under them is still the same.
            if (!it.startsWith("android") && !it.startsWith("com.android.internal")) reader.front = it
        }
        // A finger that moved a list pressed nothing; see onlyScrolled.
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && android.os.Build.VERSION.SDK_INT >= 28 && e.scrollDeltaY !in -1..0) recording?.scrolled()
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val tapped = e.source?.let { reader.describe(it) }
            // The button may be gone before it can be looked at. Then its name, if it is a known one, still tells.
            val name = if (tapped != null) null else reader.name(e)
            recording?.tapped(tapped ?: name?.let { recording?.named(it) })
            if (tapped != null) playing?.tapped(tapped) else name?.let { playing?.tappedName(it) }
        } else {
            soon(80)
        }
    }

    private val tick = Runnable {
        queued = false
        if (recording == null && playing == null) return@Runnable
        val at = now()
        ranAt = at
        val s = reader.read()
        overlay.keyboardTop = reader.keyboardTop
        if (s?.allowed != true) debug("front ${s?.pkg}")
        if (tooLongAway(s, at)) return@Runnable
        // The panel must not hide the buttons for answering a call.
        if (getSystemService(android.media.AudioManager::class.java).mode == android.media.AudioManager.MODE_RINGTONE) {
            recording?.ringing()
            overlay.clear()
            soon(400)
            return@Runnable
        }
        // What is said in a call is private: while one is going on, nothing is recorded.
        if (onCall()) recording?.callStarted()
        recording?.see(if (onCall()) s?.copy(sensitive = true) else s, at)
        playing?.see(s)
        soon(400)
    }

    private fun onCall() = getSystemService(android.media.AudioManager::class.java).mode in 2..3 // phone call, internet call

    private fun soon(ms: Long) {
        if (queued && ms >= 400) return
        hand.removeCallbacks(tick)
        // Many small changes in a row must not push the check away for ever.
        val at = maxOf(SystemClock.uptimeMillis() + ms, if (ms == 0L) 0 else ranAt + 200)
        due = if (queued) minOf(due, at) else at
        queued = true
        hand.postAtTime(tick, due)
    }
    private var due = 0L
    private var ranAt = 0L
    private var lastAt = 0L

    /** Someone forgot to press the last button: do not stay on top of other apps for ever. */
    private fun tooLongAway(s: Screen?, at: Long): Boolean {
        if (s?.allowed == true || lastAt == 0L) lastAt = at
        if (at - lastAt < 5 * 60_000) return false
        recording?.let { if (it.save()) Updater.tellStopped(this, it.lesson) }
        stopAll()
        return true
    }

    fun stopAll() {
        recording = null
        playing = null
        hand.removeCallbacks(tick)
        queued = false
        voice.cancel()
        speaker.stop()
        overlay.clear()
        MicService.stop(this)
        listenTo(emptySet())
    }

    /** Android itself then sends events of these apps only, and none at all when nothing is running. */
    private fun listenTo(apps: Set<String>) {
        reader.allowed = apps
        serviceInfo = (serviceInfo ?: return).apply { packageNames = (apps + packageName).toTypedArray() }
    }

    // ------------------------------------------------------------------ teaching

    /**
     * Now and then the phone cuts the service off without telling it: it is "on", but sees nothing and can show nothing.
     * A working one sees at least the status bar.
     */
    val works get() = windows.isNotEmpty() || rootInActiveWindow != null

    fun startRecording(lesson: Lesson): Boolean {
        stopAll()
        if (!Apps.open(this, lesson.topic)) return false
        listenTo(Apps.allowed(this, lesson.topic))
        MicService.start(this)
        begin()
        words = Lang.of(this)
        overlay.rtl = words.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        recording = Recording(lesson)
        soon(400)
        return true
    }

    private fun begin() { lastAt = 0; reader.front = "" }

    private inner class Recording(val lesson: Lesson) {
        private val steps = ArrayList<Step>()
        private var screens = listOf<Pair<Long, Screen>>() // when it was read, oldest first
        private var beforeTouch: Screen? = null
        private var lastTap: Pair<UiNode, Long>? = null
        private var marked: Marked? = null
        private var closePick: (() -> Unit)? = null
        private var blocked = false
        private var typing = false
        /** Something was pressed, but the phone could not say what. */
        private var unclear = false
        private var held: Triple<Screen, Pair<ByteArray, Int>, Long>? = null
        private var marking = false
        private var touchAt = -1L
        private var tapAt = -1L
        private var note: String? = null
        private var noteUntil = 0L
        private var awaySince = -1L

        /** The news of a touch can arrive late, so look up the screen that was there at that moment. */
        fun touched(at: Long) {
            if (marking) return
            touchAt = at
            beforeTouch = screens.lastOrNull { it.first < at }?.second
            unclear = false
        }

        fun ringing() { closePick?.invoke(); beforeTouch = null }

        private var scrolledAt = -1L
        fun scrolled() { scrolledAt = now() }

        /** The call can start before Android reports the press that started it. Keep that one step, nothing after it. */
        fun callStarted() {
            val old = beforeTouch ?: return
            if (!blocked && !marking && tapAt < touchAt && now() - touchAt < 3000) held = Triple(old, voice.finish(), now())
            beforeTouch = null
        }

        fun see(s: Screen?, at: Long) {
            blocked = s != null && (!s.allowed || s.sensitive)
            if (marking) {
                // Never keep the question, or the microphone, over another app.
                if (!blocked) awaySince = -1 else if (awaySince < 0) awaySince = at
                if (awaySince < 0 || at - awaySince < 700) return
                closePick?.invoke()
            }
            if (s != null && s.allowed && !s.sensitive) {
                screens = (screens + (at to s)).takeLast(8)
                awaySince = -1
                if (!voice.running) voice.start()
                val old = beforeTouch
                if (old != null && now() - touchAt > 700) {
                    val missed = tapAt < touchAt
                    // A new page can report scrolling as well, so the rest of the screen must be the same too.
                    if (missed && !unclear && scrolledAt >= touchAt && onlyScrolled(old, s)) { beforeTouch = null; draw(s); return }
                    if (missed && (unclear || screenChanged(old, s))) {
                        beforeTouch = null
                        if (marked == null) { askWhich(old); return }
                        marked = null // it was marked before the press, so nothing is lost
                    }
                    if (!missed || now() - touchAt > 2500) beforeTouch = null
                }
            } else {
                // Outside the lesson's app, or on a private screen, the microphone is off too.
                if (awaySince < 0) awaySince = now()
                if (s?.sensitive == true) { beforeTouch = null; screens = emptyList() }
                if (s?.sensitive == true || now() - awaySince > 800) voice.cancel()
            }
            draw(s)
        }

        private fun draw(s: Screen?) {
            val text = when {
                s?.sensitive == true -> say(R.string.r_private)
                noteUntil > now() -> note!!
                s?.phoneAsks == true -> say(R.string.phone_asks)
                !voice.running -> say(if (s?.allowed == true) R.string.mic_busy else R.string.r_away)
                voice.full -> say(R.string.v_full)
                voice.heardAt >= 0 -> "● " + say(R.string.r_heard, steps.size + 1)
                else -> "● " + say(R.string.r_speak, steps.size + 1)
            }
            overlay.message(text, Overlay.TOP, Overlay.RED, listOf(
                Overlay.Btn(say(R.string.mark)) { mark() },
                Overlay.Btn(say(R.string.finish)) { finish() },
            ), movable = true)
        }

        private fun tell(t: String) { note = t; noteUntil = now() + 5000 }

        fun tapped(n: UiNode?) {
            held?.let { (old, clip, at) ->
                held = null
                val b = n?.let { old.nodes.find { o -> same(o, n) } ?: it }
                if (now() - at < 3000) { tapAt = now(); add(b?.let { StepMaker.clues(old, it) }, clip); return }
            }
            if (marking || blocked) return
            // Without details the missed-tap question takes over.
            if (n == null) { unclear = true; return }
            tapAt = now()
            // Some lists report one tap twice.
            lastTap?.let { (old, at) -> if (tapAt - at < 500 && old.box.near(n.box)) return }
            lastTap = n to tapAt
            // The screen as it was before the tap knows whether an id is repeated, and the place in the tree.
            val before = (listOfNotNull(beforeTouch) + screens.reversed().map { it.second }).firstOrNull { s -> s.nodes.any { same(it, n) } }
            val node = before?.nodes?.first { same(it, n) }?.let { it.copy(inList = it.inList || n.inList) } ?: n
            val clues = StepMaker.clues(before ?: beforeTouch ?: screens.lastOrNull()?.second ?: return, node)
            if (marked?.fits(clues) == true) { marked = null; return } // the real press after marking
            marked = null
            // A number is typed with many keys, but it is one step.
            if (node.digit && typing) return
            add(clues, voice.finish())
            typing = node.digit
        }

        /** The only button with this name on the screen that was just there. */
        fun named(c: Concept) = (held?.first ?: beforeTouch ?: screens.lastOrNull()?.second)?.nodes?.filter { it.concept == c }
            ?.let { all -> all.singleOrNull() ?: all.singleOrNull { !it.inList } }

        private fun same(a: UiNode, b: UiNode) = a.box.near(b.box) && a.cls == b.cls && a.viewId == b.viewId

        private fun add(clues: Clues?, clip: Pair<ByteArray, Int>) {
            if (steps.size >= GuideFile.MAX_STEPS) {
                android.widget.Toast.makeText(words, words.getString(R.string.max_steps), android.widget.Toast.LENGTH_LONG).show()
                finish(); return
            }
            typing = false
            steps += Step(if (clues == null) Kind.CHOOSE else Kind.BUTTON, clues, clip.first, clip.second)
            debug("recorded ${steps.size} ${clues?.concept} id=${clues?.viewId} voice=${clip.first.size}")
            tell(say(R.string.saved, steps.size) + ": " + Store.name(words, steps.last()))
            noteUntil = now() + 1500
        }

        /** A press changed the screen but was not reported. Ask at once, over an outline of the old screen. */
        private fun askWhich(old: Screen) {
            val spoke = voice.heardAt >= 0
            val clip = voice.finish()
            debug("missed tap, asking")
            // Enter on the keyboard is no button of the app. What was said before it is still a step.
            pick(old, say(R.string.which), say(R.string.nobtn), { if (spoke) add(null, clip) }) { add(it, clip) }
        }

        /** For stubborn buttons: touch it once here, then press it for real. */
        private fun mark() {
            val s = reader.read()?.takeIf { it.allowed && !it.sensitive } ?: return tell(say(R.string.r_away))
            pick(s, say(R.string.mark_q), say(R.string.notnow)) {
                add(it, voice.finish())
                marked = Marked(it)
                tell(say(R.string.marked))
            }
        }

        private fun pick(s: Screen, question: String, no: String, none: () -> Unit = {}, yes: (Clues?) -> Unit) {
            marking = true
            fun close() { marking = false; closePick = null; overlay.clear(); beforeTouch = null; screens = emptyList(); soon(0) }
            closePick = { close() }
            overlay.catchTouch(s.nodes.filter { it.clickable }.map { it.box to it.concept?.let { c -> Lang.name(words, c) } }) { x, y ->
                val n = s.nodes.filter { it.clickable && it.box.has(x, y) }.minByOrNull { it.box.w.toLong() * it.box.h }
                if (n != null) yes(StepMaker.clues(s, n)) else { tell(say(R.string.nothing_here)); none() }
                close()
            }
            // Put the question where it hides the fewest buttons.
            val h = s.height
            val place = listOf(Overlay.TOP to 0..h / 4, Overlay.MIDDLE to h * 3 / 8..h * 5 / 8, Overlay.BOTTOM to h * 3 / 4..h)
                .minBy { (_, zone) -> s.nodes.sumOf { n -> if ((n.box.t + n.box.b) / 2 in zone) (if (n.inList && n.concept == null) 1 else 4) as Int else 0 } }.first
            overlay.message(question, place, Overlay.RED, listOf(Overlay.Btn(no) { none(); close() }))
        }

        fun finish() {
            val ok = save()
            stopAll()
            openHome(if (ok) "mine" else "empty", lesson)
        }

        fun save() = steps.isNotEmpty() && Store.save(this@GuideService, Store.MINE, Guide(lesson, steps.toList()))
    }

    /** Marked by hand before the real press. Null clues: "choose it yourself". */
    private class Marked(val clues: Clues?) {
        /** The report of a press can describe the same button from a slightly different side. */
        fun fits(c: Clues?) = if (c == null || clues == null) c == clues else c.viewId == clues.viewId && c.concept == clues.concept
    }

    // ------------------------------------------------------------------ learning

    fun startGuide(g: Guide): Boolean {
        stopAll()
        if (!Apps.open(this, g.lesson.topic)) return false
        listenTo(Apps.allowed(this, g.lesson.topic))
        words = Lang.of(this)
        overlay.rtl = words.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        begin()
        playing = Playing(g)
        soon(400)
        return true
    }

    /** Someone came back to this app, perhaps for another lesson: the old one must not lie over its pages. */
    fun ownAppOpened() {
        recording?.finish()
        playing?.let { p -> Store.saveReport(words, p.guide, p.player) }
        stopAll() // also takes away "Well done", which stays for a moment after the last step
    }

    private inner class Playing(val guide: Guide) {
        val player = Player(guide)
        private var spokenFor = -1
        private var wrongUntil = 0L
        private var last: Show? = null
        private var lookingSince = -1L
        private var wasSilent = false
        private var awaySince = -1L
        private var drawn = -1

        fun see(s: Screen?) {
            player.onScreen(s, now())
            if (player.show != Show.Searching || s?.allowed != true || s.sensitive) lookingSince = -1 else if (lookingSince < 0) lookingSince = now()
            // In another app the voice stops, and is heard again from the start after coming back.
            if (s == null || s.allowed || s.phoneAsks) awaySince = -1 else if (awaySince < 0) awaySince = now()
                else if (now() - awaySince > 800) { speaker.stop(); spokenFor = -1 }
            draw()
        }

        fun tappedName(c: Concept) { if (player.onNamedTap(c)) { draw(); soon(150) } }

        fun tapped(n: UiNode) {
            val before = player.show
            if (!player.onTap(n) && before is Show.Point) wrongUntil = now() + 5000 else wrongUntil = 0
            draw()
            soon(150)
        }

        private fun draw() {
            val show = player.show
            val i = player.index
            if (i != drawn) { drawn = i; overlay.unmove() }
            if (show != last) { last = show; debug("show step=${i + 1} $show") }
            overlay.point((show as? Show.Point)?.box)
            // Some buttons come only after writing. The voice says what to do, so it must not wait for the button.
            val speaks = show is Show.Point || show == Show.Choose || show == Show.NotFound || show == Show.Searching && lookingSince >= 0 && now() - lookingSince > 1500
            if (speaks && spokenFor != i) { spokenFor = i; speaker.play(guide.steps[i]) }
            if (!speaks && show != Show.Searching) speaker.stop()

            val quiet = speaks && speaker.phoneIsSilent()
            if (wasSilent && speaks && !quiet) speaker.play(guide.steps[i]) // it was turned up: say it again, now audible
            if (speaks) wasSilent = quiet
            val count = if (quiet) say(R.string.volume) else say(R.string.count, i + 1, guide.steps.size)
            val again = Overlay.Btn(say(R.string.again)) { speaker.play(guide.steps[i]) }
            val close = Overlay.Btn(say(R.string.close)) { end() }
            val back = Overlay.Btn(say(R.string.prev)) { player.previous(); spokenFor = -1; soon(0) }
            val done = Overlay.Btn(say(R.string.done)) { player.saidDone(); draw(); soon(0) }
            when (show) {
                is Show.Point -> overlay.message(
                    (if (wrongUntil > now()) say(R.string.no_problem) else count) + "\n" + say(R.string.press),
                    if ((show.box.t + show.box.b) / 2 > resources.displayMetrics.heightPixels / 2) Overlay.TOP else Overlay.BOTTOM, Overlay.GREEN, listOf(again, close), movable = true)
                Show.Choose -> overlay.message(count + "\n" + say(R.string.choose), Overlay.TOP, Overlay.GREEN, listOf(again, done, close), movable = true)
                Show.Searching -> overlay.message(count + "\n" + say(R.string.wait), Overlay.TOP, Overlay.GREEN, listOf(close))
                Show.NotFound -> overlay.message(
                    if (reader.field) count + "\n" + say(R.string.do_listen) else say(R.string.notfound),
                    Overlay.TOP, if (reader.field) Overlay.GREEN else Overlay.BROWN, listOfNotNull(again, back.takeIf { i > 0 }, done, close), movable = true)
                Show.AskDone -> overlay.message(if (guide.steps[i].kind == Kind.CHOOSE) say(R.string.q_chose) else say(R.string.q_pressed), Overlay.TOP, Overlay.GREEN, listOf(
                    Overlay.Btn(say(R.string.yes)) { player.saidDone(); draw(); soon(0) },
                    Overlay.Btn(say(R.string.no)) { player.notDone(); spokenFor = -1; soon(0) }, close))
                Show.OtherApp -> overlay.message(say(R.string.otherapp), Overlay.TOP, Overlay.BROWN,
                    listOf(Overlay.Btn(say(R.string.openwa)) { Apps.open(this@GuideService, guide.lesson.topic, fresh = false); soon(0) }, close))
                Show.PhoneAsks -> overlay.message(say(R.string.phone_asks), Overlay.TOP, Overlay.BROWN, listOf(close), movable = true)
                Show.Private -> overlay.message(say(R.string.p_private), Overlay.TOP, Overlay.BROWN, listOf(close))
                Show.Finished -> {
                    Store.saveReport(words, guide, player)
                    playing = null
                    speaker.stop()
                    overlay.message(say(R.string.finished), Overlay.TOP, Overlay.GREEN, listOf(Overlay.Btn(say(R.string.ok)) { stopAll(); openHome("learn", guide.lesson) }))
                    hand.postDelayed({ if (playing == null && recording == null) stopAll() }, 8000)
                }
            }
        }

        fun end() {
            Store.saveReport(words, guide, player)
            stopAll()
            openHome("learn", guide.lesson)
        }
    }

    private fun openHome(page: String, l: Lesson) = startActivity(
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.PAGE, page).putExtra(MainActivity.LESSON, l.name))

    private fun now() = SystemClock.uptimeMillis()
    private fun debug(s: String) { if (BuildConfig.DEBUG) Log.i("PhoneUstad", s) }

    companion object {
        var instance: GuideService? = null; private set
        /** The permission can arrive a moment after the app is opened. */
        var onReady: (() -> Unit)? = null
    }
}
