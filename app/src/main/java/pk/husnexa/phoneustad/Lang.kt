package pk.husnexa.phoneustad

import android.content.Context
import android.content.res.Configuration
import pk.husnexa.phoneustad.core.*
import java.util.Locale

/** The language and colours chosen inside the app. Until something is chosen, both follow the phone. */
object Lang {
    /** Each language by its own name, so that people find theirs. */
    val all = listOf(
        "en" to "English", "ur" to "اردو", "ur-Latn" to "Roman Urdu", "pa-Arab" to "پنجابی", "ps" to "پښتو", "sd" to "سنڌي", "skr-Arab" to "سرائیکی",
        "hi" to "हिन्दी", "pa" to "ਪੰਜਾਬੀ", "bn" to "বাংলা", "gu" to "ગુજરાતી", "mr" to "मराठी", "ta" to "தமிழ்", "te" to "తెలుగు",
        "kn" to "ಕನ್ನಡ", "ml" to "മലയാളം", "ar" to "العربية", "fa" to "فارسی")

    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun tag(c: Context) = prefs(c).getString("lang", "")!!
    fun look(c: Context) = prefs(c).getString("look", "auto")!!
    fun wasAsked(c: Context) = prefs(c).contains("lang")
    fun setTag(c: Context, v: String) = prefs(c).edit().putString("lang", v).apply()
    fun setLook(c: Context, v: String) = prefs(c).edit().putString("look", v).apply()

    /** Only what the person changed, to lay over the phone's own settings. Null when nothing was. */
    fun changes(c: Context): Configuration? {
        val night = when (look(c)) { "light" -> Configuration.UI_MODE_NIGHT_NO; "dark" -> Configuration.UI_MODE_NIGHT_YES; else -> 0 }
        val tag = tag(c)
        if (night == 0 && tag.isEmpty()) return null
        return Configuration().apply {
            uiMode = night
            if (tag.isNotEmpty()) setLocale(Locale.forLanguageTag(tag))
        }
    }

    /** For services, which have no screen of their own. */
    fun of(c: Context): Context = changes(c)?.let { c.createConfigurationContext(it) } ?: c

    fun name(c: Context, b: Concept) = c.getString(R.string.concepts).split('|').getOrNull(b.ordinal)
        ?: b.shown(c.resources.configuration.locales[0].let { if (it.script.isEmpty() || it.language != "pa") it.language.takeIf { l -> l != "ur" || c.resources.configuration.locales[0].script != "Latn" } ?: "en" else "${it.language}-${it.script}" })
    fun topic(c: Context, t: Topic) = c.getString(R.string.topics).split('|')[t.ordinal]
    fun lesson(c: Context, l: Lesson) = c.getString(R.string.lessons).split('|')[l.ordinal]
}
