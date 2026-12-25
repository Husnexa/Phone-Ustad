package pk.husnexa.phoneustad

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.util.Log
import pk.husnexa.phoneustad.core.*

/** What the two services with a box have in common. */
abstract class BoxService(private val type: Int, private val since: Int) : Service() {
    protected val hand = Handler(Looper.getMainLooper())
    protected val audio by lazy { getSystemService(AudioManager::class.java) }
    protected lateinit var words: Context
    protected var lesson: Lesson? = null
    private var usedAt = 0L

    override fun onBind(i: Intent?) = null

    /** Android ends an app that is not in front, or takes its microphone away, unless it says what it is doing. */
    protected fun stayAlive(title: String): Boolean {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("lesson", "Phone Ustad", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "lesson").setSmallIcon(R.drawable.ic_fg).setOngoing(true).setContentTitle(title)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        return try { if (Build.VERSION.SDK_INT >= since) startForeground(1, n, type) else startForeground(1, n); true } catch (_: Exception) { false }
    }

    protected fun used() { usedAt = SystemClock.uptimeMillis() }
    /** Nobody pressed anything in the box for a long time: it must not lie over other apps for ever. */
    protected fun forgotten() = SystemClock.uptimeMillis() - usedAt > 5 * 60_000L

    protected fun home(page: String) {
        try { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.PAGE, page).putExtra(MainActivity.LESSON, lesson?.name)) } catch (_: Exception) {}
        stopSelf()
    }
    protected fun debug(s: String) { if (BuildConfig.DEBUG) Log.i("PhoneUstad", s) }
}

/** A lesson: words, the picture of the button and a voice, step by step. The person goes on with "next". */
class PanelService : BoxService(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, 29) {
    private lateinit var speech: Speech
    private lateinit var player: VoicePlayer
    private var box: PanelBox? = null
    private var ready = emptyList<Step>()
    /** The lesson in a family member's voice, instead of the app's own. */
    private var guide: Guide? = null
    private var index = 0
    private var moved = false
    private var silent = false
    private var ringing = false
    private val size get() = guide?.steps?.size ?: ready.size

    override fun onCreate() {
        super.onCreate()
        speech = Speech(this); speech.onSpoken = { goOnByItself() }
        player = VoicePlayer(this); player.onPlayed = { goOnByItself() }
        instance = this
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        words = Lang.of(this)
        val l = Lesson.entries.find { it.name == i?.getStringExtra(MainActivity.LESSON) }
        guide = i?.getStringExtra(SLOT)?.let { s -> l?.let { Store.load(this, s, it) } }
        ready = l?.let { Ready.of(it) } ?: emptyList()
        if (l == null || size == 0 || !Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        stayAlive(Lang.lesson(words, l))
        hand.removeCallbacksAndMessages(null)
        box?.hide(); box = PanelBox(this, words, PanelBox.GREEN) { touchedBeside() }
        lesson = l; index = 0; moved = false; pressed = false; ringing = false
        silent = player.phoneIsSilent()
        alone = l.topic == Topic.SETTINGS || Apps.hidesBoxes(this, l.topic)
        used()
        draw(); tell()
        hand.postDelayed(watch, 500)
        return START_NOT_STICKY
    }

    private val watch = object : Runnable {
        override fun run() {
            if (forgotten()) return stopSelf()
            // The box must not hide the buttons for answering a call, and does not talk into one.
            val rings = audio.mode == AudioManager.MODE_RINGTONE
            if (audio.mode != AudioManager.MODE_NORMAL) hush()
            if (rings != ringing) { ringing = rings; if (rings) box?.hide() else draw() }
            val s = player.phoneIsSilent()
            if (s != silent) { silent = s; if (!rings) { draw(); if (!s) tell() } }
            hand.postDelayed(this, 500)
        }
    }

    private fun hush() { speech.stop(); player.stop() }
    private fun tell() { hand.removeCallbacks(next); guide?.let { player.play(it.steps[index]) } ?: speech.say(words, ready[index].say) }

    /** Where the box can be hidden, nobody may be able to press "next": there the voice goes on alone. */
    private var alone = false
    private var pressed = false
    private fun goOnByItself() {
        hand.removeCallbacks(next)
        if (!alone || index >= size - 1) return
        if (pressed) { hand.postDelayed(next, 3000); return }
        val slow = guide != null || ready[index].say.slow || atStart()
        hand.postDelayed(next, if (slow) 30_000L else 10_000L)
    }
    /** At the start of a lesson the box can still be seen, except in the settings. */
    private fun atStart() = index == 0 && lesson?.topic != Topic.SETTINGS
    private fun touchedBeside() {
        used()
        if (alone && atStart() && size > 1) { pressed = true; hand.removeCallbacks(next); hand.postDelayed(next, 3000) }
    }
    private val next = Runnable { go(index + 1) }

    private fun go(to: Int) {
        hand.removeCallbacks(next)
        used()
        if (to >= size) return finished()
        index = to; moved = false; pressed = false
        draw(); tell()
    }

    private fun finished() {
        hush()
        hand.removeCallbacksAndMessages(null)
        debug("show ${lesson?.name} finished")
        getSharedPreferences("look", MODE_PRIVATE).edit().putBoolean(MainActivity.LEARNED, true).apply()
        box?.show(false, words.getString(R.string.finished), "", listOf(PanelBox.Btn(words.getString(R.string.ok)) { home("learn") }))
        hand.postDelayed({ stopSelf() }, 8000)
    }

    private fun draw() {
        val step = if (guide == null) ready[index] else null
        val low = (step?.say?.low == true) != moved
        val first = if (silent) words.getString(R.string.volume) else words.getString(R.string.count, index + 1, size)
        val ok = box?.show(low, first + "\n" + (step?.let { Speech.text(words, it.say) } ?: words.getString(R.string.fam_do)),
            // Some phones do not have every step.
            if (step?.maybe == true) words.getString(R.string.not_seen) else "",
            listOfNotNull(
                PanelBox.Btn(words.getString(R.string.again)) { used(); tell() },
                PanelBox.Btn(words.getString(R.string.prev)) { go(index - 1) }.takeIf { index > 0 },
                PanelBox.Btn(words.getString(R.string.done), true) { go(index + 1) }),
            step?.let { Pictures.of(it.say) }, { home("learn") }) { used(); moved = !moved; draw() }
        if (ok != true) stopSelf()
        debug("show ${lesson?.name} ${index + 1}/$size ${if (low) "low" else "high"}${if (guide != null) " family" else ""}")
    }

    override fun onDestroy() {
        hand.removeCallbacksAndMessages(null)
        box?.hide(); speech.close(); player.stop()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private var instance: PanelService? = null
        private const val SLOT = "slot"

        /** [slot]: where the family's lesson is kept, or null for the app's own. */
        fun start(c: Context, l: Lesson, slot: String?) { try { c.startService(Intent(c, PanelService::class.java).putExtra(MainActivity.LESSON, l.name).putExtra(SLOT, slot)) } catch (_: IllegalStateException) {} }
        /** Someone came back to this app: the box must not lie over its pages. */
        fun stop() { instance?.stopSelf() }
    }
}
