package pk.husnexa.phoneustad.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

class NewerGuide : IOException("made with a newer app")

/**
 * The shared file: one guide or several. It can only hold steps and voice: no free text, links, commands or app names,
 * only which known [Lesson] it is. A file from outside is not trusted, so every field is limited and anything
 * unexpected rejects the whole file.
 */
object GuideFile {
    const val MAX_STEPS = 20
    const val MAX_VOICE = 290_000 // so that a full guide always fits in MAX_FILE
    const val MAX_VOICE_MS = 60_000
    const val MAX_FILE = 30_000_000
    val MAX_GUIDES = Lesson.entries.size
    const val MAX_PATH = 40
    private const val MAGIC = 0x4157415A // "AWAZ"
    /**
     * Raise this with every change that this version could not read: a new field, but also a new lesson or button name.
     * An older app then says that it needs an update, instead of calling the file damaged.
     */
    private const val VERSION = 2

    private val idName = Regex("[A-Za-z0-9_]{1,80}")
    private val clsName = Regex("[A-Za-z0-9_.$]{0,120}")

    fun write(guide: Guide) = write(listOf(guide))

    fun write(guides: List<Guide>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).run {
            writeInt(MAGIC)
            writeByte(VERSION)
            writeByte(guides.size)
            for (guide in guides) {
            writeUTF(guide.lesson.name)
            writeByte(guide.steps.size)
            for (s in guide.steps) {
                writeByte(s.kind.ordinal)
                s.clues?.let { c ->
                    writeUTF(c.viewId ?: "")
                    writeUTF(c.concept?.name ?: "")
                    writeUTF(c.cls)
                    writeByte(c.path.size)
                    c.path.forEach { writeShort(it) }
                    writeFloat(c.x)
                    writeFloat(c.y)
                }
                writeInt(s.voiceStartMs)
                writeInt(s.voice.size)
                write(s.voice)
            }
            }
        }
        return bytes.toByteArray().also { read(it) } // never save something we would refuse to open
    }

    fun read(data: ByteArray): List<Guide> {
        need(data.size in 1..MAX_FILE)
        val raw = ByteArrayInputStream(data)
        val d = DataInputStream(raw)
        need(d.readInt() == MAGIC)
        val version = d.readUnsignedByte()
        if (version > VERSION) throw NewerGuide()
        need(version == VERSION)
        val guides = d.readUnsignedByte()
        need(guides in 1..MAX_GUIDES)
        val all = List(guides) { readGuide(d, raw) }
        need(raw.available() == 0)
        need(all.distinctBy { it.lesson }.size == all.size)
        return all
    }

    private fun readGuide(d: DataInputStream, raw: ByteArrayInputStream): Guide {
        val name = d.readUTF()
        val lesson = Lesson.entries.find { it.name == name } ?: throw IOException("bad guide")
        val count = d.readUnsignedByte()
        need(count in 1..MAX_STEPS)
        val steps = List(count) {
            val kind = Kind.entries.getOrNull(d.readUnsignedByte()) ?: throw IOException("bad guide")
            val clues = if (kind == Kind.BUTTON) readClues(d) else null
            val start = d.readInt()
            need(start in 0..MAX_VOICE_MS)
            val size = d.readInt()
            need(size in 0..MAX_VOICE && size <= raw.available())
            val voice = ByteArray(size).also { d.readFully(it) }
            // An MP4 sound file has "ftyp" at byte 4.
            need(size == 0 || size > 8 && String(voice, 4, 4, Charsets.US_ASCII) == "ftyp")
            Step(kind, clues, voice, start)
        }
        return Guide(lesson, steps)
    }

    private fun readClues(d: DataInputStream): Clues {
        val id = d.readUTF().ifEmpty { null }
        val conceptName = d.readUTF()
        val cls = d.readUTF()
        need(id == null || idName.matches(id) && !Private.id(id))
        need(clsName.matches(cls))
        val concept = Concept.entries.find { it.name == conceptName }
        need(concept != null || conceptName.isEmpty())
        need(id != null || concept != null)
        val pathSize = d.readUnsignedByte()
        need(pathSize <= MAX_PATH)
        val path = List(pathSize) { d.readUnsignedShort() }
        val x = d.readFloat()
        val y = d.readFloat()
        need(x in 0f..1f && y in 0f..1f)
        return Clues(id, concept, cls, path, x, y)
    }

    private fun need(ok: Boolean) {
        if (!ok) throw IOException("bad guide")
    }
}
