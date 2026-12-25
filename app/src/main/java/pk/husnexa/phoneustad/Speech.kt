package pk.husnexa.phoneustad

import android.content.Context
import android.content.res.Configuration
import android.speech.tts.TextToSpeech
import android.util.Log
import pk.husnexa.phoneustad.core.Say
import java.util.Locale

/** Reads the ready lessons aloud with the phone's own voice. The words are always on the screen too. */
class Speech(private val c: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: Pair<String, Locale>? = null

    /** A language without a voice of its own is read in one its speakers know: see "voice_lang". */
    fun say(words: Context, s: Say) {
        val tongue = Locale.forLanguageTag(words.getString(R.string.voice_lang))
        val text = text(words.createConfigurationContext(Configuration(words.resources.configuration).apply { setLocale(tongue) }), s)
        hand.removeCallbacks(read)
        waiting = text to tongue
        if (tts == null) tts = TextToSpeech(c) { ready = it == TextToSpeech.SUCCESS; tts?.setOnUtteranceProgressListener(heard); if (ready) speak() else { Log.i("PhoneUstad", "no speech on this phone"); mute() } } else if (ready) speak() else mute()
    }

    private fun speak() {
        val t = tts?.takeIf { ready } ?: return
        val (text, tongue) = waiting ?: return
        waiting = null
        val can = t.setLanguage(tongue)
        if (BuildConfig.DEBUG) Log.i("PhoneUstad", "show speech $tongue $can")
        if (can < TextToSpeech.LANG_AVAILABLE) { t.stop(); return mute() }
        t.setSpeechRate(0.85f)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "step")
    }

    /** Without a voice for this language the words are only read, but a lesson that goes on by itself must still go on. */
    private fun mute() { hand.removeCallbacks(read); hand.postDelayed(read, 8000) }
    private val read = Runnable { onSpoken() }

    /** Called on the main thread when a sentence was spoken to its end. */
    var onSpoken: () -> Unit = {}
    private val heard = object : android.speech.tts.UtteranceProgressListener() {
        override fun onStart(id: String?) {}
        override fun onDone(id: String?) { if (BuildConfig.DEBUG) Log.i("PhoneUstad", "show speech played to the end"); hand.post { onSpoken() } }
        @Suppress("OVERRIDE_DEPRECATION") override fun onError(id: String?) {}
        override fun onError(id: String?, code: Int) { Log.i("PhoneUstad", "speech error $code") }
    }
    private val hand = android.os.Handler(android.os.Looper.getMainLooper())

    fun stop() { waiting = null; hand.removeCallbacks(read); if (ready) tts?.stop() }
    fun close() { stop(); tts?.shutdown(); tts = null; ready = false }

    companion object {
        fun text(words: Context, s: Say) = words.getString(R.string.steps).split('|')[s.ordinal]
    }
}
