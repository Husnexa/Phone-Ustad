package pk.husnexa.phoneustad

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import pk.husnexa.phoneustad.core.Step
import java.io.File

class VoicePlayer(private val c: Context) {
    private var mp: MediaPlayer? = null

    fun phoneIsSilent() = c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    fun play(step: Step) {
        stop()
        if (step.voice.isEmpty()) return
        // With the sound off, show the phone's own volume slider.
        if (phoneIsSilent()) c.getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        val f = File(c.cacheDir, "play.m4a")
        val p = MediaPlayer()
        mp = p
        try {
            f.writeBytes(step.voice)
            p.setDataSource(f.path)
            p.setOnPreparedListener { if (mp === it) { it.seekTo(step.voiceStartMs.coerceAtMost(it.duration)); it.start() } }
            if (BuildConfig.DEBUG) p.setOnCompletionListener { Log.i("PhoneUstad", "show voice played to the end, ${it.duration} ms") }
            p.setOnErrorListener { _, _, _ -> stop(); true }
            p.prepareAsync()
        } catch (_: Exception) { stop() }
    }

    fun stop() { mp?.release(); mp = null; File(c.cacheDir, "play.m4a").delete() }
}
