package pk.husnexa.phoneustad

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import pk.husnexa.phoneustad.core.GuideFile
import java.io.File

/** Records the voice for one step at a time and notes where the talking starts. */
class VoiceClip(private val c: Context) {
    private val file = File(c.cacheDir, "voice.m4a")
    private val hand = Handler(Looper.getMainLooper())
    private var rec: MediaRecorder? = null
    private var began = 0L
    private var loudBefore = false
    /** The time for one step is used up; nothing more is recorded. */
    var full = false; private set
    var heardAt = -1; private set
    val running get() = rec != null

    fun start() {
        cancel()
        heardAt = -1
        full = false
        loudBefore = false
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000)
            r.setMaxDuration(GuideFile.MAX_VOICE_MS - 5_000)
            r.setOutputFile(file.path)
            r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) full = true }
            r.prepare()
            r.start()
            rec = r
            began = SystemClock.elapsedRealtime()
            hand.postDelayed(listen, 100)
        } catch (_: Exception) {
            r.release()
        }
    }

    private val listen = object : Runnable {
        override fun run() {
            val r = rec ?: return
            val at = (SystemClock.elapsedRealtime() - began).toInt()
            val loud = try { r.maxAmplitude } catch (_: Exception) { 0 }
            // One short knock on the phone is not a voice yet.
            if (heardAt < 0 && loud > 800 && loudBefore) heardAt = (at - 500).coerceAtLeast(0)
            loudBefore = loud > 800
            // Nobody spoke yet: begin again, so waiting does not use up the time for talking.
            if (heardAt < 0 && at > 20_000) { start(); return }
            if (heardAt < 0) hand.postDelayed(this, 100)
        }
    }

    /** The finished sound and the moment the talking starts in it. */
    fun finish(): Pair<ByteArray, Int> {
        val r = rec ?: return EMPTY
        rec = null
        hand.removeCallbacks(listen)
        val ok = try { r.stop(); true } catch (_: RuntimeException) { full }
        r.release()
        val bytes = try { if (ok) file.readBytes() else ByteArray(0) } catch (_: java.io.IOException) { ByteArray(0) }
        file.delete()
        return if (bytes.isEmpty() || bytes.size > GuideFile.MAX_VOICE) EMPTY else bytes to heardAt.coerceAtLeast(0)
    }

    fun cancel() {
        hand.removeCallbacks(listen)
        rec?.let { try { it.stop() } catch (_: RuntimeException) {}; it.release() }
        rec = null
        file.delete()
    }

    private companion object { val EMPTY = ByteArray(0) to 0 }
}
