package pk.husnexa.phoneustad

import android.content.Context
import pk.husnexa.phoneustad.core.*
import java.io.File

/** One guide per lesson that I made, and one that I received. All live in the app's private folder. */
object Store {
    const val MINE = "mine"
    const val RECEIVED = "received"
    /** Just opened and not started yet. Kept so it is not lost while the permission is being given. */
    const val OPENED = "opened"

    /** A file made ready to send. */
    const val OUT = "out"

    fun has(c: Context, slot: String, l: Lesson) = file(c, slot, l).length() > 0
    fun file(c: Context, slot: String) = File(c.filesDir, "$slot.awaz")
    fun file(c: Context, slot: String, l: Lesson) = file(c, "$slot-${l.name}")
    /** The lessons of which there is a guide. */
    fun lessons(c: Context, slot: String) = Lesson.entries.filter { has(c, slot, it) }

    fun loadAll(c: Context, slot: String): List<Guide> =
        try { file(c, slot).takeIf { it.exists() }?.let { GuideFile.read(it.readBytes()) } } catch (_: Exception) { null } ?: emptyList()
    fun load(c: Context, slot: String, l: Lesson) = loadAll(c, "$slot-${l.name}").singleOrNull()?.takeIf { it.lesson == l }

    /** Where the lesson in a family member's voice is: the one that was sent, else the one made on this phone. */
    fun family(c: Context, l: Lesson) = listOf(RECEIVED, MINE).firstOrNull { load(c, it, l) != null }
    fun canLearn(c: Context, l: Lesson) = Ready.of(l) != null || family(c, l) != null

    /** Files the opened guides under their lessons. */
    fun accept(c: Context): List<Lesson> {
        val all = loadAll(c, OPENED)
        if (all.isEmpty() || !all.all { save(c, RECEIVED, it) }) return emptyList()
        file(c, OPENED).delete()
        return all.map { it.lesson }
    }
    /** False when it could not be written, for example because the phone is full. The old file then stays. */
    fun save(c: Context, slot: String, g: Guide) = save(c, "$slot-${g.lesson.name}", listOf(g))
    fun save(c: Context, slot: String, g: List<Guide>): Boolean {
        val tmp = File(c.filesDir, "$slot.tmp")
        return try {
            // On the disk before it gets its name: a phone that dies now must not leave an empty guide.
            java.io.FileOutputStream(tmp).use { it.write(GuideFile.write(g)); it.fd.sync() }
            tmp.renameTo(file(c, slot))
        } catch (_: java.io.IOException) { tmp.delete(); false } catch (_: OutOfMemoryError) { tmp.delete(); false }
    }
}
