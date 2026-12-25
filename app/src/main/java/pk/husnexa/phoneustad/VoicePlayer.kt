package pk.husnexa.phoneustad

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import pk.husnexa.phoneustad.core.Voice
import java.io.File

/** Plays what a family member said. */
class VoicePlayer(private val c: Context) {
    private var mp: MediaPlayer? = null
    /** Called when a voice was played to its end. */
    var onPlayed: () -> Unit = {}

    fun phoneIsSilent() = c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    fun play(step: Voice) {
        stop()
        if (step.sound.isEmpty()) return
        // With the sound off, show the phone's own volume slider.
        if (phoneIsSilent()) c.getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        val f = File(c.cacheDir, "play.m4a")
        val p = MediaPlayer()
        mp = p
        try {
            f.writeBytes(step.sound)
            p.setDataSource(f.path)
            p.setOnPreparedListener { if (mp === it) { it.seekTo(step.startMs.coerceAtMost(it.duration)); it.start() } }
            p.setOnCompletionListener { if (BuildConfig.DEBUG) Log.i("PhoneUstad", "show voice played to the end, ${it.duration} ms"); onPlayed() }
            p.setOnErrorListener { _, _, _ -> stop(); true }
            p.prepareAsync()
        } catch (_: Exception) { stop() }
    }

    fun stop() { mp?.release(); mp = null; File(c.cacheDir, "play.m4a").delete() }
}
