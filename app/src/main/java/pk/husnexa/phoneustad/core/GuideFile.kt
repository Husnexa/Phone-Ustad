package pk.husnexa.phoneustad.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

class NewerGuide : IOException("made with a newer app")

/** One step in a family member's voice. [startMs]: where the talking begins. */
class Voice(val sound: ByteArray, val startMs: Int)

/** A lesson that a family member spoke. */
class Guide(val lesson: Lesson, val steps: List<Voice>)

/**
 * The shared file: one guide or several. It can only hold voice: no text, links, commands or app names,
 * only which known [Lesson] it is. A file from outside is not trusted, so every field is limited and anything
 * unexpected rejects the whole file.
 */
object GuideFile {
    const val MAX_STEPS = 20
    const val MAX_VOICE = 290_000 // so that a full guide always fits in MAX_FILE
    const val MAX_VOICE_MS = 60_000
    const val MAX_FILE = 30_000_000
    val MAX_GUIDES = Lesson.entries.size
    private const val MAGIC = 0x4157415A // "AWAZ"
    /** Raise this with every change that this version could not read. Version 2 (app 0.9) also had notes about buttons; they are passed over. */
    private const val VERSION = 3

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
                for (s in guide.steps) { writeInt(s.startMs); writeInt(s.sound.size); write(s.sound) }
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
        need(version in 2..VERSION)
        val guides = d.readUnsignedByte()
        need(guides in 1..MAX_GUIDES)
        val all = List(guides) { readGuide(d, raw, version == 2) }
        need(raw.available() == 0)
        need(all.distinctBy { it.lesson }.size == all.size)
        return all
    }

    private fun readGuide(d: DataInputStream, raw: ByteArrayInputStream, old: Boolean): Guide {
        val name = d.readUTF()
        val lesson = Lesson.entries.find { it.name == name } ?: throw IOException("bad guide")
        val count = d.readUnsignedByte()
        need(count in 1..MAX_STEPS)
        return Guide(lesson, List(count) {
            if (old) passButton(d)
            val start = d.readInt()
            need(start in 0..MAX_VOICE_MS)
            val size = d.readInt()
            need(size in 0..MAX_VOICE && size <= raw.available())
            val sound = ByteArray(size).also { d.readFully(it) }
            // An MP4 sound file has "ftyp" at byte 4.
            need(size == 0 || size > 8 && String(sound, 4, 4, Charsets.US_ASCII) == "ftyp")
            Voice(sound, start)
        })
    }

    private fun passButton(d: DataInputStream) {
        val kind = d.readUnsignedByte()
        need(kind in 0..1)
        if (kind == 1) return
        repeat(3) { d.readUTF() }
        val path = d.readUnsignedByte()
        need(path <= 40)
        repeat(path) { d.readUnsignedShort() }
        repeat(2) { d.readFloat() }
    }

    private fun need(ok: Boolean) {
        if (!ok) throw IOException("bad guide")
    }
}
