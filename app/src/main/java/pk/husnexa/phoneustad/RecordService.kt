package pk.husnexa.phoneustad

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.provider.Settings
import pk.husnexa.phoneustad.core.*

/**
 * Making a lesson: a red box over the app that is taught. The microphone is on only between "speak" and "stop",
 * both pressed by hand, once for every step.
 */
class RecordService : BoxService(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, 30) {
    private lateinit var voice: VoiceClip
    private var box: PanelBox? = null
    private val steps = ArrayList<Voice>()
    private var moved = false
    private var hint = ""
    private var ringing = false

    override fun onCreate() { super.onCreate(); voice = VoiceClip(this); instance = this }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        words = Lang.of(this)
        val l = Lesson.entries.find { it.name == i?.getStringExtra(MainActivity.LESSON) }
        if (l == null || !Settings.canDrawOverlays(this) || !stayAlive(words.getString(R.string.rec_note))) { stopSelf(); return START_NOT_STICKY }
        hand.removeCallbacksAndMessages(null)
        voice.cancel(); steps.clear(); lesson = l; hint = ""; moved = false; ringing = false
        box?.hide(); box = PanelBox(this, words, PanelBox.RED) { used(); if (voice.running) stopSpeaking() } // the real button was pressed
        used(); draw()
        hand.postDelayed(watch, 500)
        return START_NOT_STICKY
    }

    private val watch = object : Runnable {
        override fun run() {
            if (forgotten()) { save(); return stopSelf() }
            // What is said in a call is private. A call that rings needs its buttons free.
            val rings = audio.mode == AudioManager.MODE_RINGTONE
            if (voice.running && audio.mode in 1..3) { voice.cancel(); draw() }
            if (rings != ringing) { ringing = rings; if (rings) box?.hide() else draw() }
            if (voice.running && voice.full) stopSpeaking()
            hand.postDelayed(this, 300)
        }
    }

    private fun speak() {
        used(); hint = ""
        voice.start()
        if (!voice.running) hint = words.getString(R.string.mic_busy)
        draw()
    }

    private fun stopSpeaking() {
        used()
        val heard = voice.heardAt >= 0
        val (sound, start) = voice.finish()
        if (heard && sound.isNotEmpty()) { steps += Voice(sound, start); hint = "" } else hint = words.getString(R.string.novoice)
        debug("recorded ${steps.size} voice=${sound.size} heard=$heard")
        if (steps.size >= GuideFile.MAX_STEPS) {
            android.widget.Toast.makeText(words, words.getString(R.string.max_steps), android.widget.Toast.LENGTH_LONG).show()
            return finish()
        }
        draw()
    }

    private fun draw() {
        val on = voice.running
        val text = if (on) "● " + words.getString(R.string.rec_on)
            else (if (steps.isEmpty()) "" else words.getString(R.string.saved, steps.size) + ". " + words.getString(R.string.rec_next) + "\n") + words.getString(R.string.rec_go, steps.size + 1)
        val ok = box?.show(moved, text, hint,
            if (on) listOf(PanelBox.Btn("■ " + words.getString(R.string.stop_btn), true) { stopSpeaking() })
            else listOf(PanelBox.Btn("🎤 " + words.getString(R.string.speak_btn), true) { speak() }, PanelBox.Btn(words.getString(R.string.finish)) { finish() }),
            null, { if (voice.running) stopSpeaking(); finish() }) { used(); moved = !moved; draw() }
        if (ok != true) { save(); stopSelf() }
        debug("show record ${lesson?.name} saved=${steps.size} mic=$on")
    }

    private fun save(): Boolean { voice.cancel(); val l = lesson; return l != null && steps.isNotEmpty() && Store.save(this, Store.MINE, Guide(l, steps.toList())).also { steps.clear() } }
    private fun finish() { if (lesson != null) home(if (save()) "mine" else "empty") }

    override fun onDestroy() {
        hand.removeCallbacksAndMessages(null)
        save(); box?.hide()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private var instance: RecordService? = null
        fun start(c: Context, l: Lesson) { try { c.startService(Intent(c, RecordService::class.java).putExtra(MainActivity.LESSON, l.name)) } catch (_: IllegalStateException) {} }
        /** Someone came back to this app without "finish": what was made is kept. */
        fun stop() { instance?.let { it.save(); it.stopSelf() } }
    }
}
